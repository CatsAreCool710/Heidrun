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

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** irc:// links from other apps and web pages: read, asked about, and opened. */
class VmIrcLinkTest : VmTest() {
    private fun VmHarness.parse(link: String) = vm.parseIrcUri(link)

    @Test
    fun hostsPortsAndTls() {
        val h = app()
        h.parse("irc://irc.libera.chat/heidrun")!!.let {
            assertEquals("irc.libera.chat", it.host); assertEquals(6667, it.port); assertFalse(it.useTls)
            assertEquals(listOf("#heidrun"), it.channels)
        }
        h.parse("ircs://irc.libera.chat/heidrun")!!.let { assertEquals(6697, it.port); assertTrue(it.useTls) }
        h.parse("irc+ssl://irc.libera.chat:7000/heidrun")!!.let { assertEquals(7000, it.port); assertTrue(it.useTls) }
        h.parse("irc://irc.libera.chat:+6697/heidrun")!!.let { assertEquals(6697, it.port); assertTrue(it.useTls) }
        assertNull(h.parse("https://irc.libera.chat/heidrun"))
        assertNull(h.parse("irc:///heidrun"))
    }

    @Test
    fun channelsHoweverWritten() {
        val h = app()
        assertEquals(listOf("#heidrun"), h.parse("irc://host/#heidrun")!!.channels)
        assertEquals(listOf("#heidrun"), h.parse("irc://host/%23heidrun")!!.channels)
        assertEquals(listOf("&local"), h.parse("irc://host/%26local")!!.channels)
        assertEquals(listOf("#a", "#b"), h.parse("irc://host/a,b")!!.channels)
        assertEquals(emptyList<String>(), h.parse("irc://host/")!!.channels)
        // Flags are never taken for channels.
        assertEquals(listOf("#secret"), h.parse("irc://host/secret,needkey")!!.channels)
        assertEquals(emptyList<String>(), h.parse("irc://host/needpass")!!.channels)
    }

    @Test
    fun keysAndPasswords() {
        val h = app()
        h.parse("irc://host/chan?key=sesame")!!.let { assertEquals(listOf("#chan"), it.channels); assertEquals("sesame", it.channelKey) }
        h.parse("irc://host/%23chan?pass=sesame")!!.let { assertEquals("sesame", it.channelKey) }
        // An unencoded # puts the rest in the fragment, the key too.
        h.parse("irc://host/#chan?key=sesame")!!.let { assertEquals(listOf("#chan"), it.channels); assertEquals("sesame", it.channelKey) }
        assertEquals("pw", h.parse("irc://user:pw@host/chan")!!.serverPassword)
    }

    @Test
    fun aNickOpensAConversation() {
        val h = app()
        h.parse("irc://host/bob,isnick")!!.let { assertEquals("bob", it.nick); assertEquals(emptyList<String>(), it.channels) }
    }

    @Test
    fun aLineBreakOrSpaceInALinkCantSendAnything() {
        val h = app()
        assertEquals(emptyList<String>(), h.parse("irc://host/chan%0D%0AQUIT")!!.channels)
        assertEquals(emptyList<String>(), h.parse("irc://host/chan%20QUIT")!!.channels)
        assertNull(h.parse("irc://host/chan?key=a%0D%0AQUIT")!!.channelKey)
    }

    private fun VmHarness.link(path: String) = vm.askIrcUri(vm.parseIrcUri("irc://127.0.0.1:${server.port}/$path")!!)

    @Test
    fun aSavedNetworksLinkAsksFirst() {
        val h = app()
        h.link("%23asked")
        h.waitFor { h.vm.state.value.ircLinkPrompt != null }
        assertTrue(h.vm.state.value.ircLinkPrompt!!, "#asked" in h.vm.state.value.ircLinkPrompt!!)
        h.vm.answerIrcLink(false)
        assertNull(h.vm.state.value.ircLinkPrompt)
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { it.startsWith("JOIN #asked") })
    }

    @Test
    fun openingJoinsAndShowsTheChannel() {
        val h = app()
        h.link("%23asked?key=sesame")
        h.waitFor { h.vm.state.value.ircLinkPrompt != null }
        h.vm.answerIrcLink(true)
        h.sent { it == "JOIN #asked sesame" }
        h.waitFor { h.vm.state.value.selectedBuffer == h.vm.bufKey(h.netId, "#asked") }
    }

    @Test
    fun withAskingOffItJoinsStraightAway() {
        val h = app(settings = { copy(confirmIrcLinks = false) })
        h.link("%23direct")
        h.sent { it == "JOIN #direct" }
        assertNull(h.vm.state.value.ircLinkPrompt)
    }

    @Test
    fun aSavedNetworkNotConnectedConnectsAndThenJoins() {
        val h = app(settings = { copy(confirmIrcLinks = false) })
        h.suspending { h.vm.disconnectNetwork(h.netId).join() }
        h.waitFor { h.vm.state.value.connections[h.netId]?.connected != true }
        h.link("%23later")
        h.waitFor { h.vm.state.value.connections[h.netId]?.connected == true }
        h.sent { it == "JOIN #later" }
    }

    @Test
    fun aLinkWithNoChannelGoesBackToTheChat() {
        val h = app(settings = { copy(confirmIrcLinks = false) })
        h.vm.startAddNetwork()
        h.link("")
        h.waitFor { h.vm.state.value.screen == AppScreen.CHAT }
    }

    @Test
    fun aLinkFromAnotherAppIsAskedAbout() {
        val h = app()
        h.vm.handleIntent(Intent(Intent.ACTION_VIEW, Uri.parse("irc://127.0.0.1:${h.server.port}/%23shared")))
        h.waitFor { h.vm.state.value.ircLinkPrompt?.contains("#shared") == true }
    }

    @Test
    fun aNewServerOpensTheEditorWithoutConnecting() {
        val h = app()
        h.vm.askIrcUri(h.vm.parseIrcUri("ircs://irc.example.org/welcome?key=k")!!)
        h.waitFor { h.vm.state.value.screen == AppScreen.NETWORK_EDIT }
        val n = h.vm.state.value.editingNetwork!!
        assertEquals("irc.example.org", n.host)
        assertEquals(6697, n.port)
        assertTrue(n.useTls)
        assertEquals("#welcome", n.autoJoin.single().channel)
        assertEquals("k", n.autoJoin.single().key)
        assertFalse(h.vm.state.value.networks.any { it.host == "irc.example.org" })
    }
}
