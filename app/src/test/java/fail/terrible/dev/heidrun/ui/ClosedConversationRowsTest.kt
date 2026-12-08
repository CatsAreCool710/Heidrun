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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.ClosedConversation
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Kept history's closed conversations: each one stop, opened with a tap, saved or deleted as actions. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClosedConversationRowsTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)

    private val kept = ClosedConversation("n1", "#old", "Libera")
    private val gone = ClosedConversation("n2", "#lost", null)
    private val did = mutableListOf<String>()

    private fun show() {
        rule.setContent {
            SettingsScreen(
                state = UiState().let { it.copy(settings = it.settings.copy(keepHistory = true), settingsRequest = SettingsRequest(SettingsCategory.KEPT_HISTORY.name)) },
                onBack = {},
                onUpdate = {},
                onOpenNetworks = {},
                onOpenIgnoreList = {},
                onSettingsRequestDone = {},
                onListClosed = { listOf(kept, gone) },
                onOpenClosed = { did += "open ${it.buffer}" },
            )
        }
        rule.waitForIdle()
    }

    private fun row(name: String) = rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription(name)).let {
        rule.onNode(hasContentDescription(name)).fetchSemanticsNode().config
    }

    @Test
    fun aClosedConversationIsOneStopWithItsActions() {
        show()
        val name = str(R.string.closed_conversation_on, "#old", "Libera")
        val row = row(name)
        assertEquals(listOf(str(R.string.setting_history_export), str(R.string.setting_history_delete)), row[SemanticsActions.CustomActions].map { it.label })
        assertEquals(str(R.string.closed_open), row[SemanticsActions.OnClick].label)
        row[SemanticsActions.OnClick].action!!()
        assertEquals(listOf("open #old"), did)
    }

    @Test
    fun oneWhoseNetworkIsGoneCantBeOpened() {
        show()
        val row = row(str(R.string.closed_conversation_on, "#lost", str(R.string.closed_network_gone)))
        assertFalse(row.contains(SemanticsActions.OnClick))
        assertEquals(2, row[SemanticsActions.CustomActions].size)
    }
}
