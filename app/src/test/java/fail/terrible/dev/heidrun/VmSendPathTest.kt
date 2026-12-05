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

/** Sending what you type: lines over IRCv3 multiline as one message, and the Caps Lock check. */
class VmSendPathTest : VmTest() {
    @Test
    fun severalLinesGoAsOneBatchAndShowAsOneMessage() {
        val h = app(caps = "echo-message batch draft/multiline=max-bytes=4096,max-lines=24", echoes = false)
        h.join("#c", "bob")
        h.vm.sendInput("first\nsecond", h.vm.bufKey(h.netId, "#c"))
        val open = h.sent { it.startsWith("BATCH +") }
        val ref = open.substringAfter("BATCH +").substringBefore(' ')
        assertEquals("BATCH +$ref draft/multiline #c", open)
        h.sent { it == "BATCH -$ref" }
        assertEquals(
            listOf("@batch=$ref PRIVMSG #c :first", "@batch=$ref PRIVMSG #c :second"),
            h.server.pending().filter { "PRIVMSG #c" in it },
        )
        val mine = h.buffer("#c")!!.messages.filter { it.from == "me" }
        assertEquals(listOf("first\nsecond"), mine.map { it.text })
    }

    @Test
    fun withoutMultilineEachLineGoesOnItsOwn() {
        val h = app(echoes = false)
        h.join("#c", "bob")
        h.vm.sendInput("first\nsecond", h.vm.bufKey(h.netId, "#c"))
        h.sent { it == "PRIVMSG #c :second" }
        assertEquals(listOf("PRIVMSG #c :first", "PRIVMSG #c :second"), h.server.pending().filter { "PRIVMSG #c" in it })
        assertTrue(h.server.pending().none { it.startsWith("BATCH") })
    }

    @Test
    fun capitalsTypedInTheBoxAreQueried() {
        val h = app()
        h.join("#c", "bob")
        h.newSpeech()
        h.vm.sendUserInput("WHERE IS EVERYONE", h.vm.bufKey(h.netId, "#c"))
        h.sent { it == "PRIVMSG #c :WHERE IS EVERYONE" }
        h.waitFor { h.newSpeech().any { "Caps Lock" in it } }

        // Not for a short word in capitals, nor for what a script or button sends.
        h.vm.sendUserInput("OK", h.vm.bufKey(h.netId, "#c"))
        h.vm.sendInput("ALL CAPS FROM A SCRIPT", h.vm.bufKey(h.netId, "#c"))
        h.sent { it == "PRIVMSG #c :ALL CAPS FROM A SCRIPT" }
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.newSpeech().none { "Caps Lock" in it })
    }

    @Test
    fun theCapsLockCheckCanBeSwitchedOff() {
        val h = app { copy(capsLockCheck = false) }
        h.join("#c", "bob")
        h.newSpeech()
        h.vm.sendUserInput("WHERE IS EVERYONE", h.vm.bufKey(h.netId, "#c"))
        h.sent { it == "PRIVMSG #c :WHERE IS EVERYONE" }
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.newSpeech().none { "Caps Lock" in it })
    }
}
