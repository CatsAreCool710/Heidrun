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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R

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
 * [contentTakesFocus], a field in the content asks for it instead. [confirm] may be null for a
 * dialog with only Cancel (or [dismissLabel]) and [actions], which go between Cancel and [confirm].
 */
@Composable
fun KitDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: DialogAction?,
    secondary: DialogAction? = null,
    dismissLabel: String = stringResource(R.string.cancel),
    icon: ImageVector? = null,
    scroll: Boolean = true,
    contentTakesFocus: Boolean = false,
    actions: List<DialogAction> = emptyList(),
    content: @Composable FormScope.() -> Unit,
) {
    // Between Cancel and the main button, in the order given.
    val middle = listOfNotNull(secondary) + actions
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
                blocked?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announced(it)) }
            }
        },
        confirmButton = { confirm?.let { c -> DialogButton(c, first = !contentTakesFocus && !c.destructive) { press(c) } } },
        dismissButton = {
            Row {
                TextButton(
                    onClick = onDismiss,
                    // On a TV, focus starts here when the main button is destructive, or there's none.
                    modifier = (if (!contentTakesFocus && (confirm == null || confirm.destructive)) Modifier.tvInitialFocus() else Modifier).focusHighlight(RoundedCornerShape(50)),
                ) { Text(dismissLabel) }
                middle.forEach { a -> DialogButton(a, first = false) { press(a) } }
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

/**
 * Asks how to do something, offering [choices] as full-width buttons, the first the usual one:
 * filled, and where a TV's focus starts. [content] says what's being asked about. While [busy],
 * the choices give way to a spinner and [busy] itself, read out as it appears, and the dialog
 * can't be closed until it's done.
 */
@Composable
fun ChoiceDialog(
    title: String,
    onDismiss: () -> Unit,
    choices: List<DialogAction>,
    busy: String? = null,
    dismissLabel: String = stringResource(R.string.cancel),
    content: @Composable () -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = { if (busy == null) onDismiss() },
        title = { Text(title, modifier = Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
                if (busy != null) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        androidx.compose.material3.CircularProgressIndicator(
                            Modifier.size(20.dp).clearAndSetSemantics {}, strokeWidth = 2.dp,
                        )
                        Text(busy, modifier = Modifier.announced(busy))
                    }
                } else {
                    choices.forEachIndexed { i, c ->
                        KitButton(
                            label = c.label,
                            onClick = c.onClick,
                            modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.tvInitialFocus() else Modifier),
                            style = if (i == 0) ButtonStyle.FILLED else ButtonStyle.OUTLINED,
                            destructive = c.destructive,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                // Waits for the work under way; the busy line above says what it is.
                enabled = busy == null,
                modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
            ) { Text(dismissLabel) }
        },
    )
}
