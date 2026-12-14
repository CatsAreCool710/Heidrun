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

import fail.terrible.dev.heidrun.data.AutoJoinChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Channel commands: modes on people, bans, invites, knocking, cycling, and sending to every channel. */
class VmChannelOpsCommandsTest : VmTest() {
    /** In #c and #d, with the server saying [isupport] in its 005. */
    private fun inC(isupport: String = "", caps: String = "echo-message") = app(
        caps = caps,
        welcome = DEFAULT_WELCOME.map { if (" 005 " in it) ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ $isupport :are supported" else it },
        network = { channel("#c", "bob", "carol"); channel("#d") },
        profile = { copy(autoJoin = listOf(AutoJoinChannel("#c"), AutoJoinChannel("#d"))) },
    ).also { h -> h.waitFor { h.buffer("#c") != null && h.buffer("#d") != null } }

    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.settled() = hear(":srv NOTICE me :settled")
    /** MODE lines that set something, not the asking for a channel's modes on joining. */
    private fun VmHarness.modes() = server.pending().filter { it.startsWith("MODE ") && it.split(' ').size > 2 }

    @Test
    fun opTakesSeveralNicks() {
        val h = inC()
        h.type("/op bob carol")
        h.sent { it == "MODE #c +oo bob carol" }
        h.type("/devoice bob")
        h.sent { it == "MODE #c -v bob" }
    }

    @Test
    fun aChannelNamedIsWhereTheModesGo() {
        val h = inC()
        h.type("/op bob #d")
        h.sent { it == "MODE #d +o bob" }
        h.type("/voice #d bob carol")
        h.sent { it == "MODE #d +vv bob carol" }
    }

    @Test
    fun withoutModesAdvertisedThreeGoPerLine() {
        val h = inC()
        h.type("/voice a b c d")
        h.sent { it == "MODE #c +vvv a b c" }
        h.sent { it == "MODE #c +v d" }
    }

    @Test
    fun theServersModesLimitIsKept() {
        val h = inC("MODES=4")
        h.type("/voice a b c d e")
        h.sent { it == "MODE #c +vvvv a b c d" }
        h.sent { it == "MODE #c +v e" }
        val unlimited = inC("MODES")
        unlimited.type("/op a b c d e")
        unlimited.sent { it == "MODE #c +ooooo a b c d e" }
    }

    @Test
    fun opOutsideAChannelSaysHow() {
        val h = inC()
        h.type("/op bob", "*server*")
        h.type("/op", "#c")
        h.settled()
        assertEquals(emptyList<String>(), h.modes())
    }

    @Test
    fun bansByHostNickOrMaskAndUnbans() {
        val h = inC()
        h.hear(":bob!b@bob.example JOIN #d")
        h.type("/ban bob")
        h.sent { it == "MODE #c +b *!*@bob.example" }
        h.type("/ban bob nick")
        h.sent { it == "MODE #c +b bob!*@*" }
        h.type("/ban *!*@spam.example")
        h.sent { it == "MODE #c +b *!*@spam.example" }
        h.type("/unban bob")
        h.sent { it == "MODE #c -b *!*@bob.example" }
        h.type("/unban bob nick")
        h.sent { it == "MODE #c -b bob!*@*" }
        h.type("/unban *!*@bob.example")
        h.sent { it == "MODE #c -b *!*@bob.example" }
    }

    @Test
    fun muteUsesQuietWhereTheServerHasIt() {
        val h = inC("CHANMODES=bqeI,k,l,imnpst")
        h.type("/mute bob nick")
        h.sent { it == "MODE #c +q bob!*@*" }
        // With no way to mute, nothing is sent: a ban would keep them out instead.
        val plain = inC("CHANMODES=beI,k,l,imnpst")
        plain.type("/mute bob nick")
        val said = plain.ctx.getString(R.string.core_no_mute)
        plain.waitFor { (plain.lines("#c") + plain.lines("*server*")).any { said in it } }
        assertTrue(plain.modes().none { it.startsWith("MODE #c +b") })
    }

    @Test
    fun invitingToHereOrElsewhere() {
        val h = inC()
        h.type("/invite dave")
        h.sent { it == "INVITE dave #c" }
        h.type("/invite dave #d")
        h.sent { it == "INVITE dave #d" }
        h.type("/invite erin", "*server*")
        h.settled()
        assertTrue(h.server.pending().none { it.startsWith("INVITE erin") })
    }

    @Test
    fun knockingOnlyWhereTheServerTakesIt() {
        val h = inC()
        h.type("/knock #locked let me in", "*server*")
        h.settled()
        assertTrue(h.server.pending().none { it.startsWith("KNOCK") })
        val k = inC("KNOCK")
        k.type("/knock #locked let me in", "*server*")
        k.sent { it == "KNOCK #locked :let me in" }
    }

    @Test
    fun cycleLeavesAndRejoins() {
        val h = inC()
        h.type("/cycle")
        h.sent { it.startsWith("PART #c") }
        h.sent { it == "JOIN #c" }
    }

    @Test
    fun partInAConversationClosesIt() {
        val h = inC()
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.waitFor { h.buffer("bob") != null }
        h.type("/part see you", "bob")
        // Closed as /close closes it: at once, or asked about first while history is kept.
        h.waitFor { h.buffer("bob") == null || h.vm.state.value.closeAsk?.key == h.vm.bufKey(h.netId, "bob") }
        h.settled()
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("PART") })
    }

    @Test
    fun cycleInAConversationLeavesNothing() {
        val h = inC()
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.type("/cycle", "bob")
        h.settled()
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("PART") || it.startsWith("JOIN bob") })
    }

    @Test
    fun topicInAConversationNeedsAChannel() {
        val h = inC()
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.type("/topic", "bob")
        h.type("/topic #c Fresh", "bob")
        h.sent { it == "TOPIC #c :Fresh" }
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("TOPIC bob") })
    }

    @Test
    fun modesOnTheirOwnOutsideAChannelAreYours() {
        val h = inC()
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.type("/mode +x", "bob")
        h.sent { it == "MODE me +x" }
        h.type("/mode -w+R", "*server*")
        h.sent { it == "MODE me -w+R" }
    }

    @Test
    fun namesAloneOutsideAChannelSaysHowToUseIt() {
        val h = inC()
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.type("/names", "bob")
        h.waitFor { h.lines("bob").any { it == "*** " + h.ctx.getString(R.string.vm_names_usage) } }
        h.type("/names #elsewhere", "bob")
        h.sent { it.startsWith("NAMES #elsewhere") }
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("NAMES bob") })
    }

    @Test
    fun amsgAndAmeGoToEveryChannel() {
        val h = inC()
        h.type("/amsg back now")
        h.sent { it == "PRIVMSG #c :back now" }
        h.sent { it == "PRIVMSG #d :back now" }
        h.type("/ame waves")
        h.sent { it == "PRIVMSG #d :\u0001ACTION waves\u0001" }
    }

    @Test
    fun ameIsntShownAsSentWhereAgeRefusedIt() {
        // Without echo-message, where it's shown as it's sent.
        val h = inC(caps = "")
        h.vm.enableAge(h.netId, "#c")
        h.type("/ame waves", "#d")
        h.sent { it == "PRIVMSG #d :\u0001ACTION waves\u0001" }
        h.waitFor { h.buffer("#d")?.messages?.any { it.isAction && it.text == "waves" } == true }
        h.settled()
        assertTrue(h.server.pending().toString(), h.server.pending().none { "waves" in it && it.startsWith("PRIVMSG #c ") })
        assertTrue(h.lines("#c").toString(), h.buffer("#c")!!.messages.none { it.isAction && "waves" in it.text })
    }

    @Test
    fun servicesShorthands() {
        val h = inC()
        h.type("/ns info bob")
        h.sent { it == "PRIVMSG NickServ :info bob" }
        h.type("/cs op #c")
        h.sent { it == "PRIVMSG ChanServ :op #c" }
    }

    @Test
    fun setnameOnlyWithTheCapability() {
        val h = inC()
        h.type("/setname New Name", "*server*")
        h.settled()
        assertTrue(h.server.pending().none { it.startsWith("SETNAME") })
        val s = inC(caps = "echo-message setname")
        s.type("/setname New Name", "*server*")
        s.sent { it == "SETNAME :New Name" }
    }

    @Test
    fun pingSendsACtcpPing() {
        val h = inC()
        h.type("/ping bob")
        h.sent { it.startsWith("PRIVMSG bob :\u0001PING ") && it.endsWith("\u0001") }
    }
}
