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
import org.junit.Assert.assertNull
import org.junit.Test

/** Where a find result is in the chat, and whether that's only a guess until the list's map has it. */
class FindSpotTest {
    private val reversed = (5L downTo 1L).map { UiMessage(id = it, timeMs = 0, from = "bob", text = "line $it") }

    @Test
    fun theListsMapIsExactAndTheMessagesPlaceIsOnlyAGuess() {
        // Lines 4 and 3 drawn together: the map knows, the messages' order doesn't.
        assertEquals(FindSpot(2, exact = true), findSpot(2L, mapOf(5L to 0, 4L to 1, 3L to 1, 2L to 2, 1L to 3), reversed))
        // Just moved here: the map is still the last conversation's, so wait for it.
        assertEquals(FindSpot(3, exact = false), findSpot(2L, mapOf(99L to 0), reversed))
        assertNull(findSpot(42L, emptyMap(), reversed))
    }
}
