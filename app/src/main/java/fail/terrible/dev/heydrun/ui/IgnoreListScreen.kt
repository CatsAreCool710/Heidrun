/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fail.terrible.dev.heydrun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heydrun.UiState
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.data.IgnoreRules
import fail.terrible.dev.heydrun.data.IgnoreType
import fail.terrible.dev.heydrun.ui.kit.ButtonStyle
import fail.terrible.dev.heydrun.ui.kit.ChoiceMenuItem
import fail.terrible.dev.heydrun.ui.kit.FieldKind
import fail.terrible.dev.heydrun.ui.kit.Heading
import fail.terrible.dev.heydrun.ui.kit.KitButton
import fail.terrible.dev.heydrun.ui.kit.KitField
import fail.terrible.dev.heydrun.ui.kit.SymbolIcon
import fail.terrible.dev.heydrun.ui.kit.dropdownSemantics
import fail.terrible.dev.heydrun.ui.kit.focusHighlight
import fail.terrible.dev.heydrun.ui.kit.tvInitialFocus

/** The label for each ignore type, in display order. */
private val IGNORE_TYPE_LABELS = listOf(
    IgnoreType.CHANNEL to R.string.ignore_type_channel,
    IgnoreType.PRIVATE to R.string.ignore_type_private,
    IgnoreType.NOTICES to R.string.ignore_type_notices,
    IgnoreType.CTCP to R.string.ignore_type_ctcp,
    IgnoreType.INVITES to R.string.ignore_type_invites,
    IgnoreType.DCC to R.string.ignore_type_dcc,
    IgnoreType.EVENTS to R.string.ignore_type_events,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IgnoreListScreen(
    state: UiState,
    onBack: () -> Unit,
    onIgnoreNick: (String, String) -> Unit,
    onUnignoreNick: (String, String) -> Unit,
    onSetIgnoreTypes: (String, String, Set<IgnoreType>) -> Unit = { _, _, _ -> },
) {
    val nets = state.networks

    var selectedNetId by remember { mutableStateOf(state.activeNetworkId ?: nets.firstOrNull()?.id ?: "") }
    var netMenuExpanded by remember { mutableStateOf(false) }

    // Keep selection valid if networks change.
    LaunchedEffect(state.activeNetworkId, nets) {
        if (nets.isEmpty()) {
            selectedNetId = ""
        } else if (selectedNetId.isBlank() || nets.none { it.id == selectedNetId }) {
            selectedNetId = state.activeNetworkId?.takeIf { id -> nets.any { it.id == id } } ?: nets.first().id
        }
    }

    val selNet = nets.firstOrNull { it.id == selectedNetId }
    val ignored = selNet?.ignoredNicks.orEmpty().sortedBy { it.lowercase() }

    var addNick by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Heading(stringResource(R.string.ignore_title), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = null) },
                navigationIcon = { IconButton(onClick = onBack, modifier = Modifier.tvInitialFocus().focusHighlight()) { SymbolIcon("←", stringResource(R.string.back)) } },
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // Edge-to-edge: the keyboard doesn't shrink the window, so keep the content above it.
                .consumeWindowInsets(padding)
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (nets.isEmpty()) {
                Text(stringResource(R.string.ignore_no_networks))
                return@Column
            }

            // Network selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val netLabel = stringResource(R.string.ignore_network_label)
                Text(netLabel, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.weight(1f))
                // Read as a drop-down list named by its label, showing the network.
                KitButton(label = selNet?.name ?: selectedNetId, onClick = { netMenuExpanded = true }, modifier = Modifier .dropdownSemantics(netLabel, selNet?.name ?: selectedNetId, netMenuExpanded) { netMenuExpanded = !netMenuExpanded })
                DropdownMenu(expanded = netMenuExpanded, onDismissRequest = { netMenuExpanded = false }) {
                    for (n in nets) {
                        ChoiceMenuItem(
                            text = { Text(n.name) },
                            selected = n.id == selectedNetId,
                            onClick = {
                                selectedNetId = n.id
                                netMenuExpanded = false
                            }
                        )
                    }
                }
            }

            HorizontalDivider()

            // Add nick
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KitField(
                    value = addNick,
                    onValueChange = { addNick = it },
                    label = stringResource(R.string.ignore_nick_label),
                    modifier = Modifier.weight(1f),
                    kind = FieldKind.PLAIN,
                )
                KitButton(label = stringResource(R.string.ignore_add), onClick = {
                        val nick = addNick.trim()
                        if (nick.isNotBlank()) {
                            onIgnoreNick(selectedNetId, nick)
                            addNick = ""
                        }
                    }, enabled = addNick.trim().isNotBlank() && selectedNetId.isNotBlank(), style = ButtonStyle.FILLED)
            }

            Text(
                stringResource(R.string.ignore_list_desc),
                style = MaterialTheme.typography.bodySmall
            )

            if (ignored.isEmpty()) {
                Surface(
                    tonalElevation = 1.dp,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(stringResource(R.string.ignore_no_nicks))
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.ignore_list_tip), style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                // After a Remove, the screen reader moves to the next row's Remove (as on Mentions).
                val rows = ignored.distinctBy { it.lowercase() }
                var focusNick by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(focusNick) {
                    if (focusNick != null) {
                        kotlinx.coroutines.delay(1000)
                        focusNick = null
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // key is the lowercased nick, so two entries differing only in case
                    // ("Bob" and "bob") would collide and crash Compose's measure pass on a
                    // fling. distinctBy on the same lowercased form keeps the keys unique.
                    items(rows, key = { it.lowercase() }) { nick ->
                        val removeName = stringResource(R.string.remove_named, nick)
                        // Focus moves here after the entry above or below is removed: a
                        // FocusRequester for keyboards, and the focused property for screen readers.
                        val removeFocus = remember { FocusRequester() }
                        LaunchedEffect(focusNick) {
                            if (focusNick == nick.lowercase()) runCatching { removeFocus.requestFocus() }
                        }
                        Surface(
                            tonalElevation = 1.dp,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val types = IgnoreRules.typesFor(selNet?.ignoreLevels.orEmpty(), nick)
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(nick, modifier = Modifier.weight(1f))
                                    Spacer(Modifier.width(8.dp))
                                    KitButton(
                                        label = stringResource(R.string.ignore_remove),
                                        onClick = {
                                            val i = rows.indexOf(nick)
                                            focusNick = (rows.getOrNull(i + 1) ?: rows.getOrNull(i - 1))?.lowercase()
                                            onUnignoreNick(selectedNetId, nick)
                                        },
                                        modifier = Modifier.focusRequester(removeFocus).semantics { if (focusNick == nick.lowercase()) focused = true },
                                        description = removeName,
                                    )
                                }
                                // The chips' label, so they're read as choices for this nick.
                                Text(
                                    stringResource(R.string.ignore_types_for, nick),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                val lastOne = stringResource(R.string.ignore_type_last)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    for ((type, label) in IGNORE_TYPE_LABELS) {
                                        val on = type in types
                                        // The last type chosen can't be turned off: say so, where a
                                        // tap would otherwise do nothing without a word.
                                        val isLast = on && types.size == 1
                                        FilterChip(
                                            selected = on,
                                            // At least one type stays chosen; removing the entry is the way to drop them all.
                                            onClick = {
                                                val next = if (on) types - type else types + type
                                                if (next.isNotEmpty()) onSetIgnoreTypes(selectedNetId, nick, next)
                                            },
                                            label = { Text(stringResource(label)) },
                                            modifier = Modifier
                                                .focusHighlight(RoundedCornerShape(8.dp))
                                                .then(if (isLast) Modifier.semantics { stateDescription = lastOne } else Modifier),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
