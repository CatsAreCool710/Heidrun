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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Socket

/**
 * A DCC chat Heidrun offers: bob connects to it, and lines go both ways, actions too, until one
 * side ends it.
 */
class VmDccChatTest : VmTest() {
    private var bob: Socket? = null
    @After fun hangUp() { runCatching { bob?.close() } }

    private fun dcc() = app(settings = { copy(dccEnabled = true, dccSendMode = DccSendMode.ACTIVE, dccIncomingPortMin = 42_200, dccIncomingPortMax = 42_300) })

    private val VmHarness.chat get() = "DCCCHAT:bob"

    /** Offers bob a chat and has him connect; his connection. */
    private fun VmHarness.chatWithBob(): Socket {
        vm.startDccChatFlow("bob", netIdArg = netId)
        val offer = sent { it.startsWith("PRIVMSG bob :\u0001DCC CHAT chat ") }
        val port = offer.trimEnd('\u0001').split(' ').last().toInt()
        val s = Socket("127.0.0.1", port).also { bob = it }
        waitFor { lines(chat).any { it.startsWith("***") && "bob" in it } && vm.dccChatSessions.containsKey(vm.bufKey(netId, chat)) }
        return s
    }

    private fun Socket.say(line: String) { getOutputStream().write("$line\r\n".toByteArray()); getOutputStream().flush() }

    @Test
    fun linesGoBothWays() {
        val h = dcc()
        val s = h.chatWithBob()
        // The chat is opened on screen as it's offered.
        assertEquals(h.vm.bufKey(h.netId, h.chat), h.vm.state.value.selectedBuffer)
        s.say("hello from bob")
        s.say("\u0001ACTION waves\u0001")
        h.waitFor { h.buffer(h.chat)!!.messages.any { it.isAction && it.text == "waves" } }
        val heard = h.buffer(h.chat)!!.messages.first { it.text == "hello from bob" }
        assertEquals("bob", heard.from)

        h.vm.sendDccChatLine(h.vm.bufKey(h.netId, h.chat), "hi bob\nsecond line", isAction = false)
        h.vm.sendDccChatLine(h.vm.bufKey(h.netId, h.chat), "smiles", isAction = true)
        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
        // A new line in what's typed doesn't start a second line on the wire.
        assertEquals("hi bob second line", reader.readLine())
        assertEquals("\u0001ACTION smiles\u0001", reader.readLine())
        h.waitFor { h.lines(h.chat).contains("hi bob second line") }
        assertEquals("me", h.buffer(h.chat)!!.messages.first { it.text == "hi bob second line" }.from)
    }

    @Test
    fun whenBobLeavesItSaysSoAndNothingMoreGoes() {
        val h = dcc()
        val s = h.chatWithBob()
        val before = h.lines(h.chat).size
        s.close()
        h.waitFor { !h.vm.dccChatSessions.containsKey(h.vm.bufKey(h.netId, h.chat)) }
        h.waitFor { h.lines(h.chat).size > before }
        h.vm.sendDccChatLine(h.vm.bufKey(h.netId, h.chat), "anyone?", isAction = false)
        val notConnected = h.ctx.getString(R.string.vm_dcc_chat_not_connected)
        h.waitFor { h.lines(h.chat).any { notConnected in it } }
        assertTrue(h.lines(h.chat).none { it == "anyone?" })
    }

    @Test
    fun closingItEndsBobsConnection() {
        val h = dcc()
        val s = h.chatWithBob()
        h.vm.closeDccChatSession(h.vm.bufKey(h.netId, h.chat))
        s.soTimeout = 5_000
        assertEquals(-1, s.getInputStream().read())
        assertTrue(h.lines(h.chat).last().startsWith("***"))
    }

    @Test
    fun withDccOffItIsntOffered() {
        val h = app(settings = { copy(dccEnabled = false) })
        h.vm.startDccChatFlow("bob", netIdArg = h.netId)
        h.waitFor { h.lines("*server*").any { "DCC" in it } }
        assertTrue(h.server.pending().none { "DCC CHAT" in it })
    }

    @Test
    fun aScriptsLineGoesOverTheChat() {
        val h = dcc()
        val s = h.chatWithBob()
        h.vm.scriptSendMessage(h.netId, h.chat, "from a script")
        s.soTimeout = 5_000
        assertEquals("from a script", BufferedReader(InputStreamReader(s.getInputStream())).readLine())
        h.waitFor { h.lines(h.chat).contains("from a script") }
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("PRIVMSG ${h.chat}") })
    }

    @Test
    fun whatIsTypedGoesWithItsSpacesAsTyped() {
        val h = dcc()
        val s = h.chatWithBob()
        h.vm.sendInput("  a    b", h.vm.bufKey(h.netId, h.chat))
        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
        assertEquals("  a    b", reader.readLine())
        h.waitFor { h.lines(h.chat).contains("  a    b") }
    }
}
