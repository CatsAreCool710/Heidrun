/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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
import org.junit.Test

/** /say's escape: text that would run as a command is sent as written instead. */
class SlashEscapeTest {

    private fun runsAsCommand(text: String) = SlashInput.isCommand(SlashInput.stripLeadingFormatting(text))

    @Test
    fun aFormattedSlashIsEscaped() {
        val escaped = SlashInput.escapeIfCommand("\u0002/quit")
        assertEquals("\u0002//quit", escaped)
        assertFalse(runsAsCommand(escaped))
    }

    @Test
    fun plainTextIsLeftAlone() {
        assertEquals("hello", SlashInput.escapeIfCommand("hello"))
        assertEquals("/ :)", SlashInput.escapeIfCommand("/ :)"))
        assertFalse(runsAsCommand(SlashInput.escapeIfCommand("/join #a")))
    }
}
