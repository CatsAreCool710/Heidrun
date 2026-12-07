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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A notice written to you and replayed later, by a server or bouncer such as soju, ergo or ZNC, goes
 * to the conversation with its sender or the server buffer: not to a channel its text names, nor
 * the buffer on screen, where its old time put it among today's lines. A live one goes where it
 * did, and one from before its sender's conversation was closed here stays closed.
 */
class VmReplayedNoticeTest : VmTest() {
    private fun soju() = app(caps = "echo-message batch server-time draft/chathistory")
    private fun VmHarness.isOpen(name: String) = vm.bufKey(netId, name) in vm.state.value.buffers

    /** ChanServ's notice to you at [time], replayed in a chathistory batch. */
    private fun VmHarness.replayed(time: String, text: String = "storm added to #c AOP list.") {
        hear(":srv BATCH +r1 chathistory ChanServ")
        hear("@batch=r1;time=$time :ChanServ!s@services NOTICE me :$text")
        hear(":srv BATCH -r1")
    }

    @Test
    fun aReplayedNoticeNamingAChannelGoesToTheServerBuffer() {
        val h = soju()
        h.join("#c")
        h.look("#c")
        h.replayed("2026-12-02T22:31:49.000Z")
        h.waitFor { h.lines("*server*").any { "AOP" in it } }
        assertFalse(h.lines("#c").any { "AOP" in it })
    }

    @Test
    fun ergosReplayToYourOwnNickGoesToTheServerBuffer() {
        // ergo replays what an always-on client missed in a batch named for your own nick.
        val h = soju()
        h.join("#c")
        h.look("#c")
        h.hear(":srv BATCH +r1 chathistory me")
        h.hear("@batch=r1;time=2026-12-02T22:31:49.000Z :ChanServ!s@services NOTICE me :storm added to #c AOP list.")
        h.hear(":srv BATCH -r1")
        h.waitFor { h.lines("*server*").any { "AOP" in it } }
        assertFalse(h.lines("#c").any { "AOP" in it })
    }

    @Test
    fun zncsHeldNoticeWithNoBatchGoesToTheServerBuffer() {
        // ZNC without the playback module sends the notices it held for you with no batch.
        val h = app(caps = "batch server-time")
        h.join("#c")
        h.look("#c")
        h.hear("@time=2026-12-02T22:31:49.000Z :ChanServ!s@services NOTICE me :storm added to #c AOP list.")
        h.waitFor { h.lines("*server*").any { "AOP" in it } }
        assertFalse(h.lines("#c").any { "AOP" in it })
    }

    @Test
    fun aLiveNoticeNamingAChannelStillGoesThere() {
        val h = soju()
        h.join("#c")
        h.hear(":ChanServ!s@services NOTICE me :storm added to #c AOP list.")
        h.waitFor { h.lines("#c").any { "AOP" in it } }
    }

    @Test
    fun aPersonsNoticeNamingAChannelIsntPutInIt() {
        // Only a service's, or one that starts with the channel in brackets as a bot's welcome does.
        val h = soju()
        h.join("#c")
        // On screen, so where a notice with nowhere else to go is put.
        h.join("#d")
        h.look("#d")
        h.hear(":bob!b@h NOTICE me :come to #c and see")
        h.hear(":greeter!g@h NOTICE me :[#c] Welcome, read the rules")
        h.waitFor { h.lines("#c").any { "Welcome" in it } }
        assertFalse(h.lines("#c").any { "come to" in it })
        h.waitFor { h.lines("#d").any { "come to" in it } }
    }

    @Test
    fun aReplayedNoticeGoesToTheConversationWithItsSender() {
        val h = soju()
        h.join("#c")
        h.hear(":ChanServ!s@services PRIVMSG me :hello")
        assertTrue(h.isOpen("ChanServ"))
        h.replayed("2026-12-02T22:31:49.000Z")
        h.waitFor { h.lines("ChanServ").any { "AOP" in it } }
        assertFalse(h.lines("#c").any { "AOP" in it })
    }

    @Test
    fun aReplayedNoticeFromBeforeTheCloseStaysClosed() {
        val h = soju()
        h.hear("@time=2026-12-03T10:00:00.000Z :ChanServ!s@services PRIVMSG me :hello")
        h.vm.finishClose(h.vm.bufKey(h.netId, "ChanServ"), deleteHistory = false, parted = false)
        h.replayed("2026-12-02T22:31:49.000Z")
        // One from after the close, waited for, so the first would have landed by now.
        h.replayed("2026-12-03T10:00:01.000Z", "storm removed from #c AOP list.")
        h.waitFor { h.lines("*server*").any { "removed" in it } }
        assertFalse(h.isOpen("ChanServ"))
        assertFalse(h.vm.state.value.buffers.values.any { b -> b.messages.any { "added" in it.text } })
    }

    @Test
    fun aReplayedNoticeFromAfterTheCloseIsShown() {
        val h = soju()
        h.hear("@time=2026-12-03T10:00:00.000Z :ChanServ!s@services PRIVMSG me :hello")
        h.vm.finishClose(h.vm.bufKey(h.netId, "ChanServ"), deleteHistory = false, parted = false)
        h.replayed("2026-12-03T10:00:01.000Z")
        h.waitFor { h.lines("*server*").any { "AOP" in it } }
    }
}
