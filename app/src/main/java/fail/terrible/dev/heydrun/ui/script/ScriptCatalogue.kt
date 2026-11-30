/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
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

package fail.terrible.dev.heydrun.ui.script

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heydrun.CatalogueScript
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.ScriptCatalogueState
import fail.terrible.dev.heydrun.ScriptRepo
import fail.terrible.dev.heydrun.script.ScriptInfo
import fail.terrible.dev.heydrun.ui.SettingsSubheading
import fail.terrible.dev.heydrun.ui.kit.ButtonStyle
import fail.terrible.dev.heydrun.ui.kit.Heading
import fail.terrible.dev.heydrun.ui.kit.KitButton
import fail.terrible.dev.heydrun.ui.kit.KitField
import fail.terrible.dev.heydrun.ui.kit.announced
import fail.terrible.dev.heydrun.ui.kit.tvInitialFocus
import fail.terrible.dev.heydrun.versionHigher

/**
 * Browse scripts: each repository's scripts, what they do and reach, and Install or Update, then
 * the repositories themselves, and installing from a link. Everything installs switched off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScriptCatalogueScreen(
    state: ScriptCatalogueState,
    installed: List<ScriptInfo>,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onInstall: (CatalogueScript) -> Unit,
    onInstallLink: (String) -> Unit,
    onAddRepo: (String) -> Unit,
    onRemoveRepo: (String) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Heading(stringResource(R.string.catalogue_title), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = null) },
                navigationIcon = { KitButton(label = stringResource(R.string.back), onClick = onBack, modifier = Modifier.tvInitialFocus(), style = ButtonStyle.TEXT) },
                actions = { KitButton(label = stringResource(R.string.scripts_reload), onClick = onReload, style = ButtonStyle.TEXT, enabled = !state.loading) },
            )
        },
    ) { pad ->
        val loading = stringResource(R.string.catalogue_loading)
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "note") { Text(stringResource(R.string.catalogue_off_note), style = MaterialTheme.typography.bodyMedium) }
            state.message?.let { m -> item(key = "message") { Text(m, color = MaterialTheme.colorScheme.primary, modifier = Modifier.announced(m)) } }
            if (state.loading) item(key = "loading") { Text(loading, modifier = Modifier.announced(loading)) }
            for (repo in state.repos) {
                item(key = "repo:" + repo.url) {
                    Column {
                        SettingsSubheading(repo.name)
                        if (!repo.official) Text(stringResource(R.string.catalogue_unreviewed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        state.errors[repo.url]?.let { Text(stringResource(R.string.catalogue_repo_error, it), color = MaterialTheme.colorScheme.error) }
                    }
                }
                val scripts = state.scripts.filter { it.repo == repo }
                if (scripts.isEmpty() && !state.loading && repo.url !in state.errors) {
                    item(key = "none:" + repo.url) { Text(stringResource(R.string.catalogue_none)) }
                }
                for (s in scripts) {
                    item(key = "s:" + repo.url + s.name) { ScriptCard(s, installed.firstOrNull { it.name == "${s.name}.hex" }, state, onInstall) }
                }
            }
            // Installed scripts a repository has since taken out, and why.
            val gone = state.removed.filter { r -> installed.any { it.name == "${r.name}.hex" && it.catalogueVersion != null } }
            if (gone.isNotEmpty()) {
                item(key = "removed") {
                    Column {
                        SettingsSubheading(stringResource(R.string.catalogue_removed_heading))
                        for (r in gone) {
                            Text(
                                stringResource(R.string.catalogue_removed_line, r.name, r.repo.name, r.reason),
                                color = if (r.critical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            item(key = "repos") { Repositories(state.repos, onAddRepo, onRemoveRepo) }
            item(key = "link") { FromLink(onInstallLink, busy = state.installing != null) }
        }
    }
}

@Composable
private fun ScriptCard(s: CatalogueScript, mine: ScriptInfo?, state: ScriptCatalogueState, onInstall: (CatalogueScript) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Heading(stringResource(R.string.catalogue_name_version, s.name, s.version))
            Text(s.description)
            if (s.authors.isNotEmpty()) Text(stringResource(R.string.catalogue_by, s.authors.joinToString(", ")), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.catalogue_licence, s.license), style = MaterialTheme.typography.bodySmall)
            if (s.commands.isNotEmpty()) Text(stringResource(R.string.catalogue_commands, s.commands.joinToString(" ") { "/$it" }), style = MaterialTheme.typography.bodySmall)
            Text(usesText(s.uses), style = MaterialTheme.typography.bodySmall)
            val busy = state.installing == s.name
            when {
                mine == null -> KitButton(label = stringResource(R.string.catalogue_install), onClick = { onInstall(s) },
                    description = stringResource(R.string.catalogue_install_named, s.name), loading = busy, enabled = state.installing == null)
                // Someone's own script of the same name is never replaced from here.
                mine.catalogueVersion == null -> Text(stringResource(R.string.catalogue_own_same_name, s.name), style = MaterialTheme.typography.bodySmall)
                versionHigher(s.version, mine.catalogueVersion) -> KitButton(
                    label = stringResource(if (mine.edited) R.string.catalogue_update_edited else R.string.catalogue_update, s.version),
                    onClick = { onInstall(s) }, description = stringResource(R.string.catalogue_update_named, s.name, s.version),
                    loading = busy, enabled = state.installing == null, destructive = mine.edited,
                )
                else -> Text(stringResource(R.string.catalogue_installed_badge), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** What a script reaches beyond Heydrun, in words. */
@Composable
private fun usesText(uses: List<String>): String {
    if (uses.isEmpty()) return stringResource(R.string.catalogue_uses_none)
    val words = uses.map { u ->
        when (u) {
            "http" -> stringResource(R.string.catalogue_uses_http)
            "files" -> stringResource(R.string.catalogue_uses_files)
            "notify" -> stringResource(R.string.catalogue_uses_notify)
            "raw" -> stringResource(R.string.catalogue_uses_raw)
            "age" -> stringResource(R.string.catalogue_uses_age)
            else -> u
        }
    }
    return stringResource(R.string.catalogue_uses, words.joinToString(", "))
}

@Composable
private fun Repositories(repos: List<ScriptRepo>, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingsSubheading(stringResource(R.string.catalogue_repos))
        for (r in repos) {
            Text(r.name + if (r.official) "" else " (" + r.url + ")")
            if (!r.official) KitButton(label = stringResource(R.string.remove), onClick = { onRemove(r.url) },
                description = stringResource(R.string.catalogue_remove_repo, r.name), style = ButtonStyle.TEXT, destructive = true)
        }
        KitField(value = url, onValueChange = { url = it }, label = stringResource(R.string.catalogue_repo_url), hint = stringResource(R.string.catalogue_repo_hint))
        KitButton(label = stringResource(R.string.catalogue_add_repo), onClick = { onAdd(url); url = "" }, enabled = url.isNotBlank())
    }
}

@Composable
private fun FromLink(onInstall: (String) -> Unit, busy: Boolean) {
    var url by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingsSubheading(stringResource(R.string.catalogue_from_link))
        KitField(value = url, onValueChange = { url = it }, label = stringResource(R.string.catalogue_link_url))
        KitButton(label = stringResource(R.string.catalogue_install), onClick = { onInstall(url); url = "" },
            description = stringResource(R.string.catalogue_install_link), enabled = url.isNotBlank() && !busy)
    }
}
