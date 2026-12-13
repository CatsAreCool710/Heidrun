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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.ThemeColor
import fail.terrible.dev.heidrun.ui.kit.CheckRow
import fail.terrible.dev.heidrun.ui.kit.SwitchRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What the settings rows show and give the screen reader: a switch that shows more settings, one
 * greyed out with its reason, and the button that goes to the setting another waits for.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsPartsScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int) = ctx.getString(id)

    @Test
    fun aRevealingSwitchSaysMoreAppearAndThatTheyWereShown() {
        rule.setContent {
            var on by remember { mutableStateOf(false) }
            SwitchRow("Read aloud", on, { on = it }, reveals = true)
        }
        rule.onRow("Read aloud").assertIsOff()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        rule.onNode(hasWords(str(R.string.settings_more_below))).assertExists()

        rule.onRow("Read aloud").performClick()
        rule.onRow("Read aloud").assertIsOn()
        rule.onNodeWithText(str(R.string.settings_shown_below)).assertExists()
        rule.onNode(hasWords(str(R.string.settings_more_below))).assertDoesNotExist()

        rule.onRow("Read aloud").performClick()
        rule.onNodeWithText(str(R.string.settings_hidden_now)).assertExists()
    }

    @Test
    fun aGreyedSwitchGivesItsReasonAndCantBeChanged() {
        var changed = false
        val reason = "Turn on Show timestamps first."
        rule.setContent { SwitchRow("Read the time", false, { changed = true }, enabled = false, disabledReason = reason) }
        rule.onRow("Read the time").assertIsNotEnabled()
        rule.onNode(hasWords(reason)).assertExists()
        rule.onRow("Read the time").performClick()
        assertFalse(changed)
    }

    @Test
    fun anEnabledSwitchDoesntShowAReason() {
        rule.setContent { SwitchRow("Read the time", false, {}, disabledReason = "Turn on Show timestamps first.") }
        rule.onNode(hasWords("Turn on Show timestamps first.")).assertDoesNotExist()
    }

    @Test
    fun aCheckRowIsACheckboxThatToggles() {
        rule.setContent {
            var on by remember { mutableStateOf(false) }
            CheckRow("Hide names", on, { on = it })
        }
        rule.onRow("Hide names")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assertIsOff().performClick()
        rule.onRow("Hide names").assertIsOn()
    }

    @Test
    fun goToOpensTheSettingItNames() {
        var went: SettingTarget? = null
        rule.setContent {
            CompositionLocalProvider(LocalGoToSetting provides { went = it }) {
                GoToSettingButton(SettingTargets.showTimestamps, R.string.setting_show_timestamps)
            }
        }
        assertNull(went)
        rule.onNodeWithText(ctx.getString(R.string.settings_go_to, str(R.string.setting_show_timestamps))).performClick()
        assertEquals(SettingTargets.showTimestamps, went)
    }

    @Test
    fun theChosenThemeColourIsSaidOnce() {
        rule.setContent { ThemeColorPicker(ThemeColor.DEFAULT, null, {}, {}) }
        val name = str(R.string.theme_colour_default)
        val said = rule.onAllNodes(hasText(name) or hasContentDescription(name), useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals(1, said.size)
    }

    @Test
    fun theTextSizesAreSaidByTheirButtonsNotAgainBetweenThem() {
        var state by mutableStateOf(UiState())
        state = state.copy(settings = state.settings.copy(nicklistFontOffset = 2))
        rule.setContent {
            SettingsScreen(
                state = state,
                onBack = {},
                onUpdate = { f -> state = state.copy(settings = state.settings.f()) },
                onOpenNetworks = {},
                onOpenIgnoreList = {},
                onSettingsRequestDone = { state = state.copy(settingsRequest = null) },
            )
        }
        for ((row, size) in listOf("set_10" to "100%", "set_13" to "+2")) {
            state = state.copy(settingsRequest = SettingsRequest("APPEARANCE", row))
            rule.waitUntil(5_000) {
                rule.onAllNodes(hasStateDescription(size), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(row, 0, rule.onAllNodes(hasText(size, substring = false), useUnmergedTree = true).fetchSemanticsNodes().size)
        }
    }

    @Test
    fun previewPlaysWhatARealEventWould() {
        val all = fail.terrible.dev.heidrun.UiSettings(appSoundsOff = emptySet(), appHapticsOff = emptySet())
        val join = fail.terrible.dev.heidrun.AppSound.JOIN
        val mention = fail.terrible.dev.heidrun.AppSound.MENTION
        // An ordinary event: what its switches have on.
        assertEquals(true to false, previewPlays(all.copy(appSoundsEnabled = true, appHapticsEnabled = false), join))
        assertEquals(false to true, previewPlays(all.copy(appSoundsEnabled = false, appHapticsEnabled = true), join))
        // Both switched off: both, so it can be tried before it's turned on.
        val off = setOf(join.toggle)
        assertEquals(true to true, previewPlays(all.copy(appSoundsEnabled = true, appHapticsEnabled = true, appSoundsOff = off, appHapticsOff = off), join))
        // A mention sounds with In-app sounds off, and vibrates as Vibrate on highlight says
        // with In-app vibration off.
        assertEquals(true to true, previewPlays(all.copy(appSoundsEnabled = false, appHapticsEnabled = true), mention))
        assertEquals(true to true, previewPlays(all.copy(appSoundsEnabled = true, appHapticsEnabled = false, vibrateOnHighlight = true), mention))
        assertEquals(true to false, previewPlays(all.copy(appSoundsEnabled = true, appHapticsEnabled = false, vibrateOnHighlight = false), mention))
    }
}
