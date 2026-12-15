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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.script.ScriptInfo
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.CheckMenuItem
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.MenuButton
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.tvInitialFocus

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
 * unsaved changes are lost; and, when the script fails to load, Go to error. Unsaved changes are
 * kept in Heidrun's own storage as it goes to the background, where Android may end it, and
 * offered back, to keep or discard, when the script is opened again.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ScriptEditorScreen(
    name: String,
    initialSource: String,
    info: ScriptInfo?,
    onBack: () -> Unit,
    onSave: (String) -> Unit,
    /** Unsaved text kept from before, such as when Android ended Heidrun; null when there's none. */
    draft: String? = null,
    /** Keep [String], the text not yet saved, for when Android ends Heidrun. */
    onKeepDraft: (String) -> Unit = {},
    /** Forget the kept text: it's saved, discarded, or there's nothing unsaved. */
    onDropDraft: () -> Unit = {},
) {
    val restored = draft?.takeIf { it != initialSource }
    var value by remember(name) { mutableStateOf(TextFieldValue(restored ?: initialSource)) }
    var savedText by remember(name) { mutableStateOf(initialSource) }
    val dirty = value.text != savedText
    // Changes brought back, until kept or discarded.
    var offering by remember(name) { mutableStateOf(restored != null) }
    // Left by choice: what's unsaved is gone, not kept.
    val left = remember(name) { booleanArrayOf(false) }
    var wrap by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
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
        offering = false
        onDropDraft()
        say(savedMsg)
    }
    fun leaveNow() {
        left[0] = true
        onDropDraft()
        onBack()
    }
    fun leave() { if (dirty) confirmDiscard = true else leaveNow() }

    // What isn't saved is kept as Heidrun goes to the background, where Android may end it, and as
    // the editor goes without being left, such as for a notification's conversation.
    val keepNow by rememberUpdatedState {
        // Read from the text itself, which may have changed since the screen was last drawn.
        if (!left[0]) { if (value.text != savedText) onKeepDraft(value.text) else onDropDraft() }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, name) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) keepNow() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            keepNow()
        }
    }

    BackHandler(enabled = true) { leave() }

    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp)
    Scaffold(
        // Opened over the script list: say which script, not just Scripts.
        modifier = Modifier.semantics { paneTitle = name },
        topBar = {
            TopAppBar(
                title = { Text(name, fontFamily = FontFamily.Monospace, maxLines = 1, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    KitButton(label = stringResource(R.string.cancel), onClick = { leave() }, style = ButtonStyle.TEXT)
                },
                actions = {
                    KitButton(label = stringResource(R.string.save), onClick = { save() }, style = ButtonStyle.TEXT)
                    MenuButton(label = stringResource(R.string.editor_tools), style = ButtonStyle.TEXT) { close ->
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_where)) }, onClick = { close(); whereAmI() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_read_line)) }, onClick = { close(); readLine() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_go_to_line)) }, onClick = { close(); goToLine = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_find)) }, onClick = { close(); finding = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_undo)) }, onClick = { close(); doUndo() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_redo)) }, onClick = { close(); doRedo() })
                            CheckMenuItem(
                                text = { Text(stringResource(R.string.editor_wrap)) },
                                checked = wrap,
                                onClick = { close(); wrap = !wrap },
                            )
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
            // Changes kept from before, such as when Android ended Heidrun, offered to keep or
            // discard; said once as the editor opens.
            if (offering) {
                val restoredMsg = stringResource(R.string.editor_changes_restored)
                val feedback = fail.terrible.dev.heidrun.ui.kit.LocalFeedback.current
                LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(400)
                    feedback(restoredMsg)
                }
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(restoredMsg, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KitButton(label = stringResource(R.string.editor_keep_restored), onClick = {
                                offering = false
                                runCatching { fieldFocus.requestFocus() }
                            })
                            KitButton(label = stringResource(R.string.editor_discard), onClick = {
                                value = TextFieldValue(savedText)
                                undo.clear()
                                redo.clear()
                                offering = false
                                onDropDraft()
                                runCatching { fieldFocus.requestFocus() }
                            })
                        }
                    }
                }
            }
            // The status line: what the last command found, shown, and said as an announcement a
            // moment later. A live region was talked over: choosing Where am I or Read line closes
            // the menu, and the screen reader reads where focus lands instead.
            val feedback = fail.terrible.dev.heidrun.ui.kit.LocalFeedback.current
            LaunchedEffect(statusSeq) {
                if (status.isEmpty()) return@LaunchedEffect
                kotlinx.coroutines.delay(400)
                feedback(status)
            }
            if (status.isNotEmpty()) {
                Text(
                    status,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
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
                            KitButton(label = stringResource(R.string.editor_go_to_error), onClick = { jumpToLine(n) })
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
                    KitField(
                        value = query,
                        onValueChange = { query = it },
                        label = stringResource(R.string.editor_find_label),
                        modifier = Modifier.weight(1f).tvInitialFocus(),
                        kind = FieldKind.PLAIN,
                        imeAction = ImeAction.Search,
                        onImeAction = { find(true) },
                    )
                    KitButton(label = stringResource(R.string.editor_previous), onClick = { find(false) }, style = ButtonStyle.TEXT)
                    KitButton(label = stringResource(R.string.editor_next), onClick = { find(true) }, style = ButtonStyle.TEXT)
                    KitButton(label = stringResource(R.string.close), onClick = { finding = false; runCatching { fieldFocus.requestFocus() } }, style = ButtonStyle.TEXT)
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
        val lineLabel = stringResource(R.string.editor_line_number, total)
        val missing = stringResource(R.string.kit_needed, lineLabel)
        KitDialog(
            title = stringResource(R.string.editor_go_to_line),
            onDismiss = { goToLine = false },
            contentTakesFocus = true,
            confirm = DialogAction(stringResource(R.string.editor_go), blockedBy = if (number.toIntOrNull() == null) missing else null) {
                number.toIntOrNull()?.let { goToLine = false; jumpToLine(it.coerceIn(1, total)) }
            },
        ) {
            KitField(
                value = number,
                onValueChange = { number = it.filter { c -> c.isDigit() } },
                label = lineLabel,
                modifier = Modifier.tvInitialFocus(),
                kind = FieldKind.NUMBER,
                required = true,
                error = if (tried && number.toIntOrNull() == null) missing else null,
                maxLength = 6,
                imeAction = ImeAction.Go,
                onImeAction = { number.toIntOrNull()?.let { goToLine = false; jumpToLine(it.coerceIn(1, total)) } },
            )
        }
    }
    if (confirmDiscard) {
        KitDialog(
            title = stringResource(R.string.editor_discard_title),
            onDismiss = { confirmDiscard = false },
            dismissLabel = stringResource(R.string.editor_keep_editing),
            confirm = DialogAction(stringResource(R.string.editor_discard), destructive = true) { confirmDiscard = false; leaveNow() },
        ) {
            Text(stringResource(R.string.editor_discard_body, name))
        }
    }
}
