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


@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fail.terrible.dev.heidrun.ui

import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.UiState
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heidrun.R
import kotlinx.coroutines.launch
import fail.terrible.dev.heidrun.ui.kit.readsAs
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.SymbolIcon
import fail.terrible.dev.heidrun.ui.kit.announced
import fail.terrible.dev.heidrun.ui.kit.announcedWhenSettled
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.tvInitialFocus

@Composable
fun ListScreen(
    state: UiState,
    onBack: () -> Unit,
    onRefresh: (minUsers: Int?, maxUsers: Int?) -> Unit,
    onFilterChange: (String) -> Unit,
    onSortChange: (String) -> Unit,
    onJoin: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val filter = state.listFilter.trim()
    val sort   = state.listSort

    // Local user-count range filter
    var minUsersText by remember { mutableStateOf("") }
    var maxUsersText by remember { mutableStateOf("") }
    val minUsers = minUsersText.trim().toIntOrNull()?.coerceAtLeast(0)
    val maxUsers = maxUsersText.trim().toIntOrNull()?.coerceAtLeast(0)

    // Apply dedup + filter + sort once, memoized. Keyed on the channelDirectory reference
    // (plus the filter/sort inputs): a data-class copy() preserves the reference of fields it
    // doesn't reassign, so unrelated _state updates (a message in another buffer, etc.) keep
    // the same list instance and do NOT re-run this, the reference only changes when a LIST
    // event actually rebuilds the directory.
    val items = remember(state.channelDirectory, filter, sort, minUsers, maxUsers) {
        val filtered = state.channelDirectory
            // /LIST replies routinely repeat a channel (mid-list refreshes, double-sending
            // servers, netsplit echoes); dedup so LazyColumn's channel key stays unique.
            .distinctBy { it.channel }
            .filter { ch ->
                val nameMatch = filter.isBlank() ||
                    ch.channel.contains(filter, ignoreCase = true) ||
                    ch.topic.contains(filter, ignoreCase = true)
                val minOk = minUsers == null || ch.users >= minUsers
                val maxOk = maxUsers == null || ch.users <= maxUsers
                nameMatch && minOk && maxOk
            }
        when (sort) {
            "size_asc"  -> filtered.sortedBy   { it.users }
            "name_asc"  -> filtered.sortedBy   { it.channel.lowercase() }
            "name_desc" -> filtered.sortedByDescending { it.channel.lowercase() }
            else        -> filtered.sortedByDescending { it.users }  // size_desc (default)
        }
    }

    // Up here so the top bar's Search can reach the list and its search field.
    val listState = rememberLazyListState()
    val searchFocus = remember { FocusRequester() }
    val listScope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Heading(stringResource(R.string.list_channels_title), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = null) },
                navigationIcon = { IconButton(onClick = onBack, modifier = Modifier.tvInitialFocus().focusHighlight()) { SymbolIcon("←", stringResource(R.string.back)) } },
                actions = {
                    // The filters scroll with the list; this brings them back from anywhere in it,
                    // as a top bar's search does in Gmail or Messages.
                    IconButton(onClick = {
                        listScope.launch {
                            listState.scrollToItem(0)
                            runCatching { searchFocus.requestFocus() }
                        }
                    }, modifier = Modifier.focusHighlight(CircleShape)) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.list_search_hint))
                    }
                    IconButton(onClick = { onRefresh(minUsers, maxUsers) }, modifier = Modifier.focusHighlight()) { SymbolIcon("⟳", stringResource(R.string.chat_refresh)) }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.focusHighlight(CircleShape)) { SymbolIcon("⚙", stringResource(R.string.menu_settings)) }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                // Edge-to-edge: the keyboard doesn't shrink the window, so keep the content above it.
                .consumeWindowInsets(padding)
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Keep the list pinned to the top when the user changes sort/filter/bounds.
            LaunchedEffect(sort, filter, minUsers, maxUsers) {
                listState.scrollToItem(0)
            }

            // To the top when a load begins, and when it finishes only if the reader is still near
            // the top: moving them away from where they're reading loses their place.
            LaunchedEffect(state.listInProgress) {
                if (state.listInProgress || listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0)
            }

            // The filters scroll with the list, as its first item, so at large text sizes or with
            // the keyboard up they don't fill the screen and leave the channels no room.
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                item(key = "filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Search field
                    KitField(
                        value = state.listFilter,
                        onValueChange = onFilterChange,
                        label = stringResource(R.string.list_search_hint),
                        modifier = Modifier.focusRequester(searchFocus),
                    )

                    // User count range filter
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.list_users_filter_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        KitField(
                            value = minUsersText,
                            onValueChange = { if (it.all(Char::isDigit) && it.length <= 6) minUsersText = it },
                            label = stringResource(R.string.list_users_min),
                            modifier = Modifier.weight(1f),
                            kind = FieldKind.NUMBER,
                        )
                        Text("–", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.clearAndSetSemantics {})
                        KitField(
                            value = maxUsersText,
                            onValueChange = { if (it.all(Char::isDigit) && it.length <= 6) maxUsersText = it },
                            label = stringResource(R.string.list_users_max),
                            modifier = Modifier.weight(1f),
                            kind = FieldKind.NUMBER,
                        )
                    }

                    // Explain where the user-count bounds take effect, and (when server-side) give an
                    // explicit Apply control so it's clear a refetch happens. With ELIST the bounds go
                    // into the LIST query itself ("LIST >min,<max"); without it they filter the
                    // already-downloaded list locally.
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (state.listElistUserFilter)
                                stringResource(R.string.list_users_server_hint)
                            else
                                stringResource(R.string.list_users_local_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.listElistUserFilter) {
                            KitButton(label = stringResource(R.string.list_users_apply), onClick = { onRefresh(minUsers, maxUsers) }, style = ButtonStyle.TEXT)
                        }
                    }

                    // Sort chips row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.list_sort_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SortChip(
                            label = stringResource(R.string.list_sort_size),
                            activeAsc  = sort == "size_asc",
                            activeDesc = sort == "size_desc",
                            onClickDesc = { onSortChange("size_desc") },
                            onClickAsc  = { onSortChange("size_asc")  },
                        )
                        SortChip(
                            label = stringResource(R.string.list_sort_name),
                            activeAsc  = sort == "name_asc",
                            activeDesc = sort == "name_desc",
                            onClickDesc = { onSortChange("name_desc") },
                            onClickAsc  = { onSortChange("name_asc")  },
                        )
                    }

                    // Status row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.listInProgress) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp).clearAndSetSemantics {}, strokeWidth = 2.dp)
                            val loadingText = stringResource(R.string.list_loading, state.channelDirectory.size)
                            Text(
                                loadingText,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else {
                            // Read out when the list finishes loading or the filter changes it.
                            val countText = stringResource(R.string.list_count, items.size, state.channelDirectory.size)
                            Text(
                                countText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.announcedWhenSettled(countText),
                            )
                        }
                    }

                    // RPL_TRYAGAIN (263): the server rate-limited LIST, commonly SECURELIST
                    // refusing LIST for the first N seconds after connect. Show the reason and a
                    // retry so the user isn't left staring at a short or empty directory.
                    state.listTryAgainMessage?.let { msg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                msg,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f).announced(msg),
                            )
                            KitButton(label = stringResource(R.string.list_retry), onClick = { onRefresh(minUsers, maxUsers) }, modifier = Modifier.focusHighlight(), style = ButtonStyle.TEXT)
                        }
                    }

                    HorizontalDivider()
                    }
                }
                // `items` is already deduped by channel in the memoized block above, so the
                // key lambda is safe (duplicate keys make Compose throw from its measure pass
                // and crash on fling).
                items(items, key = { it.channel }) { ch ->
                    val usersText = pluralStringResource(R.plurals.chat_nicklist_users, ch.users, ch.users)
                    // As sent, or with the modes the server put before it apart, after it.
                    val (modes, topic) = if (state.settings.listModesApart) ch.modesApart() else null to ch.topic
                    val modesSaid = modes?.let { stringResource(R.string.list_modes, it) }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .focusHighlight()
                            // "Join" is the action, said once, rather than a word in the row.
                            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.list_join_button)) { onJoin(ch.channel) }
                            // Its words on the row itself, so a screen reader can read the topic by
                            // character and word.
                            .readsAs(listOfNotNull(ch.channel, usersText, topic.ifBlank { null }, modesSaid).joinToString(", "))
                            .padding(vertical = 10.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                ch.channel,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${ch.users}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.semantics { contentDescription = usersText },
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.list_join_button),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clearAndSetSemantics {},
                            )
                        }
                        if (topic.isNotBlank()) {
                            Text(
                                topic,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                        if (modes != null) {
                            Text(
                                modesSaid.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

/**
 * Sort control for one dimension: an outlined chip when inactive (tapping selects descending), a
 * filled chip with an arrow when active (tapping reverses it).
 */
@Composable
private fun SortChip(
    label: String,
    activeAsc: Boolean,
    activeDesc: Boolean,
    onClickAsc: () -> Unit,
    onClickDesc: () -> Unit,
) {
    val isActive = activeAsc || activeDesc
    FilterChip(
        selected = isActive,
        onClick = {
            when {
                activeDesc -> onClickAsc()   // flip to ascending
                activeAsc  -> onClickDesc()  // flip to descending
                else       -> onClickDesc()  // first tap → descending
            }
        },
        label = { Text(label) },
        trailingIcon = if (isActive) {
            {
                Icon(
                    imageVector = if (activeDesc) Icons.Default.ArrowDownward
                                  else            Icons.Default.ArrowUpward,
                    contentDescription = if (activeDesc) stringResource(R.string.sort_descending) else stringResource(R.string.sort_ascending),
                    modifier = Modifier.size(14.dp),
                )
            }
        } else null,
    )
}
