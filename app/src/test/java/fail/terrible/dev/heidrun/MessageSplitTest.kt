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

/** A long message split into lines that each fit: whole characters, with its formatting carried on. */
class MessageSplitTest {
    private val words = (1..80).joinToString(" ") { "word$it" }

    private fun bytes(s: String) = s.toByteArray(Charsets.UTF_8).size

    @Test
    fun boldAndAColourGoOnInTheNextPiece() {
        val text = "\u0002\u000304,01$words"
        val pieces = splitMessageText(text, 100)
        assertTrue(pieces.toString(), pieces.size >= 2)
        for (p in pieces) assertTrue("${bytes(p)} bytes", bytes(p) <= 100)
        for (p in pieces.drop(1)) {
            assertTrue(p, p.startsWith("\u0002"))
            assertTrue(p, "\u000304,01" in p)
        }
        assertEquals(words, pieces.joinToString(" ") { stripIrcFormatting(it) })
    }

    @Test
    fun formattingTurnedOffIsntCarried() {
        val text = "\u0002bold\u0002 \u000304red\u0003 $words"
        val pieces = splitMessageText(text, 100)
        for (p in pieces.drop(1)) {
            assertFalse(p, '\u0002' in p)
            assertFalse(p, '\u0003' in p)
        }
    }

    @Test
    fun aColourChangedWithoutABackgroundKeepsTheOneItHad() {
        val pieces = splitMessageText("\u000304,01red \u00035$words", 100)
        for (p in pieces.drop(1)) assertTrue(p, p.startsWith("\u000305,01"))
    }

    @Test
    fun aColourCodeIsNeverCutFromItsDigits() {
        // The code at every place around where the line is cut.
        for (n in 1..30) {
            val text = "a".repeat(n) + "\u000312,04x" + "b".repeat(40)
            val pieces = splitMessageText(text, 24)
            for (p in pieces) assertTrue("$n: ${bytes(p)} bytes", bytes(p) <= 24)
            // No digits of the code left over as text in the next piece.
            assertEquals("$n: $pieces", stripIrcFormatting(text), pieces.joinToString("") { stripIrcFormatting(it) })
        }
    }

    @Test
    fun anEmojiOfSeveralCharactersIsNeverSplit() {
        // A family joined by zero-width joiners, a flag, a skin tone, and a letter with an accent
        // made of two characters.
        for (g in listOf("\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67", "\uD83C\uDDF3\uD83C\uDDFF", "\uD83D\uDC4D\uD83C\uDFFD", "e\u0301")) {
            val text = g.repeat(30)
            for (max in 20..44) {
                val pieces = splitMessageText(text, max)
                assertEquals(text, pieces.joinToString(""))
                for (p in pieces) {
                    assertTrue("$max: ${bytes(p)} bytes", bytes(p) <= max)
                    assertEquals("$max: $p", 0, p.length % g.length)
                }
            }
        }
    }

    @Test
    fun aShortMessageIsOnePieceAsItIs() {
        assertEquals(listOf("\u0002hi"), splitMessageText("\u0002hi", 100))
    }
}
