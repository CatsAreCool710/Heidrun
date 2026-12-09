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

/** irssi-style variables in CTCP replies, quit, part and away messages, and aliases. */
class ClientVarsTest {

    private val values = mapOf(
        "J" to "1.8.3", "sysname" to "Android", "sysrelease" to "16", "sysarch" to "arm64-v8a",
        "N" to "alice", "Y" to "Alice Liddell", "Z" to "14:05",
        "manufacturer" to "samsung", "model" to "SM-F776U1", "battery" to "54%", "screenreader" to "TalkBack",
        "usermode" to "+iwx",
    )
    private val asked = mutableListOf<String>()
    private fun lookup(name: String): String? { asked += name; return values[name] }

    @Test
    fun theUsualReplyReadsAsItShould() {
        assertEquals("Heidrun v1.8.3 - running on Android arm64-v8a", expandClientVars("Heidrun v\$J - running on \$sysname \$sysarch", ::lookup))
    }

    @Test
    fun thePhonesVariables() {
        assertEquals("Leaving from a samsung SM-F776U1 at 54%, with TalkBack", expandClientVars("Leaving from a \$manufacturer \$model at \$battery, with \$screenreader", ::lookup))
        assertEquals("alice on Android 16 at 14:05, v1.8.3", expandClientVars("\$N on \$sysname \$sysrelease at \$Z, v\$j", ::lookup))
    }

    @Test
    fun yourOwnUserModes() {
        assertEquals("alice is +iwx", expandClientVars("\$N is \$usermode", ::lookup))
    }

    @Test
    fun onlyWholeNamesAndKnownOnesAreFilledIn() {
        assertEquals("costs \$5, \$unknown \$X \$devices", expandClientVars("costs \$\$5, \$unknown \$X \$devices", ::lookup))
    }

    @Test
    fun valuesAreReadOnlyWhenUsed() {
        assertEquals("plain words", expandClientVars("plain words", ::lookup))
        expandClientVars("on \$model", ::lookup)
        assertEquals(listOf("model"), asked)
        assertTrue("gpu" !in asked)
    }

    @Test
    fun postConnectLinesFillVariablesButNotLogins() {
        assertEquals("/me is on a SM-F776U1", performLineVars("/me is on a \$model", ::lookup))
        assertEquals("/msg NickServ IDENTIFY pa\$\$Nword", performLineVars("/msg NickServ IDENTIFY pa\$\$Nword", ::lookup))
        assertEquals("PASS se\$model", performLineVars("PASS se\$model", ::lookup))
        assertEquals("/oper admin pa\$Nword", performLineVars("/oper admin pa\$Nword", ::lookup))
        assertEquals("/msg NickServ GHOST me pa\$\$", performLineVars("/msg NickServ GHOST me pa\$\$", ::lookup))
        assertEquals("/quote VHOST me pa\$model", performLineVars("/quote VHOST me pa\$model", ::lookup))
        // OperServ isn't OPER as a word.
        assertEquals("/msg OperServ STATS on a SM-F776U1", performLineVars("/msg OperServ STATS on a \$model", ::lookup))
    }

    @Test
    fun everySysinfoPartAndWhatsPlayingIsAVariable() {
        // Each is filled in only if its name is matched: one missing from the list is sent as typed.
        val playing = NowPlayingReader.PLACEHOLDERS.map { if (it == "state") "playstate" else it }
        assertEquals(emptyList<String>(), (SYSINFO_PARTS + playing).filter { it !in CLIENT_VAR_NAMES })
    }
}
