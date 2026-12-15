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

package fail.terrible.dev.heidrun.ui.script

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import fail.terrible.dev.heidrun.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.ConfirmDialog
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.SwitchRow
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.tvInitialFocus
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fail.terrible.dev.heidrun.script.ScriptInfo
import fail.terrible.dev.heidrun.script.ScriptsUiState

/**
 * Scripts management: list, enable/disable, load status, and add by importing or pasting.
 * [ScriptsScreen] is the full screen (Settings > Scripts); [ScriptsDialog] is a compact version for
 * the chat overflow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptsScreen(
    state: ScriptsUiState,
    onBack: () -> Unit,
    onToggle: (name: String, enabled: Boolean) -> Unit,
    onRemove: (name: String) -> Unit,
    onReloadAll: () -> Unit,
    onOption: (script: String, option: String, on: Boolean) -> Unit = { _, _, _ -> },
    onOptionValue: (script: String, option: String, value: String) -> Unit = { _, _, _ -> },
    onImportFile: () -> Unit,
    onPaste: (name: String, source: String) -> Unit,
    /** A file picked with Import file, as its name and source, to add; null when none. */
    imported: Pair<String, String>? = null,
    /** [imported] has been added, or declined. */
    onImportDone: () -> Unit = {},
    onRead: (name: String) -> String? = { null },
    catalogue: fail.terrible.dev.heidrun.ScriptCatalogueState = fail.terrible.dev.heidrun.ScriptCatalogueState(),
    onBrowse: () -> Unit = {},
    onInstallFromCatalogue: (fail.terrible.dev.heidrun.CatalogueScript) -> Unit = {},
    onUpdateAllFromCatalogue: (List<fail.terrible.dev.heidrun.CatalogueScript>) -> Unit = {},
    onInstallLink: (String) -> Unit = {},
    onAddRepo: (String) -> Unit = {},
    onRemoveRepo: (String) -> Unit = {},
    /** A script's unsaved text, kept for when Android ends Heidrun with the editor open; null when none. */
    draftFor: (name: String) -> String? = { null },
    onKeepDraft: (name: String, text: String) -> Unit = { _, _ -> },
    onDropDraft: (name: String) -> Unit = {},
) {
    var pasting by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    // Kept when Android ends Heidrun, so the editor or Browse scripts opens again on return.
    var browsing by rememberSaveable { mutableStateOf(false) }
    var editingName by rememberSaveable { mutableStateOf<String?>(null) }
    // Removing deletes the file and what the script saved, so it's asked first, from the list
    // and from Browse scripts alike.
    var removing by remember { mutableStateOf<String?>(null) }
    removing?.let { name ->
        ConfirmDialog(
            title = stringResource(R.string.script_remove_title, name),
            body = stringResource(R.string.script_remove_body),
            confirmLabel = stringResource(R.string.remove),
            onConfirm = { removing = null; onRemove(name) },
            onDismiss = { removing = null },
        )
    }
    // A file under a new name is added at once; under the name of one installed, which it would
    // replace with any changes made to it, it's asked first.
    val installedNames = state.scripts.map { it.name }.toSet()
    imported?.let { picked ->
        val file = scriptFileName(picked.first, state.backendName)
        if (installedNames.none { it.equals(file, ignoreCase = true) }) {
            androidx.compose.runtime.LaunchedEffect(picked) { onPaste(picked.first, picked.second); onImportDone() }
        } else {
            ConfirmDialog(
                title = stringResource(R.string.script_replace_title, file),
                body = stringResource(R.string.script_replace_body, file),
                confirmLabel = stringResource(R.string.replace),
                onConfirm = { onPaste(picked.first, picked.second); onImportDone() },
                onDismiss = onImportDone,
            )
        }
    }
    // Browse scripts keeps its page while a script from it is edited, so Back returns there.
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    // With scripts from a catalogue installed, its list is read once on opening, so a script it
    // has taken out says so here, and updates are seen. Nothing is fetched without one.
    val fromCatalogue = state.scripts.any { it.catalogueVersion != null }
    androidx.compose.runtime.LaunchedEffect(fromCatalogue) {
        if (fromCatalogue && catalogue.scripts.isEmpty() && catalogue.removed.isEmpty() && !catalogue.loading) onBrowse()
    }

    // Full-screen source editor, over the list or Browse scripts. A new script is saved, switched
    // off as any is, when it's first saved.
    val editing = editingName
    if (editing != null) {
        ScriptEditorScreen(
            name = editing,
            initialSource = onRead(editing) ?: "",
            info = state.scripts.firstOrNull { it.name == editing },
            onBack = { editingName = null },
            // Saving keeps the editor open: it says Saved, and shows a load error with its line.
            onSave = { src -> onPaste(editing, src) },
            draft = remember(editing) { draftFor(editing) },
            onKeepDraft = { text -> onKeepDraft(editing, text) },
            onDropDraft = { onDropDraft(editing) },
        )
        return
    }

    // Browse scripts, which reads the catalogues only once it's opened.
    if (browsing) pages.SaveableStateProvider("browse") {
        ScriptCatalogueScreen(
            state = catalogue,
            installed = state.scripts,
            // Left for the list: opened again, it starts at its list.
            onBack = { browsing = false; pages.removeState("browse") },
            onReload = onBrowse,
            onInstall = onInstallFromCatalogue,
            onInstallLink = onInstallLink,
            onAddRepo = onAddRepo,
            onRemoveRepo = onRemoveRepo,
            onToggle = onToggle,
            onRemove = { removing = it },
            onUpdateAll = onUpdateAllFromCatalogue,
            onEdit = { editingName = it },
        )
    }
    if (browsing) return

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Heading(stringResource(R.string.scripts_title), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = null) },
                navigationIcon = {
                    KitButton(label = stringResource(R.string.back), onClick = onBack, modifier = Modifier.tvInitialFocus(), style = ButtonStyle.TEXT)
                },
                actions = {
                    KitButton(label = stringResource(R.string.scripts_reload), onClick = onReloadAll, style = ButtonStyle.TEXT)
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            // The header is the list's first item, so it scrolls away instead of permanently taking
            // space that a landscape phone doesn't have.
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "header") { ScriptsHeader(state) }
                if (state.scripts.isEmpty()) {
                    item(key = "empty") { ScriptsEmpty() }
                } else {
                    items(state.scripts, key = { it.name }) { s ->
                        Box(Modifier.padding(horizontal = 12.dp)) {
                            ScriptRow(s, onToggle, onRemove = { removing = it }, onEdit = { editingName = it }, onOption = onOption, onOptionValue = onOptionValue,
                                takenOut = catalogue.removed.firstOrNull { r -> s.catalogueVersion != null && "${r.name}.hex" == s.name })
                        }
                    }
                }
            }

            HorizontalDivider()
            KitButton(
                label = stringResource(R.string.scripts_browse),
                onClick = { browsing = true; onBrowse() },
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp),
            )
            KitButton(
                label = stringResource(R.string.scripts_new),
                onClick = { naming = true },
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
            )
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KitButton(label = stringResource(R.string.scripts_import_file), onClick = { onImportFile() }, modifier = Modifier.weight(1f))
                KitButton(label = stringResource(R.string.scripts_paste), onClick = { pasting = true }, modifier = Modifier.weight(1f))
            }
        }
    }

    if (pasting) PasteDialog(state.backendName, taken = installedNames, onDismiss = { pasting = false }) { name, src ->
        pasting = false; onPaste(name, src)
    }
    if (naming) NewScriptDialog(state.backendName, taken = state.scripts.map { it.name }.toSet(), onDismiss = { naming = false }) { name ->
        naming = false; editingName = name
    }
}

/** The file name a script called [name] is saved as: with its extension, as installing adds it. */
internal fun scriptFileName(name: String, ext: String): String =
    name.trim().let { if (it.endsWith(".$ext", ignoreCase = true)) it else "$it.$ext" }

/** Name a new script, then write it in the editor; a name already installed is refused. */
@Composable
private fun NewScriptDialog(ext: String, taken: Set<String>, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    val nameLabel = stringResource(R.string.scripts_name_hint, ext)
    val file = scriptFileName(name, ext)
    val blocked = when {
        name.isBlank() -> stringResource(R.string.kit_needed, nameLabel)
        taken.any { it.equals(file, ignoreCase = true) } -> stringResource(R.string.scripts_new_exists, file)
        else -> null
    }
    KitDialog(
        title = stringResource(R.string.scripts_new_title),
        onDismiss = onDismiss,
        contentTakesFocus = true,
        confirm = DialogAction(stringResource(R.string.scripts_new_write), blockedBy = blocked) { onConfirm(file) },
    ) {
        KitField(
            value = name,
            onValueChange = { name = it },
            label = nameLabel,
            modifier = Modifier.tvInitialFocus(),
            kind = FieldKind.IDENTIFIER,
            required = true,
            error = if (tried && blocked != null) blocked else null,
        )
    }
}

@Composable
private fun ScriptsHeader(state: ScriptsUiState) {
    Card(
        Modifier.fillMaxWidth().padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.scripts_title), fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.scripts_header_desc, state.backendName),
                 style = MaterialTheme.typography.bodySmall,
                 color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.scripts.isNotEmpty()) {
                val on = state.scripts.count { it.enabled }
                val bad = state.scripts.count { it.enabled && !it.ok }
                val enabledOf = stringResource(R.string.scripts_enabled_of, on, state.scripts.size)
                val withErrors = if (bad > 0) stringResource(R.string.scripts_with_errors, bad) else ""
                Text(
                    buildString {
                        append(enabledOf)
                        if (bad > 0) append(withErrors)
                    },
                     style = MaterialTheme.typography.labelMedium,
                     color = if (bad > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ScriptsEmpty() {
    Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.scripts_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.scripts_none_hint),
                 style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ScriptRow(
    s: ScriptInfo,
    onToggle: (String, Boolean) -> Unit,
    onRemove: (String) -> Unit,
    onEdit: (String) -> Unit = {},
    onOption: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onOptionValue: (String, String, String) -> Unit = { _, _, _ -> },
    /** Why the catalogue it came from has taken it out, if it has. */
    takenOut: fail.terrible.dev.heidrun.CatalogueRemoved? = null,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            // The name, then its badges and how it's doing, all read as the one switch.
            SwitchRow(
                label = s.name,
                checked = s.enabled,
                onCheckedChange = { onToggle(s.name, it) },
                extra = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExtBadge(s.ext)
                        if ("games" in s.categories) GameBadge()
                    }
                    Spacer(Modifier.height(4.dp))
                    StatusPill(s)
                    // Read with the switch, as Browse scripts says it: taken out, by whom, and why.
                    takenOut?.let { r ->
                        Text(
                            stringResource(R.string.catalogue_removed_line, r.name, r.repo.name, r.reason),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (r.critical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
            // Its own options, as its header offers them, while it's on.
            if (s.enabled) for (o in s.options) {
                when (o.kind) {
                    fail.terrible.dev.heidrun.script.ScriptOption.Kind.SWITCH ->
                        SwitchRow(label = o.label, checked = o.on, onCheckedChange = { onOption(s.name, o.name, it) })
                    else -> fail.terrible.dev.heidrun.ui.kit.KitField(
                        value = o.value,
                        onValueChange = { v -> onOptionValue(s.name, o.name, v) },
                        label = o.label,
                        kind = if (o.kind == fail.terrible.dev.heidrun.script.ScriptOption.Kind.NUMBER) fail.terrible.dev.heidrun.ui.kit.FieldKind.NUMBER
                            else fail.terrible.dev.heidrun.ui.kit.FieldKind.TEXT,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            // Show the load error in full
            if (s.enabled && !s.ok) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        s.error ?: stringResource(R.string.scripts_load_error),
                         style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                         color = MaterialTheme.colorScheme.onErrorContainer,
                         modifier = Modifier.padding(8.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            // Each button names its script, as every card has an Edit and a Remove.
            val editLabel = stringResource(R.string.edit_named, s.name)
            val removeLabel = stringResource(R.string.remove_named, s.name)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                KitButton(label = stringResource(R.string.edit), onClick = { onEdit(s.name) }, description = editLabel, style = ButtonStyle.TEXT)
                KitButton(
                    label = stringResource(R.string.remove),
                    onClick = { onRemove(s.name) },
                    description = removeLabel,
                    style = ButtonStyle.TEXT,
                    destructive = true,
                )
            }
        }
    }
}

@Composable
private fun ExtBadge(ext: String) {
    Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            ".$ext",
             Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
             fontSize = 10.sp,
             fontFamily = FontFamily.Monospace,
             color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun StatusPill(s: ScriptInfo) {
    val (label, color) = when {
        !s.enabled -> stringResource(R.string.scripts_status_disabled) to MaterialTheme.colorScheme.onSurfaceVariant
        s.ok       -> stringResource(R.string.scripts_status_loaded) to MaterialTheme.colorScheme.primary
        else       -> stringResource(R.string.scripts_status_error) to MaterialTheme.colorScheme.error
    }
    Text(label, fontSize = 12.sp, color = color)
}

@Composable
private fun PasteDialog(ext: String, taken: Set<String>, onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    val nameLabel = stringResource(R.string.scripts_name_hint, ext)
    val sourceLabel = stringResource(R.string.scripts_source)
    val nameMissing = stringResource(R.string.kit_needed, nameLabel)
    val sourceMissing = stringResource(R.string.kit_needed, sourceLabel)
    // Pasting adds a script: one already installed is changed with its Edit, as for New script.
    val file = scriptFileName(name, ext)
    val nameProblem = when {
        name.isBlank() -> nameMissing
        taken.any { it.equals(file, ignoreCase = true) } -> stringResource(R.string.scripts_new_exists, file)
        else -> null
    }
    KitDialog(
        title = stringResource(R.string.scripts_paste_title),
        onDismiss = onDismiss,
        contentTakesFocus = true,
        confirm = DialogAction(
            stringResource(R.string.add),
            blockedBy = when {
                nameProblem != null -> nameProblem
                body.isBlank() -> sourceMissing
                else -> null
            },
        ) { onConfirm(name.trim(), body) },
    ) {
        KitField(
            value = name,
            onValueChange = { name = it },
            label = nameLabel,
            modifier = Modifier.tvInitialFocus(),
            kind = FieldKind.IDENTIFIER,
            required = true,
            error = if (tried) nameProblem else null,
        )
        KitField(
            value = body,
            onValueChange = { body = it },
            label = sourceLabel,
            modifier = Modifier.height(220.dp),
            required = true,
            error = if (tried && body.isBlank()) sourceMissing else null,
            singleLine = false,
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        )
    }
}

/** "Game", beside a script that says it's one. Read as part of the row. */
@Composable
private fun GameBadge() {
    Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
        Text(
            stringResource(R.string.script_game_badge),
            Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}
