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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.LIKELY_CHANNEL_PREFIXES
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.bouncerOf
import fail.terrible.dev.heidrun.fold
import fail.terrible.dev.heidrun.openPins
import fail.terrible.dev.heidrun.ui.components.LagBar
import fail.terrible.dev.heidrun.watchStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import fail.terrible.dev.heidrun.ui.kit.readsAs
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

/** Whether [key] is a channel on a connected ZNC or soju network, which can detach from it. */
internal fun canDetach(state: UiState, key: String, splitKey: (String) -> Pair<String, String>): Boolean {
    val (netId, name) = splitKey(key)
    val conn = state.connections[netId] ?: return false
    if (!conn.connected || name.isBlank() || name.first() !in conn.chanTypes) return false
    val kind = state.bouncerOf(netId)
    return kind == fail.terrible.dev.heidrun.BouncerKind.ZNC || kind == fail.terrible.dev.heidrun.BouncerKind.SOJU
}

/** One row of the conversation list: a network or conversation, with its unread count and close button. Moved from ChatScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BufferRowItem(
    key: String,
    label: String,
    selected: String,
    meta: fail.terrible.dev.heidrun.UiBuffer?,
    indent: Dp,
    closable: Boolean,
    onClose: () -> Unit, onDetach: (() -> Unit)? = null, onTogglePin: (() -> Unit)? = null, onMovePin: ((up: Boolean) -> Unit)? = null, lagLabel: String? = null, lagProgress: Float? = null, networkIconUrl: String? = null, lagSpoken: String? = null,
    /** A network's row in the buffer list, said as expanded or collapsed, with Expand or Collapse. */
    expanded: Boolean? = null, onToggleExpanded: (() -> Unit)? = null,
    /** Takes the focus, the screen reader's too, as when the row it followed was closed. */
    wantsFocus: Boolean = false,
    drawerState: androidx.compose.material3.DrawerState,
    isWide: Boolean,
    onSelectBuffer: (String) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    splitKey: (String) -> Pair<String, String>,
    state: UiState,
) {
    val unread = meta?.unread ?: 0
    val hi = meta?.highlights ?: 0
    // A private chat with someone on the notify list shows whether they are online.
    val (rowNet, rowName) = splitKey(key)
    val rowConn = state.connections[rowNet]
    val watched = rowName.isNotBlank() && !rowName.startsWith("*") && !rowName.startsWith("DCCCHAT:") &&
        rowName.first() !in (rowConn?.chanTypes ?: LIKELY_CHANNEL_PREFIXES) &&
        state.networks.firstOrNull { it.id == rowNet }?.notifyList.orEmpty().any { rowConn != null && rowConn.fold(it) == rowConn.fold(rowName) }
    val presence: Boolean? = when {
        !watched || rowConn?.connected != true -> null
        else -> rowConn.watchStatus(rowName)
    }

    // Close is one of the row's actions for a screen reader, rather than a stop of its own
    // after every row; touch, keyboard and D-pad still use the button.
    val closeLabel = stringResource(R.string.chat_cd_close_label, label)
    val detachLabel = stringResource(R.string.chat_cd_detach_label, label)
    val pinned = state.channelPrefs[fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor(key)]?.pinned == true
    val pinLabel = stringResource(if (pinned) R.string.buffer_unpin else R.string.buffer_pin, label)
    // Up and down among the network's pins, where there's somewhere to go.
    val pins = if (pinned) state.openPins(rowNet) else emptyList()
    val pinAt = pins.indexOf(fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor(key))
    val upLabel = stringResource(R.string.buffer_pin_up, label)
    val downLabel = stringResource(R.string.buffer_pin_down, label)
    val presenceSaid = presenceDescription(presence)
    val pinnedSaid = stringResource(R.string.buffer_pinned)
    val lagSaid = if (lagLabel.isNullOrBlank()) null
        else if (rowConn?.connected == true) lagSpoken ?: lagLabel
        else connectionDescription(rowConn?.connected == true, rowConn?.connecting == true)
    val rowSaid = listOfNotNull(
        label,
        presenceSaid.takeIf { watched },
        pinnedSaid.takeIf { pinned },
        lagSaid,
        unreadDescription(unread, hi).ifEmpty { null },
    ).joinToString(", ")
    // A FocusRequester for keyboards, with the focused property for screen readers.
    val rowFocus = remember { FocusRequester() }
    LaunchedEffect(wantsFocus) { if (wantsFocus) runCatching { rowFocus.requestFocus() } }
    Column(
        Modifier
            .fillMaxWidth()
            .focusHighlight()
            .focusRequester(rowFocus)
            .semantics { if (wantsFocus) focused = true }
            .clickable {
                scope.launch { if (!isWide) drawerState.close() }
                onSelectBuffer(key)
            }
            .then(
                if (closable) Modifier.semantics {
                    // Most used first; Close, which can't be undone from here, last.
                    customActions = listOfNotNull(
                        onTogglePin?.let { t -> CustomAccessibilityAction(pinLabel) { t(); true } },
                        onMovePin?.takeIf { pinAt > 0 }?.let { m -> CustomAccessibilityAction(upLabel) { m(true); true } },
                        onMovePin?.takeIf { pinAt >= 0 && pinAt < pins.lastIndex }?.let { m -> CustomAccessibilityAction(downLabel) { m(false); true } },
                        onDetach?.let { d -> CustomAccessibilityAction(detachLabel) { d(); true } },
                        CustomAccessibilityAction(closeLabel) { onClose(); true },
                    )
                } else Modifier
            )
            // A network's row expands and collapses its conversations: the standard actions,
            // which the screen reader says as its state, rather than the arrow as a stop of its own.
            .then(
                if (expanded != null && onToggleExpanded != null) Modifier.semantics {
                    if (expanded) collapse { onToggleExpanded(); true } else expand { onToggleExpanded(); true }
                } else Modifier
            )
            // The open buffer is announced as selected, not only shown bold. Only it is
            // marked: marking every row has TalkBack say "not selected" before each one.
            .then(if (key == selected) Modifier.semantics { this.selected = true } else Modifier)
            // Its words on the row itself, as its parts say them, so a screen reader can read
            // them by character and word: "#heidrun, Pinned, 3 unread".
            .readsAs(rowSaid)
            .padding(start = indent, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (networkIconUrl != null) {
                var iconBmp by remember(networkIconUrl) { mutableStateOf(RemoteImage.cached(networkIconUrl)) }
                LaunchedEffect(networkIconUrl) { if (iconBmp == null) iconBmp = RemoteImage.fetch(networkIconUrl) }
                iconBmp?.let {
                    Image(
                        bitmap = it,
                        contentDescription = null,
                        filterQuality = FilterQuality.High,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(18.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
            // The name first, then whether they're online, on screen as read: "alice, Online".
            Text(
                text = label,
                fontWeight = if (key == selected) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (watched) {
                PresenceDot(presence, Modifier.padding(start = 6.dp), describe = true)
            }
            Spacer(Modifier.weight(1f))
            if (pinned) {
                // Read as part of the row: "#heidrun, Pinned, 3 unread".
                Icon(
                    androidx.compose.material.icons.Icons.Default.PushPin,
                    contentDescription = stringResource(R.string.buffer_pinned),
                    modifier = Modifier.padding(start = 6.dp).size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!lagLabel.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                val conText = connectionDescription(rowConn?.connected == true, rowConn?.connecting == true)
                Text(
                    lagLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Lag means nothing until connected; say the connection state instead.
                    modifier = if (rowConn?.connected == true) {
                        lagSpoken?.let { Modifier.semantics { contentDescription = it } } ?: Modifier
                    } else Modifier.semantics { contentDescription = conText },
                )
            }

            val badgeDescription = unreadDescription(unread, hi)
            if (hi > 0) {
                Spacer(Modifier.width(8.dp))
                // Marked with @ as well as red, so mentions stand out from unread without colour.
                Badge(
                    containerColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = badgeDescription },
                ) { Text("@$hi") }
            } else if (unread > 0) {
                Spacer(Modifier.width(8.dp))
                Badge(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = badgeDescription },
                ) { Text("$unread") }
            }

            if (closable) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "✕",
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .focusHighlight(RoundedCornerShape(50))
                        .semantics {
                            contentDescription = closeLabel
                            hideFromAccessibility()
                        }
                        .clickable(role = Role.Button) { onClose() }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (lagProgress != null) {
            LagBar(progress = lagProgress, modifier = Modifier.fillMaxWidth(), height = 4.dp)
        }
    }
}
