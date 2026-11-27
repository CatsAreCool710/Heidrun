/*
* HexDroidIRC - An IRC Client for Android
* Copyright (C) 2026 boxlabs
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

package com.boxlabs.hexdroid.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.boxlabs.hexdroid.R
import com.boxlabs.hexdroid.UiMessage
import com.boxlabs.hexdroid.UiState
import com.boxlabs.hexdroid.stripIrcFormatting
import kotlinx.coroutines.launch

/** A message's actions (reply, react, copy, delete and the rest) as a bottom sheet. Moved from ChatScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageActionsSheet(
    ctxMsg: UiMessage?,
    state: UiState,
    viewModel: com.boxlabs.hexdroid.IrcViewModel?,
    scope: kotlinx.coroutines.CoroutineScope,
    snackbarHostState: androidx.compose.material3.SnackbarHostState,
    selNetId: String,
    selBufName: String,
    myNick: String,
    hasReactionSupport: Boolean,
    uriHandler: androidx.compose.ui.platform.UriHandler,
    clipboard: androidx.compose.ui.platform.Clipboard,
    onSendReaction: (String, String, Boolean) -> Unit,
    onSend: (String) -> Unit,
    announceCopied: () -> Unit,
    longPressedMessageState: androidx.compose.runtime.MutableState<UiMessage?>,
    selectedMsgIdsState: androidx.compose.runtime.MutableState<Set<Long>>,
    reactionDetailsState: androidx.compose.runtime.MutableState<ReactionDetailsTarget?>,
    pendingReplyState: androidx.compose.runtime.MutableState<UiMessage?>,
    customReactionForState: androidx.compose.runtime.MutableState<String?>,
    copyRangeModeState: androidx.compose.runtime.MutableState<Boolean>,
    confirmRedactState: androidx.compose.runtime.MutableState<Triple<String, String, String>?>,
) {
    var longPressedMessage by longPressedMessageState
    var selectedMsgIds by selectedMsgIdsState
    var reactionDetails by reactionDetailsState
    var pendingReply by pendingReplyState
    var customReactionFor by customReactionForState
    var copyRangeMode by copyRangeModeState
    var confirmRedact by confirmRedactState
    if (ctxMsg != null) {
        val plainCtx = buildString {
            if (ctxMsg.from != null) append("<${ctxMsg.from}> ")
            append(stripIrcFormatting(ctxMsg.text))
        }
        // Named as a pane, so the screen reader says which sheet opened.
        val sheetTitle = stringResource(R.string.chat_message_actions)
        ModalBottomSheet(onDismissRequest = { longPressedMessage = null }, modifier = Modifier.semantics { paneTitle = sheetTitle }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            ) {
                // Preview of the message being acted on
                Text(
                    text = plainCtx,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                // Quick reactions; only for messages with a server msgId (requires message-tags)
                if (ctxMsg.msgId != null) {
                    val reactionsUnsupported = stringResource(R.string.chat_reactions_unsupported)
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        for (emoji in listOf("👍", "👎", "❤️", "😂", "😮", "🎉")) {
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier
                                    .focusHighlight(RoundedCornerShape(24.dp))
                                    .clickable(
                                        role = Role.Button,
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = ripple(bounded = false, radius = 24.dp),
                                    ) {
                                        if (hasReactionSupport) {
                                            onSendReaction(ctxMsg.msgId, emoji, false)
                                            longPressedMessage = null
                                        } else {
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    reactionsUnsupported,
                                                    duration = androidx.compose.material3.SnackbarDuration.Long,
                                                )
                                            }
                                        }
                                    }
                                    .padding(8.dp),
                            )
                        }

                        // Opens the keyboard: draft/react takes arbitrary text.
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.chat_react_custom),
                            modifier = Modifier
                                .focusHighlight(RoundedCornerShape(24.dp))
                                .clickable(
                                    role = Role.Button,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = false, radius = 24.dp),
                                ) {
                                    if (hasReactionSupport) {
                                        customReactionFor = ctxMsg.msgId
                                        longPressedMessage = null
                                    } else {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                reactionsUnsupported,
                                                duration = androidx.compose.material3.SnackbarDuration.Long,
                                            )
                                        }
                                    }
                                }
                                .padding(12.dp),
                        )
                    }
                }
                HorizontalDivider()
                if (ctxMsg.reactions.isNotEmpty()) {
                    val summary = remember(ctxMsg.reactions) {
                        ctxMsg.reactions.entries
                            .sortedWith(compareByDescending<Map.Entry<String, Set<String>>> { it.value.size }.thenBy { it.key })
                            .joinToString("  ") { (text, nicks) -> "$text ${nicks.size}" }
                    }
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.chat_reactions_who)) },
                        supportingContent = { Text(summary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingContent = {
                            Icon(Icons.Filled.EmojiEmotions, contentDescription = null)
                        },
                        modifier = Modifier.focusHighlight().clickable {
                            reactionDetails = ReactionDetailsTarget(ctxMsg.id, null)
                            longPressedMessage = null
                        }
                    )
                }
                // Send again, for one of ours the server refused.
                if (ctxMsg.failed) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.chat_send_again)) },
                        leadingContent = {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                        },
                        modifier = Modifier.focusHighlight().clickable {
                            // "//" keeps a line that starts with "/" from running as a command.
                            onSend(
                                when {
                                    ctxMsg.isAction -> "/me ${ctxMsg.text}"
                                    ctxMsg.text.startsWith("/") -> "/${ctxMsg.text}"
                                    else -> ctxMsg.text
                                }
                            )
                            longPressedMessage = null
                        }
                    )
                }
                // Reply; only for channel/PM messages that have a real sender
                if (ctxMsg.from != null && !ctxMsg.isMotd) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.chat_reply_to, ctxMsg.from)) },
                        leadingContent = {
                            Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null)
                        },
                        modifier = Modifier.focusHighlight().clickable {
                            pendingReply = ctxMsg
                            longPressedMessage = null
                        }
                    )
                }
                // Delete (message-redaction) on any message in a channel or query: the server
                // decides who may delete what, and answers FAIL REDACT when we may not. The
                // buffer updates when the server relays the REDACT back, so a refused delete
                // leaves the message in place. A message without a server msgid can't be named
                // in a REDACT, so it shows the option disabled with the reason.
                if (viewModel != null && ctxMsg.from != null && selBufName != "*server*" &&
                    state.connections[selNetId]?.hasRedactionSupport == true
                ) {
                    val redactId = ctxMsg.msgId
                    val isOwnMsg = ctxMsg.from.equals(myNick, ignoreCase = true)
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.chat_delete_message)) },
                        supportingContent = {
                            Text(
                                stringResource(
                                    when {
                                        redactId == null -> R.string.chat_delete_message_no_id
                                        isOwnMsg -> R.string.chat_delete_message_desc
                                        else -> R.string.chat_delete_message_others_desc
                                    }
                                )
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        },
                        modifier = if (redactId != null) {
                            Modifier.focusHighlight().clickable {
                                confirmRedact = Triple(selNetId, selBufName, redactId)
                                longPressedMessage = null
                            }
                        } else {
                            Modifier.alpha(0.5f).semantics { disabled() }
                        }
                    )
                }
                // Copy
                ListItem(
                    headlineContent = { Text(stringResource(R.string.copy)) },
                    leadingContent = {
                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                    },
                    modifier = Modifier.focusHighlight().clickable {
                        scope.launch {
                            clipboard.setClipEntry(
                                android.content.ClipData.newPlainText("", plainCtx).toClipEntry()
                            )
                        }
                        announceCopied()
                        longPressedMessage = null
                    }
                )
                // Copy messages range picker
                ListItem(
                    headlineContent = { Text(stringResource(R.string.chat_copy_messages)) },
                    supportingContent = { Text(stringResource(R.string.chat_copy_messages_desc)) },
                    leadingContent = {
                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                    },
                    modifier = Modifier.focusHighlight().clickable {
                        val m = longPressedMessage
                        longPressedMessage = null
                        copyRangeMode = true
                        selectedMsgIds = if (m != null) setOf(m.id) else emptySet()
                    }
                )
                // Links contained in the message, listed here too: a quick path from
                // the actions sheet, alongside the inline links themselves.
                val ctxUrls = remember(ctxMsg.id, ctxMsg.text) {
                    messageUrls(ctxMsg.text).distinct().take(5).toList()
                }
                if (ctxUrls.isNotEmpty()) HorizontalDivider()
                for (url in ctxUrls) {
                    ListItem(
                        headlineContent = { Text(url, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingContent = {
                            Icon(Icons.Default.Link, contentDescription = null)
                        },
                        modifier = Modifier.focusHighlight().clickable {
                            longPressedMessage = null
                            runCatching { uriHandler.openUri(url) }
                        }
                    )
                }
            }
        }
    }
}
