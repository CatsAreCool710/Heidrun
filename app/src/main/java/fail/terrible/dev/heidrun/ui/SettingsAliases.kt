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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback

/**
 * Aliases: a button for each, under Add an alias, as the scripts are listed; each opens a page
 * of its own, with its name and command, Save, and Remove last. Back goes to the list, on the
 * alias it came from.
 */
internal fun LazyListScope.aliasSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
) {
    if (onePage) item(key = "hdr_ALIASES") { OnePageHeader(SettingsCategory.ALIASES) }
    item(key = "aliases") { AliasesPage(s.commandAliases, onUpdate) }
}

/** The list, or one alias's page: "" while adding one, its name while editing it. */
@Composable
private fun AliasesPage(aliases: Map<String, String>, onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = editing != null) { editing = null }
    val open = editing
    if (open != null) {
        AliasEditor(
            name = open,
            expansion = aliases[open].orEmpty(),
            taken = aliases.keys - open,
            onSave = { name, expansion ->
                onUpdate { copy(commandAliases = commandAliases - open + (name to expansion)) }
                returnTo = name
                editing = null
            },
            onRemove = {
                onUpdate { copy(commandAliases = commandAliases - open) }
                returnTo = focusAfterRemoving(aliases.keys, open)
                editing = null
            },
        )
        return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val addFocus = remember { FocusRequester() }
        LaunchedEffect(returnTo) {
            if (returnTo != ADD_ALIAS) return@LaunchedEffect
            runCatching { addFocus.requestFocus() }
            returnTo = null
        }
        KitButton(label = stringResource(R.string.settings_add_alias), onClick = { editing = "" }, style = ButtonStyle.FILLED,
            modifier = Modifier.focusRequester(addFocus))
        Text(stringResource(R.string.settings_alias_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (aliases.isEmpty()) {
            Text(stringResource(R.string.settings_no_aliases), style = MaterialTheme.typography.bodyMedium)
        }
        for ((name, expansion) in aliases.toSortedMap()) {
            SectionRow(
                label = "/$name",
                summary = expansion,
                onClick = { returnTo = name; editing = name },
                takeFocus = returnTo == name,
                onFocusTaken = { returnTo = null },
            )
        }
    }
}

/** Where the focus goes back to after the last alias is removed: Add, as no alias is named so. */
internal const val ADD_ALIAS = " add"

/** Where the focus goes once [removed] is: the alias after it, or before it if it was last; Add once there are none. */
internal fun focusAfterRemoving(names: Set<String>, removed: String): String {
    val sorted = names.sorted()
    val at = sorted.indexOf(removed)
    return sorted.getOrNull(at + 1) ?: sorted.getOrNull(at - 1)?.takeIf { at > 0 } ?: ADD_ALIAS
}

/** One alias: its name and the command it stands for, Save, and Remove last for one already made. */
@Composable
private fun AliasEditor(
    name: String,
    expansion: String,
    taken: Set<String>,
    onSave: (String, String) -> Unit,
    onRemove: () -> Unit,
) {
    var newName by rememberSaveable(name) { mutableStateOf(name) }
    var newExpansion by rememberSaveable(name) { mutableStateOf(expansion) }
    val cleanName = newName.trim().removePrefix("/").lowercase()
    val clash = cleanName in taken
    val nameLabel = stringResource(R.string.settings_alias_name)
    val expansionLabel = stringResource(R.string.settings_alias_expansion)
    // What's missing or wrong, said on Save, rather than Save greyed with no reason; each shown
    // at its field once Save was tried, and a name in use at once, as before.
    val nameProblem = when {
        cleanName.isBlank() -> stringResource(R.string.kit_needed, nameLabel)
        cleanName.any { it.isWhitespace() || it == '/' } -> stringResource(R.string.settings_alias_one_word)
        clash -> stringResource(R.string.settings_alias_taken, cleanName)
        else -> null
    }
    val expansionProblem = if (newExpansion.isBlank()) stringResource(R.string.kit_needed, expansionLabel) else null
    var tried by rememberSaveable(name) { mutableStateOf(false) }
    val feedback = LocalFeedback.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Heading(if (name.isEmpty()) stringResource(R.string.settings_alias_new) else "/$name")
        KitField(
            value = newName,
            onValueChange = { newName = it },
            label = nameLabel,
            required = true,
            error = nameProblem?.takeIf { tried || clash },
        )
        KitField(
            value = newExpansion,
            onValueChange = { newExpansion = it },
            label = expansionLabel,
            required = true,
            error = expansionProblem?.takeIf { tried },
            hint = stringResource(R.string.settings_alias_help),
        )
        KitButton(
            label = stringResource(R.string.save),
            onClick = {
                val problem = nameProblem ?: expansionProblem
                if (problem != null) {
                    tried = true
                    feedback(problem)
                } else onSave(cleanName, newExpansion.trim())
            },
            style = ButtonStyle.FILLED,
        )
        if (name.isNotEmpty()) {
            KitButton(
                label = stringResource(R.string.remove), onClick = onRemove,
                description = stringResource(R.string.remove_named, "/$name"), style = ButtonStyle.TEXT, destructive = true,
            )
        }
    }
}
