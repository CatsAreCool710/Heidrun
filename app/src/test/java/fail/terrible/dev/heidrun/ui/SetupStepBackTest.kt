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

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import fail.terrible.dev.heidrun.UiSettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Back on a setup step opened by Choose again goes back to Settings, not out of the app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SetupStepBackTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun back() = rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun backOnLookAndFeelGoesBack() {
        var backs = 0
        rule.setContent { LookAndFeelScreen(UiSettings(), {}, {}, onBack = { backs++ }) }
        back()
        assertEquals(1, backs)
    }

    @Test
    fun backOnSoundsAndSpeechGoesBack() {
        var backs = 0
        rule.setContent { SoundsAndSpeechScreen(UiSettings(), {}, {}, onBack = { backs++ }) }
        back()
        assertEquals(1, backs)
    }
}
