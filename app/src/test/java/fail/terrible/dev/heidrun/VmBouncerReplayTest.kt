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

import org.junit.Assert.assertEquals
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
}
