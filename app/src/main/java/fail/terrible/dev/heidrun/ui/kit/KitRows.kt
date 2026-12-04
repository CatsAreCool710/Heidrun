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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import kotlinx.coroutines.delay

// The app's rows for choices. Each row is one item for a screen reader, its label, description
// and state read together, the whole row a touch target, its role said, its focus shown; the
// switch, box or button in it only shows the state. A row that can't be changed now says why,
// with [disabledReason], rather than only being greyed.

/** What [RowText] shows, as a screen reader reads it on the row. */
private fun rowSaid(label: String, description: String?, disabledReason: String?, enabled: Boolean): String =
    listOfNotNull(label, description, disabledReason.takeIf { !enabled }).joinToString(", ")

/** A label, maybe a description, and why it can't be changed now. */
@Composable
private fun RowText(label: String, description: String?, disabledReason: String?, enabled: Boolean, modifier: Modifier) {
    Column(modifier) {
        Text(label)
        val extra = listOfNotNull(description, disabledReason.takeIf { !enabled })
        for (t in extra) {
            Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A setting that's on or off, as Android's own settings rows are. */
@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    disabledReason: String? = null,
    tag: String? = null,
    compact: Boolean = false,
    reveals: Boolean = false,
    extra: (@Composable () -> Unit)? = null,
) {
    // A switch whose settings show below it only while it's on: off, it says more appear; changed,
    // it says they were shown or hidden, as they appear or go below where the screen reader is.
    if (reveals) {
        var changedTo by remember { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(changedTo) { if (changedTo != null) { delay(4000); changedTo = null } }
        val more = if (!checked) stringResource(R.string.settings_more_below) else null
        Column(Modifier.fillMaxWidth()) {
            SwitchRow(
                label, checked, { v -> changedTo = v; onCheckedChange(v) }, modifier,
                description = listOfNotNull(description, more).joinToString(" ").ifEmpty { null },
                enabled = enabled, disabledReason = disabledReason, tag = tag, extra = extra,
            )
            changedTo?.let { on ->
                val said = stringResource(if (on) R.string.settings_shown_below else R.string.settings_hidden_now)
                Text(said, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.announced(said))
            }
        }
        return
    }
    // Compact: smaller text and switch, for several side by side on a list row.
    val shape = RoundedCornerShape(if (compact) 8.dp else 16.dp)
    Row(
        modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier).fillMaxWidth()
            .then(if (compact) Modifier.clip(shape) else Modifier).focusHighlight(shape)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            // Its words on the row itself, unless [extra] shows more than the row knows of.
            .then(
                if (compact) Modifier.readsAs(label)
                else if (extra == null) Modifier.readsAs(rowSaid(label, description, disabledReason, enabled))
                else Modifier
            )
            .then(if (compact) Modifier.padding(start = 4.dp).heightIn(min = 36.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (compact) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
        } else {
            // [extra] below the label, such as badges and a status, read as part of the row.
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                RowText(label, description, disabledReason, enabled, Modifier)
                extra?.invoke()
            }
        }
        Switch(
            checked = checked, onCheckedChange = null, enabled = enabled,
            modifier = (if (compact) Modifier.graphicsLayer { scaleX = 0.8f; scaleY = 0.8f } else Modifier).minimumInteractiveComponentSize(),
        )
    }
}

/** A yes-or-no choice inside a form or dialog, such as "Don't ask again". */
@Composable
fun CheckRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    disabledReason: String? = null,
    tag: String? = null,
) {
    Row(
        modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier).fillMaxWidth().focusHighlight(RoundedCornerShape(8.dp))
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
            .readsAs(rowSaid(label, description, disabledReason, enabled)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.minimumInteractiveComponentSize())
        RowText(label, description, disabledReason, enabled, Modifier.padding(start = 8.dp))
    }
}

/** One choice of a [RadioGroup]. */
data class Choice<T>(val value: T, val label: String, val description: String? = null)

/** One of a few choices, all shown, as a group a screen reader counts ("1 of 3"). */
@Composable
fun <T> RadioGroup(choices: List<Choice<T>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.selectableGroup()) {
        for (c in choices) {
            Row(
                Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(8.dp))
                    .selectable(selected = c.value == selected, role = Role.RadioButton) { onSelect(c.value) }
                    .readsAs(rowSaid(c.label, c.description, null, true))
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = c.value == selected, onClick = null, modifier = Modifier.minimumInteractiveComponentSize())
                RowText(c.label, c.description, null, true, Modifier.padding(start = 8.dp))
            }
        }
    }
}

/**
 * One of several choices, picked from a drop-down: the field shows [current]'s label, or [shown],
 * and is read as a drop-down with its value, expanded or collapsed. A remote or keyboard opens it
 * too. Each item says whether it's the one chosen.
 */
@Composable
internal fun <T> ChoicePicker(
    label: String,
    choices: List<Pair<T, String>>,
    current: T,
    modifier: Modifier = Modifier,
    shown: String? = null,
    tvFirstFocus: Boolean = false,
    enabled: Boolean = true,
    disabledReason: String? = null,
    onPick: (T) -> Unit,
) = AnnotatedChoicePicker(
    label, choices.map { it.first to androidx.compose.ui.text.AnnotatedString(it.second) }, current, modifier, shown, null, tvFirstFocus,
    enabled = enabled, disabledReason = disabledReason, onPick = onPick,
)

/**
 * [ChoicePicker] whose labels carry spans, such as each language's name read in that language.
 * [spoken] is what a screen reader says for the field's value, when it differs from [shown]; [said]
 * is the same as plain text, read as the value of a field named [label], as without [shown].
 * Not [enabled], it's greyed out and says why, [disabledReason], under it and with its value.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun <T> AnnotatedChoicePicker(
    label: String,
    choices: List<Pair<T, androidx.compose.ui.text.AnnotatedString>>,
    current: T,
    modifier: Modifier = Modifier,
    shown: String? = null,
    spoken: androidx.compose.ui.text.AnnotatedString? = null,
    tvFirstFocus: Boolean = false,
    enabled: Boolean = true,
    disabledReason: String? = null,
    said: String? = null,
    onPick: (T) -> Unit,
) {
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (!enabled) expanded = false
    val currentLabel = choices.firstOrNull { it.first == current }?.second
    val currentText = shown ?: currentLabel?.text.orEmpty()
    val why = disabledReason.takeIf { !enabled }
    androidx.compose.material3.ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (enabled) expanded = !expanded }) {
        val semantics = if (spoken != null) Modifier.dropdownSemantics(label, spoken, expanded, why) { expanded = !expanded }
        else Modifier.dropdownSemantics(label, said ?: currentText, expanded, why) { expanded = !expanded }
        androidx.compose.foundation.layout.Box(modifier.then(semantics)) {
            androidx.compose.material3.OutlinedTextField(
                value = currentText,
                onValueChange = {},
                readOnly = true,
                enabled = enabled,
                label = { Text(label) },
                supportingText = why?.let { w -> { Text(w) } },
                // The arrow shows it opens a list; screen readers hear that from the drop-down role.
                trailingIcon = { androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (tvFirstFocus) Modifier.tvInitialFocus() else Modifier)
                    .focusHighlight(RoundedCornerShape(4.dp))
                    // The anchor opens its menu from a tap detector, so a remote or keyboard
                    // select toggles it here.
                    .dpadActivate { if (enabled) expanded = !expanded }
                    .menuAnchor(androidx.compose.material3.ExposedDropdownMenuAnchorType.PrimaryNotEditable)
            )
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for ((value, text) in choices) {
                ChoiceMenuItem(text = { Text(text) }, selected = current == value, onClick = { expanded = false; onPick(value) })
            }
        }
    }
}
