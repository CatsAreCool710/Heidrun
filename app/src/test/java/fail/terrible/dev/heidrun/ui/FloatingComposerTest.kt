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

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The floating window's message box: while it has focus the window takes the keyboard and the
 * keys, so Back and a touch on the app behind let go of it, and the app behind has its keys back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
class FloatingComposerTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val keyboard = mutableListOf<Boolean>()
    private var outside by mutableIntStateOf(0)

    private fun show() = rule.setContent {
        FloatingComposer(onSend = {}, onKeyboard = { keyboard += it }, onResize = { _, _ -> }, outsideTouches = outside)
    }

    private val field get() = rule.onNodeWithText(ctx.getString(R.string.bubble_message_hint))

    private fun typing() {
        field.requestFocus()
        rule.waitForIdle()
        assertEquals(true, keyboard.lastOrNull())
    }

    @Test
    fun backLetsGoOfTheKeyboard() {
        show()
        typing()
        field.performKeyInput { pressKey(Key.Back) }
        rule.waitForIdle()
        assertEquals(keyboard.toString(), false, keyboard.lastOrNull())
        // And a touch on the box takes it again.
        typing()
    }

    @Test
    fun aTouchOnTheAppBehindLetsGoOfTheKeyboard() {
        show()
        typing()
        outside++
        rule.waitForIdle()
        assertEquals(keyboard.toString(), false, keyboard.lastOrNull())
    }
}
