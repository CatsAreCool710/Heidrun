/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 Heidrun contributors
*
* This program is free software: you can redistribute it and/or modify
* it under the terms of the GNU General Public License as published by
* the Free Software Foundation, either version 3 of the License, or
* (at your option) any later version.
*
* This program is distributed in the hope that it will be useful,
* but WITHOUT ANY WARRANTY; without even the implied warranty of
* MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
* GNU General Public License for more details.
*
* You should have received a copy of the GNU General Public License
* along with this program.  If not, see <http://www.gnu.org/licenses/>.
*/

package fail.terrible.dev.heidrun

import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A server that keeps history, as soju and Ergo do: what's fetched on joining, scrolling back and catching up, and reactions. */
class VmChatHistoryTest : VmTest() {
    private val caps = "echo-message batch server-time message-tags draft/chathistory"
    private val iso = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC)
    private var batches = 0

    /** The history request for [target] other than the ones already answered. */
    private fun request(h: VmHarness, target: String, seen: Int): String {
        h.waitFor { h.server.pending().count { it.startsWith("CHATHISTORY ") && " $target " in it } > seen }
        return h.server.pending().filter { it.startsWith("CHATHISTORY ") && " $target " in it }[seen]
    }

    /** A chathistory batch for [target] of [lines], each (time, text), from bob. */
    private fun reply(h: VmHarness, target: String, lines: List<Pair<Long, String>>) {
        val id = "b${++batches}"
        h.server.send(":srv BATCH +$id chathistory $target")
        lines.forEachIndexed { i, (t, text) ->
            h.server.send("@batch=$id;time=${iso.format(java.time.Instant.ofEpochMilli(t))};msgid=$id-$i :bob!b@h PRIVMSG $target :$text")
        }
        h.hear(":srv BATCH -$id")
    }

    /** True when [req] is anchored on the message [msgId] or its time [ms], whichever the app chose. */
    private fun anchoredOn(req: String, msgId: String, ms: Long) =
        " msgid=$msgId " in req || " timestamp=${iso.format(java.time.Instant.ofEpochMilli(ms))} " in req

    private fun gapText(h: VmHarness) = h.ctx.getString(R.string.vm_history_gap)

    /** Every history request for [target], labelled or not. */
    private fun requests(h: VmHarness, target: String) =
        h.server.pending().filter { "CHATHISTORY " in it && " $target " in it }

    /** The label [req] went out under. */
    private fun labelOf(req: String) = req.substringAfter("@label=").substringBefore(' ')

    /** Joined #c on a server with labeled-response, its latest lines in, scrolling back. */
    private fun scrollingBack(caps: String = "${this.caps} labeled-response"): Pair<VmHarness, String> {
        val h = app(caps = caps)
        h.join("#c", "bob")
        h.waitFor { requests(h, "#c").isNotEmpty() }
        val latest = requests(h, "#c")[0]
        val id = "b${++batches}"
        val tag = if ("@label=" in latest) "@label=${labelOf(latest)} " else ""
        h.server.send("$tag:srv BATCH +$id chathistory #c")
        h.server.send("@batch=$id;time=${iso.format(java.time.Instant.now().minusSeconds(60))};msgid=$id-0 :bob!b@h PRIVMSG #c :one")
        h.hear(":srv BATCH -$id")
        h.vm.loadOlderHistory(h.vm.bufKey(h.netId, "#c"))
        h.waitFor { requests(h, "#c").size > 1 && h.buffer("#c")!!.historyLoading }
        return h to requests(h, "#c")[1]
    }

    @Test
    fun aScrollBackTheServerCouldntAnswerStopsAndCanBeTriedAgain() {
        // soju names the target; the label says which request it was.
        val (h, before) = scrollingBack()
        h.hear("@label=${labelOf(before)} :srv FAIL CHATHISTORY MESSAGE_ERROR BEFORE #c :Messages could not be retrieved")
        h.waitFor { !h.buffer("#c")!!.historyLoading }
        assertFalse(h.buffer("#c")!!.historyExhausted)
        h.vm.loadOlderHistory(h.vm.bufKey(h.netId, "#c"))
        h.waitFor { requests(h, "#c").size > 2 }
    }

    @Test
    fun ergosFailWithNoTargetIsMatchedByItsLabel() {
        val (h, before) = scrollingBack()
        h.hear("@label=${labelOf(before)} :srv FAIL CHATHISTORY MESSAGE_ERROR BEFORE :Messages could not be retrieved")
        h.waitFor { !h.buffer("#c")!!.historyLoading }
    }

    @Test
    fun aTargetThatCantBeQueriedEndsScrollingBack() {
        val (h, before) = scrollingBack()
        h.hear("@label=${labelOf(before)} :srv FAIL CHATHISTORY INVALID_TARGET BEFORE #c :Messages could not be retrieved")
        h.waitFor { h.buffer("#c")!!.historyExhausted && !h.buffer("#c")!!.historyLoading }
    }

    @Test
    fun withoutLabelsTheTargetOrTheOnlyRequestIsClosed() {
        val (h, _) = scrollingBack(caps)
        h.hear(":srv FAIL CHATHISTORY INVALID_TARGET BEFORE #c :Messages could not be retrieved")
        h.waitFor { h.buffer("#c")!!.historyExhausted && !h.buffer("#c")!!.historyLoading }

        val (h2, _) = scrollingBack(caps)
        h2.hear(":srv FAIL CHATHISTORY MESSAGE_ERROR BEFORE :Messages could not be retrieved")
        h2.waitFor { !h2.buffer("#c")!!.historyLoading }
        assertFalse(h2.buffer("#c")!!.historyExhausted)
    }

    @Test
    fun aRefusedKindOfReferenceIsntUsedAgain() {
        val (h, before) = scrollingBack()
        val kind = if (" msgid=" in before) "msgid=" else "timestamp="
        h.hear("@label=${labelOf(before)} :srv FAIL CHATHISTORY INVALID_MSGREFTYPE BEFORE #c :$kind history requests are not supported")
        h.waitFor { !h.buffer("#c")!!.historyLoading }
        h.vm.loadOlderHistory(h.vm.bufKey(h.netId, "#c"))
        h.waitFor { requests(h, "#c").size > 2 }
        assertFalse(requests(h, "#c")[2], " $kind" in requests(h, "#c")[2])
    }

    @Test
    fun joiningFetchesTheLatestInOrder() {
        val h = app(caps = caps)
        h.join("#c", "bob")
        assertTrue(request(h, "#c", 0).startsWith("CHATHISTORY LATEST #c * "))
        val t = System.currentTimeMillis() - 60_000
        reply(h, "#c", listOf(t to "one", t + 1000 to "two", t + 2000 to "three"))
        val shown = h.lines("#c").filter { it in setOf("one", "two", "three") }
        assertEquals(listOf("one", "two", "three"), shown)
        assertFalse(h.buffer("#c")!!.historyGapOpen)
    }

    @Test
    fun scrollingBackFetchesOlderAboveAndStopsAtTheStart() {
        val h = app(caps = caps)
        h.join("#c", "bob")
        request(h, "#c", 0)
        val t = System.currentTimeMillis() - 60_000
        reply(h, "#c", listOf(t to "one", t + 1000 to "two"))
        val key = h.vm.bufKey(h.netId, "#c")
        // The page is in before scrolling back, or there's nothing to page from yet.
        h.waitFor { h.lines("#c").containsAll(listOf("one", "two")) }

        h.vm.loadOlderHistory(key)
        val before = request(h, "#c", 1)
        // Before the oldest line shown, by its id or its time.
        assertTrue(before, before.startsWith("CHATHISTORY BEFORE #c ") && anchoredOn(before, "b1-0", t))
        reply(h, "#c", listOf(t - 2000 to "older a", t - 1000 to "older b"))
        h.waitFor { h.lines("#c").containsAll(listOf("older a", "older b")) }
        val shown = h.lines("#c").filter { it.startsWith("older") || it == "one" || it == "two" }
        assertEquals(listOf("older a", "older b", "one", "two"), shown)

        // An empty page: nothing older, and the button goes.
        h.vm.loadOlderHistory(key)
        request(h, "#c", 2)
        reply(h, "#c", emptyList())
        h.waitFor { h.buffer("#c")!!.historyExhausted }
    }

    @Test
    fun whatYouMissedIsSummedUpButNotScrollingBack() {
        val h = app(caps = caps)
        h.join("#c", "bob")
        request(h, "#c", 0)
        val t = System.currentTimeMillis() - 60_000
        reply(h, "#c", listOf(t to "one"))
        h.vm.loadOlderHistory(h.vm.bufKey(h.netId, "#c"))
        request(h, "#c", 1)
        reply(h, "#c", listOf(t - 2000 to "older a", t - 1000 to "older b"))
        // Unasked, as Ergo replays private messages you missed. With the catch-up on joining
        // #c, that's two messages in two conversations; the two scrolled back to aren't counted.
        h.server.send(":srv BATCH +r1 chathistory bob")
        h.server.send("@batch=r1;time=${iso.format(java.time.Instant.ofEpochMilli(t))};msgid=r1-0 :bob!b@h PRIVMSG me :psst")
        h.hear(":srv BATCH -r1")
        val res = h.ctx.resources
        val summary = "*** " + h.ctx.getString(R.string.vm_replay_summary,
            res.getQuantityString(R.plurals.vm_replay_messages, 2, 2),
            res.getQuantityString(R.plurals.vm_replay_conversations, 2, 2))
        h.waitFor(timeoutMs = TEST_TIMEOUT_MS + IrcViewModel.REPLAY_SUMMARY_QUIET_MS) { summary in h.lines("*server*") }
    }

    /** A channel with lines kept from before, joined on a server that keeps history. */
    private fun joinWithKept(): Pair<VmHarness, Long> {
        val h = app(caps = caps) { copy(keepHistory = true) }
        val kept = System.currentTimeMillis() - 3_600_000
        h.suspending {
            withContext(h.vm.historyLane) {
                h.vm.history.add(h.netId, "#c", UiMessage(id = 0, timeMs = kept, from = "bob", text = "kept line", msgId = "k1"))
            }
        }
        h.join("#c", "bob")
        h.waitFor { h.lines("#c").contains("kept line") }
        return h to kept
    }

    @Test
    fun catchingUpFollowsOnFromWhatWasKeptUntilAShortPage() {
        val (h, kept) = joinWithKept()
        val first = request(h, "#c", 0)
        assertTrue(first, first.startsWith("CHATHISTORY AFTER #c ") && anchoredOn(first, "k1", kept))
        val limit = first.substringAfterLast(' ').toInt()
        // A full page: there's more, asked for after its newest line.
        val page = (1..limit).map { kept + it * 1000L to "missed $it" }
        reply(h, "#c", page)
        val second = request(h, "#c", 1)
        assertTrue(second, anchoredOn(second, "b$batches-${limit - 1}", page.last().first))
        // A short one: caught up, with no gap left.
        reply(h, "#c", listOf(page.last().first + 1000 to "last missed"))
        h.waitFor { h.lines("#c").contains("last missed") }
        assertFalse(h.buffer("#c")!!.historyGapOpen)
        assertTrue(h.lines("#c").none { it == gapText(h) })
    }

    @Test
    fun aPageOfOnlyJoinsAndQuitsIsFollowedOnAfterThem() {
        // As after a netsplit: the events count towards the page, as soju counts them.
        val (h, kept) = joinWithKept()
        val limit = request(h, "#c", 0).substringAfterLast(' ').toInt()
        val id = "b${++batches}"
        h.server.send(":srv BATCH +$id chathistory #c")
        (1..limit).forEach { h.server.send("@batch=$id;time=${iso.format(java.time.Instant.ofEpochMilli(kept + it * 1000L))};msgid=$id-$it :u$it!u@h JOIN #c") }
        h.hear(":srv BATCH -$id")
        val second = request(h, "#c", 1)
        assertTrue(second, anchoredOn(second, "$id-$limit", kept + limit * 1000L))
        reply(h, "#c", listOf(kept + (limit + 1) * 1000L to "after the split"))
        h.waitFor { h.lines("#c").contains("after the split") }
        assertFalse(h.buffer("#c")!!.historyGapOpen)
    }

    /** The welcome of a server that takes only timestamps as history references, as soju. */
    private val byTimestamp = listOf(":srv 001 me :Welcome", ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ MSGREFTYPES=timestamp :are supported", ":srv 376 me :End of MOTD")

    @Test
    fun aLineOfYoursIsCaughtUpFromByTheServersTimeNotThePhones() {
        val h = app(caps = caps, welcome = byTimestamp, echoes = false)
        h.join("#c", "bob")
        request(h, "#c", 0)
        reply(h, "#c", emptyList())
        h.vm.sendInput("brb", h.vm.bufKey(h.netId, "#c"))
        h.sent { it.startsWith("PRIVMSG #c :brb") }
        // The phone's clock is 20 seconds ahead of the server's.
        val echoedAt = System.currentTimeMillis() - 20_000
        h.hear("@time=${iso.format(java.time.Instant.ofEpochMilli(echoedAt))};msgid=own1 :me!u@h PRIVMSG #c :brb")
        h.server.drop()
        h.waitFor(timeoutMs = 3 * TEST_TIMEOUT_MS) { requests(h, "#c").any { it.startsWith("CHATHISTORY AFTER #c ") } }
        val after = requests(h, "#c").first { it.startsWith("CHATHISTORY AFTER #c ") }
        val from = java.time.Instant.parse(after.substringAfter("timestamp=").substringBefore(' ')).toEpochMilli()
        assertTrue("$after, echoed ${iso.format(java.time.Instant.ofEpochMilli(echoedAt))}", from <= echoedAt)
    }

    @Test
    fun aPageEndingInsideASecondIsFollowedOnFromThatSecondsStart() {
        // soju's log files keep whole seconds, and AFTER is strict: asking after a page's last
        // line would skip the others stored in its second.
        val h = app(caps = caps, welcome = byTimestamp) { copy(keepHistory = true) }
        val kept = System.currentTimeMillis() - 3_600_000
        h.suspending {
            withContext(h.vm.historyLane) {
                h.vm.history.add(h.netId, "#c", UiMessage(id = 0, timeMs = kept, from = "bob", text = "kept line", msgId = "k1"))
            }
        }
        h.join("#c", "bob")
        val limit = request(h, "#c", 0).substringAfterLast(' ').toInt()
        val second = (kept / 1000 + 10) * 1000
        // The last two lines of a full page share a second.
        reply(h, "#c", (1..limit).map { i -> second + minOf(i - limit + 1, 0) * 1000L to "line $i" })
        val next = request(h, "#c", 1)
        val from = java.time.Instant.parse(next.substringAfter("timestamp=").substringBefore(' ')).toEpochMilli()
        assertTrue(next, from < second)
    }

    @Test
    fun nothingAfterAMsgidTheServerNoLongerHasIsAskedAgainByTime() {
        // Ergo and UnrealIRCd answer nothing after a msgid they've dropped, as one from a saved log.
        val (h, kept) = joinWithKept()
        val first = request(h, "#c", 0)
        assertTrue(first, " msgid=k1 " in first)
        reply(h, "#c", emptyList())
        val second = request(h, "#c", 1)
        assertTrue(second, " timestamp=" in second && " msgid=" !in second)
        assertTrue(second, java.time.Instant.parse(second.substringAfter("timestamp=").substringBefore(' ')).toEpochMilli() <= kept)
        reply(h, "#c", listOf(kept + 1000 to "missed"))
        h.waitFor { h.lines("#c").contains("missed") }
        assertFalse(h.buffer("#c")!!.historyGapOpen)
    }

    @Test
    fun theSecondCaughtUpToIsAskedForAgainWithoutWhatCameLiveInIt() {
        // soju's log files keep whole seconds, and its live times are cut to them too, so a line
        // after the last one seen, in the same second, is only fetched by asking from its start.
        val h = app(caps = caps, welcome = byTimestamp)
        h.join("#c", "bob")
        request(h, "#c", 0)
        reply(h, "#c", emptyList())
        val sec = System.currentTimeMillis() / 1000 - 2
        fun at(s: Long) = iso.format(java.time.Instant.ofEpochSecond(s))
        h.hear("@time=${at(sec - 1)} :bob!b@h PRIVMSG #c :said live")
        h.hear("@time=${at(sec)} :dave!d@h JOIN #c")
        val daveLines = { h.lines("#c").count { "dave" in it } }
        h.waitFor { daveLines() == 1 && h.vm.zncLastSeen.lastLiveSecond(h.netId).first == sec }
        h.server.drop()
        h.waitFor(timeoutMs = 3 * TEST_TIMEOUT_MS) { requests(h, "#c").any { it.startsWith("CHATHISTORY AFTER #c ") } }
        val after = requests(h, "#c").first { it.startsWith("CHATHISTORY AFTER #c ") }
        val from = java.time.Instant.parse(after.substringAfter("timestamp=").substringBefore(' ')).toEpochMilli()
        assertTrue(after, from < sec * 1000)
        // The join seen live comes again with the line missed in its second.
        h.server.send(":srv BATCH +s chathistory #c")
        h.server.send("@batch=s;time=${at(sec)} :dave!d@h JOIN #c")
        h.server.send("@batch=s;time=${at(sec)} :bob!b@h PRIVMSG #c :missed in that second")
        h.hear(":srv BATCH -s")
        h.waitFor { h.lines("#c").contains("missed in that second") }
        assertEquals(1, daveLines())
    }

    /** Saves that #c had caught up to [ms] on an earlier connection, as if Heidrun had been closed since. */
    private fun caughtUpBefore(ms: Long) {
        androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences("heidrun_znc_last_seen", android.content.Context.MODE_PRIVATE)
            .edit().putString("live\ntest\n#c", (ms / 1000.0).toString()).commit()
    }

    /** How far #c is saved as caught up, in milliseconds. */
    private fun caughtUpTo(h: VmHarness) =
        h.vm.zncLastSeen.caughtUpForNetwork(h.netId)["#c"]?.let { Math.round(it * 1000) }

    /** A line sent live in #c now, once it's shown, so anything it was going to change has. */
    private fun liveLine(h: VmHarness) {
        h.hear("@time=${iso.format(java.time.Instant.now())} :bob!b@h PRIVMSG #c :live now")
        h.waitFor { h.lines("#c").contains("live now") }
    }

    @Test
    fun catchingUpStartsAfterWhatItHadCaughtUpTo() {
        // Last time, a nick change came in half an hour after the newest message kept: it's not
        // asked for again, as a nick change that wasn't kept would be shown again on each connect.
        val seenLive = System.currentTimeMillis() - 1_800_000
        caughtUpBefore(seenLive)
        val (h, _) = joinWithKept()
        val first = request(h, "#c", 0)
        assertTrue(first, first.startsWith("CHATHISTORY AFTER #c ") &&
            " timestamp=${iso.format(java.time.Instant.ofEpochMilli(seenLive))} " in first)
    }

    @Test
    fun onceCaughtUpWhatsSeenLiveIsNotedThoughNotShown() {
        val h = app(caps = caps, settings = { copy(hideNickChanges = true) })
        h.join("#c", "bob")
        request(h, "#c", 0)
        reply(h, "#c", emptyList())
        val at = System.currentTimeMillis()
        h.hear("@time=${iso.format(java.time.Instant.ofEpochMilli(at))} :bob!b@h NICK bobby")
        h.waitFor { (caughtUpTo(h) ?: 0L) >= at }
        assertTrue(h.lines("#c").none { "bobby" in it })
    }

    @Test
    fun whileStillCatchingUpWhatItHadCaughtUpToIsKept() {
        // As if Heidrun were closed now, or #c were past the most caught up at once: the next
        // connect must still ask for what's between.
        val before = System.currentTimeMillis() - 1_800_000
        caughtUpBefore(before)
        val (h, _) = joinWithKept()
        request(h, "#c", 0)
        liveLine(h)
        assertEquals(before, caughtUpTo(h))
    }

    @Test
    fun aCatchUpLeftWithAGapKeepsWhatItHadCaughtUpTo() {
        val before = System.currentTimeMillis() - 1_800_000
        caughtUpBefore(before)
        val (h, _) = joinWithKept()
        var at = before
        for (round in 0 until ChatHistoryController.MAX_CATCHUP_ROUNDS) {
            val req = request(h, "#c", round)
            val limit = req.substringAfterLast(' ').toInt()
            reply(h, "#c", (1..limit).map { at + it * 1000L to "r$round-$it" })
            at += limit * 1000L
        }
        h.waitFor { h.buffer("#c")!!.historyGapOpen }
        liveLine(h)
        assertEquals(before, caughtUpTo(h))
    }

    @Test
    fun aCatchUpThatNeverEndsMarksTheGap() {
        val (h, kept) = joinWithKept()
        var at = kept
        for (round in 0 until ChatHistoryController.MAX_CATCHUP_ROUNDS) {
            val req = request(h, "#c", round)
            val limit = req.substringAfterLast(' ').toInt()
            reply(h, "#c", (1..limit).map { at + it * 1000L to "r$round-$it" })
            at += limit * 1000L
        }
        h.waitFor { h.buffer("#c")!!.historyGapOpen }
        assertTrue(h.lines("#c").contains(gapText(h)))
        // No seventh request: the gap waits for the buffer to be opened again.
        assertEquals(ChatHistoryController.MAX_CATCHUP_ROUNDS,
            h.server.pending().count { it.startsWith("CHATHISTORY ") && " #c " in it })
    }

    @Test
    fun aReactionLandsOnItsMessage() {
        val h = app(caps = caps)
        h.join("#c", "bob", "carol")
        h.hear("@msgid=m1 :bob!b@h PRIVMSG #c :hello")
        h.hear("@+draft/react=👍;+draft/reply=m1 :carol!c@h TAGMSG #c")
        h.waitFor { h.buffer("#c")!!.messages.any { it.msgId == "m1" && it.reactions.isNotEmpty() } }
        val m = h.buffer("#c")!!.messages.first { it.msgId == "m1" }
        assertEquals(setOf("carol"), m.reactions["👍"])
        // Taken back, it's gone.
        h.hear("@+draft/unreact=👍;+draft/reply=m1 :carol!c@h TAGMSG #c")
        h.waitFor { h.buffer("#c")!!.messages.first { it.msgId == "m1" }.reactions.isEmpty() }
    }

    /** Joined to #c, its latest history answered with nothing, and carol reacting to [msgId], not here. */
    private fun reactionToOneNotHere(msgId: String): VmHarness {
        val h = app(caps = caps)
        h.join("#c", "bob", "carol")
        request(h, "#c", 0)
        reply(h, "#c", emptyList())
        h.hear("@+draft/react=👍;+draft/reply=$msgId :carol!c@h TAGMSG #c")
        return h
    }

    @Test
    fun aReactionToAMessageNotHereFetchesItAndLandsOnIt() {
        val h = reactionToOneNotHere("old1")
        // The message's surroundings, by its id, as the chathistory spec's AROUND has it.
        val req = request(h, "#c", 1)
        assertTrue(req, req.startsWith("CHATHISTORY AROUND #c msgid=old1 "))
        val t = System.currentTimeMillis() - 3_600_000
        h.server.send(":srv BATCH +r chathistory #c")
        h.server.send("@batch=r;time=${iso.format(java.time.Instant.ofEpochMilli(t))};msgid=old1 :bob!b@h PRIVMSG #c :way back")
        h.hear(":srv BATCH -r")
        h.waitFor { h.buffer("#c")!!.messages.any { it.msgId == "old1" && it.reactions["👍"] == setOf("carol") } }
        assertTrue(h.lines("#c").none { "reacted" in it })
    }

    @Test
    fun aReactionToAMessageTheServerNoLongerHasIsSaidInWords() {
        val h = reactionToOneNotHere("gone1")
        request(h, "#c", 1)
        reply(h, "#c", emptyList())
        val said = h.ctx.getString(R.string.reaction_added, "carol", "👍")
        h.waitFor { h.lines("#c").any { it == "* $said" } }
    }

    @Test
    fun scrollingBackGetsPastAPageOfOnlyJoinsAndQuits() {
        val h = app(caps = caps)
        h.join("#c", "bob")
        request(h, "#c", 0)
        val t = System.currentTimeMillis() - 600_000
        reply(h, "#c", listOf(t to "one"))
        val key = h.vm.bufKey(h.netId, "#c")
        h.vm.loadOlderHistory(key)
        request(h, "#c", 1)
        // As after a netsplit: a page with nothing anyone said.
        val id = "b${++batches}"
        h.server.send(":srv BATCH +$id chathistory #c")
        (1..3).forEach { h.server.send("@batch=$id;time=${iso.format(java.time.Instant.ofEpochMilli(t - 10_000 + it * 1000L))};msgid=$id-$it :u$it!u@h JOIN #c") }
        h.hear(":srv BATCH -$id")
        h.waitFor { !h.buffer("#c")!!.historyLoading }
        h.vm.loadOlderHistory(key)
        // The next page is asked for from before that one, not the same one again.
        val next = request(h, "#c", 2)
        assertTrue(next, anchoredOn(next, "$id-1", t - 9_000))
    }
}
