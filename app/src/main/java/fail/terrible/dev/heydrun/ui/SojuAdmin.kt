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

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.sojuServerNoticeCommand
import fail.terrible.dev.heydrun.sojuUserCreateCommand
import fail.terrible.dev.heydrun.sojuUserDeleteCommand
import fail.terrible.dev.heydrun.sojuUserEnableCommand
import fail.terrible.dev.heydrun.ui.kit.CheckRow
import fail.terrible.dev.heydrun.ui.kit.DialogAction
import fail.terrible.dev.heydrun.ui.kit.FieldKind
import fail.terrible.dev.heydrun.ui.kit.KitDialog
import fail.terrible.dev.heydrun.ui.kit.KitField
import fail.terrible.dev.heydrun.ui.kit.MenuButton

/**
 * soju's server tools, for its admins: its status, its users, adding, turning off and deleting
 * a user, and a notice to everyone. Each goes to BouncerServ through [send], whose answers, or
 * its error for someone who isn't an admin, are shown as feedback and in the server buffer.
 */
@Composable
internal fun SojuAdminButton(send: (List<String>) -> Unit) {
    // Which form is open: "add", "toggle", "delete" or "notice".
    var form by rememberSaveable { mutableStateOf<String?>(null) }
    MenuButton(stringResource(R.string.soju_admin), tag = "soju_admin") { close ->
        DropdownMenuItem(text = { Text(stringResource(R.string.soju_admin_status)) }, onClick = { close(); send(listOf("server status")) })
        DropdownMenuItem(text = { Text(stringResource(R.string.soju_admin_users)) }, onClick = { close(); send(listOf("user status")) })
        DropdownMenuItem(text = { Text(stringResource(R.string.soju_admin_add)) }, onClick = { close(); form = "add" })
        DropdownMenuItem(text = { Text(stringResource(R.string.soju_admin_toggle)) }, onClick = { close(); form = "toggle" })
        DropdownMenuItem(text = { Text(stringResource(R.string.soju_admin_delete)) }, onClick = { close(); form = "delete" })
        DropdownMenuItem(text = { Text(stringResource(R.string.soju_admin_notice)) }, onClick = { close(); form = "notice" })
    }
    val close = { form = null }
    val userLabel = stringResource(R.string.soju_admin_username)
    when (form) {
        "add" -> {
            var user by rememberSaveable { mutableStateOf("") }
            var pass by remember { mutableStateOf("") }
            var admin by rememberSaveable { mutableStateOf(false) }
            val passLabel = stringResource(R.string.bouncer_net_sasl_pass)
            val missing = when {
                user.isBlank() -> stringResource(R.string.kit_needed, userLabel)
                pass.isEmpty() -> stringResource(R.string.kit_needed, passLabel)
                else -> null
            }
            KitDialog(
                title = stringResource(R.string.soju_admin_add_title),
                onDismiss = close,
                confirm = DialogAction(stringResource(R.string.soju_admin_add_confirm), blockedBy = missing) {
                    close(); send(listOf(sojuUserCreateCommand(user.trim(), pass, admin)))
                },
            ) {
                KitField(user, { user = it }, userLabel, kind = FieldKind.IDENTIFIER, required = true,
                    error = if (tried && user.isBlank()) stringResource(R.string.kit_needed, userLabel) else null)
                KitField(pass, { pass = it }, passLabel, kind = FieldKind.PASSWORD, required = true,
                    error = if (tried && pass.isEmpty()) stringResource(R.string.kit_needed, passLabel) else null)
                CheckRow(stringResource(R.string.soju_admin_make_admin), admin, { admin = it })
            }
        }
        "toggle" -> {
            var user by rememberSaveable { mutableStateOf("") }
            val missing = if (user.isBlank()) stringResource(R.string.kit_needed, userLabel) else null
            KitDialog(
                title = stringResource(R.string.soju_admin_toggle_title),
                onDismiss = close,
                // On and off side by side, after Cancel.
                secondary = DialogAction(stringResource(R.string.bouncer_net_turn_off), blockedBy = missing) {
                    close(); send(listOf(sojuUserEnableCommand(user.trim(), false)))
                },
                confirm = DialogAction(stringResource(R.string.bouncer_net_turn_on), blockedBy = missing) {
                    close(); send(listOf(sojuUserEnableCommand(user.trim(), true)))
                },
            ) {
                Text(stringResource(R.string.soju_admin_toggle_body))
                KitField(user, { user = it }, userLabel, kind = FieldKind.IDENTIFIER, required = true,
                    error = if (tried && user.isBlank()) missing else null)
            }
        }
        "delete" -> {
            var user by rememberSaveable { mutableStateOf("") }
            val missing = if (user.isBlank()) stringResource(R.string.kit_needed, userLabel) else null
            KitDialog(
                title = stringResource(R.string.soju_admin_delete_title),
                onDismiss = close,
                confirm = DialogAction(stringResource(R.string.delete), destructive = true, blockedBy = missing) {
                    close(); send(listOf(sojuUserDeleteCommand(user.trim())))
                },
            ) {
                Text(stringResource(R.string.soju_admin_delete_body))
                KitField(user, { user = it }, userLabel, kind = FieldKind.IDENTIFIER, required = true,
                    error = if (tried && user.isBlank()) missing else null)
            }
        }
        "notice" -> {
            var text by rememberSaveable { mutableStateOf("") }
            val noticeLabel = stringResource(R.string.soju_admin_notice_field)
            val missing = if (text.isBlank()) stringResource(R.string.kit_needed, noticeLabel) else null
            KitDialog(
                title = stringResource(R.string.soju_admin_notice_title),
                onDismiss = close,
                confirm = DialogAction(stringResource(R.string.soju_admin_notice_send), blockedBy = missing) {
                    close(); send(listOf(sojuServerNoticeCommand(text.trim())))
                },
            ) {
                Text(stringResource(R.string.soju_admin_notice_body))
                KitField(text, { text = it }, noticeLabel, required = true, singleLine = false, minLines = 2,
                    error = if (tried && text.isBlank()) missing else null)
            }
        }
    }
}
