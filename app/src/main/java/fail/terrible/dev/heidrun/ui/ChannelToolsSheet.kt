/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.SwitchRow
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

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
    /** The server's mode for registered users only; null hides its switch. */
    registeredOnlyMode: Char? = 'r',
    /** Whether your rank may set a channel mode; a halfop may set fewer than an op. */
    maySet: (Char) -> Boolean = { true },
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
                Heading(stringResource(R.string.chat_channel_tools), style = MaterialTheme.typography.titleMedium, fontWeight = null)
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
                        KitButton(
                            label = stringResource(R.string.chat_fetch_modes),
                            onClick = { onSend("/mode $selBufName") },
                            style = ButtonStyle.TEXT,
                            compact = true,
                            textStyle = MaterialTheme.typography.labelSmall,
                        )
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
                    Heading(stringResource(R.string.chat_topic_panel), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = FontWeight.Bold)
                    KitField(
                        value = opsTopic,
                        onValueChange = { onOpsTopicChange(it) },
                        label = stringResource(R.string.chat_new_topic),
                        singleLine = false,
                        maxLines = 4,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KitButton(label = stringResource(R.string.set), onClick = {
                            // One line: what follows a line break would be said in the channel.
                            val t = fail.terrible.dev.heidrun.oneLine(opsTopic).trim()
                            // Emptied, it clears the topic: /topic with no text only asks for it.
                            onSend(if (t.isBlank()) "/quote TOPIC $selBufName :" else "/topic $selBufName $t")
                            onShowChanOpsChange(false)
                        }, style = ButtonStyle.FILLED)
                        KitButton(label = stringResource(R.string.reset), onClick = { onOpsTopicChange(topic ?: "") })
                    }
                    HorizontalDivider()
                }

                // Channel mode toggles
                if (canMode) {
                    Heading(stringResource(R.string.chat_modes_panel), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = FontWeight.Bold)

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
                        if (!maySet(flag)) return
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
                        // The mode letter after its description; while the server hasn't confirmed, that's its state.
                        SwitchRow(
                            label = label,
                            checked = active,
                            onCheckedChange = { toggle() },
                            modifier = if (flag in pendingModes) Modifier.semantics {
                                stateDescription = if (active) pendingOn else pendingOff
                            } else Modifier,
                            description = "$description (+$flag)",
                        )
                    }

                    ModeToggle('n', stringResource(R.string.chat_mode_no_external), stringResource(R.string.chat_mode_no_external_desc))
                    ModeToggle('t', stringResource(R.string.chat_mode_ops_topic), stringResource(R.string.chat_mode_ops_topic_desc))
                    ModeToggle('m', stringResource(R.string.chat_mode_moderated), stringResource(R.string.chat_mode_moderated_desc))
                    ModeToggle('i', stringResource(R.string.chat_mode_invite_only), stringResource(R.string.chat_mode_invite_only_desc))
                    ModeToggle('s', stringResource(R.string.chat_mode_secret), stringResource(R.string.chat_mode_secret_desc))
                    ModeToggle('p', stringResource(R.string.chat_mode_private), stringResource(R.string.chat_mode_private_desc))
                    registeredOnlyMode?.let { ModeToggle(it, stringResource(R.string.chat_mode_registered), stringResource(R.string.chat_mode_registered_desc)) }
                    ModeToggle('c', stringResource(R.string.chat_mode_no_colour), stringResource(R.string.chat_mode_no_colour_desc))
                    ModeToggle('C', stringResource(R.string.chat_mode_no_ctcp), stringResource(R.string.chat_mode_no_ctcp_desc))

                    val setWord = stringResource(R.string.set)
                    val removeWord = stringResource(R.string.ignore_remove)
                    // Key (password)
                    if (maySet('k')) {
                        Spacer(Modifier.height(4.dp))
                        val keyLabel = stringResource(R.string.chat_mode_key_label)
                        Heading(keyLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        var keyInput by remember { mutableStateOf("") }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            KitField(
                                value = keyInput,
                                onValueChange = { keyInput = it },
                                label = stringResource(R.string.chat_key_password_label),
                                modifier = Modifier.weight(1f),
                                kind = FieldKind.PLAIN,
                            )
                            KitButton(label = setWord, onClick = {
                                val k = keyInput.trim()
                                if (k.isNotBlank()) onSend("/mode $selBufName +k $k")
                            }, enabled = keyInput.isNotBlank(), description = "$setWord, $keyLabel", style = ButtonStyle.FILLED)
                            KitButton(label = removeWord, onClick = { onSend("/mode $selBufName -k *") }, description = "$removeWord, $keyLabel")
                        }
                    }

                    // Limit
                    if (maySet('l')) {
                        Spacer(Modifier.height(4.dp))
                        val limitLabel = stringResource(R.string.chat_mode_limit_label)
                        Heading(limitLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        var limitInput by remember { mutableStateOf("") }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            KitField(
                                value = limitInput,
                                onValueChange = { if (it.all { c -> c.isDigit() }) limitInput = it },
                                label = stringResource(R.string.chat_max_users_label),
                                modifier = Modifier.weight(1f),
                                kind = FieldKind.NUMBER,
                            )
                            KitButton(label = setWord, onClick = {
                                val l = limitInput.trim()
                                if (l.isNotBlank()) onSend("/mode $selBufName +l $l")
                            }, enabled = limitInput.isNotBlank(), description = "$setWord, $limitLabel", style = ButtonStyle.FILLED)
                            KitButton(label = removeWord, onClick = { onSend("/mode $selBufName -l"); limitInput = "" }, description = "$removeWord, $limitLabel")
                        }
                    }

                    HorizontalDivider()
                }

                // Kick / Ban
                if (canKick || canBan) {
                    Heading(stringResource(R.string.chat_mode_kick_ban), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = FontWeight.Bold)
                    KitField(
                        value = opsNick,
                        onValueChange = { onOpsNickChange(it) },
                        label = stringResource(R.string.chat_nick),
                        kind = FieldKind.PLAIN,
                    )
                    KitField(
                        value = opsReason,
                        onValueChange = { onOpsReasonChange(it) },
                        label = stringResource(R.string.chat_reason),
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
                            KitButton(label = stringResource(R.string.chat_kick), onClick = {
                                    val n = opsNick.trim()
                                    if (n.isNotBlank()) {
                                        val r = opsReason.trim()
                                        onSend(if (r.isBlank()) "/kick $selBufName $n" else "/kick $selBufName $n $r")
                                        onShowChanOpsChange(false)
                                    }
                                }, style = ButtonStyle.FILLED, enabled = opsNick.isNotBlank())
                        }
                        if (canBan) {
                            KitButton(label = stringResource(R.string.chat_ban), onClick = {
                                    val n = opsNick.trim()
                                    if (n.isNotBlank()) {
                                        onSend("/ban $selBufName $n $opsBanType")
                                        onShowChanOpsChange(false)
                                    }
                                }, enabled = opsNick.isNotBlank())
                            KitButton(
                                label = stringResource(R.string.chat_kick_ban_btn),
                                onClick = {
                                    val n = opsNick.trim()
                                    if (n.isNotBlank()) {
                                        val r = opsReason.trim()
                                        onSend(if (r.isBlank()) "/kb $selBufName $n $opsBanType" else "/kb $selBufName $n $opsBanType $r")
                                        onShowChanOpsChange(false)
                                    }
                                },
                                enabled = opsNick.isNotBlank(),
                            )
                        }
                    }
                    if (canBan) {
                        Spacer(Modifier.height(8.dp))
                        KitButton(label = stringResource(R.string.chat_channel_lists), onClick = {
                                onShowChanOpsChange(false)
                                onChanListTabChange(0)
                                onShowChanListSheetChange(true)
                            })
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
