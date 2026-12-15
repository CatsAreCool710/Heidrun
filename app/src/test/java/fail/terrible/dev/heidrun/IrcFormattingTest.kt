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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Formatting codes taken out, as for what's read aloud, and ANSI colours read into runs. */
class IrcFormattingTest {
    private val C = '\u0003'; private val B = '\u0002'; private val E = '\u001b'

    @Test
    fun coloursAndStylesComeOut() {
        assertEquals("red on blue", stripIrcFormatting("${C}04,02red on blue$C"))
        assertEquals("bold italic under rev strike mono", stripIrcFormatting(
            "${B}bold$B \u001Ditalic\u001D \u001Funder\u001F \u0016rev\u0016 \u001Estrike\u001E \u0011mono\u000F"))
        assertEquals("hex", stripIrcFormatting("\u0004FF0000,00FF00hex\u0004"))
    }

    @Test
    fun aColourTakesTwoDigitsAtMost() {
        // "123": colour 12, then the 3 is text.
        assertEquals("3 apples", stripIrcFormatting("${C}123 apples"))
        assertEquals(" ways", stripIrcFormatting("${C}99 ways"))
    }

    @Test
    fun aCommaIsOnlyPartOfAColourWithADigitAfterIt() {
        assertEquals(",word", stripIrcFormatting("$C,word"))
        assertEquals(",text", stripIrcFormatting("${C}4,text"))
        assertEquals(", 6", stripIrcFormatting("${C}05, 6"))
    }

    @Test
    fun aHexColourIsSixDigitsOrNone() {
        // A \u0004 alone ends a hex colour, so the word after it is text, even one of hex letters.
        assertEquals("[bad]", stripIrcFormatting("\u0004ff0000[\u0004bad\u0004ff0000]"))
        assertEquals("cafe", stripIrcFormatting("\u0004cafe"))
        assertEquals(",beef", stripIrcFormatting("\u0004ff0000,beef"))
        assertEquals("text", stripIrcFormatting("\u0004ff0000,00ff00text"))
    }

    @Test
    fun anUnfinishedTerminalEscapeKeepsTheTextAfterIt() {
        // ESC [ takes only what a CSI sequence can hold: digits and the like, then one final letter.
        assertEquals("Привет мир", stripIrcFormatting("$E[Привет мир"))
        assertEquals("🎉 party", stripIrcFormatting("$E[1;🎉 party"))
        assertEquals("Привет", parseAnsiRuns("$E[Привет").joinToString("") { it.text })
        assertEquals("ok", stripIrcFormatting("$E[1;31mok"))
    }

    @Test
    fun terminalEscapesAndOtherControlsGoButWhitespaceStays() {
        assertEquals("green text", stripIrcFormatting("$E[32mgreen$E[0m text"))
        assertEquals("cursor", stripIrcFormatting("$E[2Jcursor"))
        assertEquals("a\tb\nc", stripIrcFormatting("a\tb\nc\u0007"))
        assertEquals("emoji 🎉 and é", stripIrcFormatting("emoji 🎉 and é"))
        assertEquals("", stripIrcFormatting(""))
    }

    // ---- ANSI ----

    @Test
    fun sgrParameters() {
        assertEquals(listOf(0), sgrParams(""))
        assertEquals(listOf(1, 31), sgrParams("1;31"))
        assertEquals(listOf(0, 1), sgrParams(";1"))
        // The colon forms of 256-colour and RGB, as the semicolon ones.
        assertEquals(listOf(38, 5, 196), sgrParams("38:5:196"))
        assertEquals(listOf(38, 2, 10, 20, 30), sgrParams("38:2::10:20:30"))
        assertEquals(listOf(4), sgrParams("4:3"))
    }

    @Test
    fun ansiRunsCarryTheirStyle() {
        val runs = parseAnsiRuns("$E[1;31mred bold$E[0m plain $E[38;5;21mblue$E[39m $E[48;2;1;2;3mbg")
        assertEquals(listOf("red bold", " plain ", "blue", " ", "bg"), runs.map { it.text })
        assertTrue(runs[0].style.bold)
        assertEquals(0xFFAA0000.toInt(), runs[0].style.fg)
        assertTrue(!runs[1].style.hasAnyStyle())
        assertEquals(0xFF0000FF.toInt(), runs[2].style.fg)
        assertNull(runs[3].style.fg)
        assertEquals(0xFF010203.toInt(), runs[4].style.bg)
    }

    @Test
    fun brightColoursAndTheUnderlineColourArgumentsAreHandled() {
        val runs = parseAnsiRuns("$E[91mbright$E[58;5;9;4munder")
        assertEquals(0xFFFF5555.toInt(), runs[0].style.fg)
        // 58's colour is skipped, not taken for the 4 after it, which underlines.
        assertTrue(runs[1].style.underline)
        assertEquals(0xFFFF5555.toInt(), runs[1].style.fg)
    }
}
