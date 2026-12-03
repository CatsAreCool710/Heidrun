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
 * Private conversations closed here stay closed when a bouncer such as soju lists the
 * conversations it holds history for (CHATHISTORY TARGETS), as it does on every reconnect:
 * one comes back only when its latest line is newer than when it was closed.
 */
class VmClosedQueryTest : VmTest() {
    private fun soju() = app(caps = "echo-message batch server-time draft/chathistory")
    private fun VmHarness.key(name: String) = vm.bufKey(netId, name)
    private fun VmHarness.isOpen(name: String) = key(name) in vm.state.value.buffers
    private fun VmHarness.listed(name: String, time: String) = hear(":srv CHATHISTORY TARGETS $name timestamp=$time")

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
}
