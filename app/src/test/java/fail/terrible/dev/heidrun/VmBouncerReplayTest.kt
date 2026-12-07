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
}
