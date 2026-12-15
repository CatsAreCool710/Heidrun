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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a debug report leaves out: names when hidden, and secrets and lists from settings. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebugReportTest {
    @Test
    fun namesAreReplacedTheSameWayEachTime() {
        val names = DebugNames()
        names.network("Libera.Chat")
        names.server("irc.libera.chat")
        names.nick("seashell")
        names.channel("#heidrun")
        val report = """
            Network: Libera.Chat (irc.libera.chat:6697, TLS)
              12:00:01 << :alice!~a@192.168.1.20 PRIVMSG #heidrun :seashell: hi
              12:00:02 >> PRIVMSG #heidrun :alice: hello
              12:00:03 << :alice!~a@2001:470:1:2:3::9 JOIN #rust
              12:00:04 << :tungsten.libera.chat 001 seashell :Welcome
        """.trimIndent()
        val hidden = names.hide(report)
        for (name in listOf("Libera.Chat", "irc.libera.chat", "seashell", "#heidrun", "alice", "#rust", "192.168.1.20", "tungsten")) {
            assertFalse("$name still in:\n$hidden", name in hidden)
        }
        assertTrue(hidden, "network1" in hidden && "#chan1" in hidden && "nick1" in hidden && "nick2" in hidden)
        // The same nick is the same stand-in throughout, and times are left alone.
        assertEquals(2, Regex("nick2").findAll(hidden.lines().filter { "PRIVMSG" in it }.joinToString("\n")).count())
        assertTrue(hidden, "12:00:03" in hidden)
    }

    @Test
    fun namesInsideRawLinesAreHiddenToo() {
        val names = DebugNames()
        names.nick("seashell")
        val report = """
              12:00:01 << :tungsten.libera.chat 353 seashell = #heidrun :@alice +bob carol
              12:00:02 << :alice!a@host.example NICK :alicia
              12:00:03 << :alice!a@host.example KICK #heidrun dave :bye
              12:00:04 << :alice!a@host.example MODE #heidrun +ov erin frank
              12:00:05 << @account=gina;time=2026-12-06T12:00:00.000Z :gina2!g@host.example PRIVMSG #heidrun :hi
              12:00:06 << :tungsten.libera.chat 900 seashell seashell!u@host.example hank :You are now logged in as hank
              12:00:07 << :tungsten.libera.chat 311 seashell ivy i host.example * :Ivy Realname
              12:00:08 << :alice!a@host.example INVITE seashell #secret
              12:00:09 << :kim!k@host.example JOIN #heidrun jack :Kim Surname
              12:00:10 << :kim!k@host.example CHGHOST k new.host.example
              12:00:11 << :tungsten.libera.chat 330 seashell kim lena :is logged in as
              12:00:12 >> WHOIS mona
        """.trimIndent()
        val hidden = names.hide(report)
        for (name in listOf("alice", "bob", "carol", "alicia", "dave", "erin", "frank", "gina", "hank", "ivy", "Realname",
                "#secret", "jack", "Surname", "host.example", "lena", "mona")) {
            assertFalse("$name still in:\n$hidden", Regex("(?i)(?<![\\w#])" + Regex.escape(name) + "(?![\\w])").containsMatchIn(hidden))
        }
        // What the lines are still reads.
        assertTrue(hidden, " NICK :" in hidden && " KICK #chan" in hidden && "MODE #chan" in hidden && "+ov " in hidden)
        assertTrue(hidden, ":Real Name" in hidden && "12:00:07" in hidden && " :hi" in hidden)
    }

    @Test
    fun theLoginLineTheServersNameAndTheNetworksAreHidden() {
        val names = DebugNames()
        val report = """
              12:00:01 >> USER seauser 0 * :Sea Shell
              12:00:02 << :tungsten.libera.chat 004 me tungsten.libera.chat solanum-1.0 DGIMQ
              12:00:03 << :tungsten.libera.chat 005 me CHANTYPES=# NETWORK=Libera.Chat :are supported by this server
              12:00:04 << :tungsten.libera.chat NOTICE me :Welcome to Libera.Chat, me
        """.trimIndent()
        val hidden = names.hide(report)
        for (name in listOf("seauser", "Sea", "Shell", "tungsten", "Libera")) {
            assertFalse("$name still in:\n$hidden", Regex("(?i)(?<![\\w#])" + Regex.escape(name) + "(?![\\w])").containsMatchIn(hidden))
        }
        assertTrue(hidden, ">> USER user1 0 * :Real Name" in hidden)
        assertTrue(hidden, " 004 nick1 server1.example solanum-1.0 " in hidden && " NETWORK=network1 " in hidden)
    }

    @Test
    fun changedSettingsLeaveOutSecretsAndLists() {
        val s = UiSettings().copy(
            hideHostnames = !UiSettings().hideHostnames,
            extraHighlightWords = listOf("seashell", "heidrun"),
        )
        val changed = changedSettings(s)
        assertTrue(changed.toString(), changed.any { it.startsWith("hideHostnames = ") })
        val words = changed.first { it.startsWith("extraHighlightWords") }
        assertEquals("extraHighlightWords = (2 entries)", words)
        assertTrue(changed.none { "seashell" in it })
        assertEquals(emptyList<String>(), changedSettings(UiSettings()))
    }
}
