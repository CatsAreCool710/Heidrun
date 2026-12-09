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

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** With a physical keyboard, typing in the chat goes to the message field, but not from another field. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
class TypingGoesToMessageTest {
    @get:Rule
    val rule = createComposeRule()

    private val redirected = StringBuilder()
    private var search by mutableStateOf("")
    private val searchFocus = FocusRequester()
    private val itemFocus = FocusRequester()

    private fun show() {
        rule.setContent {
            Column(Modifier.typingGoesToMessage(active = { true }) { redirected.append(it) }) {
                // As the emoji search is.
                BasicTextField(search, { search = it }, Modifier.testTag("search").focusRequester(searchFocus))
                // As a message is.
                Box(Modifier.size(10.dp).testTag("item").focusRequester(itemFocus).focusable())
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun anotherFieldKeepsWhatsTypedInIt() {
        show()
        rule.runOnIdle { searchFocus.requestFocus() }
        rule.onNodeWithTag("search").performKeyInput { pressKey(Key.A) }
        rule.waitForIdle()
        assertEquals("a", search)
        assertEquals("", redirected.toString())
    }

    @Test
    fun typingOnAMessageGoesToTheField() {
        show()
        rule.runOnIdle { itemFocus.requestFocus() }
        rule.onNodeWithTag("item").performKeyInput { pressKey(Key.A) }
        rule.waitForIdle()
        assertEquals("a", redirected.toString())
    }
}
