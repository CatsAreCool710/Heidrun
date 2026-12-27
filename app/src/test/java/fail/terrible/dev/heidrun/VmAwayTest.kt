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

import android.os.SystemClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How long people, and you, have been away: said when it's known, left out when it isn't. */
class VmAwayTest : VmTest() {
    private val minute = 60_000L

    /** #c, which bob and carol are in, on screen, on a server that says when things happened. */
    private fun awayApp(): VmHarness {
        val h = app(caps = "echo-message server-time message-tags away-notify")
        h.join("#c", "bob", "carol")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.look("#c")
        return h
    }

    private fun VmHarness.type(line: String) = vm.sendInput(line, vm.bufKey(netId, "#c"))

    /** [line], stamped [minutesAgo] by the server. */
    private fun VmHarness.hearFrom(minutesAgo: Long, line: String) =
        hear("@time=${java.time.Instant.ofEpochMilli(System.currentTimeMillis() - minutesAgo * minute)} $line")

    private fun VmHarness.said(text: String) = assertTrue(lines("#c").takeLast(6).toString(), text in lines("#c"))

    @Test
    fun comingBackSaysHowLongTheyWereAway() {
        val h = awayApp()
        h.hearFrom(25, ":bob!b@h AWAY :lunch")
        // A new away message isn't going away again.
        h.hearFrom(10, ":bob!b@h AWAY :long lunch")
        h.hearFrom(0, ":bob!b@h AWAY")
        h.said("* bob is back (away for 25 minutes)")
    }

    @Test
    fun aNewNickKeepsTheTime() {
        val h = awayApp()
        h.hearFrom(125, ":bob!b@h AWAY :lunch")
        h.hearFrom(60, ":bob!b@h NICK robert")
        h.hearFrom(0, ":robert!b@h AWAY")
        h.said("* robert is back (away for 2 hours, 5 minutes)")
        assertTrue(h.vm.state.value.connections[h.netId]!!.awaySince.isEmpty())
    }

    @Test
    fun someoneAlreadyAwayHasNoTime() {
        val h = awayApp()
        // The server says someone who joins already away is away, just after their join.
        h.hearFrom(0, ":eve!e@h JOIN #c")
        h.hearFrom(0, ":eve!e@h AWAY :asleep")
        assertTrue("eve" in h.vm.state.value.connections[h.netId]!!.awayNicks)
        assertNull(h.vm.awayFor(h.netId, "eve"))
        h.hearFrom(0, ":eve!e@h AWAY")
        h.said("* eve is back")
    }

    @Test
    fun leavingForgetsTheTime() {
        val h = awayApp()
        h.hearFrom(25, ":bob!b@h AWAY :lunch")
        assertEquals("25 minutes", h.vm.awayFor(h.netId, "bob"))
        h.hearFrom(0, ":bob!b@h QUIT :bye")
        assertNull(h.vm.awayFor(h.netId, "bob"))
    }

    @Test
    fun losingTheConnectionForgetsTheTimes() {
        val h = awayApp()
        h.hearFrom(25, ":bob!b@h AWAY :lunch")
        h.vm.cleanupNetworkMaps(h.netId)
        assertNull(h.vm.awayFor(h.netId, "bob"))
        assertTrue(h.vm.state.value.connections[h.netId]!!.awayNicks.isEmpty())
    }

    @Test
    fun theirAwayMessageSaysHowLongSoFar() {
        val h = awayApp()
        h.hearFrom(25, ":bob!b@h AWAY :lunch")
        h.hear(":srv 301 me bob :lunch")
        h.hear(":srv 301 me carol :gone")
        val shown = h.vm.state.value.buffers.values.flatMap { b -> b.messages.map { it.text } }
        assertTrue(shown.toString(), shown.any { it.endsWith("bob is away: lunch (for 25 minutes)") })
        assertTrue(shown.toString(), shown.any { it.endsWith("carol is away: gone") })
    }

    @Test
    fun awaylistSaysWhoAndForHowLong() {
        val h = awayApp()
        h.type("/awaylist")
        h.waitFor { h.lines("#c").any { it == "*** No one in #c is away, as far as the server has said." } }
        h.hearFrom(0, ":eve!e@h JOIN #c")
        h.hearFrom(0, ":eve!e@h AWAY :*")
        h.hearFrom(25, ":carol!c@h AWAY :lunch")
        h.hearFrom(3 * 24 * 60 + 65, ":bob!b@h AWAY :*")
        h.type("/awaylist")
        h.waitFor { "eve" in h.lines("#c") .last() }
        assertEquals(
            listOf("*** Away in #c: 3", "*** bob (3 days, 1 hour)", "*** carol (25 minutes): lunch", "*** eve"),
            h.lines("#c").takeLast(4),
        )
        // From elsewhere, by naming it.
        h.vm.sendInput("/awaylist #c", h.vm.bufKey(h.netId, "*server*"))
        h.waitFor { "*** Away in #c: 3" in h.lines("*server*") }
        h.type("/awaylist #elsewhere")
        h.waitFor { h.lines("#c").any { it == "*** Usage: /awaylist [#channel], for a channel you're in" } }
    }

    @Test
    fun comingBackYourselfSaysHowLongYouWereAway() {
        val h = awayApp()
        h.type("/away lunch")
        h.waitFor { h.vm.awayMessages[h.netId] == "lunch" }
        h.vm.ownAwaySince[h.netId] = SystemClock.elapsedRealtime() - 25 * minute
        h.type("/away long lunch")
        h.waitFor { h.vm.awayMessages[h.netId] == "long lunch" }
        h.type("/back")
        h.waitFor { h.netId !in h.vm.awayMessages }
        h.hear(":srv 305 me :You are no longer marked as being away")
        val text = "*** You were away for 25 minutes."
        assertEquals(1, h.lines("*server*").count { it == text })
        // Back already, so there's no time to say.
        h.hear(":srv 305 me :You are no longer marked as being away")
        assertEquals(1, h.lines("*server*").count { "You were away for" in it })
        assertFalse(h.netId in h.vm.ownAwaySince)
    }
}
