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

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The on-screen keyboard's Enter key starts a new line, or is Send with enterSends. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MessageEditTextTest {
    private fun editorInfo(enterSends: Boolean): EditorInfo {
        val edit = MessageEditText(ApplicationProvider.getApplicationContext())
        edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        edit.imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION
        edit.enterSends = enterSends
        return EditorInfo().also { edit.onCreateInputConnection(it) }
    }

    @Test
    fun enterStartsANewLineAsItStarts() {
        val info = editorInfo(enterSends = false)
        assertNotEquals(0, info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION)
    }

    @Test
    fun withEnterSendsTheKeyboardShowsSend() {
        val info = editorInfo(enterSends = true)
        assertEquals(0, info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION)
        assertEquals(EditorInfo.IME_ACTION_SEND, info.imeOptions and EditorInfo.IME_MASK_ACTION)
        // Still a field of several lines, so long messages wrap.
        assertNotEquals(0, info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE)
    }
}
