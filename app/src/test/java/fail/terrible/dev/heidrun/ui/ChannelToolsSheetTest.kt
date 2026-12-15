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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.maySetMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Channel tools: the modes your rank may set, by the letters the server uses. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChannelToolsSheetTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val sent = mutableListOf<String>()

    private fun show(isOp: Boolean, isHalfOp: Boolean, registeredOnlyMode: Char?, opsTopic: String = "") = rule.setContent {
        ChannelToolsSheet(
            canBan = maySetMode('b', isOp, isHalfOp), canKick = isHalfOp, canMode = isHalfOp, canTopic = isHalfOp,
            chanListTab = 0, onChanListTabChange = {}, currentModeString = "+nt", isChannel = true,
            onRefreshChannelModes = {}, onSend = { sent += it }, opsBanType = "host", onOpsBanTypeChange = {},
            opsNick = "", onOpsNickChange = {}, opsReason = "", onOpsReasonChange = {}, opsTopic = opsTopic,
            onOpsTopicChange = {}, selBufName = "#c", selNetName = "net", showChanListSheet = false,
            onShowChanListSheetChange = {}, showChanOps = true, onShowChanOpsChange = {}, topic = null,
            registeredOnlyMode = registeredOnlyMode, maySet = { maySetMode(it, isOp, isHalfOp) },
        )
    }

    private fun count(id: Int) = rule.onAllNodesWithText(ctx.getString(id), useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun aHalfopIsOfferedWhatItsServerLetsItSet() {
        show(isOp = false, isHalfOp = true, registeredOnlyMode = 'R')
        assertEquals(1, count(R.string.chat_mode_moderated))
        assertEquals(1, count(R.string.chat_mode_key_label))
        // Secret, private and no colour are for ops.
        assertEquals(0, count(R.string.chat_mode_secret))
        assertEquals(0, count(R.string.chat_mode_no_colour))
        // UnrealIRCd's registered users only is +R.
        rule.onNodeWithContentDescription(ctx.getString(R.string.chat_mode_registered), substring = true)
            .performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("/mode #c +R"), sent)
    }

    @Test
    fun anOpIsOfferedEveryModeAndNoRegisteredOnlyWhereTheServerHasNone() {
        show(isOp = true, isHalfOp = true, registeredOnlyMode = null)
        assertEquals(1, count(R.string.chat_mode_secret))
        assertEquals(1, count(R.string.chat_mode_no_colour))
        assertEquals(0, count(R.string.chat_mode_registered))
    }

    @Test
    fun aTopicWithALineBreakIsSetAsOneLine() {
        // A second line would go to the channel as a message, or run as a command.
        show(isOp = true, isHalfOp = true, registeredOnlyMode = null, opsTopic = "line one\n/quit now")
        rule.onAllNodesWithText(ctx.getString(R.string.set)).onFirst()
            .performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("/topic #c line one /quit now"), sent)
    }

    @Test
    fun setWithTheTopicEmptiedClearsIt() {
        // Asking for the topic instead, as /topic alone does, left no way to clear it here.
        show(isOp = true, isHalfOp = true, registeredOnlyMode = null, opsTopic = "  ")
        rule.onAllNodesWithText(ctx.getString(R.string.set)).onFirst()
            .performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("/quote TOPIC #c :"), sent)
    }
}
