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

import fail.terrible.dev.heidrun.data.ChannelListEntry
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
        h.server.state.user("bob", account = "bobacct", realname = "Bob Jones")
        h.server.state.channel("#other", "bob")
        h.join("#c", "me", "bob")
        h.type("/whois bob")
        h.sent { it.startsWith("WHOIS") && "bob" in it }
        // The server's answer: 311, 319, 312, 671, 330, 317 and 318.
        h.waitFor { h.lines("#c").any { "End of /WHOIS" in it } }
        val here = h.lines("#c").joinToString("\n")
        for (part in listOf("Bob Jones", "#other", "A test server", "bobacct", "secure")) assertTrue("$part in $here", part in here)
        assertTrue(h.lines("*server*").toString(), h.lines("*server*").none { "Bob Jones" in it || "End of /WHOIS" in it })
    }

    @Test
    fun aWhoisForSomeoneNotOnIsAnsweredWhereYouAskedIt() {
        val h = app()
        h.join("#c", "me", "bob")
        h.type("/whois ghost")
        h.sent { it.startsWith("WHOIS") && "ghost" in it }
        // As Solanum's do_whois answers: 401, then 318 all the same.
        h.waitFor { h.lines("#c").any { "End of /WHOIS" in it } }
        assertTrue(h.lines("#c").toString(), h.lines("#c").any { it == "ghost No such nick/channel" })
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.lines("*server*").toString(), h.lines("*server*").none { "ghost" in it })
    }

    @Test
    fun theChannelListFillsIn() {
        val h = app()
        h.server.state.channel("#one", "alice", "bob", topic = "The first")
        h.server.state.channel("#two", "carol", topic = "\u0002Bold\u0002 topic")
        // The list is the active network's, as the app always has one while it's shown.
        h.vm.setActiveNetwork(h.netId)
        h.vm.requestList()
        h.sent { it.startsWith("LIST") }
        h.waitFor { !h.vm.state.value.listInProgress && h.vm.state.value.channelDirectory.size == 2 }
        assertEquals(
            listOf(ChannelListEntry("#one", 2, "The first"), ChannelListEntry("#two", 1, "Bold topic")),
            h.vm.state.value.channelDirectory,
        )
    }

    @Test
    fun anotherNetworksListDoesntFillThisOnes() {
        val h = app()
        h.server.state.channel("#one", "alice", topic = "The first")
        h.vm.setActiveNetwork(h.netId)
        // A list asked for on another network is still coming in, and ends, after this one is asked for.
        h.vm.handleEvent("elsewhere", IrcEvent.ChannelListStart)
        h.vm.requestList()
        h.vm.handleEvent("elsewhere", IrcEvent.ChannelListItem("#theirs", 99, "Not here"))
        h.vm.handleEvent("elsewhere", IrcEvent.ChannelListEnd)
        assertTrue(h.vm.state.value.listInProgress)
        assertTrue(h.vm.state.value.channelDirectory.isEmpty())
        h.sent { it.startsWith("LIST") }
        h.waitFor { !h.vm.state.value.listInProgress }
        assertEquals(listOf(ChannelListEntry("#one", 1, "The first")), h.vm.state.value.channelDirectory)
    }

    @Test
    fun joiningFromTheListOpensTheChannelAtOnce() {
        val h = app()
        h.server.state.channel("#one", "alice", topic = "The first")
        h.vm.setActiveNetwork(h.netId)
        h.vm.joinChannel("#one")
        // Before the server answers.
        assertEquals(h.vm.bufKey(h.netId, "#one"), h.vm.state.value.selectedBuffer)
        h.sent { it == "JOIN #one" }
        h.waitFor { h.lines("#one").any { "The first" in it } }
        assertEquals(h.vm.bufKey(h.netId, "#one"), h.vm.state.value.selectedBuffer)
    }

    @Test
    fun modesBeforeATopicAreKeptAsSentAndCanBeTakenApart() {
        val h = app()
        // UnrealIRCd's STR_RPL_LIST, "%s %d :%s %s": the modes and the topic in one parameter.
        h.server.state.channel("#one", "alice", topic = "[+nt] The first")
        h.server.state.channel("#two", "bob", topic = "Just a topic")
        h.vm.setActiveNetwork(h.netId)
        h.vm.requestList()
        h.sent { it.startsWith("LIST") }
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
