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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.script.HexViewParser
import fail.terrible.dev.heidrun.ui.script.ScriptSurface
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A script's view with a number Compose won't lay out, such as a weight of zero, is still shown:
 * Compose throws for each of these while the view is put on screen, which closes the app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScriptViewFaultsTest {
    @get:Rule
    val rule = createComposeRule()

    /** [body] shown as a script's view is: in a column that scrolls, at most 560 dp wide. */
    private fun shows(body: String) {
        val view = HexViewParser(body).parse()
        rule.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    ScriptSurface(view, { _, _ -> }, Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(min = 600.dp))
                }
            }
        }
        rule.onNodeWithText("here").assertExists()
    }

    @Test
    fun aWeightOfZeroOrLess() {
        shows("""column { text "here" weight 0 | row { text "b" weight -1 | text "c" weight NaN } }""")
    }

    @Test
    fun paddingBelowNothing() {
        shows("""surface pad -4 { text "here" }""")
    }

    @Test
    fun aCornerBelowNothing() {
        shows("""column { surface size -5 { text "here" } | button "x" act bg #ff0000 radius -5 }""")
    }

    @Test
    fun aCardSmallerThanNothingOrFarTooBig() {
        shows("""column { text "here" | card "AS" size -10 | card "KH" size 999999999 }""")
    }

    @Test
    fun aSizeFarTooBig() {
        shows("""column { text "here" width 999999999 height 999999999 | spacer size 300000 | image http://x.invalid/a.png size 999999999 }""")
    }

    @Test
    fun paddingAndAGapFarTooBig() {
        shows("""column gap 999999999 pad 999999999 { text "here" | surface pad 999999999 { text "b" } }""")
    }

    @Test
    fun aRingWithNoRatioOrASizeBelowNothing() {
        shows("""column { text "here" | ring ratio NaN { text "a" | text "b" } | ring size -50 { surface felt { text "f" } | text "c" | text "d" } }""")
    }
}
