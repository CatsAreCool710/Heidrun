/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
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
import fail.terrible.dev.heidrun.ui.IRC_COMMANDS
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Commands that act on Heidrun rather than the server: /help, /echo, /timer, /allserv, /allchan,
 * /cap, /hilight and /filter.
 */

private fun IrcViewModel.say(key: String, text: String) =
    append(key, from = null, text = "*** $text", isLocal = true, doNotify = false)

/** /help: every command; /help <command>: how it's typed and what it does. */
internal fun IrcViewModel.helpCommand(key: String, arg: String) {
    val name = arg.trim().removePrefix("/").lowercase().substringBefore(' ')
    val scripts = if (scriptEngineDelegate.isInitialized()) scriptEngine.commandNames().sorted() else emptyList()
    val aliases = _state.value.settings.commandAliases
    if (name.isEmpty()) {
        say(key, appContext.getString(R.string.vm_help_list, IRC_COMMANDS.map { it.name }.distinct().sorted().joinToString(", ")))
        if (aliases.isNotEmpty()) say(key, appContext.getString(R.string.vm_help_aliases, aliases.keys.sorted().joinToString(", ")))
        if (scripts.isNotEmpty()) say(key, appContext.getString(R.string.vm_help_scripts, scripts.joinToString(", ")))
        say(key, appContext.getString(R.string.vm_help_more))
        return
    }
    val c = IRC_COMMANDS.firstOrNull { it.name == name }
    val text = when {
        c != null -> c.usage + ": " + (c.descriptionRes?.let { appContext.getString(it) } ?: c.description.orEmpty())
        name in aliases -> appContext.getString(R.string.vm_help_alias, name, aliases.getValue(name))
        name in scripts -> scriptHelp(name) ?: appContext.getString(R.string.vm_help_script_command, name)
        else -> appContext.getString(R.string.vm_help_unknown, name)
    }
    say(key, text)
}

/** What a script says of [command] in its header, as `; @help command What it does`, if anything. */
internal fun IrcViewModel.scriptHelp(command: String): String? =
    scriptManager.list().asSequence().mapNotNull { scriptManager.read(it.name) }
        .mapNotNull { src -> Regex("(?m)^;+\\s*@help\\s+/?" + Regex.escape(command) + "\\s+(\\S.*)$").find(src)?.groupValues?.get(1)?.trim() }
        .firstOrNull()?.let { "/$command: $it" }

/**
 * A buffer as said on moving to it: its name and network, and how many unread lines and mentions
 * it has, when it has any.
 */
internal fun IrcViewModel.spokenBufferName(key: String): String {
    val (netId, name) = splitKey(key)
    val st = _state.value
    val shown = if (name == "*server*") appContext.getString(R.string.window_server_buffer) else name
    val buf = st.buffers[key]
    val unread = buf?.unread ?: 0
    val mentions = buf?.highlights ?: 0
    return if (unread > 0 || mentions > 0) appContext.getString(R.string.window_spoken_counts, shown, networkDisplayName(netId), unread, mentions)
    else appContext.getString(R.string.window_spoken, shown, networkDisplayName(netId))
}

/** /cap: the IRCv3 capabilities in use on this network, without asking the server again. */
internal fun IrcViewModel.capCommand(netId: String, key: String) {
    val caps = runtimes[netId]?.client?.enabledCaps().orEmpty().sorted()
    say(key, if (caps.isEmpty()) appContext.getString(R.string.vm_cap_none) else appContext.getString(R.string.vm_cap_list, caps.joinToString(", ")))
}

/** The command [arg] as typed, with its slash; null for one that would run /allserv or /allchan again. */
private fun commandOf(arg: String): String? {
    val c = arg.trim().let { if (it.startsWith("/")) it else "/$it" }
    val name = c.drop(1).substringBefore(' ').lowercase()
    return c.takeIf { c.length > 1 && name !in setOf("allserv", "allchan") }
}

/**
 * How deep the command /allserv or /allchan runs is in aliases: near the limit, so an alias in it
 * still runs, once, but one that comes back to /allserv or /allchan finds itself at the limit
 * and is refused. Passed on as it is, each one would run the next on every network or channel
 * with the depth started again, without end.
 */
private fun allDepth(aliasDepth: Int) = maxOf(aliasDepth + 1, IrcViewModel.MAX_ALIAS_DEPTH - 1)

/** /allserv <command>: the command on every connected network, as typed in its server buffer. */
internal fun IrcViewModel.allservCommand(key: String, arg: String, aliasDepth: Int) {
    val command = commandOf(arg) ?: return say(key, appContext.getString(R.string.vm_allserv_usage))
    if (aliasDepth >= IrcViewModel.MAX_ALIAS_DEPTH) return say(key, appContext.getString(R.string.vm_all_nested))
    for (net in _state.value.connections.filterValues { it.connected }.keys) sendInputInternal(command, allDepth(aliasDepth), serverKey(net))
}

/** /allchan <command>: the command in every channel on this network. */
internal fun IrcViewModel.allchanCommand(netId: String, key: String, arg: String, aliasDepth: Int) {
    val command = commandOf(arg) ?: return say(key, appContext.getString(R.string.vm_allchan_usage))
    if (aliasDepth >= IrcViewModel.MAX_ALIAS_DEPTH) return say(key, appContext.getString(R.string.vm_all_nested))
    for (chan in conversationKeys(netId).filter { isChannelOnNet(netId, splitKey(it).second) }) sendInputInternal(command, allDepth(aliasDepth), chan)
}

/** A command run every [seconds], [times] times or with 0 until stopped, from where it was started. */
internal class CommandTimer(val seconds: Int, val times: Int, val command: String, val job: Job) {
    @Volatile var ran = 0
}

/**
 * /timer: the timers running. /timer <name> <times> <seconds> <command>: run the command every so
 * many seconds, that many times, or 0 for until stopped. /timer <name> off, or /timer off for all.
 */
internal fun IrcViewModel.timerCommand(key: String, arg: String) {
    val words = arg.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    when {
        words.isEmpty() -> {
            if (commandTimers.isEmpty()) return say(key, appContext.getString(R.string.vm_timer_none))
            for ((name, t) in commandTimers) {
                val left = if (t.times == 0) appContext.getString(R.string.vm_timer_forever) else (t.times - t.ran).toString()
                say(key, appContext.getString(R.string.vm_timer_line, name, t.seconds, left, t.command))
            }
        }
        words.size == 1 && words[0].equals("off", ignoreCase = true) -> {
            commandTimers.values.forEach { it.job.cancel() }
            commandTimers.clear()
            say(key, appContext.getString(R.string.vm_timer_all_stopped))
        }
        words.size == 2 && words[1].equals("off", ignoreCase = true) -> {
            val t = commandTimers.remove(words[0]) ?: return say(key, appContext.getString(R.string.vm_timer_unknown, words[0]))
            t.job.cancel()
            say(key, appContext.getString(R.string.vm_timer_stopped, words[0]))
        }
        words.size >= 4 && words[1].toIntOrNull() != null && words[2].toIntOrNull() != null -> {
            val name = words[0]
            val times = words[1].toInt().coerceIn(0, 10_000)
            val seconds = words[2].toInt().coerceIn(1, 86_400)
            val command = arg.trim().split(Regex("\\s+"), limit = 4)[3].let { if (it.startsWith("/")) it else "/say $it" }
            commandTimers.remove(name)?.job?.cancel()
            lateinit var timer: CommandTimer
            val job = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                while (timer.times == 0 || timer.ran < timer.times) {
                    delay(seconds * 1000L)
                    // Its conversation closed, it stops, rather than run wherever you are.
                    if (!_state.value.buffers.containsKey(key)) break
                    timer.ran++
                    sendInput(command, key)
                }
                commandTimers.remove(name, timer)
            }
            timer = CommandTimer(seconds, times, command, job)
            commandTimers[name] = timer
            // Started only once it's kept: a launch that ran at once read the timer before it was there.
            job.start()
            say(key, appContext.getString(R.string.vm_timer_started, name, command, seconds))
        }
        else -> say(key, appContext.getString(R.string.vm_timer_usage))
    }
}

/** /hilight: the words that highlight you; /hilight <word> adds one, /hilight -<word> or /dehilight <word> removes it. */
internal fun IrcViewModel.hilightCommand(key: String, cmd: String, arg: String) {
    val word = arg.trim()
    val words = _state.value.settings.extraHighlightWords
    val removing = cmd == "dehilight" || word.startsWith("-")
    val w = word.removePrefix("-").trim()
    when {
        w.isEmpty() && !removing -> say(key, if (words.isEmpty()) appContext.getString(R.string.vm_hilight_none)
            else appContext.getString(R.string.vm_hilight_list, words.joinToString(", ")))
        w.isEmpty() -> say(key, appContext.getString(R.string.vm_hilight_usage))
        removing -> {
            if (words.none { it.equals(w, ignoreCase = true) }) return say(key, appContext.getString(R.string.vm_hilight_not_there, w))
            updateSettings { copy(extraHighlightWords = extraHighlightWords.filterNot { it.equals(w, ignoreCase = true) }) }
            say(key, appContext.getString(R.string.vm_hilight_removed, w))
        }
        else -> {
            if (words.none { it.equals(w, ignoreCase = true) }) updateSettings { copy(extraHighlightWords = extraHighlightWords + w) }
            say(key, appContext.getString(R.string.vm_hilight_added, w))
        }
    }
}

/**
 * /filter: the patterns that hide messages; /filter <pattern> adds one, /filter -<pattern> removes
 * it, /filter clear removes them all. A pattern is matched against a message's text, ignoring case;
 * * stands for anything. Only others' messages are hidden, never yours or Heidrun's own lines.
 * /filter here does the same for the channel it's typed in alone; see [filterHereCommand].
 */
internal fun IrcViewModel.filterCommand(key: String, arg: String) {
    val p = arg.trim()
    if (p.substringBefore(' ').equals("here", ignoreCase = true)) return filterHereCommand(key, p.substringAfter(' ', "").trim())
    val filters = _state.value.settings.lineFilters
    when {
        p.isEmpty() -> {
            // This channel's own too, where it has any.
            val here = if (isChannelOnNet(splitKey(key).first, splitKey(key).second)) channelPrefsFor(key).lineFilters else emptyList()
            if (filters.isNotEmpty()) say(key, appContext.getString(R.string.vm_filter_list, filters.joinToString(", ")))
            else if (here.isEmpty()) say(key, appContext.getString(R.string.vm_filter_none))
            if (here.isNotEmpty()) say(key, appContext.getString(R.string.vm_filter_here_list, here.joinToString(", ")))
        }
        p.equals("clear", ignoreCase = true) -> {
            updateSettings { copy(lineFilters = emptyList()) }
            say(key, appContext.getString(R.string.vm_filter_cleared))
        }
        p.startsWith("-") -> {
            val pattern = p.drop(1).trim()
            if (filters.none { it == pattern }) return say(key, appContext.getString(R.string.vm_filter_not_there, pattern))
            updateSettings { copy(lineFilters = lineFilters - pattern) }
            say(key, appContext.getString(R.string.vm_filter_removed, pattern))
        }
        else -> {
            if (p !in filters) updateSettings { copy(lineFilters = lineFilters + p) }
            say(key, appContext.getString(R.string.vm_filter_added, p))
        }
    }
}

/**
 * /filter here: this channel's own patterns; with [p], adds it, -[p] removes it and clear removes
 * them all. They hide what /filter's would, but in this channel only, and never what mentions you.
 */
private fun IrcViewModel.filterHereCommand(key: String, p: String) {
    if (!isChannelOnNet(splitKey(key).first, splitKey(key).second)) return say(key, appContext.getString(R.string.vm_filter_here_channels))
    val prefs = channelPrefsFor(key)
    val filters = prefs.lineFilters
    when {
        p.isEmpty() -> say(key, if (filters.isEmpty()) appContext.getString(R.string.vm_filter_here_none)
            else appContext.getString(R.string.vm_filter_here_list, filters.joinToString(", ")))
        p.equals("clear", ignoreCase = true) -> {
            setChannelPrefs(key, prefs.copy(lineFilters = emptyList()))
            say(key, appContext.getString(R.string.vm_filter_here_cleared))
        }
        p.startsWith("-") -> {
            val pattern = p.drop(1).trim()
            if (pattern !in filters) return say(key, appContext.getString(R.string.vm_filter_here_not_there, pattern))
            setChannelPrefs(key, prefs.copy(lineFilters = filters - pattern))
            say(key, appContext.getString(R.string.vm_filter_here_removed, pattern))
        }
        else -> {
            if (p !in filters) setChannelPrefs(key, prefs.copy(lineFilters = filters + p))
            say(key, appContext.getString(R.string.vm_filter_here_added, p))
        }
    }
}

/** Whether [text] matches one of the patterns of [bufferKey]'s own, when it's a channel. */
internal fun IrcViewModel.channelFilters(bufferKey: String, text: String): Boolean {
    val filters = channelPrefsFor(bufferKey).lineFilters
    return filters.isNotEmpty() && splitKey(bufferKey).let { (net, name) -> isChannelOnNet(net, name) } && lineFiltered(filters, text)
}

/** Whether [text] matches one of [filters], as /filter has them. */
internal fun lineFiltered(filters: List<String>, text: String): Boolean {
    if (filters.isEmpty()) return false
    val plain = stripIrcFormatting(text)
    return filters.any { f ->
        val rx = f.split('*').joinToString(".*") { Regex.escape(it) }
        Regex("(?is)" + if (f.contains('*')) "^$rx$" else ".*$rx.*").matches(plain)
    }
}

/** /uptime: how long Heidrun and the phone have been running, in words. */
internal fun IrcViewModel.uptimeCommand(key: String) {
    val app = android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
    val phone = android.os.SystemClock.elapsedRealtime()
    say(key, appContext.getString(R.string.vm_uptime, spokenDuration(app / 1000), spokenDuration(phone / 1000)))
}

/** /awaytell [on|off|list]: whether the channel in [key] is told as you go away, or which of its network's are. */
internal fun IrcViewModel.awayTellCommand(key: String, arg: String) {
    val (netId, name) = splitKey(key)
    if (arg.equals("list", ignoreCase = true)) {
        val cases = runtimes[netId]?.client?.joinedChannelCases?.values.orEmpty()
        val told = _state.value.channelPrefs.filterValues { it.tellAway }.keys.map { splitKey(it) }
            .filter { it.first.equals(netId, ignoreCase = true) }
            .map { (_, c) -> cases.firstOrNull { it.equals(c, ignoreCase = true) } ?: c }.sorted()
        return say(key, if (told.isEmpty()) appContext.getString(R.string.vm_awaytell_none) else appContext.getString(R.string.vm_awaytell_list, told.joinToString(", ")))
    }
    val prefs = channelPrefsFor(key)
    val want = when (arg.lowercase()) {
        "" -> !prefs.tellAway
        "on" -> true
        "off" -> false
        else -> null
    }
    if (want == null || !isChannelOnNet(netId, name)) return say(key, appContext.getString(R.string.vm_awaytell_usage))
    setChannelPrefs(key, prefs.copy(tellAway = want))
    say(key, appContext.getString(if (want) R.string.vm_awaytell_on else R.string.vm_awaytell_off, name))
}

/** The most people /awaylist lists, a line each. */
private const val MAX_AWAY_LISTED = 50

/** /awaylist [channel]: who in a channel we're in is away, how long for when that's known, and their away message. */
internal fun IrcViewModel.awayListCommand(key: String, arg: String) {
    val (netId, here) = splitKey(key)
    val chan = arg.substringBefore(' ').ifEmpty { here }
    val names = _state.value.nicklists[resolveBufferKey(netId, chan)].orEmpty()
    if (!isChannelOnNet(netId, chan) || names.isEmpty()) return say(key, appContext.getString(R.string.vm_awaylist_usage))
    val messages = nickAwayState[netId].orEmpty()
    val away = names.map { parseNickWithPrefixes(netId, it).first }.filter { casefoldText(netId, it) in messages }.sortedBy { casefoldText(netId, it) }
    if (away.isEmpty()) return say(key, appContext.getString(R.string.vm_awaylist_none, chan))
    say(key, appContext.getString(R.string.vm_awaylist_head, chan, away.size))
    for (nick in away.take(MAX_AWAY_LISTED)) {
        val message = messages[casefoldText(netId, nick)]?.takeIf { it.isNotBlank() && it != "*" }
        say(key, nick + awayFor(netId, nick)?.let { " ($it)" }.orEmpty() + message?.let { ": $it" }.orEmpty())
    }
    if (away.size > MAX_AWAY_LISTED) say(key, appContext.getString(R.string.vm_awaylist_more, away.size - MAX_AWAY_LISTED))
}

/** /lag all: each connected network's lag, as last measured. */
internal fun IrcViewModel.lagCheckCommand(key: String) {
    val st = _state.value
    val connected = st.networks.filter { st.connections[it.id]?.connected == true }
    if (connected.isEmpty()) return say(key, appContext.getString(R.string.vm_lag_none))
    for (n in connected) {
        val lag = st.connections[n.id]?.lagMs
        say(key, if (lag != null) appContext.getString(R.string.vm_lag_line, n.name, lag) else appContext.getString(R.string.vm_lag_unknown, n.name))
    }
}

/** /knockout <nick> [minutes] [reason]: kick-ban from this channel, the ban lifted after [minutes], 5 if none. */
internal fun IrcViewModel.knockoutCommand(key: String, arg: String) {
    val chan = splitKey(key).second
    val words = arg.split(Regex("\\s+")).filter { it.isNotBlank() }
    val nick = words.firstOrNull()
    if (nick == null || !isChannelOnNet(splitKey(key).first, chan)) return say(key, appContext.getString(R.string.vm_knockout_usage))
    val minutes = words.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 24 * 60)
    val reason = words.drop(if (minutes != null) 2 else 1).joinToString(" ")
    // The ban lifted is the one set: by host when it's known, else by nick, as a host learned
    // later by WHOIS couldn't be lifted. A mask is lifted as typed.
    val client = runtimes[splitKey(key).first]?.client
    val host = client?.userHostOf(nick)?.substringAfter('@')
    val (type, mask) = when {
        client?.looksLikeRawMask(nick) == true -> "nick" to nick
        host != null -> "host" to "*!*@$host"
        else -> "nick" to "$nick!*@*"
    }
    sendInput("/kb $chan $nick $type $reason".trim(), key)
    timerCommand(key, "knockout_${nick.lowercase()} 1 ${(minutes ?: 5) * 60} /unban $chan $mask")
}

/** /beep: a short beep, at the notification volume. */
internal fun IrcViewModel.beepCommand() {
    runCatching {
        val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 80)
        tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 200)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, 400)
    }
}

/** /charset [name]: this network's text encoding, shown or set; "auto" detects it. */
internal fun IrcViewModel.charsetCommand(key: String, arg: String) {
    val netId = splitKey(key).first
    val net = _state.value.networks.firstOrNull { it.id == netId } ?: return
    if (arg.isBlank()) return say(key, appContext.getString(R.string.vm_charset_now, net.name, net.encoding))
    val name = if (arg.equals("auto", ignoreCase = true)) "auto" else arg
    if (name != "auto" && runCatching { java.nio.charset.Charset.isSupported(name) }.getOrDefault(false).not()) {
        return say(key, appContext.getString(R.string.vm_charset_bad, arg))
    }
    viewModelScope.launch {
        if (!savedOrSaid { repo.updateNetworkProfile(netId) { it.copy(encoding = name) } }) return@launch
        say(key, appContext.getString(R.string.vm_charset_set, net.name, name))
    }
}

/**
 * /trust [fingerprint | list | reset]: this network's trusted certificates, for a server whose
 * certificate isn't checked. Alone, it trusts the one a connection just stopped at, first seen
 * or changed, and connects again; with a SHA-256 fingerprint it adds that one.
 */
internal fun IrcViewModel.trustCommand(key: String, arg: String) {
    val netId = splitKey(key).first
    val net = _state.value.networks.firstOrNull { it.id == netId } ?: return
    val trusted = listOfNotNull(net.tlsTofuFingerprint?.takeIf { it.isNotBlank() }) + net.tlsTofuFingerprints
    when (arg.lowercase()) {
        "list" -> {
            say(key, if (trusted.isEmpty()) appContext.getString(R.string.vm_trust_none, net.name)
                else appContext.getString(R.string.vm_trust_list, net.name, trusted.joinToString(", ")))
            if (trusted.isNotEmpty() && !net.allowInvalidCerts) say(key, appContext.getString(R.string.vm_trust_unused))
        }
        "reset" -> viewModelScope.launch {
            val forget: (NetworkProfile) -> NetworkProfile = { it.copy(tlsTofuFingerprint = null, tlsTofuFingerprints = emptySet()) }
            runCatching { repo.updateNetworkProfile(netId, forget) }
                .onFailure { t -> return@launch say(key, appContext.getString(R.string.vm_tls_persist_fail, t.message)) }
            editedToo(netId, forget)
            say(key, appContext.getString(R.string.vm_trust_reset, net.name))
        }
        "" -> {
            val conn = _state.value.connections[netId]
            val waiting = conn?.tlsPinFirstSeenFp ?: conn?.tlsPinMismatchActualFp?.takeIf { conn.tlsPinMismatch }
                ?: return say(key, appContext.getString(R.string.vm_trust_nothing, net.name))
            trustFingerprint(key, netId, waiting)
        }
        else -> {
            val fp = sha256Fingerprint(arg) ?: return say(key, appContext.getString(R.string.vm_trust_usage))
            if (trusted.any { sha256Fingerprint(it) == fp }) {
                return say(key, appContext.getString(R.string.vm_trust_already, fp, net.name))
            }
            trustFingerprint(key, netId, fp)
        }
    }
}

/**
 * Trust [fp] on [netId]: the first pin, or one beside the others. The certificate a connection
 * just stopped at connects again, as the network settings' buttons for it do.
 */
private fun IrcViewModel.trustFingerprint(key: String, netId: String, fp: String) {
    val conn = _state.value.connections[netId]
    if (conn?.tlsPinFirstSeenFp.equals(fp, ignoreCase = true)) return trustFirstCertificate(netId)
    val changed = conn?.tlsPinMismatch == true && conn.tlsPinMismatchActualFp.equals(fp, ignoreCase = true)
    val add: (NetworkProfile) -> NetworkProfile = {
        if (it.tlsTofuFingerprint.isNullOrBlank()) it.copy(tlsTofuFingerprint = fp)
        else it.copy(tlsTofuFingerprints = it.tlsTofuFingerprints + fp)
    }
    viewModelScope.launch {
        runCatching { repo.updateNetworkProfile(netId, add) }
            .onFailure { t -> return@launch say(key, appContext.getString(R.string.vm_tls_persist_fail, t.message)) }
        editedToo(netId, add)
        val net = _state.value.networks.firstOrNull { it.id == netId }
        say(key, appContext.getString(R.string.vm_trust_added, fp, net?.name.orEmpty()))
        if (net?.allowInvalidCerts == false) say(key, appContext.getString(R.string.vm_trust_unused))
        if (changed) {
            setNetConn(netId) { it.copy(tlsPinMismatch = false, tlsPinMismatchActualFp = null) }
            connectNetwork(netId, force = true, clearAuthBlock = true)
        }
    }
}

/** A change to the certificates a network trusts, from its settings' buttons. */
enum class TrustChange {
    /** The names the certificate a connection stopped at is for. */
    TRUST_NAMES,
    /** Every name accepted before. */
    FORGET_NAMES,
    /** The certificate a connection stopped at, beside those pinned. */
    TRUST_SERVER_TOO,
    /** Every pinned certificate, so the next connection stops at the server's. */
    RESET,
}

/**
 * Makes [change] to the certificates [netId] trusts, from its open settings: saved, and made in
 * their copy too, so what's typed there stays and saving it later can't undo this. The settings
 * stay open, and the result is said there.
 */
fun IrcViewModel.changeTrust(netId: String, change: TrustChange) {
    val conn = _state.value.connections[netId]
    val name = _state.value.networks.firstOrNull { it.id == netId }?.name ?: return
    val ids = conn?.tlsHostnameMismatchIdentities
    val fp = conn?.tlsPinMismatchActualFp
    val edit: (NetworkProfile) -> NetworkProfile = when (change) {
        TrustChange.TRUST_NAMES -> if (ids == null) return else ({ it.copy(tlsAcceptedIdentities = ids.toSet()) })
        TrustChange.FORGET_NAMES -> ({ it.copy(tlsAcceptedIdentities = emptySet()) })
        TrustChange.TRUST_SERVER_TOO -> if (fp == null) return else ({ it.copy(tlsTofuFingerprints = it.tlsTofuFingerprints + fp) })
        TrustChange.RESET -> ({ it.copy(tlsTofuFingerprint = null, tlsTofuFingerprints = emptySet()) })
    }
    val done = when (change) {
        TrustChange.TRUST_NAMES -> appContext.getString(R.string.vm_cert_names_trusted, name)
        TrustChange.FORGET_NAMES -> appContext.getString(R.string.vm_cert_names_untrusted, name)
        TrustChange.TRUST_SERVER_TOO -> appContext.getString(R.string.vm_trust_added, fp, name)
        TrustChange.RESET -> appContext.getString(R.string.vm_trust_reset, name)
    }
    viewModelScope.launch {
        if (!savedOrSaid { repo.updateNetworkProfile(netId, edit) }) return@launch
        editedToo(netId, edit)
        // What the connection stopped at is answered, so its buttons go, and the next connection
        // may go ahead.
        setNetConn(netId) { it.copy(tlsPinMismatch = false, tlsPinMismatchActualFp = null, tlsHostnameMismatchIdentities = null) }
        authBlockedReconnect.remove(netId)
        feedback(done, Feedback.RESULT)
    }
}

/** [edit] the network settings' open copy of [netId] too, so saving that can't undo it. */
private fun IrcViewModel.editedToo(netId: String, edit: (NetworkProfile) -> NetworkProfile) {
    _state.update { st -> st.copy(editingNetwork = st.editingNetwork?.let { if (it.id == netId) edit(it) else it }) }
}

/** [raw] as a SHA-256 fingerprint, lower case with colons, whatever separates its pairs; null if it isn't one. */
internal fun sha256Fingerprint(raw: String): String? {
    val hex = raw.filter { it != ':' && it != ' ' && it != '-' }.lowercase()
    if (hex.length != 64 || hex.any { it !in '0'..'9' && it !in 'a'..'f' }) return null
    return hex.chunked(2).joinToString(":")
}

/** /log [on|off]: whether chat logs are kept, shown or switched. */
internal fun IrcViewModel.logCommand(key: String, arg: String) {
    when (arg.lowercase()) {
        "on" -> updateSettings { copy(loggingEnabled = true) }
        "off" -> updateSettings { copy(loggingEnabled = false) }
        "" -> {}
        else -> return say(key, appContext.getString(R.string.vm_log_usage))
    }
    val on = when (arg.lowercase()) { "on" -> true; "off" -> false; else -> _state.value.settings.loggingEnabled }
    say(key, appContext.getString(if (on) R.string.vm_log_on else R.string.vm_log_off))
}

/**
 * /lagcheck and /mylag: this network's lag measured now. /lagcheck says it to you; /mylag says it in
 * the channel or query, for others to see. No answer within 10 seconds is said as well.
 */
internal fun IrcViewModel.lagNowCommand(key: String, toChannel: Boolean) {
    val netId = splitKey(key).first
    val rt = runtimes[netId]
    val net = _state.value.networks.firstOrNull { it.id == netId }
    if (rt == null || net == null || _state.value.connections[netId]?.connected != true) {
        return say(key, appContext.getString(R.string.vm_lag_none))
    }
    val asked = key to toChannel
    lagChecks[netId] = asked
    viewModelScope.launch {
        rt.client.checkLagNow()
        kotlinx.coroutines.delay(10_000)
        // This check's own entry only: a later one has put its own there, with its own ten seconds.
        if (lagChecks[netId] === asked && lagChecks.remove(netId, asked)) say(key, appContext.getString(R.string.vm_lag_no_answer, net.name))
    }
}

/** A fresh lag measured for [netId]: said where /lagcheck or /mylag asked for it, if one did. */
internal fun IrcViewModel.lagMeasured(netId: String, lagMs: Long) {
    val (key, toChannel) = lagChecks.remove(netId) ?: return
    val name = _state.value.networks.firstOrNull { it.id == netId }?.name ?: netId
    if (toChannel) sendInput("/say Lag to $name: $lagMs ms", key)
    else say(key, appContext.getString(R.string.vm_lag_line, name, lagMs))
}
