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
import fail.terrible.dev.heidrun.data.NetworkProfile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ZNC: commands to its modules, playback requests (znc.in/playback), the buffextras module's
// lines, and the network table *status ListNetworks prints. The state they use (zncLastSeen) is
// IrcClient's.

// DALnet's NickServ is addressed at its server, NickServ@services.dal.net, and says "nick is owned".
private val NICKSERV_IDENTIFY = Regex(
    "this nick(?:name)? (?:is|has been) registered|please identify|identify via|/msg nickserv(?:@\\S+)? identify|you have \\d+ seconds to identify|nick(?:name)? is owned",
    RegexOption.IGNORE_CASE,
)
// Anope "Password accepted", Atheme "You are now identified for", Ergo "You're now logged in as",
// QuakeNet's Q "You are now logged in as", OFTC "You are successfully identified as" and "You
// have been automatically identified", Undernet's X "AUTHENTICATION SUCCESSFUL as", GameSurge's
// AuthServ "I recognize you."
private val NICKSERV_IDENTIFIED = Regex(
    "(?:you are|you're) now (?:identified|logged in)|password accepted|you are successfully identified|automatically identified|authentication successful|^i recognize you",
    RegexOption.IGNORE_CASE,
)
// Anope "Password incorrect.", Atheme "Invalid password for", Ergo "Authentication failed: ...",
// X "AUTHENTICATION FAILED as", Q "Username or password incorrect.", OFTC "Identify failed as",
// AuthServ "Incorrect password; please try again."
private val NICKSERV_FAILED = Regex(
    "invalid password|password incorrect|incorrect password|authentication failed|identify failed",
    RegexOption.IGNORE_CASE,
)

/** Services that do NickServ's job under their own names: Undernet's X, QuakeNet's Q, GameSurge's AuthServ. */
private val LOGIN_SERVICES = setOf("x", "q", "authserv")
private val MEMOSERV_NEW = Regex("you have (?:\\d+ )?new memos?|new memo from", RegexOption.IGNORE_CASE)
private val NETSPLIT_REASON = Regex("^[\\w*-]+(?:\\.[\\w*-]+)+ [\\w*-]+(?:\\.[\\w*-]+)+$")

/**
 * The sound for a notice from [from], when it's one of the services' answers with a sound of
 * its own, NickServ being called [nickServ] on the network: NickServ asking you to identify, accepting or refusing the password, or MemoServ saying
 * there's a new memo. Null for any other notice.
 */
internal fun serviceNoticeSound(from: String, text: String, nickServ: String = "NickServ"): AppSound? {
    val who = from.lowercase(java.util.Locale.ROOT)
    val t = stripIrcFormatting(text)
    return when {
        who == "memoserv" && MEMOSERV_NEW.containsMatchIn(t) -> AppSound.MEMO
        who != nickServ.lowercase(java.util.Locale.ROOT) && who !in LOGIN_SERVICES -> null
        NICKSERV_FAILED.containsMatchIn(t) -> AppSound.IDENTIFY_FAILED
        NICKSERV_IDENTIFIED.containsMatchIn(t) -> AppSound.IDENTIFIED
        NICKSERV_IDENTIFY.containsMatchIn(t) -> AppSound.IDENTIFY
        else -> null
    }
}

/** How long channels wait to be joined for NickServ's answer to the Service auth command. */
internal const val IDENTIFY_WAIT_MS = 10_000L

/** NickServ has answered the Service auth command, or you're logged in: channels may be joined. */
internal fun IrcViewModel.identifyAnswered(netId: String) {
    identifyWaits.remove(netId)?.complete(Unit)
}

/**
 * Sends a network's Service auth command, such as /msg NickServ IDENTIFY: a /command as typed,
 * anything else as a raw line.
 */
internal suspend fun IrcViewModel.sendServiceAuth(netId: String, client: IrcClient, command: String) {
    val trimmed = command.trim()
    if (trimmed.isEmpty()) return
    serviceAuthSentAtMs[netId] = System.currentTimeMillis()
    // Q's AUTH: asks for a challenge instead, so the password itself is never sent.
    quakeNetAuth(trimmed)?.let { login ->
        quakeNetLogins[netId] = login
        client.sendRaw("PRIVMSG $QUAKENET_Q :CHALLENGE")
        return
    }
    if (trimmed.startsWith("/")) client.handleSlashCommand(trimmed.drop(1), "*server*")
    else client.sendRaw(trimmed)
}

/**
 * Q's CHALLENGE, from Q itself at CServe.quakenet.org, answered with CHALLENGEAUTH for the login
 * [sendServiceAuth] kept. True when [text] was Q's challenge.
 */
internal fun IrcViewModel.answerQuakeNetChallenge(netId: String, from: String, userHost: String?, text: String): Boolean {
    if (!from.equals("Q", ignoreCase = true) || userHost?.endsWith("@CServe.quakenet.org", ignoreCase = true) != true) return false
    val words = text.trim().split(' ')
    if (words.size < 3 || words[0] != "CHALLENGE") return false
    val (user, password) = quakeNetLogins.remove(netId) ?: return true
    val response = if (QUAKENET_ALGORITHM in words.drop(2)) challengeAuthResponse(user, password, words[1], QUAKENET_ALGORITHM) else null
    if (response == null) {
        append(serverKey(netId), from = null, text = "*** " + appContext.getString(R.string.vm_quakenet_no_challenge, QUAKENET_ALGORITHM),
            doNotify = false, isLocal = true)
        identifyAnswered(netId)
        return true
    }
    runtimes[netId]?.client?.let { c -> viewModelScope.launch { c.sendRaw("PRIVMSG $QUAKENET_Q :CHALLENGEAUTH $user $response $QUAKENET_ALGORITHM") } }
    return true
}

/**
 * NickServ asking you to identify after you've connected, as when services restart or you get your
 * nick back: sends the network's Service auth command again, as ZNC's nickserv module does.
 * Only on the network's own nick, so a password isn't tried for someone else's; only when
 * [userHost] is the NickServ that first spoke on this connection, or the services host set for
 * the network, so one who took the nick while services were away isn't sent it; not when you're logged in already; and
 * not within [REIDENTIFY_GAP_MS] of the last time.
 */
internal fun IrcViewModel.maybeIdentifyAgain(netId: String, userHost: String?) {
    val st = _state.value
    val profile = st.networks.firstOrNull { it.id == netId } ?: return
    if (!profile.identifiesAgain) return
    if (userHost == null || !isTrustedNickServ(profile.nickServHost, nickServUserHost[netId], userHost)) return
    val command = serviceLogin(profile) ?: return
    val conn = st.connections[netId] ?: return
    if (conn.myAccount != null) return
    val myNick = conn.myNick ?: return
    if (casefoldText(netId, myNick) != casefoldText(netId, profile.nick)) return
    val now = System.currentTimeMillis()
    if (now - (serviceAuthSentAtMs[netId] ?: 0L) < REIDENTIFY_GAP_MS) return
    val client = runtimes[netId]?.client ?: return
    serviceAuthSentAtMs[netId] = now
    append(serverKey(netId), from = null, text = "*** " + appContext.getString(R.string.vm_identifying_again),
        doNotify = false, isLocal = true)
    viewModelScope.launch { sendServiceAuth(netId, client, command) }
}

/**
 * NickServ asking you to identify on a network with no login set, neither SASL, a NickServ password
 * nor a Custom login command: offers a password field, once a connection. Only on the network's own nick, from the
 * NickServ trusted as [maybeIdentifyAgain] trusts it, and not through a bouncer.
 */
internal fun IrcViewModel.maybeOfferIdentify(netId: String, userHost: String?) {
    val st = _state.value
    val profile = st.networks.firstOrNull { it.id == netId } ?: return
    if (profile.isBouncer || profile.saslEnabled || serviceLogin(profile) != null) return
    if (userHost == null || !isTrustedNickServ(profile.nickServHost, nickServUserHost[netId], userHost)) return
    val conn = st.connections[netId] ?: return
    if (conn.myAccount != null) return
    val myNick = conn.myNick ?: return
    if (casefoldText(netId, myNick) != casefoldText(netId, profile.nick)) return
    if (!identifyOffered.add(netId)) return
    _state.update { s -> s.copy(identifyPrompts = s.identifyPrompts + IdentifyPrompt(netId, myNick)) }
}

/**
 * The identify offer's answer: [password] sent to NickServ, or null for Not now. With [save], the
 * login is kept for next time: as SASL where the network offers it over TLS, which logs in before
 * anything is joined, else as the network's NickServ password.
 */
fun IrcViewModel.answerIdentify(password: String?, save: Boolean) {
    val p = _state.value.identifyPrompts.firstOrNull() ?: return
    _state.update { s -> s.copy(identifyPrompts = s.identifyPrompts.drop(1)) }
    if (password.isNullOrEmpty()) return
    val profile = _state.value.networks.firstOrNull { it.id == p.netId } ?: return
    val client = runtimes[p.netId]?.client ?: return
    serviceAuthSentAtMs[p.netId] = System.currentTimeMillis()
    viewModelScope.launch { client.sendRaw("PRIVMSG ${profile.nickServ} :IDENTIFY ${p.nick} $password") }
    if (!save) return
    val sasl = profile.useTls && client.offeredCaps().any { it.substringBefore('=').equals("sasl", ignoreCase = true) }
    viewModelScope.launch {
        if (sasl) {
            repo.secretStore.setSaslPassword(p.netId, password)
            savedOrSaid { repo.updateNetworkProfile(p.netId) { it.copy(saslEnabled = true, saslMechanism = SaslMechanism.PLAIN, saslAuthcid = p.nick) } }
        } else {
            repo.secretStore.setNickServPassword(p.netId, password)
        }
    }
}

/**
 * The login sent to services on connecting and when NickServ asks again: the network's NickServ
 * password as an IDENTIFY for its nick, else its Custom login command; null with neither.
 */
internal fun IrcViewModel.serviceLogin(profile: NetworkProfile): String? {
    val password = runCatching { repo.secretStore.getNickServPassword(profile.id) }.getOrNull()?.takeIf { it.isNotEmpty() }
    return password?.let { "/msg ${profile.nickServ} IDENTIFY ${profile.nick} $it" }
        ?: profile.serviceAuthCommand?.takeIf { it.isNotBlank() }
}

/** The network's NickServ, by the nick its profile gives, NickServ when it gives none. */
internal val NetworkProfile.nickServ: String get() = nickServName.trim().ifBlank { "NickServ" }

/** Whether NickServ's asking is answered here: as the profile has it, else not through a bouncer. */
internal val NetworkProfile.identifiesAgain: Boolean get() = identifyAgain ?: !isBouncer

/**
 * Whether a NickServ from [userHost] is the network's own: from the [configured] user@host or
 * host, or, with none set, from the one [firstSeen] after connecting.
 */
internal fun isTrustedNickServ(configured: String, firstSeen: String?, userHost: String): Boolean {
    val want = configured.trim()
    if (want.isEmpty()) return userHost.equals(firstSeen, ignoreCase = true)
    return if ('@' in want) userHost.equals(want, ignoreCase = true)
    else userHost.substringAfter('@').equals(want, ignoreCase = true)
}

/** How long after identifying NickServ's asking is taken as part of that, and not answered again. */
private const val REIDENTIFY_GAP_MS = 30_000L

/** Whether a quit's [reason] is a netsplit's: the two servers that parted, such as "a.libera.chat b.libera.chat". */
internal fun isNetsplitReason(reason: String?): Boolean = reason != null && NETSPLIT_REASON.matches(reason.trim())

/** The key in IrcClient.historyExpectUntil standing for every buffer, once ZNC's playback is asked for. */
internal const val ALL_BUFFERS = "*"

/**
 * ZNC's own command for [command] to the module [module]: `ZNC *playback PLAY * 0`. The words go
 * as they are, with no colon added: ZNC joins them again into the module's command line, with a
 * colon only where the line had one. Null when there's nothing to send.
 */
internal fun zncCommandLine(module: String, command: String): String? {
    val words = command.replace("\r", "").replace("\n", " ").trim()
    if (words.isEmpty()) return null
    return "ZNC *${module.removePrefix("*")} $words"
}

/**
 * Asks ZNC's playback module, once after connecting, for what it held back while this client
 * was away: every channel and query at once, from the newest line seen on this network,
 * or all of it under [ZncPlayback.ALL]. Then clears it if the network says so;
 * ZNC sends the whole playback before it reads the next command, so only what was played goes.
 */
internal suspend fun IrcClient.zncPlayAll() {
    val from = if (config.zncPlayback == ZncPlayback.ALL) 0.0 else zncNewestSeen()
    zncCommandLine("*playback", "PLAY * ${zncTime(from)}")?.let { sendBackground(it) }
    if (config.zncClearAfterPlayback) zncCommandLine("*playback", "CLEAR *")?.let { sendBackground(it) }
    // ZNC answers this only once the playback is sent, so the answer says it's all in.
    sendBackground("PING :$ZNC_PLAYED_TOKEN")
}

/** The PING sent after asking for ZNC's playback, whose answer means it has all arrived. */
internal const val ZNC_PLAYED_TOKEN = "heidrun-played"

/**
 * How far this network had caught up, in epoch seconds; 0 for not yet, so all ZNC holds is
 * played and what's already here is dropped as a duplicate. Saved only once a playback was all
 * in, then by any line seen live, a join or nick change as well as a message, shown or not: a
 * line played back before the connection dropped says nothing of the buffers still to come.
 */
internal fun IrcClient.zncNewestSeen(): Double = config.caughtUpTo.values.maxOrNull() ?: 0.0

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
        return IrcEvent.Topic(channel, m.groupValues[2], setter = nick(m.groupValues[1]), timeMs = timeMs, isHistory = true, replayed = true)
    }
    BUFFEXTRAS_MODE.find(text)?.let { m ->
        return IrcEvent.ChannelModeLine(channel, modeLine(nick(m.groupValues[1]), m.groupValues[2].trimEnd()), timeMs = timeMs, isHistory = true)
    }
    return null
}

/**
 * Parse one row of ZNC's `*status ListNetworks` table into a [IrcEvent.BouncerNetwork], or null if
 * it isn't a network row. A row starts and ends with `|`, has at least four cells and "Yes" or "No"
 * in the second. The network name serves as id and name; the server cell is the connected server's
 * own name, and Yes/No become connected/disconnected.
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

    // The header row is told apart by its "On IRC" cell, so a network named "network" is kept.
    if (name.isEmpty()) return null
    if (!onirc.equals("Yes", ignoreCase = true) && !onirc.equals("No", ignoreCase = true)) return null

    // ZNC fills the IRC Server cell with the name the server gave itself on connecting, such as
    // copper.libera.chat, not the address it connects to, and leaves it empty while it isn't
    // connected; it's kept as that, not as a host.
    val attrs = LinkedHashMap<String, String>()
    attrs["name"] = name
    if (server.isNotEmpty()) attrs["server"] = server
    attrs["state"] = if (onirc.equals("Yes", ignoreCase = true)) "connected" else "disconnected"

    // ZNC has no opaque netid; the name doubles as the stable id.
    return IrcEvent.BouncerNetwork(networkId = name, attrs = attrs)
}
