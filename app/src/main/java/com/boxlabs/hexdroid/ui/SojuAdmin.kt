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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.boxlabs.hexdroid.R
import com.boxlabs.hexdroid.sojuServerNoticeCommand
import com.boxlabs.hexdroid.sojuUserCreateCommand
import com.boxlabs.hexdroid.sojuUserDeleteCommand
import com.boxlabs.hexdroid.sojuUserEnableCommand

/**
 * soju's server tools, for its admins: its status, its users, adding, turning off and deleting
 * a user, and a notice to everyone. Each goes to BouncerServ through [send], whose answers, or
 * its error for someone who isn't an admin, come back to the server buffer.
 */
@Composable
internal fun SojuAdminButton(send: (List<String>) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    // Which form is open: "add", "toggle", "delete" or "notice".
    var form by rememberSaveable { mutableStateOf<String?>(null) }
    Box {
        OutlinedButton(onClick = { menu = true }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
            Text(stringResource(R.string.soju_admin))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.soju_admin_status)) }, onClick = { menu = false; send(listOf("server status")) })
            DropdownMenuItem(text = { Text(stringResource(R.string.soju_admin_users)) }, onClick = { menu = false; send(listOf("user status")) })
            DropdownMenuItem(text = { Text(stringResource(R.string.soju_admin_add)) }, onClick = { menu = false; form = "add" })
            DropdownMenuItem(text = { Text(stringResource(R.string.soju_admin_toggle)) }, onClick = { menu = false; form = "toggle" })
            DropdownMenuItem(text = { Text(stringResource(R.string.soju_admin_delete)) }, onClick = { menu = false; form = "delete" })
            DropdownMenuItem(text = { Text(stringResource(R.string.soju_admin_notice)) }, onClick = { menu = false; form = "notice" })
        }
    }
    val close = { form = null }
    when (form) {
        "add" -> {
            var user by rememberSaveable { mutableStateOf("") }
            var pass by remember { mutableStateOf("") }
            var admin by rememberSaveable { mutableStateOf(false) }
            SojuForm(
                title = stringResource(R.string.soju_admin_add_title),
                confirm = stringResource(R.string.soju_admin_add_confirm),
                enabled = user.isNotBlank() && pass.isNotEmpty(),
                onConfirm = { close(); send(listOf(sojuUserCreateCommand(user.trim(), pass, admin))) },
                onDismiss = close,
            ) {
                OutlinedTextField(user, { user = it }, label = { Text(stringResource(R.string.soju_admin_username)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    pass, { pass = it }, label = { Text(stringResource(R.string.bouncer_net_sasl_pass)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(8.dp))
                        .toggleable(value = admin, role = Role.Switch, onValueChange = { admin = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.soju_admin_make_admin), modifier = Modifier.weight(1f).padding(end = 12.dp))
                    Switch(checked = admin, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                }
            }
        }
        "toggle" -> {
            var user by rememberSaveable { mutableStateOf("") }
            SojuForm(
                title = stringResource(R.string.soju_admin_toggle_title),
                body = stringResource(R.string.soju_admin_toggle_body),
                confirm = stringResource(R.string.bouncer_net_turn_on),
                enabled = user.isNotBlank(),
                onConfirm = { close(); send(listOf(sojuUserEnableCommand(user.trim(), true))) },
                other = stringResource(R.string.bouncer_net_turn_off) to { close(); send(listOf(sojuUserEnableCommand(user.trim(), false))) },
                onDismiss = close,
            ) {
                OutlinedTextField(user, { user = it }, label = { Text(stringResource(R.string.soju_admin_username)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        }
        "delete" -> {
            var user by rememberSaveable { mutableStateOf("") }
            SojuForm(
                title = stringResource(R.string.soju_admin_delete_title),
                body = stringResource(R.string.soju_admin_delete_body),
                confirm = stringResource(R.string.delete),
                danger = true,
                enabled = user.isNotBlank(),
                onConfirm = { close(); send(listOf(sojuUserDeleteCommand(user.trim()))) },
                onDismiss = close,
            ) {
                OutlinedTextField(user, { user = it }, label = { Text(stringResource(R.string.soju_admin_username)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        }
        "notice" -> {
            var text by rememberSaveable { mutableStateOf("") }
            SojuForm(
                title = stringResource(R.string.soju_admin_notice_title),
                body = stringResource(R.string.soju_admin_notice_body),
                confirm = stringResource(R.string.soju_admin_notice_send),
                enabled = text.isNotBlank(),
                onConfirm = { close(); send(listOf(sojuServerNoticeCommand(text.trim()))) },
                onDismiss = close,
            ) {
                OutlinedTextField(text, { text = it }, label = { Text(stringResource(R.string.soju_admin_notice_field)) }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** A small BouncerServ form: [content], a confirm button, maybe [other], and Cancel. */
@Composable
private fun SojuForm(
    title: String,
    confirm: String,
    enabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    body: String? = null,
    danger: Boolean = false,
    other: Pair<String, () -> Unit>? = null,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                body?.let { Text(it) }
                content()
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = enabled, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                Text(confirm, color = if (danger && enabled) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified)
            }
        },
        dismissButton = {
            Row {
                other?.let { (label, act) ->
                    TextButton(onClick = act, enabled = enabled, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) { Text(label) }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.cancel))
                }
            }
        },
    )
}
