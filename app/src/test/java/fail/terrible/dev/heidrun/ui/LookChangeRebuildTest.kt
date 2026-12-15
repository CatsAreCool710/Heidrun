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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import fail.terrible.dev.heidrun.data.ThemeMode
import fail.terrible.dev.heidrun.UiSettings
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A new theme or font rebuilds the app, except on a setup screen, where you're choosing them:
 * there it would lose your place on the screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LookChangeRebuildTest {
    @get:Rule
    val rule = createComposeRule()

    /** What's remembered under [RebuiltOnLookChange] before and after the theme changes. */
    private fun rememberedAcrossAThemeChange(inSetup: Boolean): Pair<Any, Any> {
        var s by mutableStateOf(UiSettings(themeMode = ThemeMode.DARK))
        val seen = mutableListOf<Any>()
        rule.setContent {
            RebuiltOnLookChange(s, inSetup) { seen += remember { Any() } }
        }
        rule.waitForIdle()
        s = s.copy(themeMode = ThemeMode.LIGHT)
        rule.waitForIdle()
        return seen.first() to seen.last()
    }

    @Test
    fun aSetupScreenKeepsItsPlace() {
        val (before, after) = rememberedAcrossAThemeChange(inSetup = true)
        assertSame(before, after)
    }

    @Test
    fun elsewhereTheAppIsRebuilt() {
        val (before, after) = rememberedAcrossAThemeChange(inSetup = false)
        assertNotSame(before, after)
    }

    /**
     * Settings, where a theme or font is chosen too: opening it and choosing there keep your place,
     * and the app is built anew once you leave it.
     */
    @Test
    fun settingsKeepsItsPlaceAndTheAppIsRebuiltOnLeaving() {
        var s by mutableStateOf(UiSettings(themeMode = ThemeMode.DARK))
        var inSettings by mutableStateOf(false)
        val seen = mutableListOf<Any>()
        rule.setContent {
            RebuiltOnLookChange(s, inSettings) { seen += remember { Any() } }
        }
        rule.waitForIdle()
        val first = seen.last()
        inSettings = true
        rule.waitForIdle()
        assertSame(first, seen.last())
        s = s.copy(themeMode = ThemeMode.LIGHT)
        rule.waitForIdle()
        assertSame(first, seen.last())
        inSettings = false
        rule.waitForIdle()
        assertNotSame(first, seen.last())
    }
}
