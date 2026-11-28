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
import com.boxlabs.hexdroid.R
import com.boxlabs.hexdroid.isSojuDuration
import com.boxlabs.hexdroid.sojuChannelUpdateCommand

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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.soju_chan_title, channel)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.soju_chan_body))
                ChoicePicker(stringResource(R.string.soju_chan_relay), filters, relay) { relay = it }
                ChoicePicker(stringResource(R.string.soju_chan_reattach), filters, reattach) { reattach = it }
                ChoicePicker(stringResource(R.string.soju_chan_detach_on), filters, detachOn) { detachOn = it }
                val badText = stringResource(R.string.soju_chan_detach_after_bad)
                OutlinedTextField(
                    value = after,
                    onValueChange = { after = it.take(16) },
                    label = { Text(stringResource(R.string.soju_chan_detach_after)) },
                    singleLine = true,
                    isError = afterBad,
                    supportingText = {
                        if (afterBad) Text(badText, modifier = Modifier.announcedError(badText))
                        else Text(stringResource(R.string.soju_chan_detach_after_hint))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { command?.let(onApply) },
                enabled = command != null && !afterBad,
                modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
            ) { Text(stringResource(R.string.soju_chan_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
