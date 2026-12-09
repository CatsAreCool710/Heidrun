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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.performScrollToIndex
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Going to a setting finds its row above where the page is scrolled to, as well as below. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsGoToAboveTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(UiState())

    @Test
    fun aRowAboveIsGoneToToo() {
        state = UiState().copy(settingsRequest = SettingsRequest(SettingsCategory.CHAT.name))
        rule.setContent {
            SettingsScreen(
                state = state,
                onBack = {},
                onUpdate = {},
                onOpenNetworks = {},
                onOpenIgnoreList = {},
                onSettingsRequestDone = { state = state.copy(settingsRequest = null) },
            )
        }
        rule.waitForIdle()
        val list = rule.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(list.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.CollectionInfo].rowCount - 1)
        rule.waitForIdle()
        val row = hasContentDescription(rule.activity.getString(R.string.setting_show_timestamps), substring = true)
        rule.onAllNodes(row).fetchSemanticsNodes().let { check(it.isEmpty()) { "set up: scrolled past it" } }
        state = state.copy(settingsRequest = SettingsRequest(SettingsCategory.CHAT.name, SettingTargets.showTimestamps.key))
        rule.waitForIdle()
        rule.onNode(row).assert(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true))
    }
}
