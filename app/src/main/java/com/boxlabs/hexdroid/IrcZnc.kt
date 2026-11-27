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

// ZNC: playback requests (znc.in/playback), the buffextras module's lines, and the network table
// *status ListNetworks prints. The state they use (zncLastSeen, zncListUntilMs) is IrcClient's.

/** Asks ZNC to play [buffer] from [from], then to clear it if the network says so. */
internal suspend fun IrcClient.zncPlay(buffer: String, from: Double) {
    sendBackground("PRIVMSG *playback :PLAY $buffer ${zncTime(from)}")
    // ZNC sends the whole playback before it reads the next command, so this clears
    // only what was just played.
    if (config.zncClearAfterPlayback) sendBackground("PRIVMSG *playback :CLEAR $buffer")
}

/** Where playback of [buffer] starts, in epoch seconds, under [IrcConfig.zncPlayback]. */
internal fun IrcClient.zncPlayFrom(buffer: String): Double {
    if (config.zncPlayback == ZncPlayback.ALL) return 0.0
    zncLastSeen[casefold(buffer)]?.let { return it }
    val key = casefold(buffer)
    return config.zncLastSeen.entries.firstOrNull { casefold(it.key) == key }?.value ?: 0.0
}

/**
 * A playback time as ZNC's playback module reads it: epoch seconds with milliseconds. A
 * millisecond is added, since ZNC keeps microseconds and plays lines after `from`, so the
 * line the time came from isn't played again.
 */
internal fun zncTime(secs: Double): String =
    if (secs <= 0.0) "0" else String.format(java.util.Locale.ROOT, "%.3f", secs + 0.001)

private val BUFFEXTRAS_JOIN = Regex("""^(\S+) joined$""")
private val BUFFEXTRAS_PART = Regex("""^(\S+) parted: (.*)$""")
private val BUFFEXTRAS_QUIT = Regex("""^(\S+) quit: (.*)$""")
private val BUFFEXTRAS_KICK = Regex("""^(\S+) kicked (\S+) with reason: (.*)$""")
private val BUFFEXTRAS_NICK = Regex("""^(\S+) is now known as (\S+)$""")
private val BUFFEXTRAS_TOPIC = Regex("""^(\S+) changed the topic to: (.*)$""")
private val BUFFEXTRAS_MODE = Regex("""^(\S+) set mode: (.*)$""")

/**
 * The event a line from ZNC's buffextras module stands for, in [channel], or null when it isn't
 * one of buffextras' English wordings. They're only ever played back, so all are history.
 * [modeLine] words a mode change from its setter and modes.
 */
internal fun zncBuffextrasEvent(
    channel: String,
    text: String,
    timeMs: Long?,
    modeLine: (String, String) -> String,
): IrcEvent? {
    fun nick(mask: String) = mask.substringBefore('!')
    fun host(mask: String) = mask.substringAfter('!', "").takeIf { it.isNotEmpty() }
    fun reason(r: String) = r.takeIf { it.isNotEmpty() }
    BUFFEXTRAS_JOIN.find(text)?.let { m ->
        val mask = m.groupValues[1]
        return IrcEvent.Joined(channel, nick(mask), host(mask), timeMs = timeMs, isHistory = true)
    }
    BUFFEXTRAS_PART.find(text)?.let { m ->
        val mask = m.groupValues[1]
        return IrcEvent.Parted(channel, nick(mask), host(mask), reason(m.groupValues[2]), timeMs = timeMs, isHistory = true)
    }
    BUFFEXTRAS_QUIT.find(text)?.let { m ->
        val mask = m.groupValues[1]
        return IrcEvent.Quit(nick(mask), host(mask), reason(m.groupValues[2]), timeMs = timeMs, isHistory = true, historyChannel = channel)
    }
    BUFFEXTRAS_KICK.find(text)?.let { m ->
        val mask = m.groupValues[1]
        return IrcEvent.Kicked(channel, m.groupValues[2], nick(mask), host(mask), reason(m.groupValues[3]), timeMs = timeMs, isHistory = true)
    }
    BUFFEXTRAS_NICK.find(text)?.let { m ->
        return IrcEvent.NickChanged(nick(m.groupValues[1]), m.groupValues[2], timeMs = timeMs, isHistory = true, historyChannel = channel)
    }
    BUFFEXTRAS_TOPIC.find(text)?.let { m ->
        return IrcEvent.Topic(channel, m.groupValues[2], setter = nick(m.groupValues[1]), timeMs = timeMs, isHistory = true)
    }
    BUFFEXTRAS_MODE.find(text)?.let { m ->
        return IrcEvent.ChannelModeLine(channel, modeLine(nick(m.groupValues[1]), m.groupValues[2].trimEnd()), timeMs = timeMs, isHistory = true)
    }
    return null
}

/**
 * Parse one row of ZNC's `*status ListNetworks` table into a [IrcEvent.BouncerNetwork], or null if
 * it isn't a network row. A row starts and ends with `|`, has at least four cells and "Yes" or "No"
 * in the second. The network name serves as id and name; the server cell becomes the host, and
 * Yes/No become connected/disconnected.
 */
internal fun parseZncListNetworksLine(line: String): IrcEvent.BouncerNetwork? {
    val trimmed = line.trim()
    if (!trimmed.startsWith("|") || !trimmed.endsWith("|")) return null

    // Strip the outer `|` chars so split doesn't produce empty leading/trailing cells.
    val inner = trimmed.substring(1, trimmed.length - 1)
    val cells = inner.split('|').map { it.trim() }
    if (cells.size < 4) return null

    val name = cells[0]
    val onirc = cells[1]
    val server = cells[2]
    // cells[3] = "IRC User" (nick!ident@host) currently unused, see kdoc.

    if (name.isEmpty() || name.equals("Network", ignoreCase = true)) return null
    if (!onirc.equals("Yes", ignoreCase = true) && !onirc.equals("No", ignoreCase = true)) return null

    // ZNC's IRC Server cell looks like `server:+6697`, where `+` marks TLS. An unfamiliar
    // shape is kept whole as the host rather than dropping the row.
    val attrs = LinkedHashMap<String, String>()
    attrs["name"] = name
    if (server.isNotEmpty()) {
        val colon = server.lastIndexOf(':')
        val hostPart = if (colon > 0) server.substring(0, colon) else ""
        val portPart = if (colon > 0) server.substring(colon + 1) else ""
        val port = portPart.removePrefix("+").toIntOrNull()
        // A bare IPv6 address has colons of its own; only a bracketed one is followed by a port.
        val splits = !hostPart.contains(':') || (hostPart.startsWith('[') && hostPart.endsWith(']'))
        if (port != null && hostPart.isNotEmpty() && splits) {
            attrs["host"] = hostPart.removeSurrounding("[", "]")
            attrs["port"] = port.toString()
            attrs["tls"] = if (portPart.startsWith("+")) "1" else "0"
        } else {
            attrs["host"] = server
        }
    }
    attrs["state"] = if (onirc.equals("Yes", ignoreCase = true)) "connected" else "disconnected"

    // ZNC has no opaque netid; the name doubles as the stable id.
    return IrcEvent.BouncerNetwork(networkId = name, attrs = attrs)
}
