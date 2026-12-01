/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun

import fail.terrible.dev.heydrun.data.ChannelListEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Answers to what you ask the server, as Solanum sends them: WHOIS where you asked it, the
 * channel list, and the message of the day.
 */
class VmServerRepliesTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))

    @Test
    fun aWhoisIsShownWhereYouAskedIt() {
        val h = app()
        h.join("#c", "me", "bob")
        h.type("/whois bob")
        h.sent { it.startsWith("WHOIS") && "bob" in it }
        h.hear(":srv 311 me bob ~b bob.example * :Bob Jones")
        h.hear(":srv 319 me bob :@#c #other")
        h.hear(":srv 312 me bob irc.example :An example server")
        h.hear(":srv 671 me bob :is using a secure connection")
        h.hear(":srv 317 me bob 42 1700000000 :seconds idle, signon time")
        h.hear(":srv 330 me bob bobacct :is logged in as")
        h.hear(":srv 318 me bob :End of /WHOIS list.")
        val here = h.lines("#c").joinToString("\n")
        for (part in listOf("Bob Jones", "#other", "irc.example", "bobacct")) assertTrue(part, part in here)
        assertTrue(h.lines("*server*").toString(), h.lines("*server*").none { "Bob Jones" in it || "End of /WHOIS" in it })
    }

    @Test
    fun aWhoisForSomeoneNotOnIsAnsweredWhereYouAskedIt() {
        val h = app()
        h.join("#c", "me", "bob")
        h.type("/whois ghost")
        h.sent { it.startsWith("WHOIS") && "ghost" in it }
        // Solanum's do_whois: 401, then 318 all the same.
        h.hear(":srv 401 me ghost :No such nick/channel")
        h.hear(":srv 318 me ghost :End of /WHOIS list.")
        assertTrue(h.lines("#c").toString(), h.lines("#c").any { "ghost" in it })
        assertTrue(h.lines("*server*").toString(), h.lines("*server*").none { "ghost" in it })
    }

    @Test
    fun theChannelListFillsIn() {
        val h = app()
        // The list is the active network's, as the app always has one while it's shown.
        h.vm.setActiveNetwork(h.netId)
        h.vm.requestList()
        h.sent { it.startsWith("LIST") }
        h.hear(":srv 321 me Channel :Users  Name")
        h.hear(":srv 322 me #one 12 :The first")
        h.hear(":srv 322 me #two 3 :\u0002Bold\u0002 topic")
        h.waitFor { h.vm.state.value.listInProgress }
        h.hear(":srv 323 me :End of /LIST")
        h.waitFor { !h.vm.state.value.listInProgress }
        assertEquals(
            listOf(ChannelListEntry("#one", 12, "The first"), ChannelListEntry("#two", 3, "Bold topic")),
            h.vm.state.value.channelDirectory,
        )
    }

    @Test
    fun modesBeforeATopicAreKeptAsSentAndCanBeTakenApart() {
        val h = app()
        h.vm.setActiveNetwork(h.netId)
        h.vm.requestList()
        h.sent { it.startsWith("LIST") }
        // UnrealIRCd's STR_RPL_LIST, "%s %d :%s %s": the modes and the topic in one parameter.
        h.hear(":srv 321 me Channel :Users  Name")
        h.hear(":srv 322 me #one 12 :[+nt] The first")
        h.hear(":srv 322 me #two 3 :Just a topic")
        h.hear(":srv 323 me :End of /LIST")
        h.waitFor { !h.vm.state.value.listInProgress && h.vm.state.value.channelDirectory.size == 2 }
        val (one, two) = h.vm.state.value.channelDirectory
        assertEquals("[+nt] The first", one.topic)
        assertEquals("+nt" to "The first", one.modesApart())
        assertEquals(null to "Just a topic", two.modesApart())
        assertEquals("+ntk" to "", ChannelListEntry("#k", 1, "[+ntk] ").modesApart())
        // A topic that only looks like it, not at the start, is left alone.
        assertEquals(null to "see [+nt] here", ChannelListEntry("#x", 1, "see [+nt] here").modesApart())
    }

    @Test
    fun theMotdIsShown() {
        val h = app()
        h.hear(":srv 375 me :- irc.example Message of the Day -")
        h.hear(":srv 372 me :- Be excellent to each other.")
        h.hear(":srv 376 me :End of /MOTD command.")
        assertTrue(h.lines("*server*").toString(), h.lines("*server*").any { "Be excellent to each other." in it })
        assertFalse(h.vm.state.value.buffers.keys.any { it.endsWith("::Message of the Day") })
    }
}
