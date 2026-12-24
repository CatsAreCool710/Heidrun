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

/** What's kept in the history on the phone: only with Keep history on, and each line once. */
class VmHistoryTest : VmTest() {
    /** The texts kept for [buffer], once every write before has been done. */
    private fun VmHarness.kept(buffer: String): List<String> =
        suspending { withContext(vm.historyLane) { vm.history.lines(netId, buffer, 100, { 0L }).map { it.text } } }

    @Test
    fun linesHeldForASlowReadAreLetGoAfterAWhile() {
        val h = app()
        val key = h.vm.bufKey(h.netId, "#slow")
        // A read of the kept history that never reports back.
        h.vm.scrollbackLoads[key] = IrcViewModel.ScrollbackLoad(System.currentTimeMillis(), key)
        val delivered = mutableListOf<String>()
        assertTrue(h.vm.deferReplay(key) { delivered += it })
        val main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        main.idleFor(java.time.Duration.ofMillis(IrcViewModel.DEFERRED_REPLAY_TIMEOUT_MS - 1_000))
        assertEquals(emptyList<String>(), delivered)
        main.idleFor(java.time.Duration.ofMillis(2_000))
        assertEquals(listOf(key), delivered)
        assertFalse(key in h.vm.scrollbackLoads)
    }

    @Test
    fun aLineHeldForASlowReadKeepsWhatItIs() {
        val h = app()
        h.join("#c", "bob")
        val key = h.vm.bufKey(h.netId, "#c")
        h.vm.scrollbackLoads[key] = IrcViewModel.ScrollbackLoad(System.currentTimeMillis(), key)
        h.vm.append(key, null, "carol joined", timeMs = System.currentTimeMillis() - 3_600_000, isHistory = true,
            presence = Presence.JOIN, shrunk = true)
        assertTrue(h.buffer("#c")!!.log.messages.none { it.text == "carol joined" })
        h.vm.scrollbackLoads.remove(key)
        h.vm.flushDeferredReplays(key)
        h.waitFor { h.buffer("#c")!!.log.messages.any { it.text == "carol joined" } }
        val m = h.buffer("#c")!!.log.messages.first { it.text == "carol joined" }
        assertEquals(Presence.JOIN, m.presence)
        assertTrue(m.shrunk)
    }

    @Test
    fun choosingTheSameLogFolderAgainTriesItAgain() {
        val folder = java.io.File(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "picked-${System.nanoTime()}")
        val tree = FolderProvider.install(folder).toString()
        val h = app(settings = { copy(loggingEnabled = true, logFolderUri = tree) })
        // Access to it is lost, as after restoring a backup, and the next line finds that out.
        FolderProvider.refuse = true
        h.join("#c", "bob")
        h.hear(":bob!b@h PRIVMSG #c :kept in app storage")
        h.waitFor { h.vm.state.value.logFolderUnreadable }

        // Chosen again, which gives access back, though its address is the same.
        FolderProvider.refuse = false
        h.vm.logFolderChosen(tree)
        h.waitFor { !h.vm.state.value.logFolderUnreadable }
        h.hear(":bob!b@h PRIVMSG #c :in the folder")
        h.waitFor { h.vm.logs.flushAll(); java.io.File(folder, "Test/#c.txt").let { it.exists() && "in the folder" in it.readText() } }

        // Chosen, but still out of reach: it says so, without waiting for a line.
        FolderProvider.refuse = true
        h.vm.logFolderChosen(tree)
        h.waitFor { h.vm.state.value.logFolderUnreadable }
    }

    @Test
    fun nothingIsKeptToStartWith() {
        val h = app()
        h.join("#c", "bob")
        h.hear(":bob!b@h PRIVMSG #c :hello")
        assertEquals(emptyList<String>(), h.kept("#c"))
    }

    @Test
    fun withKeepHistoryOnMessagesAndEventsAreKept() {
        val h = app { copy(keepHistory = true) }
        h.join("#c", "bob")
        h.hear(":bob!b@h PRIVMSG #c :hello")
        h.hear(":bob!b@h PRIVMSG #c :\u0001ACTION waves\u0001")
        h.hear(":carol!c@h JOIN #c")
        val kept = h.kept("#c")
        assertTrue(kept.toString(), "hello" in kept && "waves" in kept)
        assertTrue(kept.toString(), kept.any { "carol" in it })
    }

    @Test
    fun ourOwnLineIsKeptOnceWithItsEcho() {
        // The echo is the one heard here, not one the test server sends too, which would be a
        // second line, as from another client.
        val h = app(echoes = false) { copy(keepHistory = true) }
        h.join("#c", "bob")
        h.vm.sendInput("hi all", h.vm.bufKey(h.netId, "#c"))
        h.sent { it.startsWith("PRIVMSG #c :hi all") }
        h.hear(":me!u@h PRIVMSG #c :hi all")
        h.hear(":srv NOTICE me :settled")
        h.waitFor { "hi all" in h.lines("#c") }
        assertEquals(1, h.lines("#c").count { it == "hi all" })
        assertEquals(1, h.kept("#c").count { it == "hi all" })
    }

    @Test
    fun aLineKeptAsTheChannelOpensDoesntPushAnOlderOneOut() {
        val h = app { copy(keepHistory = true, maxScrollbackLines = 100) }
        val start = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        h.suspending {
            withContext(h.vm.historyLane) {
                for (i in 1..160) h.vm.history.add(h.netId, "#old", UiMessage(id = 0, timeMs = start + i * 1000L, from = "bob", text = "kept $i", msgId = "k$i"))
                // As the join's own line can be, on a busy phone, before the kept lines are read.
                h.vm.history.add(h.netId, "#old", UiMessage(id = 0, timeMs = System.currentTimeMillis(), from = "bob", text = "just now", msgId = "now"))
            }
        }
        h.join("#old", "bob")
        fun kept() = h.lines("#old").filter { it.startsWith("kept ") }
        h.waitFor { kept().size == 100 }
        assertEquals("kept 61", kept().first())
    }

    @Test
    fun aChannelOpensWithWhatWasKeptAndPagesBackThroughIt() {
        val h = app { copy(keepHistory = true, maxScrollbackLines = 100) }
        val day = 24L * 60 * 60 * 1000
        val start = System.currentTimeMillis() - day
        h.suspending {
            withContext(h.vm.historyLane) {
                for (i in 1..160) h.vm.history.add(h.netId, "#old", UiMessage(id = 0, timeMs = start + i * 1000L, from = "bob", text = "kept $i", msgId = "k$i"))
            }
        }
        h.join("#old", "bob")
        val key = h.vm.bufKey(h.netId, "#old")
        fun kept() = h.lines("#old").filter { it.startsWith("kept ") }
        h.waitFor { kept().size == 100 }
        assertEquals("kept 61", kept().first())
        assertTrue(h.vm.canLoadOlder(key))

        h.vm.loadOlderHistory(key)
        h.waitFor { kept().size == 150 }
        h.vm.loadOlderHistory(key)
        h.waitFor { kept().size == 160 }
        assertEquals((1..160).map { "kept $it" }, kept())
        // Nothing older is kept, and this server keeps no history: there's no more to offer.
        h.vm.loadOlderHistory(key)
        h.waitFor { h.buffer("#old")?.historyExhausted == true }
        assertFalse(h.vm.canLoadOlder(key))
    }

    @Test
    fun deletingTheHistoryLeavesNothingKept() {
        val h = app { copy(keepHistory = true) }
        h.join("#c", "bob")
        h.hear(":bob!b@h PRIVMSG #c :hello")
        h.waitFor { h.kept("#c").isNotEmpty() }
        var done = false
        h.vm.deleteKeptHistory { done = true }
        h.waitFor { done }
        assertEquals(emptyList<String>(), h.kept("#c"))
    }

    @Test
    fun searchFindsKeptLinesOnce() {
        val h = app { copy(keepHistory = true, loggingEnabled = true) }
        h.join("#c", "bob")
        h.hear(":bob!b@h PRIVMSG #c :the Quick brown fox")
        h.hear(":carol!c@h PRIVMSG #c :a quick reply")
        h.waitFor { h.kept("#c").size >= 2 }
        h.vm.searchLogs("quick from:bob", LogSearchScope.ALL, null)
        h.waitFor { h.vm.logSearch.value.searched }
        val hits = h.vm.logSearch.value.hits
        assertEquals(hits.toString(), 1, hits.size)
        assertTrue(hits[0].line, "Quick brown fox" in hits[0].line)
    }

    @Test
    fun aLineSaidTwiceLiveIsKeptTwice() {
        // A server without msgids: bob says "lol" twice in a second, and so do you from another
        // client, which the server sends back as yours.
        val h = app { copy(keepHistory = true) }
        h.join("#c", "bob")
        h.hear(":bob!b@h PRIVMSG #c :lol")
        h.hear(":bob!b@h PRIVMSG #c :lol")
        h.hear(":me!u@h PRIVMSG #c :yes")
        h.hear(":me!u@h PRIVMSG #c :yes")
        h.hear(":srv NOTICE me :settled")
        // Shown, so on their way to be kept, and read after.
        h.waitFor { h.lines("#c").count { it == "yes" } == 2 }
        assertEquals(2, h.kept("#c").count { it == "lol" })
        assertEquals(2, h.kept("#c").count { it == "yes" })
    }

    @Test
    fun joinsAreKeptAsEventsAndMentionsAsMentions() {
        val h = app { copy(keepHistory = true) }
        h.join("#c", "bob")
        h.hear(":carol!c@h JOIN #c")
        h.hear(":bob!b@h PRIVMSG #c :me: look")
        h.waitFor { h.kept("#c").size >= 2 }
        val messages = h.suspending { withContext(h.vm.historyLane) { h.vm.history.lines(h.netId, "#c", 50, { 0L }, messagesOnly = true).map { it.text } } }
        assertTrue(messages.toString(), messages.none { "carol" in it } && "me: look" in messages)
        val mentions = h.suspending { withContext(h.vm.historyLane) { h.vm.history.mentions(10, { 0L }).map { it.line.text } } }
        assertEquals(listOf("me: look"), mentions)
    }

    @Test
    fun messagesOnlyOpensAChannelWithoutItsEvents() {
        val h = app { copy(keepHistory = true, historyMessagesOnly = true) }
        val start = System.currentTimeMillis() - 60_000L
        h.suspending {
            withContext(h.vm.historyLane) {
                h.vm.history.add(h.netId, "#old", UiMessage(id = 0, timeMs = start, from = null, text = "dan has joined"), event = true)
                h.vm.history.add(h.netId, "#old", UiMessage(id = 0, timeMs = start + 1000, from = "dan", text = "kept words"))
            }
        }
        h.join("#old", "dan")
        h.waitFor { h.lines("#old").contains("kept words") }
        assertTrue(h.lines("#old").none { it == "dan has joined" })
    }

    @Test
    fun aConversationCanBeLeftOutOrKeptAlone() {
        val h = app { copy(keepHistory = true) }
        h.join("#busy", "bob")
        h.join("#mine", "bob")
        h.vm.sendInput("/chanset history off", h.vm.bufKey(h.netId, "#busy"))
        h.hear(":bob!b@h PRIVMSG #busy :noise")
        h.hear(":bob!b@h PRIVMSG #mine :kept")
        h.waitFor { h.kept("#mine").contains("kept") }
        assertTrue(h.kept("#busy").none { it == "noise" })

        // With Keep history off, only the conversations chosen are kept.
        h.vm.updateSettings { copy(keepHistory = false) }
        h.vm.sendInput("/chanset history on", h.vm.bufKey(h.netId, "#mine"))
        h.hear(":bob!b@h PRIVMSG #mine :still kept")
        h.hear(":bob!b@h PRIVMSG #busy :not kept")
        h.waitFor { h.kept("#mine").contains("still kept") }
        assertTrue(h.kept("#busy").none { it == "not kept" })
    }

    @Test
    fun exportWritesEachConversationAsItsLog() {
        val h = app { copy(keepHistory = true) }
        h.join("#c", "bob")
        h.hear(":bob!b@h PRIVMSG #c :hello there")
        h.hear(":bob!b@h PRIVMSG #c :\u0001ACTION waves\u0001")
        h.waitFor { h.kept("#c").size >= 2 }
        val bytes = java.io.ByteArrayOutputStream()
        h.suspending { withContext(h.vm.historyLane) { h.vm.writeKeptHistoryZip(bytes) } }
        val files = HashMap<String, String>()
        java.util.zip.ZipInputStream(bytes.toByteArray().inputStream()).use { zip ->
            while (true) { val e = zip.nextEntry ?: break; files[e.name] = zip.readBytes().decodeToString() }
        }
        val log = files.entries.single { "#c" in it.key }.value
        assertTrue(log, "<bob> hello there" in log)
        assertTrue(log, "*bob* waves" in log)
    }

    @Test
    fun mentionsOutlastARestartAndOpenWhereTheyWere() {
        val h = app { copy(keepHistory = true, maxScrollbackLines = 100) }
        val then = System.currentTimeMillis() - 3_600_000L
        h.suspending {
            withContext(h.vm.historyLane) {
                for (i in 0 until 300) h.vm.history.add(h.netId, "#old", UiMessage(id = 0, timeMs = then + i * 1000L, from = "bob", text = "line $i"))
                h.vm.history.add(h.netId, "#old", UiMessage(id = 0, timeMs = then + 30_500L, from = "bob", text = "me: remember this", isMention = true))
            }
        }
        h.join("#old", "bob")
        h.vm.openMentions()
        h.waitFor { h.vm.state.value.mentions.any { it.text == "me: remember this" } }
        assertEquals(0, h.vm.state.value.unseenMentions)
        // Older than the 100 lines loaded on joining: opened from the kept history.
        assertTrue(h.lines("#old").none { it == "me: remember this" })
        h.vm.openMention(h.vm.state.value.mentions.first { it.text == "me: remember this" })
        h.waitFor { h.lines("#old").contains("me: remember this") }
    }

    @Test
    fun findLastlogAndScrollbackReachTheKeptHistory() {
        val h = app { copy(keepHistory = true, maxScrollbackLines = 100) }
        val then = System.currentTimeMillis() - 3_600_000L
        h.suspending {
            withContext(h.vm.historyLane) {
                for (i in 0 until 300) h.vm.history.add(h.netId, "#old", UiMessage(id = 0, timeMs = then + i * 1000L, from = "bob", text = if (i == 10) "the hidden word" else "line $i"))
            }
        }
        h.join("#old", "bob")
        val key = h.vm.bufKey(h.netId, "#old")
        h.waitFor { h.lines("#old").contains("line 299") }
        assertTrue(h.lines("#old").none { it == "the hidden word" })
        // /find with nothing loaded: from the kept history.
        h.vm.sendInput("/find hidden", key)
        h.waitFor { h.vm.state.value.findOverlay?.matchIds?.isNotEmpty() == true }
        assertTrue(h.lines("#old").contains("the hidden word"))
        // /lastlog lists it with a line either side.
        h.vm.sendInput("/lastlog -before 1 -after 1 hidden", key)
        h.waitFor { h.lines("#old").any { it.endsWith("<bob> the hidden word") } }
        assertTrue(h.lines("#old").any { it.endsWith("<bob> line 9") })
        h.vm.sendInput("/lastlog -count line", key)
        h.waitFor { h.lines("#old").any { it.startsWith("*** Lines that match: ") } }
        // /sb home goes to the first line kept.
        h.vm.sendInput("/sb home", key)
        h.waitFor { h.lines("#old").contains("line 0") }
    }

    @Test
    fun anEmptyFindGoesToYourMentionsKeptOnesToo() {
        val h = app { copy(keepHistory = true, maxScrollbackLines = 100) }
        val then = System.currentTimeMillis() - 3_600_000L
        h.suspending {
            withContext(h.vm.historyLane) {
                for (i in 0 until 300) h.vm.history.add(h.netId, "#old", UiMessage(id = 0, timeMs = then + i * 1000L, from = "bob", text = "line $i"))
                h.vm.history.add(h.netId, "#old", UiMessage(id = 0, timeMs = then + 10_500L, from = "bob", text = "me: an old one", isMention = true))
                // Taken off the Mentions list, still a line that mentioned you.
                h.vm.history.unmarkMentions()
            }
        }
        h.join("#old", "bob")
        val key = h.vm.bufKey(h.netId, "#old")
        h.waitFor { h.lines("#old").contains("line 299") }
        h.hear(":bob!b@h PRIVMSG #old :me: a new one")
        h.waitFor { h.lines("#old").contains("me: a new one") }
        h.vm.sendInput("/find", key)
        h.waitFor { h.vm.state.value.findOverlay?.matchIds?.size == 1 }
        // Back past it: the older one, from the kept history.
        h.vm.findNavigate(-1)
        h.waitFor { h.lines("#old").contains("me: an old one") }
        h.waitFor { h.vm.state.value.findOverlay?.matchIds?.size == 2 }
    }

    @Test
    fun scrollbackTimesAreReadAsIrssiReadsThem() {
        val zone = java.time.ZoneOffset.UTC
        val today = java.time.LocalDate.of(2026, 11, 30)
        fun at(s: String) = java.time.LocalDateTime.parse(s).toInstant(zone).toEpochMilli()
        assertEquals(at("2026-11-30T14:05:00"), parseScrollbackTime("14:05", zone, today))
        assertEquals(at("2026-11-02T00:00:00"), parseScrollbackTime("2026-11-02", zone, today))
        assertEquals(at("2026-11-02T09:30:00"), parseScrollbackTime("11-02 09:30", zone, today))
        assertEquals(null, parseScrollbackTime("yesterday", zone, today))
    }

    @Test
    fun searchShowsKeptContextAndOpensWhereItWas() {
        val h = app { copy(keepHistory = true, maxScrollbackLines = 100) }
        val then = System.currentTimeMillis() - 3_600_000L
        h.suspending {
            withContext(h.vm.historyLane) {
                for (i in 0 until 300) h.vm.history.add(h.netId, "#old", UiMessage(id = 0, timeMs = then + i * 1000L, from = "bob", text = if (i == 10) "a rare word" else "line $i"))
                h.vm.history.add("gone", "#lost", UiMessage(id = 0, timeMs = then, from = "eve", text = "a rare word too"))
            }
        }
        h.join("#old", "bob")
        h.waitFor { h.lines("#old").contains("line 299") }
        h.vm.searchLogs("rare", LogSearchScope.ALL, null)
        h.waitFor { h.vm.logSearch.value.searched }
        val hits = h.vm.logSearch.value.hits
        val here = hits.single { "a rare word" in it.line && it.netId == h.netId }
        assertTrue(here.before.toString(), here.before.last().endsWith("<bob> line 9"))
        assertTrue(here.after.toString(), here.after.first().endsWith("<bob> line 11"))
        // The deleted network's line is found, and can't be opened.
        val lost = hits.single { it.netId == "gone" }
        assertFalse(h.vm.canOpenLogSearchHit(lost))
        assertTrue(h.vm.openLogSearchHit(here))
        h.waitFor { h.lines("#old").contains("a rare word") }
    }

    @Test
    fun closingKeepsDeletesOrAsksAboutTheHistory() {
        val h = app { copy(keepHistory = true) }
        for (c in listOf("#a", "#b", "#c")) {
            h.join(c, "bob")
            h.hear(":bob!b@h PRIVMSG $c :hello $c")
            h.waitFor { h.kept(c).isNotEmpty() }
        }
        // Kept, to start with.
        h.vm.sendInput("/close", h.vm.bufKey(h.netId, "#a"))
        h.waitFor { h.buffer("#a") == null }
        assertEquals(listOf("hello #a"), h.kept("#a").filter { it.startsWith("hello") })
        // Deleted.
        h.vm.updateSettings { copy(closedHistory = ClosedHistory.DELETE) }
        h.vm.sendInput("/close", h.vm.bufKey(h.netId, "#b"))
        h.waitFor { h.buffer("#b") == null && h.kept("#b").isEmpty() }
        // Asked: nothing closes until answered.
        h.vm.updateSettings { copy(closedHistory = ClosedHistory.ASK) }
        val key = h.vm.bufKey(h.netId, "#c")
        h.vm.sendInput("/close", key)
        h.waitFor { h.vm.state.value.closeAsk?.key == key }
        assertTrue(h.buffer("#c") != null)
        h.vm.finishClose(key, deleteHistory = true, parted = false)
        h.waitFor { h.buffer("#c") == null && h.kept("#c").isEmpty() }
    }

    @Test
    fun aClosedChannelStaysClosedWhenSomeoneInItChangesNickAndQuits() {
        val h = app()
        for (c in listOf("#a", "#b")) {
            h.join(c, "bob")
            h.hear(":srv 366 me $c :End of /NAMES list.")
        }
        h.vm.sendInput("/close", h.vm.bufKey(h.netId, "#a"))
        h.waitFor { h.buffer("#a") == null }
        h.hear(":bob!b@h NICK robert")
        h.hear(":robert!b@h QUIT :bye")
        h.waitFor { h.lines("#b").any { "robert" in it && "bye" in it } }
        org.junit.Assert.assertNull(h.buffer("#a")?.log?.messages?.map { it.text }?.toString(), h.buffer("#a"))
    }

    @Test
    fun partingClosesTheBufferOnlyWhenChosen() {
        val h = app()
        h.join("#a", "bob")
        // The server answers each part itself; one more from the test would be a second part.
        h.vm.sendInput("/part", h.vm.bufKey(h.netId, "#a"))
        h.waitFor { h.lines("#a").any { "You have left channel #a" in it } }
        assertTrue(h.buffer("#a") != null)
        h.vm.updateSettings { copy(partClosesBuffer = true) }
        h.join("#b", "bob")
        h.vm.sendInput("/part", h.vm.bufKey(h.netId, "#b"))
        h.waitFor { h.buffer("#b") == null }
        // A part you didn't ask for, such as a bouncer's detach, leaves it open.
        h.join("#d", "bob")
        h.hear(":me!u@h PART #d :detach")
        assertTrue(h.buffer("#d") != null)
        // A kick never closes it.
        h.join("#c", "bob")
        h.hear(":bob!b@h KICK #c me :bye")
        assertTrue(h.buffer("#c") != null)
    }

    @Test
    fun closesAskedAboutWaitTheirTurn() {
        val h = app { copy(keepHistory = true, closedHistory = ClosedHistory.ASK) }
        for (c in listOf("#x", "#y")) {
            h.join(c, "bob")
            h.hear(":bob!b@h PRIVMSG $c :hi $c")
            h.waitFor { h.kept(c).isNotEmpty() }
        }
        val x = h.vm.bufKey(h.netId, "#x")
        val y = h.vm.bufKey(h.netId, "#y")
        h.vm.sendInput("/close", x)
        h.waitFor { h.vm.state.value.closeAsk?.key == x }
        h.vm.sendInput("/close", y)
        h.hear(":srv NOTICE me :settle")
        assertEquals(x, h.vm.state.value.closeAsk?.key)
        h.vm.finishClose(x, deleteHistory = false, parted = false)
        h.waitFor { h.vm.state.value.closeAsk?.key == y }
        h.vm.cancelClose()
        h.waitFor { h.vm.state.value.closeAsk == null }
        assertTrue(h.buffer("#y") != null)
    }

    @Test
    fun oneConversationExportsAsItsLog() {
        val h = app { copy(keepHistory = true) }
        h.join("#c", "bob")
        h.hear(":bob!b@h PRIVMSG #c :just this")
        h.waitFor { h.kept("#c").isNotEmpty() }
        val bytes = java.io.ByteArrayOutputStream()
        h.suspending { withContext(h.vm.historyLane) { h.vm.writeConversationText(h.netId, "#c", bytes) } }
        assertTrue(bytes.toString(), "<bob> just this" in bytes.toString())
    }

    @Test
    fun closedConversationsAreListedOpenedAndDeleted() {
        val h = app { copy(keepHistory = true) }
        h.join("#open", "bob")
        h.suspending {
            withContext(h.vm.historyLane) {
                h.vm.history.add(h.netId, "#open", UiMessage(id = 0, timeMs = 1000, from = "bob", text = "here"))
                h.vm.history.add(h.netId, "#shut", UiMessage(id = 0, timeMs = 1000, from = "bob", text = "kept words"))
                h.vm.history.add("gone", "#lost", UiMessage(id = 0, timeMs = 1000, from = "eve", text = "old"))
            }
        }
        val closed = h.suspending { h.vm.closedConversations() }
        assertEquals(listOf("#shut", "#lost"), closed.map { it.buffer }.sortedDescending())
        assertEquals(null, closed.single { it.netId == "gone" }.network)
        h.vm.openClosedConversation(closed.single { it.buffer == "#shut" })
        h.waitFor { h.lines("#shut").contains("kept words") }
        var done = false
        h.vm.deleteClosedConversation(closed.single { it.netId == "gone" }) { done = true }
        h.waitFor { done }
        // Both left are open now, and the deleted network's is gone.
        assertEquals(emptyList<String>(), h.suspending { h.vm.closedConversations() }.map { it.buffer })
    }

    @Test
    fun whatIsLoggedFollowsTheLogSettings() {
        val h = app { copy(loggingEnabled = true, logEvents = false, logQueries = false) }
        h.join("#c", "bob")
        h.join("#quiet", "bob")
        h.vm.sendInput("/chanset log off", h.vm.bufKey(h.netId, "#quiet"))
        // The command runs in its own time; until it has, a line here could still be logged.
        val quietKey = fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor(h.vm.bufKey(h.netId, "#quiet"))
        h.waitFor { h.vm.state.value.channelPrefs[quietKey]?.log == false }
        h.hear(":carol!c@h JOIN #c")
        h.hear(":bob!b@h PRIVMSG #c :said in the channel")
        h.hear(":bob!b@h PRIVMSG #quiet :not logged")
        h.hear(":bob!b@h PRIVMSG me :a private word")
        fun log(buffer: String) = h.suspending {
            withContext(h.vm.logLane) { h.vm.logs.readTail("Test", buffer, 50, null) }
        }
        h.waitFor { log("#c").any { "said in the channel" in it } }
        assertTrue(log("#c").none { "carol" in it })
        assertTrue(log("#quiet").isEmpty())
        assertTrue(log("bob").isEmpty())
    }

    @Test
    fun deletingLogsTakesTheLinesStillWaitingToBeWritten() {
        val h = app { copy(loggingEnabled = true) }
        h.join("#c", "bob")
        val go = h.holdLogs()
        h.hear(":bob!b@h PRIVMSG #c :before deleting")
        var done = false
        h.vm.deleteInternalLogs { done = true }
        // Long enough for a deletion that doesn't wait its turn to be over.
        val until = System.currentTimeMillis() + 300
        h.waitFor { System.currentTimeMillis() >= until }
        assertFalse("said to be deleted with lines still to be written", done)
        go()
        h.waitFor { done }
        assertEquals(emptyList<String>(), h.logged("#c"))
        // Logging stays on, so what's said after starts a new log.
        h.hear(":bob!b@h PRIVMSG #c :after deleting")
        val after = h.logged("#c").single()
        assertTrue(after, "after deleting" in after)
    }

    @Test
    fun logsThatCouldntAllBeDeletedArentSaidToBe() {
        val h = app { copy(loggingEnabled = true) }
        h.background()
        h.vm.logs.deleteTree = { false }
        var done = false
        h.vm.deleteInternalLogs { done = true }
        h.waitFor { done }
        h.waitFor { org.robolectric.shadows.ShadowToast.getTextOfLatestToast() != null }
        assertEquals(h.ctx.getString(R.string.setting_logs_delete_failed), org.robolectric.shadows.ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun aNewDayInALogGetsIrssisLineAndIsSkippedReadingBack() {
        val h = app { copy(loggingEnabled = true) }
        val yesterday = java.time.LocalDate.now().minusDays(1)
        val dir = java.io.File(java.io.File(h.ctx.filesDir, "logs"), h.vm.logs.networkDirName("Test")).apply { mkdirs() }
        java.io.File(dir, h.vm.logs.bufferFileName("#d")).writeText("$yesterday 10:00:00\t<bob> before\n")
        h.join("#d", "bob")
        h.hear(":bob!b@h PRIVMSG #d :after")
        fun log() = h.suspending { withContext(h.vm.logLane) { h.vm.logs.readTail("Test", "#d", 10, null) } }
        h.waitFor { log().any { "after" in it } }
        val lines = log()
        // After yesterday's last line and before today's first.
        val day = lines.indexOfFirst { it.startsWith("--- Day changed ") }
        assertTrue(lines.toString(), day == 1 && "before" in lines[0] && lines.drop(2).any { "after" in it })
        assertEquals(null, h.vm.parseLogLineToUiMessage(lines[day], 0L))
    }

    @Test
    fun withNothingKeptYetABufferOpensWithItsLog() {
        val h = app { copy(keepHistory = true) }
        val dir = java.io.File(java.io.File(h.ctx.filesDir, "logs"), h.vm.logs.networkDirName("Test")).apply { mkdirs() }
        java.io.File(dir, h.vm.logs.bufferFileName("#logged")).writeText("2026-01-02 10:00:00\t<bob> from the log\n")
        h.join("#logged", "bob")
        h.waitFor { h.lines("#logged").contains("from the log") }
    }

    /**
     * The join's own line can be kept before the buffer's history is read, on a busy phone; what
     * was kept this session isn't history from before, so the log is still read.
     */
    @Test
    fun aLineKeptJustNowDoesntHideTheLog() {
        val h = app { copy(keepHistory = true) }
        val dir = java.io.File(java.io.File(h.ctx.filesDir, "logs"), h.vm.logs.networkDirName("Test")).apply { mkdirs() }
        java.io.File(dir, h.vm.logs.bufferFileName("#fresh")).writeText("2026-01-02 10:00:00\t<bob> from the log\n")
        h.suspending {
            withContext(h.vm.historyLane) {
                h.vm.history.add(h.netId, "#fresh", UiMessage(id = 0, timeMs = System.currentTimeMillis(), from = null, text = "Now talking on #fresh"), event = true)
            }
        }
        h.join("#fresh", "bob")
        h.waitFor { h.lines("#fresh").contains("from the log") }
    }

    @Test
    fun pagingBackKeepsLinesThatShareAMoment() {
        val h = app { copy(keepHistory = true, maxScrollbackLines = 100) }
        val t = System.currentTimeMillis() - 3_600_000L
        h.suspending {
            withContext(h.vm.historyLane) {
                // 150 lines, the oldest 60 all in the same millisecond.
                for (i in 0 until 150) h.vm.history.add(h.netId, "#same", UiMessage(id = 0, timeMs = if (i < 60) t else t + i * 1000L, from = "bob", text = "line $i"))
            }
        }
        h.join("#same", "bob")
        val key = h.vm.bufKey(h.netId, "#same")
        // The newest 100 open it, or 99 when "Now talking" comes after them and the buffer's limit
        // of 100 lets the oldest go, as CI's runs show it can. Either way, all of 51 to 149.
        val newest = (51..149).map { "line $it" }
        try {
            h.waitFor { h.lines("#same").let { l -> l.count { it.startsWith("line ") } in 99..100 && l.containsAll(newest) } }
        } catch (e: IllegalStateException) {
            val got = h.lines("#same").filter { it.startsWith("line ") }.map { it.removePrefix("line ").toInt() }
            throw AssertionError("${got.size} lines: ${got.sorted()}; others: ${h.lines("#same").filterNot { it.startsWith("line ") }}", e)
        }
        // Asked again whenever nothing's loading: a request while the opening load is still
        // finishing is turned away, as it was on a slow machine.
        h.waitFor {
            if (h.buffer("#same")?.historyLoading == false) h.vm.loadOlderHistory(key)
            h.lines("#same").count { it.startsWith("line ") } == 150
        }
    }

    @Test
    fun goingToAnOldMomentLeavesNoGapToWhatsLoaded() {
        val h = app { copy(keepHistory = true, maxScrollbackLines = 100) }
        val then = System.currentTimeMillis() - 3_600_000L
        h.suspending {
            withContext(h.vm.historyLane) {
                for (i in 0 until 400) h.vm.history.add(h.netId, "#long", UiMessage(id = 0, timeMs = then + i * 1000L, from = "bob", text = "line $i"))
            }
        }
        h.join("#long", "bob")
        h.waitFor { h.lines("#long").contains("line 399") }
        assertTrue(h.lines("#long").none { it == "line 100" })
        // To line 120: everything from just before it to the newest is there, in order.
        // With its date: just after midnight, an hour ago was yesterday, and a time alone means today.
        val at = java.time.Instant.ofEpochMilli(then + 120_000L).atZone(java.time.ZoneId.systemDefault())
        h.vm.sendInput("/sb goto ${at.toLocalDate()} ${at.toLocalTime().withNano(0)}", h.vm.bufKey(h.netId, "#long"))
        h.waitFor { h.lines("#long").contains("line 120") }
        val kept = h.lines("#long").filter { it.startsWith("line ") }.map { it.removePrefix("line ").toInt() }
        assertEquals((kept.first()..399).toList(), kept)
        assertTrue(kept.first() <= 120)
    }

    @Test
    fun olderLinesCanBeAskedForFromAnywhere() {
        val h = app { copy(keepHistory = true, maxScrollbackLines = 100) }
        val then = System.currentTimeMillis() - 3_600_000L
        h.suspending {
            withContext(h.vm.historyLane) {
                for (i in 0 until 130) h.vm.history.add(h.netId, "#o", UiMessage(id = 0, timeMs = then + i * 1000L, from = "bob", text = "line $i"))
            }
        }
        h.join("#o", "bob")
        h.waitFor { h.lines("#o").contains("line 129") }
        h.vm.sendInput("/sb older", h.vm.bufKey(h.netId, "#o"))
        h.waitFor { h.lines("#o").contains("line 0") }
    }

    @Test
    fun searchInOneConversation() {
        val h = app { copy(keepHistory = true) }
        h.join("#a", "bob")
        h.join("#b", "bob")
        h.hear(":bob!b@h PRIVMSG #a :shared word here")
        h.hear(":bob!b@h PRIVMSG #b :shared word there")
        h.waitFor { h.kept("#a").isNotEmpty() && h.kept("#b").isNotEmpty() }
        h.vm.searchLogs("shared in:#b", LogSearchScope.NETWORK, h.vm.bufKey(h.netId, "#a"))
        h.waitFor { h.vm.logSearch.value.searched }
        val hits = h.vm.logSearch.value.hits
        assertEquals(hits.toString(), 1, hits.size)
        assertTrue("there" in hits[0].line)
    }

    @Test
    fun commandResultsAndTheServerBufferAreNotKept() {
        val h = app { copy(keepHistory = true) }
        h.hear(":srv NOTICE me :server says hi")
        h.vm.sendInput("/help", serverKey(h.netId))
        assertEquals(emptyList<String>(), h.kept("*server*"))
    }
}
