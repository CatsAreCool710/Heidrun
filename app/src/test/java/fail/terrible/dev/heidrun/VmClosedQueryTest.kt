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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Private conversations closed here stay closed when a server or bouncer such as soju or ergo
 * lists the conversations it holds history for (CHATHISTORY TARGETS), as it does on every
 * reconnect, or replays old lines, as ZNC's playback does: one comes back only when someone
 * writes after it was closed. A live line always brings it back.
 */
class VmClosedQueryTest : VmTest() {
    private fun soju() = app(caps = "echo-message batch server-time draft/chathistory")
    private fun znc() = app(caps = "echo-message batch message-tags server-time znc.in/playback znc.in/self-message")
    private fun VmHarness.key(name: String) = vm.bufKey(netId, name)
    private fun VmHarness.isOpen(name: String) = key(name) in vm.state.value.buffers
    private fun VmHarness.listed(name: String, time: String) = hear(":srv CHATHISTORY TARGETS $name timestamp=$time")

    @Test
    fun theMostRecentlyActiveConversationsAreAskedFor() {
        // The limit counts from the first bound, so now goes first, or soju lists the oldest.
        val h = soju()
        h.waitFor { h.server.pending().any { it.startsWith("CHATHISTORY TARGETS ") } }
        val bounds = Regex("timestamp=(\\S+)").findAll(h.server.pending().first { it.startsWith("CHATHISTORY TARGETS ") })
            .map { java.time.Instant.parse(it.groupValues[1]) }.toList()
        assertTrue(bounds.toString(), bounds[0] > bounds[1])
    }

    /** bob's [time] line, replayed in a batch of [type]. */
    private fun VmHarness.replayed(type: String, time: String) {
        hear(":srv BATCH +r1 $type bob")
        hear("@batch=r1;time=$time :bob!b@h PRIVMSG me :old")
        hear(":srv BATCH -r1")
    }

    /** bob writes at [time], then the conversation is closed. */
    private fun VmHarness.closedAfter(time: String) {
        hear("@time=$time :bob!b@h PRIVMSG me :hi")
        assertTrue(isOpen("bob"))
        vm.finishClose(key("bob"), deleteHistory = false, parted = false)
        assertFalse(isOpen("bob"))
    }

    @Test
    fun aClosedQueryIsntReopenedForWhatWasAlreadyThere() {
        val h = soju()
        h.closedAfter("2026-12-01T10:00:00.000Z")
        h.listed("bob", "2026-12-01T10:00:00.000Z")
        assertFalse(h.isOpen("bob"))
        h.listed("bob", "2026-11-30T09:00:00.000Z")
        assertFalse(h.isOpen("bob"))
    }

    @Test
    fun aClosedQueryComesBackWhenSomeoneWritesAfter() {
        val h = soju()
        h.closedAfter("2026-12-01T10:00:00.000Z")
        h.listed("bob", "2026-12-01T10:00:01.000Z")
        h.waitFor { h.askedAfterTheClose() != null }
        h.replayed("chathistory", "2026-12-01T10:00:01.000Z")
        assertTrue(h.isOpen("bob"))
        assertTrue(h.lines("bob").any { "old" in it })
    }

    /** The request for what bob wrote after his conversation was closed. */
    private fun VmHarness.askedAfterTheClose() = server.pending().firstOrNull { it.contains("CHATHISTORY AFTER bob ") }

    @Test
    fun aClosedQueryListedLaterThanItsLastMessageStaysClosed() {
        // soju's file store lists when the log file was last written, later than the message in it.
        val h = soju()
        h.closedAfter("2026-12-01T10:00:00.000Z")
        h.listed("bob", "2026-12-01T10:00:30.000Z")
        assertFalse(h.isOpen("bob"))
        h.waitFor { h.askedAfterTheClose() != null }
        assertTrue(h.askedAfterTheClose(), h.askedAfterTheClose()!!.contains("timestamp=2026-12-01T10:00:00.000Z"))
        // Asked for what came after, it can give the last message again.
        h.replayed("chathistory", "2026-12-01T10:00:00.000Z")
        assertFalse(h.isOpen("bob"))
    }

    @Test
    fun aClosedQueryWithNothingAfterTheCloseStaysClosed() {
        val h = soju()
        h.closedAfter("2026-12-01T10:00:00.000Z")
        h.listed("bob", "2026-12-01T10:00:30.000Z")
        h.waitFor { h.askedAfterTheClose() != null }
        h.hear(":srv BATCH +r2 chathistory bob")
        h.hear(":srv BATCH -r2")
        assertFalse(h.isOpen("bob"))
        // What he writes now opens it.
        h.hear(":bob!b@h PRIVMSG me :hello again")
        assertTrue(h.isOpen("bob"))
    }

    @Test
    fun theCloseIsRememberedByTheServersTime() {
        val h = soju()
        h.closedAfter("2026-12-01T10:00:00.000Z")
        assertEquals(java.time.Instant.parse("2026-12-01T10:00:00.000Z").toEpochMilli(), h.vm.channelPrefsFor(h.key("bob")).closedAtMs)
    }

    @Test
    fun aQueryNeverClosedOpensAsBefore() {
        val h = soju()
        h.listed("carol", "2026-12-01T10:00:00.000Z")
        assertTrue(h.isOpen("carol"))
    }

    @Test
    fun zncPlaybackFromBeforeTheCloseDoesntReopenIt() {
        val h = znc()
        h.closedAfter("2026-12-01T10:00:00.000Z")
        h.replayed("znc.in/playback", "2026-11-30T09:00:00.000Z")
        h.replayed("znc.in/playback", "2026-12-01T10:00:00.000Z")
        assertFalse(h.isOpen("bob"))
    }

    @Test
    fun zncPlaybackFromAfterTheCloseReopensIt() {
        val h = znc()
        h.closedAfter("2026-12-01T10:00:00.000Z")
        h.replayed("znc.in/playback", "2026-12-01T10:00:01.000Z")
        assertTrue(h.isOpen("bob"))
    }

    @Test
    fun chathistoryReplayFromBeforeTheCloseDoesntReopenIt() {
        val h = soju()
        h.closedAfter("2026-12-01T10:00:00.000Z")
        h.replayed("chathistory", "2026-11-30T09:00:00.000Z")
        assertFalse(h.isOpen("bob"))
    }

    @Test
    fun aLiveLineReopensItThoughStampedBeforeTheClose() {
        // Clocks a few seconds apart: bob's live line is stamped just before the close.
        val now = java.time.Instant.now()
        val h = znc()
        h.closedAfter(now.plusSeconds(5).toString())
        h.hear("@time=${now.plusSeconds(2)} :bob!b@h PRIVMSG me :now")
        assertTrue(h.isOpen("bob"))
    }

    @Test
    fun aServerWhoseClockIsSlowStillHasItsReplyReopenIt() {
        // The server's clock is 90 s behind the phone's. With no echo of it, your own line has
        // only the phone's time, which is ahead of anything the server stamps for a while yet.
        val now = java.time.Instant.now()
        val h = app(caps = "batch server-time draft/chathistory")
        h.hear("@time=${now.minusSeconds(90)} :bob!b@h PRIVMSG me :hi")
        h.vm.sendInput("hello", h.key("bob"))
        h.waitFor { h.vm.state.value.buffers[h.key("bob")]?.messages?.any { it.text == "hello" } == true }
        h.vm.finishClose(h.key("bob"), deleteHistory = false, parted = false)
        // bob answers 30 s after the close, by the server's clock.
        h.listed("bob", now.minusSeconds(60).toString())
        h.waitFor { h.askedAfterTheClose() != null }
        h.replayed("chathistory", now.minusSeconds(60).toString())
        assertTrue(h.isOpen("bob"))
    }

    @Test
    fun aClosedChannelStaysClosedWhenSomethingIsSaidBeforeThePartIsConfirmed() {
        val h = app()
        h.join("#c", "bob")
        // The server says nothing to the part yet, so a line can arrive before its answer.
        h.server.mute = true
        h.vm.finishClose(h.key("#c"), deleteHistory = false, parted = false)
        h.hear(":bob!b@h PRIVMSG #c :still talking")
        assertEquals(null, h.buffer("#c"))
        h.server.mute = false
        h.hear(":me!u@h PART #c")
        assertEquals(null, h.buffer("#c"))
        // Joined again, it's a channel like any other.
        h.join("#c", "bob")
        h.hear(":bob!b@h PRIVMSG #c :welcome back")
        assertTrue(h.lines("#c").any { "welcome back" in it })
    }
}
