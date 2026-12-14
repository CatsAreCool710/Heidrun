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

import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A message of yours the server refuses is marked as not delivered, and the one it was. */
class VmUndeliveredTest : VmTest() {
    private fun VmHarness.say(text: String, where: String = "#c") = vm.sendInput(text, vm.bufKey(netId, where))

    private fun label(line: String) = line.substringAfter("label=").substringBefore(';').substringBefore(' ')

    private fun VmHarness.failed(where: String = "#c") = buffer(where)!!.messages.filter { it.failed }.map { it.text }

    @Test
    fun aRefusedMessageIsMarkedNotDelivered() {
        val h = app(caps = "echo-message labeled-response batch", echoes = false)
        h.join("#c", "bob")
        h.say("hello there")
        val sent = h.sent { it.endsWith("PRIVMSG #c :hello there") }
        h.hear("@label=${label(sent)} :srv 404 me #c :Cannot send to channel")
        h.waitFor { h.failed().isNotEmpty() }
        assertEquals(listOf("hello there"), h.failed())
    }

    @Test
    fun aRefusedMessageSoundsOnceItsSoundIsOn() {
        val h = app(caps = "echo-message labeled-response batch", echoes = false) {
            copy(appSoundsEnabled = true, appSoundsOff = appSoundsOff - AppSound.SEND_FAILED.toggle)
        }
        h.join("#c", "bob")
        h.say("hello there")
        h.hear("@label=${label(h.sent { it.endsWith(":hello there") })} :srv ACK")
        assertFalse(h.played(AppSound.SEND_FAILED))
        h.say("and again")
        h.hear("@label=${label(h.sent { it.endsWith(":and again") })} :srv 404 me #c :Cannot send to channel")
        h.waitFor { h.failed().isNotEmpty() }
        assertTrue(h.played(AppSound.SEND_FAILED))
    }

    @Test
    fun onlyTheNewestCopyOfARepeatedLineIsMarked() {
        val h = app(caps = "echo-message labeled-response batch", echoes = false)
        h.join("#c", "bob")
        h.say("again")
        h.hear("@label=${label(h.sent { it.endsWith(":again") })} :srv ACK")
        h.say("again")
        h.waitFor { h.server.pending().count { it.endsWith(":again") } == 2 }
        val second = h.server.pending().last { it.endsWith(":again") }
        h.hear("@label=${label(second)} :srv FAIL PRIVMSG CANNOT_SEND #c :No")
        h.waitFor { h.failed().isNotEmpty() }
        val mine = h.buffer("#c")!!.messages.filter { it.text == "again" }
        assertEquals(listOf(false, true), mine.map { it.failed })
    }

    @Test
    fun anAcceptedMessageIsntMarked() {
        val h = app(caps = "echo-message labeled-response batch", echoes = false)
        h.join("#c", "bob")
        h.say("fine")
        h.hear("@label=${label(h.sent { it.endsWith(":fine") })} :srv ACK")
        assertTrue(h.failed().isEmpty())
        assertFalse(h.buffer("#c")!!.messages.none { it.text == "fine" })
    }

    @Test
    fun sendAgainSendsALineThatStartsWithASlashAsText() {
        // Sent bold as "//quit is how you leave", it went as text; Send again mustn't run it.
        val h = app(caps = "echo-message labeled-response batch", echoes = false)
        h.join("#c", "bob")
        h.look("#c")
        val again = java.util.concurrent.CopyOnWriteArrayList<String>()
        val listening = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            h.vm.undelivered.collect { again += it.third }
        }
        h.say("\u0002//quit is how you leave")
        val sent = h.sent { it.endsWith("PRIVMSG #c :\u0002/quit is how you leave") }
        h.hear("@label=${label(sent)} :srv 404 me #c :Cannot send to channel")
        h.waitFor { again.isNotEmpty() }
        listening.cancel()
        assertEquals(listOf("\u0002//quit is how you leave"), again)
        // And as the message's own Send again builds it.
        assertEquals("\u0002//quit is how you leave", sendAgainLine("\u0002/quit is how you leave", isAction = false))
        assertEquals("/me /waves", sendAgainLine("/waves", isAction = true))
        h.say(again.single())
        h.waitFor { h.server.pending().count { it.endsWith("PRIVMSG #c :\u0002/quit is how you leave") } == 2 }
        assertTrue(h.server.pending().none { it.startsWith("QUIT") })
    }
}
