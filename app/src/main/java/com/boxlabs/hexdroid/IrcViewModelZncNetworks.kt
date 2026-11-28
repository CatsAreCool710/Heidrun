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

package com.boxlabs.hexdroid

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

/** A ZNC network name as ZNC takes it: letters, digits, - and _. */
internal fun isZncNetworkName(name: String): Boolean = name.isNotEmpty() && name.all { it.isLetterOrDigit() || it == '-' || it == '_' }

/** controlpanel's AddServer for [network] on your own account; + before the port for TLS. */
internal fun zncAddServerCommand(network: String, host: String, port: Int?, tls: Boolean, password: String?): String {
    val p = (port ?: if (tls) 6697 else 6667).toString()
    return "AddServer \$me $network $host ${if (tls) "+" else ""}$p" + (password?.takeIf { it.isNotBlank() }?.let { " $it" } ?: "")
}

/** The controlpanel commands waiting to be sent again on [netId] once the module is loaded. */
internal class ZncControlpanelQueue(val commands: List<String>) {
    /** Asking the user whether to load the module. */
    @Volatile var asking = false
    /** The prompt asking, while one is open. */
    @Volatile var promptId: Long? = null
    @Volatile var loading = false
}

/** Send [commands] to ZNC's controlpanel on [netId], loading the module first if ZNC says to. */
private fun IrcViewModel.sendZncControlpanel(netId: String, commands: List<String>) {
    val c = runtimes[netId]?.client ?: return
    val q = ZncControlpanelQueue(commands)
    zncControlpanelQueues.remove(netId)?.let { dropZncLoadPrompt(it.promptId) }
    zncControlpanelQueues[netId] = q
    viewModelScope.launch {
        runCatching { for (cmd in commands) c.privmsg("*controlpanel", cmd) }
        // Nothing heard back about the module: it was loaded, so nothing waits.
        delay(15_000L)
        if (zncControlpanelQueues[netId] === q && !q.loading && !q.asking) zncControlpanelQueues.remove(netId)
    }
}

/** *status's answers while controlpanel commands wait: load it if missing, then send them again. */
internal fun IrcViewModel.onZncControlpanelReply(netId: String, from: String, text: String) {
    val q = zncControlpanelQueues[netId] ?: return
    if (!from.equals("*status", ignoreCase = true)) return
    val c = runtimes[netId]?.client ?: return
    when {
        text.startsWith("No such module controlpanel", ignoreCase = true) && !q.loading && !q.asking -> {
            // Nothing is loaded on ZNC without the user's say, unless they said not to ask.
            if (_state.value.settings.zncAutoLoadControlpanel) loadZncControlpanel(netId) else {
                q.asking = true
                val prompt = ZncLoadPrompt(netId, "controlpanel")
                q.promptId = prompt.id
                _state.update { it.copy(zncLoadPrompts = it.zncLoadPrompts + prompt) }
            }
        }
        q.loading && text.startsWith("Loaded module controlpanel") -> {
            zncControlpanelQueues.remove(netId)
            viewModelScope.launch { runCatching { for (cmd in q.commands) c.privmsg("*controlpanel", cmd) } }
        }
        q.loading && zncLoadFailed(text, "controlpanel") -> {
            zncControlpanelQueues.remove(netId)
            zncPushSay(netId, appContext.getString(R.string.znc_controlpanel_failed, text))
        }
    }
}

/** Load controlpanel for the user, agreed to, then send the waiting commands once ZNC has. */
internal fun IrcViewModel.loadZncControlpanel(netId: String) {
    val q = zncControlpanelQueues[netId] ?: return
    val c = runtimes[netId]?.client ?: run {
        zncControlpanelQueues.remove(netId)
        zncPushSay(netId, appContext.getString(R.string.vm_not_connected))
        return
    }
    q.asking = false
    q.promptId = null
    q.loading = true
    viewModelScope.launch {
        runCatching { c.privmsg("*status", "LoadMod controlpanel") }
        // No answer ZNC's English is known for: give up, so later lines aren't taken for it.
        delay(15_000L)
        if (zncControlpanelQueues[netId] === q) {
            zncControlpanelQueues.remove(netId)
            zncPushSay(netId, appContext.getString(R.string.push_znc_no_answer))
        }
    }
}

/** Ask ZNC for its networks again once it has had a moment to act. */
private fun IrcViewModel.refreshZncNetworksSoon(netId: String) {
    viewModelScope.launch { delay(2_000L); refreshBouncerNetworks(netId) }
}

/** Add a network to the ZNC account [parentNetId] is on, with its server and, if given, nick. */
fun IrcViewModel.addZncNetwork(parentNetId: String, name: String, host: String, port: Int?, tls: Boolean, password: String?, nick: String?) {
    val c = runtimes[parentNetId]?.client ?: return
    if (!isZncNetworkName(name) || host.isBlank()) return
    viewModelScope.launch { runCatching { c.privmsg("*status", "AddNetwork $name") } }
    val cmds = listOfNotNull(
        zncAddServerCommand(name, host.trim(), port, tls, password),
        nick?.trim()?.takeIf { it.isNotEmpty() && it.none(Char::isWhitespace) }?.let { "SetNetwork Nick \$me $name $it" },
    )
    sendZncControlpanel(parentNetId, cmds)
    toastText(appContext.getString(R.string.bouncer_serv_sent_znc))
    refreshZncNetworksSoon(parentNetId)
}

/** Add a server to ZNC network [name]. */
fun IrcViewModel.addZncServer(parentNetId: String, name: String, host: String, port: Int?, tls: Boolean, password: String?) {
    if (host.isBlank()) return
    sendZncControlpanel(parentNetId, listOf(zncAddServerCommand(name, host.trim(), port, tls, password)))
    toastText(appContext.getString(R.string.bouncer_serv_sent_znc))
    refreshZncNetworksSoon(parentNetId)
}

/** Delete ZNC network [name], and with [deleteProfiles] the profiles imported from it here. */
fun IrcViewModel.deleteZncNetwork(parentNetId: String, name: String, deleteProfiles: Boolean) {
    val c = runtimes[parentNetId]?.client ?: return
    viewModelScope.launch { runCatching { c.privmsg("*status", "DelNetwork $name") } }
    if (deleteProfiles) {
        val st = _state.value
        val parent = st.networks.firstOrNull { it.id == parentNetId } ?: return
        val upstream = st.bouncerNetworks[parentNetId]?.get(name)
        st.networks.filter { it.id != parentNetId && (upstream?.let { u -> it.importsUpstream(parent.withDetectedBouncer("ZNC"), u) } ?: false) }
            .forEach { deleteNetwork(it.id) }
    }
    toastText(appContext.getString(R.string.bouncer_serv_sent_znc))
    refreshZncNetworksSoon(parentNetId)
}
