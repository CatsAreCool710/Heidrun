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

package com.boxlabs.hexdroid.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

// The app's rows for choices. Each row is one item for a screen reader, its label, description
// and state read together, the whole row a touch target, its role said, its focus shown; the
// switch, box or button in it only shows the state. A row that can't be changed now says why,
// with [disabledReason], rather than only being greyed.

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
) {
    Row(
        modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier).fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp))
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        RowText(label, description, disabledReason, enabled, Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.minimumInteractiveComponentSize())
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
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange),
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
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = c.value == selected, onClick = null, modifier = Modifier.minimumInteractiveComponentSize())
                RowText(c.label, c.description, null, true, Modifier.padding(start = 8.dp))
            }
        }
    }
}
