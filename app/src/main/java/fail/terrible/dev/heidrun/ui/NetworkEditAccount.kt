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


@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fail.terrible.dev.heidrun.ui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.ClientCertFormat
import fail.terrible.dev.heidrun.SaslMechanism
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.data.NetworkProfile
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heidrun.R
import androidx.activity.compose.ManagedActivityResultLauncher
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.ConfirmDialog
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback
import fail.terrible.dev.heidrun.ui.kit.SwitchRow
import fail.terrible.dev.heidrun.ui.kit.announced
import fail.terrible.dev.heidrun.ui.kit.copyText
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

// The network editor's sections about who the user is: identity, SASL login and client certificate.

/** The network editor's section titled by [R.string.network_section_identity]. */
@Composable
internal fun ColumnScope.IdentitySection(
    f: NetworkEditForm,
    visible: Boolean,
    state: UiState,
    /** Makes the network a new Off-the-Record key; null for one not saved yet. */
    onNewOtrKey: (() -> Unit)? = null,
) {
    var name by f::name
    val isBouncer by f::isBouncer
    var nick by f::nick
    var altNick by f::altNick
    var username by f::username
    var realname by f::realname
    var nickServPassword by f::nickServPassword
    var identifyAgain by f::identifyAgain
    var nickServName by f::nickServName
    var nickServHost by f::nickServHost

    CardSection(stringResource(R.string.network_section_identity), visible = visible) {
        KitField(
            value = nick,
            onValueChange = { nick = it },
            label = stringResource(R.string.network_nickname_label),
            kind = FieldKind.PLAIN,
            imeAction = ImeAction.Next,
        )
        KitField(
            value = altNick,
            onValueChange = { altNick = it },
            label = stringResource(R.string.network_alt_nick_label),
            kind = FieldKind.PLAIN,
            imeAction = ImeAction.Next,
        )
        // Username (ident) is the IRC USER command's third field. for direct IRCd
        // connections this is the local "ident" name. For bouncer profiles the
        // bouncer-account login serves a completely different role (auth identity,
        // not local-user-name) so we move that input into the Bouncer section
        // below to avoid two fields fighting for the same conceptual slot. When
        // [isBouncer] is on the field is hidden here and the Bouncer section
        // exposes the same underlying state via a clearly-labeled "Username" field.
        AnimatedVisibility(visible = !isBouncer) {
            KitField(
                value = username,
                onValueChange = { username = it },
                label = stringResource(R.string.network_username_label),
                kind = FieldKind.PLAIN,
                imeAction = ImeAction.Next,
            )
        }
        KitField(
            value = realname,
            onValueChange = { realname = it },
            label = stringResource(R.string.network_realname_label),
            imeAction = ImeAction.Next,
        )
        // The NickServ login, sent as IDENTIFY on connecting; with SASL on, SASL logs in instead.
        KitField(
            value = nickServPassword,
            onValueChange = { nickServPassword = it },
            label = stringResource(R.string.network_nickserv_password_label),
            kind = FieldKind.PASSWORD,
            hint = stringResource(if (f.saslEnabled) R.string.network_nickserv_password_sasl else R.string.network_nickserv_password_hint),
            imeAction = ImeAction.Next,
        )
        // NickServ asking again, and which NickServ: only with a login to answer it with.
        if (nickServPassword.isNotBlank() || f.serviceAuthCommand.isNotBlank()) {
            SwitchRow(
                label = stringResource(R.string.setting_identify_again),
                checked = identifyAgain ?: !f.isBouncer,
                onCheckedChange = { identifyAgain = it },
                description = stringResource(R.string.setting_identify_again_desc) + " " +
                    stringResource(R.string.network_identify_again_bouncer),
            )
            KitField(
                value = nickServHost,
                onValueChange = { nickServHost = it },
                label = stringResource(R.string.network_nickserv_host_label),
                hint = stringResource(R.string.network_nickserv_host_hint),
                imeAction = ImeAction.Next,
            )
        }
        KitField(
            value = nickServName,
            onValueChange = { nickServName = it },
            label = stringResource(R.string.network_nickserv_name_label),
            hint = stringResource(R.string.network_nickserv_name_hint),
            imeAction = ImeAction.Next,
        )
        // Who you are in Off-the-Record on this network: a key that no other network shares.
        if (onNewOtrKey != null) {
            var asking by rememberSaveable { mutableStateOf(false) }
            KitButton(
                label = stringResource(R.string.network_otr_new_key),
                onClick = { asking = true },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.network_otr_new_key_desc), style = MaterialTheme.typography.bodySmall)
            if (asking) {
                ConfirmDialog(
                    title = stringResource(R.string.network_otr_new_key_title),
                    body = stringResource(R.string.network_otr_new_key_body),
                    confirmLabel = stringResource(R.string.network_otr_new_key_confirm),
                    onConfirm = { asking = false; onNewOtrKey() },
                    onDismiss = { asking = false },
                )
            }
        }
    }
}

/** The network editor's section titled by [R.string.network_section_sasl]. */
@Composable
internal fun ColumnScope.SaslSection(
    f: NetworkEditForm,
    visible: Boolean,
    n0: NetworkProfile,
) {
    val isBouncer by f::isBouncer
    var saslEnabled by f::saslEnabled
    var saslMechanism by f::saslMechanism
    var saslAuthcid by f::saslAuthcid
    var saslPassword by f::saslPassword
    var saslDisconnectOnFail by f::saslDisconnectOnFail
        val mechLabels = mapOf(
            SaslMechanism.PLAIN to "PLAIN",
            SaslMechanism.EXTERNAL to stringResource(R.string.netedit_sasl_external),
            SaslMechanism.SCRAM_SHA_256 to "SCRAM-SHA-256",
            SaslMechanism.SCRAM_SHA_512 to "SCRAM-SHA-512",
            SaslMechanism.ECDSA_NIST256P_CHALLENGE to stringResource(R.string.netedit_sasl_ecdsa),
        )

    CardSection(stringResource(R.string.network_section_sasl), visible = visible) {
        SwitchRow(
            label = stringResource(R.string.network_enable_sasl),
            checked = saslEnabled,
            onCheckedChange = { saslEnabled = it },
        )
        // Nudge bouncer users towards SASL, it's the structured auth path that
        // works regardless of which bouncer the user has, whereas PASS requires
        // them to know the exact `user[/network][@cid]:password` format their
        // bouncer expects. Only shown for bouncer profiles with SASL off, since
        // that's the configuration most likely to fail in confusing ways.
        if (isBouncer && !saslEnabled) {
            Text(
                stringResource(R.string.network_sasl_recommended_for_bouncers),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(visible = saslEnabled) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ChoicePicker(
                    label = stringResource(R.string.network_sasl_mechanism_label),
                    choices = SaslMechanism.entries.map { it to (mechLabels[it] ?: it.name) },
                    current = saslMechanism,
                ) { saslMechanism = it }

                if (saslMechanism == SaslMechanism.ECDSA_NIST256P_CHALLENGE) {
                    KitField(
                        value = saslAuthcid,
                        onValueChange = { saslAuthcid = it },
                        label = stringResource(R.string.network_sasl_username_label),
                        kind = FieldKind.PLAIN,
                        imeAction = ImeAction.Done,
                    )
                    EcdsaKeyPanel(n0.id)
                } else if (saslMechanism != SaslMechanism.EXTERNAL) {
                    KitField(
                        value = saslAuthcid,
                        onValueChange = { saslAuthcid = it },
                        label = stringResource(R.string.network_sasl_username_label),
                        kind = FieldKind.PLAIN,
                        imeAction = ImeAction.Next,
                    )
                    KitField(
                        value = saslPassword,
                        onValueChange = { saslPassword = it },
                        label = stringResource(R.string.network_sasl_password_label),
                        kind = FieldKind.PASSWORD,
                        imeAction = ImeAction.Done,
                    )
                } else {
                    Text(
                        stringResource(R.string.network_sasl_external_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                // A bouncer drops the connection itself, so there's nothing to choose.
                if (!isBouncer) {
                    SwitchRow(
                        label = stringResource(R.string.network_sasl_disconnect_on_fail),
                        checked = saslDisconnectOnFail,
                        onCheckedChange = { saslDisconnectOnFail = it },
                        description = stringResource(R.string.network_sasl_disconnect_on_fail_desc),
                    )
                }
            }
        }
    }
}

/** The network editor's section titled by [R.string.network_section_tls_cert]. */
@Composable
internal fun ColumnScope.TlsCertSection(
    f: NetworkEditForm,
    visible: Boolean,
    state: UiState,
    onCertFingerprint: suspend (networkId: String) -> String?,
    onAddCertToServices: (networkId: String, fingerprint: String, service: String) -> Boolean,
    accountServiceFor: (networkId: String) -> String,
    n0: NetworkProfile,
    pickPem: ManagedActivityResultLauncher<Array<String>, Uri?>,
    pickCrt: ManagedActivityResultLauncher<Array<String>, Uri?>,
    pickKey: ManagedActivityResultLauncher<Array<String>, Uri?>,
) {
    var name by f::name
    var tls by f::tls
    var tlsClientCertId by f::tlsClientCertId
    var tlsClientCertLabel by f::tlsClientCertLabel
    var autoClientCert by f::autoClientCert
    var certFormat by f::certFormat
    var pendingPemUri by f::pendingPemUri
    var pendingPemLabel by f::pendingPemLabel
    var pendingCertUri by f::pendingCertUri
    var pendingCertLabel by f::pendingCertLabel
    var pendingKeyUri by f::pendingKeyUri
    var pendingKeyLabel by f::pendingKeyLabel
    var pendingKeyPassword by f::pendingKeyPassword
    var removeClientCert by f::removeClientCert
    var clientCertUiError by f::clientCertUiError
    val ctx = LocalContext.current
    val res = LocalResources.current
    val feedback = LocalFeedback.current

    AnimatedVisibility(visible = tls && visible) {
        CardSection(stringResource(R.string.network_section_tls_cert)) {
            val activeLabel = when {
                pendingPemLabel != null -> pendingPemLabel
                pendingCertLabel != null -> pendingCertLabel
                tlsClientCertLabel.isNotBlank() -> tlsClientCertLabel
                else -> null
            }

            // The network's own certificate, used when none is imported.
            if (activeLabel == null) {
                SwitchRow(
                    label = stringResource(R.string.netcert_title),
                    checked = autoClientCert,
                    onCheckedChange = { autoClientCert = it },
                    description = stringResource(R.string.netcert_desc),
                )
                if (autoClientCert) {
                    // Only a saved network gets a key now; a new one gets it on first connect.
                    val saved = state.networks.any { it.id == n0.id }
                    var certFp by remember(n0.id) { mutableStateOf<String?>(null) }
                    LaunchedEffect(n0.id, saved) { if (saved) certFp = onCertFingerprint(n0.id) }
                    val fp = certFp
                    if (fp == null) {
                        Text(stringResource(R.string.netcert_pending), style = MaterialTheme.typography.bodySmall)
                    } else {
                        // Selectable, so it can be long-pressed and copied.
                        SelectionContainer {
                            Text(
                                stringResource(R.string.netcert_fingerprint, fp),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                        // Atheme/Anope use NickServ CERT ADD; X3/srvx use AuthServ ADDCERTFP.
                        var service by remember(n0.id) { mutableStateOf(accountServiceFor(n0.id)) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf("NickServ", "AuthServ").forEach { name ->
                                FilterChip(
                                    selected = service == name,
                                    onClick = { service = name },
                                    label = { Text(name) },
                                    modifier = Modifier.focusHighlight(RoundedCornerShape(8.dp)),
                                )
                            }
                        }
                        KitButton(label = stringResource(R.string.netcert_add_nickserv, service), onClick = {
                                val sent = onAddCertToServices(n0.id, fp, service)
                                feedback(if (sent) res.getString(R.string.netcert_add_sent, service)
                                    else res.getString(R.string.netcert_not_connected))
                            })
                    }
                }
            }

            if (activeLabel != null) {
                Text(stringResource(R.string.network_cert_selected, activeLabel), style = MaterialTheme.typography.bodySmall)
            } else {
                Text(stringResource(R.string.network_cert_none), style = MaterialTheme.typography.bodySmall)
            }

            if (clientCertUiError != null) {
                Text(clientCertUiError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.announced(clientCertUiError!!))
            }

            ChoicePicker(
                label = stringResource(R.string.network_cert_format_label),
                choices = listOf(
                    ClientCertFormat.PEM_BUNDLE to stringResource(R.string.network_cert_format_pem),
                    ClientCertFormat.CERT_AND_KEY to stringResource(R.string.network_cert_format_crt_key),
                    ClientCertFormat.PKCS12 to stringResource(R.string.network_cert_format_p12),
                ),
                current = certFormat,
                // The field names the format briefly; the menu describes each.
                shown = when (certFormat) {
                    ClientCertFormat.PEM_BUNDLE -> stringResource(R.string.netedit_cert_pem)
                    ClientCertFormat.CERT_AND_KEY -> stringResource(R.string.netedit_cert_crtkey)
                    ClientCertFormat.PKCS12 -> "PKCS#12 (.p12/.pfx)"
                },
            ) {
                certFormat = it
                f.clearPendingCertSelection()
            }

            when (certFormat) {
                ClientCertFormat.PEM_BUNDLE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KitButton(label = if (pendingPemUri == null) stringResource(R.string.network_cert_choose_pem) else stringResource(R.string.network_cert_replace_pem), onClick = { pickPem.launchPicker(ctx, arrayOf("*/*")) }, style = ButtonStyle.FILLED)
                        KitButton(label = stringResource(R.string.network_clear), onClick = {
                                pendingPemUri = null
                                pendingPemLabel = null
                                pendingKeyPassword = ""
                                clientCertUiError = null
                            }, enabled = pendingPemUri != null)
                    }
                    Text(stringResource(R.string.network_cert_pem_hint), style = MaterialTheme.typography.bodySmall)
                }
                ClientCertFormat.CERT_AND_KEY -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KitButton(label = if (pendingCertUri == null) stringResource(R.string.network_cert_choose_crt) else stringResource(R.string.network_cert_replace_crt), onClick = { pickCrt.launchPicker(ctx, arrayOf("*/*")) }, style = ButtonStyle.FILLED)
                        KitButton(label = if (pendingKeyUri == null) stringResource(R.string.network_cert_choose_key) else stringResource(R.string.network_cert_replace_key), onClick = { pickKey.launchPicker(ctx, arrayOf("*/*")) }, style = ButtonStyle.FILLED)
                    }
                    val certName = pendingCertLabel?.let { stringResource(R.string.network_cert_label, it) }
                    val keyName = pendingKeyLabel?.let { stringResource(R.string.network_key_label, it) }
                    if (certName != null) Text(certName, style = MaterialTheme.typography.bodySmall)
                    if (keyName != null) Text(keyName, style = MaterialTheme.typography.bodySmall)
                }
                ClientCertFormat.PKCS12 -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KitButton(label = if (pendingPemUri == null) stringResource(R.string.network_cert_choose_p12) else stringResource(R.string.network_cert_replace_p12), onClick = { pickPem.launchPicker(ctx, arrayOf("*/*")) }, style = ButtonStyle.FILLED)
                        KitButton(label = stringResource(R.string.network_clear), onClick = {
                                pendingPemUri = null
                                pendingPemLabel = null
                                pendingKeyPassword = ""
                                clientCertUiError = null
                            }, enabled = pendingPemUri != null)
                    }
                    if (pendingPemLabel != null) Text(
                        stringResource(R.string.network_cert_label, pendingPemLabel!!),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(stringResource(R.string.network_cert_p12_hint), style = MaterialTheme.typography.bodySmall)
                }
            }

            // Hidden as typed, like every password, with Show to check it.
            KitField(
                value = pendingKeyPassword,
                onValueChange = { pendingKeyPassword = it },
                label = stringResource(R.string.network_key_password_label),
                kind = FieldKind.PASSWORD,
                imeAction = ImeAction.Done,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KitButton(label = stringResource(R.string.ignore_remove), onClick = {
                        f.clearPendingCertSelection()
                        tlsClientCertLabel = ""
                        removeClientCert = true
                    }, enabled = (tlsClientCertId != null) || (activeLabel != null))
                KitButton(label = stringResource(R.string.network_undo_remove), onClick = {
                        removeClientCert = false
                        clientCertUiError = null
                    }, enabled = removeClientCert)
            }
        }
    }
}

/**
 * The ECDSA login key for [networkId]: made in the background the first time, its public key
 * shown, and the NickServ command that registers it copied with one button.
 */
@Composable
private fun EcdsaKeyPanel(networkId: String) {
    val ctx = LocalContext.current
    var publicKey by remember(networkId) { mutableStateOf<String?>(null) }
    LaunchedEffect(networkId) {
        publicKey = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { fail.terrible.dev.heidrun.SaslEcdsaKeys.ensure(networkId) }
            fail.terrible.dev.heidrun.SaslEcdsaKeys.publicKey(networkId)
        }
    }
    Text(
        stringResource(R.string.netedit_ecdsa_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val key = publicKey
    if (key != null) {
        Text(stringResource(R.string.netedit_ecdsa_key_label), style = MaterialTheme.typography.labelSmall)
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(key, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
        }
        KitButton(
            label = stringResource(R.string.netedit_ecdsa_copy),
            onClick = {
                copyText(ctx, "/msg NickServ SET PUBKEY $key", "NickServ")
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
