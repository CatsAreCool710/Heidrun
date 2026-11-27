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
import kotlinx.coroutines.launch
import java.util.Locale

/** Builds MONITOR lines for a watch list, each under the IRC line limit. */
internal object MonitorLines {

    /** Longest target list per line, leaving room for "MONITOR + " and CRLF. */
    private const val MAX_TARGETS_CHARS = 400

    /** "MONITOR [sign] a,b,c" lines covering [nicks], at most [limit] nicks in total. */
    fun build(sign: Char, nicks: List<String>, limit: Int = Int.MAX_VALUE): List<String> {
        val wanted = nicks.map { it.trim() }.filter { it.isNotEmpty() && ',' !in it && ' ' !in it }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(limit.coerceAtLeast(0))
        val out = ArrayList<String>()
        val cur = StringBuilder()
        for (n in wanted) {
            if (cur.isNotEmpty() && cur.length + 1 + n.length > MAX_TARGETS_CHARS) {
                out += "MONITOR $sign $cur"
                cur.setLength(0)
            }
            if (cur.isNotEmpty()) cur.append(',')
            cur.append(n)
        }
        if (cur.isNotEmpty()) out += "MONITOR $sign $cur"
        return out
    }
}

/** The notify list of [netId], as saved on its profile. */
fun IrcViewModel.notifyListFor(netId: String): List<String> =
    _state.value.networks.firstOrNull { it.id == netId }?.notifyList.orEmpty()

/** True when [nick] is on [netId]'s notify list. */
fun IrcViewModel.isOnNotifyList(netId: String, nick: String): Boolean {
    val fold = nick.lowercase(Locale.ROOT)
    return notifyListFor(netId).any { it.lowercase(Locale.ROOT) == fold }
}

/**
 * Whether [netId]'s server can watch the notify list: null when not registered. Always true once
 * it is, since servers without MONITOR are asked with WATCH or ISON instead.
 */
fun IrcViewModel.monitorAvailable(netId: String): Boolean? {
    val c = runtimes[netId]?.client ?: return null
    return if (c.registered) true else null
}

/** Adds [nick] to [netId]'s notify list and starts watching it on a live connection. */
fun IrcViewModel.addToNotifyList(netId: String, nick: String) {
    val clean = nick.trim().trimStart('~', '&', '@', '%', '+')
    if (clean.isEmpty() || ' ' in clean || ',' in clean) return
    if (isOnNotifyList(netId, clean)) return
    viewModelScope.launch {
        runCatching {
            repo.updateNetworkProfile(netId) { p ->
                if (p.notifyList.any { it.equals(clean, ignoreCase = true) }) p else p.copy(notifyList = p.notifyList + clean)
            }
        }
    }
    val c = runtimes[netId]?.client ?: return
    if (c.registered) viewModelScope.launch { runCatching { c.notifyAdd(clean) } }
}

/** Removes [nick] from [netId]'s notify list and stops watching it. */
fun IrcViewModel.removeFromNotifyList(netId: String, nick: String) {
    val fold = nick.trim().lowercase(Locale.ROOT)
    viewModelScope.launch {
        runCatching {
            repo.updateNetworkProfile(netId) { p -> p.copy(notifyList = p.notifyList.filter { it.lowercase(Locale.ROOT) != fold }) }
        }
    }
    setNetConn(netId) { it.copy(watchOnline = it.watchOnline - fold, watchOffline = it.watchOffline - fold) }
    val c = runtimes[netId]?.client ?: return
    if (c.registered) viewModelScope.launch { runCatching { c.notifyRemove(nick.trim()) } }
}

/**
 * Hands [netId]'s notify list to the connection once it's registered. The connection sends it by
 * MONITOR, WATCH or ISON, whichever the server offers, once it knows which. Called on
 * registration and on each ISUPPORT line.
 */
internal fun IrcViewModel.maybeSendNotifyList(netId: String) {
    val rt = runtimes[netId] ?: return
    val c = rt.client
    if (!c.registered) return
    if (rt.notifyListSent) return
    rt.notifyListSent = true
    setNetConn(netId) { it.copy(watchOnline = emptySet(), watchOffline = emptySet(), monitorSupported = true) }
    val nicks = notifyListFor(netId)
    viewModelScope.launch { runCatching { c.notifyStart(nicks) } }
    syncSilence(netId)
}

/**
 * Ignore entries that drop all of someone's private traffic (messages, notices, CTCP and
 * invites, as /ignore does by default) as SILENCE masks. A plain nick becomes nick!*@*. Masks
 * that would match everyone are left out.
 */
internal fun silenceMasks(profile: com.boxlabs.hexdroid.data.NetworkProfile): List<String> {
    val needed = setOf(
        com.boxlabs.hexdroid.data.IgnoreType.PRIVATE, com.boxlabs.hexdroid.data.IgnoreType.NOTICES,
        com.boxlabs.hexdroid.data.IgnoreType.CTCP, com.boxlabs.hexdroid.data.IgnoreType.INVITES,
    )
    return profile.ignoredNicks.mapNotNull { entry ->
        val e = entry.trim()
        if (e.isEmpty() || ' ' in e) return@mapNotNull null
        if (!com.boxlabs.hexdroid.data.IgnoreRules.typesFor(profile.ignoreLevels, e).containsAll(needed)) return@mapNotNull null
        val mask = if (com.boxlabs.hexdroid.data.IgnoreRules.isHostMask(e)) e else "$e!*@*"
        mask.takeIf { m -> m.any { it != '*' && it != '!' && it != '@' && it != '?' } }
    }
}

/** Sends [netId]'s current SILENCE masks to its connection, which syncs the difference. */
internal fun IrcViewModel.syncSilence(netId: String) {
    val c = runtimes[netId]?.client ?: return
    if (!c.registered) return
    val profile = _state.value.networks.firstOrNull { it.id == netId } ?: return
    val masks = silenceMasks(profile)
    viewModelScope.launch { runCatching { c.silenceSync(masks) } }
}

/**
 * A MONITOR status change: tracks presence for the notify list and alerts when someone known
 * to be offline comes online. True when this is the first status of a notify list nick on this
 * connection.
 */
internal fun IrcViewModel.onWatchedStatus(netId: String, nick: String, online: Boolean): Boolean {
    val fold = nick.lowercase(Locale.ROOT)
    val before = _state.value.connections[netId]
    val wasOffline = before?.watchOffline?.contains(fold) == true
    val known = wasOffline || before?.watchOnline?.contains(fold) == true
    setNetConn(netId) {
        if (online) it.copy(watchOnline = it.watchOnline + fold, watchOffline = it.watchOffline - fold)
        else it.copy(watchOnline = it.watchOnline - fold, watchOffline = it.watchOffline + fold)
    }
    val listed = isOnNotifyList(netId, nick)
    val wasOnline = before?.watchOnline?.contains(fold) == true
    val changed = if (online) wasOffline else wasOnline
    if (!changed) return listed && !known
    val st = _state.value
    if (!st.settings.notifyListAlerts || !listed) return false
    // The status line sounds in the app; this is the notification while Heydrun isn't open.
    alert(
        if (online) AlertEvent.NOTIFY_ONLINE else AlertEvent.NOTIFY_OFFLINE, netId,
        title = if (online) appContext.getString(R.string.notif_watched_online_title, nick)
            else appContext.getString(R.string.alert_notify_offline_title, nick),
        text = appContext.getString(R.string.alert_on_network, networkDisplayName(netId)),
        key = nick,
        buffer = nick,
        inAppSound = false,
    )
    return false
}

/**
 * Someone caller ID (+g) blocked: a notification with Accept, as private messages notify, at most
 * once a minute for each person. The server also limits 718 to once a minute.
 */
internal fun IrcViewModel.notifyCallerIdBlocked(netId: String, nick: String) {
    val st = _state.value
    if (!st.settings.notificationsEnabled || !st.settings.notifyOnPrivateMessages) return
    if (isBufferMuted(bufKey(netId, nick))) return
    val key = netId + "\u0000" + nick.lowercase(Locale.ROOT)
    val now = System.currentTimeMillis()
    val last = callerIdNotifiedAt[key]
    if (last != null && now - last < 60_000L) return
    callerIdNotifiedAt[key] = now
    // Old entries go, so the map can't grow without end.
    if (callerIdNotifiedAt.size > 200) callerIdNotifiedAt.entries.removeIf { now - it.value > 60_000L }
    val netName = st.networks.firstOrNull { it.id == netId }?.name.orEmpty()
    runCatching { notifier.notifyCallerIdBlocked(netId, nick, netName) }
}

/** Accept from the caller-ID notification: lets [nick] message us (ACCEPT), and says so. */
fun IrcViewModel.acceptCallerFromNotification(netId: String, nick: String) {
    val client = runtimes[netId]?.client ?: return
    viewModelScope.launch { client.sendRaw("ACCEPT $nick") }
    append(bufKey(netId, "*server*"), from = null, doNotify = false,
        text = "*** " + appContext.getString(R.string.vm_callerid_accepted, nick))
}

/** /notify [nick] lists or adds; /unnotify nick, or /notify -nick, removes. */
internal fun IrcViewModel.handleNotifyCommand(netId: String, currentKey: String, cmd: String, arg: String) {
    fun say(text: String) = append(currentKey, from = null, text = "*** $text", isLocal = true, doNotify = false)
    val nick = arg.substringBefore(' ').trim()
    val removing = cmd == "unnotify" || nick.startsWith("-")
    val target = nick.removePrefix("-").removePrefix("+")
    if (target.isEmpty()) {
        if (removing) {
            say(appContext.getString(R.string.vm_notify_usage))
            return
        }
        val list = notifyListFor(netId)
        if (list.isEmpty()) {
            say(appContext.getString(R.string.vm_notify_empty))
            return
        }
        val conn = _state.value.connections[netId]
        val shown = list.joinToString(", ") { n ->
            val f = n.lowercase(Locale.ROOT)
            when {
                conn?.watchOnline?.contains(f) == true -> "$n (${appContext.getString(R.string.notify_online)})"
                conn?.watchOffline?.contains(f) == true -> "$n (${appContext.getString(R.string.notify_offline)})"
                else -> n
            }
        }
        say(appContext.getString(R.string.vm_notify_list, list.size, shown))
        if (monitorAvailable(netId) == false) say(appContext.getString(R.string.notify_unsupported))
        return
    }
    if (removing) {
        if (!isOnNotifyList(netId, target)) {
            say(appContext.getString(R.string.vm_notify_not_listed, target))
            return
        }
        removeFromNotifyList(netId, target)
        say(appContext.getString(R.string.vm_notify_removed, target))
    } else {
        if (isOnNotifyList(netId, target)) {
            say(appContext.getString(R.string.vm_notify_already, target))
            return
        }
        addToNotifyList(netId, target)
        say(appContext.getString(R.string.vm_notify_added, target))
        if (monitorAvailable(netId) == false) say(appContext.getString(R.string.notify_unsupported))
    }
}
