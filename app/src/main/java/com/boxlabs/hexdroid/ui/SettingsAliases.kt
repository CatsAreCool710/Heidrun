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

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.boxlabs.hexdroid.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.boxlabs.hexdroid.R
import com.boxlabs.hexdroid.UiSettings
import com.boxlabs.hexdroid.UiState

/** The aliases category of the settings screen. */
internal fun LazyListScope.aliasSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
) {
if (onePage) item(key = "hdr_ALIASES") { OnePageHeader(SettingsCategory.ALIASES) }
item(key = "set_41") {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            "Define your own commands. In the expansion use \$channel (current buffer), " +
            "\$network/\$server, \$1–\$9 (arguments), \$* (all arguments), \$me (your nick). " +
            "Example: name “bl”, expansion “msg *backlog \$channel \$1” lets you type /bl 50.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))

        val aliases = s.commandAliases.toSortedMap()
        if (aliases.isEmpty()) {
            Text(stringResource(R.string.settings_no_aliases), style = MaterialTheme.typography.bodySmall)
        } else {
            aliases.forEach { (name, expansion) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("/$name", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            expansion,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { onUpdate { copy(commandAliases = commandAliases - name) } }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                        Text(stringResource(R.string.remove))
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        var newName by remember { mutableStateOf("") }
        var newExpansion by remember { mutableStateOf("") }
        OutlinedTextField(
            value = newName,
            onValueChange = { newName = it },
            label = { Text(stringResource(R.string.settings_alias_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = newExpansion,
            onValueChange = { newExpansion = it },
            label = { Text(stringResource(R.string.settings_alias_expansion)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        val cleanName = newName.trim().removePrefix("/").lowercase()
        val valid = cleanName.isNotBlank() && newExpansion.isNotBlank() &&
            cleanName.none { it.isWhitespace() || it == '/' }
        Button(
            onClick = {
                val name = cleanName
                val expansion = newExpansion.trim()
                onUpdate { copy(commandAliases = commandAliases + (name to expansion)) }
                newName = ""
                newExpansion = ""
            },
            enabled = valid, modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
        ) { Text(stringResource(R.string.settings_add_alias)) }
    }
}

}
