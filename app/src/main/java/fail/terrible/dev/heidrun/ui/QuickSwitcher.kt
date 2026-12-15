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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.readsAs
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.InfoDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.announcedWhenSettled
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

/** A conversation in the switcher: its key, its name, its network, and unread in words. */
internal data class SwitcherEntry(val key: String, val name: String, val network: String, val unread: String?)

/**
 * Go to conversation (Ctrl+K): type part of a name, and the list narrows, closest first; Enter
 * goes to the first match. The number of matches is read once typing pauses.
 */
@Composable
internal fun QuickSwitcher(entries: List<SwitcherEntry>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val matches = remember(query, entries) { switcherMatches(entries, query) }
    val count = stringResource(R.string.settings_search_count, matches.size)
    // The search field has focus, and the matches are a list of their own.
    InfoDialog(
        title = stringResource(R.string.switcher_title),
        onDismiss = onDismiss,
        closeLabel = stringResource(R.string.cancel),
        scroll = false,
        contentTakesFocus = true,
    ) {
        val searchFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { searchFocus.requestFocus() }
        KitField(
            value = query,
            onValueChange = { query = it },
            label = stringResource(R.string.switcher_label),
            modifier = Modifier.focusRequester(searchFocus),
            kind = FieldKind.IDENTIFIER,
            imeAction = ImeAction.Go,
            onImeAction = { matches.firstOrNull()?.let { onPick(it.key) } },
        )
        Text(
            count,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(vertical = 4.dp).announcedWhenSettled(count),
        )
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(matches, key = { it.key }) { e ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .focusHighlight(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { onPick(e.key) }
                        .readsAs(listOfNotNull(e.name, e.network, e.unread).joinToString(", "))
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                ) {
                    Text(e.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        listOfNotNull(e.network, e.unread).joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * The conversations in [entries] that [query] matches, closest first, so Enter goes where you
 * meant: the name itself, with or without its # (#linux before #linux-offtopic), then names that
 * start with it, then names that have it inside, then those whose network's name has it. Each
 * group keeps the drawer's order. Spaces around [query], as a keyboard adds, are ignored.
 */
internal fun switcherMatches(entries: List<SwitcherEntry>, query: String): List<SwitcherEntry> {
    val q = query.trim()
    if (q.isEmpty()) return entries
    fun rank(e: SwitcherEntry): Int? {
        val bare = e.name.trimStart('#', '&', '!', '+')
        return when {
            e.name.equals(q, ignoreCase = true) || bare.equals(q, ignoreCase = true) -> 0
            e.name.startsWith(q, ignoreCase = true) || bare.startsWith(q, ignoreCase = true) -> 1
            e.name.contains(q, ignoreCase = true) -> 2
            e.network.contains(q, ignoreCase = true) -> 3
            else -> null
        }
    }
    return entries.mapNotNull { e -> rank(e)?.let { e to it } }.sortedBy { it.second }.map { it.first }
}
