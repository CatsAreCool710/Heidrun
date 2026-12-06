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

package fail.terrible.dev.heidrun

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ── Managing ZNC's networks ──
//
// *status adds and deletes networks on your own ZNC account, but adds servers only to the network
// this connection is on, so a new network's server and nick go through ZNC's controlpanel
// module, as $me. controlpanel isn't always loaded: if ZNC says there's no such module, the user
// is asked before it's loaded for them, and the commands are sent again once it is.

/** A ZNC network name as ZNC takes it: ASCII letters, digits, - and _ (its isalnum, not Unicode's). */
internal fun isZncNetworkName(name: String): Boolean =
    name.isNotEmpty() && name.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' }

/** A host as ZNC's AddServer reads it: one word, as the port and password follow it. */
internal fun isZncHost(host: String): Boolean = host.isNotBlank() && host.none { it.isWhitespace() }

/** controlpanel's AddServer for [network] on your own account; + before the port for TLS. */
internal fun zncAddServerCommand(network: String, host: String, port: Int?, tls: Boolean, password: String?): String {
    val p = (port ?: if (tls) 6697 else 6667).toString()
    return "AddServer \$me $network $host ${if (tls) "+" else ""}$p" + (password?.takeIf { it.isNotBlank() }?.let { " $it" } ?: "")
}

/**
 * The controlpanel commands waiting for the user to say whether the module may be loaded: a new
 * network's server and nick, or with [newNetwork] false, a server for one ZNC has already.
 */
internal class ZncControlpanelQueue(val commands: List<String>, val newNetwork: Boolean) {
    /** The prompt asking. */
    @Volatile var promptId: Long? = null

    /** [network], or [server] when only a server was being added: what wasn't set. */
    fun say(network: Int, server: Int): Int = if (newNetwork) network else server
}

/**
 * Send [q]'s commands to ZNC's controlpanel on [netId]. If ZNC says there's no such module, the
 * user is asked before it's loaded (unless they said not to ask), and the commands are sent again
 * once ZNC has loaded it.
 */
private fun IrcViewModel.sendZncControlpanel(netId: String, q: ZncControlpanelQueue) {
    val c = runtimes[netId]?.client ?: return
    launchLogged { for (cmd in q.commands) c.zncCommand("*controlpanel", cmd) }
    // No answer about the module: it was loaded, and the commands went through.
    awaitBouncer(netId, listOf(BouncerReply("*status", startsWith("No such module controlpanel")) {
        if (_state.value.settings.zncAutoLoadControlpanel) loadZncControlpanel(netId, q) else {
            zncControlpanelQueues.remove(netId)?.let { dropZncLoadPrompt(it.promptId) }
            val prompt = ZncLoadPrompt(netId, "controlpanel")
            q.promptId = prompt.id
            zncControlpanelQueues[netId] = q
            _state.update { it.copy(zncLoadPrompts = it.zncLoadPrompts + prompt) }
        }
    }))
}

/** Load controlpanel for the user, agreed to, then send [q]'s commands once ZNC has. */
internal fun IrcViewModel.loadZncControlpanel(netId: String, q: ZncControlpanelQueue) {
    val c = runtimes[netId]?.client ?: run { zncPushSay(netId, appContext.getString(R.string.vm_not_connected)); return }
    launchLogged { c.zncCommand("*status", "LoadMod controlpanel") }
    awaitBouncer(
        netId,
        listOf(
            BouncerReply("*status", startsWith("Loaded module controlpanel")) {
                launchLogged { for (cmd in q.commands) c.zncCommand("*controlpanel", cmd) }
            },
            BouncerReply("*status", { zncLoadFailed(it, "controlpanel") }) { text ->
                zncPushSay(netId, appContext.getString(q.say(R.string.znc_controlpanel_failed, R.string.znc_controlpanel_server_failed), text))
            },
        ),
        // No answer ZNC's English is known for.
        onTimeout = {
            zncPushSay(netId, appContext.getString(q.say(R.string.znc_controlpanel_no_answer, R.string.znc_controlpanel_server_no_answer)))
        },
    )
}

/** Ask ZNC for its networks again once it has had a moment to act. */
private fun IrcViewModel.refreshZncNetworksSoon(netId: String) {
    viewModelScope.launch { delay(2_000L); refreshBouncerNetworks(netId) }
}

/** Add a network to the ZNC account [parentNetId] is on, with its server and, if given, nick. */
fun IrcViewModel.addZncNetwork(parentNetId: String, name: String, host: String, port: Int?, tls: Boolean, password: String?, nick: String?) {
    val c = runtimes[parentNetId]?.client ?: run { zncPushSay(parentNetId, appContext.getString(R.string.vm_not_connected)); return }
    if (!isZncNetworkName(name) || !isZncHost(host.trim())) return
    launchLogged { c.zncCommand("*status", "AddNetwork $name") }
    val cmds = listOfNotNull(
        zncAddServerCommand(name, host.trim(), port, tls, password),
        nick?.trim()?.takeIf { it.isNotEmpty() && it.none(Char::isWhitespace) }?.let { "SetNetwork Nick \$me $name $it" },
    )
    sendZncControlpanel(parentNetId, ZncControlpanelQueue(cmds, newNetwork = true))
    speakRepliesFrom(parentNetId, "*status")
    feedback(appContext.getString(R.string.bouncer_serv_sent_znc), Feedback.RESULT)
    refreshZncNetworksSoon(parentNetId)
}

/** Add a server to ZNC network [name]. */
fun IrcViewModel.addZncServer(parentNetId: String, name: String, host: String, port: Int?, tls: Boolean, password: String?) {
    if (runtimes[parentNetId]?.client == null) { zncPushSay(parentNetId, appContext.getString(R.string.vm_not_connected)); return }
    if (!isZncHost(host.trim())) return
    sendZncControlpanel(parentNetId, ZncControlpanelQueue(listOf(zncAddServerCommand(name, host.trim(), port, tls, password)), newNetwork = false))
    speakRepliesFrom(parentNetId, "*status")
    feedback(appContext.getString(R.string.bouncer_serv_sent_znc), Feedback.RESULT)
    refreshZncNetworksSoon(parentNetId)
}

/** Delete ZNC network [name], and with [deleteProfiles] the profiles imported from it here. */
fun IrcViewModel.deleteZncNetwork(parentNetId: String, name: String, deleteProfiles: Boolean) {
    val c = runtimes[parentNetId]?.client ?: run { zncPushSay(parentNetId, appContext.getString(R.string.vm_not_connected)); return }
    // The profiles imported from it go once ZNC says it deleted the network, not before: ZNC
    // can refuse, and they'd be gone for nothing.
    val profileIds = if (!deleteProfiles) emptyList() else {
        val st = _state.value
        val parent = st.networks.firstOrNull { it.id == parentNetId }
        val upstream = st.bouncerNetworks[parentNetId]?.get(name)
        if (parent == null || upstream == null) emptyList()
        else st.networks.filter { it.id != parentNetId && it.importsUpstream(parent.withDetectedBouncer("ZNC"), upstream) }.map { it.id }
    }
    launchLogged { c.zncCommand("*status", "DelNetwork $name") }
    awaitBouncer(parentNetId, listOf(
        BouncerReply("*status", startsWith("Network deleted")) {
            profileIds.forEach { deleteNetwork(it) }
            refreshZncNetworksSoon(parentNetId)
        },
        // "Failed to delete network, perhaps this network doesn't exist", or a refusal: kept.
        BouncerReply("*status", { it.startsWith("Failed to delete network") || it.startsWith("Access denied") }) {},
    ))
    speakRepliesFrom(parentNetId, "*status")
    feedback(appContext.getString(R.string.bouncer_serv_sent_znc), Feedback.RESULT)
}

