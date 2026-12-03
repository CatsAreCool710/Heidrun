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
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Read markers (draft/read-marker): where you've read to, sent as you leave, and read elsewhere. */
class VmReadMarkerTest : VmTest() {
    /** A few seconds from now, as a server's time tag, on a .999 so a dropped fraction shows. */
    private val base = (System.currentTimeMillis() / 1000 + 5) * 1000 + 999
    private fun at(seconds: Int): String = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
        .withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(base + seconds * 1000L))

    private fun withMarkers(): VmHarness {
        val h = app(caps = "echo-message server-time draft/read-marker")
        h.join("#c", "me", "bob")
        h.join("#d", "me", "bob")
        return h
    }

    private fun VmHarness.markReads(target: String) = server.pending().filter { it.startsWith("MARKREAD $target ") }
    private fun VmHarness.unread(name: String) = buffer(name)?.unread ?: -1

    @Test
    fun leavingSendsTheTimeOfTheLastMessageExactly() {
        val h = withMarkers()
        h.look("#c")
        h.hear("@time=${at(0)} :bob!b@h PRIVMSG #c :one")
        // A line of Heidrun's own has no server time to quote.
        h.vm.sendInput("/echo a note", h.vm.bufKey(h.netId, "#c"))
        h.waitFor { h.lines("#c").any { "a note" in it } }
        h.look("#d")
        h.sent { it == "MARKREAD #c timestamp=${at(0)}" }
        h.hear(":srv NOTICE me :settled")
        assertEquals("MARKREAD #c timestamp=${at(0)}", h.markReads("#c").last())
    }

    @Test
    fun leavingAgainWithNothingNewSendsNothing() {
        val h = withMarkers()
        h.look("#c")
        h.hear("@time=${at(0)} :bob!b@h PRIVMSG #c :one")
        h.look("#d")
        h.sent { it == "MARKREAD #c timestamp=${at(0)}" }
        val before = h.markReads("#c").size
        h.look("#c")
        h.look("#d")
        h.hear(":srv NOTICE me :settled")
        assertEquals(before, h.markReads("#c").size)
    }

    @Test
    fun readElsewhereClearsUnread() {
        val h = withMarkers()
        h.look("#d")
        h.hear("@time=${at(0)} :bob!b@h PRIVMSG #c :one")
        h.hear("@time=${at(1)} :bob!b@h PRIVMSG #c :two")
        h.waitFor { h.unread("#c") >= 2 }
        h.hear(":me!u@h MARKREAD #c timestamp=${at(1)}")
        h.waitFor { h.unread("#c") == 0 }
    }

    @Test
    fun anOlderMarkerDoesntMoveItBack() {
        val h = withMarkers()
        h.look("#d")
        h.hear("@time=${at(0)} :bob!b@h PRIVMSG #c :one")
        h.hear(":me!u@h MARKREAD #c timestamp=${at(0)}")
        h.hear(":me!u@h MARKREAD #c timestamp=${at(-3600)}")
        h.hear(":me!u@h MARKREAD #c timestamp=*")
        assertEquals(at(0), h.buffer("#c")?.lastReadTimestamp)
    }
}
