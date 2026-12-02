/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun.ui

import android.content.Context
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heydrun.ClosedConversation
import fail.terrible.dev.heydrun.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Choosing what to export: whole networks or any of each, and saying what's missing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HistoryExportDialogTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val kept = listOf(
        ClosedConversation("libera", "#a", "Libera"),
        ClosedConversation("libera", "#b", "Libera"),
        ClosedConversation("oftc", "#c", "OFTC"),
    )

    private fun show() = rule.setContent {
        HistoryExportDialog(ctx.getString(R.string.setting_history_export_all), null, kept, { _, _ -> }, {})
    }

    @Test
    fun aWholeNetworkIsChosenAtOnce() {
        show()
        rule.onNodeWithText(ctx.getString(R.string.export_all_conversations)).assertIsOn().performClick()
        rule.onNodeWithText("#a").assertIsOff()
        rule.onNodeWithText(ctx.getString(R.string.export_all_of_network, "Libera")).performClick()
        rule.onNodeWithText("#a").assertIsOn()
        rule.onNodeWithText("#b").assertIsOn()
        rule.onNodeWithText("#c").assertIsOff()
    }

    @Test
    fun exportingNothingSaysWhatsMissing() {
        show()
        rule.onNodeWithText(ctx.getString(R.string.export_all_conversations)).performClick()
        rule.onNodeWithText(ctx.getString(R.string.export_do)).performClick()
        assertTrue(rule.onAllNodesWithText(ctx.getString(R.string.export_choose_one)).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun oneConversationIsAllInOneFile() {
        rule.setContent {
            HistoryExportDialog(ctx.getString(R.string.setting_history_export), kept.first(), emptyList(), { _, _ -> }, {})
        }
        // The picker shows its choice in a field and says it with its label, so either counts.
        fun shows(text: String) = rule.onAllNodes(
            androidx.compose.ui.test.hasText(text, substring = true) or androidx.compose.ui.test.hasContentDescription(text, substring = true),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().isNotEmpty()
        assertTrue(shows(ctx.getString(R.string.export_split_one)))
        assertTrue(!shows(ctx.getString(R.string.export_split_conversation)))
    }

    @Test
    fun moreThanOneFileIsAlwaysZipped() {
        show()
        rule.onNodeWithText(ctx.getString(R.string.export_zip)).assertIsOn().assertIsNotEnabled()
    }
}
