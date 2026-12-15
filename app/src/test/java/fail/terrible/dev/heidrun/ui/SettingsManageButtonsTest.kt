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
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToIndex
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A Manage button says what it manages, so someone moving from button to button hears
 * "Manage, Scripts" rather than only "Manage".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsManageButtonsTest {
    @get:Rule
    val rule = createComposeRule()

    private var state by mutableStateOf(UiState())

    /** What a screen reader says for [n]: its description in place of its text, when it has one. */
    private fun spoken(n: SemanticsNode): String =
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
            ?: n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }

    /** What a screen reader says for the Manage button on [page]. */
    private fun spokenManage(page: SettingsCategory): String {
        state = state.copy(settingsRequest = SettingsRequest(page.name))
        rule.waitForIdle()
        val manage = SemanticsMatcher("a Manage button") { it.config.contains(SemanticsActions.OnClick) && spoken(it).startsWith("Manage") }
        val list = rule.onNode(hasScrollToIndexAction())
        val rows = list.fetchSemanticsNode().config.getOrNull(SemanticsProperties.CollectionInfo)?.rowCount ?: 0
        for (i in 0 until rows) {
            list.performScrollToIndex(i)
            rule.waitForIdle()
            if (rule.onAllNodes(manage).fetchSemanticsNodes().isNotEmpty()) break
        }
        return spoken(rule.onNode(manage).fetchSemanticsNode())
    }

    @Test
    fun manageSaysWhatItManages() {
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
        assertEquals("Manage, Ignore list", spokenManage(SettingsCategory.PRIVACY))
        assertEquals("Manage, Scripts", spokenManage(SettingsCategory.EXTRAS))
    }
}
