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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.BadgedBox
import fail.terrible.dev.heidrun.moveBufferPin
import fail.terrible.dev.heidrun.openMentions
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.setBufferPinned
import fail.terrible.dev.heidrun.ui.components.LagBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import fail.terrible.dev.heidrun.ui.kit.CheckRow
import fail.terrible.dev.heidrun.ui.kit.readsAsBesideButtons
import fail.terrible.dev.heidrun.ui.kit.saidByItsRow
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.isTvDevice
import fail.terrible.dev.heidrun.ui.kit.rememberTellScreenReader

/** The list of networks and conversations, as a drawer or side pane. Moved from ChatScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BufferDrawerPane(
    modifier: Modifier = Modifier,
    buffersByNet: Map<String, NetBuffers>,
    drawerState: androidx.compose.material3.DrawerState,
    isWide: Boolean,
    networkIconOf: (String) -> String?,
    onCollapseAllNetworks: () -> Unit,
    onMarkAllBuffersRead: () -> Unit,
    onReorderNetworks: (Int, Int) -> Unit,
    onSearchFromToolbar: (String, Boolean) -> Unit,
    onSelectBuffer: (String) -> Unit,
    onSend: (String) -> Unit,
    onToggleNetworkExpanded: (String) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    selNetId: String,
    selected: String,
    onShowNotifyListChange: (Boolean) -> Unit,
    splitKey: (String) -> Pair<String, String>,
    state: UiState,
    viewModel: fail.terrible.dev.heidrun.IrcViewModel?,
) {
// Closing a conversation from its row takes the row away, and the screen reader's focus with it,
// which would fall to the top of the list with nothing said. Once it's gone (after the question
// about its history, if that's asked), say so and move the focus to the row after it, or the one
// before. Cleared a moment later, as accessibility events are batched.
var closing by remember { mutableStateOf<Pair<String, String?>?>(null) }
var focusKey by remember { mutableStateOf<String?>(null) }
val tell = rememberTellScreenReader()
val closedLabel = closing?.let { stringResource(R.string.chat_closed_label, splitKey(it.first).second) }
LaunchedEffect(closing, closing?.let { it.first in state.buffers }, state.closeAsk?.key) {
    val (closed, next) = closing ?: return@LaunchedEffect
    when {
        closed !in state.buffers -> {
            closedLabel?.let(tell)
            focusKey = next
            closing = null
        }
        // Asked first whether to keep its history: wait for the answer.
        state.closeAsk?.key == closed -> Unit
        // Not closed after all, or still waiting its turn to be asked.
        else -> { delay(3000); closing = null }
    }
}
LaunchedEffect(focusKey) {
    if (focusKey != null) {
        delay(1000)
        focusKey = null
    }
}
/** Closes [key], whose neighbours in the list are [keys]. */
fun closeFrom(key: String, keys: List<String>) {
    val i = keys.indexOf(key)
    closing = key to (keys.getOrNull(i + 1) ?: keys.getOrNull(i - 1)).takeIf { i >= 0 }
    onSend("/closekey $key")
}
@Composable
fun BufferRow(
    key: String,
    label: String,
    selected: String,
    meta: fail.terrible.dev.heidrun.UiBuffer?,
    indent: Dp,
    closable: Boolean,
    onClose: () -> Unit,
    onDetach: (() -> Unit)? = null,
    lagLabel: String? = null,
    lagProgress: Float? = null,
    networkIconUrl: String? = null,
    lagSpoken: String? = null,
    expanded: Boolean? = null,
    onToggleExpanded: (() -> Unit)? = null,
) {
    BufferRowItem(
        key = key,
        label = label,
        selected = selected,
        meta = meta,
        indent = indent,
        closable = closable,
        onClose = onClose,
        onDetach = onDetach,
        // The server buffer is always first, so only conversations are pinned.
        onTogglePin = if (closable && viewModel != null) ({
            viewModel.setBufferPinned(key, state.channelPrefs[fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor(key)]?.pinned != true)
        }) else null,
        onMovePin = if (closable && viewModel != null) ({ up -> viewModel.moveBufferPin(key, up) }) else null,
        lagLabel = lagLabel,
        lagProgress = lagProgress,
        networkIconUrl = networkIconUrl,
        lagSpoken = lagSpoken,
        expanded = expanded,
        onToggleExpanded = onToggleExpanded,
        wantsFocus = focusKey == key,
        drawerState = drawerState,
        isWide = isWide,
        onSelectBuffer = onSelectBuffer,
        scope = scope,
        splitKey = splitKey,
        state = state,
    )
}
    // Sidebar list plus its drag-to-reorder engine.
    val listState = rememberLazyListState()
    val reorder = rememberGroupReorderState(listState) { key ->
        val k = key as? String
        when {
            k == null -> null
            k.startsWith("h:") -> k.removePrefix("h:")
            k.startsWith("d:") -> k.removePrefix("d:")
            k.startsWith("b:") -> splitKey(k.removePrefix("b:")).first
            else -> null
        }
    }

    // While a drag is in progress the drawer follows this order instead of the stored
    // one, so channels travel with their network. null means use the sort order.
    val dragNetworkOrder = reorder.previewOrder

    // Network of the buffer currently open, so it's never hidden and the tab strip can
    // follow what the user is viewing.
    val openNetId = remember(selected) { splitKey(selected).first }

    // The networks shown in the drawer, after applying the sort order, any live drag
    // reorder, and the per-network "Show in channel switcher" flag. Shared by tree and tabs.
    val visibleNets = remember(state.networks, openNetId, dragNetworkOrder) {
        val naturalOrder = state.networks
            .sortedWith(compareBy({ !it.isFavourite }, { it.sortOrder }, { it.name }))
        val sortedNets = if (dragNetworkOrder != null) {
            val map = naturalOrder.associateBy { it.id }
            dragNetworkOrder.mapNotNull { map[it] } +
                naturalOrder.filter { it.id !in dragNetworkOrder }
        } else naturalOrder
        // Show networks the user keeps in the switcher, plus whichever network holds the
        // buffer you're currently viewing (so opening a hidden network never loses your place).
        sortedNets.filter { it.showInSidebar || it.id == openNetId }
    }

    val sidebarItems = remember(visibleNets, buffersByNet, state.channelsOnly, selected, state.collapsedNetworkIds) {
        val out = mutableListOf<SidebarItem>()
        for (net in visibleNets) {
            val nId = net.id
            val header = net.name
            val grouped = buffersByNet[nId]
            val serverKey = grouped?.serverKey ?: "$nId::*server*"
            val otherKeys = grouped?.others ?: emptyList()

            // A network is expanded unless its id is in the collapsed set.
            // Empty set (default) = all expanded, so every buffer shows at first.
            val expanded = nId !in state.collapsedNetworkIds

            if (state.channelsOnly) {
                out.add(SidebarItem.Header(nId, header, expanded))
            } else {
                // Use the server buffer row as the network "header" to avoid showing the network name twice.
                out.add(SidebarItem.Buffer(serverKey, header, 0.dp, isNetworkHeader = true, netId = nId, expanded = expanded))
            }
            if (expanded) {
                for (k in otherKeys) {
                    val (_, name) = splitKey(k)
                    out.add(SidebarItem.Buffer(k, name, 14.dp))
                }
            }
            out.add(SidebarItem.DividerItem(nId))
        }
        out
    }

    val connectingLabel = stringResource(R.string.bouncer_networks_state_connecting)
    val disconnectedLabel = stringResource(R.string.bouncer_networks_state_disconnected)
    // What a screen reader says for a network's lag: "0.3s" or "…" alone mean little read aloud.
    val lagSpokenFormat = stringResource(R.string.lag_spoken)
    val lagUnmeasured = stringResource(R.string.lag_not_measured)
    val lagSpokenByNet = remember(state.networks, state.connections, lagSpokenFormat, lagUnmeasured) {
        state.networks.associate { net ->
            val ms = state.connections[net.id]?.lagMs
            net.id to (if (ms == null) lagUnmeasured
                else String.format(lagSpokenFormat, String.format(Locale.getDefault(), "%.1f", ms / 1000f)))
        }
    }
    val lagInfoByNet = remember(state.networks, state.connections, connectingLabel, disconnectedLabel) {
        state.networks.associate { net ->
            val con = state.connections[net.id]
            val lagMs = con?.lagMs
            val lagS = if (lagMs == null) null else (lagMs / 1000f)
            val label = when {
                con == null -> "—"
                con.connecting -> connectingLabel
                !con.connected -> disconnectedLabel
                lagS == null -> "…"
                else -> String.format(Locale.getDefault(), "%.1fs", lagS)
            }
            val progress = when {
                lagMs == null -> 0f
                else -> (lagMs / 10_000f).coerceIn(0f, 1f)
            }
            net.id to (label to progress)
        }
    }

    // The pane starts at the left edge of the screen, and a television crops a little of
    // the picture there, so on one it is held further in. Applied here rather than as a
    // margin around the whole app, which showed as a border on every side.
    val edgeInset = if (isTvDevice()) 20.dp else 0.dp
    Column(
        modifier.padding(start = 16.dp + edgeInset, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Side panel toolbar (collapse all, mark all read, search) with the logo at the left.
        // The controls are anchored to the end rather than centred, so on a narrow pane they
        // can't overlap the logo.
        var showSearchDialog by remember { mutableStateOf(false) }
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Image(
                // The app icon, as small as this; the fuller logo is on the About screen.
                painter = painterResource(R.drawable.heidrun_icon),
                contentDescription = null,
                modifier = Modifier
                    .size(24.dp)
                    .align(Alignment.CenterStart)
            )
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onCollapseAllNetworks,
                    modifier = Modifier.focusHighlight(CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.UnfoldLess,
                        contentDescription = stringResource(R.string.buffer_toolbar_collapse_all),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onMarkAllBuffersRead,
                    modifier = Modifier.focusHighlight(CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.MarkChatRead,
                        contentDescription = stringResource(R.string.buffer_toolbar_mark_all_read),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (viewModel != null) {
                    IconButton(
                        onClick = {
                            scope.launch { if (!isWide) drawerState.close() }
                            viewModel.openMentions()
                        },
                        modifier = Modifier.focusHighlight(CircleShape)
                    ) {
                        BadgedBox(badge = {
                            if (state.unseenMentions > 0) {
                                Badge(containerColor = MaterialTheme.colorScheme.error, modifier = Modifier.clearAndSetSemantics {}) {
                                    Text(if (state.unseenMentions > 99) "99+" else "${state.unseenMentions}")
                                }
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Default.AlternateEmail,
                                contentDescription = if (state.unseenMentions > 0) stringResource(R.string.menu_mentions_count, state.unseenMentions)
                                    else stringResource(R.string.menu_mentions),
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (selNetId.isNotBlank() && state.networks.any { it.id == selNetId }) {
                        IconButton(
                            onClick = {
                                scope.launch { if (!isWide) drawerState.close() }
                                onShowNotifyListChange(true)
                            },
                            modifier = Modifier.focusHighlight(CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.People,
                                contentDescription = stringResource(R.string.menu_notify_list),
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { showSearchDialog = true },
                    modifier = Modifier.focusHighlight(CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.buffer_toolbar_search),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(top = 2.dp), thickness = 0.5.dp)

        if (showSearchDialog) {
            var query by remember { mutableStateOf("") }
            // Default to global search
            var globalSearch by remember { mutableStateOf(true) }
            val searchLabel = stringResource(R.string.buffer_toolbar_search_placeholder)
            fun search() {
                onSearchFromToolbar(query, globalSearch)
                showSearchDialog = false
                // Close the drawer so the search-result navigation lands the
                // user directly on the matched message in the chat view rather
                // than leaving the sidebar open obscuring it. Mirrors what
                // happens when the user picks a buffer from the sidebar.
                scope.launch { if (!isWide) drawerState.close() }
            }
            KitDialog(
                title = stringResource(R.string.buffer_toolbar_search_dialog_title),
                onDismiss = { showSearchDialog = false },
                confirm = DialogAction(
                    stringResource(R.string.buffer_toolbar_search_action),
                    blockedBy = if (query.isBlank()) stringResource(R.string.kit_needed, searchLabel) else null,
                ) { search() },
            ) {
                KitField(
                    value = query,
                    onValueChange = { query = it },
                    label = searchLabel,
                    required = true,
                    error = if (tried && query.isBlank()) stringResource(R.string.kit_needed, searchLabel) else null,
                    imeAction = ImeAction.Search,
                    onImeAction = { if (query.isNotBlank()) search() },
                )
                CheckRow(stringResource(R.string.buffer_toolbar_search_global), globalSearch, { globalSearch = it })
            }
        }

        // Current display order of root netIds - kept in sync with sidebarItems
        val netOrder = remember(sidebarItems) {
            sidebarItems.mapNotNull { item ->
                when {
                    item is SidebarItem.Header -> item.netId
                    item is SidebarItem.Buffer && item.isNetworkHeader -> item.netId
                    else -> null
                }
            }
        }
        // Stored order of every network, including the ones hidden from the drawer.
        val fullNetIds = remember(state.networks) {
            state.networks
                .sortedWith(compareBy({ !it.isFavourite }, { it.sortOrder }, { it.name }))
                .map { it.id }
        }
        val favouriteById = remember(state.networks) {
            state.networks.associate { it.id to it.isFavourite }
        }
        // The gesture handler outlives a recomposition, so it reads these rather than
        // capturing the lists and acting on a stale order.
        val currentNetOrder by rememberUpdatedState(netOrder)
        val currentFullNetIds by rememberUpdatedState(fullNetIds)
        val currentFavourites by rememberUpdatedState(favouriteById)

        // Saves the order the network was dropped into.
        val commitNetDrag: (String) -> Unit = { movedId ->
            val dropped = reorder.end()
            if (dropped != null) {
                reorderIndices(currentFullNetIds, dropped, movedId)?.let { (from, to) ->
                    onReorderNetworks(from, to)
                }
            }
        }

        // One position up or down, for the D-pad and the screen reader's actions, which then
        // hear where it went: nothing on screen says so but its place in the list.
        val movedFormat = stringResource(R.string.networks_moved_to)
        val feedback = LocalFeedback.current
        val view = androidx.compose.ui.platform.LocalView.current
        // How far up (negative) or down to the first or last place in the network's group, the
        // favourites or the rest, as far as a drag could take it; null when no more than a step.
        val stepsToEdge: (String, Boolean) -> Int? = { movedId, top ->
            val order = currentNetOrder
            val group = order.filter { currentFavourites[it] == currentFavourites[movedId] }
            val by = order.indexOf(if (top) group.first() else group.last()) - order.indexOf(movedId)
            by.takeIf { kotlin.math.abs(it) > 1 }
        }
        val stepNet: (String, Int) -> Unit = { movedId, delta ->
            val order = currentNetOrder
            val idx = order.indexOf(movedId)
            val target = idx + delta
            if (idx >= 0 && target in order.indices &&
                currentFavourites[movedId] == currentFavourites[order[target]]
            ) {
                val moved = order.toMutableList().also { it.add(target, it.removeAt(idx)) }
                reorderIndices(currentFullNetIds, moved, movedId)?.let { (from, to) ->
                    onReorderNetworks(from, to)
                    val name = state.networks.firstOrNull { it.id == movedId }?.name.orEmpty()
                    feedback(String.format(movedFormat, name, target + 1, order.size))
                }
            }
        }

        // Keep the dropped order on screen until the saved order matches it, so the
        // drawer does not flick back to the old positions while the save is in flight.
        LaunchedEffect(fullNetIds, reorder.previewOrder, reorder.draggedId) {
            if (reorder.draggedId != null) return@LaunchedEffect
            val preview = reorder.previewOrder ?: return@LaunchedEffect
            val settled = fullNetIds.filter { it in preview } == preview.filter { it in fullNetIds }
            if (settled) {
                reorder.clearPreview()
            } else {
                delay(1000)
                reorder.clearPreview()
            }
        }

        if (state.settings.networkTabs) {
            // Tabs mode: a horizontal channel switcher.
            // Avoids a long vertical tree that scrolls poorly, and pairs naturally with the
            // hide-disconnected filter above.
            if (visibleNets.isNotEmpty()) {
                // The active tab follows the open buffer's network (remember re-seeds when
                // openNetId changes); tapping another tab browses it without forcing a switch.
                var pickedNet by remember(openNetId) { mutableStateOf(openNetId) }
                val activeNet = if (visibleNets.any { it.id == pickedNet }) pickedNet
                    else visibleNets.first().id
                val selIdx = visibleNets.indexOfFirst { it.id == activeNet }.coerceIn(0, visibleNets.lastIndex)

                // key() on the visible-network set: same ScrollableTabRow count-change guard as the bottom
                // bar, a shrinking tab list can leave the cached selected index one past the new list during
                // layout and crash. A fresh identity per set discards that stale state.
                key(visibleNets.map { it.id }) {
                SecondaryScrollableTabRow(
                    selectedTabIndex = selIdx,
                    edgePadding = 0.dp,
                    containerColor = Color.Transparent,
                ) {
                    visibleNets.forEachIndexed { i, net ->
                        val con = state.connections[net.id]
                        val dot = when {
                            con?.connected == true  -> MaterialTheme.colorScheme.primary
                            con?.connecting == true -> connectingDotColour()
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val grouped = buffersByNet[net.id]
                        val keys = listOfNotNull(grouped?.serverKey) + (grouped?.others ?: emptyList())
                        var unread = 0; var hi = 0
                        for (k in keys) { val b = state.buffers[k] ?: continue; unread += b.unread; hi += b.highlights }
                        Tab(
                            selected = i == selIdx,
                            onClick = { pickedNet = net.id },
                            modifier = Modifier.focusHighlight(),
                            text = {
                                val conText = connectionDescription(con?.connected == true, con?.connecting == true)
                                val tabBadge = unreadDescription(unread, hi)
                                // Read as one phrase, name first: "Libera, connected, 3 unread".
                                val tabSpoken = listOfNotNull(net.name, conText, tabBadge.takeIf { unread > 0 }).joinToString(", ")
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.clearAndSetSemantics { contentDescription = tabSpoken },
                                ) {
                                    ConnectionDot(con?.connected == true, con?.connecting == true, dot, conText)
                                    networkIconOf(net.id)?.let { iconUrl ->
                                        var tbmp by remember(iconUrl) { mutableStateOf(RemoteImage.cached(iconUrl)) }
                                        LaunchedEffect(iconUrl) { if (tbmp == null) tbmp = RemoteImage.fetch(iconUrl) }
                                        tbmp?.let {
                                            Image(
                                                bitmap = it,
                                                contentDescription = null,
                                                filterQuality = FilterQuality.High,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)),
                                            )
                                        }
                                    }
                                    Text(net.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val badgeText = unreadDescription(unread, hi)
                                    if (unread > 0) {
                                        Badge(
                                            containerColor = if (hi > 0) MaterialTheme.colorScheme.error
                                                             else MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.clearAndSetSemantics { contentDescription = badgeText },
                                        ) { Text((if (hi > 0) "@" else "") + if (unread > 99) "99+" else "$unread") }
                                    }
                                }
                            },
                        )
                    }
                }
                }

                val grouped = buffersByNet[activeNet]
                val serverKey = grouped?.serverKey ?: "$activeNet::*server*"
                val otherKeys = grouped?.others ?: emptyList()
                val netName = visibleNets.first { it.id == activeNet }.name
                val tabLag = lagInfoByNet[activeNet]

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    item(key = "tabsrv:$serverKey") {
                        BufferRow(
                            key = serverKey, label = netName, selected = selected,
                            meta = state.buffers[serverKey], indent = 0.dp,
                            closable = false, onClose = {},
                            lagLabel = tabLag?.first, lagProgress = tabLag?.second, lagSpoken = lagSpokenByNet[activeNet],
                        )
                    }
                    items(otherKeys, key = { "tabbuf:$it" }) { k ->
                        val (_, nm) = splitKey(k)
                        BufferRow(
                            key = k, label = nm, selected = selected,
                            meta = state.buffers[k], indent = 14.dp,
                            closable = true, onClose = { closeFrom(k, listOf(serverKey) + otherKeys) },
                            onDetach = if (canDetach(state, k, splitKey)) ({ onSend("/detach $k") }) else null,
                        )
                    }
                }
            }
        } else {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize(),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            items(sidebarItems.distinctBy { it.stableKey }, key = { it.stableKey }) { item ->
                // Derive root netId directly from item properties - no index lookup needed
                val rootNetId: String? = when {
                    item is SidebarItem.Header -> item.netId
                    item is SidebarItem.Buffer && item.isNetworkHeader -> item.netId
                    else -> null
                }
                val isRoot    = rootNetId != null
                // The whole group travels with the finger, not just its header row.
                val itemNetId: String? = when (item) {
                    is SidebarItem.Header -> item.netId
                    is SidebarItem.Buffer -> item.netId ?: splitKey(item.key).first
                    is SidebarItem.DividerItem -> item.netId
                }
                val isDragging = reorder.isDragging(itemNetId)

                Box(modifier = Modifier
                    // The dragged group is placed by the finger, so it opts out of the
                    // item animation the rows it passes use to slide aside.
                    .then(if (isDragging) Modifier else Modifier.animateItem())
                    .graphicsLayer { translationY = if (isDragging) reorder.translation else 0f }
                    .then(
                        if (isDragging)
                            Modifier
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(8.dp))
                                .zIndex(1f)
                        else Modifier
                    )) {
                    when (item) {
                        is SidebarItem.Header -> {
                            val (lagLabel, lagProgress) = lagInfoByNet[item.netId] ?: ("—" to 0f)
                            val headerCon = state.connections[item.netId]
                            val headerConText = connectionDescription(headerCon?.connected == true, headerCon?.connecting == true)
                            // Lag means nothing until connected; say the connection state instead.
                            val lagSaid = if (headerCon?.connected == true) lagSpokenByNet[item.netId] ?: lagLabel else headerConText
                            Column(
                                Modifier.padding(start = 6.dp, top = 12.dp, bottom = 8.dp)
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .focusHighlight()
                                        .clickable(
                                            onClickLabel = stringResource(if (item.expanded) R.string.collapse else R.string.expand),
                                        ) { onToggleNetworkExpanded(item.netId) }
                                        // Expanded or collapsed is told by the expand and collapse actions, which the screen
                                        // reader announces as the state; a state description would duplicate it.
                                        .semantics {
                                            heading()
                                            if (item.expanded) collapse { onToggleNetworkExpanded(item.netId); true }
                                            else expand { onToggleNetworkExpanded(item.netId); true }
                                        }
                                        .readsAsBesideButtons("${item.title}, $lagSaid"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (item.expanded) Icons.Default.KeyboardArrowDown
                                                      else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        item.title,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f).saidByItsRow()
                                    )
                                    Text(
                                        lagLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.saidByItsRow(),
                                    )
                                    if (rootNetId != null) {
                                        SidebarDragHandle(
                                            onStart = { reorder.start(rootNetId, currentNetOrder) },
                                            onDrag = { dy ->
                                                reorder.drag(dy) { movedId, otherId ->
                                                    currentFavourites[movedId] == currentFavourites[otherId]
                                                }
                                            },
                                            onEnd = { commitNetDrag(rootNetId) },
                                            onCancel = { reorder.cancel() },
                                            onMoveUp = { stepNet(rootNetId, -1) },
                                            onMoveDown = { stepNet(rootNetId, 1) },
                                            onMoveToTop = stepsToEdge(rootNetId, true)?.let { by -> { stepNet(rootNetId, by) } },
                                            onMoveToBottom = stepsToEdge(rootNetId, false)?.let { by -> { stepNet(rootNetId, by) } },
                                            name = state.networks.firstOrNull { it.id == rootNetId }?.name.orEmpty(),
                                        )
                                    }
                                }
                                LagBar(
                                    progress = lagProgress,
                                    modifier = Modifier.fillMaxWidth(),
                                    height = 5.dp
                                )
                            }
                        }
                        is SidebarItem.Buffer -> {
                            val (netId, name) = splitKey(item.key)
                            val closable = name != "*server*"
                            val lag = if (name == "*server*") lagInfoByNet[netId] else null
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Chevron for network header rows (server buffer acting as header)
                                if (item.isNetworkHeader && item.netId != null) {
                                    Icon(
                                        imageVector = if (item.expanded) Icons.Default.KeyboardArrowDown
                                                      else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .focusHighlight()
                                            // For touch and keyboards; a screen reader has Expand and
                                            // Collapse on the network's row beside it instead.
                                            .clearAndSetSemantics {}
                                            .clickable(role = Role.Button) { onToggleNetworkExpanded(item.netId) }
                                            .padding(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    // Roll the whole network's unread + highlights up into the header while collapsed. When expanded,
                                    // each child shows its own badge, so the header stays the server buffer's own count.
                                    val rowMeta = if (item.isNetworkHeader && item.netId != null && !item.expanded) {
                                        val serverBuf = state.buffers[item.key]
                                        val childKeys = buffersByNet[item.netId]?.others ?: emptyList()
                                        var uSum = serverBuf?.unread ?: 0
                                        var hSum = serverBuf?.highlights ?: 0
                                        for (ck in childKeys) {
                                            val cb = state.buffers[ck] ?: continue
                                            uSum += cb.unread
                                            hSum += cb.highlights
                                        }
                                        (serverBuf ?: state.buffers[item.key])?.copy(unread = uSum, highlights = hSum)
                                    } else state.buffers[item.key]
                                    BufferRow(
                                        key = item.key,
                                        label = item.label,
                                        selected = selected,
                                        meta = rowMeta,
                                        indent = item.indent,
                                        closable = closable,
                                        onClose = { closeFrom(item.key, sidebarItems.filterIsInstance<SidebarItem.Buffer>().map { it.key }) },
                                        onDetach = if (closable && canDetach(state, item.key, splitKey)) ({ onSend("/detach ${item.key}") }) else null,
                                        lagLabel = lag?.first,
                                        lagProgress = lag?.second,
                                        lagSpoken = if (lag != null) lagSpokenByNet[netId] else null,
                                        networkIconUrl = if (item.isNetworkHeader && item.netId != null)
                                            networkIconOf(item.netId) else null,
                                        expanded = if (item.isNetworkHeader && item.netId != null) item.expanded else null,
                                        onToggleExpanded = if (item.isNetworkHeader) item.netId?.let { id -> { onToggleNetworkExpanded(id) } } else null,
                                    )
                                }
                                if (isRoot) {
                                    SidebarDragHandle(
                                        onStart = { reorder.start(rootNetId, currentNetOrder) },
                                        onDrag = { dy ->
                                            reorder.drag(dy) { movedId, otherId ->
                                                currentFavourites[movedId] == currentFavourites[otherId]
                                            }
                                        },
                                        onEnd = { commitNetDrag(rootNetId) },
                                        onCancel = { reorder.cancel() },
                                        onMoveUp = { stepNet(rootNetId, -1) },
                                        onMoveDown = { stepNet(rootNetId, 1) },
                                        onMoveToTop = stepsToEdge(rootNetId, true)?.let { by -> { stepNet(rootNetId, by) } },
                                        onMoveToBottom = stepsToEdge(rootNetId, false)?.let { by -> { stepNet(rootNetId, by) } },
                                        name = state.networks.firstOrNull { it.id == rootNetId }?.name.orEmpty(),
                                    )
                                }
                            }
                        }
                        is SidebarItem.DividerItem -> {
                            HorizontalDivider(Modifier.padding(top = 12.dp))
                        }
                    }
                }
            }
        }
        }
    }
}
