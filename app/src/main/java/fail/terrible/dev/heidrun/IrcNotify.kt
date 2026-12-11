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

import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

// The notify list on the server: MONITOR where it's offered, else WATCH (UnrealIRCd and others),
// else ISON polls once a minute (IRCnet and other older servers). All three report through
// IrcEvent.MonitorStatus, so the ViewModel doesn't need to know which is in use.

/** How the notify list is watched on this connection. */
enum class NotifyMethod { MONITOR, WATCH, ISON }

internal fun IrcClient.notifyMethod(): NotifyMethod = when {
    monitorLimit != -1 -> NotifyMethod.MONITOR
    watchLimit != -1 -> NotifyMethod.WATCH
    else -> NotifyMethod.ISON
}

/** How often ISON asks after the notify list. */
private const val ISON_INTERVAL_MS = 60_000L

/** Longest list of nicks per WATCH or ISON line, leaving room for the command and CRLF. */
private const val MAX_NICKS_CHARS = 400

/** Hands over this connection's notify list; it goes to the server once the method is known. */
suspend fun IrcClient.notifyStart(nicks: List<String>) {
    // Added to what's there: a nick added as you connected is kept, and one removed then stays
    // out, though the saved list may not have caught up. Each connection starts with none.
    synchronized(notifyLock) {
        for (n in nicks) clean(n)?.let {
            val f = casefold(it)
            if (f !in notifyRemovedEarly) notifyWatched.putIfAbsent(f, it)
        }
        notifyRemovedEarly.clear()
        notifyListGiven = true
    }
    notifyBegin()
}

/** Watches [nick] too. */
suspend fun IrcClient.notifyAdd(nick: String) {
    val n = clean(nick) ?: return
    synchronized(notifyLock) {
        notifyWatched[casefold(n)] = n
        notifyRemovedEarly.remove(casefold(n))
    }
    if (notifyStarted) sendNotify('+', listOf(n))
}

/** Stops watching [nick]. */
suspend fun IrcClient.notifyRemove(nick: String) {
    val n = clean(nick) ?: return
    synchronized(notifyLock) {
        notifyWatched.remove(casefold(n))
        isonOnline.remove(casefold(n))
        if (!notifyListGiven) notifyRemovedEarly.add(casefold(n))
    }
    if (notifyStarted) sendNotify('-', listOf(n))
}

private fun clean(nick: String): String? =
    nick.trim().takeIf { it.isNotEmpty() && ' ' !in it && ',' !in it }

/**
 * Sends the list by the server's method, once: as soon as ISUPPORT offers MONITOR, or at the
 * end of the MOTD, when every ISUPPORT line is in and WATCH or ISON is what's left.
 */
internal suspend fun IrcClient.notifyBegin() {
    if (!notifyListGiven || notifyStarted) return
    if (monitorLimit == -1 && !notifyMotdDone) return
    notifyStarted = true
    val nicks = synchronized(notifyLock) { notifyWatched.values.toList() }
    if (nicks.isNotEmpty()) sendNotify('+', nicks)
}

private suspend fun IrcClient.sendNotify(sign: Char, nicks: List<String>) {
    when (notifyMethod()) {
        NotifyMethod.MONITOR ->
            MonitorLines.build(sign, nicks, if (sign == '+') monitorLimit else Int.MAX_VALUE).forEach { sendBackground(it) }
        NotifyMethod.WATCH ->
            WatchLines.build(sign, nicks, if (sign == '+') watchLimit else Int.MAX_VALUE).forEach { sendBackground(it) }
        // A poll answers for everyone at once; a removal needs nothing sent.
        NotifyMethod.ISON -> if (sign == '+') isonKick.trySend(Unit)
    }
}

/** Builds WATCH lines, "WATCH +a +b" or "WATCH -a -b", each under the IRC line limit. */
internal object WatchLines {
    fun build(sign: Char, nicks: List<String>, limit: Int = Int.MAX_VALUE): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        for (n in nicks.distinctBy { it.lowercase(Locale.ROOT) }.take(limit.coerceAtLeast(0))) {
            if (cur.isNotEmpty() && cur.length + 2 + n.length > MAX_NICKS_CHARS) {
                out += "WATCH $cur"
                cur.setLength(0)
            }
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(sign).append(n)
        }
        if (cur.isNotEmpty()) out += "WATCH $cur"
        return out
    }
}

/**
 * Asks ISON after the notify list once a minute, on the beat the pings keep so it wakes the radio
 * with them, or sooner when [IrcClient.isonKick] says so.
 */
internal suspend fun IrcClient.isonLoop() {
    while (true) {
        withTimeoutOrNull(msUntilBeat(isonIntervalForTestMs ?: ISON_INTERVAL_MS)) { isonKick.receive() }
        if (!notifyStarted || notifyMethod() != NotifyMethod.ISON) continue
        val lines = synchronized(notifyLock) {
            // Asked again mid-poll, such as for someone just added: poll once this one is in.
            if (isonPending > 0) {
                isonAgain = true
                return@synchronized emptyList()
            }
            if (notifyWatched.isEmpty()) return@synchronized emptyList()
            val out = ArrayList<String>()
            val cur = StringBuilder()
            for (n in notifyWatched.values) {
                if (cur.isNotEmpty() && cur.length + 1 + n.length > MAX_NICKS_CHARS) {
                    out += "ISON $cur"
                    cur.setLength(0)
                }
                if (cur.isNotEmpty()) cur.append(' ')
                cur.append(n)
            }
            if (cur.isNotEmpty()) out += "ISON $cur"
            isonPending = out.size
            isonSeen.clear()
            out
        }
        for (line in lines) sendBackground(line)
    }
}

/**
 * An ISON reply. Ours: once the last reply of the poll is in, report who came online or went
 * offline, and everyone's state the first time. Anyone else's, such as a /ison typed by hand,
 * is shown as it came.
 */
internal suspend fun ProducerScope<IrcEvent>.onIsonReply(core: IrcClient, text: String, serverTime: Long?) {
    with(core) {
        val online = text.split(' ').map { it.trim() }.filter { it.isNotEmpty() }
        val changes = synchronized(notifyLock) {
            if (isonOwners.removeFirstOrNull() != true || isonPending == 0) return@synchronized null
            online.forEach { isonSeen += casefold(it) }
            isonPending--
            if (isonPending > 0) return@synchronized emptyList()
            if (isonAgain) {
                isonAgain = false
                isonKick.trySend(Unit)
            }
            notifyWatched.mapNotNull { (fold, nick) ->
                val now = fold in isonSeen
                if (isonOnline.put(fold, now) == now) null else nick to now
            }
        }
        if (changes == null) {
            send(IrcEvent.ServerText("[303] " + online.joinToString(" "), code = "303"))
            return
        }
        for ((nick, now) in changes) send(IrcEvent.MonitorStatus(nick, online = now, timeMs = serverTime))
    }
}

/** A WATCH reply: "<me> <nick> <user> <host> <time> :<text>". */
internal suspend fun ProducerScope<IrcEvent>.onWatchReply(params: List<String>, online: Boolean, serverTime: Long?) {
    val nick = params.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return
    val user = params.getOrNull(2)?.takeIf { it.isNotBlank() && it != "*" }
    val host = params.getOrNull(3)?.takeIf { it.isNotBlank() && it != "*" }
    send(IrcEvent.MonitorStatus(nick, online = online, timeMs = serverTime, ident = user, host = host))
}

/**
 * Keeps the server's SILENCE list in step with [masks], the ignore entries that drop all private
 * traffic, so those people's messages never reach this device. Only on servers offering SILENCE,
 * and only once the MOTD has ended; until then the masks wait.
 */
suspend fun IrcClient.silenceSync(masks: List<String>) {
    synchronized(notifyLock) {
        silenceWanted.clear()
        for (m in masks) silenceWanted[m.lowercase(Locale.ROOT)] = m
    }
    silenceGiven = true
    silenceApply()
}

internal suspend fun IrcClient.silenceApply() {
    if (!silenceGiven || !notifyMotdDone || silenceLimit == -1) return
    val (add, remove) = synchronized(notifyLock) {
        val gone = silenceSent.filterKeys { it !in silenceWanted }.values.toList()
        gone.forEach { silenceSent.remove(it.lowercase(Locale.ROOT)) }
        val room = (silenceLimit - silenceSent.size).coerceAtLeast(0)
        val new = silenceWanted.filterKeys { it !in silenceSent }.values.take(room)
        new.forEach { silenceSent[it.lowercase(Locale.ROOT)] = it }
        new to gone
    }
    for (m in remove) sendBackground("SILENCE -$m")
    for (m in add) sendBackground("SILENCE +$m")
}
