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
import org.junit.Assert.assertTrue
import org.junit.Test

/** /names laid out as irssi lays it out: padded columns, filled top to bottom, as many as fit. */
class NamesLayoutTest {
    private val five = listOf('@' to "carol", '+' to "dave", ' ' to "bob", ' ' to "eve", ' ' to "mallory")

    @Test
    fun wideEnoughItsOneRow() {
        assertEquals(listOf("[@carol] [+dave] [ bob] [ eve] [ mallory]"), namesColumns(five, 200))
    }

    @Test
    fun columnsArePaddedToTheirWidestAndFilledTopToBottom() {
        // Three columns of two, two and one: carol, dave; bob, eve; mallory.
        assertEquals(listOf("[@carol] [ bob] [ mallory]", "[+dave ] [ eve]"), namesColumns(five, 30))
    }

    @Test
    fun aNarrowScreenGetsOneColumn() {
        val lines = namesColumns(five, 10)
        assertEquals(5, lines.size)
        assertEquals("[@carol  ]", lines[0])
        assertEquals("[ mallory]", lines[4])
    }

    @Test
    fun theColumnsLineUp() {
        val nicks = (1..20).map { ' ' to "n".repeat(it % 7 + 1) }
        val lines = namesColumns(nicks, 40)
        assertTrue(lines.all { it.length <= 40 })
        // Every row's second item starts at the same place.
        val starts = lines.mapNotNull { l -> l.indexOf("] [").takeIf { it > 0 } }.distinct()
        assertEquals(1, starts.size)
    }

    @Test
    fun countsAreAsIrssiCountsThem() {
        val k = namesCounts(listOf('~', '@', '%', '+', ' ', ' '), "~&@%+")
        assertEquals(listOf(2, 1, 1, 2), k.toList())
    }
}
