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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fail.terrible.dev.heydrun.IrcViewModel
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.RegPhase
import fail.terrible.dev.heydrun.accountRegFlags
import fail.terrible.dev.heydrun.clearRegState
import fail.terrible.dev.heydrun.registerAccount
import fail.terrible.dev.heydrun.saveSaslCredentialsAfterRegister
import fail.terrible.dev.heydrun.verifyAccount
import fail.terrible.dev.heydrun.ui.kit.CheckRow
import fail.terrible.dev.heydrun.ui.kit.DialogAction
import fail.terrible.dev.heydrun.ui.kit.FieldKind
import fail.terrible.dev.heydrun.ui.kit.KitDialog
import fail.terrible.dev.heydrun.ui.kit.KitField
import fail.terrible.dev.heydrun.ui.kit.announced
import fail.terrible.dev.heydrun.ui.kit.tvInitialFocus

/**
 * Guided draft/account-registration dialog, driven by NetConnState.regState. Shows an account field
 * only when custom names are allowed and marks email required when the server needs it. On success
 * the password can be saved for SASL.
 */
@Composable
fun RegistrationDialog(
    networkId: String,
    viewModel: IrcViewModel,
    onDismiss: () -> Unit,
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val reg = ui.connections[networkId]?.regState

    // Start each session from a clean slate so a prior attempt's SUCCESS/FAIL doesn't
    // pre-empt this one.
    LaunchedEffect(networkId) { viewModel.clearRegState(networkId) }

    val flags = remember(networkId) { viewModel.accountRegFlags(networkId) }
    val emailRequired = "email-required" in flags
    val customName = "custom-account-name" in flags

    var account by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var savePassword by remember { mutableStateOf(false) }

    val phase = reg?.phase ?: RegPhase.IDLE

    val passwordsMatch = password.isNotEmpty() && password == confirm
    val emailOk = !emailRequired || email.isNotBlank()
    val canRegister = passwordsMatch && emailOk

    val missing = when {
        !emailOk -> stringResource(R.string.register_email_missing)
        password.isEmpty() -> stringResource(R.string.kit_needed, stringResource(R.string.register_password))
        !passwordsMatch -> stringResource(R.string.register_password_mismatch)
        else -> null
    }
    val close = {
        viewModel.clearRegState(networkId)
        onDismiss()
    }
    // One button for each step: register, then verify if the server asks, then done.
    KitDialog(
        title = stringResource(R.string.register_title),
        onDismiss = close,
        // The verification code's field takes a TV's first focus.
        contentTakesFocus = phase == RegPhase.VERIFY_REQUIRED,
        dismissLabel = stringResource(if (phase == RegPhase.SUCCESS) R.string.close else R.string.cancel),
        confirm = when (phase) {
            RegPhase.SUCCESS -> DialogAction(stringResource(R.string.done)) {
                if (savePassword && password.isNotEmpty()) {
                    val acct = (reg?.account ?: account).trim()
                    viewModel.saveSaslCredentialsAfterRegister(networkId, acct, password.trim())
                }
                close()
            }
            RegPhase.VERIFY_REQUIRED -> DialogAction(
                stringResource(R.string.register_verify_action),
                blockedBy = if (code.isBlank()) stringResource(R.string.kit_needed, stringResource(R.string.register_code)) else null,
            ) { viewModel.verifyAccount(networkId, reg?.account ?: account, code.trim()) }
            else -> DialogAction(stringResource(R.string.register_action), blockedBy = missing) {
                viewModel.registerAccount(
                    networkId,
                    if (customName) account.trim() else "",
                    email.trim(),
                    password.trim(),
                )
            }
        },
    ) {
        Column(
            Modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (phase) {
                RegPhase.SUCCESS -> {
                    val yourAccount = stringResource(R.string.register_your_account)
                    val acctLabel = reg?.account ?: account.ifBlank { yourAccount }
                    val successText = stringResource(R.string.register_success, acctLabel)
                    Text(
                        successText,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.announced(successText),
                    )
                    reg?.message?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (password.isNotEmpty()) {
                        CheckRow(stringResource(R.string.register_save_password), savePassword, { savePassword = it })
                    }
                }

                RegPhase.VERIFY_REQUIRED -> {
                    val verifyText = reg?.message ?: stringResource(R.string.register_verify_prompt)
                    Text(
                        verifyText,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.announced(verifyText),
                    )
                    KitField(
                        value = code,
                        onValueChange = { code = it },
                        label = stringResource(R.string.register_code),
                        modifier = Modifier.tvInitialFocus(),
                        kind = FieldKind.PLAIN,
                        imeAction = ImeAction.Done,
                    )
                }

                else -> {
                    if (phase == RegPhase.FAILED) {
                        val failedText = reg?.message ?: stringResource(R.string.register_failed)
                        Text(
                            failedText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.announced(failedText),
                        )
                    }
                    Text(
                        stringResource(R.string.register_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (customName) {
                        KitField(
                            value = account,
                            onValueChange = { account = it },
                            label = stringResource(R.string.register_account_optional),
                            kind = FieldKind.PLAIN,
                            imeAction = ImeAction.Next,
                        )
                    }
                    KitField(
                        value = email,
                        onValueChange = { email = it },
                        label = stringResource(if (emailRequired) R.string.register_email_required else R.string.register_email_optional),
                        kind = FieldKind.EMAIL,
                        error = if (emailRequired && email.isBlank()) stringResource(R.string.register_email_missing) else null,
                        imeAction = ImeAction.Next,
                    )
                    KitField(
                        value = password,
                        onValueChange = { password = it },
                        label = stringResource(R.string.register_password),
                        kind = FieldKind.PASSWORD,
                        imeAction = ImeAction.Next,
                    )
                    var showConfirm by remember { mutableStateOf(false) }
                    KitField(
                        value = confirm,
                        onValueChange = { confirm = it },
                        label = stringResource(R.string.register_password_confirm),
                        kind = FieldKind.PASSWORD,
                        error = if (confirm.isNotEmpty() && confirm != password) stringResource(R.string.register_password_mismatch) else null,
                        imeAction = ImeAction.Done,
                    )
                }
            }
        }
    }
}
