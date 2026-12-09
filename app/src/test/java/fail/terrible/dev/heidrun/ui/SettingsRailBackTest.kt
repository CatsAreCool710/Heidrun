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
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** On a wide screen, with the categories beside the page, Back from a page within a page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w900dp-h600dp")
class SettingsRailBackTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var left = 0

    private fun back() {
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    @Test
    fun backFromAPageWithinAPageGoesUpToIt() {
        rule.setContent {
            SettingsScreen(
                state = UiState().let { it.copy(settingsRequest = SettingsRequest(SettingsCategory.NOTIFICATIONS.name)) },
                onBack = { left++ },
                onUpdate = {},
                onOpenNetworks = {},
                onOpenIgnoreList = {},
                onSettingsRequestDone = {},
            )
        }
        rule.waitForIdle()
        val open = hasText(rule.activity.getString(R.string.snote_title)) and hasClickAction()
        rule.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().indices.forEach { i ->
            runCatching { rule.onAllNodes(hasScrollToIndexAction())[i].performScrollToNode(open) }
        }
        rule.onNode(open).performClick()
        rule.waitForIdle()
        back()
        // Up to Notifications, not out of Settings.
        assertEquals(0, left)
        rule.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().indices.forEach { i ->
            runCatching { rule.onAllNodes(hasScrollToIndexAction())[i].performScrollToNode(open) }
        }
        rule.onNode(open).assertExists()
    }
}
