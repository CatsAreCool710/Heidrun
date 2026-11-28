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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.boxlabs.hexdroid.R

/**
 * A button of a [KitDialog]. [destructive] marks one that deletes or turns something off. With
 * [blockedBy], what's missing or wrong, pressing it says so instead of acting, and the dialog's
 * fields show their errors ([FormScope.tried]); a button is never only greyed out.
 */
data class DialogAction(
    val label: String,
    val destructive: Boolean = false,
    val blockedBy: String? = null,
    val onClick: () -> Unit,
)

/** What a [KitDialog]'s content can read: whether its confirm button has been pressed yet. */
class FormScope internal constructor(val tried: Boolean)

/**
 * The app's dialog. Its buttons are always in one order: Cancel, then [secondary], then
 * [confirm], so the main action is last for a screen reader and on the right on screen, and
 * Cancel never sits between two choices that go together. Long content scrolls, unless
 * [scroll] is false for content that is itself a list. On a TV, focus starts on [confirm], or on
 * Cancel when [confirm] is destructive, so a press of OK can't delete by accident; with
 * [contentTakesFocus], a field in the content asks for it instead.
 */
@Composable
fun KitDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: DialogAction,
    secondary: DialogAction? = null,
    dismissLabel: String = stringResource(R.string.cancel),
    icon: ImageVector? = null,
    scroll: Boolean = true,
    contentTakesFocus: Boolean = false,
    content: @Composable FormScope.() -> Unit,
) {
    var tried by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf<String?>(null) }
    fun press(a: DialogAction) {
        tried = true
        blocked = a.blockedBy
        if (a.blockedBy == null) a.onClick()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        // Only a picture: the title says what it's about.
        icon = icon?.let { { Icon(it, contentDescription = null) } },
        // A heading, so heading navigation finds what the dialog is about first.
        title = { Text(title, modifier = Modifier.semantics { heading() }) },
        text = {
            Column(
                if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FormScope(tried).content()
                // Said as it appears, once the button was pressed with something missing.
                blocked?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announcedError(it)) }
            }
        },
        confirmButton = { DialogButton(confirm, first = !contentTakesFocus && !confirm.destructive) { press(confirm) } },
        dismissButton = {
            Row {
                TextButton(
                    onClick = onDismiss,
                    modifier = (if (!contentTakesFocus && confirm.destructive) Modifier.tvInitialFocus() else Modifier).focusHighlight(RoundedCornerShape(50)),
                ) { Text(dismissLabel) }
                secondary?.let { s -> DialogButton(s, first = false) { press(s) } }
            }
        },
    )
}

@Composable
private fun DialogButton(a: DialogAction, first: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = (if (first) Modifier.tvInitialFocus() else Modifier).focusHighlight(RoundedCornerShape(50))) {
        Text(a.label, color = if (a.destructive) MaterialTheme.colorScheme.error else Color.Unspecified)
    }
}

/**
 * Asks before something that's hard to undo: [body] says what will happen and to what, and
 * [confirmLabel] says the act itself, such as "Turn off" or "Delete".
 */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
    icon: ImageVector? = null,
) {
    KitDialog(
        title = title,
        onDismiss = onDismiss,
        confirm = DialogAction(confirmLabel, destructive = destructive, onClick = onConfirm),
        icon = icon,
    ) {
        Text(body)
    }
}

/**
 * A dialog that only shows something, with one button, [closeLabel], that closes it. Long
 * content scrolls, unless [scroll] is false for content that is itself a list. On a TV, focus
 * starts on [closeLabel], or with [contentTakesFocus], on a field in the content.
 */
@Composable
fun InfoDialog(
    title: String,
    onDismiss: () -> Unit,
    closeLabel: String = stringResource(R.string.close),
    scroll: Boolean = true,
    contentTakesFocus: Boolean = false,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, modifier = Modifier.semantics { heading() }) },
        text = {
            Column(
                if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { content() }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = (if (contentTakesFocus) Modifier else Modifier.tvInitialFocus()).focusHighlight(RoundedCornerShape(50)),
            ) { Text(closeLabel) }
        },
    )
}
