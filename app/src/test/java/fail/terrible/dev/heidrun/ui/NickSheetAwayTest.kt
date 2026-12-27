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

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import fail.terrible.dev.heidrun.NetConnState
import fail.terrible.dev.heidrun.UiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A person's actions say how long they've been away, when that's known. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NickSheetAwayTest {
    @get:Rule
    val rule = createComposeRule()

    private fun open(away: NetConnState) = rule.setContent {
        MaterialTheme {
            NickActionsSheet(
                awayNicks = away.awayNicks, botNicks = emptySet(), canBan = false, canKick = false, canMode = false,
                confirmAutoAcceptFor = null, onConfirmAutoAcceptForChange = {}, isChannel = true, mention = {},
                metadataAvatars = emptyMap(), metadataDisplayNames = emptyMap(), metadataStatuses = emptyMap(),
                myNick = "me", nickDisplayByBase = emptyMap(), nickPrefix = { null }, onDccChat = {}, onDccSendFile = {},
                onIgnoreNick = { _, _ -> }, onIgnoreNotifications = { _, _ -> }, onSelectBuffer = {}, onSend = {},
                onSetDccAutoAccept = { _, _, _ -> }, onUnignoreNick = { _, _ -> }, onUnignoreNotifications = { _, _ -> },
                onWhois = {}, opsNick = "", onOpsNickChange = {}, opsReason = "", onOpsReasonChange = {},
                selBufName = "#c", selNetId = "n", selectedNick = "Bob", showChanOps = false, onShowChanOpsChange = {},
                showNickActions = true, onShowNickActionsChange = {}, state = UiState(connections = mapOf("n" to away)), viewModel = null,
            )
        }
    }

    @Test
    fun howLongTheyHaveBeenAway() {
        open(NetConnState(awayNicks = setOf("bob"), awaySince = mapOf("bob" to System.currentTimeMillis() - 25 * 60_000L)))
        rule.onNodeWithText("Away for 25 minutes").assertExists()
    }

    @Test
    fun onlyAwayWhenTheTimeIsNotKnown() {
        open(NetConnState(awayNicks = setOf("bob")))
        rule.onNodeWithText("Away").assertExists()
    }
}
