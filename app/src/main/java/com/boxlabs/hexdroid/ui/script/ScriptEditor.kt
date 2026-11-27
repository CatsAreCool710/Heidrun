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

package com.boxlabs.hexdroid.ui.script

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boxlabs.hexdroid.R
import com.boxlabs.hexdroid.script.ScriptInfo
import com.boxlabs.hexdroid.ui.focusHighlight
import com.boxlabs.hexdroid.ui.tvInitialFocus

/** Where the cursor is: 1-based line and column, the line count, and the line's text. */
private data class CursorPlace(val line: Int, val lines: Int, val column: Int, val lineText: String)

private fun placeOf(text: String, cursor: Int): CursorPlace {
    val c = cursor.coerceIn(0, text.length)
    val start = text.lastIndexOf('\n', c - 1) + 1
    val end = text.indexOf('\n', c).let { if (it < 0) text.length else it }
    val line = text.substring(0, c).count { it == '\n' } + 1
    return CursorPlace(line, text.count { it == '\n' } + 1, c - start + 1, text.substring(start, end))
}

/** Offset of the start of 1-based [line], clamped to the text. */
private fun lineStart(text: String, line: Int): Int {
    var n = 1
    var i = 0
    while (n < line) {
        val next = text.indexOf('\n', i)
        if (next < 0) return i
        i = next + 1
        n++
    }
    return i
}

/** The line a load error names, from the parser's "line N: ..." messages. */
private fun errorLine(error: String?): Int? =
    error?.let { Regex("""\bline (\d+)""").find(it)?.groupValues?.get(1)?.toIntOrNull() }

/**
 * The script editor, made to be used with a screen reader as well as by sight. Built on a real
 * text field, so TalkBack's own reading by character, word and line works, with: a label that
 * stays after typing (not a contentDescription, which hides an editable field's text from
 * screen readers); a keyboard that doesn't autocorrect code; a status line, read out when it
 * changes, for "Where am I", saving, finding and going to lines; Go to line, Find with next
 * and previous, Undo and Redo, all in the menu and on keyboard shortcuts; a prompt before
 * unsaved changes are lost; and, when the script fails to load, Go to error.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ScriptEditorScreen(
    name: String,
    initialSource: String,
    canRevert: Boolean,
    info: ScriptInfo?,
    onBack: () -> Unit,
    onSave: (String) -> Unit,
    onRevert: () -> String?,
) {
    var value by remember(name) { mutableStateOf(TextFieldValue(initialSource)) }
    var savedText by remember(name) { mutableStateOf(initialSource) }
    val dirty = value.text != savedText
    var wrap by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var confirmRevert by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var goToLine by remember { mutableStateOf(false) }
    var finding by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val fieldFocus = remember { FocusRequester() }

    // Undo history: snapshots, with quick typing grouped into one step.
    val undo = remember(name) { ArrayList<TextFieldValue>() }
    val redo = remember(name) { ArrayList<TextFieldValue>() }
    var lastEditAt by remember { mutableLongStateOf(0L) }

    // The status line, read out each time it's set, even to the same words.
    var status by remember { mutableStateOf("") }
    var statusSeq by remember { mutableIntStateOf(0) }
    fun say(text: String) { status = text; statusSeq++ }

    val positionFmt = stringResource(R.string.editor_position)
    val blankLine = stringResource(R.string.editor_blank_line)
    val savedMsg = stringResource(R.string.editor_saved)
    val matchFmt = stringResource(R.string.editor_match)
    val noMatch = stringResource(R.string.editor_no_match)
    val nothingToUndo = stringResource(R.string.editor_nothing_to_undo)
    val nothingToRedo = stringResource(R.string.editor_nothing_to_redo)

    fun lineSpoken(p: CursorPlace) = p.lineText.ifBlank { blankLine }
    fun moveTo(offset: Int, end: Int = offset) {
        value = value.copy(selection = TextRange(offset.coerceIn(0, value.text.length), end.coerceIn(0, value.text.length)))
        runCatching { fieldFocus.requestFocus() }
    }
    fun whereAmI() {
        val p = placeOf(value.text, value.selection.start)
        say(String.format(positionFmt, p.line, p.lines, p.column))
    }
    fun readLine() = say(lineSpoken(placeOf(value.text, value.selection.start)))
    fun jumpToLine(n: Int) {
        val start = lineStart(value.text, n)
        moveTo(start)
        val p = placeOf(value.text, start)
        say(String.format(positionFmt, p.line, p.lines, 1) + ". " + lineSpoken(p))
    }
    fun find(forward: Boolean) {
        if (query.isEmpty()) return
        val t = value.text
        val hits = Regex(Regex.escape(query), RegexOption.IGNORE_CASE).findAll(t).map { it.range.first }.toList()
        if (hits.isEmpty()) { say(noMatch); return }
        val from = if (forward) value.selection.end else value.selection.start
        val idx = if (forward) hits.indexOfFirst { it >= from }.let { if (it < 0) 0 else it }
            else hits.indexOfLast { it < from }.let { if (it < 0) hits.lastIndex else it }
        val at = hits[idx]
        moveTo(at, at + query.length)
        say(String.format(matchFmt, idx + 1, hits.size) + ". " + lineSpoken(placeOf(t, at)))
    }
    fun doUndo() {
        if (undo.isEmpty()) { say(nothingToUndo); return }
        redo.add(value); value = undo.removeAt(undo.lastIndex); lastEditAt = 0L
    }
    fun doRedo() {
        if (redo.isEmpty()) { say(nothingToRedo); return }
        undo.add(value); value = redo.removeAt(redo.lastIndex); lastEditAt = 0L
    }
    fun save() {
        onSave(value.text)
        savedText = value.text
        say(savedMsg)
    }
    fun leave() { if (dirty) confirmDiscard = true else onBack() }

    BackHandler(enabled = true) { leave() }

    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp)
    Scaffold(
        // Opened over the script list: say which script, not just Scripts.
        modifier = Modifier.semantics { paneTitle = name },
        topBar = {
            TopAppBar(
                title = { Text(name, fontFamily = FontFamily.Monospace, maxLines = 1, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    TextButton(onClick = { leave() }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                        Text(stringResource(R.string.cancel))
                    }
                },
                actions = {
                    TextButton({ save() }, Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.save)) }
                    androidx.compose.foundation.layout.Box {
                        TextButton({ menu = true }, Modifier.focusHighlight(RoundedCornerShape(50))) {
                            Text(stringResource(R.string.editor_tools))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_where)) }, onClick = { menu = false; whereAmI() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_read_line)) }, onClick = { menu = false; readLine() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_go_to_line)) }, onClick = { menu = false; goToLine = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_find)) }, onClick = { menu = false; finding = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_undo)) }, onClick = { menu = false; doUndo() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_redo)) }, onClick = { menu = false; doRedo() })
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_wrap)) },
                                trailingIcon = { Checkbox(checked = wrap, onCheckedChange = null) },
                                onClick = { menu = false; wrap = !wrap },
                            )
                            if (canRevert) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.scripts_revert)) }, onClick = { menu = false; confirmRevert = true })
                            }
                        }
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .consumeWindowInsets(pad)
                .imePadding()
        ) {
            // The status line: what the last command found, read out as it changes.
            if (status.isNotEmpty()) {
                val spoken = if (statusSeq % 2 == 0) status else "$status "
                Text(
                    status,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .semantics {
                            contentDescription = spoken
                            liveRegion = LiveRegionMode.Polite
                        },
                )
            }
            // A load error, with the way to its line.
            val error = info?.error
            if (error != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            stringResource(R.string.editor_error, error),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        errorLine(error)?.let { n ->
                            OutlinedButton(onClick = { jumpToLine(n) }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                Text(stringResource(R.string.editor_go_to_error))
                            }
                        }
                    }
                }
            }
            // Find, under the toolbar while it's open.
            if (finding) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(stringResource(R.string.editor_find_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { find(true) }),
                        modifier = Modifier.weight(1f).tvInitialFocus(),
                    )
                    TextButton({ find(false) }, Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.editor_previous)) }
                    TextButton({ find(true) }, Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.editor_next)) }
                    TextButton({ finding = false; runCatching { fieldFocus.requestFocus() } }, Modifier.focusHighlight(RoundedCornerShape(50))) {
                        Text(stringResource(R.string.close))
                    }
                }
            }

            val vscroll = rememberScrollState()
            val hscroll = rememberScrollState()
            val label = stringResource(R.string.editor_label)
            Row(Modifier.fillMaxSize().verticalScroll(vscroll)) {
                // Line numbers are for the eye, and only line up when lines don't wrap.
                if (!wrap) {
                    val lineCount = remember(value.text) { value.text.count { it == '\n' } + 1 }
                    val gutter = remember(lineCount) { (1..lineCount).joinToString("\n") }
                    Text(
                        text = gutter,
                        style = mono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .clearAndSetSemantics {}
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .widthIn(min = 40.dp)
                            .padding(start = 8.dp, end = 8.dp, top = 30.dp, bottom = 10.dp),
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = { v ->
                        if (v.text != value.text) {
                            // A pause or a new line starts a new undo step.
                            val now = System.currentTimeMillis()
                            if (now - lastEditAt > 1_000 || v.text.length - value.text.length == 1 && v.text.getOrNull(v.selection.start - 1) == '\n') {
                                undo.add(value)
                                if (undo.size > 200) undo.removeAt(0)
                            }
                            lastEditAt = now
                            redo.clear()
                        }
                        value = v
                    },
                    textStyle = mono.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    // Code, not prose: no autocorrect, no capitals, no suggestions changing it.
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Text,
                    ),
                    // The label is part of the field, so it's read with it and stays after typing.
                    decorationBox = { inner ->
                        Column {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            inner()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(fieldFocus)
                        .focusHighlight(RoundedCornerShape(4.dp))
                        .onPreviewKeyEvent { ev ->
                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when {
                                ev.isCtrlPressed && ev.key == Key.S -> { save(); true }
                                ev.isCtrlPressed && ev.key == Key.G -> { goToLine = true; true }
                                ev.isCtrlPressed && ev.key == Key.F -> { finding = true; true }
                                ev.isCtrlPressed && ev.key == Key.L -> { whereAmI(); true }
                                ev.isCtrlPressed && ev.key == Key.Z -> { if (ev.isShiftPressed) doRedo() else doUndo(); true }
                                ev.isCtrlPressed && ev.key == Key.Y -> { doRedo(); true }
                                ev.key == Key.F3 -> { find(!ev.isShiftPressed); true }
                                else -> false
                            }
                        }
                        .padding(start = 10.dp, top = 10.dp, end = 10.dp, bottom = 10.dp)
                        .then(if (wrap) Modifier else Modifier.horizontalScroll(hscroll)),
                )
            }
        }
    }

    if (goToLine) {
        var number by remember { mutableStateOf("") }
        val total = value.text.count { it == '\n' } + 1
        AlertDialog(
            onDismissRequest = { goToLine = false },
            title = { Text(stringResource(R.string.editor_go_to_line)) },
            text = {
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text(stringResource(R.string.editor_line_number, total)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = {
                        number.toIntOrNull()?.let { goToLine = false; jumpToLine(it.coerceIn(1, total)) }
                    }),
                    modifier = Modifier.tvInitialFocus(),
                )
            },
            confirmButton = {
                TextButton(
                    { number.toIntOrNull()?.let { goToLine = false; jumpToLine(it.coerceIn(1, total)) } },
                    Modifier.focusHighlight(RoundedCornerShape(50)),
                ) { Text(stringResource(R.string.editor_go)) }
            },
            dismissButton = {
                TextButton({ goToLine = false }, Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.editor_discard_title)) },
            text = { Text(stringResource(R.string.editor_discard_body, name)) },
            confirmButton = {
                TextButton({ confirmDiscard = false; onBack() }, Modifier.focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.editor_discard))
                }
            },
            dismissButton = {
                TextButton({ confirmDiscard = false }, Modifier.tvInitialFocus().focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.editor_keep_editing))
                }
            },
        )
    }
    if (confirmRevert) {
        AlertDialog(
            onDismissRequest = { confirmRevert = false },
            title = { Text(stringResource(R.string.scripts_revert_title, name)) },
            text = { Text(stringResource(R.string.scripts_revert_body)) },
            confirmButton = {
                TextButton(
                    {
                        onRevert()?.let { src ->
                            undo.add(value)
                            value = TextFieldValue(src)
                            savedText = src
                        }
                        confirmRevert = false
                    },
                    Modifier.tvInitialFocus().focusHighlight(RoundedCornerShape(50)),
                ) { Text(stringResource(R.string.scripts_revert)) }
            },
            dismissButton = {
                TextButton({ confirmRevert = false }, Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
