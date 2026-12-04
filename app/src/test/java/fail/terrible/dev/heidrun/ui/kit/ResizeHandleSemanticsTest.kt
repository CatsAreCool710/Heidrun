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

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A pane's resize handle says the pane's share of the screen, not its place in the range. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResizeHandleSemanticsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val fraction = mutableFloatStateOf(0.20f)

    private fun said(): String? {
        rule.waitForIdle()
        return rule.onNodeWithContentDescription("Resize nicklist").fetchSemanticsNode()
            .config.getOrElseNullable(SemanticsProperties.StateDescription) { null }
    }

    @Test
    fun itSaysTheShareOfTheScreenWithTheEnds() {
        rule.setContent {
            Box(
                Modifier.size(40.dp).resizeHandleSemantics(
                    name = "Resize nicklist",
                    fraction = fraction.floatValue,
                    range = 0.20f..0.55f,
                    step = 0.05f,
                    onSet = { fraction.floatValue = it },
                )
            )
        }
        assertEquals("20% of the screen, narrowest", said())
        fraction.floatValue = 0.34f
        assertEquals("34% of the screen", said())
        fraction.floatValue = 0.55f
        assertEquals("55% of the screen, widest", said())
    }
}
