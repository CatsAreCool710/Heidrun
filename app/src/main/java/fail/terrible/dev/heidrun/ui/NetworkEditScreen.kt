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
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.ClientCertDraft
import fail.terrible.dev.heidrun.ClientCertFormat
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.connection.ProxyType
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.announced
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.pageKeyScroll
import fail.terrible.dev.heidrun.ui.kit.tvInitialFocus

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
    onTrustFirstCert: (networkId: String) -> Unit = {},
    /** Change which certificates this network trusts, leaving the editor open with what's typed. */
    onChangeTrust: (networkId: String, change: fail.terrible.dev.heidrun.TrustChange) -> Unit = { _, _ -> },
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
    onSetUpZncPush: (networkId: String, mode: fail.terrible.dev.heidrun.ZncPushMode) -> Unit = { _, _ -> },
    onShowZncPushCommands: (networkId: String, mode: fail.terrible.dev.heidrun.ZncPushMode) -> Unit = { _, _ -> },
    /** ZNC push: "check", "test" or "off" for this network. */
    onZncPushTool: (networkId: String, tool: String) -> Unit = { _, _ -> },
    /** Pin this phone's certificate on soju for SASL EXTERNAL. */
    onPinSojuCert: (networkId: String) -> Unit = {},
    /** /clientcert's argument for this network: list, or delete for this phone's. */
    onSojuCertCommand: (networkId: String, arg: String) -> Unit = { _, _ -> },
    /** A new Off-the-Record key for this network, ending its conversations. */
    onNewOtrKey: (networkId: String) -> Unit = {},
    /** Where passwords, channel keys and commands typed here are held in memory: the view model's. */
    heldSecrets: NetworkEditSecrets = remember { NetworkEditSecrets() },
) {
    val n0 = state.editingNetwork ?: run {
        Text(stringResource(R.string.network_no_network_selected))
        return
    }

    // Kept when Android ends Heidrun with the editor open, all but the passwords (see kept), which
    // are held in memory, so the editor made again within the run has them too.
    val stored = state.networks.any { it.id == n0.id }
    val f = rememberSaveable(n0.id, saver = networkEditFormSaver(n0, stored, heldSecrets)) { NetworkEditForm(n0) }
    // The network as the form was made from it, to tell what was changed here from what changed
    // elsewhere meanwhile.
    val opened = remember(n0.id) { n0 }
    // These follow the stored value when it changes, such as a password saved after registering;
    // only a change, so what the form was brought back with stays.
    FollowStored(f, n0.tlsClientCertId) { f.tlsClientCertLabel = n0.tlsClientCertLabel ?: "" }
    FollowStored(f, n0.serverPassword) { f.serverPassword = n0.serverPassword ?: "" }
    FollowStored(f, n0.proxyPassword) { f.proxyPassword = n0.proxyPassword ?: "" }
    FollowStored(f, n0.saslPassword) { f.saslPassword = n0.saslPassword ?: "" }
    FollowStored(f, n0.nickServPassword) { f.nickServPassword = n0.nickServPassword ?: "" }

    var port by f::port
    var portError by f::portError
    var tls by f::tls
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
    var proxyType by f::proxyType
    var proxyPort by f::proxyPort
    var proxyPortError by f::proxyPortError

    val ctx = LocalContext.current
    val res = LocalResources.current
    fun queryDisplayName(uri: Uri): String? {
        val cr = ctx.contentResolver
        return cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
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

    // Leaving without saving asks first when something was changed. It's compared as Save would
    // write it against a fresh form of the saved network, so a field Save tidies up isn't a change.
    val defaultName = stringResource(R.string.network_default_name)
    var confirmDiscard by remember { mutableStateOf(false) }
    fun hasChanges(): Boolean =
        f.port != n0.port.toString() || f.pendingPemUri != null || f.pendingCertUri != null ||
            f.pendingKeyUri != null || f.removeClientCert ||
            runCatching { f.toProfile(n0, n0.port, defaultName) != NetworkEditForm(n0).toProfile(n0, n0.port, defaultName) }
                .getOrDefault(true)
    fun leave() { if (hasChanges()) confirmDiscard = true else onCancel() }
    BackHandler(enabled = onePage || railLayout || open == null) { leave() }
    if (confirmDiscard) {
        KitDialog(
            title = stringResource(R.string.editor_discard_title),
            onDismiss = { confirmDiscard = false },
            dismissLabel = stringResource(R.string.editor_keep_editing),
            confirm = DialogAction(stringResource(R.string.editor_discard), destructive = true) { confirmDiscard = false; onCancel() },
        ) {
            Text(stringResource(R.string.editor_discard_body, f.name.ifBlank { n0.name }))
        }
    }

    val screenTitle = if (!onePage && !railLayout && section != null) stringResource(section.titleRes)
        else stringResource(R.string.network_edit_title)
    // The pane title has the screen reader say which screen or section opened.
    Scaffold(
        modifier = Modifier.semantics { paneTitle = screenTitle },
        topBar = {
            TopAppBar(
                title = {
                    Heading(screenTitle, style = androidx.compose.material3.LocalTextStyle.current, fontWeight = null)
                },
                navigationIcon = {
                    // In a section it goes back to the list of sections, so it's read as Back, as in
                    // Settings; on the list it leaves the editor without saving, so it's Cancel.
                    val inSection = !onePage && !railLayout && open != null
                    IconButton(
                        onClick = { if (inSection) picked = null else leave() },
                        modifier = Modifier.tvInitialFocus().focusHighlight(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(if (inSection) R.string.back else R.string.cancel))
                    }
                },
                actions = {
                    OnePageToggle(onePage = onePage, onToggle = onToggleOnePage)
                    KitButton(label = stringResource(R.string.save), onClick = {
                        val p = port.filter { it.isDigit() }.toIntOrNull() ?: 0
                        // validate port is in the legal TCP range before saving.
                        if (p !in 1..65535) {
                            portError = true
                            showError(NetEditSection.CONNECTION, portFocus)
                            return@KitButton
                        }
                        portError = false

                        // Validate the proxy port too, but only when a proxy is actually
                        // selected; an unused/blank port on a disabled proxy mustn't block save.
                        if (proxyType != ProxyType.NONE) {
                            val pp = proxyPort.filter { it.isDigit() }.toIntOrNull() ?: 0
                            if (pp !in 1..65535) {
                                proxyPortError = true
                                showError(NetEditSection.PROXY, proxyPortFocus)
                                return@KitButton
                            }
                        }
                        proxyPortError = false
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
                                    return@KitButton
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

                        // Saved over the network as it's saved now, not as it was when the editor
                        // opened, so a change made meanwhile, such as someone added to the notify
                        // list or SASL turned on after registering, isn't undone.
                        val now = state.networks.firstOrNull { it.id == n0.id }
                        onSave(
                            f.toProfile(now ?: n0, p, defaultName)
                                .overChangesSince(NetworkEditForm(opened).toProfile(opened, opened.port, defaultName), now),
                            certDraft,
                            removeClientCert
                        )
                    }, style = ButtonStyle.FILLED)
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
            // Passwords, channel keys and commands typed before Android ended Heidrun weren't
            // kept: said once, and shown until each is typed again.
            val toTypeAgain = f.passwordsToTypeAgain(n0, stored)
            if (toTypeAgain.isNotEmpty()) {
                val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                val names = toTypeAgain.map { stringResource(it.titleRes) }
                val notice = stringResource(
                    R.string.network_passwords_not_kept,
                    android.icu.text.ListFormatter.getInstance(locale).format(names),
                )
                Text(
                    notice,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                val feedback = fail.terrible.dev.heidrun.ui.kit.LocalFeedback.current
                LaunchedEffect(f) {
                    if (f.passwordsLostSaid) return@LaunchedEffect
                    // After the screen's own title, which the screen reader reads as it opens.
                    kotlinx.coroutines.delay(400)
                    feedback(notice)
                    f.passwordsLostSaid = true
                }
            }
            state.networkEditError?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    // Read out when saving fails, so Save doesn't seem to do nothing.
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).announced(it)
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


            ConnectionSection(
                f,
                visible = shown(NetEditSection.CONNECTION),
                state = state,
                onTrustFirstCert = onTrustFirstCert,
                onChangeTrust = onChangeTrust,
                stsPolicyActive = stsPolicyActive,
                onClearStsPolicy = onClearStsPolicy,
                onSetAlwaysOn = onSetAlwaysOn,
                onSetUpZncPush = onSetUpZncPush,
                onShowZncPushCommands = onShowZncPushCommands,
                onZncPushTool = onZncPushTool,
                onPinSojuCert = onPinSojuCert,
                onSojuCertCommand = onSojuCertCommand,
                n0 = n0,
                portFocus = portFocus,
            )
            IdentitySection(
                f,
                visible = shown(NetEditSection.IDENTITY),
                state = state,
                // Only for a saved network: one being added gets its own key when it's first used.
                onNewOtrKey = if (state.networks.any { it.id == n0.id }) { { onNewOtrKey(n0.id) } } else null,
            )
            AutoconnectSection(f, visible = shown(NetEditSection.AUTOCONNECT))
            SaslSection(f, visible = shown(NetEditSection.SASL), n0 = n0)
            TlsCertSection(
                f,
                visible = shown(NetEditSection.TLS_CERT),
                state = state,
                onCertFingerprint = onCertFingerprint,
                onAddCertToServices = onAddCertToServices,
                accountServiceFor = accountServiceFor,
                n0 = n0,
                pickPem = pickPem,
                pickCrt = pickCrt,
                pickKey = pickKey,
            )
            AutojoinSection(f, visible = shown(NetEditSection.AUTOJOIN))
            PostCommandsSection(f, visible = shown(NetEditSection.POSTCMDS))
            ProxySection(f, visible = shown(NetEditSection.PROXY), proxyPortFocus = proxyPortFocus)
            EncodingSection(f, visible = shown(NetEditSection.ENCODING))
            NotificationsSection(f, visible = shown(NetEditSection.NOTIFICATIONS))
            Ircv3Section(f, visible = shown(NetEditSection.IRCV3))

                    Spacer(Modifier.height(32.dp))
                }
                }
            }
        }
    }
}

/**
 * Runs [apply] when [value], a stored one the form follows, changes while [form] is open; not when
 * it opens, so what the form was made or brought back with stays.
 */
@Composable
private fun FollowStored(form: NetworkEditForm, value: Any?, apply: () -> Unit) {
    val seen = remember(form) { arrayOf(value) }
    LaunchedEffect(form, value) {
        if (seen[0] != value) {
            seen[0] = value
            apply()
        }
    }
}

/**
 * Titled card holding one group of fields. Renders nothing when [visible] is false,
 * which is how the editor shows a single section at a time.
 */
@Composable
internal fun CardSection(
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
            Heading(title, style = MaterialTheme.typography.titleMedium, fontWeight = null)
            content()
        }
    }
}
