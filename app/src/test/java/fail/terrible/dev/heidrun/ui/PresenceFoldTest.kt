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

package fail.terrible.dev.heidrun.ui

import fail.terrible.dev.heidrun.Presence
import fail.terrible.dev.heidrun.UiMessage
import org.junit.Assert.assertEquals
import org.junit.Test

/** Joins, parts and quits folded into one line. */
class PresenceFoldTest {

    private fun join(id: Long) = DisplayItem.Single(
        UiMessage(id = id, timeMs = id * 1000L, from = null, text = "bot$id has joined", presence = Presence.JOIN)
    )

    /** Newest first, as the list has them. */
    private fun fold(vararg ids: Long) = foldPresence(ids.sortedDescending().map(::join), emptySet())

    @Test
    fun aGroupKeepsItsKeyAsItGrows() {
        // A row with a new key is a new row, and the screen reader on it would lose its place,
        // as when a bot joins and leaves over and over.
        val before = fold(1, 2, 3).single()
        val after = fold(1, 2, 3, 4, 5).single()
        assertEquals(3, (before as DisplayItem.Presence).msgs.size)
        assertEquals(5, (after as DisplayItem.Presence).msgs.size)
        assertEquals(before.key, after.key)
    }

    @Test
    fun artFromTwoPeopleIsntOneBlock() {
        fun line(id: Long, from: String) = UiMessage(id = id, timeMs = id * 1000L, from = from, text = "?????")
        // One person's lines within a minute are one piece of art.
        assertEquals(true, sameArtBlock(line(5, "alice"), line(4, "alice")))
        assertEquals(false, sameArtBlock(line(90, "alice"), line(4, "alice")))
        // Someone else's line is theirs, with its own nick, time and actions.
        assertEquals(false, sameArtBlock(line(5, "bob"), line(4, "alice")))
    }

    @Test
    fun anActionIsCopiedAndShownOnOneLineAsOne() {
        val said = UiMessage(id = 1, timeMs = 0, from = "alice", text = "\u0002hello\u0002")
        val waved = UiMessage(id = 2, timeMs = 0, from = "alice", text = "waves", isAction = true)
        val status = UiMessage(id = 3, timeMs = 0, from = null, text = "alice joined")
        assertEquals("<alice> hello", copiedLine(said))
        // As the chat shows it, not as something alice said.
        assertEquals("* alice waves", copiedLine(waved))
        assertEquals("alice joined", copiedLine(status))
        assertEquals("alice: hello", oneLine(said))
        assertEquals("alice waves", oneLine(waved))
        assertEquals("* alice waves", oneLine(waved, star = true))
        assertEquals("alice joined", oneLine(status))
    }

    @Test
    fun rowsWithNoIdOfTheirOwnGetKeysThatDifferAndStay() {
        // Two offers the same in every way still get a key each: a list can't have one twice.
        val keys = occurrenceKeys(listOf("alice:a.txt", "alice:a.txt", "bob:b.txt"))
        assertEquals(3, keys.toSet().size)
        // With the first gone bob's keeps its key, so the focus on it stays on it.
        assertEquals(keys[2], occurrenceKeys(listOf("alice:a.txt", "bob:b.txt"))[1])
    }
}
