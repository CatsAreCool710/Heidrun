/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heydrun.KeyCombo
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.ui.kit.DialogAction
import fail.terrible.dev.heydrun.ui.kit.KitDialog
import fail.terrible.dev.heydrun.ui.kit.focusHighlight

/**
 * Waits for a key to be pressed for [actionLabel], with its modifiers, and offers it: Save sets it,
 * Reset goes back to the default, Turn off leaves the action without a key. Escape, alone,
 * cancels. A key another action uses is named, and saving takes it from that one.
 */
@Composable
internal fun KeyCaptureDialog(
    actionLabel: String,
    usedBy: (KeyCombo) -> String?,
    onSave: (KeyCombo) -> Unit,
    onReset: () -> Unit,
    onTurnOff: () -> Unit,
    onDismiss: () -> Unit,
) {
    var pressed by remember { mutableStateOf<KeyCombo?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val prompt = stringResource(R.string.key_press_for, actionLabel)
    val heard = pressed?.let { combo ->
        val other = usedBy(combo)
        if (other != null) stringResource(R.string.key_pressed_used, combo.describe(), other)
        else stringResource(R.string.key_pressed, combo.describe())
    }
    // Focus starts in the capture area, which takes every key pressed; Tab still moves on.
    KitDialog(
        title = stringResource(R.string.key_change_title),
        onDismiss = onDismiss,
        contentTakesFocus = true,
        actions = listOf(
            DialogAction(stringResource(R.string.key_reset), onClick = onReset),
            DialogAction(stringResource(R.string.key_turn_off), onClick = onTurnOff),
        ),
        confirm = DialogAction(
            stringResource(R.string.save),
            blockedBy = if (pressed == null) stringResource(R.string.key_waiting) else null,
        ) { pressed?.let(onSave) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .focusHighlight()
                .focusable()
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                    val plain = !ev.isCtrlPressed && !ev.isAltPressed && !ev.isShiftPressed && !ev.isMetaPressed
                    if (plain && ev.key == Key.Escape) { onDismiss(); return@onPreviewKeyEvent true }
                    // Plain Tab still moves on, so the buttons can be reached from the keyboard.
                    if (plain && ev.key == Key.Tab) return@onPreviewKeyEvent false
                    KeyCombo.of(ev.isCtrlPressed, ev.isAltPressed, ev.isShiftPressed, ev.isMetaPressed, ev.key.nativeKeyCode)
                        ?.let { pressed = it }
                    true
                }
        ) {
            Text(prompt)
            val heardText = heard ?: stringResource(R.string.key_waiting)
            Text(
                heardText,
                style = MaterialTheme.typography.titleMedium,
                // A live region is only read reliably with its text as contentDescription too (issue 225780131).
                modifier = Modifier.padding(top = 12.dp).semantics {
                    contentDescription = heardText
                    liveRegion = LiveRegionMode.Polite
                },
            )
        }
    }
}
