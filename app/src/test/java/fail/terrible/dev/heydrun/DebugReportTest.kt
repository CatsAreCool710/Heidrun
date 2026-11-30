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
        names.channel("#heydrun")
        val report = """
            Network: Libera.Chat (irc.libera.chat:6697, TLS)
              12:00:01 << :alice!~a@192.168.1.20 PRIVMSG #heydrun :seashell: hi
              12:00:02 >> PRIVMSG #heydrun :alice: hello
              12:00:03 << :alice!~a@2001:470:1:2:3::9 JOIN #rust
              12:00:04 << :tungsten.libera.chat 001 seashell :Welcome
        """.trimIndent()
        val hidden = names.hide(report)
        for (name in listOf("Libera.Chat", "irc.libera.chat", "seashell", "#heydrun", "alice", "#rust", "192.168.1.20", "tungsten")) {
            assertFalse("$name still in:\n$hidden", name in hidden)
        }
        assertTrue(hidden, "network1" in hidden && "#chan1" in hidden && "nick1" in hidden && "nick2" in hidden)
        // The same nick is the same stand-in throughout, and times are left alone.
        assertEquals(2, Regex("nick2").findAll(hidden.lines().filter { "PRIVMSG" in it }.joinToString("\n")).count())
        assertTrue(hidden, "12:00:03" in hidden)
    }

    @Test
    fun changedSettingsLeaveOutSecretsAndLists() {
        val s = UiSettings().copy(
            hideHostnames = !UiSettings().hideHostnames,
            extraHighlightWords = listOf("seashell", "heydrun"),
        )
        val changed = changedSettings(s)
        assertTrue(changed.toString(), changed.any { it.startsWith("hideHostnames = ") })
        val words = changed.first { it.startsWith("extraHighlightWords") }
        assertEquals("extraHighlightWords = (2 entries)", words)
        assertTrue(changed.none { "seashell" in it })
        assertEquals(emptyList<String>(), changedSettings(UiSettings()))
    }
}
