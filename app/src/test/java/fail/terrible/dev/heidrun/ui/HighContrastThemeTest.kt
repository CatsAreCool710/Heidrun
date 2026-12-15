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

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import fail.terrible.dev.heidrun.ui.theme.HeidrunTheme
import fail.terrible.dev.heidrun.data.ThemeMode
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The high contrast themes hold every colour of text to 7:1 on every background it's drawn on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HighContrastThemeTest {
    @get:Rule
    val rule = createComposeRule()

    private fun ratio(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    private fun schemeOf(mode: ThemeMode): ColorScheme {
        var scheme: ColorScheme? = null
        rule.setContent { HeidrunTheme(themeMode = mode) { scheme = MaterialTheme.colorScheme } }
        rule.waitForIdle()
        return scheme!!
    }

    private fun check(mode: ThemeMode) {
        val s = schemeOf(mode)
        // Every surface a card, sheet or screen can have.
        val surfaces = mapOf(
            "surface" to s.surface, "background" to s.background, "surfaceVariant" to s.surfaceVariant,
            "surfaceContainerLowest" to s.surfaceContainerLowest, "surfaceContainerLow" to s.surfaceContainerLow,
            "surfaceContainer" to s.surfaceContainer, "surfaceContainerHigh" to s.surfaceContainerHigh,
            "surfaceContainerHighest" to s.surfaceContainerHighest,
        )
        // Text drawn on those: the text colours, and the accents and error used as text, as a
        // field's error line and a text button are.
        val texts = mapOf(
            "onSurface" to s.onSurface, "onSurfaceVariant" to s.onSurfaceVariant, "onBackground" to s.onBackground,
            "primary" to s.primary, "secondary" to s.secondary, "tertiary" to s.tertiary, "error" to s.error,
        )
        val pairs = texts.flatMap { (t, tc) -> surfaces.map { (b, bc) -> "$t on $b" to (tc to bc) } } + listOf(
            "onPrimary on primary" to (s.onPrimary to s.primary),
            "onSecondary on secondary" to (s.onSecondary to s.secondary),
            "onError on error" to (s.onError to s.error),
            "onErrorContainer on errorContainer" to (s.onErrorContainer to s.errorContainer),
            "onPrimaryContainer on primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
        )
        for ((what, c) in pairs) {
            val r = ratio(c.first, c.second)
            assertTrue("$mode: $what at ${"%.2f".format(r)}:1", r >= 7f)
        }
    }

    @Test
    fun highContrastDarkIsAtSevenToOne() = check(ThemeMode.HIGH_CONTRAST_DARK)

    @Test
    fun highContrastLightIsAtSevenToOne() = check(ThemeMode.HIGH_CONTRAST_LIGHT)
}
