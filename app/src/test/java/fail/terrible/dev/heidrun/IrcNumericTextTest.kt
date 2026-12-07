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
import org.junit.Test

/**
 * How each numeric is shown, from lines as the ircds send them: the server's own words where it
 * gives them, Heidrun's wording where it doesn't.
 */
class IrcNumericTextTest {
    private val client = IrcClient(IrcConfig(
        host = "irc.example.org", port = 6697, useTls = true, allowInvalidCerts = false,
        nick = "me", altNick = null, username = "u", realname = "r",
    )).apply {
        strings = { id, args -> "s$id" + args.joinToString("") { "|$it" } }
        plurals = { id, n, args -> "p$id#$n" + args.joinToString("") { "|$it" } }
    }

    private fun shown(line: String) = client.formatNumeric(IrcParser().parse(line)!!)
    private fun s(id: Int, vararg args: Any) = "s$id" + args.joinToString("") { "|$it" }

    @Test
    fun aRegisteredNickIsSaidInTheServersWords() {
        // UnrealIRCd, Bahamut and ngIRCd each word it their own way, none naming an account.
        assertEquals("alice is identified for this nick", shown(":irc.example.org 307 me alice :is identified for this nick"))
        assertEquals("alice has identified for this nick", shown(":irc.example.org 307 me alice :has identified for this nick"))
        assertEquals("alice is a registered nick", shown(":irc.example.org 307 me alice :is a registered nick"))
    }
}
