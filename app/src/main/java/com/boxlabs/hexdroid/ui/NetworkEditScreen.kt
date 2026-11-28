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

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.boxlabs.hexdroid.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.*
import android.widget.Toast
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.boxlabs.hexdroid.CapPrefs
import com.boxlabs.hexdroid.ClientCertDraft
import com.boxlabs.hexdroid.ClientCertFormat
import com.boxlabs.hexdroid.EncodingHelper
import com.boxlabs.hexdroid.SaslMechanism
import com.boxlabs.hexdroid.UiState
import com.boxlabs.hexdroid.data.AutoJoinChannel
import com.boxlabs.hexdroid.data.NetworkProfile
import com.boxlabs.hexdroid.connection.ProxyType
import com.boxlabs.hexdroid.connection.ProxyConfig
import androidx.compose.ui.res.stringResource
import com.boxlabs.hexdroid.R
import com.boxlabs.hexdroid.sameZncAccountAs

/**
 * One page of the network editor. Order here is the order shown in the rail and hub.
 */
enum class NetEditSection(
    val titleRes: Int,
    val summaryRes: Int,
    val icon: ImageVector,
) {
    CONNECTION(R.string.network_section_connection, R.string.network_section_connection_desc, Icons.Filled.Dns),
    IDENTITY(R.string.network_section_identity, R.string.network_section_identity_desc, Icons.Filled.Person),
    AUTOCONNECT(R.string.network_section_autoconnect, R.string.network_section_autoconnect_desc, Icons.Filled.PowerSettingsNew),
    SASL(R.string.network_section_sasl, R.string.network_section_sasl_desc, Icons.Filled.VpnKey),
    TLS_CERT(R.string.network_section_tls_cert, R.string.network_section_tls_cert_desc, Icons.Filled.Security),
    AUTOJOIN(R.string.network_section_autojoin, R.string.network_section_autojoin_desc, Icons.Filled.Forum),
    POSTCMDS(R.string.network_section_postcmds, R.string.network_section_postcmds_desc, Icons.Filled.Terminal),
    PROXY(R.string.network_section_proxy, R.string.network_section_proxy_desc, Icons.Filled.Shield),
    ENCODING(R.string.network_section_encoding, R.string.network_section_encoding_desc, Icons.Filled.Translate),
    NOTIFICATIONS(R.string.network_section_notifications, R.string.network_section_notifications_desc, Icons.Filled.Notifications),
    IRCV3(R.string.network_section_ircv3, R.string.network_section_ircv3_desc, Icons.Filled.Extension),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkEditScreen(
    state: UiState,
    onCancel: () -> Unit,
    onSave: (NetworkProfile, ClientCertDraft?, Boolean) -> Unit,
    stsPolicyActive: Boolean = false,
    onClearStsPolicy: (() -> Unit)? = null,
    onToggleOnePage: () -> Unit = {},
    /** Fingerprint of the network's own certificate, creating it if needed. */
    onCertFingerprint: suspend (networkId: String) -> String? = { null },
    /** Add the fingerprint to the account via [service] (NickServ or AuthServ); false when not connected. */
    onAddCertToServices: (networkId: String, fingerprint: String, service: String) -> Boolean = { _, _, _ -> false },
    /** The account service to preselect for a network. */
    accountServiceFor: (networkId: String) -> String = { "NickServ" },
    /** Turn Ergo's always-on on or off for a connected network. */
    onSetAlwaysOn: (networkId: String, on: Boolean) -> Unit = { _, _ -> },
    /** Set up ZNC's push module for a connected network. */
    onSetUpZncPush: (networkId: String, mode: com.boxlabs.hexdroid.ZncPushMode) -> Unit = { _, _ -> },
    onShowZncPushCommands: (networkId: String, mode: com.boxlabs.hexdroid.ZncPushMode) -> Unit = { _, _ -> },
    /** ZNC push: "check", "test" or "off" for this network. */
    onZncPushTool: (networkId: String, tool: String) -> Unit = { _, _ -> },
    /** Pin this phone's certificate on soju for SASL EXTERNAL. */
    onPinSojuCert: (networkId: String) -> Unit = {},
    /** /clientcert's argument for this network: list, or delete for this phone's. */
    onSojuCertCommand: (networkId: String, arg: String) -> Unit = { _, _ -> },
) {
    val n0 = state.editingNetwork ?: run {
        Text(stringResource(R.string.network_no_network_selected))
        return
    }

    // Connection
    var name by remember(n0.id) { mutableStateOf(n0.name) }
    var host by remember(n0.id) { mutableStateOf(n0.host) }
    var port by remember(n0.id) { mutableStateOf(n0.port.toString()) }
    var portError by remember(n0.id) { mutableStateOf(false) }
    var tls by remember(n0.id) { mutableStateOf(n0.useTls) }
    var allowInvalidCerts by remember(n0.id) { mutableStateOf(n0.allowInvalidCerts) }
    var allowInsecurePlaintext by remember(n0.id) { mutableStateOf(n0.allowInsecurePlaintext) }

    val ctx = LocalContext.current
    val res = LocalResources.current

    // TLS client certificate selection
    var tlsClientCertId by remember(n0.id) { mutableStateOf(n0.tlsClientCertId) }
    var tlsClientCertLabel by remember(n0.id, n0.tlsClientCertId) { mutableStateOf(n0.tlsClientCertLabel ?: "") }
    var autoClientCert by remember(n0.id) { mutableStateOf(n0.autoClientCert) }

    var certFormat by remember(n0.id) { mutableStateOf(ClientCertFormat.PEM_BUNDLE) }
    var certFormatExpanded by remember(n0.id) { mutableStateOf(false) }

    var pendingPemUri by remember(n0.id) { mutableStateOf<Uri?>(null) }
    var pendingPemLabel by remember(n0.id) { mutableStateOf<String?>(null) }

    var pendingCertUri by remember(n0.id) { mutableStateOf<Uri?>(null) }
    var pendingCertLabel by remember(n0.id) { mutableStateOf<String?>(null) }

    var pendingKeyUri by remember(n0.id) { mutableStateOf<Uri?>(null) }
    var pendingKeyLabel by remember(n0.id) { mutableStateOf<String?>(null) }

    var pendingKeyPassword by remember(n0.id) { mutableStateOf("") }
    var removeClientCert by remember(n0.id) { mutableStateOf(false) }
    var clientCertUiError by remember(n0.id) { mutableStateOf<String?>(null) }

    fun queryDisplayName(uri: Uri): String? {
        val cr = ctx.contentResolver
        return cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }

    fun clearPendingCertSelection() {
        pendingPemUri = null
        pendingPemLabel = null
        pendingCertUri = null
        pendingCertLabel = null
        pendingKeyUri = null
        pendingKeyLabel = null
        pendingKeyPassword = ""
        clientCertUiError = null
    }

    val pickPem = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            clientCertUiError = null
            pendingPemUri = uri
            pendingPemLabel = queryDisplayName(uri) ?: "client.pem"
            removeClientCert = false
        }
    }

    val pickCrt = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            clientCertUiError = null
            pendingCertUri = uri
            pendingCertLabel = queryDisplayName(uri) ?: "client.crt"
            removeClientCert = false
        }
    }

    val pickKey = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            clientCertUiError = null
            pendingKeyUri = uri
            pendingKeyLabel = queryDisplayName(uri) ?: "client.key"
            removeClientCert = false
        }
    }

    var serverPassword by remember(n0.id, n0.serverPassword) { mutableStateOf(n0.serverPassword ?: "") }
    var autoConnect by remember(n0.id) { mutableStateOf(n0.autoConnect) }
    var showInSidebar by remember(n0.id) { mutableStateOf(n0.showInSidebar) }
    var autoReconnect by remember(n0.id) { mutableStateOf(n0.autoReconnect) }
    var notifyOnErrors by remember(n0.id) { mutableStateOf(n0.notifyOnErrors) }
    var highlightIgnoreText by remember(n0.id) {
        mutableStateOf(n0.highlightIgnoreMasks.joinToString("\n"))
    }
    // Server type: how Heydrun treats the server, stored as isBouncer and bouncerKind.
    var serverType by remember(n0.id) { mutableStateOf(com.boxlabs.hexdroid.ServerType.of(n0.isBouncer, n0.bouncerKind)) }
    val isBouncer = serverType.isBouncer
    val bouncerKind = serverType.kind
    var bouncerNetworkName by remember(n0.id) { mutableStateOf(n0.bouncerNetworkName ?: "") }
    var bouncerClientId by remember(n0.id) { mutableStateOf(n0.bouncerClientId ?: "") }
    var zncPlayback by remember(n0.id) { mutableStateOf(n0.zncPlayback) }
    var zncPlaybackExpanded by remember { mutableStateOf(false) }
    var zncClearAfterPlayback by remember(n0.id) { mutableStateOf(n0.zncClearAfterPlayback) }
    var sojuShareMutes by remember(n0.id) { mutableStateOf(n0.sojuShareMutes) }
    var sojuSharePins by remember(n0.id) { mutableStateOf(n0.sojuSharePins) }
    var encoding by remember(n0.id) { mutableStateOf(n0.encoding) }
    var encodingExpanded by remember { mutableStateOf(false) }

    // Proxy (SOCKS/Tor)
    var proxyType by remember(n0.id) { mutableStateOf(n0.proxyType) }
    var proxyTypeExpanded by remember { mutableStateOf(false) }
    var proxyHost by remember(n0.id) { mutableStateOf(n0.proxyHost) }
    var proxyPort by remember(n0.id) { mutableStateOf(n0.proxyPort.toString()) }
    var proxyPortError by remember(n0.id) { mutableStateOf(false) }
    var proxyUsername by remember(n0.id) { mutableStateOf(n0.proxyUsername ?: "") }
    var proxyPassword by remember(n0.id, n0.proxyPassword) { mutableStateOf(n0.proxyPassword ?: "") }

    // Identity
    var nick by remember(n0.id) { mutableStateOf(n0.nick) }
    var altNick by remember(n0.id) { mutableStateOf(n0.altNick ?: "") }
    var username by remember(n0.id) { mutableStateOf(n0.username) }
    var realname by remember(n0.id) { mutableStateOf(n0.realname) }

    // SASL
    var saslEnabled by remember(n0.id) { mutableStateOf(n0.saslEnabled) }
    var saslMechanism by remember(n0.id) { mutableStateOf(n0.saslMechanism) }
    var saslAuthcid by remember(n0.id) { mutableStateOf(n0.saslAuthcid ?: "") }
    var saslPassword by remember(n0.id, n0.saslPassword) { mutableStateOf(n0.saslPassword ?: "") }

    // IRCv3 caps
    var showAdvancedCaps by remember { mutableStateOf(false) }
    var capMessageTags by remember(n0.id) { mutableStateOf(n0.caps.messageTags) }
    var capServerTime by remember(n0.id) { mutableStateOf(n0.caps.serverTime) }
    var capEcho by remember(n0.id) { mutableStateOf(n0.caps.echoMessage) }
    var capLabeled by remember(n0.id) { mutableStateOf(n0.caps.labeledResponse) }
    var capBatch by remember(n0.id) { mutableStateOf(n0.caps.batch) }
    var capDraftHistory by remember(n0.id) { mutableStateOf(n0.caps.draftChathistory) }
    var capDraftPlayback by remember(n0.id) { mutableStateOf(n0.caps.draftEventPlayback) }
    var capUtf8Only by remember(n0.id) { mutableStateOf(n0.caps.utf8Only) }
    var capAccountNotify by remember(n0.id) { mutableStateOf(n0.caps.accountNotify) }
    var capAwayNotify by remember(n0.id) { mutableStateOf(n0.caps.awayNotify) }
    var capChghost by remember(n0.id) { mutableStateOf(n0.caps.chghost) }
    var capExtendedJoin by remember(n0.id) { mutableStateOf(n0.caps.extendedJoin) }
    var capInviteNotify by remember(n0.id) { mutableStateOf(n0.caps.inviteNotify) }
    var capMultiPrefix by remember(n0.id) { mutableStateOf(n0.caps.multiPrefix) }
    var capSetname by remember(n0.id) { mutableStateOf(n0.caps.setname) }
    var capUserhostInNames by remember(n0.id) { mutableStateOf(n0.caps.userhostInNames) }
    var capDraftRelaymsg by remember(n0.id) { mutableStateOf(n0.caps.draftRelaymsg) }
    var capDraftReadMarker by remember(n0.id) { mutableStateOf(n0.caps.draftReadMarker) }
    var capAccountTag by remember(n0.id) { mutableStateOf(n0.caps.accountTag) }
    var capTypingIndicator by remember(n0.id) { mutableStateOf(n0.caps.typingIndicator) }
    var capStandardReplies by remember(n0.id) { mutableStateOf(n0.caps.standardReplies) }
    var capPreAway by remember(n0.id) { mutableStateOf(n0.caps.preAway) }
    var capWhox by remember(n0.id) { mutableStateOf(n0.caps.whox) }
    var capChannelRename by remember(n0.id) { mutableStateOf(n0.caps.channelRename) }
    var capExtendedMonitor by remember(n0.id) { mutableStateOf(n0.caps.extendedMonitor) }
    var capNoImplicitNames by remember(n0.id) { mutableStateOf(n0.caps.noImplicitNames) }
    var capMultiline by remember(n0.id) { mutableStateOf(n0.caps.multiline) }
    var capMessageRedaction by remember(n0.id) { mutableStateOf(n0.caps.messageRedaction) }
    var capAccountRegistration by remember(n0.id) { mutableStateOf(n0.caps.accountRegistration) }
    var capExtendedIsupport by remember(n0.id) { mutableStateOf(n0.caps.extendedIsupport) }
    var capMetadata2 by remember(n0.id) { mutableStateOf(n0.caps.metadata2) }
    var capFilehostUploads by remember(n0.id) { mutableStateOf(n0.caps.filehostUploads) }
    // Bouncer-specific caps
    var capSojuRead by remember(n0.id) { mutableStateOf(n0.caps.sojuRead) }
    var capSojuNoImplicitNames by remember(n0.id) { mutableStateOf(n0.caps.sojuNoImplicitNames) }

    var autoJoinText by remember(n0.id) {
        mutableStateOf(n0.autoJoin.joinToString("\n") { it.toLine() })
    }

    // Post-connect commands
    var postDelayText by remember(n0.id) { mutableStateOf(n0.autoCommandDelaySeconds.toString()) }
    var serviceAuthCommand by remember(n0.id) { mutableStateOf(n0.serviceAuthCommand ?: "") }
    var autoCommandsText by remember(n0.id) { mutableStateOf(n0.autoCommandsText) }

    val mechLabels = mapOf(
        SaslMechanism.PLAIN to "PLAIN",
        SaslMechanism.EXTERNAL to stringResource(R.string.netedit_sasl_external),
        SaslMechanism.SCRAM_SHA_256 to "SCRAM-SHA-256",
        SaslMechanism.SCRAM_SHA_512 to "SCRAM-SHA-512",
        SaslMechanism.ECDSA_NIST256P_CHALLENGE to stringResource(R.string.netedit_sasl_ecdsa),
    )

    // Two level navigation: a rail beside the form on TV and tablets, a hub page that
    // opens one section at a time on phones.
    val railLayout = useSideRailNav()
    var picked by rememberSaveable { mutableStateOf<NetEditSection?>(null) }
    // The section last opened, so the list puts focus back on it when the user returns.
    var lastPicked by rememberSaveable { mutableStateOf<NetEditSection?>(null) }
    val sections = NetEditSection.values().filter { it != NetEditSection.TLS_CERT || tls }
    val open = picked?.takeIf { it in sections }
    val section = if (railLayout) (open ?: NetEditSection.CONNECTION) else open
    val formScroll = rememberScrollState()
    // One page: every section in one continuous form.
    val onePage = state.settings.settingsOnePage
    fun shown(s: NetEditSection) = onePage || section == s

    LaunchedEffect(section) {
        runCatching { formScroll.scrollTo(0) }
    }

    // When Save finds a bad field, open its section and move focus there, so the user hears
    // the field and its error instead of Save silently doing nothing.
    val portFocus = remember { FocusRequester() }
    val proxyPortFocus = remember { FocusRequester() }
    var errorFocus by remember { mutableStateOf<FocusRequester?>(null) }
    LaunchedEffect(errorFocus) {
        val target = errorFocus ?: return@LaunchedEffect
        // Give the section a frame to compose before focusing into it.
        kotlinx.coroutines.delay(150)
        runCatching { target.requestFocus() }
        errorFocus = null
    }
    fun showError(s: NetEditSection, focus: FocusRequester?) {
        if (!onePage) picked = s
        errorFocus = focus
    }

    // Back closes the open section first, then the editor.
    BackHandler(enabled = !onePage && !railLayout && open != null) { picked = null }

    val screenTitle = if (!onePage && !railLayout && section != null) stringResource(section.titleRes)
        else stringResource(R.string.network_edit_title)
    // The pane title has the screen reader say which screen or section opened.
    Scaffold(
        modifier = Modifier.semantics { paneTitle = screenTitle },
        topBar = {
            TopAppBar(
                title = {
                    Text(screenTitle, modifier = Modifier.semantics { heading() })
                },
                navigationIcon = {
                    IconButton(
                        onClick = { if (!onePage && !railLayout && open != null) picked = null else onCancel() },
                        modifier = Modifier.tvInitialFocus().focusHighlight(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cancel))
                    }
                },
                actions = {
                    OnePageToggle(onePage = onePage, onToggle = onToggleOnePage)
                    Button(modifier = Modifier.focusHighlight(RoundedCornerShape(50)), onClick = {
                        val p = port.filter { it.isDigit() }.toIntOrNull() ?: 0
                        // validate port is in the legal TCP range before saving.
                        if (p !in 1..65535) {
                            portError = true
                            showError(NetEditSection.CONNECTION, portFocus)
                            return@Button
                        }
                        portError = false

                        // Validate the proxy port too, but only when a proxy is actually
                        // selected; an unused/blank port on a disabled proxy mustn't block save.
                        if (proxyType != ProxyType.NONE) {
                            val pp = proxyPort.filter { it.isDigit() }.toIntOrNull() ?: 0
                            if (pp !in 1..65535) {
                                proxyPortError = true
                                showError(NetEditSection.PROXY, proxyPortFocus)
                                return@Button
                            }
                        }
                        proxyPortError = false
                        val aj = autoJoinText
                            .lines()
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                            .mapNotNull { line ->
                                val parts = line.split(Regex("\\s+"))
                                val c = parts.getOrNull(0) ?: return@mapNotNull null
                                val k = parts.getOrNull(1)
                                AutoJoinChannel(c, k?.takeIf { it.isNotBlank() })
                            }

                        val caps = CapPrefs(
                            messageTags = capMessageTags,
                            serverTime = capServerTime,
                            echoMessage = capEcho,
                            labeledResponse = capLabeled,
                            batch = capBatch,
                            draftChathistory = capDraftHistory,
                            draftEventPlayback = capDraftPlayback,
                            utf8Only = capUtf8Only,
                            accountNotify = capAccountNotify,
                            awayNotify = capAwayNotify,
                            chghost = capChghost,
                            extendedJoin = capExtendedJoin,
                            inviteNotify = capInviteNotify,
                            multiPrefix = capMultiPrefix,
                            setname = capSetname,
                            userhostInNames = capUserhostInNames,
                            draftRelaymsg = capDraftRelaymsg,
                            draftReadMarker = capDraftReadMarker,
                            accountTag = capAccountTag,
                            typingIndicator = capTypingIndicator,
                            standardReplies = capStandardReplies,
                            preAway = capPreAway,
                            whox = capWhox,
                            sojuRead = capSojuRead,
                            sojuNoImplicitNames = capSojuNoImplicitNames,
                            channelRename = capChannelRename,
                            extendedMonitor = capExtendedMonitor,
                            noImplicitNames = capNoImplicitNames,
                            multiline = capMultiline,
                            messageRedaction = capMessageRedaction,
                            accountRegistration = capAccountRegistration,
                            extendedIsupport = capExtendedIsupport,
                            metadata2 = capMetadata2,
                            filehostUploads = capFilehostUploads,
                        )

                        clientCertUiError = null
                        val keyPwd = pendingKeyPassword.trim().takeIf { it.isNotBlank() }

                        val certDraft: ClientCertDraft? = when (certFormat) {
                            ClientCertFormat.PEM_BUNDLE -> pendingPemUri?.let { uri ->
                                ClientCertDraft(
                                    format = ClientCertFormat.PEM_BUNDLE,
                                    uri = uri,
                                    password = keyPwd,
                                    displayName = pendingPemLabel
                                )
                            }
                            ClientCertFormat.CERT_AND_KEY -> when {
                                pendingCertUri != null && pendingKeyUri != null -> ClientCertDraft(
                                    format = ClientCertFormat.CERT_AND_KEY,
                                    uri = pendingCertUri!!,
                                    keyUri = pendingKeyUri!!,
                                    password = keyPwd,
                                    displayName = pendingCertLabel,
                                    keyDisplayName = pendingKeyLabel
                                )
                                pendingCertUri != null || pendingKeyUri != null -> {
                                    clientCertUiError = res.getString(R.string.network_cert_error)
                                    showError(NetEditSection.TLS_CERT, null)
                                    return@Button
                                }
                                else -> null
                            }
                            ClientCertFormat.PKCS12 -> pendingPemUri?.let { uri ->
                                ClientCertDraft(
                                    format = ClientCertFormat.PKCS12,
                                    uri = uri,
                                    password = keyPwd,
                                    displayName = pendingPemLabel
                                )
                            }
                        }

                        onSave(
                            n0.copy(
                                name = name.trim().ifBlank { res.getString(R.string.network_default_name) },
                                host = host.trim(),
                                port = p,
                                useTls = tls,
                                allowInvalidCerts = allowInvalidCerts,
                                allowInsecurePlaintext = allowInsecurePlaintext,
                                serverPassword = serverPassword.trim().takeIf { it.isNotBlank() },
                                tlsClientCertId = tlsClientCertId,
                                tlsClientCertLabel = tlsClientCertLabel.trim().takeIf { it.isNotBlank() },
                                autoClientCert = autoClientCert,
                                nick = nick.trim().ifBlank { "HeydrunUser" },
                                altNick = altNick.trim().takeIf { it.isNotBlank() },
                                username = username.trim().ifBlank { "heydrun" },
                                realname = realname.trim().ifBlank { "Heydrun IRC for Android" },
                                saslEnabled = saslEnabled,
                                saslMechanism = saslMechanism,
                                saslAuthcid = saslAuthcid.trim().takeIf { it.isNotBlank() },
                                saslPassword = saslPassword.takeIf { it.isNotBlank() },
                                caps = caps,
                                autoJoin = aj,
                                autoConnect = autoConnect,
                                showInSidebar = showInSidebar,
                                autoReconnect = autoReconnect,
                                notifyOnErrors = notifyOnErrors,
                                highlightIgnoreMasks = highlightIgnoreText
                                    .split("\n")
                                    .map { it.trim() }
                                    .filter { it.isNotBlank() }
                                    .distinct(),
                                isBouncer = isBouncer,
                                bouncerKind = bouncerKind,
                                bouncerNetworkName = bouncerNetworkName.trim().takeIf { it.isNotBlank() },
                                bouncerClientId = bouncerClientId.trim().takeIf { it.isNotBlank() },
                                zncPlayback = zncPlayback,
                                zncClearAfterPlayback = zncClearAfterPlayback,
                                sojuShareMutes = sojuShareMutes,
                                sojuSharePins = sojuSharePins,
                                autoCommandDelaySeconds = postDelayText.toIntOrNull() ?: 0,
                                serviceAuthCommand = serviceAuthCommand.trim().takeIf { it.isNotBlank() },
                                autoCommandsText = autoCommandsText,
                                encoding = encoding,
                                proxyType = proxyType,
                                proxyHost = proxyHost.trim(),
                                proxyPort = proxyPort.filter { it.isDigit() }.toIntOrNull()
                                    ?: ProxyConfig.TOR_ORBOT_PORT,
                                proxyUsername = proxyUsername.trim().takeIf { it.isNotBlank() },
                                proxyPassword = proxyPassword.takeIf { it.isNotBlank() }
                            ),
                            certDraft,
                            removeClientCert
                        )
                    }) {
                        Text(stringResource(R.string.save))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                // Edge-to-edge: the keyboard doesn't shrink the window, so keep the content above it.
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            state.networkEditError?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    // Read out when saving fails, so Save doesn't seem to do nothing.
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).announcedError(it)
                )
            }

            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (!onePage && (railLayout || section == null)) {
                    SectionRail(
                        entries = sections,
                        selected = section,
                        returnTo = if (section == null) lastPicked else null,
                        label = { stringResource(it.titleRes) },
                        summary = if (railLayout) null else ({ stringResource(it.summaryRes) }),
                        icon = { it.icon },
                        onSelect = { picked = it; lastPicked = it },
                        modifier = if (railLayout) {
                            Modifier.width(RAIL_WIDTH).fillMaxHeight()
                        } else {
                            Modifier.fillMaxSize()
                        },
                    )
                    if (railLayout) VerticalDivider()
                }

                if (onePage || section != null) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pageKeyScroll(formScroll)
                        .verticalScroll(formScroll)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {

            CardSection(stringResource(R.string.network_section_connection), visible = shown(NetEditSection.CONNECTION)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.network_name_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { raw ->
                        // If the user pastes a full IRC URL into the host field, extract the
                        // host and port components so they land in the right fields rather than
                        // producing a broken "host:port:port" connection string.
                        val trimmed = raw.trim()
                        val lower = trimmed.lowercase()

                        // Determine scheme and whether TLS is implied by it.
                        val (afterScheme, schemeTls) = when {
                            lower.startsWith("ircs://")    -> trimmed.removePrefix("ircs://").removePrefix("IRCS://") to true
                            lower.startsWith("irc+ssl://") -> trimmed.removePrefix("irc+ssl://").removePrefix("IRC+SSL://") to true
                            lower.startsWith("irc://")     -> trimmed.removePrefix("irc://").removePrefix("IRC://") to false
                            else                           -> null to false
                        }

                        if (afterScheme != null) {
                            // Strip path, query, fragment — we only care about host[:port]
                            val authority = afterScheme.substringBefore("/").substringBefore("?")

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
                    label = { Text(stringResource(R.string.network_host_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it.filter { c -> c.isDigit() }; portError = false },
                    label = { Text(stringResource(R.string.network_port_label)) },
                    isError = portError,
                    supportingText = if (portError) {
                        { Text(stringResource(R.string.netedit_port_range), modifier = Modifier.announcedError(stringResource(R.string.netedit_port_range))) }
                    } else null,
                    modifier = Modifier.fillMaxWidth().focusRequester(portFocus),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, keyboardType = KeyboardType.Number),
                )

                HorizontalDivider(Modifier.padding(vertical = 12.dp))

                Row(
                    Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = tls, role = Role.Switch, onValueChange = { tls = it }),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.network_use_tls_label))
                    Switch(checked = tls, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                }

                AnimatedVisibility(visible = !tls) {
                    Row(
                        Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = allowInsecurePlaintext, role = Role.Switch, onValueChange = { allowInsecurePlaintext = it }),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.network_allow_plaintext))
                        Switch(checked = allowInsecurePlaintext, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                    }
                }

                if (tls) {
                    Row(
                        Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = allowInvalidCerts, role = Role.Switch, onValueChange = { allowInvalidCerts = it }),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.network_allow_invalid_certs))
                        Switch(checked = allowInvalidCerts, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                    }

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
                            OutlinedButton(
                                onClick = {
                                    stsCleared = true
                                    onClearStsPolicy?.invoke()
                                },
                                modifier = Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(50))
                            ) {
                                Text(stringResource(R.string.network_sts_forget))
                            }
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
                            OutlinedButton(
                                onClick = { onSave(n0.copy(tlsAcceptedIdentities = hostnameIds.toSet()), null, false) },
                                modifier = Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(50))
                            ) {
                                Text(stringResource(R.string.network_trust_cert_names))
                            }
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
                            OutlinedButton(
                                onClick = { onSave(n0.copy(tlsAcceptedIdentities = emptySet()), null, false) },
                                modifier = Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(50))
                            ) {
                                Text(stringResource(R.string.network_clear_cert_names))
                            }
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
                                    OutlinedButton(
                                        onClick = {
                                            // Add the actual-fp to the trust set without
                                            // touching the primary or any other extras.
                                            // Set semantics dedupe automatically.
                                            onSave(
                                                n0.copy(
                                                    tlsTofuFingerprints = n0.tlsTofuFingerprints + actualFp
                                                ),
                                                null,
                                                false
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(50))
                                    ) {
                                        Text(stringResource(R.string.network_trust_extra_pinned_cert))
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        // Reset & re-pin: clear EVERY pinned fingerprint
                                        // (primary + extras). Next connect with allowInvalidCerts
                                        // re-learns from scratch.
                                        onSave(
                                            n0.copy(
                                                tlsTofuFingerprint = null,
                                                tlsTofuFingerprints = emptySet()
                                            ),
                                            null,
                                            false
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(50))
                                ) {
                                    Text(stringResource(R.string.network_reset_pinned_cert))
                                }
                            }
                        }
                    }
                }
                // Server type: what kind of server this is, which decides how the login is written,
                // whether channels are auto-joined, and the bouncer's own features.
                ChoicePicker(
                    label = stringResource(R.string.network_server_type_label),
                    choices = listOf(
                        com.boxlabs.hexdroid.ServerType.DETECT to stringResource(R.string.network_server_type_detect),
                        com.boxlabs.hexdroid.ServerType.PLAIN to stringResource(R.string.network_server_type_plain),
                        com.boxlabs.hexdroid.ServerType.ZNC to stringResource(R.string.network_server_type_znc),
                        com.boxlabs.hexdroid.ServerType.SOJU to stringResource(R.string.network_server_type_soju),
                        com.boxlabs.hexdroid.ServerType.OTHER to stringResource(R.string.network_server_type_other),
                    ),
                    current = serverType,
                ) { serverType = it }
                Text(
                    stringResource(R.string.network_server_type_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val liveConn = state.connections[n0.id]
                if (serverType == com.boxlabs.hexdroid.ServerType.DETECT) {
                    liveConn?.detectedBouncer?.let { found ->
                        Text(stringResource(R.string.network_detected, found), style = MaterialTheme.typography.bodyMedium)
                        // Detection already covers playback and push; the bouncer's own type adds the
                        // network and device name fields, which go into the login.
                        val (type, typeName) = if (found == "ZNC") com.boxlabs.hexdroid.ServerType.ZNC to stringResource(R.string.network_server_type_znc)
                            else com.boxlabs.hexdroid.ServerType.SOJU to stringResource(R.string.network_server_type_soju)
                        OutlinedButton(
                            onClick = { serverType = type },
                            modifier = Modifier.padding(top = 4.dp).focusHighlight(RoundedCornerShape(50)),
                        ) { Text(stringResource(R.string.network_detected_switch, typeName)) }
                    }
                }
                // Ergo's device name, once the server has shown it's Ergo (or one is already set).
                if (serverType == com.boxlabs.hexdroid.ServerType.DETECT && liveConn?.detectedBouncer == null &&
                    (liveConn?.alwaysOn != null || bouncerClientId.isNotBlank())
                ) {
                    OutlinedTextField(
                        value = bouncerClientId,
                        onValueChange = { bouncerClientId = it },
                        label = { Text(stringResource(R.string.network_device_name)) },
                        supportingText = { Text(stringResource(R.string.network_device_name_help)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false)
                    )
                }
                // Ergo's always-on, offered once the server has said whether it's on.
                liveConn?.alwaysOn?.let { on ->
                    Row(
                        Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp))
                            .toggleable(value = on, role = Role.Switch, onValueChange = { onSetAlwaysOn(n0.id, it) }),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(stringResource(R.string.network_always_on))
                            Text(
                                stringResource(R.string.network_always_on_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = on, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                    }
                }
                // ZNC has no Web Push, but its push module can post to this phone's push app.
                val isZnc = serverType == com.boxlabs.hexdroid.ServerType.ZNC ||
                    (serverType == com.boxlabs.hexdroid.ServerType.DETECT && liveConn?.detectedBouncer == "ZNC")
                var zncPushChoosing by rememberSaveable { mutableStateOf(false) }
                if (isZnc && liveConn?.connected == true) {
                    OutlinedButton(
                        onClick = { zncPushChoosing = true },
                        modifier = Modifier.padding(top = 8.dp).focusHighlight(RoundedCornerShape(50)),
                    ) { Text(stringResource(R.string.network_znc_push)) }
                    Text(
                        stringResource(R.string.network_znc_push_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    when (state.networks.firstOrNull { it.id == n0.id }?.zncPushMode) {
                        com.boxlabs.hexdroid.ZncPushMode.NETWORK -> stringResource(R.string.network_znc_push_now_network)
                        com.boxlabs.hexdroid.ZncPushMode.USER -> stringResource(R.string.network_znc_push_now_user)
                        else -> null
                    }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    val pushMode = state.networks.firstOrNull { it.id == n0.id }?.zncPushMode
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        OutlinedButton(onClick = { onZncPushTool(n0.id, "check") }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                            Text(stringResource(R.string.network_znc_push_check))
                        }
                        if (pushMode != null && pushMode != com.boxlabs.hexdroid.ZncPushMode.NONE) {
                            OutlinedButton(onClick = { onZncPushTool(n0.id, "test") }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                Text(stringResource(R.string.network_znc_push_test))
                            }
                            OutlinedButton(onClick = { onZncPushTool(n0.id, "off") }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                Text(stringResource(R.string.network_znc_push_off))
                            }
                        }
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
                // Buffer mutes and pins shared with soju's other clients, such as goguma.
                if (serverType == com.boxlabs.hexdroid.ServerType.SOJU ||
                    (serverType == com.boxlabs.hexdroid.ServerType.DETECT && liveConn?.detectedBouncer == "soju")
                ) {
                    for ((on, labels) in listOf(
                        sojuShareMutes to (R.string.network_soju_share_mutes to R.string.network_soju_share_mutes_desc),
                        sojuSharePins to (R.string.network_soju_share_pins to R.string.network_soju_share_pins_desc),
                    )) {
                        val flip = { v: Boolean -> if (labels.first == R.string.network_soju_share_mutes) sojuShareMutes = v else sojuSharePins = v }
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp).focusHighlight(RoundedCornerShape(16.dp))
                                .toggleable(value = on, role = Role.Switch, onValueChange = flip),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(stringResource(labels.first))
                                Text(
                                    stringResource(labels.second),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = on, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                        }
                    }
                }
                // soju can remember this phone's certificate for logging in, once logged in by SASL.
                if (liveConn?.connected == true && liveConn.sojuClientCert && liveConn.myAccount != null) {
                    OutlinedButton(
                        onClick = { onPinSojuCert(n0.id) },
                        modifier = Modifier.padding(top = 8.dp).focusHighlight(RoundedCornerShape(50)),
                    ) { Text(stringResource(R.string.network_soju_cert)) }
                    Text(
                        stringResource(R.string.network_soju_cert_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        OutlinedButton(
                            onClick = { onSojuCertCommand(n0.id, "list") },
                            modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                        ) { Text(stringResource(R.string.network_soju_cert_list)) }
                        OutlinedButton(
                            onClick = { onSojuCertCommand(n0.id, "delete") },
                            modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                        ) { Text(stringResource(R.string.network_soju_cert_unpin)) }
                    }
                }
                // The bouncer's login fields, for ZNC, soju or another bouncer.
                AnimatedVisibility(visible = isBouncer) {
                    Column(Modifier.fillMaxWidth()) {
                        AnimatedVisibility(visible = bouncerKind != com.boxlabs.hexdroid.BouncerKind.NONE) {
                            Column {
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it },
                                    label = { Text(stringResource(R.string.network_bouncer_username_label)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false)
                                )
                                OutlinedTextField(
                                    value = bouncerNetworkName,
                                    onValueChange = { bouncerNetworkName = it },
                                    label = { Text(stringResource(R.string.network_bouncer_network_label)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                                )
                                AnimatedVisibility(
                                    visible = bouncerKind == com.boxlabs.hexdroid.BouncerKind.SOJU
                                          || bouncerKind == com.boxlabs.hexdroid.BouncerKind.ZNC
                                ) {
                                    OutlinedTextField(
                                        value = bouncerClientId,
                                        onValueChange = { bouncerClientId = it },
                                        label = { Text(stringResource(R.string.network_bouncer_clientid_label)) },
                                        supportingText = { Text(stringResource(R.string.network_bouncer_clientid_help)) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false)
                                    )
                                }
                                // How ZNC's playback module is used.
                                AnimatedVisibility(visible = bouncerKind == com.boxlabs.hexdroid.BouncerKind.ZNC) {
                                    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                        val playbackText = stringResource(when (zncPlayback) {
                                            com.boxlabs.hexdroid.ZncPlayback.OFF -> R.string.network_znc_playback_off
                                            com.boxlabs.hexdroid.ZncPlayback.MISSED -> R.string.network_znc_playback_missed
                                            com.boxlabs.hexdroid.ZncPlayback.ALL -> R.string.network_znc_playback_all
                                        })
                                        ExposedDropdownMenuBox(
                                            expanded = zncPlaybackExpanded,
                                            onExpandedChange = { zncPlaybackExpanded = it }
                                        ) {
                                            Box(Modifier.dropdownSemantics(stringResource(R.string.network_znc_playback_label), playbackText, zncPlaybackExpanded) { zncPlaybackExpanded = !zncPlaybackExpanded }) {
                                                OutlinedTextField(
                                                    value = playbackText,
                                                    onValueChange = {},
                                                    readOnly = true,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                                        .dpadActivate { zncPlaybackExpanded = !zncPlaybackExpanded },
                                                    label = { Text(stringResource(R.string.network_znc_playback_label)) },
                                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = zncPlaybackExpanded) }
                                                )
                                            }
                                            ExposedDropdownMenu(
                                                expanded = zncPlaybackExpanded,
                                                onDismissRequest = { zncPlaybackExpanded = false }
                                            ) {
                                                listOf(
                                                    com.boxlabs.hexdroid.ZncPlayback.MISSED to R.string.network_znc_playback_missed,
                                                    com.boxlabs.hexdroid.ZncPlayback.ALL to R.string.network_znc_playback_all,
                                                    com.boxlabs.hexdroid.ZncPlayback.OFF to R.string.network_znc_playback_off,
                                                ).forEach { (mode, labelRes) ->
                                                    ChoiceMenuItem(
                                                        text = { Text(stringResource(labelRes)) },
                                                        selected = zncPlayback == mode,
                                                        onClick = {
                                                            zncPlayback = mode
                                                            zncPlaybackExpanded = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            stringResource(R.string.network_znc_playback_help),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        AnimatedVisibility(visible = zncPlayback != com.boxlabs.hexdroid.ZncPlayback.OFF) {
                                            Row(
                                                Modifier.fillMaxWidth().padding(top = 8.dp).focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = zncClearAfterPlayback, role = Role.Switch, onValueChange = { zncClearAfterPlayback = it }),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(stringResource(R.string.network_znc_clear_label))
                                                    Text(
                                                        stringResource(R.string.network_znc_clear_desc),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Switch(checked = zncClearAfterPlayback, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            CardSection(stringResource(R.string.network_section_identity), visible = shown(NetEditSection.IDENTITY)) {
                OutlinedTextField(
                    value = nick,
                    onValueChange = { nick = it },
                    label = { Text(stringResource(R.string.network_nickname_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false),
                )
                OutlinedTextField(
                    value = altNick,
                    onValueChange = { altNick = it },
                    label = { Text(stringResource(R.string.network_alt_nick_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false),
                )
                // Username (ident) is the IRC USER command's third field. for direct IRCd
                // connections this is the local "ident" name. For bouncer profiles the
                // bouncer-account login serves a completely different role (auth identity,
                // not local-user-name) so we move that input into the Bouncer section
                // below to avoid two fields fighting for the same conceptual slot. When
                // [isBouncer] is on the field is hidden here and the Bouncer section
                // exposes the same underlying state via a clearly-labeled "Username" field.
                AnimatedVisibility(visible = !isBouncer) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(stringResource(R.string.network_username_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false),
                    )
                }
                OutlinedTextField(
                    value = realname,
                    onValueChange = { realname = it },
                    label = { Text(stringResource(R.string.network_realname_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
            }

            CardSection(stringResource(R.string.network_section_autoconnect), visible = shown(NetEditSection.AUTOCONNECT)) {
                Row(
                    Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = autoConnect, role = Role.Switch, onValueChange = { autoConnect = it }),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.network_auto_connect_label))
                    Switch(checked = autoConnect, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                }
                Row(
                    Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = showInSidebar, role = Role.Switch, onValueChange = { showInSidebar = it }),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.network_show_in_switcher_label))
                    Switch(checked = showInSidebar, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                }
                Row(
                    Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = autoReconnect, role = Role.Switch, onValueChange = { autoReconnect = it }),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.network_auto_reconnect_label))
                    Switch(checked = autoReconnect, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                }
                var showServerPassword by remember { mutableStateOf(false) }
                OutlinedTextField(
                    value = serverPassword,
                    visualTransformation = secretTransformation(showServerPassword, serverPassword),
                    trailingIcon = { SecretToggle(showServerPassword) { showServerPassword = it } },
                    onValueChange = { serverPassword = it },
                    label = { Text(stringResource(R.string.network_server_password_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().secretField(showServerPassword),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                )
            }

            CardSection(stringResource(R.string.network_section_sasl), visible = shown(NetEditSection.SASL)) {
                Row(
                    Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = saslEnabled, role = Role.Switch, onValueChange = { saslEnabled = it }),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.network_enable_sasl))
                    Switch(checked = saslEnabled, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                }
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
                        var mechExpanded by remember { mutableStateOf(false) }
                        val mechText = mechLabels[saslMechanism] ?: saslMechanism.name
                        ExposedDropdownMenuBox(mechExpanded, { mechExpanded = it }) {
                            Box(Modifier.dropdownSemantics(stringResource(R.string.network_sasl_mechanism_label), mechText, mechExpanded) { mechExpanded = !mechExpanded }) {
                                OutlinedTextField(
                                    value = mechText,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(stringResource(R.string.network_sasl_mechanism_label)) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = mechExpanded) },
                                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth().dpadActivate { mechExpanded = !mechExpanded }
                                )
                            }
                            ExposedDropdownMenu(mechExpanded, { mechExpanded = false }) {
                                SaslMechanism.entries.forEach { mech ->
                                    ChoiceMenuItem(
                                        text = { Text(mechLabels[mech] ?: mech.name) },
                                        selected = saslMechanism == mech,
                                        onClick = { saslMechanism = mech; mechExpanded = false }
                                    )
                                }
                            }
                        }

                        if (saslMechanism == SaslMechanism.ECDSA_NIST256P_CHALLENGE) {
                            OutlinedTextField(
                                value = saslAuthcid,
                                onValueChange = { saslAuthcid = it },
                                label = { Text(stringResource(R.string.network_sasl_username_label)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false)
                            )
                            EcdsaKeyPanel(n0.id)
                        } else if (saslMechanism != SaslMechanism.EXTERNAL) {
                            OutlinedTextField(
                                value = saslAuthcid,
                                onValueChange = { saslAuthcid = it },
                                label = { Text(stringResource(R.string.network_sasl_username_label)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false)
                            )
                            var showSaslPassword by remember { mutableStateOf(false) }
                            OutlinedTextField(
                                value = saslPassword,
                                visualTransformation = secretTransformation(showSaslPassword, saslPassword),
                                trailingIcon = { SecretToggle(showSaslPassword) { showSaslPassword = it } },
                                onValueChange = { saslPassword = it },
                                label = { Text(stringResource(R.string.network_sasl_password_label)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().secretField(showSaslPassword),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false)
                            )
                        } else {
                            Text(
                                stringResource(R.string.network_sasl_external_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = tls && shown(NetEditSection.TLS_CERT)) {
                CardSection(stringResource(R.string.network_section_tls_cert)) {
                    val activeLabel = when {
                        pendingPemLabel != null -> pendingPemLabel
                        pendingCertLabel != null -> pendingCertLabel
                        tlsClientCertLabel.isNotBlank() -> tlsClientCertLabel
                        else -> null
                    }

                    // The network's own certificate, used when none is imported.
                    if (activeLabel == null) {
                        Row(
                            Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = autoClientCert, role = Role.Switch, onValueChange = { autoClientCert = it }),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(stringResource(R.string.netcert_title))
                                Text(
                                    stringResource(R.string.netcert_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = autoClientCert,
                                onCheckedChange = null,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            )
                        }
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
                                OutlinedButton(
                                    onClick = {
                                        val sent = onAddCertToServices(n0.id, fp, service)
                                        Toast.makeText(
                                            ctx,
                                            if (sent) res.getString(R.string.netcert_add_sent, service)
                                            else res.getString(R.string.netcert_not_connected),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    },
                                    modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                                ) { Text(stringResource(R.string.netcert_add_nickserv, service)) }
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
                            modifier = Modifier.announcedError(clientCertUiError!!))
                    }

                    ExposedDropdownMenuBox(
                        expanded = certFormatExpanded,
                        onExpandedChange = { certFormatExpanded = it },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val label = when (certFormat) {
                            ClientCertFormat.PEM_BUNDLE -> stringResource(R.string.netedit_cert_pem)
                            ClientCertFormat.CERT_AND_KEY -> stringResource(R.string.netedit_cert_crtkey)
                            ClientCertFormat.PKCS12 -> "PKCS#12 (.p12/.pfx)"
                        }
                        Box(Modifier.dropdownSemantics(stringResource(R.string.network_cert_format_label), label, certFormatExpanded) { certFormatExpanded = !certFormatExpanded }) {
                            OutlinedTextField(
                                value = label,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.network_cert_format_label)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = certFormatExpanded) },
                                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth().dpadActivate { certFormatExpanded = !certFormatExpanded }
                            )
                        }
                        ExposedDropdownMenu(
                            expanded = certFormatExpanded,
                            onDismissRequest = { certFormatExpanded = false }
                        ) {
                            ChoiceMenuItem(
                                text = { Text(stringResource(R.string.network_cert_format_pem)) },
                                selected = certFormat == ClientCertFormat.PEM_BUNDLE,
                                onClick = {
                                    certFormat = ClientCertFormat.PEM_BUNDLE
                                    clearPendingCertSelection()
                                    certFormatExpanded = false
                                }
                            )
                            ChoiceMenuItem(
                                text = { Text(stringResource(R.string.network_cert_format_crt_key)) },
                                selected = certFormat == ClientCertFormat.CERT_AND_KEY,
                                onClick = {
                                    certFormat = ClientCertFormat.CERT_AND_KEY
                                    clearPendingCertSelection()
                                    certFormatExpanded = false
                                }
                            )
                            ChoiceMenuItem(
                                text = { Text(stringResource(R.string.network_cert_format_p12)) },
                                selected = certFormat == ClientCertFormat.PKCS12,
                                onClick = {
                                    certFormat = ClientCertFormat.PKCS12
                                    clearPendingCertSelection()
                                    certFormatExpanded = false
                                }
                            )
                        }
                    }

                    when (certFormat) {
                        ClientCertFormat.PEM_BUNDLE -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { pickPem.launchPicker(ctx, arrayOf("*/*")) }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                    Text(if (pendingPemUri == null) stringResource(R.string.network_cert_choose_pem) else stringResource(R.string.network_cert_replace_pem))
                                }
                                OutlinedButton(
                                    modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                                    enabled = pendingPemUri != null,
                                    onClick = {
                                        pendingPemUri = null
                                        pendingPemLabel = null
                                        pendingKeyPassword = ""
                                        clientCertUiError = null
                                    }
                                ) { Text(stringResource(R.string.network_clear)) }
                            }
                            Text(stringResource(R.string.network_cert_pem_hint), style = MaterialTheme.typography.bodySmall)
                        }
                        ClientCertFormat.CERT_AND_KEY -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { pickCrt.launchPicker(ctx, arrayOf("*/*")) }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                    Text(if (pendingCertUri == null) stringResource(R.string.network_cert_choose_crt) else stringResource(R.string.network_cert_replace_crt))
                                }
                                Button(onClick = { pickKey.launchPicker(ctx, arrayOf("*/*")) }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                    Text(if (pendingKeyUri == null) stringResource(R.string.network_cert_choose_key) else stringResource(R.string.network_cert_replace_key))
                                }
                            }
                            val certName = pendingCertLabel?.let { stringResource(R.string.network_cert_label, it) }
                            val keyName = pendingKeyLabel?.let { stringResource(R.string.network_key_label, it) }
                            if (certName != null) Text(certName, style = MaterialTheme.typography.bodySmall)
                            if (keyName != null) Text(keyName, style = MaterialTheme.typography.bodySmall)
                        }
                        ClientCertFormat.PKCS12 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { pickPem.launchPicker(ctx, arrayOf("*/*")) }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                    Text(if (pendingPemUri == null) stringResource(R.string.network_cert_choose_p12) else stringResource(R.string.network_cert_replace_p12))
                                }
                                OutlinedButton(
                                    modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                                    enabled = pendingPemUri != null,
                                    onClick = {
                                        pendingPemUri = null
                                        pendingPemLabel = null
                                        pendingKeyPassword = ""
                                        clientCertUiError = null
                                    }
                                ) { Text(stringResource(R.string.network_clear)) }
                            }
                            if (pendingPemLabel != null) Text(
                                stringResource(R.string.network_cert_label, pendingPemLabel!!),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(stringResource(R.string.network_cert_p12_hint), style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    OutlinedTextField(
                        value = pendingKeyPassword,
                        onValueChange = { pendingKeyPassword = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.network_key_password_label)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                            enabled = (tlsClientCertId != null) || (activeLabel != null),
                            onClick = {
                                clearPendingCertSelection()
                                tlsClientCertLabel = ""
                                removeClientCert = true
                            }
                        ) { Text(stringResource(R.string.ignore_remove)) }
                        OutlinedButton(
                            modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                            enabled = removeClientCert,
                            onClick = {
                                removeClientCert = false
                                clientCertUiError = null
                            }
                        ) { Text(stringResource(R.string.network_undo_remove)) }
                    }
                }
            }
			
            CardSection(stringResource(R.string.network_section_autojoin), visible = shown(NetEditSection.AUTOJOIN)) {
                Text(
                    stringResource(R.string.network_autojoin_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = autoJoinText,
                    onValueChange = { autoJoinText = it },
                    label = { Text(stringResource(R.string.network_section_autojoin)) },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            CardSection(stringResource(R.string.network_section_postcmds), visible = shown(NetEditSection.POSTCMDS)) {
                OutlinedTextField(
                    value = postDelayText,
                    onValueChange = { postDelayText = it.filter { c -> c.isDigit() } },
                    label = { Text(stringResource(R.string.network_command_delay_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = {
                        Text(stringResource(R.string.network_command_delay_desc))
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = KeyboardType.Number),
                )

                OutlinedTextField(
                    value = serviceAuthCommand,
                    onValueChange = { serviceAuthCommand = it },
                    label = { Text(stringResource(R.string.network_service_auth_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = {
                        Text(stringResource(R.string.network_service_auth_hint))
                    }
                )

                Text(
                    stringResource(R.string.network_postcmds_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = autoCommandsText,
                    onValueChange = { autoCommandsText = it },
                    label = { Text(stringResource(R.string.network_section_postcmds)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = {
                        Text(stringResource(R.string.network_commands_hint))
                    }
                )
            }

            CardSection(stringResource(R.string.network_section_proxy), visible = shown(NetEditSection.PROXY)) {
                // Proxy type selector. SOCKS5 is the right pick for Tor (Orbot) and for any
                // modern proxy; SOCKS4a is offered for legacy proxies. Both resolve the
                // destination host at the proxy (remote DNS), which is what lets `.onion`
                // hosts work and stops the IRC server hostname leaking to the local resolver.
                val proxyTypeText = stringResource(when (proxyType) {
                    ProxyType.NONE -> R.string.network_proxy_type_none
                    ProxyType.SOCKS5 -> R.string.network_proxy_type_socks5
                    ProxyType.SOCKS4A -> R.string.network_proxy_type_socks4a
                })
                ExposedDropdownMenuBox(
                    expanded = proxyTypeExpanded,
                    onExpandedChange = { proxyTypeExpanded = it }
                ) {
                    Box(Modifier.dropdownSemantics(stringResource(R.string.network_proxy_type_label), proxyTypeText, proxyTypeExpanded) { proxyTypeExpanded = !proxyTypeExpanded }) {
                        OutlinedTextField(
                            value = proxyTypeText,
                            onValueChange = {},
                            readOnly = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .dpadActivate { proxyTypeExpanded = !proxyTypeExpanded },
                            label = { Text(stringResource(R.string.network_proxy_type_label)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = proxyTypeExpanded) }
                        )
                    }
                    ExposedDropdownMenu(
                        expanded = proxyTypeExpanded,
                        onDismissRequest = { proxyTypeExpanded = false }
                    ) {
                        listOf(
                            ProxyType.NONE to R.string.network_proxy_type_none,
                            ProxyType.SOCKS5 to R.string.network_proxy_type_socks5,
                            ProxyType.SOCKS4A to R.string.network_proxy_type_socks4a,
                        ).forEach { (type, labelRes) ->
                            ChoiceMenuItem(
                                text = { Text(stringResource(labelRes)) },
                                selected = proxyType == type,
                                onClick = {
                                    val wasNone = proxyType == ProxyType.NONE
                                    proxyType = type
                                    proxyTypeExpanded = false
                                    proxyPortError = false
                                    // First time a proxy is turned on with empty fields, drop in
                                    // the Tor/Orbot defaults so the common case is one tap.
                                    if (wasNone && type != ProxyType.NONE && proxyHost.isBlank()) {
                                        proxyHost = "127.0.0.1"
                                        proxyPort = ProxyConfig.TOR_ORBOT_PORT.toString()
                                    }
                                }
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = proxyType != ProxyType.NONE) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Quick presets for the two common local Tor SOCKS ports.
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AssistChip(
                                modifier = Modifier.focusHighlight(),
                                onClick = {
                                    proxyType = ProxyType.SOCKS5
                                    proxyHost = "127.0.0.1"
                                    proxyPort = ProxyConfig.TOR_ORBOT_PORT.toString()
                                    proxyPortError = false
                                },
                                label = { Text(stringResource(R.string.network_proxy_preset_orbot)) }
                            )
                            AssistChip(
                                modifier = Modifier.focusHighlight(),
                                onClick = {
                                    proxyType = ProxyType.SOCKS5
                                    proxyHost = "127.0.0.1"
                                    proxyPort = ProxyConfig.TOR_BROWSER_PORT.toString()
                                    proxyPortError = false
                                },
                                label = { Text(stringResource(R.string.network_proxy_preset_tor_browser)) }
                            )
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = proxyHost,
                                onValueChange = { proxyHost = it.trim() },
                                label = { Text(stringResource(R.string.network_proxy_host_label)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, keyboardType = KeyboardType.Uri)
                            )
                            OutlinedTextField(
                                value = proxyPort,
                                onValueChange = {
                                    proxyPort = it.filter { c -> c.isDigit() }
                                    proxyPortError = false
                                },
                                label = { Text(stringResource(R.string.network_proxy_port_label)) },
                                singleLine = true,
                                isError = proxyPortError,
                                supportingText = if (proxyPortError) {
                                    { Text(stringResource(R.string.netedit_port_range), modifier = Modifier.announcedError(stringResource(R.string.netedit_port_range))) }
                                } else null,
                                // A share of the row, not a fixed width, so large text and the range
                                // error still fit.
                                modifier = Modifier.weight(0.5f).focusRequester(proxyPortFocus),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, keyboardType = KeyboardType.Number)
                            )
                        }

                        // RFC 1929 user/pass auth applies to SOCKS5 only. For SOCKS4a the
                        // username is sent as the USERID field and the password is ignored.
                        OutlinedTextField(
                            value = proxyUsername,
                            onValueChange = { proxyUsername = it },
                            label = { Text(stringResource(R.string.network_proxy_username_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false)
                        )
                        AnimatedVisibility(visible = proxyType == ProxyType.SOCKS5) {
                            var showProxyPassword by remember { mutableStateOf(false) }
                            OutlinedTextField(
                                value = proxyPassword,
                                visualTransformation = secretTransformation(showProxyPassword, proxyPassword),
                                trailingIcon = { SecretToggle(showProxyPassword) { showProxyPassword = it } },
                                onValueChange = { proxyPassword = it },
                                label = { Text(stringResource(R.string.network_proxy_password_label)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().secretField(showProxyPassword),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false)
                            )
                        }

                        Text(
                            stringResource(R.string.network_proxy_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            CardSection(stringResource(R.string.network_section_encoding), visible = shown(NetEditSection.ENCODING)) {
                val encodingText = EncodingHelper.ENCODING_DISPLAY_NAMES[encoding] ?: encoding
                ExposedDropdownMenuBox(
                    expanded = encodingExpanded,
                    onExpandedChange = { encodingExpanded = it }
                ) {
                    Box(Modifier.dropdownSemantics(stringResource(R.string.network_encoding_label), encodingText, encodingExpanded) { encodingExpanded = !encodingExpanded }) {
                        OutlinedTextField(
                            value = encodingText,
                            onValueChange = {},
                            readOnly = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .dpadActivate { encodingExpanded = !encodingExpanded },
                            label = { Text(stringResource(R.string.network_encoding_label)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = encodingExpanded) }
                        )
                    }
                    ExposedDropdownMenu(
                        expanded = encodingExpanded,
                        onDismissRequest = { encodingExpanded = false }
                    ) {
                        EncodingHelper.ENCODING_DISPLAY_NAMES.forEach { (key, label) ->
                            ChoiceMenuItem(
                                text = { Text(label) },
                                selected = encoding == key,
                                onClick = {
                                    encoding = key
                                    encodingExpanded = false
                                }
                            )
                        }
                    }
                }
                Text(
                    when (encoding) {
                        "auto" -> stringResource(R.string.network_encoding_auto_desc)
                        "windows-1251" -> stringResource(R.string.network_encoding_cyrillic_desc)
                        "UTF-8" -> stringResource(R.string.network_encoding_utf8_desc)
                        else -> stringResource(R.string.network_encoding_manual_desc)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            CardSection(stringResource(R.string.network_section_notifications), visible = shown(NetEditSection.NOTIFICATIONS)) {
                Row(
                    Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = notifyOnErrors, role = Role.Switch, onValueChange = { notifyOnErrors = it }),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(stringResource(R.string.network_notify_errors_label))
                        Text(
                            stringResource(R.string.network_notify_errors_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = notifyOnErrors, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
                }

                Text(
                    stringResource(R.string.network_highlight_ignore_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = highlightIgnoreText,
                    onValueChange = { highlightIgnoreText = it },
                    label = { Text(stringResource(R.string.network_highlight_ignore_label)) },
                    placeholder = { Text(stringResource(R.string.network_highlight_ignore_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            }

            CardSection(stringResource(R.string.network_section_ircv3), visible = shown(NetEditSection.IRCV3)) {
                Row(
                    Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = showAdvancedCaps, role = Role.Switch, onValueChange = { showAdvancedCaps = it }),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.network_edit_advanced_caps))
                    Switch(
                        checked = showAdvancedCaps,
                        onCheckedChange = null,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }

                AnimatedVisibility(visible = showAdvancedCaps) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CapSwitch("message-tags", capMessageTags) { capMessageTags = it }
                        CapSwitch("server-time", capServerTime) { capServerTime = it }
                        CapSwitch("echo-message", capEcho) { capEcho = it }
                        CapSwitch("labeled-response", capLabeled) { capLabeled = it }
                        CapSwitch("batch", capBatch) { capBatch = it }
                        // Not a capability: whether to honour the server's UTF8ONLY (005) token.
                        CapSwitch("UTF8ONLY (005)", capUtf8Only) { capUtf8Only = it }

                        HorizontalDivider(Modifier.padding(vertical = 8.dp))

                        CapSwitch("account-notify", capAccountNotify) { capAccountNotify = it }
                        CapSwitch("away-notify", capAwayNotify) { capAwayNotify = it }
                        CapSwitch("chghost", capChghost) { capChghost = it }
                        CapSwitch("extended-join", capExtendedJoin) { capExtendedJoin = it }
                        CapSwitch("invite-notify", capInviteNotify) { capInviteNotify = it }
                        CapSwitch("multi-prefix", capMultiPrefix) { capMultiPrefix = it }
                        CapSwitch("userhost-in-names", capUserhostInNames) { capUserhostInNames = it }
                        CapSwitch("setname", capSetname) { capSetname = it }

                        HorizontalDivider(Modifier.padding(vertical = 8.dp))

                        CapSwitch("draft/chathistory", capDraftHistory, alias = "chathistory") { capDraftHistory = it }
                        CapSwitch("draft/event-playback", capDraftPlayback) { capDraftPlayback = it }
                        CapSwitch("draft/relaymsg", capDraftRelaymsg) { capDraftRelaymsg = it }
                        CapSwitch("draft/read-marker", capDraftReadMarker) { capDraftReadMarker = it }
                        CapSwitch("draft/multiline", capMultiline, alias = "multiline") { capMultiline = it }
                        CapSwitch("draft/channel-rename", capChannelRename) { capChannelRename = it }
                        CapSwitch("draft/extended-monitor", capExtendedMonitor, alias = "extended-monitor") { capExtendedMonitor = it }
                        CapSwitch("draft/message-redaction", capMessageRedaction, alias = "message-redaction") { capMessageRedaction = it }
                        CapSwitch("draft/account-registration", capAccountRegistration) { capAccountRegistration = it }
                        CapSwitch("draft/extended-isupport", capExtendedIsupport) { capExtendedIsupport = it }
                        CapSwitch("draft/metadata-2", capMetadata2) { capMetadata2 = it }
                        CapSwitch("draft/no-implicit-names", capNoImplicitNames, alias = "no-implicit-names") { capNoImplicitNames = it }
                        CapSwitch("soju.im/FILEHOST uploads", capFilehostUploads) { capFilehostUploads = it }

                        HorizontalDivider(Modifier.padding(vertical = 8.dp))

                        CapSwitch("account-tag", capAccountTag) { capAccountTag = it }
                        CapSwitch("typing", capTypingIndicator) { capTypingIndicator = it }
                        CapSwitch("standard-replies", capStandardReplies, alias = "draft/standard-replies") { capStandardReplies = it }
                        CapSwitch("pre-away", capPreAway, alias = "draft/pre-away") { capPreAway = it }
                        CapSwitch("WHOX (005)", capWhox) { capWhox = it }

                        if (isBouncer) {
                            HorizontalDivider(Modifier.padding(vertical = 8.dp))
                            Text(
                                stringResource(R.string.network_edit_bouncer_caps),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            CapSwitch("soju.im/read", capSojuRead) { capSojuRead = it }
                            CapSwitch("soju.im/no-implicit-names", capSojuNoImplicitNames) { capSojuNoImplicitNames = it }
                        }
                    }
                }

                if (!showAdvancedCaps) {
                    Text(
                        stringResource(R.string.network_edit_caps_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

                    Spacer(Modifier.height(32.dp))
                }
                }
            }
        }
    }
}

@Composable
private fun CapSwitch(
    label: String,
    checked: Boolean,
    alias: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(label)
            if (alias != null) {
                Text(
                    stringResource(R.string.network_edit_cap_also, alias),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
    }
}

/**
 * Titled card holding one group of fields. Renders nothing when [visible] is false,
 * which is how the editor shows a single section at a time.
 */
@Composable
private fun CardSection(
    title: String,
    visible: Boolean = true,
    content: @Composable () -> Unit
) {
    if (!visible) return
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            content()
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
            runCatching { com.boxlabs.hexdroid.SaslEcdsaKeys.ensure(networkId) }
            com.boxlabs.hexdroid.SaslEcdsaKeys.publicKey(networkId)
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
        OutlinedButton(
            onClick = {
                val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("NickServ", "/msg NickServ SET PUBKEY $key"))
            },
            modifier = Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(50)),
        ) { Text(stringResource(R.string.netedit_ecdsa_copy)) }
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
    onSetUp: (com.boxlabs.hexdroid.ZncPushMode) -> Unit,
    onShowCommands: (com.boxlabs.hexdroid.ZncPushMode) -> Unit,
) {
    var mode by rememberSaveable {
        mutableStateOf(if (recommendAccount) com.boxlabs.hexdroid.ZncPushMode.USER else com.boxlabs.hexdroid.ZncPushMode.NETWORK)
    }
    val accountLabel = stringResource(R.string.network_znc_push_mode_user)
    val choices = listOf(
        Triple(com.boxlabs.hexdroid.ZncPushMode.NETWORK, stringResource(R.string.network_znc_push_mode_network), stringResource(R.string.network_znc_push_mode_network_desc)),
        Triple(com.boxlabs.hexdroid.ZncPushMode.USER,
            if (recommendAccount) stringResource(R.string.network_znc_push_recommended, accountLabel) else accountLabel,
            stringResource(R.string.network_znc_push_mode_user_desc)),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.network_znc_push)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.network_znc_push_dialog_note))
                Column(Modifier.selectableGroup()) {
                    choices.forEach { (value, label, desc) ->
                        Row(
                            Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp))
                                .selectable(selected = mode == value, role = Role.RadioButton) { mode = value }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = mode == value, onClick = null)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(label)
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSetUp(mode) }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                Text(stringResource(R.string.network_znc_push_start))
            }
        },
        dismissButton = {
            Row {
                // The same steps, to send by hand, for a ZNC that answers in another language.
                TextButton(onClick = { onShowCommands(mode) }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.network_znc_push_show_commands))
                }
                TextButton(onClick = onDismiss, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        },
    )
}
