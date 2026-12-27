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

/** Mark me back when I talk: what counts as talking, and what leaves you away. */
class VmBackByTalkingTest : VmTest() {
    /** #c, which bob is in, on screen, away for lunch. */
    private fun awayApp(settings: UiSettings.() -> UiSettings = { copy(away = AwayChoices(backWhenTalking = true)) }): VmHarness {
        val h = app(caps = "echo-message message-tags", settings = settings)
        h.join("#c", "bob")
        h.look("#c")
        h.type("/away lunch")
        h.waitFor { h.vm.awayMessages[h.netId] == "lunch" }
        return h
    }

    private fun VmHarness.key(name: String) = vm.bufKey(netId, name)
    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendUserInput(line, key(where))

    /** What was sent of [AWAY] and messages, in order. */
    private fun VmHarness.sentLines() = allSent().map { it.substringAfter("@").let { l -> if (l != it) l.substringAfter(' ') else l } }
        .filter { it.startsWith("AWAY") || it.startsWith("PRIVMSG") }

    @Test
    fun aMessageMarksYouBackFirst() {
        val h = awayApp()
        h.type("hello")
        h.waitFor { h.netId !in h.vm.awayMessages }
        h.type("again")
        h.waitFor { h.sentLines().any { it.endsWith("again") } }
        assertEquals(listOf("AWAY :lunch", "AWAY", "PRIVMSG #c :hello", "PRIVMSG #c :again"), h.sentLines())
    }

    @Test
    fun anActionAndAReplyDoToo() {
        val h = awayApp()
        h.type("/me waves")
        h.waitFor { h.sentLines().count { it == "AWAY" } == 1 && h.netId !in h.vm.awayMessages }
        h.type("/away tea")
        h.waitFor { h.vm.awayMessages[h.netId] == "tea" }
        // As from a notification.
        h.vm.sendToBuffer(h.netId, "bob", "yes")
        h.waitFor { h.sentLines().count { it == "AWAY" } == 2 }
        assertEquals("PRIVMSG bob :yes", h.sentLines().last())
    }

    @Test
    fun commandsServicesAndScriptsLeaveYouAway() {
        val h = awayApp()
        h.type("/msg bob hi")
        h.vm.ensureBuffer(h.key("NickServ"))
        h.type("help", "NickServ")
        h.vm.sendInput("from a script", h.key("#c"))
        h.waitFor { h.sentLines().size == 4 }
        assertEquals(listOf("AWAY :lunch"), h.sentLines().filter { it.startsWith("AWAY") })
        assertEquals("lunch", h.vm.awayMessages[h.netId])
    }

    @Test
    fun awayForDoNotDisturbLasts() {
        val h = app { copy(away = AwayChoices(backWhenTalking = true)) }
        h.join("#c", "bob")
        h.look("#c")
        h.vm.setDnd(DND_UNTIL_OFF, away = true)
        h.waitFor { h.netId in h.vm.awayMessages }
        h.type("hello")
        h.waitFor { h.sentLines().any { it.endsWith("hello") } }
        assertTrue(h.sentLines().toString(), "AWAY" !in h.sentLines())
        h.vm.setDnd(null)
        h.waitFor { "AWAY" in h.sentLines() }
    }

    @Test
    fun offByDefault() {
        val h = awayApp { this }
        h.type("hello")
        h.waitFor { h.sentLines().any { it.endsWith("hello") } }
        assertTrue(h.sentLines().toString(), "AWAY" !in h.sentLines())
    }
}
