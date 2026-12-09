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

import fail.terrible.dev.heidrun.UiMessage
import org.junit.Assert.assertEquals
import org.junit.Test

/** Where the unread separator goes and where Jump to unread lands. */
class UnreadPlacesTest {
    // Five messages, oldest first; the last two unread. Shown newest first, one to a row.
    private val messages = (1L..5L).map { UiMessage(id = it, timeMs = it, from = "bob", text = "m$it") }
    private val reversed = messages.reversed()
    private val rows = reversed.withIndex().associate { (i, m) -> m.id to i }

    @Test
    fun atTheBottomThereIsStillSomewhereToJump() {
        // As a conversation opens, before any scrolling: no separator, but the jump has a place.
        assertEquals(-1 to 1, unreadPlaces(3, showSeparator = false, reversed, rows))
    }

    @Test
    fun scrolledUpTheSeparatorShowsWhereTheJumpGoes() {
        assertEquals(1 to 1, unreadPlaces(3, showSeparator = true, reversed, rows))
    }

    @Test
    fun withNothingUnreadThereIsNeither() {
        assertEquals(-1 to -1, unreadPlaces(-1, showSeparator = true, reversed, rows))
    }
}
