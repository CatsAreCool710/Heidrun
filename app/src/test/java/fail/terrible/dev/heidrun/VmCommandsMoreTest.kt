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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Typed commands: what each sends, and what it says when it's used wrongly or can't be done
 * where it was typed.
 */
class VmCommandsMoreTest : VmTest() {
    /** Types [line] in [buffer]. */
    private fun VmHarness.type(line: String, buffer: String = "#c") = vm.sendInput(line, vm.bufKey(netId, buffer))

    /** Waits for [buffer] to show the string [res], with [args], among its lines. */
    private fun VmHarness.shows(res: Int, vararg args: Any, buffer: String = "#c") {
        val said = ctx.getString(res, *args)
        waitFor { lines(buffer).any { said in it } }
    }

    /** A channel with alice and bob in it, its member list complete. */
    /** A server with a quiet list of its own, as Solanum has. */
    private val WITH_QUIETS = listOf(
        ":srv 001 me :Welcome",
        ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ CHANMODES=eIbq,k,flj,CFLMPQScgimnprstuz :are supported",
        ":srv 376 me :End of MOTD",
    )

    private fun inAChannel(caps: String = "echo-message", settings: UiSettings.() -> UiSettings = { this },
                           profile: fail.terrible.dev.heidrun.data.NetworkProfile.() -> fail.terrible.dev.heidrun.data.NetworkProfile = { this },
                           welcome: List<String> = DEFAULT_WELCOME): VmHarness {
        val h = app(caps = caps, settings = settings, profile = profile, welcome = welcome)
        h.join("#c", "alice", "bob")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.look("#c")
        return h
    }

    // Moving between buffers.

    @Test
    fun windowGotoNeedsANameAndFindsOneContainingIt() {
        val h = inAChannel()
        h.join("#android-dev")
        h.type("/window goto")
        h.shows(R.string.window_usage)
        // Not the start of the name, but in it.
        h.type("/window dev")
        h.waitFor { h.vm.state.value.selectedBuffer == h.vm.bufKey(h.netId, "#android-dev") }
        h.type("/window nowhere", buffer = "#android-dev")
        h.shows(R.string.window_no_such, "nowhere", buffer = "#android-dev")
    }

    @Test
    fun listOpensTheChannelList() {
        val h = inAChannel()
        h.type("/list")
        h.waitFor { h.vm.state.value.screen == AppScreen.LIST }
    }

    @Test
    fun listSendsWhatsTypedAfterIt() {
        val h = inAChannel()
        h.type("/list >50")
        h.waitFor { h.vm.state.value.screen == AppScreen.LIST }
        h.sent { it == "LIST >50" }
    }

    @Test
    fun ageIsntSentOnAsAMessage() {
        // Your decision to trust or refuse someone's key is for you, not to be sent to them.
        val h = inAChannel()
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.type("/age pending", buffer = "bob")
        h.type("/age trust bob", buffer = "bob")
        h.vm.sendInput("/raw ISON marker", serverKey(h.netId))
        h.sent { it == "ISON marker" }
        assertEquals(emptyList<String>(), h.server.pending().filter { "/age" in it || it.startsWith("PRIVMSG") })
    }

    @Test
    fun closekeyClosesExactlyTheBufferNamed() {
        val h = inAChannel()
        h.join("#d")
        // Not a buffer key, or the server buffer: nothing happens.
        h.type("/closekey #d")
        h.type("/closekey ${h.netId}::*server*")
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.buffer("#d") != null && h.buffer("*server*") != null)
        h.type("/closekey ${h.vm.bufKey(h.netId, "#d")}")
        h.waitFor { h.buffer("#d") == null }
        h.sent { it.startsWith("PART #d") }
    }

    // Sending.

    @Test
    fun sayNeedsTextAndSendsASlashAsTyped() {
        val h = inAChannel()
        h.type("/say")
        h.shows(R.string.vm_say_usage)
        h.type("/say /not a command")
        h.sent { it == "PRIVMSG #c :/not a command" }
    }

    @Test
    fun slapNeedsSomeoneAndIsAnAction() {
        val h = inAChannel()
        h.type("/slap")
        h.shows(R.string.vm_slap_usage)
        h.type("/slap bob")
        val sent = h.sent { it.startsWith("PRIVMSG #c :\u0001ACTION slaps bob around a bit with ") }
        assertTrue(sent, sent.endsWith("\u0001"))
        h.waitFor { h.buffer("#c")!!.messages.any { it.isAction && it.text.startsWith("slaps bob around a bit with ") } }
    }

    @Test
    fun flipSendsBothFramesInOrder() {
        val h = inAChannel()
        h.type("/flip")
        h.sent { it == "PRIVMSG #c :(╯°□°)╯┬─┬" }
        h.sent { it == "PRIVMSG #c :(ノ°□°)ノ┻━┻" }
        val sent = h.server.pending()
        assertTrue(sent.indexOf("PRIVMSG #c :(╯°□°)╯┬─┬") < sent.indexOf("PRIVMSG #c :(ノ°□°)ノ┻━┻"))
    }

    @Test
    fun sysinfoSendsAPartToTheChannelOrShowsIt() {
        val h = inAChannel(settings = { copy(sysinfoEnabled = true) })
        h.type("/sysinfo nonsense")
        h.shows(R.string.sysinfo_unknown_part, "nonsense")
        h.type("/sysinfo uptime -show")
        h.waitFor { h.lines("#c").any { it.startsWith("*** ") && it != "*** " + h.ctx.getString(R.string.sysinfo_unknown_part, "nonsense") } }
        assertTrue(h.server.pending().none { it.startsWith("PRIVMSG #c") })
        h.type("/sysinfo uptime")
        val sent = h.sent { it.startsWith("PRIVMSG #c :") }
        h.waitFor { h.lines("#c").any { it == sent.substringAfter("PRIVMSG #c :") } }
    }

    // Reactions.

    @Test
    fun reactSaysWhyItCant() {
        val h = inAChannel()
        h.type("/react")
        h.shows(R.string.vm_react_usage, "react")
        h.type("/react 👍", buffer = "*server*")
        h.shows(R.string.vm_react_needs_target, "react", buffer = "*server*")
        // echo-message alone: no message tags, so no reactions.
        h.type("/react 👍")
        h.shows(R.string.chat_reaction_not_sent)
    }

    @Test
    fun reactNeedsAMessageWithAnId() {
        val h = inAChannel(caps = "echo-message message-tags")
        h.hear(":alice!a@h PRIVMSG #c :no id")
        h.type("/react 👍")
        h.shows(R.string.vm_react_no_msgid, "react", h.ctx.getString(R.string.vm_react_latest))
        h.hear("@msgid=m1 :alice!a@h PRIVMSG #c :with an id")
        h.hear("@msgid=m2 :bob!b@h PRIVMSG #c :newer")
        // The second newest with an id.
        h.type("/react 👍 2")
        val sent = h.sent { it.endsWith(" TAGMSG #c") }
        assertTrue(sent, sent.startsWith("@+draft/react=👍;+draft/reply=m1"))
    }

    // Lists and modes.

    @Test
    fun modeListQueriesFillTheirLists() {
        val h = inAChannel(welcome = WITH_QUIETS)
        val key = h.vm.bufKey(h.netId, "#c")
        h.type("/mode #c e")
        h.sent { it == "MODE #c +e" }
        h.waitFor { h.vm.state.value.exceptlistLoading[key] == true }
        // The channel typed in, when none is named.
        h.type("/mode I")
        h.sent { it == "MODE #c +I" }
        h.waitFor { h.vm.state.value.invexlistLoading[key] == true }
        h.type("/mode +q")
        h.sent { it == "MODE #c +q" }
        // With a mask it's a change, not a list, and still this channel's.
        h.type("/mode +b *!*@bad.example")
        h.sent { it == "MODE #c +b *!*@bad.example" }
        h.type("/mode -i")
        h.sent { it == "MODE #c -i" }
        // Someone named first is theirs, as typed.
        h.type("/mode me +i")
        h.sent { it == "MODE me +i" }
    }

    @Test
    fun quietlistNeedsAChannel() {
        val h = inAChannel(welcome = WITH_QUIETS)
        h.type("/quietlist", buffer = "*server*")
        h.shows(R.string.vm_quietlist_usage, buffer = "*server*")
        h.type("/quietlist #c", buffer = "*server*")
        h.sent { it == "MODE #c +q" }
    }

    @Test
    fun namesOfAChannelYoureNotInAsksTheServer() {
        val h = app(network = { channel("#elsewhere", "carol", "dave") })
        h.join("#c", "alice", "bob")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.look("#c")
        h.type("/names", buffer = "*server*")
        h.shows(R.string.vm_names_usage, buffer = "*server*")
        h.type("/names #elsewhere")
        h.sent { it == "NAMES #elsewhere" }
        // Answered where it was asked.
        h.waitFor { h.lines("#c").any { "carol" in it && "dave" in it } }
    }

    // People.

    @Test
    fun ignoreSaysWhenItsEmptyOrUsedWrongly() {
        val h = inAChannel()
        h.type("/ignore")
        h.shows(R.string.vm_ignore_empty)
        h.type("/ignore bob nonsense")
        h.shows(R.string.vm_ignore_types_usage)
        h.type("/unignore")
        h.shows(R.string.vm_unignore_usage)
    }

    @Test
    fun nlistShowsOrHidesTheMemberList() {
        val h = inAChannel()
        h.type("/nlist on")
        h.waitFor { h.vm.state.value.showNickList }
        h.type("/nlist off")
        h.waitFor { !h.vm.state.value.showNickList }
        // On its own, the other way.
        h.type("/nlist")
        h.waitFor { h.vm.state.value.showNickList }
    }

    @Test
    fun markreadMarksUpToTheNewestMessage() {
        val h = inAChannel(caps = "echo-message server-time draft/read-marker")
        // After opening the channel, which marked it read as far as it went.
        val time = java.time.Instant.ofEpochMilli(System.currentTimeMillis() / 1000 * 1000 + 2_000).toString()
            .let { if ('.' in it) it else it.removeSuffix("Z") + ".000Z" }
        h.hear("@time=$time :alice!a@h PRIVMSG #c :read this")
        h.type("/markread")
        h.sent { it == "MARKREAD #c timestamp=$time" }
    }

    // Aliases.

    @Test
    fun aliasSaysHowToUseIt() {
        val h = inAChannel()
        h.type("/alias add onlyaname")
        h.shows(R.string.vm_alias_usage_add)
        h.type("/alias frobnicate")
        h.shows(R.string.vm_alias_usage)
        // With none left, it says so.
        h.vm.updateSettings { copy(commandAliases = emptyMap()) }
        h.waitFor { h.vm.state.value.settings.commandAliases.isEmpty() }
        h.type("/alias")
        h.shows(R.string.vm_alias_none)
    }

    // Now playing, the evaluator and bouncers.

    @Test
    fun nowPlayingSaysWhyItCantRead() {
        val h = inAChannel()
        h.type("/np")
        h.shows(R.string.np_off)
        h.vm.updateSettings { copy(nowPlayingEnabled = true) }
        h.waitFor { h.vm.state.value.settings.nowPlayingEnabled }
        // Without notification access, nothing playing can be read.
        h.type("/np")
        h.shows(R.string.np_no_access)
        h.type("/np auto on")
        h.shows(R.string.np_auto_on)
        h.waitFor { h.vm.channelPrefsFor(h.vm.bufKey(h.netId, "#c")).announceNowPlaying }
    }

    @Test
    fun hexevalOnItsOwnSaysWhatItDoes() {
        val h = inAChannel()
        h.type("/hexeval")
        h.waitFor { h.lines("#c").any { it == "*** " + h.ctx.getString(R.string.cmd_hexeval) } }
    }

    @Test
    fun detachNeedsABouncer() {
        val h = inAChannel()
        h.type("/detach")
        h.shows(R.string.detach_not_bouncer)
        h.type("/detach", buffer = "*server*")
        h.shows(R.string.cmd_detach, buffer = "*server*")
    }

    // DCC.

    @Test
    fun dccSaysWhatsMissing() {
        val h = inAChannel()
        val say = { res: Int, args: Array<Any> -> h.shows(res, *args) }
        h.type("/dcc")
        say(R.string.vm_dcc_chat_usage, emptyArray())
        h.type("/dcc list")
        say(R.string.vm_dcc_list_none, emptyArray())
        h.type("/dcc accept bob")
        say(R.string.vm_dcc_no_chat_offer, arrayOf("bob"))
        h.type("/dcc get bob")
        say(R.string.vm_dcc_no_file_offer, emptyArray())
        h.type("/dcc forget bob")
        say(R.string.vm_dcc_cert_none, arrayOf("bob"))
        h.type("/dcc close bob")
        say(R.string.vm_dcc_chat_not_connected, emptyArray())
        h.type("/dcc send bob")
        say(R.string.vm_dcc_disabled, emptyArray())
        assertFalse(h.server.pending().any { "DCC" in it })
    }

    @Test
    fun dccSendToAChannelIsntOne() {
        val h = inAChannel(settings = { copy(dccEnabled = true) })
        h.type("/dcc send #c")
        h.shows(R.string.vm_dcc_chat_usage)
    }
}
