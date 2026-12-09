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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** What's open for one conversation closes when another is opened. */
class BufferSheetsTest {
    @Test
    fun aConversationsSheetsCloseWhenAnotherOpens() {
        val ui = ChatScreenState().apply {
            longPressedMessage = UiMessage(id = 1, timeMs = 0, from = "bob", text = "hi")
            confirmRedact = Triple("net", "#a", "m1")
            customReactionFor = "m1"
            showNickActions = true
            showChanOps = true
            showChanListSheet = true
            showTopicQuickEdit = true
            copyRangeMode = true
            selectedMsgIds = setOf(1L)
        }
        ui.closeBufferSheets()
        assertNull(ui.longPressedMessage)
        assertNull(ui.confirmRedact)
        assertNull(ui.customReactionFor)
        assertFalse(ui.showNickActions)
        assertFalse(ui.showChanOps)
        assertFalse(ui.showChanListSheet)
        assertFalse(ui.showTopicQuickEdit)
        assertFalse(ui.copyRangeMode)
        assertEquals(emptySet<Long>(), ui.selectedMsgIds)
    }
}
