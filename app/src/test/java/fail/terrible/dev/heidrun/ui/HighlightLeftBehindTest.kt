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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A notification's highlight, cleared on coming back to the bottom only once it was reached. */
class HighlightLeftBehindTest {
    @Test
    fun oneNotYetScrolledToStays() {
        // Opening another conversation from a notification lands at the bottom first.
        assertFalse(highlightLeftBehind("msg:42", scrolledTo = null, isAtBottom = true))
        assertFalse(highlightLeftBehind("msg:42", scrolledTo = "msg:7", isAtBottom = true))
    }

    @Test
    fun oneScrolledToAndLeftGoes() {
        assertTrue(highlightLeftBehind("msg:42", scrolledTo = "msg:42", isAtBottom = true))
        assertFalse(highlightLeftBehind("msg:42", scrolledTo = "msg:42", isAtBottom = false))
        assertFalse(highlightLeftBehind(null, scrolledTo = "msg:42", isAtBottom = true))
    }
}
