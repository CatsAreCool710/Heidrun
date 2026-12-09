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
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Deleting the logs takes away the buttons, so the focus goes to what's left: the logs' size. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsDeleteLogsFocusTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun afterDeletingTheLogsTheirSizeHasTheFocus() {
        var bytes = 5_000L
        rule.setContent {
            SettingsScreen(
                state = UiState().let { it.copy(settingsRequest = SettingsRequest(SettingsCategory.LOGGING.name)) },
                onBack = {},
                onUpdate = {},
                onOpenNetworks = {},
                onOpenIgnoreList = {},
                onSettingsRequestDone = {},
                onMeasureLogs = { bytes },
                onDeleteLogs = { done -> bytes = 0L; done() },
            )
        }
        rule.waitForIdle()
        val delete = hasText(rule.activity.getString(R.string.setting_logs_delete)) and hasClickAction()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(delete)
        rule.onNode(delete).performClick()
        rule.waitForIdle()
        rule.onNode(hasText(rule.activity.getString(R.string.delete)) and hasClickAction()).performClick()
        rule.waitForIdle()
        rule.onNode(hasText(rule.activity.getString(R.string.setting_logs_none)))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true))
    }
}
