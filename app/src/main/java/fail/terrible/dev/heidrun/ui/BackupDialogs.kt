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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.data.BackupCrypto
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.SwitchRow

/**
 * Asks whether the backup should carry the passwords, and for the passphrase that guards them.
 * [again]: the passphrase was asked before the file was chosen, and lost as Heidrun was closed
 * meanwhile; it says so, with the passwords included to start with.
 */
@Composable
fun ExportBackupDialog(onExport: (passphrase: String?) -> Unit, onDismiss: () -> Unit, again: Boolean = false) {
    var include by remember { mutableStateOf(again) }
    var pass by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    val tooShort = pass.length < BackupCrypto.MIN_PASSPHRASE_LENGTH
    val mismatch = repeat != pass
    val shortText = stringResource(R.string.backup_passphrase_short, BackupCrypto.MIN_PASSPHRASE_LENGTH)
    val mismatchText = stringResource(R.string.backup_passphrase_mismatch)
    val passLabel = stringResource(R.string.backup_passphrase)
    val repeatLabel = stringResource(R.string.backup_passphrase_confirm)

    KitDialog(
        title = stringResource(R.string.backup_export_title),
        onDismiss = onDismiss,
        confirm = DialogAction(
            stringResource(R.string.backup_export_action),
            blockedBy = when {
                !include -> null
                // Named for its field, as the field shows the same words.
                tooShort -> stringResource(R.string.kit_field_problem, passLabel, shortText)
                mismatch -> stringResource(R.string.kit_field_problem, repeatLabel, mismatchText)
                else -> null
            },
        ) { onExport(if (include) pass else null) },
    ) {
        if (again) Text(stringResource(R.string.backup_passphrase_again))
        SwitchRow(
            label = stringResource(R.string.backup_include_passwords),
            checked = include,
            onCheckedChange = { include = it },
            description = stringResource(R.string.backup_include_passwords_desc),
        )
        if (include) {
            KitField(
                value = pass,
                onValueChange = { pass = it },
                label = passLabel,
                kind = FieldKind.PASSWORD,
                required = true,
                error = if ((tried || pass.isNotEmpty()) && tooShort) shortText else null,
                hint = shortText,
            )
            KitField(
                value = repeat,
                onValueChange = { repeat = it },
                label = repeatLabel,
                kind = FieldKind.PASSWORD,
                required = true,
                error = if ((tried || repeat.isNotEmpty()) && mismatch) mismatchText else null,
            )
        }
    }
}

/** Asks for the passphrase of a backup's passwords, or to restore without them. */
@Composable
fun RestorePassphraseDialog(
    wrong: Boolean,
    onRestore: (String) -> Unit,
    onRestoreWithout: () -> Unit,
    onDismiss: () -> Unit,
) {
    var pass by remember { mutableStateOf("") }
    val passLabel = stringResource(R.string.backup_passphrase)
    KitDialog(
        title = stringResource(R.string.restore_passphrase_title),
        onDismiss = onDismiss,
        confirm = DialogAction(
            stringResource(R.string.restore_with_passwords),
            blockedBy = if (pass.isEmpty()) stringResource(R.string.kit_needed, passLabel) else null,
        ) { onRestore(pass) },
        secondary = DialogAction(stringResource(R.string.restore_without_passwords), onClick = onRestoreWithout),
    ) {
        Text(stringResource(R.string.restore_passphrase_body))
        KitField(
            value = pass,
            onValueChange = { pass = it },
            label = passLabel,
            kind = FieldKind.PASSWORD,
            required = true,
            error = if (wrong) stringResource(R.string.restore_passphrase_wrong) else null,
        )
    }
}
