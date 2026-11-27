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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.boxlabs.hexdroid.R

/** A channel's tools (topic, modes, key, limit, kick and ban) as a bottom sheet. Moved from ChatScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChannelToolsSheet(
    canBan: Boolean,
    canKick: Boolean,
    canMode: Boolean,
    canTopic: Boolean,
    chanListTab: Int,
    onChanListTabChange: (Int) -> Unit,
    currentModeString: String?,
    isChannel: Boolean,
    onRefreshChannelModes: () -> Unit,
    onSend: (String) -> Unit,
    opsBanType: String,
    onOpsBanTypeChange: (String) -> Unit,
    opsNick: String,
    onOpsNickChange: (String) -> Unit,
    opsReason: String,
    onOpsReasonChange: (String) -> Unit,
    opsTopic: String,
    onOpsTopicChange: (String) -> Unit,
    selBufName: String,
    selNetName: String,
    showChanListSheet: Boolean,
    onShowChanListSheetChange: (Boolean) -> Unit,
    showChanOps: Boolean,
    onShowChanOpsChange: (Boolean) -> Unit,
    topic: String?,
) {
    if (showChanOps && isChannel) {
        // Refresh the channel's modes on open so the toggles reflect the live server state.
        LaunchedEffect(showChanOps, selBufName) {
            if (selBufName.isNotBlank() && selBufName != "*server*") onRefreshChannelModes()
        }
        // contentWindowInsets = WindowInsets(0) so we control insets ourselves.
        // imePadding() goes on the OUTER container, not inside the scroll
        // Named as a pane, so the screen reader says which sheet opened.
        val sheetTitle = stringResource(R.string.chat_channel_tools)
        ModalBottomSheet(
            modifier = Modifier.semantics { paneTitle = sheetTitle },
            onDismissRequest = { onShowChanOpsChange(false) },
            contentWindowInsets = { WindowInsets(0) },
        ) {
            val scrollState = rememberScrollState()
            // Sticky header (title + meta) — never scrolls away
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    stringResource(R.string.chat_channel_tools),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "$selNetName, $selBufName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (currentModeString != null) {
                        Text(
                            currentModeString,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        TextButton(
                            onClick = { onSend("/mode $selBufName") },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                        ) { Text(stringResource(R.string.chat_fetch_modes), style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
            HorizontalDivider()
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {

                // Topic
                if (canTopic) {
                    Text(stringResource(R.string.chat_topic_panel), fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                    OutlinedTextField(
                        value = opsTopic,
                        onValueChange = { onOpsTopicChange(it) },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 4,
                        label = { Text(stringResource(R.string.chat_new_topic)) }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val t = opsTopic.trim()
                            onSend(if (t.isBlank()) "/topic $selBufName" else "/topic $selBufName $t")
                            onShowChanOpsChange(false)
                        }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.set)) }
                        OutlinedButton(onClick = { onOpsTopicChange(topic ?: "") }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.reset)) }
                    }
                    HorizontalDivider()
                }

                // Channel mode toggles
                if (canMode) {
                    Text(stringResource(R.string.chat_modes_panel), fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })

                    // Optimistic local copy of the active simple modes. A switch moves at once and
                    // says it's waiting for the server; the server's answer resets both, and with
                    // no answer in 5 seconds (a refused change) the switches go back to what the
                    // server last said.
                    val serverModes = currentModeString?.removePrefix("+") ?: ""
                    var activeModes by remember(currentModeString) { mutableStateOf(serverModes) }
                    var pendingModes by remember(currentModeString) { mutableStateOf(emptySet<Char>()) }
                    LaunchedEffect(pendingModes) {
                        if (pendingModes.isNotEmpty()) {
                            kotlinx.coroutines.delay(5_000)
                            activeModes = serverModes
                            pendingModes = emptySet()
                        }
                    }
                    val pendingOn = stringResource(R.string.mode_pending_on)
                    val pendingOff = stringResource(R.string.mode_pending_off)

                    @Composable
                    fun ModeToggle(flag: Char, label: String, description: String) {
                        val active = flag in activeModes
                        fun toggle() {
                            val enable = !active
                            // Optimistic update for instant switch movement.
                            activeModes = if (enable) {
                                if (flag in activeModes) activeModes else activeModes + flag
                            } else {
                                activeModes.filter { it != flag }
                            }
                            pendingModes = pendingModes + flag
                            onSend("/mode $selBufName ${if (enable) "+" else "-"}$flag")
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .focusHighlight(RoundedCornerShape(8.dp))
                                .toggleable(value = active, role = Role.Switch, onValueChange = { toggle() })
                                .then(
                                    if (flag in pendingModes) Modifier.semantics {
                                        stateDescription = if (active) pendingOn else pendingOff
                                    } else Modifier
                                )
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Switch(checked = active, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                            Column(Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                "+$flag",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    ModeToggle('n', stringResource(R.string.chat_mode_no_external), stringResource(R.string.chat_mode_no_external_desc))
                    ModeToggle('t', stringResource(R.string.chat_mode_ops_topic), stringResource(R.string.chat_mode_ops_topic_desc))
                    ModeToggle('m', stringResource(R.string.chat_mode_moderated), stringResource(R.string.chat_mode_moderated_desc))
                    ModeToggle('i', stringResource(R.string.chat_mode_invite_only), stringResource(R.string.chat_mode_invite_only_desc))
                    ModeToggle('s', stringResource(R.string.chat_mode_secret), stringResource(R.string.chat_mode_secret_desc))
                    ModeToggle('p', stringResource(R.string.chat_mode_private), stringResource(R.string.chat_mode_private_desc))
                    ModeToggle('r', stringResource(R.string.chat_mode_registered), stringResource(R.string.chat_mode_registered_desc))
                    ModeToggle('c', stringResource(R.string.chat_mode_no_colour), stringResource(R.string.chat_mode_no_colour_desc))
                    ModeToggle('C', stringResource(R.string.chat_mode_no_ctcp), stringResource(R.string.chat_mode_no_ctcp_desc))

                    // Key (password)
                    val setWord = stringResource(R.string.set)
                    val removeWord = stringResource(R.string.ignore_remove)
                    Spacer(Modifier.height(4.dp))
                    val keyLabel = stringResource(R.string.chat_mode_key_label)
                    Text(keyLabel, fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { heading() })
                    var keyInput by remember { mutableStateOf("") }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text(stringResource(R.string.chat_key_password_label)) },
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false)
                        )
                        Button(onClick = {
                            val k = keyInput.trim()
                            if (k.isNotBlank()) onSend("/mode $selBufName +k $k")
                        }, enabled = keyInput.isNotBlank(), modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = "$setWord, $keyLabel" }) { Text(setWord) }
                        OutlinedButton(onClick = { onSend("/mode $selBufName -k *") }, modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = "$removeWord, $keyLabel" }) { Text(removeWord) }
                    }

                    // Limit
                    Spacer(Modifier.height(4.dp))
                    val limitLabel = stringResource(R.string.chat_mode_limit_label)
                    Text(limitLabel, fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { heading() })
                    var limitInput by remember { mutableStateOf("") }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = limitInput,
                            onValueChange = { if (it.all { c -> c.isDigit() }) limitInput = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text(stringResource(R.string.chat_max_users_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Button(onClick = {
                            val l = limitInput.trim()
                            if (l.isNotBlank()) onSend("/mode $selBufName +l $l")
                        }, enabled = limitInput.isNotBlank(), modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = "$setWord, $limitLabel" }) { Text(setWord) }
                        OutlinedButton(onClick = { onSend("/mode $selBufName -l"); limitInput = "" }, modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = "$removeWord, $limitLabel" }) { Text(removeWord) }
                    }

                    HorizontalDivider()
                }

                // Kick / Ban
                if (canKick || canBan) {
                    Text(stringResource(R.string.chat_mode_kick_ban), fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                    OutlinedTextField(
                        value = opsNick,
                        onValueChange = { onOpsNickChange(it) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.chat_nick)) },
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false)
                    )
                    OutlinedTextField(
                        value = opsReason,
                        onValueChange = { onOpsReasonChange(it) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.chat_reason)) }
                    )
                    if (canBan) {
                        Text(
                            stringResource(R.string.chat_ban_by),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "h" to R.string.chat_ban_type_host,
                                "n" to R.string.chat_ban_type_nick,
                                "a" to R.string.chat_ban_type_account,
                                "d" to R.string.chat_ban_type_domain,
                            ).forEach { (kw, label) ->
                                FilterChip(
                                    selected = opsBanType == kw,
                                    onClick = { onOpsBanTypeChange(kw) },
                                    label = { Text(stringResource(label)) },
                                    modifier = Modifier.focusHighlight(RoundedCornerShape(8.dp)),
                                )
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (canKick) {
                            Button(
                                onClick = {
                                    val n = opsNick.trim()
                                    if (n.isNotBlank()) {
                                        val r = opsReason.trim()
                                        onSend(if (r.isBlank()) "/kick $selBufName $n" else "/kick $selBufName $n $r")
                                        onShowChanOpsChange(false)
                                    }
                                }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))
                            ) { Text(stringResource(R.string.chat_kick)) }
                        }
                        if (canBan) {
                            OutlinedButton(
                                onClick = {
                                    val n = opsNick.trim()
                                    if (n.isNotBlank()) {
                                        onSend("/ban $selBufName $n $opsBanType")
                                        onShowChanOpsChange(false)
                                    }
                                }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))
                            ) { Text(stringResource(R.string.chat_ban)) }
                            OutlinedButton(
                                onClick = {
                                    val n = opsNick.trim()
                                    if (n.isNotBlank()) {
                                        val r = opsReason.trim()
                                        onSend(if (r.isBlank()) "/kb $selBufName $n $opsBanType" else "/kb $selBufName $n $opsBanType $r")
                                        onShowChanOpsChange(false)
                                    }
                                }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))
                            ) { Text(stringResource(R.string.chat_kick_ban_btn)) }
                        }
                    }
                    if (canBan) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                onShowChanOpsChange(false)
                                onChanListTabChange(0)
                                onShowChanListSheetChange(true)
                            }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))
                        ) { Text(stringResource(R.string.chat_channel_lists)) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
