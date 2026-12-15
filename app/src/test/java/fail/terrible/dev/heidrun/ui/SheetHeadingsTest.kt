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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiMessage
import fail.terrible.dev.heidrun.UiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The sections of a person's and a message's actions are headings, to jump between. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SheetHeadingsTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun aPersonsActionsHaveHeadings() {
        rule.setContent {
            MaterialTheme {
                NickActionsSheet(
                    awayNicks = emptySet(), botNicks = emptySet(), canBan = true, canKick = true, canMode = true,
                    confirmAutoAcceptFor = null, onConfirmAutoAcceptForChange = {}, isChannel = true, mention = {},
                    metadataAvatars = emptyMap(), metadataDisplayNames = emptyMap(), metadataStatuses = emptyMap(),
                    myNick = "me", nickDisplayByBase = emptyMap(), nickPrefix = { null }, onDccChat = {}, onDccSendFile = {},
                    onIgnoreNick = { _, _ -> }, onIgnoreNotifications = { _, _ -> }, onSelectBuffer = {}, onSend = {},
                    onSetDccAutoAccept = { _, _, _ -> }, onUnignoreNick = { _, _ -> }, onUnignoreNotifications = { _, _ -> },
                    onWhois = {}, opsNick = "", onOpsNickChange = {}, opsReason = "", onOpsReasonChange = {},
                    selBufName = "#c", selNetId = "n", selectedNick = "bob", showChanOps = false, onShowChanOpsChange = {},
                    showNickActions = true, onShowNickActionsChange = {}, state = UiState(), viewModel = null,
                )
            }
        }
        for (id in listOf(R.string.nick_dcc_section, R.string.nick_privileges, R.string.nick_moderation)) {
            rule.onNodeWithText(ctx.getString(id)).assert(isHeading())
        }
    }

    @Test
    fun aMessagesReactionsHaveAHeading() {
        val m = UiMessage(id = 1, timeMs = 0, from = "bob", text = "hi", msgId = "m1")
        rule.setContent {
            MaterialTheme {
                MessageActionsSheet(
                    ctxMsg = m, state = UiState(), viewModel = null, scope = rememberCoroutineScope(),
                    snackbarHostState = remember { SnackbarHostState() }, selNetId = "n", selBufName = "#c", myNick = "me",
                    hasReactionSupport = true, uriHandler = LocalUriHandler.current, clipboard = LocalClipboard.current,
                    onSendReaction = { _, _, _ -> }, onSend = {}, announceCopied = {}, longPressedMessage = m,
                    onLongPressedMessageChange = {}, selectedMsgIds = emptySet(), onSelectedMsgIdsChange = {},
                    reactionDetails = null, onReactionDetailsChange = {}, pendingReply = null, onPendingReplyChange = {},
                    customReactionFor = null, onCustomReactionForChange = {}, copyRangeMode = false,
                    onCopyRangeModeChange = {}, confirmRedact = null, onConfirmRedactChange = {},
                )
            }
        }
        rule.onNodeWithText(ctx.getString(R.string.chat_react_send)).assert(isHeading())
    }
}
