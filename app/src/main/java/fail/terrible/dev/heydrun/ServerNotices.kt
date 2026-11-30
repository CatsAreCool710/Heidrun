/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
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

package fail.terrible.dev.heydrun

// Server notices an IRC operator sees: who connects and leaves, kills, bans, links and floods.
// Each server words them its own way; these are the ways in Solanum (Libera, OFTC), InspIRCd,
// UnrealIRCd 6 and the UnrealIRCd 4 and 5 mIRC With Speech read, and Ergo, from their source.
// UnrealIRCd 6 also names each event (connect.LOCAL_CLIENT_CONNECT) and, to an operator with
// unrealircd.org/json-log, attaches it as JSON, which say it surer than the words.
// Recognising one changes nothing on the server: what's shown, read, played or notified is
// Heydrun's alone, so other clients on the same bouncer see everything as before.

/** The kinds of server notice Heydrun tells apart; anything else is [OTHER]. */
enum class ServerNoteKind {
    CONNECT, EXIT, NICK, OPER, OPER_FAILED, KILL, BAN, UNBAN, NETSPLIT, LINK, FLOOD, OVERRIDE, WHOIS, REHASH, OTHER;

    /** Its key in settings. */
    val key: String get() = name
}

/** The kinds Server notices lists: all but [ServerNoteKind.OTHER], which is shown and read as before. */
val SNOTE_KINDS: List<ServerNoteKind> = ServerNoteKind.entries - ServerNoteKind.OTHER

/** The busiest, people coming and going and changing nick, without a sound to start with. */
private val SNOTE_BUSY = setOf(ServerNoteKind.CONNECT, ServerNoteKind.EXIT, ServerNoteKind.NICK)

/** The kinds read aloud to start with: all, as irssi's status window shows them all. */
val SNOTE_USUAL_READ: Set<String> = SNOTE_KINDS.map { it.key }.toSet()

/** The kinds with a sound to start with. */
val SNOTE_USUAL_SOUND: Set<String> = SNOTE_KINDS.filter { it !in SNOTE_BUSY }.map { it.key }.toSet()

/**
 * A server notice as recognised: its [kind] and what it's about, whichever it gives. [text] is the
 * notice with any "*** Notice --" and UnrealIRCd's event prefix taken off.
 */
data class ServerNote(
    val kind: ServerNoteKind,
    val text: String,
    val nick: String? = null,
    val user: String? = null,
    val host: String? = null,
    val ip: String? = null,
    val reason: String? = null,
    /** Who did it: the operator setting a ban, killing, overriding. */
    val by: String? = null,
    /** The new nick, for [ServerNoteKind.NICK]; the servers, for links and splits. */
    val target: String? = null,
    /** The ban's type, such as K-Line or G-Line, and what it's on. */
    val banType: String? = null,
    val mask: String? = null,
)

private val PREFIX = Regex("""^\*{3}\s*(?:Notice\s*--\s*)?""")
// UnrealIRCd 6: "connect.LOCAL_CLIENT_CONNECT [info] ", "+" marking a line continued.
private val UNREAL_EVENT = Regex("""^([a-z_]+)\.([A-Z][A-Z_]+)\+?\s+\[(\w+)]\s+""")

// InspIRCd's snomask labels: "CONNECT: ", "REMOTEQUIT: ", "XLINE: ", "ANNOUNCEMENT: ".
private val INSPIRCD_LABEL = Regex("""^([A-Z][A-Z_]{2,}): """)

/** InspIRCd's snomask labels, as a guess at the kind where the words don't say. */
private fun inspircdKind(label: String): ServerNoteKind? = when (label.removePrefix("REMOTE")) {
    "CONNECT" -> ServerNoteKind.CONNECT
    "QUIT" -> ServerNoteKind.EXIT
    "NICK" -> ServerNoteKind.NICK
    "OPER" -> ServerNoteKind.OPER
    "KILL" -> ServerNoteKind.KILL
    "XLINE" -> ServerNoteKind.BAN
    "LINK" -> ServerNoteKind.LINK
    "FLOOD", "ANNOUNCEMENT" -> null
    "OVERRIDE" -> ServerNoteKind.OVERRIDE
    else -> null
}

/** UnrealIRCd 6's events, by name, as kinds. */
private fun unrealKind(event: String): ServerNoteKind? = when {
    event.endsWith("_CLIENT_CONNECT") -> ServerNoteKind.CONNECT
    event.endsWith("_CLIENT_DISCONNECT") -> ServerNoteKind.EXIT
    event.endsWith("_NICK_CHANGE") || event == "FORCED_NICK_CHANGE" -> ServerNoteKind.NICK
    event == "OPER_SUCCESS" -> ServerNoteKind.OPER
    event == "OPER_FAILED" -> ServerNoteKind.OPER_FAILED
    event == "KILL_COMMAND" || event == "OPER_KILLED_QUARANTINE" -> ServerNoteKind.KILL
    event == "TKL_ADD" || event == "TKL_ADD_TEMPSHUN" -> ServerNoteKind.BAN
    event == "TKL_DEL" || event == "TKL_EXPIRE" || event == "TKL_DEL_TEMPSHUN" -> ServerNoteKind.UNBAN
    event == "SQUIT" || event == "LINK_DISCONNECTED" || event == "LINK_CLOSING" -> ServerNoteKind.NETSPLIT
    event.startsWith("SERVER_LINKED") || event == "SERVER_SYNCED" -> ServerNoteKind.LINK
    event.startsWith("FLOOD_") || event.endsWith("_FLOOD") || event.endsWith("Q_EXCEEDED") ||
        event.startsWith("CONNTHROTTLE_") || event == "SPAMFILTER_MATCH" || event == "ANTIRANDOM_DENIED_USER" -> ServerNoteKind.FLOOD
    event.startsWith("OPEROVERRIDE_") -> ServerNoteKind.OVERRIDE
    event == "WHOIS" -> ServerNoteKind.WHOIS
    event == "CONFIG_RELOAD" || event == "CONFIG_LOADED" -> ServerNoteKind.REHASH
    else -> null
}

// Who: nick (user@host) as Solanum and UnrealIRCd write it; nick!user@host as InspIRCd does.
private const val WHO_PAREN = """(\S+) \(([^@\s]+)@([^)\s]+)\)"""
private const val WHO_BANG = """([^!\s]+)!([^@\s]+)@(\S+)"""

private val PATTERNS: List<Pair<Regex, (MatchResult) -> ServerNote>> = listOf(
    // Connecting.
    // Solanum: Client connecting: nick (user@host) [ip] {class} <account> [realname]
    // UnrealIRCd 6: Client connecting: nick (user@host) [ip] ...
    Regex("""^Client connecting: $WHO_PAREN \[([^\]]*)]""") to { m ->
        note(ServerNoteKind.CONNECT, m, nick = 1, user = 2, host = 3, ip = 4)
    },
    // InspIRCd: Client connecting to server on port 6697 (class main): nick!user@host (ip) [realname]
    Regex("""^Client connecting(?: to \S+?)?(?: on port \d+ \(class [^)]*\))?: $WHO_BANG \(([^)]*)\)""") to { m ->
        note(ServerNoteKind.CONNECT, m, nick = 1, user = 2, host = 3, ip = 4)
    },
    // UnrealIRCd 4 and 5: Client connecting on port 6697: nick (user@host) [class] [secure ...]
    // and Client connecting at server.name: nick (user@host)
    Regex("""^Client connecting (?:on port \d+|at \S+?):? $WHO_PAREN""") to { m ->
        note(ServerNoteKind.CONNECT, m, nick = 1, user = 2, host = 3)
    },
    // Ergo: Client connected [nick] [u:user] [h:host] [ip:ip] [r:realname]
    Regex("""^Client connected \[([^\]]+)] \[u:([^\]]*)] \[h:([^\]]*)] \[ip:([^\]]*)]""") to { m ->
        note(ServerNoteKind.CONNECT, m, nick = 1, user = 2, host = 3, ip = 4)
    },

    // Leaving.
    // UnrealIRCd 6: Client exiting: nick (user@host) [ip] (reason)
    Regex("""^Client exiting: $WHO_PAREN \[([^\]]*)] \((.*)\)$""") to { m ->
        note(ServerNoteKind.EXIT, m, nick = 1, user = 2, host = 3, ip = 4, reason = 5)
    },
    // Solanum: Client exiting: nick (user@host) [reason] [ip]
    Regex("""^Client exiting: $WHO_PAREN \[(.*)] \[([^\]]*)]$""") to { m ->
        note(ServerNoteKind.EXIT, m, nick = 1, user = 2, host = 3, reason = 4, ip = 5)
    },
    // InspIRCd: Client exiting[ on server x]: nick!user@host (ip) [reason]
    Regex("""^Client exiting(?: on server \S+)?: $WHO_BANG \(([^)]*)\) \[(.*)]$""") to { m ->
        note(ServerNoteKind.EXIT, m, nick = 1, user = 2, host = 3, ip = 4, reason = 5)
    },
    // UnrealIRCd 4 and 5: Client exiting: nick (user@host) [reason]; at server: likewise.
    Regex("""^Client exiting(?: at \S+?)?:? $WHO_PAREN \[(.*)]$""") to { m ->
        note(ServerNoteKind.EXIT, m, nick = 1, user = 2, host = 3, reason = 4)
    },
    // Ergo: nick exited the network
    Regex("""^(\S+) exited the network""") to { m -> note(ServerNoteKind.EXIT, m, nick = 1) },

    // Nick changes.
    // Solanum: Nick change: From old to new [user@host]
    Regex("""^Nick change: From (\S+) to (\S+) \[([^@\s]+)@([^\]\s]+)]""") to { m ->
        note(ServerNoteKind.NICK, m, nick = 1, target = 2, user = 3, host = 4)
    },
    // UnrealIRCd 6: Client nick!user@host has changed their nickname to new
    Regex("""^Client $WHO_BANG has changed their nickname to (\S+)""") to { m ->
        note(ServerNoteKind.NICK, m, nick = 1, user = 2, host = 3, target = 4)
    },
    // UnrealIRCd 4 and 5, InspIRCd: nick (user@host) has changed their nickname to new
    Regex("""^$WHO_PAREN has changed (?:their|his/her) nickname to (\S+)""") to { m ->
        note(ServerNoteKind.NICK, m, nick = 1, user = 2, host = 3, target = 4)
    },
    // Ergo: old changed nickname to new
    Regex("""^(\S+) changed nickname to (\S+)""") to { m -> note(ServerNoteKind.NICK, m, nick = 1, target = 2) },

    // Opers.
    Regex("""^(\S+?)(?:!\S+)? (?:\(\S+\) )?is now an? (?:IRC|server|network|global|local) ?[Oo]perator""") to { m ->
        note(ServerNoteKind.OPER, m, nick = 1)
    },
    // InspIRCd: From server: nick!user@host is now a server operator of type X
    Regex("""^From \S+: ([^!\s]+)\S* is now a server operator""") to { m -> note(ServerNoteKind.OPER, m, nick = 1) },
    // Solanum: oper is opering nick with privilege set X
    Regex("""^(\S+) is opering (\S+)""") to { m -> note(ServerNoteKind.OPER, m, by = 1, nick = 2) },
    // Ergo: Client opered up [name, class]
    Regex("""^Client opered up \[([^,\]]+)""") to { m -> note(ServerNoteKind.OPER, m, nick = 1) },
    Regex("""^(?:Failed OPER attempt|Failed oper attempt)(?: by)? (\S+)""") to { m -> note(ServerNoteKind.OPER_FAILED, m, nick = 1) },
    Regex("""^(\S+) failed to log into the \S+ oper account""") to { m -> note(ServerNoteKind.OPER_FAILED, m, nick = 1) },

    // Kills.
    // UnrealIRCd 6: Client killed: nick!user@host [by: oper] (reason)
    Regex("""^Client killed: $WHO_BANG \[by: ([^\]]+)] \((.*)\)$""") to { m ->
        note(ServerNoteKind.KILL, m, nick = 1, user = 2, host = 3, by = 4, reason = 5)
    },
    // Solanum, older UnrealIRCd: Received KILL message for nick (user@host). From oper Path: x (reason)
    Regex("""^Received KILL message for ([^\s(]+).*? From (\S+?)\.?(?: Path: \S+)? \((.*)\)$""") to { m ->
        note(ServerNoteKind.KILL, m, nick = 1, by = 2, reason = 3)
    },
    // InspIRCd: Local kill by oper: nick!user@host (reason)
    Regex("""^(?:Local|Remote) kill by (\S+): ([^!\s]+)\S* \((.*)\)$""") to { m ->
        note(ServerNoteKind.KILL, m, by = 1, nick = 2, reason = 3)
    },

    // Bans: K-, G-, Z-, D-, X-, Q-lines, shuns, spamfilters, RESVs.
    // UnrealIRCd 6: K-Line added: '*@host' [reason: x] [by: oper] [duration: 1h]
    Regex("""^(\S+(?: \S+)?) added: '([^']+)' (?:\[type: [^\]]*] )?(?:\[targets: [^\]]*] )?(?:\[action: [^\]]*] )?\[reason: ([^\]]*)] \[by: ([^\]]+)]""") to { m ->
        note(ServerNoteKind.BAN, m, banType = 1, mask = 2, reason = 3, by = 4)
    },
    // UnrealIRCd 6: K-Line removed: '*@host' [reason: x] [by: oper]  /  expired
    Regex("""^(\S+(?: \S+)?) (?:removed|expired): '([^']+)'(?:.*?\[by: ([^\]]+)])?""") to { m ->
        note(ServerNoteKind.UNBAN, m, banType = 1, mask = 2, by = 3)
    },
    // Solanum: oper added (temporary|global)? K-Line for [user@host] [reason]
    Regex("""^(\S+) added (?:temporary \d+ min\. |global |permanent )?(K-Line|D-Line|X-Line|RESV|G-Line) for \[([^\]]+)] \[(.*)]""") to { m ->
        note(ServerNoteKind.BAN, m, by = 1, banType = 2, mask = 3, reason = 4)
    },
    Regex("""^(\S+) is adding a (?:\S+ min\. |permanent )?(RESV|K-Line|X-Line|D-Line) for \[([^\]]+)]""") to { m ->
        note(ServerNoteKind.BAN, m, by = 1, banType = 2, mask = 3)
    },
    Regex("""^(\S+) (?:has removed|is removing) the (?:temporary |global )?(K-Line|D-Line|X-Line|RESV|G-Line) for:? \[?([^\]\s]+)""") to { m ->
        note(ServerNoteKind.UNBAN, m, by = 1, banType = 2, mask = 3)
    },
    // InspIRCd: oper added a timed K-line on *@host, expires in 1h (on ...): reason
    Regex("""^(\S+) added (?:a )?(?:timed |permanent )?([A-Za-z]+-?line|shun) (?:on|for) (\S+?)[,:]?(?: |$)(?:.*?: (.*))?""", RegexOption.IGNORE_CASE) to { m ->
        note(ServerNoteKind.BAN, m, by = 1, banType = 2, mask = 3, reason = 4)
    },
    Regex("""^(\S+) removed ([A-Za-z]+-?line|shun) (?:on|for) (\S+)""", RegexOption.IGNORE_CASE) to { m ->
        note(ServerNoteKind.UNBAN, m, by = 1, banType = 2, mask = 3)
    },
    Regex("""^Removing expired ([A-Za-z]+-?line|shun) (\S+)""", RegexOption.IGNORE_CASE) to { m ->
        note(ServerNoteKind.UNBAN, m, banType = 1, mask = 2)
    },
    // Ergo: x removed K-Line for mask; x killed N clients with a KLINE
    Regex("""^(\S+) removed ([KD]-Line) for (\S+)""") to { m -> note(ServerNoteKind.UNBAN, m, by = 1, banType = 2, mask = 3) },
    Regex("""^(\S+) \[[^\]]*] killed \d+ clients? with a ([KD]LINE)""") to { m -> note(ServerNoteKind.BAN, m, by = 1, banType = 2) },
    // UnrealIRCd 4 and 5, as mIRC With Speech read: Temporary/Permanent/Global K-Line added for x
    Regex("""^(?:Temporary |Permanent |Global |Expiring )?(\S+-?Line|Shun|Spamfilter) added for (\S+)""", RegexOption.IGNORE_CASE) to { m ->
        note(ServerNoteKind.BAN, m, banType = 1, mask = 2)
    },
    Regex("""^(?:Expiring|Removed) (?:Global )?(\S+-?Line|Shun|Spamfilter) .*?(?:for|on) \(?([^\s)]+)""", RegexOption.IGNORE_CASE) to { m ->
        note(ServerNoteKind.UNBAN, m, banType = 1, mask = 2)
    },

    // Netsplits and links.
    // Solanum: Netsplit a <-> b (3S 120C) (reason)
    Regex("""^Netsplit (\S+ <-> \S+)""") to { m -> note(ServerNoteKind.NETSPLIT, m, target = 1) },
    Regex("""^Netjoin (\S+ <-> \S+)""") to { m -> note(ServerNoteKind.LINK, m, target = 1) },
    Regex("""^(?:Remote )?SQUIT (\S+)(?: from (\S+))? \((.*)\)""") to { m -> note(ServerNoteKind.NETSPLIT, m, target = 1, by = 2, reason = 3) },
    Regex("""^(?:Server \S+ (?:closing link|split from)|Lost server|Server \S+ quit)""", RegexOption.IGNORE_CASE) to { m -> note(ServerNoteKind.NETSPLIT, m) },
    Regex("""^(?:Link with \S+ established|Server \S+ (?:has )?(?:linked|joined|introduced)|\S+ (?:is now synced|linked to))""", RegexOption.IGNORE_CASE) to { m -> note(ServerNoteKind.LINK, m) },

    // Floods, spam and abuse.
    Regex("""(?:flood|spambot|Possible|Connect flooding|spamfilter match|throttl|excess)""", RegexOption.IGNORE_CASE) to { m -> note(ServerNoteKind.FLOOD, m) },

    // Oper override.
    Regex("""^(\S+) (?:is using oper-override|used oper override|used OperOverride)""", RegexOption.IGNORE_CASE) to { m -> note(ServerNoteKind.OVERRIDE, m, by = 1) },

    // A /whois on you: nick (user@host) did a /whois on you.
    Regex("""^(\S+) \(([^@\s]+)@([^)\s]+)\) did a /whois on you""") to { m -> note(ServerNoteKind.WHOIS, m, nick = 1, user = 2, host = 3) },

    // Rehashing.
    Regex("""(?:is rehashing|rehashed|Rehashing|Configuration loaded|configuration file)""", RegexOption.IGNORE_CASE) to { m -> note(ServerNoteKind.REHASH, m) },
)

private fun note(
    kind: ServerNoteKind, m: MatchResult,
    nick: Int = 0, user: Int = 0, host: Int = 0, ip: Int = 0, reason: Int = 0,
    by: Int = 0, target: Int = 0, banType: Int = 0, mask: Int = 0,
): ServerNote {
    fun g(i: Int) = if (i == 0) null else m.groupValues.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() }
    return ServerNote(
        kind, "", nick = g(nick), user = g(user), host = g(host), ip = g(ip), reason = g(reason),
        by = g(by), target = g(target), banType = g(banType), mask = g(mask),
    )
}

/**
 * [raw], a server notice's text, recognised. [unrealJson] is UnrealIRCd's
 * unrealircd.org/json-log tag where it came with one. Always gives a note; [ServerNoteKind.OTHER]
 * where nothing matched.
 */
fun recogniseServerNotice(raw: String, unrealJson: String? = null): ServerNote {
    var text = stripIrcFormatting(raw).trim().replace(PREFIX, "")
    // UnrealIRCd 6 names the event before the words.
    var named: ServerNoteKind? = null
    UNREAL_EVENT.find(text)?.let { m ->
        named = unrealKind(m.groupValues[2])
        text = text.substring(m.range.last + 1)
    }
    if (named == null && unrealJson != null) named = runCatching {
        unrealKind(org.json.JSONObject(unrealJson).optString("event_id"))
    }.getOrNull()
    // InspIRCd labels each with its snomask's name: "CONNECT: ", "QUIT: ", "XLINE: ". The words
    // decide; the label is a guess for words that don't match.
    var labelled: ServerNoteKind? = null
    INSPIRCD_LABEL.find(text)?.let { m ->
        labelled = inspircdKind(m.groupValues[1])
        text = text.substring(m.range.last + 1)
    }
    for ((re, make) in PATTERNS) {
        val m = re.find(text) ?: continue
        val found = make(m).copy(text = text)
        // The event's name decides where it gives one; the words give the details.
        return if (named != null && named != found.kind) found.copy(kind = named!!) else found
    }
    return ServerNote(named ?: labelled ?: ServerNoteKind.OTHER, text)
}
