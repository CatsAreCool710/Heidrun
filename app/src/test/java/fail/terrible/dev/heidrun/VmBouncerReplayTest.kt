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

/**
 * What a bouncer replays on connecting, as ZNC plays its buffer back: in a znc.in/playback batch,
 * each line with its time, your own lines among them, under the nick mask ZNC gives them.
 */
class VmBouncerReplayTest : VmTest() {
    /** ZNC from before echo-message: Heidrun shows its own copy of what you send. */
    private val caps = "batch server-time message-tags znc.in/playback"
    private val iso = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC)
    private var batches = 0

    /** A ZNC buffer playback of [target]: [lines], each (who, text), a second apart from [ago] seconds ago. */
    private fun playback(h: VmHarness, target: String, lines: List<Pair<String, String>>, ago: Long = 60) {
        val id = "p${++batches}"
        val start = java.time.Instant.now().minusSeconds(ago)
        h.server.send(":irc.znc.in BATCH +$id znc.in/playback $target")
        lines.forEachIndexed { i, (who, text) ->
            h.server.send("@batch=$id;time=${iso.format(start.plusSeconds(i.toLong()))} :$who!u@h PRIVMSG $target :$text")
        }
        h.hear(":irc.znc.in BATCH -$id")
    }

    /** The times ZNC's playback was asked to start from, in epoch seconds, first connection first. */
    private fun playedFrom(h: VmHarness) =
        h.server.pending().filter { it.startsWith("ZNC *playback PLAY * ") }.map { it.substringAfterLast(' ').toDouble() }

    @Test
    fun aPlaybackCutOffIsAskedForAgainFromWhereItStarted() {
        val h = app(caps = caps)
        h.join("#a", "bob")
        h.waitFor { playedFrom(h).isNotEmpty() }
        // #a is played, then the connection drops before the rest is: they're still to come.
        playback(h, "#a", listOf("bob" to "newest in a"))
        h.server.drop()
        h.waitFor(timeoutMs = 3 * TEST_TIMEOUT_MS) { playedFrom(h).size > 1 }
        assertEquals(playedFrom(h)[0], playedFrom(h)[1], 0.0)
    }

    @Test
    fun onceThePlaybackIsAllInTheNextStartsAfterIt() {
        val h = app(caps = caps)
        h.join("#a", "bob")
        h.waitFor { playedFrom(h).isNotEmpty() }
        val playedAt = System.currentTimeMillis() - 60_000
        playback(h, "#a", listOf("bob" to "newest in a"))
        // ZNC's answer to the PING sent after asking: all of the playback is in.
        h.hear(":srv PONG srv :$ZNC_PLAYED_TOKEN")
        h.server.drop()
        h.waitFor(timeoutMs = 3 * TEST_TIMEOUT_MS) { playedFrom(h).size > 1 }
        assertTrue(playedFrom(h).toString(), playedFrom(h)[1] * 1000 >= playedAt - 1_000)
    }

    @Test
    fun yourOwnLineReplayedIsntShownTwice() {
        val h = app(caps = caps)
        h.join("#c", "bob")
        h.vm.sendInput("hello there", h.vm.bufKey(h.netId, "#c"))
        h.waitFor { "hello there" in h.lines("#c") }
        // From a bouncer whose clock is five minutes behind, too far to match it by time.
        playback(h, "#c", listOf("me" to "hello there", "bob" to "hi"), ago = 300)
        h.waitFor { "hi" in h.lines("#c") }
        assertEquals(1, h.lines("#c").count { it == "hello there" })
    }

    @Test
    fun aLineOfYoursNotSentHereIsShown() {
        val h = app(caps = caps)
        h.join("#c", "bob")
        h.vm.sendInput("hello there", h.vm.bufKey(h.netId, "#c"))
        h.waitFor { "hello there" in h.lines("#c") }
        // Sent from another client attached to the same bouncer.
        playback(h, "#c", listOf("me" to "from my laptop", "me" to "hello there"))
        h.waitFor { "from my laptop" in h.lines("#c") }
        assertEquals(1, h.lines("#c").count { it == "hello there" })
    }

    private fun summary(h: VmHarness, lines: Int, conversations: Int): String {
        val res = h.ctx.resources
        return "*** " + h.ctx.getString(R.string.vm_replay_summary,
            res.getQuantityString(R.plurals.vm_replay_messages, lines, lines),
            res.getQuantityString(R.plurals.vm_replay_conversations, conversations, conversations))
    }

    @Test
    fun aReplayIsSummedUpOnceItsDone() {
        val h = app(caps = caps)
        h.join("#c", "bob")
        playback(h, "#c", listOf("bob" to "one", "bob" to "two"))
        playback(h, "bob", listOf("bob" to "psst"))
        // Once nothing more has come for a few seconds.
        h.waitFor(timeoutMs = TEST_TIMEOUT_MS + IrcViewModel.REPLAY_SUMMARY_QUIET_MS) { summary(h, 3, 2) in h.lines("*server*") }
    }

    @Test
    fun aReplayAfterADroppedConnectionSaysWhatEndedIt() {
        val h = app(caps = caps)
        h.join("#c", "bob")
        h.server.drop()
        // Registered again, as ZNC plays back only after that.
        val back = "*** " + h.ctx.getString(R.string.vm_reconnected)
        h.waitFor(timeoutMs = 3 * TEST_TIMEOUT_MS) { back in h.lines("#c") }
        playback(h, "#c", listOf("bob" to "while you were out"))
        val previous = "*** " + h.ctx.getString(R.string.vm_replay_previous_disconnect, h.ctx.getString(R.string.vm_status_disconnected))
        h.waitFor(timeoutMs = TEST_TIMEOUT_MS + IrcViewModel.REPLAY_SUMMARY_QUIET_MS) { previous in h.lines("*server*") }
        assertTrue(summary(h, 1, 1) in h.lines("*server*"))
    }

    // A bouncer that replays without a batch, oldest first, each line with its time: every line
    // is then the newest seen, so how old it is goes by the server's clock.

    /** A server with server-time and no playback batches. */
    private val timeCaps = "server-time message-tags"

    private fun stamp(msAgo: Long) = iso.format(java.time.Instant.now().minusMillis(msAgo))

    /** The server's clock, said on a PING, [msBehind] behind the phone's. */
    private fun VmHarness.serverClock(msBehind: Long = 0) = hear("@time=${stamp(msBehind)} PING :clock")

    /** Missed lines from alice, oldest first, from 40 minutes ago, [msBehind] more by the phone's clock. */
    private fun VmHarness.replayOldestFirst(msBehind: Long = 0) {
        val lines = listOf("PRIVMSG #c :me: first missed", "PRIVMSG me :a private word missed", "PRIVMSG #c :me: last missed")
        lines.forEachIndexed { i, l -> server.send("@time=${stamp(msBehind + (40 - i) * 60_000L)} :alice!a@h $l") }
        hear(":srv NOTICE me :replayed")
        // Held while each buffer's log is read, then shown.
        waitFor { lines("#c").any { "last missed" in it } && lines("alice").any { "a private word missed" in it } }
    }

    private val missed = listOf("first missed", "a private word missed", "last missed")

    private fun VmHarness.log(buffer: String): List<String> = suspending {
        withContext(vm.logLane) { vm.logs.readTail("Test", buffer, 50, null) }
    }

    @Test
    fun aReplayOldestFirstWithoutABatchDoesntNotifyAndIsLogged() {
        val h = app(caps = timeCaps) { copy(loggingEnabled = true) }
        h.join("#c", "alice")
        h.serverClock()
        h.background()
        h.replayOldestFirst()
        assertTrue(h.notifications().toString(), h.notifications().none { n -> missed.any { it in n } })
        h.waitFor { h.log("#c").any { "last missed" in it } && h.log("alice").any { "a private word missed" in it } }
        assertTrue(h.log("#c").any { "first missed" in it })
        // A live mention after it still notifies.
        h.hear("@time=${stamp(0)} :alice!a@h PRIVMSG #c :me: are you back")
        assertTrue(h.notifications().toString(), h.notifications().any { "are you back" in it })
    }

    @Test
    fun aReplayOldestFirstWithoutABatchIsntReadOrSounded() {
        val h = app(caps = timeCaps) { copy(appSoundsEnabled = true) }
        h.join("#c", "alice")
        h.serverClock()
        h.look("#c")
        h.newSpeech(); h.clearSounds()
        h.replayOldestFirst()
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { s -> missed.any { it in s } })
        for (sound in listOf(AppSound.MESSAGE, AppSound.MENTION, AppSound.PRIVATE)) assertFalse(sound.name, h.played(sound))
        // A live mention after it is read and sounds.
        h.hear("@time=${stamp(0)} :alice!a@h PRIVMSG #c :me: are you back")
        assertTrue(h.newSpeech().any { "are you back" in it })
        assertTrue(h.played(AppSound.MENTION))
    }

    @Test
    fun withThePhonesClockAnHourFastLiveLinesStillNotify() {
        val h = app(caps = timeCaps)
        h.join("#c", "alice")
        h.background()
        val hour = 3_600_000L
        // Before the server's clock is known, by the phone's every line looks an hour old.
        h.hear("@time=${stamp(hour)} :alice!a@h PRIVMSG me :before the clock")
        // Held while the new conversation's log is read.
        h.waitFor { h.notifications().any { "before the clock" in it } }
        h.serverClock(msBehind = hour)
        h.hear("@time=${stamp(hour)} :alice!a@h PRIVMSG #c :me: after the clock")
        assertTrue(h.notifications().toString(), h.notifications().any { "after the clock" in it })
        h.replayOldestFirst(msBehind = hour)
        assertTrue(h.notifications().toString(), h.notifications().none { n -> missed.any { it in n } })
    }
}
