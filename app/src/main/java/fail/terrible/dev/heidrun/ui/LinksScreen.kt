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

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.LinkEntry
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import fail.terrible.dev.heidrun.ui.kit.ActionsMenuButton
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.ConfirmDialog
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.SymbolIcon
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.tvInitialFocus

/**
 * Every link posted this session across all networks, newest first, as an IRC client's URL
 * catcher keeps them. Tapping one opens it; each also copies, shares, goes to its message, or
 * is removed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinksScreen(
    state: UiState,
    onBack: () -> Unit,
    onFilter: (String) -> Unit,
    onOpenLink: (LinkEntry) -> Unit,
    onCopy: (LinkEntry) -> Unit,
    onGoToMessage: (LinkEntry) -> Unit,
    onDismiss: (LinkEntry) -> Unit,
    onClearAll: () -> Unit,
) {
    val ctx = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    val netNames = remember(state.networks) { state.networks.associate { it.id to it.name } }
    val filter = state.linksFilter
    val entries = remember(state.links, filter, netNames) {
        val f = filter.trim()
        state.links.asReversed().filter { e ->
            f.isEmpty() || e.url.contains(f, ignoreCase = true) || e.from.contains(f, ignoreCase = true) ||
                e.bufferKey.substringAfter("::").contains(f, ignoreCase = true) ||
                (netNames[e.netId] ?: "").contains(f, ignoreCase = true)
        }
    }
    val timeFmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val startOfToday = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.links_clear_title),
            body = stringResource(R.string.links_clear_body),
            confirmLabel = stringResource(R.string.clear),
            onConfirm = { confirmClear = false; onClearAll() },
            onDismiss = { confirmClear = false },
        )
    }

    val copyLabel = stringResource(R.string.links_copy)
    val shareLabel = stringResource(R.string.links_share)
    val goLabel = stringResource(R.string.links_go_to_message)
    val removeLabel = stringResource(R.string.links_remove)
    val openLabel = stringResource(R.string.links_open)
    val moreLabel = stringResource(R.string.links_more)
    fun share(e: LinkEntry) {
        runCatching {
            ctx.startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, e.url), null,
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Heading(stringResource(R.string.links_title), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = null) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.tvInitialFocus().focusHighlight()) { SymbolIcon("←", stringResource(R.string.back)) }
                },
                actions = {
                    if (state.links.isNotEmpty()) {
                        KitButton(label = stringResource(R.string.links_clear), onClick = { confirmClear = true }, style = ButtonStyle.TEXT)
                    }
                },
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!state.settings.collectLinks) {
                Text(
                    stringResource(R.string.links_off),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            if (state.links.isNotEmpty()) {
                KitField(
                    value = filter,
                    onValueChange = onFilter,
                    label = stringResource(R.string.links_filter),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (entries.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(if (state.links.isEmpty()) R.string.links_empty else R.string.links_no_match),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@Column
            }
            // Removing a link removes the screen reader's focus with it; it moves to the next link
            // (or the one before, after the last), as in Mentions. Cleared a moment later, as
            // accessibility events are batched.
            fun entryKey(e: LinkEntry) = "${e.bufferKey}|${e.url}|${e.timeMs}"
            var focusKey by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(focusKey) {
                if (focusKey != null) {
                    kotlinx.coroutines.delay(1000)
                    focusKey = null
                }
            }
            fun remove(e: LinkEntry) {
                val i = entries.indexOf(e)
                val next = entries.getOrNull(i + 1) ?: entries.getOrNull(i - 1)
                onDismiss(e)
                focusKey = next?.let { entryKey(it) }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 4.dp)) {
                items(entries, key = { entryKey(it) }) { e ->
                    val buffer = e.bufferKey.substringAfter("::")
                    val net = netNames[e.netId] ?: e.netId
                    val time = if (e.timeMs >= startOfToday) timeFmt.format(Date(e.timeMs))
                        else dateFmt.format(Date(e.timeMs)) + " " + timeFmt.format(Date(e.timeMs))
                    // One line for a screen reader: the link, who, where, when.
                    val spoken = stringResource(R.string.links_row, e.url, e.from, buffer, net, time)
                    val wantsFocus = focusKey == entryKey(e)
                    // A FocusRequester for keyboards, with the focused property for screen readers.
                    val rowFocus = remember { FocusRequester() }
                    LaunchedEffect(wantsFocus) { if (wantsFocus) runCatching { rowFocus.requestFocus() } }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            Modifier
                                .weight(1f)
                                .focusHighlight()
                                .focusRequester(rowFocus)
                                .clickable(role = Role.Button, onClickLabel = openLabel) { onOpenLink(e) }
                                .clearAndSetSemantics {
                                    contentDescription = spoken
                                    if (wantsFocus) focused = true
                                    customActions = listOf(
                                        CustomAccessibilityAction(copyLabel) { onCopy(e); true },
                                        CustomAccessibilityAction(shareLabel) { share(e); true },
                                        CustomAccessibilityAction(goLabel) { onGoToMessage(e); true },
                                        CustomAccessibilityAction(removeLabel) { remove(e); true },
                                    )
                                }
                                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                e.url,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                stringResource(R.string.links_where, e.from, buffer, net) + ", " + time,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        // The same actions for touch, behind one button, named for its link.
                        ActionsMenuButton("$moreLabel, ${e.url}") { close ->
                                DropdownMenuItem(text = { Text(copyLabel) }, onClick = { close(); onCopy(e) })
                                DropdownMenuItem(text = { Text(shareLabel) }, onClick = { close(); share(e) })
                                DropdownMenuItem(text = { Text(goLabel) }, onClick = { close(); onGoToMessage(e) })
                                DropdownMenuItem(text = { Text(removeLabel) }, onClick = { close(); remove(e) })
                            }
                    }
                    HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp)
                }
            }
        }
    }
}
