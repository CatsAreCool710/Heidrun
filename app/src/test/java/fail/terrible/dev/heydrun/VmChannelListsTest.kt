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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A channel's ban and quiet lists: asked for, filled in, and kept up to date. */
class VmChannelListsTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.bans() = vm.state.value.banlists[vm.bufKey(netId, "#c")]?.map { it.mask }
    private fun VmHarness.quiets() = vm.state.value.quietlists[vm.bufKey(netId, "#c")]?.map { it.mask }

    /** In #c, with its ban list asked for and given. */
    private fun withBans(vararg masks: String): VmHarness {
        val h = app()
        h.join("#c", "me", "bob")
        h.type("/banlist")
        h.sent { it == "MODE #c +b" }
        for (m in masks) h.hear(":srv 367 me #c $m op!o@h 1700000000")
        h.hear(":srv 368 me #c :End of Channel Ban List")
        return h
    }

    @Test
    fun theBanListIsFilledFromTheServer() {
        val h = withBans("*!*@one.example", "*!*@two.example")
        assertEquals(listOf("*!*@one.example", "*!*@two.example"), h.bans())
        val first = h.vm.state.value.banlists[h.vm.bufKey(h.netId, "#c")]!!.first()
        assertEquals("op!o@h", first.setBy)
        assertEquals(1_700_000_000_000L, first.setAtMs)
        assertEquals(false, h.vm.state.value.banlistLoading[h.vm.bufKey(h.netId, "#c")])
    }

    @Test
    fun aBanSetWhileItsOpenIsAdded() {
        val h = withBans("*!*@one.example")
        h.hear(":op!o@h MODE #c +b *!*@new.example")
        assertEquals(listOf("*!*@one.example", "*!*@new.example"), h.bans())
        assertEquals("op", h.vm.state.value.banlists[h.vm.bufKey(h.netId, "#c")]!!.last().setBy)
    }

    @Test
    fun aBanLiftedWhileItsOpenIsRemoved() {
        val h = withBans("*!*@one.example", "*!*@two.example")
        h.hear(":op!o@h MODE #c -b *!*@one.example")
        assertEquals(listOf("*!*@two.example"), h.bans())
    }

    @Test
    fun noListIsMadeUpWhenNoneWasAskedFor() {
        val h = app()
        h.join("#c", "me", "bob")
        h.hear(":op!o@h MODE #c +b *!*@new.example")
        assertNull(h.bans())
    }

    @Test
    fun quietsAreReadWithTheModeLetterLiberaSends() {
        val h = app()
        h.join("#c", "me", "bob")
        h.type("/quietlist")
        h.sent { it == "MODE #c +q" }
        h.hear(":srv 728 me #c q *!*@one.example op!o@h 1700000000")
        h.hear(":srv 728 me #c q *!*@two.example op!o@h 1700000000")
        h.hear(":srv 729 me #c q :End of Channel Quiet List")
        assertEquals(listOf("*!*@one.example", "*!*@two.example"), h.quiets())
        assertEquals("op!o@h", h.vm.state.value.quietlists[h.vm.bufKey(h.netId, "#c")]!!.first().setBy)
        // A quiet lifted while it's open goes.
        h.hear(":op!o@h MODE #c -q *!*@one.example")
        assertEquals(listOf("*!*@two.example"), h.quiets())
    }

    @Test
    fun outsideAChannelItSaysHow() {
        val h = app()
        h.type("/banlist", "*server*")
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { it.startsWith("MODE") })
        assertTrue(h.lines("*server*").any { "banlist" in it.lowercase() })
    }
}
