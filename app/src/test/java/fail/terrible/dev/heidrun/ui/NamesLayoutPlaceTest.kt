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
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** /names layout is with the other ways the chat shows a command's reply, not the app's look. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NamesLayoutPlaceTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val label get() = ctx.getString(R.string.setting_names_layout)

    private fun show(page: SettingsCategory) {
        rule.setContent {
            SettingsScreen(
                state = UiState(settingsRequest = SettingsRequest(page.name)),
                onBack = {},
                onUpdate = {},
                onOpenNetworks = {},
                onOpenIgnoreList = {},
                onSettingsRequestDone = {},
            )
        }
        rule.waitForIdle()
    }

    private fun scrollsTo() = runCatching { rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasRowWords(label)) }.isSuccess

    @Test
    fun itsOnChatAndMessages() {
        show(SettingsCategory.CHAT)
        assertTrue(scrollsTo())
        rule.onRow(label).assertExists()
    }

    @Test
    fun itsNotOnAppearance() {
        show(SettingsCategory.APPEARANCE)
        assertTrue(!scrollsTo())
    }

    @Test
    fun searchFindsItOnChat() {
        assertTrue(SETTINGS_SEARCH_INDEX.any { it.titleRes == R.string.setting_names_layout && it.category == SettingsCategory.CHAT })
    }
}
