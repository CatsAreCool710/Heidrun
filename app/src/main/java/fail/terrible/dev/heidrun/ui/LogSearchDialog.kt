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

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fail.terrible.dev.heidrun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fail.terrible.dev.heidrun.IrcViewModel
import fail.terrible.dev.heidrun.LogSearch
import fail.terrible.dev.heidrun.LogSearchHit
import fail.terrible.dev.heidrun.LogSearchScope
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.announcedWhenSettled
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.readsAsBesideButtons
import fail.terrible.dev.heidrun.ui.kit.saidByItsRow

/**
 * Full-screen search over the saved logs, and the history of any soju bouncer that keeps it.
 * Each hit shows its line with the matches marked, the lines around it on request, and a way to
 * open the conversation at that line.
 */
@Composable
fun LogSearchDialog(
    viewModel: IrcViewModel,
    /** The buffer the search was opened from, for the narrower scopes. */
    bufferKey: String?,
    bufferName: String?,
    loggingEnabled: Boolean,
    onDismiss: () -> Unit,
    /** History is kept, so it searches that as much as the logs. */
    keepHistory: Boolean = false,
) {
    val search by viewModel.logSearch.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf(search.query) }
    val hasBuffer = bufferKey != null && !bufferName.isNullOrBlank()
    var scope by rememberSaveable { mutableStateOf(if (hasBuffer) LogSearchScope.BUFFER else LogSearchScope.ALL) }
    val terms = remember(search.query) { LogSearch.parse(search.query).terms }

    DisposableEffect(Unit) { onDispose { viewModel.clearLogSearch() } }

    fun run() = viewModel.searchLogs(text, scope, bufferKey)

    // Focus starts in the search box, so typing can begin straight away.
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fieldFocus.requestFocus() } }
    // With history kept, it searches that as much as the logs.
    val title = stringResource(if (keepHistory) R.string.history_search_title else R.string.log_search_title)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // Named, so a screen reader says what opened.
        Surface(Modifier.fillMaxSize().semantics { paneTitle = title }) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                    IconButton(onClick = onDismiss, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.close))
                    }
                    Heading(title, style = MaterialTheme.typography.titleLarge, fontWeight = null)
                }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KitField(
                        value = text,
                        onValueChange = { text = it },
                        label = stringResource(R.string.log_search_hint),
                        modifier = Modifier.focusRequester(fieldFocus),
                        leadingIcon = Icons.Filled.Search,
                        imeAction = ImeAction.Search,
                        onImeAction = { run() },
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hasBuffer) {
                            FilterChip(
                                selected = scope == LogSearchScope.BUFFER,
                                onClick = { scope = LogSearchScope.BUFFER; if (text.isNotBlank()) run() },
                                label = { Text(bufferName) },
                                modifier = Modifier.focusHighlight(RoundedCornerShape(8.dp)),
                            )
                            FilterChip(
                                selected = scope == LogSearchScope.NETWORK,
                                onClick = { scope = LogSearchScope.NETWORK; if (text.isNotBlank()) run() },
                                label = { Text(stringResource(R.string.log_search_scope_network)) },
                                modifier = Modifier.focusHighlight(RoundedCornerShape(8.dp)),
                            )
                        }
                        FilterChip(
                            selected = scope == LogSearchScope.ALL,
                            onClick = { scope = LogSearchScope.ALL; if (text.isNotBlank()) run() },
                            label = { Text(stringResource(R.string.log_search_scope_all)) },
                            modifier = Modifier.focusHighlight(RoundedCornerShape(8.dp)),
                        )
                    }
                    Text(
                        stringResource(R.string.log_search_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    when {
                        search.running -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp).clearAndSetSemantics {}, strokeWidth = 2.dp)
                            val searching = stringResource(R.string.log_search_searching)
                            Text(searching, modifier = Modifier.padding(start = 8.dp).announcedWhenSettled(searching))
                        }
                        search.searched && search.hits.isEmpty() && search.serverRunning -> Unit
                        search.searched && search.hits.isEmpty() -> Column {
                            val none = stringResource(R.string.log_search_none)
                            Text(none, modifier = Modifier.announcedWhenSettled(none))
                            if (!loggingEnabled && !keepHistory && search.serverSearched == 0) {
                                Text(
                                    stringResource(R.string.log_search_logging_off),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        search.searched -> {
                            val count = if (search.truncated) stringResource(R.string.log_search_more, search.hits.size)
                                else stringResource(R.string.log_search_results, search.hits.size)
                            Text(count, style = MaterialTheme.typography.labelLarge, modifier = Modifier.announcedWhenSettled(count))
                        }
                    }
                    when {
                        search.serverRunning -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(14.dp).clearAndSetSemantics {}, strokeWidth = 2.dp)
                            Text(
                                stringResource(R.string.log_search_server_searching),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                        search.serverSearched > 0 -> Text(
                            stringResource(R.string.log_search_server_count, search.serverSearched),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().semantics {
                        collectionInfo = CollectionInfo(rowCount = search.hits.size, columnCount = 1)
                    },
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // The same file name can turn up in app storage and in a chosen folder.
                    itemsIndexed(search.hits, key = { i, h -> "$i/${h.networkDir}/${h.buffer}/${h.lineNo}" }) { i, hit ->
                        LogHitCard(
                            index = i,
                            hit = hit,
                            terms = terms,
                            showWhere = scope != LogSearchScope.BUFFER,
                            onOpen = { if (viewModel.openLogSearchHit(hit)) onDismiss() },
                            canOpen = viewModel.canOpenLogSearchHit(hit),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LogHitCard(
    index: Int,
    hit: LogSearchHit,
    terms: List<String>,
    showWhere: Boolean,
    canOpen: Boolean,
    onOpen: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val mark = MaterialTheme.colorScheme.tertiaryContainer
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val goLabel = stringResource(R.string.log_search_go)
    val where = if (showWhere) "${hit.buffer}, ${hit.networkDir}" else hit.buffer
    val badge = if (hit.fromServer) stringResource(R.string.log_search_server_badge) else null
    val context: (List<String>) -> List<String> = { if (expanded) it.map(::contextShown) else emptyList() }
    val said = (listOfNotNull(where, badge, hit.stamp) + context(hit.before) + hit.body + context(hit.after))
        .joinToString(", ")
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics {
                    if (expanded) collapse { expanded = false; true } else expand { expanded = true; true }
                    collectionItemInfo = CollectionItemInfo(index, 1, 0, 1)
                    // Straight to the line, without opening the card first.
                    if (canOpen) customActions = listOf(CustomAccessibilityAction(goLabel) { onOpen(); true })
                }
                .readsAsBesideButtons(said)
                .focusHighlight(RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(Modifier.saidByItsRow(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    where,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (badge != null) {
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
                Text(hit.stamp, style = MaterialTheme.typography.labelSmall, color = dim)
            }
            if (expanded) {
                for (l in hit.before) ContextLine(l, dim)
            }
            Text(highlighted(hit.body, terms, mark), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.saidByItsRow())
            if (expanded) {
                for (l in hit.after) ContextLine(l, dim)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    KitButton(label = stringResource(R.string.log_search_go), onClick = onOpen, enabled = canOpen, style = ButtonStyle.TEXT)
                }
            }
        }
    }
}

@Composable
private fun ContextLine(line: String, color: Color) {
    Text(
        contextShown(line),
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier.saidByItsRow(),
    )
}

/** A line around a hit as it's shown: its time, then what was said. */
private fun contextShown(line: String): String {
    val stamp = line.substringBefore('\t', "").takeLast(8)
    return (if (stamp.isNotEmpty()) "$stamp  " else "") + LogSearch.bodyOf(line)
}

/** [text] with each occurrence of [terms] marked, ignoring case. */
private fun highlighted(text: String, terms: List<String>, mark: Color): AnnotatedString {
    if (terms.isEmpty()) return AnnotatedString(text)
    val ranges = mutableListOf<IntRange>()
    for (t in terms) {
        if (t.isEmpty()) continue
        var from = 0
        while (true) {
            val i = text.indexOf(t, from, ignoreCase = true)
            if (i < 0) break
            ranges += i until i + t.length
            from = i + t.length
        }
    }
    if (ranges.isEmpty()) return AnnotatedString(text)
    val merged = ranges.sortedBy { it.first }.fold(mutableListOf<IntRange>()) { acc, r ->
        val last = acc.lastOrNull()
        if (last != null && r.first <= last.last + 1) acc[acc.size - 1] = last.first..maxOf(last.last, r.last) else acc += r
        acc
    }
    return buildAnnotatedString {
        var pos = 0
        for (r in merged) {
            if (r.first > pos) append(text.substring(pos, r.first))
            pushStyle(SpanStyle(background = mark, fontWeight = FontWeight.Bold))
            append(text.substring(r.first, (r.last + 1).coerceAtMost(text.length)))
            pop()
            pos = r.last + 1
        }
        if (pos < text.length) append(text.substring(pos))
    }
}
