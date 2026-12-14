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

package fail.terrible.dev.heidrun.ui.kit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A one-line field never holds a line break, which pasted into a kick reason or a channel key
 * would become a second line to the server: a message, or a command.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OneLineFieldTest {
    @get:Rule
    val rule = createComposeRule()

    private var value by mutableStateOf("")

    private fun show(singleLine: Boolean = true, kind: FieldKind = FieldKind.TEXT) = rule.setContent {
        KitField(value = value, onValueChange = { value = it }, label = "Reason", singleLine = singleLine, kind = kind)
    }

    @Test
    fun aPastedLineBreakIsASpace() {
        show()
        rule.onNodeWithText("Reason").performTextReplacement("spam\r\n/quit\rnow\n")
        rule.waitForIdle()
        assertEquals("spam /quit now", value)
    }

    @Test
    fun aPasswordLosesTheLineBreakAPasteEndsWith() {
        show(kind = FieldKind.PASSWORD)
        rule.onNodeWithText("Reason").performTextReplacement("hunter2\n")
        rule.waitForIdle()
        assertEquals("hunter2", value)
    }

    @Test
    fun aFieldOfSeveralLinesKeepsThem() {
        show(singleLine = false)
        rule.onNodeWithText("Reason").performTextReplacement("one\ntwo")
        rule.waitForIdle()
        assertEquals("one\ntwo", value)
    }
}
