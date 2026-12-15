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

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import fail.terrible.dev.heidrun.UiSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The floating window and a bubble follow the app's Text size and Don't dim text, as the main window does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SecondWindowLookTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun textSizeAndDontDimTextApply() {
        var base = 0f
        var scale = 0f
        var faint = Color.Unspecified
        var text = Color.Unspecified
        var fullStrength = false
        rule.setContent {
            base = LocalDensity.current.fontScale
            SecondWindowLook(UiSettings(fontScale = 2f, fullStrengthText = true)) {
                scale = LocalDensity.current.fontScale
                faint = MaterialTheme.colorScheme.onSurfaceVariant
                text = MaterialTheme.colorScheme.onSurface
                fullStrength = LocalFullStrengthText.current
            }
        }
        rule.waitForIdle()
        assertEquals(base * 2f, scale, 0.001f)
        assertEquals(text, faint)
        assertTrue(fullStrength)
    }

    @Test
    fun textSizeIsKeptWithinWhatSettingsOffers() {
        var base = 0f
        var scale = 0f
        rule.setContent {
            base = LocalDensity.current.fontScale
            SecondWindowLook(UiSettings(fontScale = 5f)) { scale = LocalDensity.current.fontScale }
        }
        rule.waitForIdle()
        assertEquals(base * 2f, scale, 0.001f)
    }
}
