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

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heydrun.BouncerKind
import fail.terrible.dev.heydrun.BouncerNetworkDraft
import fail.terrible.dev.heydrun.BouncerUpstreamInfo
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.data.NetworkProfile
import fail.terrible.dev.heydrun.importsUpstream
import fail.terrible.dev.heydrun.toDraft
import fail.terrible.dev.heydrun.ui.kit.ActionsMenuButton
import fail.terrible.dev.heydrun.ui.kit.CheckRow
import fail.terrible.dev.heydrun.ui.kit.ConfirmDialog
import fail.terrible.dev.heydrun.ui.kit.DialogAction
import fail.terrible.dev.heydrun.ui.kit.FieldKind
import fail.terrible.dev.heydrun.ui.kit.Heading
import fail.terrible.dev.heydrun.ui.kit.KitButton
import fail.terrible.dev.heydrun.ui.kit.KitDialog
import fail.terrible.dev.heydrun.ui.kit.KitField
import fail.terrible.dev.heydrun.ui.kit.SwitchRow
import fail.terrible.dev.heydrun.ui.kit.focusHighlight
import fail.terrible.dev.heydrun.ui.kit.rememberRefocus

/** What the bouncer networks section can ask for. Each takes the bouncer profile's id first. */
class BouncerNetworkActions(
    val refresh: (parentNetId: String) -> Unit = {},
    val import: (parentNetId: String, name: String, upstreamId: String) -> Unit = { _, _, _ -> },
    val importAll: (parentNetId: String) -> Unit = {},
    val add: (parentNetId: String, draft: BouncerNetworkDraft, importAfter: Boolean) -> Unit = { _, _, _ -> },
    val edit: (parentNetId: String, upstreamId: String, draft: BouncerNetworkDraft) -> Unit = { _, _, _ -> },
    val delete: (parentNetId: String, upstreamId: String, deleteProfiles: Boolean) -> Unit = { _, _, _ -> },
    /** ZNC: add a network with its server and nick, add a server to one, or delete one. */
    val zncAdd: (parentNetId: String, name: String, host: String, port: Int?, tls: Boolean, password: String?, nick: String?) -> Unit = { _, _, _, _, _, _, _ -> },
    val zncAddServer: (parentNetId: String, name: String, host: String, port: Int?, tls: Boolean, password: String?) -> Unit = { _, _, _, _, _, _ -> },
    val zncDelete: (parentNetId: String, name: String, deleteProfiles: Boolean) -> Unit = { _, _, _ -> },
    /** soju's BouncerServ commands, for what the network attributes can't set. */
    val serv: (parentNetId: String, commands: List<String>) -> Unit = { _, _ -> },
)

/**
 * The upstreams a live soju or ZNC profile's bouncer reports, each with its address, state and
 * any error, and Import or "Imported". soju's networks can also be added, edited and deleted
 * here. An empty list shows a hint to refresh.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BouncerNetworksSection(
    parent: NetworkProfile,
    upstreams: Map<String, BouncerUpstreamInfo>,
    existingProfiles: List<NetworkProfile>,
    actions: BouncerNetworkActions,
    /** soju's networks BouncerServ says are turned off, lowercased; null before it has said. */
    offNames: Set<String>? = null,
) {
    // Stable order: name (blank counts as none), case-folded, then id.
    val sortedUpstreams = upstreams.values.sortedWith(
        compareBy(
            { (it.name?.takeIf { n -> n.isNotBlank() } ?: it.id).lowercase(java.util.Locale.ROOT) },
            { it.id }
        )
    )
    val canManage = parent.bouncerKind == BouncerKind.SOJU
    val canManageZnc = parent.bouncerKind == BouncerKind.ZNC
    var zncAdding by rememberSaveable { mutableStateOf(false) }
    var zncServerFor by rememberSaveable { mutableStateOf<String?>(null) }
    var zncDeleting by rememberSaveable { mutableStateOf<String?>(null) }
    val imported = sortedUpstreams.associate { u -> u.id to existingProfiles.any { it.importsUpstream(parent, u) } }
    val anyToImport = sortedUpstreams.any { !it.name.isNullOrBlank() && imported[it.id] != true }
    // Import all goes once there's nothing left to import; focus then moves to Refresh beside the
    // heading, so a screen reader isn't left on a control that's gone.
    val afterImportAll = rememberRefocus()
    var importAllPressed by remember { mutableStateOf(false) }
    LaunchedEffect(anyToImport) {
        if (!anyToImport && importAllPressed) {
            importAllPressed = false
            afterImportAll.request()
        }
    }

    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var saslName by rememberSaveable { mutableStateOf<String?>(null) }
    var commandsName by rememberSaveable { mutableStateOf<String?>(null) }
    var certName by rememberSaveable { mutableStateOf<String?>(null) }
    var awayName by rememberSaveable { mutableStateOf<String?>(null) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    // A heading, so a screen reader can jump to it on a long network page.
                    Heading(stringResource(R.string.bouncer_networks_section_title))
                    Text(
                        stringResource(R.string.bouncer_networks_section_subtitle, parent.name),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { actions.refresh(parent.id) }, modifier = afterImportAll.target.focusHighlight()) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.bouncer_networks_refresh)
                    )
                }
            }

            if (canManage || canManageZnc || anyToImport) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canManage || canManageZnc) {
                        KitButton(
                            label = stringResource(R.string.bouncer_networks_add),
                            onClick = { if (canManageZnc) zncAdding = true else adding = true },
                            icon = Icons.Default.Add,
                        )
                    }
                    if (canManage) SojuAdminButton { cmds -> actions.serv(parent.id, cmds) }
                    if (anyToImport) {
                        KitButton(label = stringResource(R.string.bouncer_networks_import_all), onClick = { importAllPressed = true; actions.importAll(parent.id) })
                    }
                }
            }

            if (sortedUpstreams.isEmpty()) {
                Text(
                    stringResource(R.string.bouncer_networks_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                sortedUpstreams.forEach { upstream ->
                    // A nameless upstream can't be imported: the name is what the clone binds to.
                    val upstreamName = upstream.name?.takeIf { it.isNotBlank() }
                    BouncerUpstreamRow(
                        upstream = upstream,
                        alreadyImported = imported[upstream.id] == true,
                        canManage = canManage,
                        zncManage = canManageZnc,
                        onZncServer = { zncServerFor = upstreamName },
                        onZncDelete = { zncDeleting = upstreamName },
                        onImport = { if (upstreamName != null) actions.import(parent.id, upstreamName, upstream.id) },
                        onEdit = { editingId = upstream.id },
                        onDelete = { deletingId = upstream.id },
                        onTurn = { on -> upstreamName?.let { actions.serv(parent.id, listOf(fail.terrible.dev.heydrun.sojuEnableCommand(it, on))) } },
                        onSasl = { saslName = upstreamName },
                        onCommands = { commandsName = upstreamName },
                        onCert = { certName = upstreamName },
                        onAway = { awayName = upstreamName },
                        turnedOff = upstreamName?.lowercase(java.util.Locale.ROOT)?.let { n -> offNames?.contains(n) },
                    )
                }
            }
        }
    }

    if (zncAdding) {
        ZncServerDialog(
            networkName = null,
            onConfirm = { name, host, port, tls, pass, nick -> zncAdding = false; actions.zncAdd(parent.id, name, host, port, tls, pass, nick) },
            onDismiss = { zncAdding = false },
        )
    }
    zncServerFor?.let { name ->
        ZncServerDialog(
            networkName = name,
            onConfirm = { _, host, port, tls, pass, _ -> zncServerFor = null; actions.zncAddServer(parent.id, name, host, port, tls, pass) },
            onDismiss = { zncServerFor = null },
        )
    }
    zncDeleting?.let { name ->
        DeleteBouncerNetworkDialog(
            name = name,
            hasProfile = imported[name] == true,
            body = stringResource(R.string.znc_net_delete_body),
            onConfirm = { deleteProfiles -> zncDeleting = null; actions.zncDelete(parent.id, name, deleteProfiles) },
            onDismiss = { zncDeleting = null },
        )
    }
    if (adding) {
        BouncerNetworkDialog(
            upstream = null,
            onConfirm = { draft, importAfter ->
                adding = false
                actions.add(parent.id, draft, importAfter)
            },
            onDismiss = { adding = false },
        )
    }
    editingId?.let { id ->
        val upstream = upstreams[id]
        if (upstream == null) {
            editingId = null
        } else {
            BouncerNetworkDialog(
                upstream = upstream,
                onConfirm = { draft, _ ->
                    editingId = null
                    actions.edit(parent.id, id, draft)
                },
                onDismiss = { editingId = null },
            )
        }
    }
    saslName?.let { name ->
        SojuSaslDialog(
            name = name,
            onSet = { user, pass -> saslName = null; actions.serv(parent.id, listOf(fail.terrible.dev.heydrun.sojuSaslCommand(name, user, pass))) },
            onRemove = { saslName = null; actions.serv(parent.id, listOf(fail.terrible.dev.heydrun.sojuSaslResetCommand(name))) },
            onDismiss = { saslName = null },
        )
    }
    commandsName?.let { name ->
        SojuConnectCommandsDialog(
            name = name,
            onSave = { lines -> commandsName = null; actions.serv(parent.id, listOf(fail.terrible.dev.heydrun.sojuConnectCommandsCommand(name, lines))) },
            onDismiss = { commandsName = null },
        )
    }
    awayName?.let { name ->
        // Off and on side by side after Cancel; soju doesn't say which it is now.
        KitDialog(
            title = stringResource(R.string.bouncer_net_auto_away_title, name),
            onDismiss = { awayName = null },
            secondary = DialogAction(stringResource(R.string.bouncer_net_turn_off)) {
                awayName = null; actions.serv(parent.id, listOf(fail.terrible.dev.heydrun.sojuAutoAwayCommand(name, false)))
            },
            confirm = DialogAction(stringResource(R.string.bouncer_net_turn_on)) {
                awayName = null; actions.serv(parent.id, listOf(fail.terrible.dev.heydrun.sojuAutoAwayCommand(name, true)))
            },
        ) { Text(stringResource(R.string.bouncer_net_auto_away_body, name)) }
    }
    certName?.let { name ->
        // It replaces any certificate soju has for the network.
        ConfirmDialog(
            title = stringResource(R.string.bouncer_net_cert_title, name),
            body = stringResource(R.string.bouncer_net_cert_body, name),
            confirmLabel = stringResource(R.string.bouncer_net_cert_create),
            onConfirm = { certName = null; actions.serv(parent.id, fail.terrible.dev.heydrun.sojuCertCommands(name)) },
            onDismiss = { certName = null },
        )
    }
    deletingId?.let { id ->
        val upstream = upstreams[id]
        if (upstream == null) {
            deletingId = null
        } else {
            DeleteBouncerNetworkDialog(
                name = upstream.name?.takeIf { it.isNotBlank() } ?: upstream.id,
                hasProfile = imported[id] == true,
                onConfirm = { deleteProfiles ->
                    deletingId = null
                    actions.delete(parent.id, id, deleteProfiles)
                },
                onDismiss = { deletingId = null },
            )
        }
    }
}

@Composable
private fun BouncerUpstreamRow(
    upstream: BouncerUpstreamInfo,
    alreadyImported: Boolean,
    canManage: Boolean,
    zncManage: Boolean = false,
    onZncServer: () -> Unit = {},
    onZncDelete: () -> Unit = {},
    onImport: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTurn: (on: Boolean) -> Unit = {},
    onSasl: () -> Unit = {},
    onCommands: () -> Unit = {},
    onCert: () -> Unit = {},
    onAway: () -> Unit = {},
    /** Whether BouncerServ says this network is turned off; null when it hasn't said. */
    turnedOff: Boolean? = null,
) {
    val name = upstream.name?.takeIf { it.isNotBlank() }
    // Import is replaced by "Already imported" once its profile is made; focus moves there then.
    val importedFocus = rememberRefocus()
    var importPressed by remember(upstream.id) { mutableStateOf(false) }
    LaunchedEffect(alreadyImported) {
        if (alreadyImported && importPressed) {
            importPressed = false
            importedFocus.request()
        }
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                name ?: stringResource(R.string.bouncer_networks_unnamed),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BouncerStatePill(state = if (turnedOff == true) "off" else upstream.state)
                val address = upstreamAddress(upstream)
                if (address != null) {
                    Text(
                        address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            upstream.error?.takeIf { it.isNotBlank() }?.let {
                Text(
                    stringResource(R.string.bouncer_networks_error, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (alreadyImported) {
            Text(
                stringResource(R.string.bouncer_networks_already_imported),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = importedFocus.target.focusable(),
            )
        } else {
            // Named for its network, as browsing by controls reads it without the row around it.
            val importLabel = stringResource(R.string.bouncer_networks_import_named, name ?: upstream.id)
            KitButton(label = stringResource(R.string.bouncer_networks_import), onClick = { importPressed = true; onImport() }, enabled = name != null, description = importLabel)
        }
        if (zncManage && name != null) {
            ActionsMenuButton(stringResource(R.string.bouncer_networks_actions, name)) { close ->
                DropdownMenuItem(text = { Text(stringResource(R.string.znc_add_server)) }, onClick = { close(); onZncServer() })
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                    onClick = { close(); onZncDelete() },
                )
            }
        }
        if (canManage) {
            ActionsMenuButton(stringResource(R.string.bouncer_networks_actions, name ?: upstream.id)) { close ->
                // BouncerServ names the network, so these need one.
                if (name != null) {
                    // Off as BouncerServ's status says; before it has, a disconnected one.
                    val off = turnedOff ?: (upstream.state == "disconnected")
                    DropdownMenuItem(
                        text = { Text(stringResource(if (off) R.string.bouncer_net_turn_on else R.string.bouncer_net_turn_off)) },
                        onClick = { close(); onTurn(off) },
                    )
                    DropdownMenuItem(text = { Text(stringResource(R.string.bouncer_net_sasl)) }, onClick = { close(); onSasl() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.bouncer_net_commands)) }, onClick = { close(); onCommands() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.bouncer_net_cert)) }, onClick = { close(); onCert() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.bouncer_net_auto_away)) }, onClick = { close(); onAway() })
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, onClick = { close(); onEdit() })
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                    onClick = { close(); onDelete() },
                )
            }
        }
    }
}

/** "host:port · TLS", or as much of it as the bouncer reported. */
@Composable
private fun upstreamAddress(upstream: BouncerUpstreamInfo): String? {
    val host = upstream.host?.takeIf { it.isNotBlank() } ?: return upstream.server?.takeIf { it.isNotBlank() }
    val hostPort = upstream.port?.let { "$host:$it" } ?: host
    return when (upstream.tls) {
        true -> "$hostPort · " + stringResource(R.string.bouncer_networks_tls)
        false -> "$hostPort · " + stringResource(R.string.bouncer_networks_plaintext)
        null -> hostPort
    }
}

/**
 * Coloured pill for an upstream's connection state: green up, amber working, grey down,
 * neutral unknown. "disconnected" is not shown as an error, since a bouncer detached from an
 * upstream on purpose is normal.
 */
@Composable
private fun BouncerStatePill(state: String?) {
    val (label, bg, fg) = when (state?.lowercase()) {
        "connected" -> Triple(
            stringResource(R.string.bouncer_networks_state_connected),
            Color(0xFF1B5E20),
            Color.White
        )
        "connecting" -> Triple(
            stringResource(R.string.bouncer_networks_state_connecting),
            Color(0xFFF9A825),
            Color.Black
        )
        "off" -> Triple(
            stringResource(R.string.bouncer_networks_state_off),
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        "disconnected" -> Triple(
            stringResource(R.string.bouncer_networks_state_disconnected),
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        else -> Triple(
            stringResource(R.string.bouncer_networks_state_unknown),
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = fg)
    }
}

/**
 * Add a soju upstream network ([upstream] null) or edit one. Blank fields are left to soju's
 * defaults; when editing, a blank password keeps the current one.
 */
@Composable
private fun BouncerNetworkDialog(
    upstream: BouncerUpstreamInfo?,
    onConfirm: (BouncerNetworkDraft, importAfter: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val initial = remember(upstream?.id) { upstream?.toDraft() ?: BouncerNetworkDraft() }
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var host by rememberSaveable { mutableStateOf(initial.host) }
    var port by rememberSaveable { mutableStateOf(initial.port) }
    var tls by rememberSaveable { mutableStateOf(initial.tls) }
    var nickname by rememberSaveable { mutableStateOf(initial.nickname) }
    var username by rememberSaveable { mutableStateOf(initial.username) }
    var realname by rememberSaveable { mutableStateOf(initial.realname) }
    var pass by rememberSaveable { mutableStateOf("") }
    var importAfter by rememberSaveable { mutableStateOf(true) }

    val hostError = host.isBlank()
    val portError = port.isNotBlank() && port.trim().toIntOrNull()?.let { it in 1..65535 } != true
    val adding = upstream == null

    val hostMsg = stringResource(R.string.bouncer_net_host_required)
    val portMsg = stringResource(R.string.bouncer_net_port_invalid)
    KitDialog(
        title = if (upstream == null) stringResource(R.string.bouncer_net_dialog_add_title)
        else stringResource(R.string.bouncer_net_dialog_edit_title, upstream.name ?: upstream.id),
        onDismiss = onDismiss,
        confirm = DialogAction(
            stringResource(if (adding) R.string.bouncer_net_add else R.string.save),
            blockedBy = when {
                hostError -> hostMsg
                portError -> portMsg
                else -> null
            },
        ) {
            onConfirm(
                BouncerNetworkDraft(
                    name = name, host = host, port = port, tls = tls,
                    nickname = nickname, username = username, realname = realname, pass = pass,
                ),
                importAfter,
            )
        },
    ) {
        Text(
            stringResource(R.string.bouncer_net_optional),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        KitField(
            value = host,
            onValueChange = { host = it },
            label = stringResource(R.string.network_host),
            kind = FieldKind.HOST,
            required = true,
            error = if (tried && hostError) hostMsg else null,
        )
        KitField(
            value = port,
            onValueChange = { port = it.filter { c -> c.isDigit() } },
            label = stringResource(R.string.network_port),
            kind = FieldKind.NUMBER,
            error = if (portError) portMsg else null,
            hint = stringResource(R.string.bouncer_net_field_port_hint),
            maxLength = 5,
        )
        SwitchRow(stringResource(R.string.network_use_tls_label), tls, { tls = it })
        KitField(
            value = name,
            onValueChange = { name = it },
            label = stringResource(R.string.network_name),
            hint = stringResource(R.string.bouncer_net_field_name_hint),
        )
        KitField(
            value = nickname,
            onValueChange = { nickname = it },
            label = stringResource(R.string.network_nick),
            kind = FieldKind.IDENTIFIER,
        )
        KitField(
            value = username,
            onValueChange = { username = it },
            label = stringResource(R.string.network_username),
            kind = FieldKind.IDENTIFIER,
        )
        KitField(
            value = realname,
            onValueChange = { realname = it },
            label = stringResource(R.string.network_realname),
        )
        KitField(
            value = pass,
            onValueChange = { pass = it },
            label = stringResource(R.string.network_server_password_label),
            kind = FieldKind.PASSWORD,
            hint = if (!adding) stringResource(R.string.bouncer_net_field_pass_keep) else null,
        )
        if (adding) CheckRow(stringResource(R.string.bouncer_net_import_after), importAfter, { importAfter = it })
    }
}

/** Confirm removing upstream [name] from the bouncer, optionally with the profile imported for it. */
@Composable
private fun DeleteBouncerNetworkDialog(
    name: String,
    hasProfile: Boolean,
    body: String? = null,
    onConfirm: (deleteProfiles: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var alsoProfile by rememberSaveable { mutableStateOf(false) }
    KitDialog(
        title = stringResource(R.string.bouncer_net_delete_title, name),
        onDismiss = onDismiss,
        confirm = DialogAction(stringResource(R.string.delete), destructive = true) { onConfirm(hasProfile && alsoProfile) },
    ) {
        Text(body ?: stringResource(R.string.bouncer_net_delete_body))
        if (hasProfile) CheckRow(stringResource(R.string.bouncer_net_delete_profile), alsoProfile, { alsoProfile = it })
    }
}

/** soju's SASL PLAIN login to the network [name]: set, or removed. */
@Composable
private fun SojuSaslDialog(
    name: String,
    onSet: (user: String, password: String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var user by rememberSaveable { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    val userLabel = stringResource(R.string.bouncer_net_sasl_user)
    val passLabel = stringResource(R.string.bouncer_net_sasl_pass)
    val missing = when {
        user.isBlank() -> stringResource(R.string.kit_needed, userLabel)
        pass.isEmpty() -> stringResource(R.string.kit_needed, passLabel)
        else -> null
    }
    KitDialog(
        title = stringResource(R.string.bouncer_net_sasl_title, name),
        onDismiss = onDismiss,
        secondary = DialogAction(stringResource(R.string.bouncer_net_sasl_remove), destructive = true, onClick = onRemove),
        confirm = DialogAction(stringResource(R.string.save), blockedBy = missing) { onSet(user.trim(), pass) },
    ) {
        Text(stringResource(R.string.bouncer_net_sasl_body, name))
        KitField(user, { user = it }, userLabel, kind = FieldKind.IDENTIFIER, required = true,
            error = if (tried && user.isBlank()) stringResource(R.string.kit_needed, userLabel) else null)
        KitField(pass, { pass = it }, passLabel, kind = FieldKind.PASSWORD, required = true,
            error = if (tried && pass.isEmpty()) stringResource(R.string.kit_needed, passLabel) else null)
    }
}

/** The raw lines soju sends on connecting to the network [name], one per line. */
@Composable
private fun SojuConnectCommandsDialog(
    name: String,
    onSave: (lines: List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    KitDialog(
        title = stringResource(R.string.bouncer_net_commands_title, name),
        onDismiss = onDismiss,
        confirm = DialogAction(stringResource(R.string.save)) { onSave(text.lines()) },
    ) {
        Text(stringResource(R.string.bouncer_net_commands_body))
        KitField(text, { text = it }, stringResource(R.string.bouncer_net_commands_field), singleLine = false, minLines = 3)
    }
}

/**
 * A ZNC network to add, with its server and nick, or with [networkName] a server to add to that
 * network. ZNC wants a name of letters and digits, and adds TLS servers by a + before the port.
 */
@Composable
private fun ZncServerDialog(
    networkName: String?,
    onConfirm: (name: String, host: String, port: Int?, tls: Boolean, password: String?, nick: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("") }
    var tls by rememberSaveable { mutableStateOf(true) }
    var pass by remember { mutableStateOf("") }
    var nick by rememberSaveable { mutableStateOf("") }
    val portValue = port.trim().toIntOrNull()
    val portBad = port.isNotBlank() && (portValue == null || portValue !in 1..65535)
    val nameBad = networkName == null && !fail.terrible.dev.heydrun.isZncNetworkName(name)
    val nameLabel = stringResource(R.string.network_name)
    val hostLabel = stringResource(R.string.network_host)
    val portMsg = stringResource(R.string.bouncer_net_port_invalid)
    val nameMsg = stringResource(R.string.znc_net_name_rule)
    // What's missing or wrong, first found first, said when Add is pressed.
    val blocked = when {
        networkName == null && name.isEmpty() -> stringResource(R.string.kit_needed, nameLabel)
        nameBad -> nameMsg
        host.isBlank() -> stringResource(R.string.kit_needed, hostLabel)
        portBad -> portMsg
        else -> null
    }
    KitDialog(
        title = if (networkName == null) stringResource(R.string.bouncer_net_dialog_add_title) else stringResource(R.string.znc_add_server_title, networkName),
        onDismiss = onDismiss,
        confirm = DialogAction(stringResource(R.string.soju_admin_add_confirm), blockedBy = blocked) {
            onConfirm(name, host.trim(), portValue, tls, pass.ifBlank { null }, nick.ifBlank { null })
        },
    ) {
        Text(stringResource(R.string.znc_net_dialog_body))
        if (networkName == null) {
            KitField(name, { name = it.trim() }, nameLabel, kind = FieldKind.IDENTIFIER, required = true,
                error = if ((tried || name.isNotEmpty()) && nameBad) (if (name.isEmpty()) stringResource(R.string.kit_needed, nameLabel) else nameMsg) else null,
                hint = nameMsg)
        }
        // One word: ZNC reads the port and password after it.
        KitField(host, { host = it.filter { c -> !c.isWhitespace() } }, hostLabel, kind = FieldKind.HOST, required = true,
            error = if (tried && host.isBlank()) stringResource(R.string.kit_needed, hostLabel) else null)
        KitField(port, { port = it.filter(Char::isDigit).take(5) }, stringResource(R.string.network_port), kind = FieldKind.NUMBER,
            error = if (portBad) portMsg else null, hint = stringResource(R.string.bouncer_net_field_port_hint))
        SwitchRow(stringResource(R.string.network_use_tls_label), tls, { tls = it })
        KitField(pass, { pass = it.filter { c -> !c.isWhitespace() } }, stringResource(R.string.network_server_password_label), kind = FieldKind.PASSWORD)
        if (networkName == null) {
            KitField(nick, { nick = it.trim() }, stringResource(R.string.network_nick), kind = FieldKind.IDENTIFIER)
        }
    }
}
