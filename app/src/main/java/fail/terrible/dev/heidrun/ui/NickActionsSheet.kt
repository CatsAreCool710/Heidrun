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

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.SendToMobile
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import fail.terrible.dev.heidrun.addToNotifyList
import fail.terrible.dev.heidrun.bufferKey
import fail.terrible.dev.heidrun.nickModes
import fail.terrible.dev.heidrun.rankActions
import fail.terrible.dev.heidrun.removeFromNotifyList
import androidx.compose.material.icons.filled.Flag
import fail.terrible.dev.heidrun.openReport
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.serverNowMs
import fail.terrible.dev.heidrun.spokenWhile
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.ui.kit.ActionRow
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

/** A person's actions (open a conversation, whois, mention, DCC, ignore, op tools) as a bottom sheet. Moved from ChatScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NickActionsSheet(
    awayNicks: Set<String>,
    botNicks: Set<String>,
    canBan: Boolean,
    canKick: Boolean,
    canMode: Boolean,
    /** Whether you may give and take op and halfop: an op or above. */
    canGiveOp: Boolean = canMode,
    confirmAutoAcceptFor: String?,
    onConfirmAutoAcceptForChange: (String?) -> Unit,
    isChannel: Boolean,
    mention: (String) -> Unit,
    metadataAvatars: Map<String, String>,
    metadataDisplayNames: Map<String, String>,
    metadataStatuses: Map<String, String>,
    myNick: String,
    nickDisplayByBase: Map<String, String>,
    nickPrefix: (String) -> Char?,
    onDccChat: Function1<String, Unit>?,
    onDccSendFile: Function1<String, Unit>?,
    onIgnoreNick: (String, String) -> Unit,
    onIgnoreNotifications: (String, String) -> Unit,
    onSelectBuffer: (String) -> Unit,
    onSend: (String) -> Unit,
    onSetDccAutoAccept: (String, String, Boolean) -> Unit,
    onUnignoreNick: (String, String) -> Unit,
    onUnignoreNotifications: (String, String) -> Unit,
    onWhois: (String) -> Unit,
    opsNick: String,
    onOpsNickChange: (String) -> Unit,
    opsReason: String,
    onOpsReasonChange: (String) -> Unit,
    selBufName: String,
    selNetId: String,
    selectedNick: String,
    showChanOps: Boolean,
    onShowChanOpsChange: (Boolean) -> Unit,
    showNickActions: Boolean,
    onShowNickActionsChange: (Boolean) -> Unit,
    state: UiState,
    viewModel: fail.terrible.dev.heidrun.IrcViewModel?,
) {
    if (showNickActions && selectedNick.isNotBlank()) {
        val dccEnabled = state.settings.dccEnabled
        val dccSecure  = state.settings.dccSecure
        // Named as a pane, so the screen reader says which sheet opened.
        val sheetTitle = selectedNick
        ModalBottomSheet(onDismissRequest = { onShowNickActionsChange(false) }, modifier = Modifier.semantics { paneTitle = sheetTitle }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                // Header
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val sheetBase = selectedNick.lowercase()
                    val sheetAvatar = metadataAvatars[sheetBase]
                    val sheetDisplayName = metadataDisplayNames[sheetBase]
                        ?.takeIf { !it.equals(selectedNick, ignoreCase = true) }
                    val sheetStatus = metadataStatuses[sheetBase]
                    val sheetAway = awayNicks.contains(sheetBase)
                    // How long, by the server's clock, as the sheet opens; null when they weren't seen to go.
                    val sheetAwaySince = state.connections[selNetId]?.awaySince?.get(sheetBase)
                    val sheetAwayFor = remember(selNetId, sheetBase, sheetAwaySince) {
                        sheetAwaySince?.let { spokenWhile(((viewModel?.serverNowMs(selNetId) ?: System.currentTimeMillis()) - it) / 1000) }
                    }
                    val sheetBot = botNicks.contains(sheetBase)
                    val sheetExtra = state.connections[selNetId]?.extraMetadata?.get(sheetBase) ?: emptyMap()
                    val sheetUri = androidx.compose.ui.platform.LocalUriHandler.current
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        // Avatar (draft/metadata-2), gated identically to the message rows:
                        // only when image previews are on and this profile is unproxied.
                        if (sheetAvatar != null) {
                            var bmp by remember(sheetAvatar) { mutableStateOf(RemoteImage.cached(sheetAvatar)) }
                            LaunchedEffect(sheetAvatar) { if (bmp == null) bmp = RemoteImage.fetch(sheetAvatar) }
                            bmp?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = null,
                                    filterQuality = FilterQuality.High,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(44.dp).clip(CircleShape),
                                )
                            }
                        }
                        Column {
                            Heading(selectedNick, style = MaterialTheme.typography.titleLarge, fontWeight = null)
                            if (sheetBot) {
                                Text(
                                    stringResource(R.string.nick_bot),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = botLabelColour(),
                                )
                            }
                            if (sheetDisplayName != null) {
                                Text(
                                    sheetDisplayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            sheetExtra["pronouns"]?.let { pr ->
                                Text(
                                    pr,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (sheetAway) {
                                Text(
                                    if (sheetAwayFor != null) stringResource(R.string.nick_away_for, sheetAwayFor)
                                    else stringResource(R.string.nick_away),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else if (sheetStatus != null) {
                                Text(
                                    sheetStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            sheetExtra["bio"]?.let { bio ->
                                Text(
                                    bio,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            sheetExtra["homepage"]?.takeIf { it.startsWith("http://") || it.startsWith("https://") }?.let { hp ->
                                Text(
                                    hp,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .minimumInteractiveComponentSize()
                                        .focusHighlight(RoundedCornerShape(4.dp))
                                        .clickable(role = Role.Button) { runCatching { sheetUri.openUri(hp) } },
                                )
                            }
                        }
                    }
                    // Show mode badge if nick has a prefix (e.g. @, +)
                    val dispNick = nickDisplayByBase[selectedNick.lowercase()]
                    val prefix = dispNick?.let { nickPrefix(it) }
                    if (prefix != null) {
                        // Translated, as it is read aloud too.
                        val badgeLabel = nickModeName(prefix) ?: prefix.toString()
                        val badgeColor = when (prefix) {
                            // Dark enough for the white rank text (4.5:1 or more).
                            '~' -> Color(0xFFB3401A)
                            '&' -> Color(0xFFC62828)
                            '@' -> Color(0xFF1565C0)
                            '%' -> Color(0xFF2E7D32)
                            '+' -> Color(0xFF616161)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = badgeColor
                        ) {
                            Text(
                                badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                HorizontalDivider()

                // ── Communication ───────────────────────────────────────────
                @Composable
                // The kit's row, with this sheet's names for its parts.
                fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, subtitle: String? = null, enabled: Boolean = true, tint: Color? = null, onClick: () -> Unit) =
                    fail.terrible.dev.heidrun.ui.kit.ActionRow(label = label, onClick = onClick, description = subtitle, icon = icon, enabled = enabled, iconTint = tint)

                ActionRow(
                    icon = Icons.AutoMirrored.Filled.Chat,
                    label = stringResource(R.string.nick_open_query),
                    subtitle = stringResource(R.string.nick_open_query_desc),
                    onClick = { onSelectBuffer(bufferKey(selNetId, selectedNick)); onShowNickActionsChange(false) }
                )
                // Mention, used most, before Whois.
                ActionRow(
                    icon = Icons.Default.AlternateEmail,
                    label = stringResource(R.string.nick_mention),
                    subtitle = stringResource(R.string.nick_mention_desc, selectedNick),
                    onClick = { mention(selectedNick); onShowNickActionsChange(false) }
                )
                ActionRow(
                    icon = Icons.Default.PersonSearch,
                    label = stringResource(R.string.nick_whois),
                    subtitle = stringResource(R.string.nick_whois_desc),
                    onClick = { onWhois(selectedNick); onShowNickActionsChange(false) }
                )
                if (viewModel != null && !selectedNick.equals(myNick, ignoreCase = true)) {
                    val watchedNick = state.networks.firstOrNull { it.id == selNetId }?.notifyList.orEmpty()
                        .any { it.equals(selectedNick, ignoreCase = true) }
                    ActionRow(
                        icon = if (watchedNick) Icons.Default.PersonRemove else Icons.Default.PersonAdd,
                        label = stringResource(if (watchedNick) R.string.nick_notify_remove else R.string.nick_notify_add),
                        subtitle = stringResource(if (watchedNick) R.string.nick_notify_remove_desc else R.string.nick_notify_add_desc),
                        onClick = {
                            if (watchedNick) viewModel.removeFromNotifyList(selNetId, selectedNick)
                            else viewModel.addToNotifyList(selNetId, selectedNick)
                            onShowNickActionsChange(false)
                        }
                    )
                    // Let them through Do not disturb, as Android lets starred contacts through its own.
                    val dndAllowed = state.settings.dndAllowNicks.any { it.equals(selectedNick, ignoreCase = true) }
                    ActionRow(
                        icon = if (dndAllowed) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                        label = stringResource(if (dndAllowed) R.string.nick_dnd_deny else R.string.nick_dnd_allow),
                        onClick = {
                            viewModel.sendInput("/dnd " + (if (dndAllowed) "deny " else "allow ") + selectedNick)
                            onShowNickActionsChange(false)
                        }
                    )
                }

                // ── DCC ─────────────────────────────────────────────────────
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Heading(
                    stringResource(R.string.nick_dcc_section),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = null,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                ActionRow(
                    icon = Icons.AutoMirrored.Filled.SendToMobile,
                    label = stringResource(R.string.nick_send_file),
                    subtitle = when {
                        !dccEnabled -> stringResource(R.string.nick_dcc_disabled)
                        dccSecure   -> stringResource(R.string.nick_send_file_desc) + " (SDCC/TLS)"
                        else        -> stringResource(R.string.nick_send_file_desc)
                    },
                    enabled = dccEnabled && onDccSendFile != null,
                    tint = if (dccEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        onShowNickActionsChange(false)
                        onDccSendFile?.invoke(selectedNick)
                    }
                )
                val autoAcceptList = state.networks.firstOrNull { it.id == selNetId }
                    ?.dccAutoAcceptNicks.orEmpty()
                val isAutoAccept = autoAcceptList.any { it.equals(selectedNick, ignoreCase = true) }

                ActionRow(
                    icon = if (isAutoAccept) Icons.Default.DownloadDone else Icons.Default.Download,
                    label = if (isAutoAccept) stringResource(R.string.nick_dcc_auto_off)
                            else stringResource(R.string.nick_dcc_auto_on),
                    subtitle = when {
                        !dccEnabled  -> stringResource(R.string.nick_dcc_disabled)
                        isAutoAccept -> stringResource(R.string.nick_dcc_auto_off_desc)
                        else         -> stringResource(R.string.nick_dcc_auto_on_desc)
                    },
                    enabled = dccEnabled,
                    tint = if (isAutoAccept) MaterialTheme.colorScheme.primary
                           else MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        if (isAutoAccept) {
                            // Turning trust off never needs a confirmation.
                            onSetDccAutoAccept(selNetId, selectedNick, false)
                            onShowNickActionsChange(false)
                        } else {
                            // Turning it on does: files will land on the device with nobody
                            // watching, so the risk is spelled out before it takes effect.
                            onConfirmAutoAcceptForChange(selectedNick)
                        }
                    }
                )

                ActionRow(
                    icon = Icons.Default.Terminal,
                    label = stringResource(R.string.nick_dcc_chat),
                    subtitle = when {
                        !dccEnabled -> stringResource(R.string.nick_dcc_disabled)
                        dccSecure   -> stringResource(R.string.nick_dcc_chat_desc) + " (SDCC/TLS)"
                        else        -> stringResource(R.string.nick_dcc_chat_desc)
                    },
                    enabled = dccEnabled && onDccChat != null,
                    tint = if (dccEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        onShowNickActionsChange(false)
                        onDccChat?.invoke(selectedNick)
                    }
                )

                // ── User management ─────────────────────────────────────────
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                val ignored = state.networks.firstOrNull { it.id == selNetId }?.ignoredNicks.orEmpty()
                val isIgnored = ignored.any { it.equals(selectedNick, ignoreCase = true) }
                val canIgnore = !selectedNick.equals(myNick, ignoreCase = true)

                ActionRow(
                    icon = if (isIgnored) Icons.Default.VisibilityOff else Icons.Default.Block,
                    label = if (isIgnored) stringResource(R.string.nick_unignore) else stringResource(R.string.nick_ignore),
                    subtitle = if (isIgnored) stringResource(R.string.nick_unignore_desc) else stringResource(R.string.nick_ignore_desc),
                    enabled = canIgnore,
                    tint = if (isIgnored) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        if (isIgnored) onUnignoreNick(selNetId, selectedNick)
                        else onIgnoreNick(selNetId, selectedNick)
                        onShowNickActionsChange(false)
                    }
                )

                // Report them to those who can act on it: this channel's operators or the
                // network's staff, as Heidrun runs no network.
                if (viewModel != null && canIgnore) {
                    ActionRow(
                        icon = Icons.Default.Flag,
                        label = stringResource(R.string.report_action),
                        subtitle = stringResource(R.string.report_nick_desc, selectedNick),
                        enabled = true,
                        tint = MaterialTheme.colorScheme.onSurface,
                        onClick = {
                            onShowNickActionsChange(false)
                            viewModel.openReport(selNetId, selBufName.takeIf { it != "*server*" }, selectedNick)
                        }
                    )
                }

                // Notification mute is independent of a full ignore: the user's messages still
                // appear in the buffer, only the highlight/PM alert is suppressed. State is the
                // presence of an exact bare-nick entry in highlightIgnoreMasks (the same thing
                // onIgnoreNotifications adds); hand-written glob/regex masks aren't reflected
                // here and are left untouched by the unignore path.
                val notifyMasks = state.networks.firstOrNull { it.id == selNetId }?.highlightIgnoreMasks.orEmpty()
                val isNotifyIgnored = notifyMasks.any { it.trim().equals(selectedNick, ignoreCase = true) }

                ActionRow(
                    icon = if (isNotifyIgnored) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                    label = if (isNotifyIgnored) stringResource(R.string.nick_unignore_notifs) else stringResource(R.string.nick_ignore_notifs),
                    subtitle = if (isNotifyIgnored) stringResource(R.string.nick_unignore_notifs_desc) else stringResource(R.string.nick_ignore_notifs_desc),
                    enabled = canIgnore,
                    tint = if (isNotifyIgnored) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        if (isNotifyIgnored) onUnignoreNotifications(selNetId, selectedNick)
                        else onIgnoreNotifications(selNetId, selectedNick)
                        onShowNickActionsChange(false)
                    }
                )

                // ── Channel privileges (ops only) ────────────────────────────
                // Op, halfop and voice, given or taken, as the server has them.
                if (isChannel && (canMode || canKick) && !selectedNick.equals(myNick, ignoreCase = true)) {
                    // Every rank the nick holds, not only the highest shown: an op may be voiced too.
                    val conn = state.connections[selNetId]
                    val pm = conn?.prefixModes ?: "qaohv"
                    val held = viewModel?.nickModes(selNetId, selBufName, selectedNick).orEmpty().ifEmpty {
                        val sym = nickDisplayByBase[selectedNick.lowercase()]?.let { nickPrefix(it) }
                        val at = sym?.let { (conn?.prefixSymbols ?: "~&@%+").indexOf(it) } ?: -1
                        pm.getOrNull(at)?.let { setOf(it) }.orEmpty()
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Heading(
                        stringResource(R.string.nick_privileges),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = null,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )

                    for (a in rankActions(pm, held, canGiveOp = canGiveOp, canVoice = canMode || canKick)) {
                        val (give, take) = when (a.mode) {
                            'o' -> R.string.nick_op to R.string.nick_deop
                            'h' -> R.string.nick_halfop to R.string.nick_dehalfop
                            else -> R.string.nick_voice to R.string.nick_devoice
                        }
                        ActionRow(
                            icon = if (a.mode == 'v') Icons.Default.RecordVoiceOver else Icons.Default.Shield,
                            label = stringResource(if (a.has) take else give),
                            tint = if (a.has) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                            onClick = {
                                onSend("/mode $selBufName ${if (a.has) "-" else "+"}${a.mode} $selectedNick")
                                onShowNickActionsChange(false)
                            }
                        )
                    }
                }

                // ── Moderation (ops only) ────────────────────────────────────
                if (isChannel && (canKick || canBan) && !selectedNick.equals(myNick, ignoreCase = true)) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Heading(
                        stringResource(R.string.nick_moderation),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = null,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    ActionRow(
                        icon = Icons.Default.Gavel,
                        label = stringResource(R.string.nick_kick_ban),
                        subtitle = stringResource(R.string.nick_kick_ban_desc, selectedNick),
                        tint = MaterialTheme.colorScheme.error,
                        onClick = {
                            onOpsNickChange(selectedNick)
                            onOpsReasonChange("")
                            onShowNickActionsChange(false)
                            onShowChanOpsChange(true)
                        }
                    )
                }
            }
        }
    }
}
