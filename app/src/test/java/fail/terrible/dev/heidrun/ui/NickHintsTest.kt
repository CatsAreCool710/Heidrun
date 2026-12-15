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

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Nicks suggested while typing @ and the start of one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NickHintsTest {
    @get:Rule
    val rule = createComposeRule()

    /**
     * Each a full touch target, as the command and emoji suggestions are: the space it takes in
     * the row, which keeps its neighbours' out of the way, at least 48 dp tall.
     */
    @Test
    fun eachSuggestionIsBigEnoughToTouch() {
        rule.setContent { NickHints("al", listOf("@alice", "alan"), "@al") {} }
        val min = with(rule.density) { 48.dp.roundToPx() }
        for (chip in listOf(rule.onNodeWithContentDescription("alice", substring = true), rule.onNodeWithContentDescription("alan"))) {
            val height = chip.fetchSemanticsNode().layoutInfo.height
            assertTrue("$height px, under $min", height >= min)
        }
    }
}
