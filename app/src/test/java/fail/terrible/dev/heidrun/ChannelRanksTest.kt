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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Channel ranks and modes as each server has them: which mode lets only registered users join,
 * and what the nick menu and the channel tools offer for halfops, voices and the ranks above.
 */
class ChannelRanksTest : VmTest() {

    private val harnesses = mutableListOf<IrcTestHarness>()

    private val UNREAL = listOf(
        ":srv 001 me :Welcome",
        ":srv 005 me CHANTYPES=# PREFIX=(qaohv)~&@%+ CHANMODES=beI,fkL,lFH,cdimnprstzCDGKMNOPQRSTVZ :are supported",
        ":srv 376 me :End of MOTD",
    )

    private fun harness(vararg isupport: String) = IrcTestHarness(
        "echo-message",
        listOf(":srv 001 me :Welcome") + isupport.map { ":srv 005 me $it :are supported" } + ":srv 376 me :End of MOTD",
    ).also { harnesses += it }

    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.saidAnywhere(text: String) = vm.state.value.buffers.values.any { b -> b.messages.any { text in it.text } }

    @After
    fun closeClients() = harnesses.forEach { it.close() }

    @Test
    fun registeredOnlyIsTheModeEachServerUses() {
        // UnrealIRCd, InspIRCd, Hybrid and Ergo: R; their r is services' mark of a registered channel.
        assertEquals('R', registeredOnlyMode("beI,fkL,lFH,cdimnprstzCDGKMNOPQRSTVZ", wallchops = false))
        assertEquals('R', registeredOnlyMode("Ibe,k,fl,CEMRUimnstu", wallchops = false))
        // Solanum has only r.
        assertEquals('r', registeredOnlyMode("eIbq,k,flj,CFLMPQScgimnprstz", wallchops = false))
        // ircu has both, and r is the one; it's told by WALLCHOPS.
        assertEquals('r', registeredOnlyMode("b,k,l,imnpstrDdRcCuMZ", wallchops = true))
        // IRCnet's R is its reop list and its r is reop: it has none.
        assertNull(registeredOnlyMode("beIR,k,l,imnpstaqr", wallchops = false))
        assertNull(registeredOnlyMode("b,k,l,imnpst", wallchops = false))
        // Before CHANMODES, r as before.
        assertEquals('r', registeredOnlyMode(null, wallchops = false))
    }

    @Test
    fun ircuIsKnownByItsWallchops() {
        val ircu = harness("WALLCHOPS CHANMODES=b,k,l,imnpstrDdRcCuMZ PREFIX=(ov)@+")
        assertEquals('r', ircu.await<IrcEvent.ISupport> { true }.registeredOnlyMode)
        val unreal = harness("CHANMODES=beI,fkL,lFH,cdimnprstzCDGKMNOPQRSTVZ PREFIX=(qaohv)~&@%+")
        assertEquals('R', unreal.await<IrcEvent.ISupport> { true }.registeredOnlyMode)
    }

    @Test
    fun theNickMenuOffersEachRankTheServerHas() {
        // An op on UnrealIRCd may give and take op, halfop and voice.
        assertEquals(
            listOf(RankAction('o', false), RankAction('h', false), RankAction('v', false)),
            rankActions("qaohv", emptySet(), canGiveOp = true, canVoice = true),
        )
        // Libera has no halfops; a halfop may only voice.
        assertEquals(listOf('o', 'v'), rankActions("ov", emptySet(), canGiveOp = true, canVoice = true).map { it.mode })
        assertEquals(listOf('v'), rankActions("qaohv", emptySet(), canGiveOp = false, canVoice = true).map { it.mode })
    }

    @Test
    fun aVoicedOpIsOfferedDevoiceAndAnOwnerWithoutOpIsOfferedOp() {
        val both = rankActions("qaohv", setOf('o', 'v'), canGiveOp = true, canVoice = true)
        assertTrue(both.first { it.mode == 'v' }.has)
        val owner = rankActions("qaohv", setOf('q'), canGiveOp = true, canVoice = true)
        assertFalse(owner.first { it.mode == 'o' }.has)
    }

    @Test
    fun everyRankANickHoldsIsKnownNotOnlyTheOneShown() {
        val h = app(caps = "echo-message multi-prefix", welcome = UNREAL)
        h.join("#c", "~bob", "@+carol", "%dave")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.waitFor { h.vm.nickModes(h.netId, "#c", "dave").isNotEmpty() }
        assertEquals(setOf('q'), h.vm.nickModes(h.netId, "#c", "bob"))
        assertEquals(setOf('o', 'v'), h.vm.nickModes(h.netId, "#c", "Carol"))
        assertEquals(setOf('h'), h.vm.nickModes(h.netId, "#c", "dave"))
        assertEquals(emptySet<Char>(), h.vm.nickModes(h.netId, "#c", "nobody"))
    }

    @Test
    fun aHalfopMaySetWhatUnrealIRCdAndHybridLetIt() {
        for (m in "beIiklmntCRv") assertTrue("$m", maySetMode(m, isOp = false, isHalfOp = true))
        for (m in "spcohqa") assertFalse("$m", maySetMode(m, isOp = false, isHalfOp = true))
        assertTrue(maySetMode('s', isOp = true, isHalfOp = true))
        assertFalse(maySetMode('m', isOp = false, isHalfOp = false))
    }

    @Test
    fun theSwitchesFollowTheModesTheServerHas() {
        // IRCnet: no colour or CTCP modes to switch.
        val ircnet = channelModeLetters("beIR,k,l,imnpstaqr")!!
        assertEquals("klimnpstaqr", ircnet)
        assertFalse('c' in ircnet || 'C' in ircnet)
        assertNull(channelModeLetters(null))
        val h = app(welcome = listOf(
            ":srv 001 me :Welcome",
            ":srv 005 me CHANTYPES=#&!+ PREFIX=(ov)@+ CHANMODES=beIR,k,l,imnpstaqr :are supported",
            ":srv 376 me :End of MOTD",
        ))
        h.waitFor { h.vm.state.value.connections[h.netId]?.channelModes != null }
        assertEquals("klimnpstaqr", h.vm.state.value.connections[h.netId]?.channelModes)
        assertNull(h.vm.state.value.connections[h.netId]?.registeredOnlyMode)
    }

    @Test
    fun halfopAndListsTheServerLacksAreSaidSoAndNotSent() {
        // Undernet's ircu: no halfops, no exceptions, no invite exceptions.
        val h = app(welcome = listOf(
            ":srv 001 me :Welcome",
            ":srv 005 me CHANTYPES=#& PREFIX=(ov)@+ WALLCHOPS CHANMODES=b,k,l,imnpstrDdRcCuMZ :are supported",
            ":srv 376 me :End of MOTD",
        ))
        h.join("#c", "bob")
        h.waitFor { h.vm.state.value.connections[h.netId]?.listModes == "b" }
        h.type("/halfop bob", "#c")
        h.waitFor { h.saidAnywhere(h.ctx.getString(R.string.core_no_halfops)) }
        h.type("/exceptlist", "#c")
        h.waitFor { h.saidAnywhere(h.ctx.getString(R.string.chat_no_except_support)) }
        h.type("/invexlist", "#c")
        h.waitFor { h.saidAnywhere(h.ctx.getString(R.string.chat_no_invex_support)) }
        // Voice is still sent; none of the others was.
        h.type("/voice bob", "#c")
        h.sent { it == "MODE #c +v bob" }
        assertFalse(h.server.pending().toString(), h.server.pending().any { it.startsWith("MODE #c +h") || it == "MODE #c +e" || it == "MODE #c +I" })
    }
}

