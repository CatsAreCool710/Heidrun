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

import fail.terrible.dev.heidrun.ui.offExtraCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The extras switched off in Settings, Extras: nothing of theirs is sent, shown or suggested. */
class VmExtrasSwitchTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "*server*") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.said(text: String, where: String = "*server*") = lines(where).any { text in it }

    @Test
    fun systemInfoIsOffToStartWithAndSaysSo() {
        val h = app()
        assertFalse(h.vm.state.value.settings.sysinfoEnabled)
        h.type("/sysinfo battery -show")
        h.type("/sysinfo -show")
        h.waitFor { h.lines("*server*").count { "System info is off. /sysinfo settings turns it on." in it } == 2 }
        assertTrue(h.lines("*server*").none { "Heidrun v" in it })
    }

    @Test
    fun systemInfoOnSendsAsBefore() {
        val h = app { copy(sysinfoEnabled = true, sysinfoParts = setOf("app")) }
        h.type("/sysinfo -show")
        h.waitFor { h.said(h.vm.sysInfoPart("app")!!) }
        assertTrue(h.lines("*server*").none { "System info is off" in it })
    }

    @Test
    fun offThePhonesVariablesAreEmpty() {
        val h = app()
        assertEquals("", h.vm.sharedVar("model"))
        assertEquals("", h.vm.sharedVar("app"))
        assertEquals("", h.vm.scriptIrcValue(h.netId, "sysinfo", emptyList()))
        assertEquals("", h.vm.scriptIrcValue(h.netId, "sysinfo", listOf("app")))
        h.vm.updateSettings { copy(sysinfoEnabled = true) }
        assertEquals(h.vm.deviceVar("model"), h.vm.sharedVar("model"))
        assertTrue(h.vm.scriptIrcValue(h.netId, "sysinfo", listOf("app")).startsWith("Heidrun v"))
    }

    @Test
    fun offAReplyWithThePhonesModelLeavesItOut() {
        val h = app { copy(ctcpVersionReply = "my client on a \$model") }
        h.hear(":bob!b@h PRIVMSG me :\u0001VERSION\u0001")
        h.sent { it == "NOTICE bob :\u0001VERSION my client on a\u0001" || it == "NOTICE bob :\u0001VERSION my client on a \u0001" }
    }

    @Test
    fun offAnAliasWithThePhonesModelLeavesItOut() {
        val h = app { copy(commandAliases = commandAliases + ("phone" to "/echo on a \$model.")) }
        h.type("/phone")
        h.waitFor { h.said("on a .") }
        h.vm.updateSettings { copy(sysinfoEnabled = true) }
        h.type("/phone")
        h.waitFor { h.said("on a ${h.vm.deviceVar("model")}.") }
    }

    @Test
    fun theTrackIsntSystemInfo() {
        assertTrue(isNowPlayingVar("track"))
        assertTrue(isNowPlayingVar("playstate"))
        assertFalse(isNowPlayingVar("state"))
        assertFalse(isNowPlayingVar("model"))
    }

    @Test
    fun anExtraOffIsntSuggested() {
        assertTrue("sysinfo" in offExtraCommands(UiSettings()))
        assertFalse("sysinfo" in offExtraCommands(UiSettings(sysinfoEnabled = true)))
    }

    @Test
    fun settingsStillOpensItsPageWhenOff() {
        val h = app()
        h.type("/sysinfo settings")
        h.waitFor { h.vm.state.value.settingsRequest == SettingsRequest("SYSINFO") }
    }
}
