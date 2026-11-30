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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** MODE lines: each change with the argument it takes, and who gains or loses op, voice and the like. */
class ModeParsingTest {
    private val harnesses = mutableListOf<IrcTestHarness>()

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    private fun client(isupport: String? = null): IrcClient {
        val welcome = if (isupport == null) DEFAULT_WELCOME
            else listOf(":srv 001 me :Welcome", ":srv 005 me $isupport :are supported", ":srv 376 me :End of MOTD")
        val h = IrcTestHarness("echo-message", welcome).also { harnesses += it }
        return h.client
    }

    private fun IrcClient.changes(modes: String, vararg args: String) =
        parseModeChanges(modes, args.toList()).map { (if (it.adding) "+" else "-") + it.mode + (it.arg?.let { a -> " $a" } ?: "") }

    private fun IrcClient.people(modes: String, vararg args: String) =
        parseChannelUserModes("#c", modes, args.toList()).map { (nick, prefix, adding) -> (if (adding) "+" else "-") + prefix + nick }

    @Test
    fun opAndVoiceTakeTheirNicks() {
        val c = client()
        assertEquals(listOf("+o alice", "+v bob"), c.changes("+ov", "alice", "bob"))
        assertEquals(listOf("+@alice", "++bob"), c.people("+ov", "alice", "bob"))
    }

    @Test
    fun keysAndLimitsTakeArgumentsOnlyWhenTheyShould() {
        val c = client()
        // A key always takes one; a limit only when set.
        assertEquals(listOf("+k secret", "+l 10", "-o carol"), c.changes("+kl-o", "secret", "10", "carol"))
        assertEquals(listOf("-@carol"), c.people("+kl-o", "secret", "10", "carol"))
        assertEquals(listOf("-l", "+v dave"), c.changes("-l+v", "dave"))
        assertEquals(listOf("++dave"), c.people("-l+v", "dave"))
    }

    @Test
    fun listModesAndFlagsKeepTheArgumentsInLine() {
        val c = client()
        assertEquals(listOf("+b *!*@a", "-b *!*@b"), c.changes("+b-b", "*!*@a", "*!*@b"))
        // n and t take nothing, so erin is the op.
        assertEquals(listOf("+@erin"), c.people("+nto", "erin"))
        // An unknown mode is a flag.
        assertEquals(listOf("+X", "+o erin"), c.changes("+Xo", "erin"))
    }

    @Test
    fun theServersOwnModesAndPrefixes() {
        val c = client("CHANTYPES=# PREFIX=(qaohv)~&@%+ CHANMODES=beIq,k,lf,imnpst")
        assertEquals(listOf("+~owner", "+&admin", "+%half"), c.people("+qah", "owner", "admin", "half"))
        // f is type C here: an argument when set, none when removed.
        assertEquals(listOf("+f 5:10", "+o x"), c.changes("+fo", "5:10", "x"))
        assertEquals(listOf("-f", "+o x"), c.changes("-f+o", "x"))
    }

    @Test
    fun missingArgumentsDontBreakIt() {
        val c = client()
        assertEquals(listOf("+o alice", "+o"), c.changes("+oo", "alice"))
        assertEquals(listOf("+@alice"), c.people("+oo", "alice"))
        assertEquals(emptyList<String>(), c.people("", "x"))
    }
}
