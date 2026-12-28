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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.data.NetworkProfile
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.TrustChange
import fail.terrible.dev.heidrun.sameZncAccountAs
import fail.terrible.dev.heidrun.ui.kit.Choice
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.ConfirmDialog
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.RadioGroup
import fail.terrible.dev.heidrun.ui.kit.SwitchRow
import fail.terrible.dev.heidrun.ui.kit.rememberRefocus
import fail.terrible.dev.heidrun.ui.kit.rememberTellScreenReader

// The network editor's Connection section: server, password, server type, security, and bouncer.

/** The network editor's section titled by [R.string.network_section_connection]. */
@Composable
internal fun ColumnScope.ConnectionSection(
    f: NetworkEditForm,
    visible: Boolean,
    state: UiState,
    /** Trust the certificate a first connection to this network showed, and connect. */
    onTrustFirstCert: (networkId: String) -> Unit = {},
    /** Change which certificates this network trusts, saved alone, leaving what's typed here. */
    onChangeTrust: (networkId: String, change: TrustChange) -> Unit = { _, _ -> },
    stsPolicyActive: Boolean,
    onClearStsPolicy: (() -> Unit)?,
    onSetAlwaysOn: (networkId: String, on: Boolean) -> Unit,
    onSetUpZncPush: (networkId: String, mode: fail.terrible.dev.heidrun.ZncPushMode) -> Unit,
    onShowZncPushCommands: (networkId: String, mode: fail.terrible.dev.heidrun.ZncPushMode) -> Unit,
    onZncPushTool: (networkId: String, tool: String) -> Unit,
    onPinSojuCert: (networkId: String) -> Unit,
    onSojuCertCommand: (networkId: String, arg: String) -> Unit,
    n0: NetworkProfile,
    portFocus: FocusRequester,
) {
    var name by f::name
    var host by f::host
    var port by f::port
    var portError by f::portError
    var tls by f::tls
    var allowInvalidCerts by f::allowInvalidCerts
    var allowInsecurePlaintext by f::allowInsecurePlaintext
    var serverType by f::serverType
    val isBouncer by f::isBouncer
    val bouncerKind by f::bouncerKind
    var bouncerNetworkName by f::bouncerNetworkName
    var bouncerClientId by f::bouncerClientId
    var zncPlayback by f::zncPlayback
    var zncClearAfterPlayback by f::zncClearAfterPlayback
    var sojuShareMutes by f::sojuShareMutes
    var sojuSharePins by f::sojuSharePins
    var username by f::username
    var serverPassword by f::serverPassword

    CardSection(stringResource(R.string.network_section_connection), visible = visible) {
        // Only while adding one: it fills in the connection, which a saved network already has.
        if (state.networks.none { it.id == n0.id }) {
            var choosing by rememberSaveable { mutableStateOf(false) }
            val tell = rememberTellScreenReader()
            val filledFormat = stringResource(R.string.known_networks_filled)
            KitButton(label = stringResource(R.string.known_networks_choose), onClick = { choosing = true })
            if (choosing) {
                KnownNetworkDialog(state.networks, onPick = { known ->
                    choosing = false
                    name = known.name
                    host = known.host
                    port = known.port.toString()
                    portError = false
                    tls = known.tls
                    // Asked again for each network connected to without TLS.
                    allowInsecurePlaintext = false
                    tell(String.format(filledFormat, known.name))
                }, onDismiss = { choosing = false })
            }
        }
        KitField(
            value = name,
            onValueChange = { name = it },
            label = stringResource(R.string.network_name_label),
            imeAction = ImeAction.Next,
        )
        KitField(
            value = host,
            onValueChange = { raw ->
                // If the user pastes a full IRC URL into the host field, extract the
                // host and port components so they land in the right fields rather than
                // producing a broken "host:port:port" connection string.
                val trimmed = raw.trim()
                val lower = trimmed.lowercase()

                // Determine scheme and whether TLS is implied by it.
                val (afterScheme, schemeTls) = when {
                    lower.startsWith("ircs://")    -> trimmed.substring("ircs://".length) to true
                    lower.startsWith("irc+ssl://") -> trimmed.substring("irc+ssl://".length) to true
                    lower.startsWith("irc://")     -> trimmed.substring("irc://".length) to false
                    else                           -> null to false
                }

                if (afterScheme != null) {
                    // Strip path, query, fragment — we only care about host[:port] — and a nick
                    // or login before an @.
                    val authority = afterScheme.substringBefore("/").substringBefore("?").substringAfterLast('@')

                    // IPv6 literal: [::1] or [::1]:port
                    val (rawHost, rawPort, plusTls) = if (authority.startsWith("[")) {
                        val closeBracket = authority.indexOf(']')
                        val ipv6Host = if (closeBracket >= 0)
                            authority.substring(0, closeBracket + 1) else authority
                        val portPart = if (closeBracket >= 0 && authority.length > closeBracket + 2)
                            authority.substring(closeBracket + 2) // skip "]:"
                        else null
                        val plus = portPart?.startsWith("+") == true
                        Triple(ipv6Host, portPart?.trimStart('+')?.toIntOrNull(), plus)
                    } else {
                        // Regular hostname or IPv4: split on last colon
                        val colonIdx = authority.lastIndexOf(':')
                        if (colonIdx >= 0) {
                            val portStr = authority.substring(colonIdx + 1)
                            val plus = portStr.startsWith("+")
                            val portNum = portStr.trimStart('+').toIntOrNull()
                            // Only treat it as a port if it parsed as a number
                            if (portNum != null)
                                Triple(authority.substring(0, colonIdx), portNum, plus)
                            else
                                Triple(authority, null, false)
                        } else {
                            Triple(authority, null, false)
                        }
                    }

                    val defaultPort = if (schemeTls) 6697 else 6667
                    host = rawHost
                    port = (rawPort ?: defaultPort).toString()
                    tls = schemeTls || plusTls
                    portError = false
                } else {
                    host = raw
                }
            },
            label = stringResource(R.string.network_host_label),
            kind = FieldKind.HOST,
            imeAction = ImeAction.Next,
        )
        KitField(
            value = port,
            onValueChange = { port = it.filter { c -> c.isDigit() }; portError = false },
            label = stringResource(R.string.network_port_label),
            modifier = Modifier.focusRequester(portFocus),
            kind = FieldKind.NUMBER,
            error = if (portError) stringResource(R.string.netedit_port_range) else null,
            announceError = true,
            imeAction = ImeAction.Next,
        )
        KitField(
            value = serverPassword,
            onValueChange = { serverPassword = it },
            label = stringResource(R.string.network_server_password_label),
            kind = FieldKind.PASSWORD,
            hint = stringResource(R.string.network_server_password_hint),
            imeAction = ImeAction.Next,
        )
        // Server type: what kind of server this is, which decides how the login is written,
        // whether channels are auto-joined, and the bouncer's own features.
        // Focus comes back here after "Set Server type to …", which removes its own button,
        // and the picker then reads the new type.
        val serverTypeFocus = rememberRefocus()
        ChoicePicker(
            modifier = serverTypeFocus.target,
            label = stringResource(R.string.network_server_type_label),
            choices = listOf(
                fail.terrible.dev.heidrun.ServerType.DETECT to stringResource(R.string.network_server_type_detect),
                fail.terrible.dev.heidrun.ServerType.PLAIN to stringResource(R.string.network_server_type_plain),
                fail.terrible.dev.heidrun.ServerType.ZNC to stringResource(R.string.network_server_type_znc),
                fail.terrible.dev.heidrun.ServerType.SOJU to stringResource(R.string.network_server_type_soju),
                fail.terrible.dev.heidrun.ServerType.OTHER to stringResource(R.string.network_server_type_other),
            ),
            current = serverType,
        ) { serverType = it }
        Text(
            stringResource(R.string.network_server_type_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val liveConn = state.connections[n0.id]
        if (serverType == fail.terrible.dev.heidrun.ServerType.DETECT) {
            liveConn?.detectedBouncer?.let { found ->
                Text(stringResource(R.string.network_detected, found), style = MaterialTheme.typography.bodyMedium)
                // Detection already covers playback and push; the bouncer's own type adds the
                // network and device name fields, which go into the login.
                val (type, typeName) = if (found == "ZNC") fail.terrible.dev.heidrun.ServerType.ZNC to stringResource(R.string.network_server_type_znc)
                    else fail.terrible.dev.heidrun.ServerType.SOJU to stringResource(R.string.network_server_type_soju)
                KitButton(label = stringResource(R.string.network_detected_switch, typeName), onClick = { serverType = type; serverTypeFocus.request() }, modifier = Modifier.padding(top = 4.dp))
            }
        }
        // The bouncer's login fields, for ZNC, soju or another bouncer.
        AnimatedVisibility(visible = isBouncer) {
            Column(Modifier.fillMaxWidth()) {
                AnimatedVisibility(visible = bouncerKind != fail.terrible.dev.heidrun.BouncerKind.NONE) {
                    Column {
                        KitField(
                            value = username,
                            onValueChange = { username = it },
                            label = stringResource(R.string.network_bouncer_username_label),
                            modifier = Modifier.padding(top = 8.dp),
                            kind = FieldKind.PLAIN,
                            imeAction = ImeAction.Next,
                        )
                        KitField(
                            value = bouncerNetworkName,
                            onValueChange = { bouncerNetworkName = it },
                            label = stringResource(R.string.network_bouncer_network_label),
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        AnimatedVisibility(
                            visible = bouncerKind == fail.terrible.dev.heidrun.BouncerKind.SOJU
                                  || bouncerKind == fail.terrible.dev.heidrun.BouncerKind.ZNC
                        ) {
                            KitField(
                                value = bouncerClientId,
                                onValueChange = { bouncerClientId = it },
                                label = stringResource(R.string.network_bouncer_clientid_label),
                                modifier = Modifier.padding(top = 8.dp),
                                kind = FieldKind.PLAIN,
                                hint = stringResource(R.string.network_bouncer_clientid_help),
                                imeAction = ImeAction.Next,
                            )
                        }
                        // How ZNC's playback module is used.
                        AnimatedVisibility(visible = bouncerKind == fail.terrible.dev.heidrun.BouncerKind.ZNC) {
                            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                ChoicePicker(
                                    label = stringResource(R.string.network_znc_playback_label),
                                    choices = listOf(
                                        fail.terrible.dev.heidrun.ZncPlayback.MISSED to stringResource(R.string.network_znc_playback_missed),
                                        fail.terrible.dev.heidrun.ZncPlayback.ALL to stringResource(R.string.network_znc_playback_all),
                                        fail.terrible.dev.heidrun.ZncPlayback.OFF to stringResource(R.string.network_znc_playback_off),
                                    ),
                                    current = zncPlayback,
                                ) { zncPlayback = it }
                                Text(
                                    stringResource(R.string.network_znc_playback_help),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AnimatedVisibility(visible = zncPlayback != fail.terrible.dev.heidrun.ZncPlayback.OFF) {
                                    SwitchRow(
                                        label = stringResource(R.string.network_znc_clear_label),
                                        checked = zncClearAfterPlayback,
                                        onCheckedChange = { zncClearAfterPlayback = it },
                                        modifier = Modifier.padding(top = 8.dp),
                                        description = stringResource(R.string.network_znc_clear_desc),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))

        SwitchRow(
            label = stringResource(R.string.network_use_tls_label),
            checked = tls,
            onCheckedChange = { tls = it },
        )

        AnimatedVisibility(visible = !tls) {
            SwitchRow(
                label = stringResource(R.string.network_allow_plaintext),
                checked = allowInsecurePlaintext,
                onCheckedChange = { allowInsecurePlaintext = it },
            )
        }

        if (tls) {
            SwitchRow(
                label = stringResource(R.string.network_allow_invalid_certs),
                checked = allowInvalidCerts,
                onCheckedChange = { allowInvalidCerts = it },
            )

            // STS: with a TLS-only policy for this host, connections use TLS with strict
            // certificate checks regardless of the toggles above. The row can clear a stale
            // policy early; it is re-learned on the next TLS connect if still advertised.
            var stsCleared by remember(n0.id) { mutableStateOf(false) }
            if (stsPolicyActive && !stsCleared) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.network_sts_active_label),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        stringResource(R.string.network_sts_active_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    KitButton(label = stringResource(R.string.network_sts_forget), onClick = {
                            stsCleared = true
                            onClearStsPolicy?.invoke()
                        }, modifier = Modifier.fillMaxWidth())
                }
            }
            // "Reset & re-pin" button is destructive (it discards every trust anchor
            // the user has established, including any round-robin-DNS extras), so it
            // only surfaces when the connection is in a known mismatch state. The
            // "Trust this server too" button alongside it is the round-robin-friendly
            // alternative, adds the new fingerprint to the trust set without clearing
            // the others, so a user pinning the N servers behind an irc.* rr
            // doesn't have to choose between starting over and giving up on TOFU.
            val hostnameIds = state.connections[n0.id]?.tlsHostnameMismatchIdentities
            if (hostnameIds != null) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.network_cert_names_accepted),
                        style = MaterialTheme.typography.labelMedium
                    )
                    for (id in hostnameIds) {
                        Text(
                            id,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    KitButton(label = stringResource(R.string.network_trust_cert_names), onClick = { onChangeTrust(n0.id, TrustChange.TRUST_NAMES) }, modifier = Modifier.fillMaxWidth())
                }
            } else if (n0.tlsAcceptedIdentities.isNotEmpty()) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.network_cert_names_accepted),
                        style = MaterialTheme.typography.labelMedium
                    )
                    for (id in n0.tlsAcceptedIdentities) {
                        Text(
                            id,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    KitButton(label = stringResource(R.string.network_clear_cert_names), onClick = { onChangeTrust(n0.id, TrustChange.FORGET_NAMES) }, modifier = Modifier.fillMaxWidth())
                }
            }

            // A first connection stopped before logging in: the fingerprint to check, and trust.
            state.connections[n0.id]?.tlsPinFirstSeenFp?.let { firstFp ->
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.network_first_cert_label), style = MaterialTheme.typography.labelMedium)
                    Text(firstFp, style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
                    Text(stringResource(R.string.network_first_cert_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    KitButton(label = stringResource(R.string.network_trust_first_cert), onClick = { onTrustFirstCert(n0.id) }, modifier = Modifier.fillMaxWidth())
                }
            }
            val storedFp = n0.tlsTofuFingerprint
            val extraFps = n0.tlsTofuFingerprints
            if (storedFp != null || extraFps.isNotEmpty()) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.network_pinned_cert_label),
                        style = MaterialTheme.typography.labelMedium
                    )
                    // TOFU is gated on allowInvalidCerts: the pin layer only engages
                    // when the user has opted out of CA validation. With invalid-certs
                    // off, any stored fingerprints are dormant (kept on the profile
                    // for if the user flips invalid-certs back on, but not consulted
                    // during this connection). Surface that explicitly so the user
                    // isn't confused why the fingerprints look "live" but the connection
                    // says "(verified)" - the CA chain is doing the work, not the pin.
                    if (!allowInvalidCerts) {
                        Text(
                            stringResource(R.string.network_pinned_cert_dormant),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // Render the primary fingerprint first (normal weight) and any
                    // extras below it (each on its own line). Mono font so the colon-
                    // separated hex is easy to compare against an OpenSSL output.
                    if (storedFp != null) {
                        Text(
                            storedFp,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    for (fp in extraFps) {
                        Text(
                            fp,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val conn = state.connections[n0.id]
                    val mismatch = conn?.tlsPinMismatch == true
                    val actualFp = conn?.tlsPinMismatchActualFp
                    if (mismatch) {
                        if (actualFp != null) {
                            KitButton(label = stringResource(R.string.network_trust_extra_pinned_cert), onClick = {
                                    // Add the actual-fp to the trust set without
                                    // touching the primary or any other extras.
                                    onChangeTrust(n0.id, TrustChange.TRUST_SERVER_TOO)
                                }, modifier = Modifier.fillMaxWidth())
                        }
                        KitButton(label = stringResource(R.string.network_reset_pinned_cert), onClick = {
                                // Reset & re-pin: clear EVERY pinned fingerprint
                                // (primary + extras). The next connect with allowInvalidCerts
                                // stops at the new certificate for the user to trust.
                                onChangeTrust(n0.id, TrustChange.RESET)
                            }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        // How fast lines go when many are sent at once, as irssi's cmd_queue_speed and ZNC's
        // FloodRate set it; a bouncer, which paces for us, isn't paced whatever it says.
        ChoicePicker(
            label = stringResource(R.string.network_send_pace),
            choices = listOf(
                fail.terrible.dev.heidrun.SendPace.USUAL to stringResource(R.string.network_send_pace_usual),
                fail.terrible.dev.heidrun.SendPace.CAREFUL to stringResource(R.string.network_send_pace_careful),
                fail.terrible.dev.heidrun.SendPace.QUICK to stringResource(R.string.network_send_pace_quick),
                fail.terrible.dev.heidrun.SendPace.OFF to stringResource(R.string.network_send_pace_off),
            ),
            current = f.sendPace,
        ) { f.sendPace = it }
        Text(
            stringResource(R.string.network_send_pace_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Ergo's device name, once the server has shown it's Ergo (or one is already set).
        if (serverType == fail.terrible.dev.heidrun.ServerType.DETECT && liveConn?.detectedBouncer == null &&
            (liveConn?.alwaysOn != null || bouncerClientId.isNotBlank())
        ) {
            KitField(
                value = bouncerClientId,
                onValueChange = { bouncerClientId = it },
                label = stringResource(R.string.network_device_name),
                modifier = Modifier.padding(top = 8.dp),
                kind = FieldKind.PLAIN,
                hint = stringResource(R.string.network_device_name_help),
                imeAction = ImeAction.Next,
            )
        }
        // Ergo's always-on, offered once the server has said whether it's on.
        liveConn?.alwaysOn?.let { on ->
            SwitchRow(stringResource(R.string.network_always_on), on, { onSetAlwaysOn(n0.id, it) },
                description = stringResource(R.string.network_always_on_desc))
        }
        // ZNC has no Web Push, but its push module can post to this phone's push app.
        val isZnc = serverType == fail.terrible.dev.heidrun.ServerType.ZNC ||
            (serverType == fail.terrible.dev.heidrun.ServerType.DETECT && liveConn?.detectedBouncer == "ZNC")
        var zncPushChoosing by rememberSaveable { mutableStateOf(false) }
        var zncPushOffAsk by rememberSaveable { mutableStateOf(false) }
        if (isZnc && liveConn?.connected == true) {
            val pushMode = state.networks.firstOrNull { it.id == n0.id }?.zncPushMode
            // State first, then what can be done about it.
            Heading(stringResource(R.string.network_znc_push_heading), Modifier.padding(top = 12.dp))
            when (pushMode) {
                fail.terrible.dev.heidrun.ZncPushMode.NETWORK -> stringResource(R.string.network_znc_push_now_network)
                fail.terrible.dev.heidrun.ZncPushMode.USER -> stringResource(R.string.network_znc_push_now_user)
                else -> null
            }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text(
                stringResource(R.string.network_znc_push_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Focus goes back to Check after Turn off, which hides Test and itself.
            val checkFocus = rememberRefocus()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                KitButton(label = stringResource(R.string.network_znc_push), onClick = { zncPushChoosing = true })
                KitButton(label = stringResource(R.string.network_znc_push_check), onClick = { onZncPushTool(n0.id, "check") }, modifier = checkFocus.target)
                if (pushMode != null && pushMode != fail.terrible.dev.heidrun.ZncPushMode.NONE) {
                    KitButton(label = stringResource(R.string.network_znc_push_test), onClick = { onZncPushTool(n0.id, "test") })
                    KitButton(label = stringResource(R.string.network_znc_push_off), onClick = { zncPushOffAsk = true })
                }
            }
            if (zncPushOffAsk) {
                val forAccount = pushMode == fail.terrible.dev.heidrun.ZncPushMode.USER
                ConfirmDialog(
                    title = stringResource(R.string.znc_push_off_title),
                    body = stringResource(if (forAccount) R.string.znc_push_off_user_body else R.string.znc_push_off_body),
                    confirmLabel = stringResource(R.string.network_znc_push_off),
                    onConfirm = { zncPushOffAsk = false; onZncPushTool(n0.id, "off"); checkFocus.request() },
                    onDismiss = { zncPushOffAsk = false },
                )
            }
            if (zncPushChoosing) {
                // More than one network from this ZNC account here: one load covers them all.
                val accountNets = state.networks.count { it.sameZncAccountAs(n0) }
                ZncPushModeDialog(
                    recommendAccount = accountNets > 1,
                    onDismiss = { zncPushChoosing = false },
                    onSetUp = { mode -> zncPushChoosing = false; onSetUpZncPush(n0.id, mode) },
                    onShowCommands = { mode -> zncPushChoosing = false; onShowZncPushCommands(n0.id, mode) },
                )
            }
        }
        // Buffer mutes and pins shared with soju's other clients.
        if (serverType == fail.terrible.dev.heidrun.ServerType.SOJU ||
            (serverType == fail.terrible.dev.heidrun.ServerType.DETECT && liveConn?.detectedBouncer == "soju")
        ) {
            Heading(stringResource(R.string.network_soju_heading), Modifier.padding(top = 12.dp))
            SwitchRow(stringResource(R.string.network_soju_share_mutes), sojuShareMutes, { sojuShareMutes = it },
                description = stringResource(R.string.network_soju_share_mutes_desc))
            SwitchRow(stringResource(R.string.network_soju_share_pins), sojuSharePins, { sojuSharePins = it },
                description = stringResource(R.string.network_soju_share_pins_desc))
        }
        // soju can remember this phone's certificate for logging in, once logged in by SASL.
        var certUnpinAsk by rememberSaveable { mutableStateOf(false) }
        if (liveConn?.connected == true && liveConn.sojuClientCert && liveConn.myAccount != null) {
            Text(
                stringResource(R.string.network_soju_cert_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                KitButton(label = stringResource(R.string.network_soju_cert), onClick = { onPinSojuCert(n0.id) })
                KitButton(label = stringResource(R.string.network_soju_cert_list), onClick = { onSojuCertCommand(n0.id, "list") })
                KitButton(label = stringResource(R.string.network_soju_cert_unpin), onClick = { certUnpinAsk = true })
            }
            if (certUnpinAsk) {
                ConfirmDialog(
                    title = stringResource(R.string.soju_cert_unpin_title),
                    body = stringResource(R.string.soju_cert_unpin_body),
                    confirmLabel = stringResource(R.string.network_soju_cert_unpin),
                    onConfirm = { certUnpinAsk = false; onSojuCertCommand(n0.id, "delete") },
                    onDismiss = { certUnpinAsk = false },
                )
            }
        }
    }
}

/**
 * Set up push notifications' choice: ZNC's push module for this network alone, or loaded once
 * for the ZNC account, covering all its networks, those added later too.
 */
@Composable
private fun ZncPushModeDialog(
    recommendAccount: Boolean,
    onDismiss: () -> Unit,
    onSetUp: (fail.terrible.dev.heidrun.ZncPushMode) -> Unit,
    onShowCommands: (fail.terrible.dev.heidrun.ZncPushMode) -> Unit,
) {
    var mode by rememberSaveable {
        mutableStateOf(if (recommendAccount) fail.terrible.dev.heidrun.ZncPushMode.USER else fail.terrible.dev.heidrun.ZncPushMode.NETWORK)
    }
    val accountLabel = stringResource(R.string.network_znc_push_mode_user)
    KitDialog(
        title = stringResource(R.string.network_znc_push),
        onDismiss = onDismiss,
        // The same steps, to send by hand, for a ZNC that answers in another language.
        secondary = DialogAction(stringResource(R.string.network_znc_push_show_commands)) { onShowCommands(mode) },
        confirm = DialogAction(stringResource(R.string.network_znc_push_start)) { onSetUp(mode) },
    ) {
        Text(stringResource(R.string.network_znc_push_dialog_note))
        RadioGroup(
            choices = listOf(
                Choice(fail.terrible.dev.heidrun.ZncPushMode.NETWORK, stringResource(R.string.network_znc_push_mode_network), stringResource(R.string.network_znc_push_mode_network_desc)),
                Choice(fail.terrible.dev.heidrun.ZncPushMode.USER,
                    if (recommendAccount) stringResource(R.string.network_znc_push_recommended, accountLabel) else accountLabel,
                    stringResource(R.string.network_znc_push_mode_user_desc)),
            ),
            selected = mode,
            onSelect = { mode = it },
        )
    }
}
