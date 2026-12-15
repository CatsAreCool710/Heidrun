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

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString

/**
 * For a box around a read-only dropdown field. Screen readers read it as a drop-down list
 * named [label] showing [value], instead of an edit box, say whether it's [expanded], and
 * double-tapping runs [onToggle]. Touch and D-pad still reach the field inside.
 */
fun Modifier.dropdownSemantics(label: String, value: String, expanded: Boolean, disabledReason: String? = null, onToggle: () -> Unit): Modifier =
    clearAndSetSemantics {
        contentDescription = label
        // Greyed out: read as disabled, with why after the value, and nothing to open.
        stateDescription = if (disabledReason != null) "$value, $disabledReason" else value
        role = Role.DropdownList
        if (disabledReason != null) { disabled(); return@clearAndSetSemantics }
        onClick { onToggle(); true }
        if (expanded) collapse { onToggle(); true } else expand { onToggle(); true }
    }

/**
 * As above, for a [value] that carries its own language, such as a language's own name, so a
 * screen reader reads it in a voice that can say it. The name and value go in as text, which
 * keeps that language; a description would lose it.
 */
fun Modifier.dropdownSemantics(label: String, value: AnnotatedString, expanded: Boolean, disabledReason: String? = null, onToggle: () -> Unit): Modifier =
    clearAndSetSemantics {
        text = buildAnnotatedString {
            append(label)
            append(", ")
            append(value)
            if (disabledReason != null) { append(", "); append(disabledReason) }
        }
        role = Role.DropdownList
        if (disabledReason != null) { disabled(); return@clearAndSetSemantics }
        onClick { onToggle(); true }
        if (expanded) collapse { onToggle(); true } else expand { onToggle(); true }
    }

/**
 * An entry in a drop-down list of choices. The current choice is read as selected and shows a
 * check, as the entries of Android's own single-choice lists do.
 */
@Composable
fun ChoiceMenuItem(
    text: @Composable () -> Unit,
    selected: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = text,
        onClick = onClick,
        trailingIcon = {
            if (selected) {
                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        },
        modifier = Modifier.semantics { this.selected = selected },
    )
}

/**
 * An entry in a menu that turns something on or off, such as wrapping lines. Its box is a picture
 * only: the entry is read as ticked or not, and choosing it turns it the other way.
 */
@Composable
fun CheckMenuItem(
    text: @Composable () -> Unit,
    checked: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = text,
        onClick = onClick,
        trailingIcon = { Checkbox(checked = checked, onCheckedChange = null) },
        modifier = Modifier.semantics { toggleableState = ToggleableState(checked) },
    )
}
