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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.FontChoice
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Accessibility's High contrast and Easier-to-read font switches, turned on and off again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VisionShortcutsTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private var state by mutableStateOf(UiState())

    private fun show() {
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
        state = state.copy(settingsRequest = SettingsRequest(SettingsCategory.ACCESSIBILITY.name))
        rule.waitForIdle()
    }

    private fun flip(label: Int) {
        val switch = hasContentDescription(ctx.getString(label), substring = true) and isToggleable()
        val list = rule.onNode(hasScrollToIndexAction())
        val rows = list.fetchSemanticsNode().config.getOrNull(SemanticsProperties.CollectionInfo)?.rowCount ?: 0
        for (i in 0 until rows) {
            if (rule.onAllNodes(switch).fetchSemanticsNodes().isNotEmpty()) break
            list.performScrollToIndex(i)
            rule.waitForIdle()
        }
        rule.onNode(switch).performScrollTo().performClick()
        rule.waitForIdle()
    }

    @Test
    fun highContrastOffPutsBackTheThemeBefore() {
        state = state.copy(settings = state.settings.copy(themeMode = ThemeMode.SYSTEM))
        show()
        flip(R.string.setting_a11y_high_contrast)
        assertEquals(true, state.settings.themeMode == ThemeMode.HIGH_CONTRAST_DARK || state.settings.themeMode == ThemeMode.HIGH_CONTRAST_LIGHT)
        flip(R.string.setting_a11y_high_contrast)
        assertEquals(ThemeMode.SYSTEM, state.settings.themeMode)
    }

    @Test
    fun readableFontOffPutsBackTheFontsBefore() {
        state = state.copy(settings = state.settings.copy(fontChoice = FontChoice.INTER, chatFontChoice = FontChoice.OPEN_SANS))
        show()
        flip(R.string.setting_a11y_readable_font)
        assertEquals(FontChoice.ATKINSON_HYPERLEGIBLE, state.settings.fontChoice)
        flip(R.string.setting_a11y_readable_font)
        assertEquals(FontChoice.INTER, state.settings.fontChoice)
        assertEquals(FontChoice.OPEN_SANS, state.settings.chatFontChoice)
    }
}
