/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Capability negotiation as large networks do it: a CAP LS over several lines, CAP NEW and CAP DEL. */
class IrcClientCapsTest {

    private val harnesses = mutableListOf<IrcTestHarness>()

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    /** The harness waits for echo-message, so it comes in the last line. */
    private val wanted = listOf("server-time", "message-tags", "batch", "labeled-response", "away-notify", "account-tag", "echo-message")

    @Test
    fun aCapabilityListOverSeveralLinesIsReadWhole() {
        val h = IrcTestHarness(wanted.joinToString(" "), capsPerLine = 2).also { harnesses += it }
        for (c in wanted) assertTrue(c, h.client.hasCap(c))
        // Asked for once the list is complete, not line by line.
        val asked = h.server.capRequests.flatMap { it.substringAfter(':').split(' ') }
        assertEquals(wanted.sorted(), asked.filter { it.isNotBlank() }.sorted())
    }

    @Test
    fun aCapabilityOfferedLaterIsAskedForAndUsed() {
        val h = IrcTestHarness("echo-message server-time").also { harnesses += it }
        assertFalse(h.client.hasCap("away-notify"))
        h.server.offer("away-notify")
        h.await<IrcEvent.CapNew> { "away-notify" in it.caps }
        h.waitFor { h.client.hasCap("away-notify") }
        assertTrue("away-notify" in h.server.acknowledged())
    }

    @Test
    fun aCapabilityOfferedLaterThatIsntWantedIsntAskedFor() {
        val h = IrcTestHarness("echo-message").also { harnesses += it }
        val before = h.server.capRequests.size
        h.server.offer("example.org/unknown")
        h.await<IrcEvent.CapNew> { "example.org/unknown" in it.caps }
        h.sync("settled")
        assertEquals(before, h.server.capRequests.size)
        assertFalse(h.client.hasCap("example.org/unknown"))
    }

    @Test
    fun aCapabilityWithdrawnStopsBeingUsed() {
        val h = IrcTestHarness("echo-message server-time away-notify").also { harnesses += it }
        assertTrue(h.client.hasCap("away-notify"))
        h.server.withdraw("away-notify")
        h.await<IrcEvent.CapDel> { "away-notify" in it.caps }
        assertFalse(h.client.hasCap("away-notify"))
        assertTrue(h.client.hasCap("server-time"))
        // Offered again, it's asked for again.
        h.server.offer("away-notify")
        h.waitFor { h.client.hasCap("away-notify") }
    }
}
