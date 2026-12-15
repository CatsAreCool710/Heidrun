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

package fail.terrible.dev.heidrun.ui.kit

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R

/**
 * What a [KitField] holds, which decides its keyboard and how what's typed is treated:
 * - [TEXT], ordinary words, as typed;
 * - [IDENTIFIER], a nick, user or account name: no autocorrect and no capitals added, which a
 *   screen reader user may not notice changed "alice" to "Alice";
 * - [HOST], a server's address: the same, with a keyboard for addresses;
 * - [NUMBER], digits;
 * - [PASSWORD], hidden, with a button to show it, and marked as a password for screen readers.
 */
enum class FieldKind { TEXT, PLAIN, IDENTIFIER, HOST, EMAIL, NUMBER, PASSWORD }

/**
 * The app's text field. [required] adds "(required)" to the label. [error] is shown in place of
 * [hint] and set as the field's accessibility error, which screen readers say themselves: "Error:
 * …" on reaching the field and "Invalid input: …" as it changes while typing, so there's no live
 * region on top. [tag] names it for SandFly's scripts.
 */
@Composable
fun KitField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    kind: FieldKind = FieldKind.TEXT,
    required: Boolean = false,
    error: String? = null,
    hint: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: (() -> Unit)? = null,
    maxLength: Int? = null,
    maxLines: Int = Int.MAX_VALUE,
    tag: String? = null,
    placeholder: String? = null,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    trailing: (@androidx.compose.runtime.Composable () -> Unit)? = null,
    textStyle: androidx.compose.ui.text.TextStyle? = null,
    enabled: Boolean = true,
    announceError: Boolean = false,
    dense: Boolean = false,
    disabledReason: String? = null,
) {
    // Greyed out, why takes the hint's place, read with the field.
    @Suppress("NAME_SHADOWING") val hint = if (!enabled && disabledReason != null) disabledReason else hint
    var shown by rememberSaveable { mutableStateOf(false) }
    val keyboard = when (kind) {
        FieldKind.TEXT -> KeyboardOptions(imeAction = imeAction)
        // Typed exactly, in any language: no corrections or capitals, as for a channel or a command.
        FieldKind.PLAIN -> KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None, imeAction = imeAction)
        FieldKind.IDENTIFIER -> KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii, imeAction = imeAction)
        FieldKind.HOST -> KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Uri, imeAction = imeAction)
        FieldKind.EMAIL -> KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Email, imeAction = imeAction)
        FieldKind.NUMBER -> KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction)
        FieldKind.PASSWORD -> KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = imeAction)
    }
    val secret = kind == FieldKind.PASSWORD
    val fullLabel = if (required) stringResource(R.string.kit_required, label) else label
    OutlinedTextField(
        value = value,
        // A one-line field keeps a pasted line break out: it would make a second line to the
        // server, such as a message or a command after a kick reason.
        onValueChange = { v ->
            val line = if (singleLine || secret) fail.terrible.dev.heidrun.oneLine(v) else v
            onValueChange(if (maxLength != null) takeWhole(line, maxLength) else line)
        },
        // Dense: a small label, for a field in a tight space such as the floating window.
        label = { Text(fullLabel, style = if (dense) MaterialTheme.typography.labelSmall else androidx.compose.material3.LocalTextStyle.current) },
        // An example of what to type, shown while empty; the label still names the field.
        placeholder = placeholder?.let { p -> { Text(p) } },
        // Only a picture: the label says what the field is for.
        leadingIcon = leadingIcon?.let { i -> { androidx.compose.material3.Icon(i, contentDescription = null) } },
        textStyle = textStyle ?: androidx.compose.material3.LocalTextStyle.current,
        enabled = enabled,
        singleLine = singleLine && !secret || secret,
        minLines = if (secret) 1 else minLines,
        maxLines = if (secret || singleLine) 1 else maxLines,
        isError = error != null,
        supportingText = when {
            // Read out as it appears when it follows a button press, as focus isn't on the field then.
            error != null -> ({ Text(error, modifier = if (announceError) Modifier.announced(error) else Modifier) })
            // The count, read as "12 of 32 characters".
            maxLength != null -> ({ SupportingTextWithCount(hint, value.length, maxLength) })
            hint != null -> ({ Text(hint) })
            else -> null
        },
        visualTransformation = if (secret) secretTransformation(shown, value) else VisualTransformation.None,
        trailingIcon = if (secret) ({ SecretToggle(shown) { shown = it } }) else trailing,
        keyboardOptions = keyboard,
        keyboardActions = if (onImeAction != null) KeyboardActions(onAny = { onImeAction() }) else KeyboardActions.Default,
        modifier = modifier.fillMaxWidth()
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .then(if (secret) Modifier.secretField(shown) else Modifier)
            .fieldError(error),
    )
}

/**
 * [text] cut to at most [max] units without splitting a character: an emoji, one with a skin tone
 * or one of several joined into one, goes whole or not at all.
 */
internal fun takeWhole(text: String, max: Int): String {
    if (text.length <= max) return text
    val chars = android.icu.text.BreakIterator.getCharacterInstance()
    chars.setText(text)
    // The last boundary at or before max.
    return text.substring(0, chars.preceding(max + 1).coerceAtLeast(0))
}

/**
 * Gives a text field its error, [message], when there is one: readers say it on reaching the
 * field and as it changes, instead of Material's general "Invalid input". For a field that
 * isn't a [KitField].
 */
fun Modifier.fieldError(message: String?): Modifier =
    if (message != null) this.semantics { error(message) } else this

/**
 * A whole number in [range], typed freely and saved when focus leaves the field or Done is
 * pressed: out of range, it's brought into range; blank or not a number, it goes back to [value].
 * Saving on leaving, not on each key, means a half-typed "1" on the way to "120" is never kept.
 */
@androidx.compose.runtime.Composable
fun KitNumberField(
    value: Int,
    range: IntRange,
    onCommit: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hint: String? = null,
    disabledReason: String? = null,
) {
    var text by androidx.compose.runtime.remember(value) { mutableStateOf(value.toString()) }
    var focused by androidx.compose.runtime.remember { mutableStateOf(false) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val currentValue by androidx.compose.runtime.rememberUpdatedState(value)
    val currentOnCommit by androidx.compose.runtime.rememberUpdatedState(onCommit)
    fun commit() {
        val n = text.toIntOrNull()?.coerceIn(range) ?: currentValue
        text = n.toString()
        if (n != currentValue) currentOnCommit(n)
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (focused) commit() } }
    KitField(
        value = text,
        onValueChange = { v -> text = v.filter { it.isDigit() }.take(range.last.toString().length) },
        label = label,
        modifier = modifier.onFocusChanged { f ->
            if (focused && !f.isFocused) commit()
            focused = f.isFocused
        },
        kind = FieldKind.NUMBER,
        hint = hint,
        imeAction = ImeAction.Done,
        onImeAction = { focusManager.clearFocus() },
        enabled = enabled,
        disabledReason = disabledReason,
    )
}

/**
 * A text field's supporting line with a character count at its end, as Material's counter, so
 * the limit is stated before it's reached. The count is read as "37 of 200 characters".
 */
@Composable
internal fun SupportingTextWithCount(help: String?, count: Int, max: Int) {
    val spoken = stringResource(R.string.char_count, count, max)
    Row(Modifier.fillMaxWidth()) {
        Text(help.orEmpty(), modifier = Modifier.weight(1f))
        Text(
            "$count/$max",
            modifier = Modifier
                .padding(start = 8.dp)
                .semantics { contentDescription = spoken },
        )
    }
}
