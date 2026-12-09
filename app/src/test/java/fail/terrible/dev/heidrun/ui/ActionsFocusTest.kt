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

/** Where the focus goes once the message actions close. */
class ActionsFocusTest {
    private val earlier = UiMessage(id = 1, timeMs = 0, from = "bob", text = "hi")
    private val this_ = UiMessage(id = 2, timeMs = 0, from = "bob", text = "there")

    @Test
    fun backToTheMessageUnlessReplyWasChosen() {
        assertEquals(2L, focusAfterActions(2L, null, null))
        // Reply chosen: the input has it.
        assertNull(focusAfterActions(2L, null, this_))
        assertNull(focusAfterActions(2L, earlier, this_))
        // A reply already waiting, and the actions closed without Reply: back to the message.
        assertEquals(2L, focusAfterActions(2L, earlier, earlier))
    }
}
