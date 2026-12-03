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

package fail.terrible.dev.heidrun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.isSojuDuration
import fail.terrible.dev.heidrun.sojuChannelUpdateCommand
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField

/**
 * What soju does with [channel] while it's detached: which messages still show, what brings it
 * back, and when it detaches. soju doesn't say what's set, so each starts at Leave as it is and
 * only those changed are sent.
 */
@Composable
fun SojuChannelDialog(channel: String, onApply: (command: String) -> Unit, onDismiss: () -> Unit) {
    // null is Leave as it is.
    var relay by rememberSaveable { mutableStateOf<String?>(null) }
    var reattach by rememberSaveable { mutableStateOf<String?>(null) }
    var detachOn by rememberSaveable { mutableStateOf<String?>(null) }
    var after by rememberSaveable { mutableStateOf("") }
    val afterBad = after.isNotBlank() && !isSojuDuration(after.trim())
    val filters = listOf(
        null to stringResource(R.string.soju_filter_leave),
        "default" to stringResource(R.string.soju_filter_default),
        "message" to stringResource(R.string.soju_filter_message),
        "highlight" to stringResource(R.string.soju_filter_highlight),
        "none" to stringResource(R.string.soju_filter_none),
    )
    val command = sojuChannelUpdateCommand(channel, relay, reattach, detachOn, after.trim().takeIf { it.isNotEmpty() && !afterBad })
    val badText = stringResource(R.string.soju_chan_detach_after_bad)
    KitDialog(
        title = stringResource(R.string.soju_chan_title, channel),
        onDismiss = onDismiss,
        // With nothing changed there's nothing to send, which pressing Apply says.
        confirm = DialogAction(
            stringResource(R.string.soju_chan_apply),
            blockedBy = if (afterBad) badText else if (command == null) stringResource(R.string.soju_chan_nothing) else null,
        ) { command?.let(onApply) },
    ) {
        Text(stringResource(R.string.soju_chan_body))
        ChoicePicker(stringResource(R.string.soju_chan_relay), filters, relay) { relay = it }
        ChoicePicker(stringResource(R.string.soju_chan_reattach), filters, reattach) { reattach = it }
        ChoicePicker(stringResource(R.string.soju_chan_detach_on), filters, detachOn) { detachOn = it }
        KitField(after, { after = it.take(16) }, stringResource(R.string.soju_chan_detach_after), kind = FieldKind.IDENTIFIER,
            error = if (afterBad) badText else null, hint = stringResource(R.string.soju_chan_detach_after_hint))
    }
}
