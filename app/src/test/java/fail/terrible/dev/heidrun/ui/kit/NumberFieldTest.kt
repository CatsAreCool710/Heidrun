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
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A setting's number: kept as typed until the field is left, then held to its range. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NumberFieldTest {
    @get:Rule
    val rule = createComposeRule()

    private var value by mutableStateOf(10)
    private val commits = mutableListOf<Int>()
    private var shown by mutableStateOf(true)

    private fun show(range: IntRange = 1..50) = rule.setContent {
        if (shown) KitNumberField(value = value, range = range, onCommit = { value = it; commits += it }, label = "Lines")
    }

    private val field get() = rule.onNodeWithText("Lines")

    /** Types [text] into the field and leaves it with Done. */
    private fun enter(text: String) {
        field.requestFocus()
        field.performTextReplacement(text)
        field.performImeAction()
        rule.waitForIdle()
    }

    @Test
    fun aNumberInRangeIsSavedOnLeaving() {
        show()
        enter("25")
        assertEquals(listOf(25), commits)
        field.assertTextContains("25")
    }

    @Test
    fun tooBigIsTheMostAndTooSmallTheLeast() {
        show()
        enter("99")
        assertEquals(50, value)
        field.assertTextContains("50")
        enter("0")
        assertEquals(1, value)
        field.assertTextContains("1")
    }

    @Test
    fun leftEmptyItGoesBackToWhatItWas() {
        show()
        enter("")
        assertTrue(commits.isEmpty())
        assertEquals(10, value)
        field.assertTextContains("10")
    }

    @Test
    fun theSameNumberIsntSavedAgain() {
        show()
        enter("10")
        assertTrue(commits.isEmpty())
    }

    @Test
    fun onlyDigitsAndNoMoreThanTheMostHas() {
        show(1..500)
        field.requestFocus()
        field.performTextReplacement("1a2-34")
        // Digits only, three of them at most, as 500 has.
        field.assertTextContains("123")
        field.performImeAction()
        rule.waitForIdle()
        assertEquals(123, value)
    }

    @Test
    fun closingTheScreenWhileTypingStillSavesIt() {
        show()
        field.requestFocus()
        field.performTextReplacement("30")
        shown = false
        rule.waitForIdle()
        assertEquals(listOf(30), commits)
    }
}
