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

package fail.terrible.dev.heydrun.ui

import fail.terrible.dev.heydrun.Presence
import fail.terrible.dev.heydrun.UiMessage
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
}
