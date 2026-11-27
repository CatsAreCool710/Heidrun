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
import com.boxlabs.hexdroid.R

/** A conversation in the switcher: its key, its name, its network, and unread in words. */
internal data class SwitcherEntry(val key: String, val name: String, val network: String, val unread: String?)

/**
 * Go to conversation (Ctrl+K): type part of a name, and the list narrows; Enter goes to the
 * first match. The number of matches is read once typing pauses.
 */
@Composable
internal fun QuickSwitcher(entries: List<SwitcherEntry>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val matches = remember(query, entries) {
        if (query.isBlank()) entries
        else entries.filter { it.name.contains(query, ignoreCase = true) || it.network.contains(query, ignoreCase = true) }
    }
    val count = stringResource(R.string.settings_search_count, matches.size)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.switcher_title)) },
        text = {
            Column {
                val searchFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) { searchFocus.requestFocus() }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.switcher_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { matches.firstOrNull()?.let { onPick(it.key) } }),
                    modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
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
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
