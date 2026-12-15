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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heidrun.R

/**
 * A title, which screen readers can jump between by heading: a section's, a screen's in its top
 * bar, or a sheet's. Bold unless [fontWeight] says otherwise.
 */
@Composable
fun Heading(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleSmall,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    fontWeight: FontWeight? = FontWeight.Bold,
    maxLines: Int = Int.MAX_VALUE,
    overflow: androidx.compose.ui.text.style.TextOverflow = androidx.compose.ui.text.style.TextOverflow.Clip,
) {
    Text(text, style = style, color = color, fontWeight = fontWeight, maxLines = maxLines, overflow = overflow, modifier = modifier.semantics { heading() })
}

/**
 * A button that opens a menu: read as a drop-down that can be expanded, which screen readers say
 * as "collapsed" or "expanded" from its expand and collapse actions, so it's clear a list follows.
 * [content] is the menu's items; each closes the menu through the given function.
 */
@Composable
fun MenuButton(
    label: String,
    modifier: Modifier = Modifier,
    tag: String? = null,
    style: ButtonStyle = ButtonStyle.OUTLINED,
    description: String? = null,
    content: @Composable (close: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        KitButton(
            label = label,
            onClick = { open = true },
            modifier = modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier)
                .opensMenu(open) { open = it },
            style = style,
            description = description,
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) { content { open = false } }
    }
}

/** The ⋮ button for a thing's actions, named for the thing, read as a menu. */
@Composable
fun ActionsMenuButton(description: String, content: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { open = true },
            modifier = Modifier.focusHighlight().opensMenu(open) { open = it },
        ) { Icon(Icons.Default.MoreVert, contentDescription = description) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) { content { open = false } }
    }
}

/**
 * A button that opens a menu, read as a drop-down that is expanded or collapsed as [open] says,
 * for a menu [MenuButton] and [ActionsMenuButton] can't be, such as one in the chat's top bar.
 * Put it before the button's own click, and close the menu through [set].
 */
fun Modifier.opensMenu(open: Boolean, set: (Boolean) -> Unit): Modifier = semantics {
    role = Role.DropdownList
    if (open) collapse { set(false); true } else expand { set(true); true }
}




