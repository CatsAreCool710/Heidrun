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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import com.boxlabs.hexdroid.R

/** A section's title, which screen readers can jump between by heading. */
@Composable
fun Heading(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleSmall) {
    Text(text, style = style, fontWeight = FontWeight.Bold, modifier = modifier.semantics { heading() })
}

/**
 * A button that opens a menu: read as a drop-down, collapsed or expanded, so it's clear a list
 * follows. [content] is the menu's items; each closes the menu through the given function.
 */
@Composable
fun MenuButton(label: String, modifier: Modifier = Modifier, content: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val state = stringResource(if (open) R.string.kit_menu_open else R.string.kit_menu_closed)
    Box {
        OutlinedButton(
            onClick = { open = true },
            modifier = modifier.focusHighlight(RoundedCornerShape(50)).semantics { role = Role.DropdownList; stateDescription = state },
        ) { Text(label) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) { content { open = false } }
    }
}

/** The ⋮ button for a thing's actions, named for the thing, read as a menu. */
@Composable
fun ActionsMenuButton(description: String, content: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val state = stringResource(if (open) R.string.kit_menu_open else R.string.kit_menu_closed)
    Box {
        IconButton(
            onClick = { open = true },
            modifier = Modifier.focusHighlight().semantics { role = Role.DropdownList; stateDescription = state },
        ) { Icon(Icons.Default.MoreVert, contentDescription = description) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) { content { open = false } }
    }
}

/**
 * Keeps a screen reader's place when the control just used goes away, such as an Import button
 * that turns into "Imported": put [target] on the neighbour that should take focus, and call
 * [request] from the action. Focus moves there once the screen has redrawn.
 */
class Refocus internal constructor(private val requester: FocusRequester, private val bump: () -> Unit) {
    val target: Modifier get() = Modifier.focusRequester(requester)
    fun request() = bump()
}

@Composable
fun rememberRefocus(): Refocus {
    val requester = remember { FocusRequester() }
    var asks by remember { mutableIntStateOf(0) }
    LaunchedEffect(asks) { if (asks > 0) runCatching { requester.requestFocus() } }
    return remember { Refocus(requester) { asks++ } }
}
