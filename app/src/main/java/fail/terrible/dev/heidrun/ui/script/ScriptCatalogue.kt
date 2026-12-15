/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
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

package fail.terrible.dev.heidrun.ui.script

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.CatalogueScript
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ScriptCatalogueState
import fail.terrible.dev.heidrun.ScriptRepo
import fail.terrible.dev.heidrun.script.ScriptInfo
import fail.terrible.dev.heidrun.ui.SectionRow
import fail.terrible.dev.heidrun.ui.SettingsSubheading
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.announced
import fail.terrible.dev.heidrun.ui.kit.tvInitialFocus
import fail.terrible.dev.heidrun.updateSourceOf
import fail.terrible.dev.heidrun.versionHigher

/** The categories in the order they're listed; a repository's own come after them. */
private val CATEGORY_ORDER = listOf("fun", "games", "text", "tools", "channel", "media")

/** Scripts listed under no category of their own. */
private const val OTHER = "other"

/** A script's key on this screen: its repository and its name. */
private fun CatalogueScript.key() = repo.url + "\n" + name

/**
 * Browse scripts, in three pages so a screen reader has little to go through on each: the list,
 * one button a script under a heading for each category, with a category to show and a search;
 * a script's own page, with what it does and reaches and Install, Update, Turn on or off, Edit
 * and Remove; and the repositories with installing from a link. Back goes up a page, and to the
 * script last opened.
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
    onToggle: (name: String, enabled: Boolean) -> Unit,
    onRemove: (name: String) -> Unit,
    onUpdateAll: (List<CatalogueScript>) -> Unit = {},
    /** Open an installed script, by its file name, in the editor. */
    onEdit: (name: String) -> Unit = {},
) {
    // "list", "script" or "sources", and the script open or last opened, by key.
    var page by rememberSaveable { mutableStateOf("list") }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val open = state.scripts.firstOrNull { it.key() == openKey }
    // A script gone from its catalogue while open: back to the list.
    if (page == "script" && open == null && !state.loading) page = "list"
    fun up() { page = "list" }
    BackHandler(enabled = page != "list") { up() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val t = when (page) {
                        "script" -> open?.name.orEmpty()
                        "sources" -> stringResource(R.string.catalogue_sources)
                        else -> stringResource(R.string.catalogue_title)
                    }
                    Heading(t, style = androidx.compose.material3.LocalTextStyle.current, fontWeight = null)
                },
                navigationIcon = {
                    KitButton(label = stringResource(R.string.back), onClick = { if (page == "list") onBack() else up() },
                        modifier = Modifier.tvInitialFocus(), style = ButtonStyle.TEXT)
                },
                actions = {
                    if (page == "list") KitButton(label = stringResource(R.string.scripts_reload), onClick = onReload, style = ButtonStyle.TEXT, enabled = !state.loading)
                },
            )
        },
    ) { pad ->
        when {
            page == "script" && open != null -> ScriptPage(
                open, installed.firstOrNull { it.name == "${open.name}.hex" }, state,
                onInstall, onToggle, onRemove, onEdit, Modifier.padding(pad),
            )
            page == "sources" -> Column(
                Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Repositories(state.repos, state.errors, onAddRepo, onRemoveRepo)
                FromLink(onInstallLink, busy = state.installing != null)
            }
            else -> ScriptList(
                state, installed, category, { category = it }, query, { query = it }, returnTo, { returnTo = null },
                onOpen = { s -> openKey = s.key(); returnTo = s.key(); page = "script" },
                onSources = { page = "sources" },
                onUpdateAll = onUpdateAll,
                listState = listState, modifier = Modifier.padding(pad),
            )
        }
    }
}

@Composable
private fun ScriptList(
    state: ScriptCatalogueState,
    installed: List<ScriptInfo>,
    category: String?,
    onCategory: (String?) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    returnTo: String?,
    onReturned: () -> Unit,
    onOpen: (CatalogueScript) -> Unit,
    onSources: () -> Unit,
    onUpdateAll: (List<CatalogueScript>) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    modifier: Modifier,
) {
    val loading = stringResource(R.string.catalogue_loading)
    fun cats(s: CatalogueScript) = s.categories.ifEmpty { listOf(OTHER) }
    val present = state.scripts.flatMap { cats(it) }.distinct()
    val order = CATEGORY_ORDER.filter { it in present } + present.filter { it !in CATEGORY_ORDER && it != OTHER }.sorted() +
        listOf(OTHER).filter { it in present }
    val q = query.trim()
    val shown = state.scripts.filter { s ->
        (category == null || category in cats(s)) &&
            (q.isEmpty() || s.name.contains(q, ignoreCase = true) || s.description.contains(q, ignoreCase = true))
    }
    LazyColumn(
        modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(key = "note") { Text(stringResource(R.string.catalogue_off_note), style = MaterialTheme.typography.bodyMedium) }
        state.message?.let { m -> item(key = "message") { Text(m, color = MaterialTheme.colorScheme.primary, modifier = Modifier.announced(m)) } }
        if (state.loading) item(key = "loading") { Text(loading, modifier = Modifier.announced(loading)) }
        // Updates, near the top: all at once, but not over someone's edits, which are left to
        // update one at a time with the warning that they'll be replaced. Each only from the
        // repository it came from.
        val updates = state.scripts.mapNotNull { s ->
            installed.firstOrNull { it.name == "${s.name}.hex" }
                ?.takeIf { it.catalogueVersion != null && versionHigher(s.version, it.catalogueVersion) }
                ?.takeIf { updateSourceOf(it, state.scripts) == s.repo.url }?.let { s to it.edited }
        }.distinctBy { it.first.name }
        val updatable = updates.filterNot { it.second }.map { it.first }
        if (updates.isNotEmpty()) {
            item(key = "updates") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SettingsSubheading(stringResource(R.string.catalogue_updates_heading))
                    Text(stringResource(R.string.catalogue_updates_for, updates.joinToString(", ") { it.first.name }))
                    if (updatable.isNotEmpty()) KitButton(
                        label = stringResource(R.string.catalogue_update_all), onClick = { onUpdateAll(updatable) },
                        loading = state.installing != null, enabled = state.installing == null,
                    )
                    if (updates.any { it.second }) Text(stringResource(R.string.catalogue_update_all_edited), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        // Installed scripts a repository has since taken out, and why: first, as it matters most.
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
        for (repo in state.repos) {
            state.errors[repo.url]?.let { e ->
                item(key = "err:" + repo.url) { Text(repo.name + ": " + stringResource(R.string.catalogue_repo_error, e), color = MaterialTheme.colorScheme.error) }
            }
        }
        if (state.scripts.isNotEmpty()) {
            item(key = "category") {
                ChoicePicker(
                    label = stringResource(R.string.catalogue_category),
                    choices = listOf<Pair<String?, String>>(null to stringResource(R.string.catalogue_all)) +
                        order.map { it to categoryLabel(it) },
                    current = category,
                ) { onCategory(it) }
            }
            item(key = "search") {
                KitField(value = query, onValueChange = onQuery, label = stringResource(R.string.catalogue_search),
                    modifier = Modifier.fillMaxWidth())
            }
        }
        for (c in order) {
            if (category != null && c != category) continue
            val inIt = shown.filter { c in cats(it) }
            if (inIt.isEmpty()) continue
            item(key = "h:$c") { SettingsSubheading(categoryLabel(c)) }
            for (s in inIt) {
                item(key = "s:$c:" + s.key()) {
                    val mine = installed.firstOrNull { it.name == "${s.name}.hex" }
                    val from = if (s.repo.official) null else s.repo.name
                    SectionRow(
                        label = s.name,
                        summary = listOfNotNull(s.summary.takeIf { it.isNotBlank() }, stateText(s, mine, state.scripts), from).joinToString(", "),
                        onClick = { onOpen(s) },
                        // The first heading it's under takes focus back, when it's under two.
                        takeFocus = returnTo == s.key() && c == order.first { it in cats(s) },
                        onFocusTaken = onReturned,
                    )
                }
            }
        }
        if (shown.isEmpty() && !state.loading) {
            item(key = "none") {
                Text(stringResource(if (state.scripts.isEmpty()) R.string.catalogue_none else R.string.catalogue_no_match))
            }
        }
        item(key = "sources") {
            KitButton(label = stringResource(R.string.catalogue_sources), onClick = onSources,
                modifier = Modifier.padding(top = 12.dp))
        }
    }
}

/**
 * Where a catalogue script stands here: not installed, someone's own of that name, one of that
 * name from another repository, an update, or on or off.
 */
@Composable
private fun stateText(s: CatalogueScript, mine: ScriptInfo?, listed: List<CatalogueScript>): String = when {
    mine == null -> stringResource(R.string.catalogue_state_not_installed)
    mine.catalogueVersion == null -> stringResource(R.string.catalogue_state_own)
    updateSourceOf(mine, listed) != s.repo.url -> stringResource(R.string.catalogue_state_other_repo)
    versionHigher(s.version, mine.catalogueVersion) -> stringResource(R.string.catalogue_state_update)
    mine.enabled -> stringResource(R.string.catalogue_state_on)
    else -> stringResource(R.string.catalogue_state_off)
}

/** A category's name as shown; one Heidrun doesn't know is shown as the repository wrote it. */
@Composable
internal fun categoryLabel(id: String): String = when (id) {
    "fun" -> stringResource(R.string.script_cat_fun)
    "games" -> stringResource(R.string.script_cat_games)
    "text" -> stringResource(R.string.script_cat_text)
    "tools" -> stringResource(R.string.script_cat_tools)
    "channel" -> stringResource(R.string.script_cat_channel)
    "media" -> stringResource(R.string.script_cat_media)
    OTHER -> stringResource(R.string.script_cat_other)
    else -> id.replaceFirstChar { it.uppercase() }
}

/** One script: what it is and does, what it reaches, and what can be done with it here. */
@Composable
private fun ScriptPage(
    s: CatalogueScript,
    mine: ScriptInfo?,
    state: ScriptCatalogueState,
    onInstall: (CatalogueScript) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onRemove: (String) -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Heading(stringResource(R.string.catalogue_name_version, s.name, s.version))
        Text(s.description)
        if (s.categories.isNotEmpty()) Text(stringResource(R.string.catalogue_category_line, s.categories.map { categoryLabel(it) }.joinToString(", ")))
        if (s.authors.isNotEmpty()) Text(stringResource(R.string.catalogue_by, s.authors.joinToString(", ")))
        Text(stringResource(R.string.catalogue_licence, s.license))
        Text(stringResource(R.string.catalogue_from_repo, s.repo.name))
        if (!s.repo.official) Text(stringResource(R.string.catalogue_unreviewed), color = MaterialTheme.colorScheme.error)
        Text(usesText(s.uses))
        if (s.commands.isNotEmpty()) {
            SettingsSubheading(stringResource(R.string.catalogue_commands_heading))
            for (c in s.commands) {
                // Each command with what it does, as the script's own help says.
                Text(s.help[c]?.let { "/$c: $it" } ?: "/$c")
            }
        }
        SettingsSubheading(stringResource(R.string.catalogue_here_heading))
        val busy = state.installing == s.name
        val file = "${s.name}.hex"
        when {
            mine == null -> KitButton(label = stringResource(R.string.catalogue_install), onClick = { onInstall(s) },
                description = stringResource(R.string.catalogue_install_named, s.name), loading = busy, enabled = state.installing == null)
            // Someone's own script of the same name is never replaced from here, nor one from
            // another repository.
            mine.catalogueVersion == null -> Text(stringResource(R.string.catalogue_own_same_name, s.name))
            updateSourceOf(mine, state.scripts) != s.repo.url -> Text(stringResource(R.string.catalogue_other_repo, s.name, s.repo.name))
            else -> {
                Text(stateText(s, mine, state.scripts))
                if (versionHigher(s.version, mine.catalogueVersion)) KitButton(
                    label = stringResource(if (mine.edited) R.string.catalogue_update_edited else R.string.catalogue_update, s.version),
                    onClick = { onInstall(s) }, description = stringResource(R.string.catalogue_update_named, s.name, s.version),
                    loading = busy, enabled = state.installing == null, destructive = mine.edited,
                )
                KitButton(
                    label = stringResource(if (mine.enabled) R.string.catalogue_turn_off else R.string.catalogue_turn_on),
                    onClick = { onToggle(file, !mine.enabled) },
                )
                KitButton(
                    label = stringResource(R.string.edit), onClick = { onEdit(file) },
                    description = stringResource(R.string.edit_named, s.name), style = ButtonStyle.TEXT,
                )
                KitButton(
                    label = stringResource(R.string.remove), onClick = { onRemove(file) },
                    description = stringResource(R.string.remove_named, s.name), style = ButtonStyle.TEXT, destructive = true,
                )
            }
        }
    }
}

/** What a script reaches beyond Heidrun, in words. */
@Composable
private fun usesText(uses: List<String>): String {
    if (uses.isEmpty()) return stringResource(R.string.catalogue_uses_none)
    val words = uses.map { u ->
        when (u) {
            "http" -> stringResource(R.string.catalogue_uses_http)
            "files" -> stringResource(R.string.catalogue_uses_files)
            "notify" -> stringResource(R.string.catalogue_uses_notify)
            "raw" -> stringResource(R.string.catalogue_uses_raw)
            else -> u
        }
    }
    return stringResource(R.string.catalogue_uses, words.joinToString(", "))
}

@Composable
private fun Repositories(repos: List<ScriptRepo>, errors: Map<String, String>, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingsSubheading(stringResource(R.string.catalogue_repos))
        for (r in repos) {
            Text(r.name + if (r.official) "" else " (" + r.url + ")")
            if (!r.official) Text(stringResource(R.string.catalogue_unreviewed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            errors[r.url]?.let { Text(stringResource(R.string.catalogue_repo_error, it), color = MaterialTheme.colorScheme.error) }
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
