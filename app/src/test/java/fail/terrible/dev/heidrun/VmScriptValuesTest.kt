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
import org.junit.Assert.assertTrue
import org.junit.Test

/** What scripts read about you and the people around you, from the app as it is. */
class VmScriptValuesTest : VmTest() {
    private fun VmHarness.value(name: String, vararg args: String) = vm.scriptIrcValue(netId, name, args.toList())

    @Test
    fun someonesAddressAndAccountOnceSeen() {
        val h = app()
        h.join("#c", "alice")
        assertEquals("", h.value("address", "alice"))
        h.hear("@account=alicea :alice!al@host.example PRIVMSG #c :hi")
        assertEquals("alice!al@host.example", h.value("address", "alice"))
        assertEquals("alicea", h.value("account", "alice"))
    }

    @Test
    fun anAccountGoneIsForgotten() {
        val h = app(caps = "echo-message account-tag")
        h.join("#c", "alice")
        h.hear("@account=alicea :alice!al@host.example PRIVMSG #c :hi")
        assertEquals("alicea", h.value("account", "alice"))
        // With account tags on, a line without one is from someone logged out.
        h.hear(":alice!al@host.example PRIVMSG #c :logged out now")
        assertEquals("", h.value("account", "alice"))
        h.hear("@account=alicea :alice!al@host.example PRIVMSG #c :back in")
        h.hear(":alice!al@host.example QUIT :bye")
        // Whoever takes the nick next isn't her.
        assertEquals("", h.value("account", "alice"))
        assertEquals("", h.value("address", "alice"))
    }

    @Test
    fun awayAndBack() {
        val h = app()
        assertEquals("false", h.value("away"))
        h.vm.sendInput("/away out for lunch", serverKey(h.netId))
        h.waitFor { h.value("away") == "true" }
        assertEquals("out for lunch", h.value("awaymsg"))
        h.vm.sendInput("/back", serverKey(h.netId))
        h.waitFor { h.value("away") == "false" }
    }

    @Test
    fun aChannelsModesAndTheServer() {
        val h = app()
        h.join("#c", "alice")
        h.hear(":srv 324 me #c +nt")
        assertEquals("+nt", h.value("chanmodes", "#c"))
        assertEquals("127.0.0.1", h.value("server"))
    }

    @Test
    fun sysinfoGivesRevealingPartsOnlyWhenSwitchedOn() {
        val h = app { copy(sysinfoEnabled = true) }
        assertTrue(h.value("sysinfo", "app").startsWith("Heidrun v"))
        assertEquals("", h.value("sysinfo", "timezone"))
        h.vm.updateSettings { copy(sysinfoParts = sysinfoParts + "timezone") }
        assertTrue(h.value("sysinfo", "timezone").isNotEmpty())
        assertEquals("", h.value("sysinfo", "nothing-like-it"))
    }
}
