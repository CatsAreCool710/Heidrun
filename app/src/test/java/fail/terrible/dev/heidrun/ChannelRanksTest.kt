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
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Channel ranks and modes as each server has them: which mode lets only registered users join,
 * and what the nick menu and the channel tools offer for halfops, voices and the ranks above.
 */
class ChannelRanksTest {

    private val harnesses = mutableListOf<IrcTestHarness>()

    private fun harness(vararg isupport: String) = IrcTestHarness(
        "echo-message",
        listOf(":srv 001 me :Welcome") + isupport.map { ":srv 005 me $it :are supported" } + ":srv 376 me :End of MOTD",
    ).also { harnesses += it }

    @After
    fun tearDown() = harnesses.forEach { it.close() }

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
}
