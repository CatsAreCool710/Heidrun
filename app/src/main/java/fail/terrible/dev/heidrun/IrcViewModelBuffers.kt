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

import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heidrun.IrcViewModel.Companion.DEFERRED_REPLAY_TIMEOUT_MS
import fail.terrible.dev.heidrun.IrcViewModel.Companion.LOG_REORDER_WINDOW_MS
import fail.terrible.dev.heidrun.IrcViewModel.Companion.MAX_DEFERRED_REPLAYS
import fail.terrible.dev.heidrun.IrcViewModel.Companion.MAX_PENDING_OWN_ECHOES
import fail.terrible.dev.heidrun.IrcViewModel.Companion.REPLAY_SUMMARY_OPEN_MS
import fail.terrible.dev.heidrun.IrcViewModel.Companion.REPLAY_SUMMARY_QUIET_MS
import fail.terrible.dev.heidrun.IrcViewModel.Companion.SELF_SEND_RETAIN_MS
import fail.terrible.dev.heidrun.IrcViewModel.Companion.STALE_LIVE_LINE_MS
import fail.terrible.dev.heidrun.IrcViewModel.Companion.STATUS_LINE_BANNERS
import fail.terrible.dev.heidrun.IrcViewModel.HeldOwnLine
import fail.terrible.dev.heidrun.IrcViewModel.OwnSendAnswer
import fail.terrible.dev.heidrun.IrcViewModel.PendingOwnEcho
import fail.terrible.dev.heidrun.IrcViewModel.ReplayTally
import fail.terrible.dev.heidrun.IrcViewModel.ScrollbackLoad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

internal fun IrcViewModel.formatLogLine(timeMs: Long, from: String?, text: String, isAction: Boolean, keepFormatting: Boolean = false): String {
    val ts = Instant.ofEpochMilli(timeMs).atZone(ZoneId.systemDefault()).format(logTimeFormatter)
    // One log line per message. A multiline message otherwise spills across several
    // physical lines, and everything after the first is read back as a fragment with no
    // timestamp and no sender, which can never be matched against the server's copy.
    val t = (if (keepFormatting) text else stripIrcFormatting(text)).replace("\r\n", "\n").replace('\r', '\n').replace("\n", " ")
    val body = when {
        from == null -> t
        // *nick* text - asterisk-wrapped nick is unambiguous: server-status lines always
        // use "* word …" (asterisk-space) and can never produce this pattern.
        // Old logs used "* nick text"; the parser below handles both for backward compat.
        isAction -> "*$from* $t"
        else -> "<$from> $t"
    }
    return "$ts\t$body"
}

internal fun IrcViewModel.selfSendSig(text: String, isAction: Boolean): String = "${if (isAction) "A" else "M"}\u0000$text"

internal fun IrcViewModel.recordSelfSend(bufferKey: String, text: String, isAction: Boolean) {
    val now = System.currentTimeMillis()
    val dq = recentSelfSends.getOrPut(bufferKey) { ArrayDeque(16) }
    synchronized(dq) {
        dq.addLast(now to selfSendSig(text, isAction))
        // Prune by age and cap. The cap is generous (one entry per message we've
        // sent in the retention window); a human can't realistically send 64
        // messages to one buffer inside the window and then reconnect, but the
        // cap guarantees boundedness regardless.
        while (dq.isNotEmpty() && now - dq.first().first > SELF_SEND_RETAIN_MS) dq.removeFirst()
        while (dq.size > 64) dq.removeFirst()
    }
}

/**
 * Returns true (and consumes the matching entry) if [text]/[isAction] matches a
 * message we locally echoed to [bufferKey] within the retention window. Used to
 * recognise the bouncer replaying our own message back to us after a reconnect.
 */
internal fun IrcViewModel.consumeSelfSendIfMatch(bufferKey: String, text: String, isAction: Boolean): Boolean {
    val dq = recentSelfSends[bufferKey] ?: return false
    val now = System.currentTimeMillis()
    val sig = selfSendSig(text, isAction)
    synchronized(dq) {
        while (dq.isNotEmpty() && now - dq.first().first > SELF_SEND_RETAIN_MS) dq.removeFirst()
        // Last match wins, so the most recent copy of a repeated message is reconciled first.
        val idx = dq.indexOfLast { it.second == sig }
        if (idx < 0) return false
        dq.removeAt(idx)
        return true
    }
}

/** Start counting the replay for a connection that has just registered. */
internal fun IrcViewModel.openReplayTally(netId: String) {
    val tally = ReplayTally(previousDisconnect.remove(netId))
    replayTallies.put(netId, tally)?.job?.cancel()
    viewModelScope.launch {
        delay(REPLAY_SUMMARY_OPEN_MS)
        if (synchronized(tally) { tally.lines == 0 }) replayTallies.remove(netId, tally)
    }
}

/** Count one replayed line, posting the summary once the replay goes quiet. */
internal fun IrcViewModel.noteReplayedLine(netId: String, bufferKey: String) {
    val tally = replayTallies[netId] ?: return
    synchronized(tally) {
        tally.lines++
        tally.buffers.add(bufferKey)
        tally.lastAtMs = System.currentTimeMillis()
        if (tally.job == null) tally.job = viewModelScope.launch { postReplaySummary(netId, tally) }
    }
}

/** Wait for the replay to go quiet, then post how much it brought in. */
internal suspend fun IrcViewModel.postReplaySummary(netId: String, tally: ReplayTally) {
    while (true) {
        val wait = synchronized(tally) { tally.lastAtMs + REPLAY_SUMMARY_QUIET_MS } - System.currentTimeMillis()
        if (wait <= 0) break
        delay(wait)
    }
    if (!replayTallies.remove(netId, tally)) return
    val (lines, buffers) = synchronized(tally) { tally.lines to tally.buffers.size }
    val res = appContext.resources
    val serverKey = serverKey(netId)
    append(serverKey, from = null, doNotify = false, text = "*** " + appContext.getString(
        R.string.vm_replay_summary,
        res.getQuantityString(R.plurals.vm_replay_messages, lines, lines),
        res.getQuantityString(R.plurals.vm_replay_conversations, buffers, buffers),
    ))
    tally.previousDisconnect?.let {
        append(serverKey, from = null, doNotify = false,
            text = "*** " + appContext.getString(R.string.vm_replay_previous_disconnect, it))
    }
}

/**
 * True for buffers that exist only locally and are not a valid target.
 */
internal fun IrcViewModel.isPseudoBuffer(bufferName: String): Boolean =
    bufferName == "*server*" || bufferName == RAW_BUFFER

internal fun IrcViewModel.bufKey(netId: String, bufferName: String): String = bufferKey(netId, bufferName)

// Keyed by casefoldText, not lowercase(): a nick like "foo[bar]" that the server
// echoes back as "foo{bar}" on an rfc1459 network is the same nick, and a raw
// lowercase key would fail the self-send dedup and duplicate the local echo.
internal fun IrcViewModel.recordOwnNick(netId: String, nick: String?) {
    if (nick.isNullOrBlank()) return
    val now = System.currentTimeMillis()
    val m = recentOwnNicks.getOrPut(netId) { java.util.concurrent.ConcurrentHashMap() }
    m[casefoldText(netId, nick)] = now
    if (m.size > 16) m.entries.removeAll { now - it.value > SELF_SEND_RETAIN_MS }
}

/** Whether a message on [netId] was sent under our current, a recent, or a configured nick. */
internal fun IrcViewModel.ownLinePredicate(netId: String): (UiMessage) -> Boolean {
    val myNick = _state.value.connections[netId]?.myNick ?: runtimes[netId]?.myNick
    return { m ->
        val f = m.from
        f != null && ((myNick != null && sameNick(netId, f, myNick)) ||
            isRecentOwnNick(netId, f) || isProfileNick(netId, f))
    }
}

/** True when a replayed line from [nick] was one of ours. */
internal fun IrcViewModel.isOwnNickForReplay(netId: String, nick: String, myNick: String?): Boolean =
    (myNick != null && casefoldText(netId, nick) == casefoldText(netId, myNick)) ||
        isRecentOwnNick(netId, nick) || isProfileNick(netId, nick)

/** True when [nick] is the nick or alternate nick configured for [netId]. */
internal fun IrcViewModel.isProfileNick(netId: String, nick: String): Boolean {
    val profile = _state.value.networks.firstOrNull { it.id == netId } ?: return false
    return nick.equals(profile.nick, ignoreCase = true) ||
        (profile.altNick?.let { nick.equals(it, ignoreCase = true) } == true)
}

internal fun IrcViewModel.isRecentOwnNick(netId: String, nick: String?): Boolean {
    if (nick == null) return false
    val t = recentOwnNicks[netId]?.get(casefoldText(netId, nick)) ?: return false
    return System.currentTimeMillis() - t <= SELF_SEND_RETAIN_MS
}

/**
 * Wrap [text] in the mIRC colour [code] when colorChannelEvents is on: 3 green joins, 7 orange
 * parts, 5 brown quits, 4 red kicks, 10 cyan nick changes. Display only; formatting-stripping
 * sinks see plain text.
 */
internal fun IrcViewModel.colorEvent(text: String, code: Int): String {
    if (!_state.value.settings.colorChannelEvents) return text
    return "\u0003$code$text\u0003"
}

// Case-fold aware lookup; merges duplicate buffers if the server changes name casing.
internal fun IrcViewModel.resolveBufferKey(netId: String, bufferName: String): String {
    val name = bufferName.trim().ifBlank { "*server*" }
    val fold = casefoldText(netId, name)

    val st0 = _state.value
    val candidates = st0.buffers.keys.filter { k ->
        val (nid, bn) = splitKey(k)
        nid == netId && casefoldText(netId, bn) == fold
    }

    if (candidates.isEmpty()) return bufKey(netId, name)

    if (candidates.size == 1) return candidates[0]

    // Deterministic, and deliberately not influenced by which buffer is on screen.
    // Preferring the selected one made resolution depend on the user's position: two
    // buffers differing only by case resolved to whichever was in front, so each switch
    // flipped the winner and merged the other into it, moving the selection again.
    val chosen = candidates.sortedWith(
        compareByDescending<String> { st0.buffers[it]?.messages?.size ?: 0 }.thenBy { it }
    ).first()

    mergeDuplicateBuffers(chosen, candidates.filter { it != chosen })
    return chosen
}

internal fun IrcViewModel.resolveIncomingBufferKey(netId: String, raw: String?): String {
    val name = normalizeIncomingBufferName(netId, raw)
    return resolveBufferKey(netId, name)
}

internal fun IrcViewModel.mergeDuplicateBuffers(keepKey: String, dropKeys: List<String>) {
    if (dropKeys.isEmpty()) return
    val st0 = _state.value
    val keepBuf0 = st0.buffers[keepKey] ?: return

    val maxLines = st0.settings.maxScrollbackLines.coerceIn(100, 5000)

    var mergedLog: BufferLog = keepBuf0.log
    var unread = keepBuf0.unread
    var highlights = keepBuf0.highlights
    var topic = keepBuf0.topic

    for (k in dropKeys) {
        val b = st0.buffers[k] ?: continue
        mergedLog = mergedLog.mergedWith(b.log, maxLines, ChatHistoryController.MAX_BACKFILL_EXTRA)
        unread += b.unread
        highlights += b.highlights
        if (topic == null) topic = b.topic

        chanNickCase.remove(k)?.let { other ->
            val keep = chanNickCase.getOrPut(keepKey) { mutableMapOf() }
            keep.putAll(other)
        }
        chanNickStatus.remove(k)?.let { other ->
            val keep = chanNickStatus.getOrPut(keepKey) { mutableMapOf() }
            for ((fold, modes) in other) {
                val mm = keep.getOrPut(fold) { mutableSetOf() }
                mm.addAll(modes)
            }
        }
    }

    val keepBuf = keepBuf0.copy(log = mergedLog, unread = unread, highlights = highlights, topic = topic)

    fun <T> adoptIfMissing(map: Map<String, T>): Map<String, T> {
        var out = map
        if (!out.containsKey(keepKey)) {
            val adopt = dropKeys.firstNotNullOfOrNull { out[it] }
            if (adopt != null) out = out + (keepKey to adopt)
        }
        for (k in dropKeys) out = out - k
        return out
    }

    if (pendingCloseAfterPart.any { it == keepKey || dropKeys.contains(it) }) {
        pendingCloseAfterPart.removeAll(dropKeys.toSet())
        pendingCloseAfterPart.add(keepKey)
    }

    scrollbackRequested.removeAll(dropKeys.toSet())
    for (k in dropKeys) {
        chatHistory.rename(k, keepKey)
        draftStore.rename(k, keepKey)
    }

    _state.update { st ->
        var newBuffers = st.buffers + (keepKey to keepBuf)
        for (k in dropKeys) newBuffers = newBuffers - k
        syncActiveNetworkSummary(st.copy(
            buffers = newBuffers,
            selectedBuffer = if (dropKeys.contains(st.selectedBuffer)) keepKey else st.selectedBuffer,
            nicklists = adoptIfMissing(st.nicklists),
            banlists = adoptIfMissing(st.banlists),
            banlistLoading = adoptIfMissing(st.banlistLoading),
            quietlists = adoptIfMissing(st.quietlists),
            quietlistLoading = adoptIfMissing(st.quietlistLoading),
            exceptlists = adoptIfMissing(st.exceptlists),
            exceptlistLoading = adoptIfMissing(st.exceptlistLoading),
            invexlists = adoptIfMissing(st.invexlists),
            invexlistLoading = adoptIfMissing(st.invexlistLoading)
        ))
    }
}

/**
 * Pending-close tracking is keyed by the *exact* UI buffer key the user closed.
 * Server replies may use a different case for the channel name, so match using CASEMAPPING-aware
 * case-folding.
 */
internal fun IrcViewModel.popPendingCloseForChannel(netId: String, channel: String): String? {
    val fold = casefoldText(netId, channel)
    val match = pendingCloseAfterPart.firstOrNull { k ->
        val (nid, bn) = splitKey(k)
        nid == netId && casefoldText(netId, bn) == fold
    }
    if (match != null) pendingCloseAfterPart.remove(match)
    return match
}

/** Whether [key] is a channel closed here whose part the server hasn't confirmed yet. */
internal fun IrcViewModel.isClosingChannel(key: String): Boolean {
    if (pendingCloseAfterPart.isEmpty()) return false
    val (netId, name) = splitKey(key)
    val fold = casefoldText(netId, name)
    return pendingCloseAfterPart.any { k -> splitKey(k).let { (nid, bn) -> nid == netId && casefoldText(netId, bn) == fold } }
}

internal fun IrcViewModel.splitKey(key: String): Pair<String, String> = splitBufferKey(key)

internal fun IrcViewModel.normalizeIncomingBufferName(netId: String, raw: String?): String {
    val t = raw?.trim().orEmpty()
    if (t.isBlank() || t == "?" || t == "*" || t.equals("AUTH", ignoreCase = true)) return "*server*"
    return t
}

/** [netId]'s channel types, as its server said, or the protocol's until it has. */
internal fun IrcViewModel.chanTypesFor(netId: String): String = runtimes[netId]?.support?.chantypes ?: DEFAULT_CHANTYPES

internal fun IrcViewModel.isChannelOnNet(netId: String, name: String): Boolean {
    val chantypes = chanTypesFor(netId)
    return name.isNotBlank() && chantypes.any { name.startsWith(it) }
}

internal fun IrcViewModel.stripStatusMsgPrefix(netId: String, name: String): String {
    val support = runtimes[netId]?.support ?: return name
    val sm = support.statusMsg ?: return name
    val chantypes = support.chantypes
    return if (name.length >= 2 && sm.contains(name[0]) && chantypes.contains(name[1])) {
        name.substring(1)
    } else {
        name
    }
}

/** Initialises a mode-list buffer and marks it as loading. */
internal fun IrcViewModel.startModeList(
    netId: String,
    channel: String,
    getList: (UiState) -> Map<String, List<BanEntry>>,
    getLoading: (UiState) -> Map<String, Boolean>,
    setList: UiState.(Map<String, List<BanEntry>>) -> UiState,
    setLoading: UiState.(Map<String, Boolean>) -> UiState
) {
    val key = resolveBufferKey(netId, channel)
    ensureBuffer(key)
    _state.update { st ->
        syncActiveNetworkSummary(
            st.setList(getList(st) + (key to emptyList()))
                .setLoading(getLoading(st) + (key to true))
        )
    }
}

internal fun IrcViewModel.startBanList(netId: String, channel: String) = startModeList(
    netId, channel,
    { it.banlists }, { it.banlistLoading },
    { copy(banlists = it) }, { copy(banlistLoading = it) }
)

internal fun IrcViewModel.startQuietList(netId: String, channel: String) = startModeList(
    netId, channel,
    { it.quietlists }, { it.quietlistLoading },
    { copy(quietlists = it) }, { copy(quietlistLoading = it) }
)

internal fun IrcViewModel.startExceptList(netId: String, channel: String) = startModeList(
    netId, channel,
    { it.exceptlists }, { it.exceptlistLoading },
    { copy(exceptlists = it) }, { copy(exceptlistLoading = it) }
)

internal fun IrcViewModel.startInvexList(netId: String, channel: String) = startModeList(
    netId, channel,
    { it.invexlists }, { it.invexlistLoading },
    { copy(invexlists = it) }, { copy(invexlistLoading = it) }
)

/** Whether [client]'s server keeps quiets in the ban list, as an extban, having no +q list. */
internal fun quietsInBanList(client: IrcClient): Boolean =
    !client.supportsQuietMode() && client.quietExtban() != null

/**
 * Asks for [channel]'s quiets as the server keeps them: its +q list, or the ban list where quiets
 * are an extban. A server with neither is said to have none, in [replyKey].
 */
internal suspend fun IrcViewModel.askForQuietList(client: IrcClient, netId: String, channel: String, replyKey: String) {
    when {
        client.supportsQuietMode() -> {
            startQuietList(netId, channel)
            client.sendRaw("MODE $channel +q")
        }
        quietsInBanList(client) -> {
            startBanList(netId, channel)
            startQuietList(netId, channel)
            client.sendRaw("MODE $channel +b")
        }
        else -> append(replyKey, from = null, text = "*** " + appContext.getString(R.string.chat_no_quiet_support), isLocal = true, doNotify = false)
    }
}

/** Now by [netId]'s server's clock, as far as its connection knows it. */
internal fun IrcViewModel.serverNowMs(netId: String, nowMs: Long = System.currentTimeMillis()): Long =
    runtimes[netId]?.client?.serverNowMs(nowMs) ?: nowMs

/** Now by [netId]'s server's clock, or null while how far it is from the phone's isn't known yet. */
internal fun IrcViewModel.knownServerNowMs(netId: String, nowMs: Long = System.currentTimeMillis()): Long? =
    runtimes[netId]?.client?.takeIf { it.serverClockKnown }?.serverNowMs(nowMs)

/**
 * The time given to a line made here, such as one you send: by [netId]'s server's clock once it's
 * known, as every line from the server is, so they sort together, a replayed copy is recognised
 * and catching up starts from the right moment. The clock can seem a little behind when what said
 * it was slow to come, so never before the server's newest live line, when that's close.
 */
internal fun IrcViewModel.localStampMs(netId: String, nowMs: Long): Long {
    val now = knownServerNowMs(netId, nowMs) ?: return nowMs
    val newest = newestLiveServerTimeMs[netId] ?: return now
    return if (newest - now in 0..CLOCK_LATE_MS) newest else now
}

/** How late what says the server's clock may come, for [localStampMs]. */
private const val CLOCK_LATE_MS = 5_000L

/**
 * Remember a line we are sending, so its echo is recognised and its log entry waits for it.
 * Call before showing the line. [sendIds] are what the send returned; with none (no
 * echo-message, or nothing sent) no answer is coming and nothing is recorded.
 */
internal fun IrcViewModel.recordLocalSend(
    netId: String,
    bufferKey: String,
    text: String,
    isAction: Boolean,
    sendIds: List<Long?>,
) {
    val ids = sendIds.filterNotNull()
    if (ids.isEmpty()) return
    val dq = pendingOwnEchoes.getOrPut(netId) { ArrayDeque(32) }
    val evicted = synchronized(dq) {
        dq.addLast(PendingOwnEcho(bufferKey, text, isAction, ids.toMutableList()))
        buildList { while (dq.size > MAX_PENDING_OWN_ECHOES) add(dq.removeFirst()) }
    }
    for (line in evicted) logOwnLine(line, line.text, null)
}

/**
 * True when [echoed] is the server's version of [sent]. echo-message lets a server modify a
 * message (e.g. strip formatting) before echoing it, so the comparison ignores formatting.
 */
internal fun IrcViewModel.echoTextMatches(sent: String, echoed: String): Boolean =
    sent == echoed || stripIrcFormatting(sent) == stripIrcFormatting(echoed)

/** Takes the answer to send [sendId] off the line it belongs to, or null when it isn't one of ours. */
internal fun IrcViewModel.takeOwnSend(netId: String, sendId: Long): OwnSendAnswer? {
    val dq = pendingOwnEchoes[netId] ?: return null
    synchronized(dq) {
        val line = dq.firstOrNull { sendId in it.sendIds } ?: return null
        line.sendIds.remove(sendId)
        val finished = line.sendIds.isEmpty()
        if (finished) dq.remove(line)
        return OwnSendAnswer(line, finished)
    }
}

/**
 * Sends the server answered without their echo: a refusal or error when [failed], which marks the
 * line undelivered, otherwise a reply showing the server dealt with them.
 */
internal fun IrcViewModel.resolveOwnSends(netId: String, ids: List<Long>, failed: Boolean) {
    for (id in ids) {
        val answer = takeOwnSend(netId, id) ?: continue
        if (failed) markOwnLineFailed(netId, answer.line)
        if (answer.finished) logOwnLine(answer.line, answer.line.text, null)
    }
}

/** Marks the newest delivered-looking copy of [sent] in its buffer as undelivered. */
internal fun IrcViewModel.markOwnLineFailed(netId: String, sent: PendingOwnEcho) {
    var marked = false
    _state.update { st ->
        val buf = st.buffers[sent.bufferKey] ?: return@update st
        // The nick it was shown under, which a nick change since doesn't alter.
        val shownAs = sent.heldLog?.from ?: st.connections[netId]?.myNick ?: st.myNick
        val idx = buf.messages.indexOfLast {
            !it.failed && it.isAction == sent.isAction && it.text == sent.text &&
                it.from?.equals(shownAs, ignoreCase = true) == true
        }
        if (idx < 0) return@update st
        marked = true
        val updated = buf.messages[idx].copy(failed = true)
        st.copy(buffers = st.buffers + (sent.bufferKey to buf.copy(log = buf.log.replaceAt(idx, updated))))
    }
    // Say so in the conversation on screen: the mark alone goes unnoticed by a screen reader. The
    // chat screen shows it with Send again, which the screen reader reads; it's spoken here when
    // no screen is showing, or when speech goes through text-to-speech rather than the reader.
    if (marked && _state.value.selectedBuffer == sent.bufferKey) {
        val again = sendAgainLine(sent.text, sent.isAction)
        val shown = undelivered.subscriptionCount.value > 0 && undelivered.tryEmit(Triple(sent.bufferKey, sent.text, again))
        if (!shown || _state.value.settings.speechEngine == SpeechEngine.TEXT_TO_SPEECH) {
            speakNow(appContext.getString(R.string.chat_not_delivered) + ": " + sent.text)
        }
    }
}

/**
 * What Send again sends for a line of ours, [text] as shown: an action as /me, and a line that would
 * run as a command, formatting codes before its slash included, with "//" so it goes as text.
 */
internal fun sendAgainLine(text: String, isAction: Boolean): String =
    if (isAction) "/me $text" else SlashInput.escapeIfCommand(text)

/** Releases [sent]'s held log entry, if any, worded as [text] and stamped [serverTs] when given. */
internal fun IrcViewModel.logOwnLine(sent: PendingOwnEcho, text: String, serverTs: Long?, scope: kotlinx.coroutines.CoroutineScope? = null) {
    val held = sent.heldLog ?: return
    sent.heldLog = null
    if (scope != null) {
        writeLogLine(held.bufferKey, serverTs ?: held.localTs, held.from, text, held.isAction, scope = scope)
    } else {
        writeLogLine(held.bufferKey, serverTs ?: held.localTs, held.from, text, held.isAction)
    }
}

/** Logs every line on [netId] still awaiting an answer as it stands; none will come now. */
internal fun IrcViewModel.flushOwnSends(netId: String, scope: kotlinx.coroutines.CoroutineScope? = null) {
    val dq = pendingOwnEchoes.remove(netId) ?: return
    val lines = synchronized(dq) { dq.toList().also { dq.clear() } }
    for (line in lines) logOwnLine(line, line.text, null, scope)
}

internal fun IrcViewModel.setNetConn(netId: String, f: (NetConnState) -> NetConnState) {
    // A deleted network's closing connection mustn't bring its record back.
    if (netId in deletedNetworkIds) return
    var shouldRefresh = false
    var changed = false
    _state.update { st: UiState ->
        val old = st.connections[netId] ?: NetConnState()
        val next = f(old)
        if (next == old) return@update st  // no-op: skip the state copy and notification refresh
        changed = true
        val newConns = st.connections + (netId to next)
        val updated = syncActiveNetworkSummary(st.copy(connections = newConns))
        shouldRefresh = updated.settings.showConnectionStatusNotification || updated.settings.keepAliveInBackground
        updated
    }
    if (changed && shouldRefresh) {
        refreshConnectionNotification()
    }
}

// Buffer + message helpers

internal fun IrcViewModel.ensureServerBuffer(netId: String) {
    ensureBuffer(serverKey(netId))
}

internal fun IrcViewModel.ensureBuffer(key: String) {
    // Closed, with its part still on its way: what's said there meanwhile doesn't bring it back.
    if (!_state.value.buffers.containsKey(key) && isClosingChannel(key)) return
    // Use atomic update to prevent race conditions when multiple events create buffers.
    var created = false
    _state.update { st0: UiState ->
        if (!st0.buffers.containsKey(key)) {
            created = true
            st0.copy(buffers = st0.buffers + (key to UiBuffer(key)))
        } else {
            st0
        }
    }
    if (created) {
        newBufferAtMs[key] = System.currentTimeMillis()
        splitKey(key).let { (netId, name) -> requestQueryReadMarker(netId, name) }
    }

    // Preload the on-disk log tail as scrollback, even with logging now off and even when the
    // server has chathistory (which usually returns far fewer messages). Later history is
    // deduplicated in append(); the merge allows ±3 s of timestamp skew.
    val st = _state.value
    val buf0 = st.buffers[key] ?: return
    // Not before Settings are read: whether history or the log is read, and from where, depends
    // on them. Buffers made before then are read once they are.
    if (!st.settingsLoaded || !channelPrefsLoaded) return
    if (!scrollbackRequested.add(key)) return

    val (netId, bufferName) = splitKey(key)
    val netName = st.networks.firstOrNull { it.id == netId }?.name ?: "network"
    val maxLines = st.settings.maxScrollbackLines.coerceIn(100, 5000)

    val loadStartMs = System.currentTimeMillis()
    // Kept and logged lines have the server's time, so what's from before goes by its clock.
    val fromBeforeMs = serverNowMs(netId, loadStartMs) - 2_000L
    val load = ScrollbackLoad(loadStartMs, key)
    scrollbackLoads[key] = load

    viewModelScope.launch(Dispatchers.IO) {
        try {
            // Outer try around the scrollback pipeline: reading and parsing a log can throw
            // (SAF permission lost after a restore, a partly corrupted file). A failure only
            // means no scrollback preload.
            // With Keep history on, the kept lines, as they were shown; the log's when nothing is
            // kept there yet, as for the server buffer, which never is, or history just turned on.
            // Lines kept since the buffer opened, such as the join's own, which on a busy phone
            // can be kept before this reads, are on screen already and aren't history from before:
            // left out of the read, so they don't take the place of an older line.
            val read: Pair<List<UiMessage>?, List<String>> = try {
                val fromHistory = if (!keepsHistory(key) || isPseudoBuffer(bufferName)) null else
                    withContext(historyLane) { history.lines(netId, bufferName, maxLines, { nextUiMsgId.getAndIncrement() }, beforeMs = fromBeforeMs + 1, messagesOnly = st.settings.historyMessagesOnly) }
                        .takeIf { kept -> kept.any { it.timeMs <= fromBeforeMs } }
                fromHistory to (if (fromHistory != null) emptyList() else logs.readTail(netName, bufferName, maxLines, st.settings.logFolderUri))
            } catch (t: Throwable) {
                android.util.Log.w("IrcViewModel", "Scrollback preload failed for $key", t)
                scrollbackRequested.remove(load.key)
                return@launch
            }
            val (kept, lines) = read
            if (kept == null && lines.isEmpty()) {
                // Allow a later retry if a log is created after the buffer exists.
                scrollbackRequested.remove(load.key)

                // Nick tracking is live state - empty scrollback (logging off, new buffer) must not clear it.
                return@launch
            }

            // Lines whose timestamp doesn't parse inherit the last real timestamp before them
            // (or the first one found, for lines at the top), so they stay next to the line
            // they followed in the log.
            val stamps = lines.map { parseLogLineTimeMs(it) }
            val firstReal = stamps.firstOrNull { it != null }
            var carried = firstReal ?: (System.currentTimeMillis() - lines.size.toLong() * 1000L)
            val resolved = stamps.map { st -> st?.also { carried = it } ?: carried }
            val loaded = (kept ?: lines.mapIndexedNotNull { idx, line ->
                parseLogLineToUiMessage(line, fallbackTimeMs = resolved[idx])
            }).filterNot { isStaleTopicBanner(it) }
            if (loaded.isEmpty()) {
                // Lines were read but none survived parsing, so nothing is known about this
                // buffer's history yet. Allow a retry, as the empty-file path above does,
                // rather than marking it loaded for the rest of the session.
                scrollbackRequested.remove(load.key)
                return@launch
            }

            withContext(Dispatchers.Main) {
                val liveKey = load.key
                val newestLogged = loaded.maxOf { it.timeMs }
                // Only what was read from the log says what the log already has.
                if (kept == null) loaded.filter { it.timeMs <= fromBeforeMs }.maxOfOrNull { it.timeMs }
                    ?.let { loggedBeforeConnectMs.merge(liveKey, it, ::maxOf) }
                var blockAdded = false
                _state.update { st ->
                    blockAdded = false
                    val buf = st.buffers[liveKey] ?: return@update st

                    // Lines stamped near the load start are from the session already on
                    // screen, not from a previous one.
                    val fromPreviousSession = settleLogOrder(
                        loaded.filter { it.timeMs <= fromBeforeMs }
                    )
                    if (fromPreviousSession.isEmpty()) return@update st

                    // One block, in the order it was read, placed where its newest line
                    // belongs. Not woven in among the session's messages by date, but not
                    // stacked above a page of older history already fetched either.
                    val merged = buf.log.insertBlock(fromPreviousSession, isOwn = ownLinePredicate(splitKey(liveKey).first))
                    if (merged.added == 0) return@update st
                    blockAdded = true

                    // The divider closes the block, so it goes on the end of what was added.
                    val alreadyDivided = merged.log.messages.any { it.isSessionDivider }
                    val withDivider =
                        if ((st.settings.loggingEnabled || keepsHistory(liveKey)) && !alreadyDivided) {
                            merged.log.insertDividerAt(
                                merged.at + merged.added,
                                scrollbackDivider(newestLogged),
                            )
                        } else {
                            merged.log
                        }

                    st.copy(buffers = st.buffers + (liveKey to buf.copy(log = withDivider)))
                }
                if (blockAdded) scrollbackFloorMs.merge(liveKey, newestLogged, ::maxOf)
            }
        } finally {
            // However the read ended, the buffer is no longer waiting on it. A newer read
            // for the same buffer keeps its held lines.
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                val k = load.key
                val current = scrollbackLoads[k]
                if (current === load) scrollbackLoads.remove(k)
                if (current === load || current == null) {
                    flushDeferredReplays(k)
                    runPendingJoinCatchup(k)
                }
            }
        }
    }
}

/**
 * Put log lines that were written out of order back in time order. A line of ours is
 * written when the server echoes it, which can be after lines received meanwhile, and a
 * bouncer's playback is written after the join and topic lines that came before it. A line
 * moves back past status lines however far, but past chat lines only within
 * [LOG_REORDER_WINDOW_MS], so a clock change such as the end of daylight saving, which
 * repeats an hour of local times, keeps the conversation in the order the file has.
 */
internal fun IrcViewModel.settleLogOrder(lines: List<UiMessage>): List<UiMessage> {
    val out = ArrayList<UiMessage>(lines.size)
    for (m in lines) {
        var at = out.size
        while (at > 0 && out[at - 1].timeMs > m.timeMs &&
            (out[at - 1].timeMs - m.timeMs <= LOG_REORDER_WINDOW_MS || out[at - 1].from == null)
        ) at--
        out.add(at, m)
    }
    return out
}

/**
 * Hold [deliver] until [key]'s scrollback read finishes, returning true when it was
 * held and the caller should stop. Falls through once the queue is full, so a bouncer
 * dumping a long playback is not buffered without limit.
 */
internal fun IrcViewModel.deferReplay(key: String, deliver: (String) -> Unit): Boolean {
    if (!scrollbackLoads.containsKey(key)) return false
    // A backfill collects its own page and closes on the batch, which will not wait.
    if (chatHistory.isBackfilling(key)) return false
    val queue = deferredReplays.getOrPut(key) { mutableListOf() }
    if (queue.size >= MAX_DEFERRED_REPLAYS) return false
    queue.add(deliver)
    armDeferredReplayTimeout(key)
    return true
}

/** Release [key]'s held lines after [DEFERRED_REPLAY_TIMEOUT_MS] if its read has not. */
internal fun IrcViewModel.armDeferredReplayTimeout(key: String) {
    if (deferredReplayTimeouts.containsKey(key)) return
    deferredReplayTimeouts[key] = viewModelScope.launch {
        delay(DEFERRED_REPLAY_TIMEOUT_MS)
        deferredReplayTimeouts.remove(key)
        scrollbackLoads.remove(key)
        flushDeferredReplays(key)
        runPendingJoinCatchup(key)
    }
}

/** Deliver everything held for [key], in the order it arrived. */
internal fun IrcViewModel.flushDeferredReplays(key: String) {
    deferredReplayTimeouts.remove(key)?.cancel()
    val queue = deferredReplays.remove(key)
    queue?.forEach { it(key) }
    if (dividerAfterFlush.remove(key)) flushTrailingDivider(key)
    kickReactionFetch(key)
}

/** Drop everything held for [key] without delivering it. */
internal fun IrcViewModel.dropDeferredReplays(key: String) {
    deferredReplayTimeouts.remove(key)?.cancel()
    dividerAfterFlush.remove(key)
    deferredReplays.remove(key)
}

/** Build the separator drawn where this session begins. */
internal fun IrcViewModel.scrollbackDivider(boundaryMs: Long): UiMessage {
    val newestStr = runCatching {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(boundaryMs))
    }.getOrElse { java.util.Date(boundaryMs).toString() }
    return UiMessage(
        id = nextUiMsgId.getAndIncrement(),
        timeMs = boundaryMs,
        from = null,
        isSessionDivider = true,
        text = "── " + appContext.getString(R.string.vm_scrollback_divider, newestStr) + " ──",
    )
}

// Chat history (IRCv3 CHATHISTORY)

/**
 * The buffer an unsolicited, network-wide event should be shown in.
 *
 * The selected buffer when it belongs to [netId] otherwise that network's `*server*` buffer.
 */
internal fun IrcViewModel.currentBufferOrServer(netId: String): String {
    val selected = _state.value.selectedBuffer
    if (selected.isNotBlank()) {
        val (selNet, selBuf) = splitKey(selected)
        if (selNet == netId && !isDccChatBufferName(selBuf)) return selected
    }
    return serverKey(netId)
}

/**
 * Move every piece of per-buffer bookkeeping from [from] to [to].
 *
 * A conversation is keyed by the other person's nick, so their changing nick renames the
 * buffer. The message list moves with the buffer; everything keyed by the same string
 * has to move with it.
 */
internal fun IrcViewModel.renameBufferState(from: String, to: String) {
    if (from == to) return
    draftStore.rename(from, to)
    chatHistory.rename(from, to)
    if (scrollbackRequested.remove(from)) scrollbackRequested.add(to)
    // A read in progress follows the buffer, and its held lines move with it.
    deferredReplayTimeouts.remove(from)?.cancel()
    val held = deferredReplays.remove(from)
    if (dividerAfterFlush.remove(from)) dividerAfterFlush.add(to)
    val load = scrollbackLoads.remove(from)
    if (load != null) {
        load.key = to
        scrollbackLoads[to] = load
        if (held != null) {
            deferredReplays.getOrPut(to) { mutableListOf() }.addAll(held)
            armDeferredReplayTimeout(to)
        }
    } else {
        held?.forEach { it(to) }
        if (dividerAfterFlush.remove(to)) flushTrailingDivider(to)
    }
    scrollbackFloorMs.remove(from)?.let { scrollbackFloorMs.merge(to, it, ::maxOf) }
    catchupCursor.remove(from)?.let { catchupCursor[to] = it }
    joinStartId.remove(from)?.let { joinStartId[to] = it }
    leftChannelAtMs.remove(from)?.let { leftChannelAtMs[to] = it }
    if (caughtUpBuffers.remove(from)) caughtUpBuffers.add(to)
    pendingJoinCatchups.remove(from)?.let { pendingJoinCatchups[to] = it }
    lastLoggedServerMs.remove(from)?.let { lastLoggedServerMs.merge(to, it, ::maxOf) }
    loggedBeforeConnectMs.remove(from)?.let { loggedBeforeConnectMs.merge(to, it, ::maxOf) }
    recentSelfSends.remove(from)?.let { moving ->
        // Merge: both keys can hold pending echoes if messaged under each nick.
        val dq = recentSelfSends.getOrPut(to) { ArrayDeque(16) }
        synchronized(dq) { moving.forEach { dq.addLast(it) } }
    }
    recentJoinAtMs.remove(from)?.let { recentJoinAtMs[to] = it }
    pendingCloseAfterPart.remove(from).let { if (it) pendingCloseAfterPart.add(to) }
    // Typing jobs are keyed "$bufferKey/$nick", so they are matched by prefix.
    receivedTypingExpiryJobs.keys.filter { it.startsWith("$from/") }.toList().forEach { k ->
        receivedTypingExpiryJobs.remove(k)?.let { job ->
            receivedTypingExpiryJobs["$to/${k.substringAfter("$from/")}"] = job
        }
    }
}

/**
 * Closing a query on ZNC clears ZNC's copy of it too, so the next playback
 * doesn't bring it back. Channels are left to their PART; ZNC's *status and the like, and DCC
 * chats, aren't queries.
 */
internal fun IrcViewModel.clearZncQuery(netId: String, name: String) {
    val c = runtimes[netId]?.client ?: return
    if (bouncerOf(netId) != BouncerKind.ZNC || !c.hasCap("znc.in/playback")) return
    if (name.startsWith("*") || isPseudoBuffer(name) || isDccChatBufferName(name) || isChannelOnNet(netId, name)) return
    launchLogged { c.zncCommand("*playback", "CLEAR $name") }
}

/**
 * Closes [key] as you asked to: parts a channel unless it's [parted] already, and does with its
 * kept history as When you close a conversation says. Asked about, it waits for [finishClose].
 */
internal fun IrcViewModel.requestClose(key: String, parted: Boolean = false) {
    when (_state.value.settings.closedHistory) {
        ClosedHistory.KEEP -> finishClose(key, deleteHistory = false, parted)
        ClosedHistory.DELETE -> finishClose(key, deleteHistory = true, parted)
        ClosedHistory.ASK -> {
            val (netId, name) = splitKey(key)
            viewModelScope.launch {
                val kept = runCatching { withContext(historyLane) { history.oldest(netId, name) != null } }.getOrDefault(false)
                // Nothing kept, nothing to ask about.
                if (!kept) return@launch finishClose(key, deleteHistory = false, parted)
                // One asked about at a time; the rest wait their turn rather than replace it.
                val ask = CloseAsk(key, parted)
                if (_state.value.closeAsk == null) _state.update { it.copy(closeAsk = ask) }
                else if (_state.value.closeAsk?.key != key && closeAsks.none { it.key == key }) closeAsks.addLast(ask)
            }
        }
    }
}

/** Closes [key], deleting its kept history with [deleteHistory]; see [requestClose]. */
fun IrcViewModel.finishClose(key: String, deleteHistory: Boolean, parted: Boolean) {
    nextCloseAsk(key)
    playAppSound(AppSound.BUFFER_CLOSED)
    val (netId, name) = splitKey(key)
    if (deleteHistory) launchLogged("forgetting history", historyLane) { history.forget(netId, name) }
    if (isChannelOnNet(netId, name)) {
        val cli = runtimes[netId]?.client
        // Whether you're still in it now, which may have changed while you were asked.
        val me = _state.value.connections[netId]?.myNick ?: _state.value.myNick
        val inIt = _state.value.nicklists[key]?.any { sameNick(netId, parseNickWithPrefixes(netId, it).first, me) } == true
        if (cli != null && !parted && inIt) {
            pendingCloseAfterPart.add(key)
            if (deleteHistory) deleteOnPartEcho.add(key)
            // Close immediately; we still send PART but suppress recreating the buffer on the echo.
            removeBuffer(key)
            launchLogged { cli.sendRaw(cli.partCommand(name)) }
        } else {
            removeBuffer(key)
        }
    } else {
        clearZncQuery(netId, name)
        markClosed(key)
        removeBuffer(key)
    }
}

/**
 * Remembers when private conversation [key] was closed, by the server's clock, which can be
 * minutes from the phone's: the server's time on its last line that has one, a line replayed or
 * received live with it or the echo of one sent. With none, now by the server's clock as far as
 * it's known.
 */
private fun IrcViewModel.markClosed(key: String) {
    val last = _state.value.buffers[key]?.messages?.lastOrNull {
        it.from != null && (it.echoedMs != null || it.fromHistory || it.arrivedMs != null)
    }
    val at = last?.let { it.echoedMs ?: it.timeMs } ?: serverNowMs(splitKey(key).first)
    storeChannelPrefs(key, channelPrefsFor(key).copy(closedAtMs = at))
}

/**
 * True when private conversation [key] is closed and was closed after a line from [atMs]: a line
 * that old, replayed or listed by the server, doesn't open it again. Only someone writing after
 * it was closed does.
 */
internal fun IrcViewModel.closedSince(key: String, atMs: Long?): Boolean {
    if (atMs == null || key in _state.value.buffers) return false
    val closedAt = channelPrefsFor(key).closedAtMs
    return closedAt > 0L && atMs <= closedAt
}

/** The close asked about wasn't wanted after all: the conversation stays as it is. */
fun IrcViewModel.cancelClose() {
    nextCloseAsk(_state.value.closeAsk?.key)
}

/** The close of [answered] is settled: the next waiting is asked about, if any. */
private fun IrcViewModel.nextCloseAsk(answered: String?) {
    closeAsks.removeAll { it.key == answered }
    _state.update { st ->
        if (answered != null && st.closeAsk?.key != answered) st
        else st.copy(closeAsk = closeAsks.removeFirstOrNull())
    }
}

internal fun IrcViewModel.removeBuffer(key: String) {
    // If this is a DCC CHAT buffer, close the underlying session.
    val (_, name) = splitKey(key)
    if (isDccChatBufferName(name)) {
        dccChatPending.remove(key)?.cancel()
        closeDccChatSession(key)
    }

    scrollbackRequested.remove(key)
    scrollbackLoads.remove(key)
    scrollbackFloorMs.remove(key)
    keptHistoryDone.remove(key)
    smartFilter.forgetBuffer(key)
    // Who was in it goes too: else a nick change there rebuilds its member list, and their
    // next quit or nick change opens the closed channel again.
    chanNickCase.remove(key)
    chanNickStatus.remove(key)
    runCatching { notifier.removeConversation(splitKey(key).first, name) }
    dropPendingReactions(key)
    joinStartId.remove(key)
    leftChannelAtMs.remove(key)
    caughtUpBuffers.remove(key)
    catchupCursor.remove(key)
    pendingJoinCatchups.remove(key)
    dropDeferredReplays(key)
    lastLoggedServerMs.remove(key)
    loggedBeforeConnectMs.remove(key)
    historyAnchors.remove(key)
    sessionFirstLive.remove(key)
    catchupAnchorMs.remove(key)
    gapMarkers.remove(key)
    chatHistory.forget(key)
    draftStore.clear(key)
    run {
        val (netId, bufferName) = splitKey(key)
        val netName = _state.value.networks.firstOrNull { it.id == netId }?.name ?: "network"
        launchLogged("closing a log", logLane) { logs.releaseBuffer(netName, bufferName) }
    }

    // Use atomic update to prevent race conditions
    _state.update { st0: UiState ->
        if (!st0.buffers.containsKey(key)) return@update st0

        val newBuffers = st0.buffers - key
        val newNicklists = st0.nicklists - key
        val newBanlists = st0.banlists - key
        val newBanLoading = st0.banlistLoading - key
        val newQuietlists = st0.quietlists - key
        val newQuietLoading = st0.quietlistLoading - key
        val newExceptlists = st0.exceptlists - key
        val newExceptLoading = st0.exceptlistLoading - key
        val newInvexlists = st0.invexlists - key
        val newInvexLoading = st0.invexlistLoading - key

        val newSelected = if (st0.selectedBuffer == key) {
            val (netId, _) = splitKey(key)
            val serverKey = serverKey(netId)
            when {
                newBuffers.containsKey(serverKey) -> serverKey
                newBuffers.isNotEmpty() -> newBuffers.keys.first()
                else -> ""
            }
        } else st0.selectedBuffer

        syncActiveNetworkSummary(
            st0.copy(
                buffers = newBuffers,
                nicklists = newNicklists,
                banlists = newBanlists,
                banlistLoading = newBanLoading,
                quietlists = newQuietlists,
                quietlistLoading = newQuietLoading,
                exceptlists = newExceptlists,
                exceptlistLoading = newExceptLoading,
                invexlists = newInvexlists,
                invexlistLoading = newInvexLoading,
                selectedBuffer = newSelected
            )
        )
    }
}

/** Timestamp of a log line, or null when the line carries no parseable one. */
internal fun IrcViewModel.parseLogLineTimeMs(line: String): Long? {
    val parts = line.trimEnd().split('\t', limit = 2)
    if (parts.size != 2) return null
    return runCatching {
        LocalDateTime
            .parse(parts[0], logTimeFormatter)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
    }.getOrNull()
}


@Volatile private var topicBannerPrefixesCache: Set<String>? = null

/** Literal lead-ins of the channel-entry topic banners, in every shipped language. */
internal fun IrcViewModel.topicBannerPrefixes(): Set<String> {
    topicBannerPrefixesCache?.let { return it }
    val ids = intArrayOf(R.string.vm_ev_topic_is, R.string.vm_ev_topic_set_by)
    val out = mutableSetOf<String>()
    for (lang in fail.terrible.dev.heidrun.ui.SUPPORTED_LANGUAGES) {
        val res = runCatching {
            val cfg = android.content.res.Configuration(appContext.resources.configuration)
            cfg.setLocale(java.util.Locale.forLanguageTag(lang.code))
            appContext.createConfigurationContext(cfg).resources
        }.getOrNull() ?: continue
        for (id in ids) {
            runCatching { res.getString(id) }.getOrNull()
                ?.substringBefore('%')
                ?.trim()
                // vm_ev_topic_changed_by starts with the nick, so its prefix is empty and it
                // is skipped here: a mid-session topic change is real history and stays.
                ?.takeIf { it.length >= 3 }
                ?.let { out.add(it) }
        }
    }
    return out.also { topicBannerPrefixesCache = it }
}

/**
 * True for a channel-entry topic banner this client wrote in an earlier session. Kept in the
 * log as a record of what the topic was then, but not replayed into scrollback: the live
 * banner at the top of this session is the current one.
 */
internal fun IrcViewModel.isStaleTopicBanner(m: UiMessage): Boolean =
    m.from == null && topicBannerPrefixes().any { m.text.startsWith("* $it") }

@Volatile private var statusLineFirstWordsCache: Set<String>? = null

/**
 * First words of the server-status lines this client writes, in every shipped language, so
 * those lines aren't read back from a log as actions. Every banner id is passed in, and ids
 * whose translation starts with a format specifier drop out on their own, so new banners and
 * reordered translations need no list maintained.
 */
internal fun IrcViewModel.statusLineFirstWords(): Set<String> {
    statusLineFirstWordsCache?.let { return it }
    // Reached from the scrollback reader, where a throw would abort the whole load and
    // lose the buffer's history. Whatever was collected before the failure still beats
    // nothing, so the result is cached either way.
    val out = mutableSetOf<String>()
    runCatching {
        for (lang in fail.terrible.dev.heidrun.ui.SUPPORTED_LANGUAGES) {
            val res = runCatching {
                val cfg = android.content.res.Configuration(appContext.resources.configuration)
                cfg.setLocale(java.util.Locale.forLanguageTag(lang.code))
                appContext.createConfigurationContext(cfg).resources
            }.getOrNull() ?: continue
            for (id in STATUS_LINE_BANNERS) {
                runCatching { res.getString(id) }.getOrNull()
                    ?.substringBefore(' ')
                    ?.takeIf { it.isNotBlank() && !it.startsWith("%") }
                    ?.let { out.add(it) }
            }
        }
    }
    return out.also { statusLineFirstWordsCache = it }
}

internal fun IrcViewModel.parseLogLineToUiMessage(line: String, fallbackTimeMs: Long): UiMessage? {
    val trimmed = line.trimEnd()
    if (trimmed.isBlank()) return null
    // irssi's "--- Day changed" lines mark the file, not the conversation.
    if (trimmed.startsWith(LOG_DAY_CHANGED)) return null

    var timeMs = fallbackTimeMs
    var body = trimmed

    // New log format: "yyyy-MM-dd HH:mm:ss	<message>"
    val parts = trimmed.split('	', limit = 2)
    if (parts.size == 2) {
        val maybeTs = parts[0]
        val maybeBody = parts[1]
        val parsed = runCatching {
            LocalDateTime
                .parse(maybeTs, logTimeFormatter)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrNull()
        if (parsed != null) {
            timeMs = parsed
            body = maybeBody
        }
    }

    var from: String? = null
    var text = body
    var isAction = false

    // Log line styles, in priority order:
    //   "*nick* action text"   action (written by this client)
    //   "<nick> hello"         chat message
    //   "* nick action text"   older action format, only when the first word is a valid nick
    //     and not a status word
    //   anything else          status line (from = null)

    // IRC nick validation: may start with letter or _\[]{}|`^ and contain only those
    // characters plus digits and -.  Crucially excludes <, (, #, @, !, digits as first char.
    fun isValidNickChar(c: Char, first: Boolean): Boolean = when {
        c.isLetter() -> true
        c.isDigit() -> !first
        c == '-' -> !first
        c in "_\\[]{}|`^" -> true
        else -> false
    }
    fun looksLikeNick(s: String): Boolean =
        s.isNotEmpty() && s.length <= 32 &&
        s[0].let { isValidNickChar(it, first = true) } &&
        s.all { isValidNickChar(it, first = false) }

    // Resolved in every shipped language, not hardcoded in English: a translated banner's
    // first word passes the nick test and would parse as an action nick.
    val serverStatusFirstWords = statusLineFirstWords()

    if (body.startsWith("*") && body.length > 2 && body[1] != ' ' && body[1] != '*') {
        // New format: *nick* text
        val closeAst = body.indexOf('*', 1)
        if (closeAst > 1 && closeAst + 2 <= body.length) {
            val nick = body.substring(1, closeAst)
            if (looksLikeNick(nick)) {
                from = nick
                text = if (closeAst + 1 < body.length && body[closeAst + 1] == ' ')
                    body.substring(closeAst + 2)
                else
                    body.substring(closeAst + 1)
                isAction = true
            }
        }
    } else if (body.startsWith("<") && body.contains("> ")) {
        val end = body.indexOf("> ")
        if (end > 1) {
            from = body.substring(1, end)
            text = body.substring(end + 2)
        }
    } else if (body.startsWith("* ") && body.length > 2) {
        // Old action format - guard against server-status lines.
        val rest = body.substring(2)
        val sp = rest.indexOf(' ')
        if (sp > 0) {
            val nick = rest.substring(0, sp)
            // "* nick (user@host) has joined ...": a join, part or quit, not an action.
            val eventLine = rest.substring(sp + 1).let { after ->
                after.startsWith("(") && after.substringBefore(')').contains('@')
            }
            if (looksLikeNick(nick) && nick !in serverStatusFirstWords && !eventLine) {
                from = nick
                text = rest.substring(sp + 1)
                isAction = true
            }
            // else: server-status line - leave from=null, text=body (full line)
        }
    }

    return UiMessage(
        id = nextUiMsgId.getAndIncrement(),
        timeMs = timeMs,
        from = from,
        text = text,
        isAction = isAction,
        fromLog = true,
    )
}

internal fun IrcViewModel.setTopic(key: String, topic: String?) {
    val st = _state.value
    val buf = st.buffers[key] ?: UiBuffer(key)
    _state.update { st -> st.copy(buffers = st.buffers + (key to buf.copy(topic = topic))) }
}

/**
 * [names], each with its prefixes, listed in [bufferKey] as irssi's /names lists them: "[Users #chan]",
 * then each as "[@nick  ]" in columns as wide as the chat shows, ops first, then the total, such as
 * "#chan: Total of 5 nicks [1 ops, 0 halfops, 1 voices, 3 normal]". The /names layout setting may
 * draw the columns smaller, to fit more, or put the nicks on one line instead. [options] are /names's
 * -ops, -halfops, -voices and -normal, which list only those, and -count, only the total.
 */
internal fun IrcViewModel.appendNamesList(bufferKey: String, channel: String, names: List<String>, options: Set<String> = emptySet()) {
    val netId = splitKey(bufferKey).first
    val ps = prefixSymbols(netId)
    fun rank(sym: Char) = ps.indexOf(sym).let { if (it < 0) ps.length else it }
    val all = names.map { raw ->
        val sym = raw.firstOrNull()?.takeIf { it in ps } ?: ' '
        sym to raw.trimStart { it in ps }
    }.sortedWith(compareBy<Pair<Char, String>> { rank(it.first) }.thenBy { casefoldText(netId, it.second) })
    // Only the kinds asked for, when any are.
    val kinds = options intersect setOf("ops", "halfops", "voices", "normal")
    val shown = if (kinds.isEmpty()) all else all.filter { (sym, _) ->
        val k = namesCounts(listOf(sym), ps)
        ("ops" in kinds && k[0] > 0) || ("halfops" in kinds && k[1] > 0) || ("voices" in kinds && k[2] > 0) || ("normal" in kinds && k[3] > 0)
    }
    if (shown.isEmpty()) {
        append(bufferKey, from = null, text = "*** " + appContext.getString(R.string.vm_names_none, channel), isLocal = true, doNotify = false)
        return
    }
    if ("count" !in options) {
        append(bufferKey, from = null, text = "[" + appContext.getString(R.string.vm_names_users, channel) + "]", isLocal = true, doNotify = false)
        when (_state.value.settings.namesLayout) {
            NamesLayout.ONE_LINE -> {
                val line = shown.joinToString(" ") { (sym, nick) -> if (sym == ' ') nick else "$sym$nick" }
                append(bufferKey, from = null, text = line, isLocal = true, doNotify = false)
            }
            else -> {
                val full = namesColumns(shown, namesWidth())
                // Smaller, only when that fits more columns, so fewer rows.
                val small = if (_state.value.settings.namesLayout == NamesLayout.COLUMNS_SHRUNK) {
                    namesColumns(shown, namesWidth(NAMES_SHRUNK)).takeIf { it.size < full.size }
                } else null
                for (line in small ?: full) {
                    append(bufferKey, from = null, text = line, isLocal = true, doNotify = false, shrunk = small != null)
                }
            }
        }
    }
    val k = namesCounts(shown.map { it.first }, ps)
    append(bufferKey, from = null, text = appContext.getString(R.string.vm_names_total, channel, shown.size, k[0], k[1], k[2], k[3]), isLocal = true, doNotify = false)
}

/**
 * How many characters of the chat's fixed-width text fit across the screen, after the time, as
 * irssi takes its window's width: so a phone gets fewer columns and more rows. [scale] is the
 * text's size, smaller than the chat's for Columns, smaller to fit.
 */
internal fun IrcViewModel.namesWidth(scale: Float = 1f): Int {
    val res = appContext.resources
    val s = _state.value.settings
    val widthDp = res.displayMetrics.widthPixels / res.displayMetrics.density
    // A fixed-width character is about 0.6 of the text size, 14 at the default size.
    val charDp = 14f * 0.6f * s.fontScale * res.configuration.fontScale * scale
    val stamp = if (s.showTimestamps) 9 else 0
    return ((widthDp - 32f) / charDp).toInt().minus(stamp).coerceAtLeast(16)
}

internal fun IrcViewModel.append(
    bufferKey: String,
    from: String?,
    text: String,
    isAction: Boolean = false,
    isHighlight: Boolean = false,
    isPrivate: Boolean = false,
    isLocal: Boolean = false,
    timeMs: Long? = null,
    doNotify: Boolean = true,
    isMotd: Boolean = false,
    multiline: Boolean = false,
    /**
     * Its kind for reading aloud, when where it lands doesn't say: join, part, quit, nick, topic,
     * kick, mode, ownjoin, topicjoin, topicauto or topicreply; notice, pubnotice or snotice;
     * ctcp, wallops, invite or dcc.
     */
    speechKind: String? = null,
    /**
     * True for genuine server/connection error lines (from = "ERROR"). When set, the
     * notification (if any) is routed through NotificationHelper.notifyError and gated
     * on the per-network NetworkProfile.notifyOnErrors flag instead of the highlight/PM
     * settings, so errors stay out of the tray unless the user opted in for that network.
     */
    isError: Boolean = false,
    msgId: String? = null,
    replyToMsgId: String? = null,
    /**
     * True when this line is being replayed from a server- or bouncer-side history
     * source (chathistory, znc.in/playback, soju buffer playback). Drives the content-
     * fingerprint dedup path that catches duplicate replays without a msgid; live
     * messages skip that path entirely.
     */
    isHistory: Boolean = false,
    /** draft/chathistory-context: volunteered alongside the history that was asked for. */
    isChathistoryContext: Boolean = false,
    /**
     * E2E scheme the wire payload arrived under. Propagated into the resulting
     * UiMessage so the chat renderer can draw a per-scheme padlock icon. Null
     * for messages that never had an encryption prefix on the wire (the common
     * case for system lines, server numerics, etc.).
     */
    encryption: fail.terrible.dev.heidrun.crypto.E2eScheme? = null,
    /** Sent unencrypted into a conversation that has encryption on (see UiMessage.unencrypted). */
    unencrypted: Boolean = false,
    /** draft/oper-tag: sender is an IRC operator (see UiMessage.fromOper). */
    fromOper: Boolean = false,
    /** Bot Mode: sender is a bot (see UiMessage.fromBot). */
    fromBot: Boolean = false,
    /** draft/relaymsg: who relayed it (see UiMessage.relayedBy). */
    relayedBy: String? = null,
    /** +draft/channel-context: the channel a private message is about (see UiMessage.channelContext). */
    channelContext: String? = null,
    /** A message as the server sent it, ours echoed back included; false for one typed here. */
    fromServer: Boolean = false,
    /** A join, part or quit line (see UiMessage.presence). */
    presence: Presence? = null,
    /**
     * A connection drop or return copied into every buffer (see appendConnStatus). The
     * screen reader says it in the buffer in view whatever the read-aloud settings, as
     * nothing else tells a blind user the connection has gone.
     */
    isConnAlert: Boolean = false,
    /**
     * Who sent this notice: notices are shown with [from] null, so this is what lets one written
     * to you be read from another buffer, and left out by /speechignore.
     */
    noticeFrom: String? = null,
    /** What's said in place of [text]: a server notice's short wording. */
    spokenText: String? = null,
    /** False to show the line without reading it, as a server notice set to Show only. */
    readAloud: Boolean = true,
    /** False to keep the line out of the log, as a server notice's copies in every buffer. */
    logged: Boolean = true,
    /** Drawn smaller, as /names's columns may be (see UiMessage.shrunk). */
    shrunk: Boolean = false,
    /** Someone new asked for Off-the-Record (see UiMessage.otrRequest). */
    otrRequest: Boolean = false,
) {
    // A channel closed here, its part still on its way: a line for it would make the buffer
    // again, with nobody in it.
    if (!_state.value.buffers.containsKey(bufferKey) && isClosingChannel(bufferKey)) return
    val nowMs = System.currentTimeMillis()
    val ts = timeMs ?: localStampMs(splitKey(bufferKey).first, nowMs)
    // A buffer made just now, or by this line, has had nothing in it yet.
    val newBufferMadeAt = newBufferAtMs.remove(bufferKey)
    val isNewBuffer = !_state.value.buffers.containsKey(bufferKey) ||
        (newBufferMadeAt != null && nowMs - newBufferMadeAt < NEW_BUFFER_WINDOW_MS)

    // A server-stamped line this old is a replay however it arrived. The short threshold
    // only affects ordering; the long one also governs logging, unread and alerts.
    val serverNowMs = serverNowMs(splitKey(bufferKey).first, nowMs)
    val suspectReplay = isHistory ||
        (timeMs != null && timeMs < serverNowMs - BufferLog.REPLAY_SUSPICION_MS)
    // A live line this far behind is a replay too: behind the server's clock, once it's known,
    // so a replay without a batch is seen however it's ordered, oldest first making each line
    // the newest yet; or behind the newest live line, which needs no clock, so a phone clock
    // set wrong takes nothing live for a replay before the server's clock is known.
    val newestLive = if (!isHistory && timeMs != null) {
        newestLiveServerTimeMs.merge(splitKey(bufferKey).first, timeMs, ::maxOf)
    } else {
        null
    }
    val knownServerNow = if (newestLive != null) knownServerNowMs(splitKey(bufferKey).first, nowMs) else null
    val staleLive = timeMs != null && (
        (newestLive != null && timeMs < newestLive - STALE_LIVE_LINE_MS) ||
            (knownServerNow != null && timeMs < knownServerNow - STALE_LIVE_LINE_MS))

    // Playback for a buffer still reading its log waits for it, so the logged lines land
    // above and this line deduplicates and sorts against them.
    if (suspectReplay && deferReplay(bufferKey) { target ->
            append(
                bufferKey = target,
                from = from,
                text = text,
                isAction = isAction,
                isHighlight = isHighlight,
                isPrivate = isPrivate,
                isLocal = isLocal,
                timeMs = ts,
                doNotify = doNotify,
                isMotd = isMotd,
                multiline = multiline,
                speechKind = speechKind,
                isError = isError,
                msgId = msgId,
                replyToMsgId = replyToMsgId,
                isHistory = isHistory,
                isChathistoryContext = isChathistoryContext,
                encryption = encryption,
                unencrypted = unencrypted,
                fromOper = fromOper,
                fromBot = fromBot,
                relayedBy = relayedBy,
                channelContext = channelContext,
                presence = presence,
                isConnAlert = isConnAlert,
                noticeFrom = noticeFrom,
                spokenText = spokenText,
                readAloud = readAloud,
                logged = logged,
                shrunk = shrunk,
                otrRequest = otrRequest,
            )
        }
    ) return

    // A sender on this network's highlight-ignore list never highlights or alerts; the
    // message still gets appended. effectiveHighlight is used everywhere below in place
    // of the raw isHighlight so the badge, colour intent, and tray alert all agree.
    // A notice has no sender here, so its own is asked about.
    val senderNotifyIgnored = (from ?: noticeFrom)?.let { isNotifyIgnoredSender(splitKey(bufferKey).first, it) } == true
    val effectiveHighlight = isHighlight && !senderNotifyIgnored
    // A highlight word has its own sound; irssi-sound's hilight is kept for your nick.
    val mentionSound = if (effectiveHighlight && !isPrivate &&
        highlightKind(splitKey(bufferKey).first, text, isPrivate = false, bufferKey = bufferKey) == HighlightKind.WORD
    ) AppSound.HIGHLIGHT_WORD else AppSound.MENTION
    val msg = UiMessage(
        id = nextUiMsgId.getAndIncrement(),
        timeMs = ts,
        // A live line keeps when it arrived too, for showing the phone's time rather than the
        // server's, and one made here when it was made.
        arrivedMs = if (!isHistory && !staleLive && ts != nowMs) nowMs else null,
        fromHistory = isHistory,
        from = from,
        text = text,
        isAction = isAction,
        isMotd = isMotd,
        shrunk = shrunk,
        multiline = multiline,
        msgId = msgId,
        replyToMsgId = replyToMsgId,
        encryption = encryption,
        fromOper = fromOper,
        fromBot = fromBot,
        relayedBy = relayedBy,
        channelContext = channelContext,
        presence = presence,
        unencrypted = unencrypted,
        isMention = effectiveHighlight && from != null,
        otrRequest = otrRequest,
    )

    val origin = if (isHistory) MessageOrigin.REPLAY else MessageOrigin.LIVE

    // Self-echo replay dedup. Signatures key on the timestamp, so a local echo (device
    // clock) never matches its own replay (server clock). Matched on content and sender
    // instead. Outside the state update: a match consumes a tracker entry.
    val (selfNetId, _) = splitKey(bufferKey)
    val myNick = _state.value.connections[selfNetId]?.myNick ?: runtimes[selfNetId]?.myNick
    val isFromMe = from != null && (
        (myNick != null && sameNick(selfNetId, from, myNick)) || isRecentOwnNick(selfNetId, from)
    )
    // /filter: someone else's message matching a pattern isn't shown, read or kept.
    if (from != null && !isFromMe && !isLocal && lineFiltered(_state.value.settings.lineFilters, text)) return
    // This channel's own patterns, in history too, but never a line that mentions you, one of
    // yours from an earlier session, or a dropped connection's.
    if (from != null && !isFromMe && !isHighlight && !isConnAlert && !(suspectReplay && isProfileNick(selfNetId, from)) &&
        channelFilters(bufferKey, text)) return
    val isSelfEchoReplayDuplicate =
        isFromMe && isHistory && consumeSelfSendIfMatch(bufferKey, text, isAction)
    // Our own line as far as matching a replay goes. A replay may carry the nick we used
    // in an earlier session.
    val ownForDedup = isFromMe || (suspectReplay && from != null && isProfileNick(selfNetId, from))

    // A backfill captures replayed messages so the page merges at once; they take no
    // part in unread counts, logging or notifications. After the self-echo check, not
    // before: a page reaching back to the user's own recent lines needs the tracker.
    // Suppressed messages still count toward the page length.
    if (isHistory) chatHistory.noteCatchupLine(bufferKey, msg)
    if (isHistory && chatHistory.collect(bufferKey, msg, isSelfEchoReplayDuplicate, isChathistoryContext)) return

    // A stale live line is treated as history is: quiet unless the user asked otherwise.
    val settingsNow = _state.value.settings
    val quiet = isLocal || (staleLive && !settingsNow.ircHistoryCountsAsUnread)
    val mayNotify = doNotify && (!staleLive || settingsNow.ircHistoryTriggersNotifications)
    val floorMs = scrollbackFloorMs[bufferKey]

    var msgWasDuplicate = false
    _state.update { st: UiState ->
        msgWasDuplicate = false
        val buf = st.buffers[bufferKey] ?: UiBuffer(bufferKey)
        val cap = st.settings.maxScrollbackLines.coerceIn(100, 5000)

        val result = buf.log.insert(
            msg = msg,
            origin = origin,
            cap = cap,
            knownDuplicate = isSelfEchoReplayDuplicate,
            // How old a line is goes by the clock it was stamped with: the server's for one it
            // stamped, or made here with its clock known, and the phone's for one made here before.
            // Judged by the server's, one stamped here looked old with the server's clock ahead,
            // and a line said again was taken for a replayed copy and dropped.
            nowMs = if (timeMs == null && ts == nowMs) nowMs else serverNowMs,
            floorMs = floorMs,
            skewSeconds = if (ownForDedup) BufferLog.OWN_SIGNATURE_SKEW_SECONDS else BufferLog.SIGNATURE_SKEW_SECONDS,
        )

        // A rejected message leaves its identity behind for a third-route copy.
        if (result is BufferLog.Insert.Duplicate) {
            msgWasDuplicate = true
            if (result.log === buf.log) return@update st
            return@update st.copy(buffers = st.buffers + (bufferKey to buf.copy(log = result.log)))
        }


        // A buffer only counts as seen when the user can actually see it: right screen,
        // right buffer, and the app in the foreground. Without the foreground check a
        // message arriving in the background marks itself read and the unread bar never
        // appears, even though a notification fired for it.
        val isSelected = (bufferKey == st.selectedBuffer
            && st.screen == AppScreen.CHAT
            && AppVisibility.isForeground) || bufferKey in bubblesShowing
        val unreadInc = if (!isSelected && !quiet) 1 else 0
        val highlightInc = if (!isSelected && effectiveHighlight && !quiet) 1 else 0

        // Only ever forward: a replayed line is older than what the user has already seen.
        val newLastRead = if (isSelected) {
            val known = buf.lastReadTimestamp?.let { parseMarkReadMs(it) }
            if (known != null && known > ts) buf.lastReadTimestamp
            else java.time.Instant.ofEpochMilli(ts + 1L).toString()
        } else {
            buf.lastReadTimestamp
        }

        st.copy(
            buffers = st.buffers + (bufferKey to buf.copy(
                log = result.log,
                unread = buf.unread + unreadInc,
                highlights = buf.highlights + highlightInc,
                lastReadTimestamp = newLastRead,
            ))
        )
    }
    val st = _state.value
    if (msgWasDuplicate) return

    // Record genuine local echoes of our own outgoing messages so a later bouncer
    // history-replay of the same line (after a reconnect) can be recognised and
    // dropped. Gate: it's our nick, it's NOT history (a real live echo, not a
    // replay), and it's a local echo (isLocal). The isHistory guard prevents a
    // replayed own-message that slipped past dedup from re-arming the tracker, and
    // the !isSelfEchoReplayDuplicate guard is implicit since duplicates already
    // returned above.
    if (isFromMe && !isHistory && isLocal) {
        recordSelfSend(bufferKey, text, isAction)
        recordOwnNick(selfNetId, from)
    }

    // Advance the boundary only for a committed replay: a deduplicated one would
    // describe a message the user cannot see.
    if (isHistory) chatHistory.noteReplay(bufferKey, ts)
    // Counted by sender, not isLocal: a replayed line is passed in as local when replays
    // don't count as unread, which is the default.
    if ((isHistory || staleLive) && from != null && !isPseudoBuffer(splitKey(bufferKey).second)) {
        noteReplayedLine(selfNetId, bufferKey)
    }

    // The upper end of any gap this session has to fill. Only a message the server sent
    // will do: a local line has no msgid and a clock the server never saw.
    if (!isHistory && !staleLive && !isLocal && from != null) sessionFirstLive.putIfAbsent(bufferKey, msg)

    // A join, part, quit and the like, for logs and history that leave them out or let them go sooner.
    val isEventLine = presence != null || speechKind in HISTORY_EVENT_KINDS

    // Logging. A replay is written only when newer than what was logged before this
    // connection; in-memory dedup cannot cover this alone, since the scrollback load runs on
    // IO and a fast replay can beat it. Lines logged since the connection began, such as
    // our join, don't count: a bouncer plays back what it held after sending the JOIN.
    val alreadyOnDisk =
        (isHistory || staleLive) && (loggedBeforeConnectMs[bufferKey]?.let { ts <= it } == true)
    // A decrypted line, ours or theirs, is kept out unless encrypted conversations are logged.
    if (logged && !alreadyOnDisk && mayShareDecrypted(encryption, _state.value.settings.logEncrypted)) {
        val held = isFromMe && isLocal && !isHistory &&
            holdOwnLogLine(bufferKey, from, text, isAction, ts, encryption)
        if (!held) {
            writeLogLine(bufferKey, ts, from, text, isAction, event = isEventLine)
            if (timeMs != null) lastLoggedServerMs.merge(bufferKey, ts, ::maxOf)
        }
    }

    // Kept history: what was shown, live or replayed, but not our own notes such as command
    // results.
    if (logged && keepsHistory(bufferKey) && !(isLocal && from == null && presence == null && speechKind == null) &&
        !isPseudoBuffer(splitKey(bufferKey).second) && mayShareDecrypted(encryption, st.settings.logEncrypted)
    ) {
        // A line said now, shown as new, is a new line even when it says what the last one did,
        // such as "lol" twice; one typed here has neither the server's time nor its id yet. Only
        // a replay may be a copy of one kept before.
        keepInHistory(bufferKey, msg, isFromMe, event = isEventLine, fresh = msgId == null && !isHistory && !suspectReplay)
    }

    // notifications
    // Suppress only when the buffer is actively visible to the user - i.e. it's the
    // selected buffer on the CHAT screen AND the app is in the foreground.
    // If the app is backgrounded, always notify regardless of which buffer is "selected",
    // because the user can't see the message.
    val isActivelyVisible = (bufferKey == st.selectedBuffer
        && st.screen == AppScreen.CHAT
        && AppVisibility.isForeground) || bufferKey in bubblesShowing
    if (isActivelyVisible && !isHistory && from != null && !isFromMe) sendReadReceipt(bufferKey)
    // Read aloud: live lines in the buffer in view; event lines and our own only when asked for.
    // A connection alert is read once even when it lands in two buffers in view (a bubble and
    // the app), and once whether or not event lines are read too.
    val readSettings = st.settings
    val isCommandResult = isLocal && from == null && !isHistory &&
        nowMs - lastUserCommandAtMs < COMMAND_RESULT_WINDOW_MS
    // Each kind of line is read or not as its level says; mentions always are. Your own join is
    // too, in the buffer you're in, and the topic as you join can be read with topic changes not.
    val bufferName = splitKey(bufferKey).second
    val level = speechLevelOf(speechKind, from, isAction, bufferName, isChannelOnNet(splitKey(bufferKey).first, bufferName), isLocal)
    val levelRead = effectiveHighlight || level in readSettings.speechLevels ||
        ((speechKind == "ownjoin" || (speechKind == "topicjoin" && readSettings.readTopicOnJoin)) &&
            (isActivelyVisible || (AppVisibility.isForeground && bufferKey == st.selectedBuffer)))
    // A conversation's own Read aloud choice overrides the app-wide one.
    val speaks = isConnAlert || isCommandResult || when (speechChoiceFor(bufferKey)) {
        null -> readsAloud(readSettings, isFromMe, false, levelRead)
        fail.terrible.dev.heidrun.data.ChannelSpeech.ALL -> readsAloud(readSettings.copy(readMessagesAloud = true), isFromMe, false, levelRead)
        fail.terrible.dev.heidrun.data.ChannelSpeech.MENTIONS -> !isFromMe && (effectiveHighlight || isPrivate)
        fail.terrible.dev.heidrun.data.ChannelSpeech.OFF -> false
    }
    // Do not disturb holds back reading aloud, but not connection alerts, the results of what
    // you typed, or those let through.
    val dndQuiet = dndHolds(from, isPrivate)
    // /speechignore: shown, but not read aloud or announced.
    val speechLeftOut = speechIgnores(readSettings.speechIgnore, from ?: noticeFrom, splitKey(bufferKey).second)
    // Read aloud when Heidrun isn't open: with Heidrun's voice once it's left, but for a
    // conversation open as a bubble, which is in view and read as it is. Mentions and private
    // messages, or the same as while it's open, with the buffer left there as the one on screen.
    // A muted buffer stays quiet.
    val away = !isActivelyVisible && readsWhileAway() && !isBufferMuted(bufferKey)
    val awayAsOpen = away && readSettings.speech.backgroundReads == fail.terrible.dev.heidrun.BackgroundReads.AS_WHEN_OPEN
    val awayMentions = away && !awayAsOpen
    // On the lock screen, an encrypted line is read only as who sent it and where, as its
    // notification would hide it there.
    val hiddenWhileLocked = away && encryption != null && phoneLocked()
    // Whether a notification with a sound will be posted for this line, so nothing else sounds too.
    val notifyNow = mayNotify && !isActivelyVisible && !quiet && st.settings.notificationsEnabled &&
        (st.settings.notifyWhileOpen || !AppVisibility.isForeground) &&
        !senderNotifyIgnored && !isBufferMuted(bufferKey)
    val notificationWillSound = notifyNow && !isError &&
        ((isPrivate && st.settings.notifyOnPrivateMessages) ||
            (!isPrivate && effectiveHighlight && st.settings.notifyOnHighlights && st.settings.playSoundOnHighlight))
    // The sound gate's answer for this line, asked once, when something first sounds or vibrates
    // for it: a mention or private message as an alert, how old it is saying whether it's
    // catching up, and another line as a message's sound.
    val gateSound = if (isPrivate) AppSound.PRIVATE else if (effectiveHighlight) mentionSound else AppSound.MESSAGE
    val ageMs = timeMs?.let { (serverNowMs - it).coerceAtLeast(0L) }
    val lineGate = lazy { askSoundGate(gateSound, ageMs) }
    val gate = { lineGate.value }
    // With Heidrun left, what's read waits for the sound of the notification posted for it
    // below, a channel's every message's included, so it isn't said over it.
    fun afterNotificationSound() {
        val everyMessage = !notificationWillSound && notifyNow && !isPrivate && from != null && !isFromMe &&
            channelPrefsFor(bufferKey).notifyAll
        if (!away || dndQuiet || !(notificationWillSound || everyMessage)) return
        // Not for a sound the gate holds back. Only looked at: the notification may yet not be
        // posted, as when a push has notified for the message already.
        val verdict = if (lineGate.isInitialized()) lineGate.value else askSoundGate(gateSound, ageMs, peek = true)
        if (!verdict.sound) return
        val netName = st.networks.firstOrNull { it.id == splitKey(bufferKey).first }?.name ?: ""
        val ms = runCatching {
            notifier.alertSoundMs(netName, private = isPrivate, word = mentionSound == AppSound.HIGHLIGHT_WORD,
                everyMessage = everyMessage, ownSound = backgroundSoundsOn())
        }.getOrDefault(0L)
        ttsSpeaker.holdFor(ms)
    }
    // Read from the buffer in view, and from others as Read aloud from says, while Heidrun is open,
    // as a screen reader only speaks for the app on screen. A line from elsewhere says where it's
    // from; connection alerts, copied into every buffer, are read once as they are.
    val speechHere = isActivelyVisible || ((AppVisibility.isForeground || awayAsOpen) && !isConnAlert &&
        when (readSettings.speechBuffers) {
            BufferSounds.ON_SCREEN -> awayAsOpen && bufferKey == st.selectedBuffer && st.screen == AppScreen.CHAT
            BufferSounds.CURRENT -> bufferKey == st.selectedBuffer
            BufferSounds.ALL -> !isBufferMuted(bufferKey)
        })
    if (speechHere && !isHistory && !staleLive && speaks && readAloud &&
        (!dndQuiet || isConnAlert || isCommandResult) && !speechLeftOut &&
        (!isConnAlert || firstConnAlert("${splitKey(bufferKey).first}|$text"))) {
        // In a busy conversation, ordinary lines become a count; alerts, results and mentions
        // are always read.
        val always = isConnAlert || isCommandResult || effectiveHighlight
        if (always || !speechBusy(bufferKey)) {
            val spokenHere = if (hiddenWhileLocked) readAloudWords(bufferKey, msg, from, appContext.getString(R.string.push_encrypted), false, null, false)
                else readAloudWords(bufferKey, msg, from, spokenText ?: text, isAction, encryption, unencrypted)
            val spoken = if (isActivelyVisible) spokenHere else speechWhere(bufferKey, spokenHere)
            // A script's SPEAK handler may reword it or keep it quiet; an encrypted line only
            // reaches it when scripts may read encrypted messages.
            val said = if (mayShareDecrypted(encryption, readSettings.scriptsReadEncrypted))
                scriptEngine.onSpeak(splitKey(bufferKey).first, splitKey(bufferKey).second, from, spoken, isPrivate, isMine = isFromMe)
            else fail.terrible.dev.heidrun.script.TextResult(spoken, false)
            if (!said.halted && said.text.isNotBlank()) {
                if (awayAsOpen) afterNotificationSound()
                announceForScreenReader(said.text, bufferKey, away = awayAsOpen)
            }
        }
    }
    // Mentions, and private messages and notices written to you, from conversations not on screen,
    // read while the app is open, each when asked for; a conversation set not to read aloud stays
    // quiet. Notices follow their level, and a service's answer can run to many lines, so only the
    // first of a burst is read.
    val announceFrom = from ?: noticeFrom
    val serviceNotice = noticeFrom != null && !isPrivate
    // A muted conversation, or someone in Mute highlights from, alerts in no way, this included.
    val mutedHere = senderNotifyIgnored || isBufferMuted(bufferKey)
    // Not when Read aloud from has read it already. With Heidrun left, as Read aloud when Heidrun
    // isn't open says: mentions and private messages whatever these say, or as while it's open.
    val readsFromOther = !(speechHere && speaks) && !mutedHere &&
        !dndQuiet && !speechLeftOut && !isActivelyVisible && (AppVisibility.isForeground || away) &&
        !isHistory && !staleLive && announceFrom != null && !isFromMe &&
        speechChoiceFor(bufferKey) != fail.terrible.dev.heidrun.data.ChannelSpeech.OFF &&
        if (isPrivate || serviceNotice) (readSettings.readOtherPrivate || awayMentions) &&
            (noticeFrom == null || level in readSettings.speechLevels)
        else (readSettings.announceOtherConversations || awayMentions) && effectiveHighlight
    // Read as a line in view is, by the same settings, with where it's from first; a flood of
    // notices becomes a count when Busy summary is on, as any busy conversation does.
    if (readsFromOther && (effectiveHighlight || !speechBusy(bufferKey))) {
        // A notice is shown as "* <NickServ> text"; it's read as the text, from its sender.
        val line = if (noticeFrom != null) text.removePrefix("* <$noticeFrom> ").removePrefix("<$noticeFrom> ") else text
        val spoken = speechWhere(bufferKey,
            if (hiddenWhileLocked) readAloudWords(bufferKey, msg, announceFrom, appContext.getString(R.string.push_encrypted), false, null, false)
            else readAloudWords(bufferKey, msg, announceFrom, line, isAction, encryption, unencrypted))
        val said = if (mayShareDecrypted(encryption, readSettings.scriptsReadEncrypted))
            scriptEngine.onSpeak(splitKey(bufferKey).first, splitKey(bufferKey).second, announceFrom, spoken, isPrivate, isMine = false)
        else fail.terrible.dev.heidrun.script.TextResult(spoken, false)
        if (!said.halted && said.text.isNotBlank()) {
            if (away) afterNotificationSound()
            announceForScreenReader(said.text, bufferKey, away = away)
        }
        // With a notification on its way, its sound is played below, through the Sound channel. A
        // notice has sounded where it arrived. With Heidrun left, its sounds are as they were.
        if (!notificationWillSound && !serviceNotice && !away) appSoundForOther(if (isPrivate) AppSound.PRIVATE else mentionSound, announceFrom, gate)
    }
    // A private buffer opening where you aren't looking is said, such as "New query with
    // NickServ", whoever's line opened it, unless that line was just read.
    if (isNewBuffer && !readsFromOther && !mutedHere && !dndQuiet && !speechLeftOut && !isActivelyVisible &&
        AppVisibility.isForeground && !isHistory && !staleLive &&
        !bufferName.startsWith("*") && !isPseudoBuffer(bufferName) && !isDccChatBufferName(bufferName) &&
        !isChannelOnNet(splitKey(bufferKey).first, bufferName) &&
        speechChoiceFor(bufferKey) != fail.terrible.dev.heidrun.data.ChannelSpeech.OFF
    ) {
        announceForScreenReader(appContext.getString(R.string.announce_new_private, bufferName))
    }
    // HIGHLIGHT for scripts: a live line from someone else that mentions you, or a private
    // message, decrypted ones only when scripts may read them.
    if (!isHistory && !staleLive && from != null && !isFromMe && (effectiveHighlight || isPrivate) &&
        mayShareDecrypted(encryption, readSettings.scriptsReadEncrypted)) {
        runCatching {
            scriptEngine.dispatch("HIGHLIGHT", fail.terrible.dev.heidrun.script.EventData(
                network = splitKey(bufferKey).first, buffer = splitKey(bufferKey).second,
                from = from, text = stripIrcFormatting(text), isAction = isAction, isPrivate = isPrivate,
            ))
        }
    }
    // The Links list: live links, ours too when asked for, encrypted ones only as they're logged.
    if (readSettings.collectLinks && !isHistory && !staleLive && from != null &&
        (!isFromMe || readSettings.collectOwnLinks) && mayShareDecrypted(encryption, readSettings.logEncrypted)) {
        recordLinks(bufferKey, from, text, ts, msgId, toScripts = mayShareDecrypted(encryption, readSettings.scriptsReadEncrypted))
    }
    // A frame round the screen for a mention or private message, in any conversation.
    if (readSettings.flashOnMention && !dndQuiet && AppVisibility.isForeground && !isHistory && !staleLive &&
        from != null && !isFromMe && (effectiveHighlight || isPrivate)
    ) {
        mentionFlash.tryEmit(Unit)
    }
    // The camera light, too, when asked for.
    if (readSettings.cameraFlashOnMention && !dndQuiet && AppVisibility.isForeground && !isHistory && !staleLive &&
        from != null && !isFromMe && (effectiveHighlight || isPrivate)
    ) {
        viewModelScope.launch { blinkCameraLight(appContext) }
    }
    // Sounds for the conversation on screen, where notifications stay quiet, and for others as
    // Sounds for messages and events says. A mention or private message elsewhere sounds once,
    // with its notification or announcement, not here as well. A person's notice written to you
    // is appended with no sender, as notices are, and alerts as a private message from them.
    val alertFrom = from ?: noticeFrom?.takeIf { isPrivate }
    if ((isActivelyVisible || bufferSoundsFor(bufferKey)) && !isHistory && !staleLive && alertFrom != null) {
        // Open as a bubble: in view, though Heidrun itself may not be in front.
        val inBubble = bufferKey in bubblesShowing
        when {
            // Our own lines sound once, as they're sent, not again when the server echoes them.
            isFromMe -> if (isLocal) playAppSound(when {
                isAction -> AppSound.OWN_ACTION
                isPrivate -> AppSound.OWN_PRIVATE
                else -> AppSound.OWN_MESSAGE
            })
            // No notification here, so a mention or private message still sounds, as set. A
            // private message first: each one counts as a highlight too, and has its own sound.
            isPrivate -> if (isActivelyVisible) {
                if (st.settings.mentionSoundInView && !isBufferMuted(bufferKey)) playAlertSound(AppSound.PRIVATE, alertFrom, inBubble, gate) else playAppSound(AppSound.PRIVATE, alertFrom, inBubble, gate)
            }
            effectiveHighlight -> if (isActivelyVisible) {
                if (st.settings.mentionSoundInView && !isBufferMuted(bufferKey)) playAlertSound(mentionSound, from, inBubble, gate) else playAppSound(mentionSound, from, inBubble, gate)
            }
            isAction -> playAppSound(AppSound.ACTION, inBubble = inBubble, gate = gate)
            else -> playAppSound(AppSound.MESSAGE, inBubble = inBubble, gate = gate)
        }
    }
    if (effectiveHighlight && !isPrivate && !isLocal && !isFromMe && from != null &&
        splitKey(bufferKey).let { (n, b) -> isChannelOnNet(n, b) }) {
        recordMention(bufferKey, from, text, ts, msgId, seen = isActivelyVisible || isHistory)
    }
    // Notify while open off: no notification while the app is open, just the sound.
    if (mayNotify && !isActivelyVisible && !quiet && st.settings.notificationsEnabled &&
        AppVisibility.isForeground && !st.settings.notifyWhileOpen && !senderNotifyIgnored &&
        !isBufferMuted(bufferKey) && !isHistory && alertFrom != null && !isFromMe &&
        (if (isPrivate) st.settings.notifyOnPrivateMessages else effectiveHighlight && st.settings.notifyOnHighlights)
    ) {
        // A mention's only with Sound for mentions and highlight words on, as its notification's is.
        if (isPrivate || st.settings.playSoundOnHighlight) playAlertSound(if (isPrivate) AppSound.PRIVATE else mentionSound, alertFrom, gate = gate)
        // Alerted for, so a push of the same message doesn't notify after.
        msgId?.let { fail.terrible.dev.heidrun.data.NotifiedMessages.claim(appContext, "msgid:$it") }
    }
    if (mayNotify && !isActivelyVisible && !quiet && st.settings.notificationsEnabled &&
        (st.settings.notifyWhileOpen || !AppVisibility.isForeground)) {
        val (netId, bufferName) = splitKey(bufferKey)
        // An encrypted message's text stays out of its notification, unless asked for: Android
        // shows notifications on the lock screen, a watch and to apps that may read them.
        val hideText = encryption != null && !st.settings.encryption.notifyEncryptedText
        // The channel a private message is about goes before it, as the conversation shows it.
        val cleanText = if (hideText) appContext.getString(R.string.push_encrypted)
            else msg.channelContext?.let { "[$it] " }.orEmpty() + stripIrcFormatting(text)
        val preview = when {
            from == null || hideText -> cleanText
            isAction -> "* $from $cleanText"
            else -> "<$from> $cleanText"
        }
        // notifTitle is what the user sees; bufferForNotif is the key used to
        // route the tap back to the correct buffer.  Keep them separate so that
        // the human-readable network name can be shown without being mistaken
        // for a channel name when the intent is handled.
        // A person's notice is shown wherever notices go, a channel or someone else's
        // conversation among them, but its notification is their own conversation's: Reply
        // answers the buffer it's posted for, which has to be the sender.
        val noticeSender = noticeFrom?.takeIf { isPrivate && from == null }
        val notifTitle = noticeSender ?: if (bufferName == "*server*") {
            st.networks.firstOrNull { it.id == netId }?.name ?: "Server"
        } else bufferName
        val netDisplayName = st.networks.firstOrNull { it.id == netId }?.name ?: ""
        val bufferForNotif = noticeSender ?: bufferName  // otherwise the real buffer key segment
        val notifKey = if (noticeSender != null) resolveBufferKey(netId, noticeSender) else bufferKey
        // Snippet for quote-fallback when server lacks +reply cap.
        val originalSnippet = if (hideText) "" else stripIrcFormatting(text).take(100)
        val senderNick = from ?: noticeSender ?: ""
        // The message as the conversation view shows it, under the sender's name.
        val notifBody = if (isAction && from != null && !hideText) "* $from $cleanText" else cleanText
        val selfNick = st.connections[netId]?.myNick
        // Build a stable cross-session anchor for notification → scroll.
        // Prefer the server-assigned IRC msgid (survives process restarts).
        // Fall back to epoch-seconds|nick|textPrefix which survives chathistory reload.
        val msgAnchor = when {
            msgId != null -> "msgid:$msgId"
            // Not with the text in it, which goes with the notification's tap.
            hideText -> "uiid:${msg.id}"
            else -> "ts:${ts / 1000}|${(from ?: "")}|${stripIrcFormatting(text).take(80)}"
        }
        val net = st.networks.firstOrNull { it.id == netId }
        // While Heidrun is open, every sound is the app's own, on the Sound channel chosen in
        // Settings: the notification is posted silently and the alert sound is played here.
        // In the background, the notification's channel sounds, as Android has it set, unless
        // Play sounds in the background is on: then the app's own sound, as while open.
        val inApp = AppVisibility.isForeground
        val ownSound = inApp || backgroundSoundsOn()
        // Do not disturb: the notification still comes, without sound, vibration or repeats. The
        // sound gate's [gate], asked once the message is known to be new, may post it silently and
        // without vibrating too: too soon after another, a flood, or catching up.
        val postSilent = ownSound || dndQuiet
        // With Vibrate in the background on, Heidrun's own vibration for [sound] in the background,
        // as for its sound, in place of the notification's and Vibrate for mentions and private
        // messages.
        fun ownHaptic(sound: AppSound) = !inApp && !dndQuiet && vibratesInBackground(sound, alert = true)
        // Posted silently for Heidrun's own sound in the background, it still vibrates as Android
        // would have for it, unless Heidrun vibrates itself.
        fun vibrateAnyway(ownHaptic: Boolean) = ownSound && !inApp && !dndQuiet && !ownHaptic
        when {
            // Errors: opt-in per network, dedicated error notification, never a chat ping.
            isError -> {
                if (net?.notifyOnErrors == true) {
                    runCatching { notifier.notifyError(netId, bufferForNotif, cleanText, notifTitle, msgAnchor = msgAnchor) }
                }
            }
            // Sender on the highlight-ignore list, or a muted buffer: the message is visible
            // but raises no alert.
            senderNotifyIgnored || isBufferMuted(bufferKey) -> { /* intentionally silent */ }
            isPrivate && st.settings.notifyOnPrivateMessages -> {
                val haptic = ownHaptic(AppSound.PRIVATE)
                // A false return means a Web Push already alerted for this message
                val posted = runCatching { notifier.notifyPm(netId, bufferForNotif, preview, msg.id, notifTitle, from = senderNick, originalText = originalSnippet, msgAnchor = msgAnchor, networkName = netDisplayName, body = notifBody, timeMs = ts, selfName = selfNick, silent = postSilent, vibrate = vibrateAnyway(haptic), ownVibration = haptic, gate = gate) }
                    .getOrDefault(false)
                // A notice shown elsewhere: its notification goes when it's read there.
                if (posted) runCatching {
                    if (noticeSender == null) notifier.sentDirectly(bufferForNotif)
                    else if (noticeSender != bufferName) notifier.noticeShownIn(netId, bufferName, noticeSender)
                }
                if (posted && (ownSound || haptic)) playAlertSound(AppSound.PRIVATE, from, gate = gate)
                if (posted && !inApp && !dndQuiet && !haptic && st.settings.vibrateOnHighlight && gate().vibrate) {
                    runCatching { vibrateForHighlight(st.settings.vibrateIntensity, private = true) }
                }
                if (posted && !inApp && !dndQuiet) scheduleRepeatAlerts(notifKey, privateMessage = true, sound = AppSound.PRIVATE, from = from)
            }
            // Not a private message: each one counts as a highlight, and with Private messages
            // off it would notify here, as a mention.
            effectiveHighlight && !isPrivate && st.settings.notifyOnHighlights -> {
                // As its sound, only with Sound for mentions and highlight words on.
                val haptic = st.settings.playSoundOnHighlight && ownHaptic(mentionSound)
                val posted = runCatching { notifier.notifyHighlight(netId, bufferForNotif, preview, st.settings.playSoundOnHighlight, msg.id, notifTitle, from = senderNick, originalText = originalSnippet, msgAnchor = msgAnchor, networkName = netDisplayName, body = notifBody, timeMs = ts, selfName = selfNick, silent = postSilent, word = mentionSound == AppSound.HIGHLIGHT_WORD, vibrate = vibrateAnyway(haptic), ownVibration = haptic, gate = gate) }
                    .getOrDefault(false)
                if (posted && (ownSound || haptic) && st.settings.playSoundOnHighlight) playAlertSound(mentionSound, from, gate = gate)
                if (posted && !inApp && !dndQuiet && !haptic && st.settings.vibrateOnHighlight && gate().vibrate) {
                    runCatching { vibrateForHighlight(st.settings.vibrateIntensity) }
                }
                if (posted && !inApp && !dndQuiet) scheduleRepeatAlerts(bufferKey, privateMessage = false,
                    sound = mentionSound.takeIf { st.settings.playSoundOnHighlight }, from = from)
            }
            // A channel set to notify for every message: someone else's line that isn't a mention.
            !isPrivate && from != null && !isFromMe && channelPrefsFor(bufferKey).notifyAll -> {
                val haptic = ownHaptic(AppSound.MESSAGE)
                val posted = runCatching { notifier.notifyHighlight(netId, bufferForNotif, preview, true, msg.id, notifTitle, from = senderNick, originalText = originalSnippet, msgAnchor = msgAnchor, networkName = netDisplayName, body = notifBody, timeMs = ts, selfName = selfNick, silent = postSilent, channelId = fail.terrible.dev.heidrun.NotificationHelper.CH_CHANNEL_MESSAGES, vibrate = vibrateAnyway(haptic), ownVibration = haptic, gate = gate) }
                    .getOrDefault(false)
                if (posted && (ownSound || haptic)) playAlertSound(AppSound.MESSAGE, from, gate = gate)
            }
        }
    }
}

/**
 * [spoken], for a buffer not on screen, with where it's from first: "In #rust, alice: hi", or
 * "Privately, bob: hi", with the network too when it isn't the one in view.
 */
private fun IrcViewModel.speechWhere(bufferKey: String, spoken: String): String {
    val st = _state.value
    val (netId, name) = splitKey(bufferKey)
    val viewNet = splitKey(st.selectedBuffer).first
    val netName = st.networks.firstOrNull { it.id == netId }?.name ?: netId
    val net = netName.takeIf { viewNet.isNotBlank() && viewNet != netId }
    return when {
        name == "*server*" -> appContext.getString(R.string.speech_in, netName, spoken)
        isChannelOnNet(netId, name) ->
            if (net != null) appContext.getString(R.string.speech_in_on, name, net, spoken)
            else appContext.getString(R.string.speech_in, name, spoken)
        net != null -> appContext.getString(R.string.speech_privately_on, net, spoken)
        else -> appContext.getString(R.string.speech_privately, spoken)
    }
}

/**
 * The words read aloud for [msg] as it arrives: its line, as [speechFor] has it, and with Read
 * aloud says these too on, what Also read with each message adds to it, but for reactions, which
 * come later. Off, it's the line alone, encryption label and all, as always.
 */
private fun IrcViewModel.readAloudWords(
    bufferKey: String,
    msg: UiMessage,
    from: String?,
    text: String,
    isAction: Boolean,
    encryption: fail.terrible.dev.heidrun.crypto.E2eScheme?,
    unencrypted: Boolean,
): String {
    val s = _state.value.settings
    val line = speechFor(from, text, isAction, msg.shownTimeMs(s.showServerTime), encryption, unencrypted,
        encryptionLabel = !s.readAloudExtras || SpeechExtra.ENCRYPTION in s.speechExtras)
    return if (s.readAloudExtras) withSpeechExtras(splitKey(bufferKey).first, msg, line, reactions = false) else line
}

/** How long after a typed command its local result lines are read out: see lastUserCommandAtMs. */
private const val COMMAND_RESULT_WINDOW_MS = 3_000L

/** How soon after a buffer is made its first line still counts as opening it. */
private const val NEW_BUFFER_WINDOW_MS = 10_000L

/**
 * The words read for a chat line, following the speech settings: order, time, brackets, the
 * custom format, and encryption said first, as the badge on screen does. Read-aloud, the review
 * keys and actions, and a message's own description all use it, so a line always sounds the same.
 */
internal fun IrcViewModel.speechFor(
    from: String?,
    text: String,
    isAction: Boolean,
    ts: Long,
    encryption: fail.terrible.dev.heidrun.crypto.E2eScheme?,
    unencrypted: Boolean = false,
    /** Whether an encrypted line's label is said; a line sent unencrypted is always said so. */
    encryptionLabel: Boolean = true,
): String {
    val s = _state.value.settings
    // The time is read only while the chat shows it, where Read the time says.
    val timePlace = if (s.showTimestamps) s.speechTime else SpeechTime.OFF
    val time = if (timePlace != SpeechTime.OFF || "{time}" in s.speechTemplate) {
        timeFormatter(s.timePattern(android.text.format.DateFormat.is24HourFormat(appContext))).format(java.util.Date(ts))
    } else {
        ""
    }
    val encPrefix = encryption?.takeIf { encryptionLabel }?.let { appContext.getString(encryptionPrefixRes(it)) + " " }
        ?: if (unencrypted) appContext.getString(R.string.chat_not_encrypted_prefix) + " " else ""
    // Brief wording leaves the user@host out of joins, parts and quits: "alice has joined #rust".
    val plain = stripIrcFormatting(text).let { t ->
        if (s.speechBrief && from == null) t.replace(BRIEF_USERHOST, "") else t
    }.let { speakableSymbols(it, s.speechSymbols) }
    return encPrefix + spokenLine(
        from = from,
        text = plain,
        isAction = isAction,
        time = time,
        order = s.speechOrder,
        timePlace = timePlace,
        template = s.speechTemplate,
        nickStyle = if (s.speechStripBrackets) null else s.nickStyle,
        timeStyle = if (s.speechStripBrackets) null else s.timestampStyle,
    )
}

/** "(user@host)" in an event line, with the space before it. */
private val BRIEF_USERHOST = Regex("\\s*\\([^()\\s]*@[^()\\s]*\\)")

/** The words read for [m], as [speechFor], with its encryption label as Also read with each message says. */
fun IrcViewModel.spokenMessage(m: UiMessage): String =
    speechFor(m.from, m.text, m.isAction, m.shownTimeMs(_state.value.settings.showServerTime), m.encryption, m.unencrypted,
        encryptionLabel = SpeechExtra.ENCRYPTION in _state.value.settings.speechExtras)

/**
 * [line], the words read for [m], with what's said around it as Also read with each message
 * chooses: operator and bot first, then the display name, who relayed it, which is always said,
 * and, with [reactions], its reactions. Read receipts and the place in the list are the list's own.
 */
internal fun IrcViewModel.withSpeechExtras(netId: String, m: UiMessage, line: String, reactions: Boolean = true): String {
    val st = _state.value
    val extras = st.settings.speechExtras
    val before = listOfNotNull(
        appContext.getString(R.string.chat_oper_prefix).takeIf { m.fromOper && SpeechExtra.OPER in extras },
        appContext.getString(R.string.chat_bot_prefix).takeIf { m.fromBot && SpeechExtra.BOT in extras },
    )
    // As the list shows it: after the nick, and not when it only repeats the nick.
    val displayName = m.from?.withoutNickPrefix()?.takeIf { SpeechExtra.DISPLAY_NAME in extras }?.let { nick ->
        st.connections[netId]?.displayNames?.get(nick.lowercase())?.takeIf { !it.equals(nick, ignoreCase = true) }
    }
    val after = listOfNotNull(
        displayName?.let { "($it)" },
        m.relayedBy?.let { appContext.getString(R.string.chat_relayed_via, it) },
        m.channelContext?.let { "[$it]" },
    )
    val reacted = if (reactions && SpeechExtra.REACTIONS in extras) {
        reactionsInWords(appContext.resources, m.reactions, st.connections[netId]?.myNick)
    } else null
    return saidAround(before, line, after) + (reacted?.let { ". $it" } ?: "")
}

/** What the review keys read for [m]: its words with what's said around it, as the list says it. */
fun IrcViewModel.reviewSpeech(m: UiMessage, key: String = _state.value.selectedBuffer): String =
    withSpeechExtras(splitKey(key).first, m, spokenMessage(m))

/**
 * Says [text] now through the chosen speech engine, as for reviewing messages. [interrupt], for
 * what you asked to hear, has the text-to-speech engine say it in place of what it was reading.
 * [away]: with Heidrun left, by Read aloud when Heidrun isn't open, in Heidrun's voice.
 * [repeat]: by /again, which doesn't count as the last thing said itself.
 */
fun IrcViewModel.speakNow(text: String, interrupt: Boolean = false, away: Boolean = false, repeat: Boolean = false) =
    announceForScreenReader(text, interrupt = interrupt, away = away, repeat = repeat)

/**
 * True the first time [key] is offered in a few seconds. A connection alert is copied into
 * every buffer of its network at once, so this keeps it to one reading.
 */
private fun IrcViewModel.firstConnAlert(key: String): Boolean {
    val now = monotonicMs()
    val prev = lastSpokenConnAlert.getAndSet(key to now)
    return prev == null || prev.first != key || now - prev.second > 5_000
}

/**
 * Has the screen reader say [text], as an accessibility announcement. Announcements are read in
 * order, where a live region drops the updates still waiting to be read when a newer one comes,
 * which in a busy channel loses lines. Does nothing while no accessibility service is on.
 */
@Suppress("DEPRECATION") // TYPE_ANNOUNCEMENT and obtain(): deprecated, still read by TalkBack.
private fun IrcViewModel.announceForScreenReader(text: String, key: String? = null, interrupt: Boolean = false, away: Boolean = false, repeat: Boolean = false) {
    if (text.isBlank()) return
    // Text-to-speech, unless its engine can't be used right now: then the screen reader. With
    // Heidrun left, as Read aloud when Heidrun isn't open has it ([away]), whichever is chosen.
    val ss = _state.value.settings
    noteReading(text, ss)
    ttsSpeaker.choices = ss.speech
    // The engine starts afresh when you change buffer, dropping the old one's backlog. That's
    // the buffer on screen, whatever is said: a line read from another buffer waits its turn,
    // and doesn't cut off the one being read.
    val reading = _state.value.selectedBuffer.takeIf { it.isNotBlank() } ?: key
    val again = if (repeat) ", again" else ""
    if (away || ss.speechEngine == SpeechEngine.TEXT_TO_SPEECH) {
        // Said once the voice starts on it: a line can wait its turn, then be skipped.
        val note = IrcViewModel.SpeechNote(System.currentTimeMillis(), (if (away) "voice, Heidrun not open" else "voice") + again, text)
        if (ttsSpeaker.speak(text, reading, interrupt, away = away, onStart = { if (!repeat) noteSaid(note) })) {
            keepSpeechNote(note)
            return
        }
    }
    val manager = appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return
    if (!manager.isEnabled) { noteSpeech("not read, no screen reader on", text); return }
    noteSpeech("screen reader$again", text, said = !repeat)
    val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_ANNOUNCEMENT)
    event.text.add(text)
    event.className = IrcViewModel::class.java.name
    event.packageName = appContext.packageName
    runCatching { manager.sendAccessibilityEvent(event) }
}

/**
 * The kinds of line kept as events, which Delete events sooner deletes before what people said:
 * people coming and going, nick and mode changes, the topic shown on joining, and CTCPs.
 */
internal val HISTORY_EVENT_KINDS = setOf("join", "ownjoin", "part", "quit", "nick", "mode", "topicjoin", "topicauto", "ctcp")

/** How many lines are kept between applying the history's limits while Heidrun runs. */
private const val TIDY_EVERY_LINES = 2000

/**
 * Gives [sent], a line of ours kept in [bufferKey]'s history, the id and server's time its echo
 * came back with. On the same lane as keeping it, so after that.
 */
internal fun IrcViewModel.keepEcho(bufferKey: String, sent: UiMessage, msgId: String?, serverMs: Long?) {
    if (!keepsHistory(bufferKey)) return
    val (netId, bufferName) = splitKey(bufferKey)
    viewModelScope.launch(historyLane) {
        runCatching { history.echoed(netId, bufferName, sent, msgId, serverMs) }
            .onFailure { android.util.Log.w("IrcViewModel", "Couldn't note an echo in history", it) }
    }
}

/** Keeps [msg] in [bufferKey]'s history, on its lane, so the line reaches the screen first. */
internal fun IrcViewModel.keepInHistory(bufferKey: String, msg: UiMessage, own: Boolean, event: Boolean = false, fresh: Boolean = false) {
    val (netId, bufferName) = splitKey(bufferKey)
    val skew = if (own) HistoryStore.OWN_SKEW_MS else HistoryStore.SKEW_MS
    viewModelScope.launch(historyLane) {
        runCatching {
            // The limits again every so many lines, as history grows while Heidrun runs.
            if (history.add(netId, bufferName, msg, skew, event, fresh) && ++keptSinceTidy >= TIDY_EVERY_LINES) {
                keptSinceTidy = 0
                val s = _state.value.settings
                history.tidy(s.historyPolicy)
            }
        }
            .onFailure { android.util.Log.w("IrcViewModel", "Couldn't keep a line in history", it) }
    }
}

/**
 * The name [netId]'s lines are logged under, asked as each is written, on the log's own lane:
 * [name], its network's, unless it's being renamed, when they go where its logs are.
 */
internal fun IrcViewModel.logNameOf(netId: String, name: String): String = logNames[netId] ?: name

/**
 * Write one line to [bufferKey]'s log, if logging covers that buffer. The write runs on IO,
 * so the line reaches the screen first and the file a moment later.
 */
internal fun IrcViewModel.writeLogLine(
    bufferKey: String,
    ts: Long,
    from: String?,
    text: String,
    isAction: Boolean,
    scope: kotlinx.coroutines.CoroutineScope = viewModelScope,
    event: Boolean = false,
) {
    val st = _state.value
    val s = st.settings
    val (netId, bufferName) = splitKey(bufferKey)
    if (!logsBuffer(bufferKey)) return
    if (event && !s.logEvents) return
    val netName = st.networks.firstOrNull { it.id == netId }?.name ?: "network"
    val logLine = formatLogLine(ts, from, text, isAction, keepFormatting = s.logFormatting)
    val logFolderUri = s.logFolderUri
    // Old logs go as the days pass, not only when Heidrun starts.
    val today = java.time.LocalDate.now()
    if (today != lastLogSweepDay) {
        lastLogSweepDay = today
        if (s.retentionDays > 0) scope.launch(logLane) { runCatching { logs.purgeOlderThan(s.retentionDays, logFolderUri) } }
    }
    val dayLine = s.logDayChanged && s.logSplit != LogSplit.DAY
    scope.launch(logLane) {
        val logName = logNameOf(netId, netName)
        if (dayLine) logDayChangedLine(bufferKey, logName, bufferName, ts, logFolderUri)
        val err = runCatching {
            logs.append(logName, bufferName, logLine, logFolderUri, ts)
        }.getOrElse { t -> t.message ?: t::class.java.simpleName }
        // A failure is reported in the server buffer. That report is logged in turn only
        // when the server buffer is logged, so a failing folder cannot loop.
        if (err != null && bufferName != "*server*") {
            withContext(Dispatchers.Main.immediate) {
                append(serverKey(netId), from = null, text = "*** " + appContext.getString(R.string.vm_log_write_failed, bufferName, err), isLocal = true, doNotify = false)
            }
        }
    }
}

/** How irssi starts the line that marks a new day in a log. */
internal const val LOG_DAY_CHANGED = "--- Day changed "

/**
 * Before the first line of a new day in [bufferKey]'s log, irssi's "--- Day changed Mon Nov 30
 * 2026". The day last written is read from the log the first time, then remembered. On [logLane].
 */
internal fun IrcViewModel.logDayChangedLine(bufferKey: String, netName: String, bufferName: String, ts: Long, logFolderUri: String?) {
    val day = java.time.Instant.ofEpochMilli(ts).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val last = lastLoggedDay[bufferKey] ?: runCatching {
        logs.readTail(netName, bufferName, 1, logFolderUri).lastOrNull()?.let { logLineTimeMs(it) }
            ?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
    }.getOrNull()
    // Only forward: a replay from an earlier day doesn't set it back, to be marked again after.
    if (last == null || day.isAfter(last)) lastLoggedDay[bufferKey] = day
    if (last != null && day.isAfter(last)) {
        // In English, as irssi writes it.
        val text = LOG_DAY_CHANGED + day.format(java.time.format.DateTimeFormatter.ofPattern("EEE MMM dd yyyy", java.util.Locale.US))
        runCatching { logs.append(netName, bufferName, text, logFolderUri, ts) }
    }
}

/**
 * Hold our own locally echoed line until the server echoes it, so the log records the
 * server's timestamp and text: those are what a later CHATHISTORY replay carries, and a
 * copy logged at the device's send time can be too far off to be recognised. Returns
 * false, and nothing is held, when no answer is coming for this line.
 */
internal fun IrcViewModel.holdOwnLogLine(
    bufferKey: String,
    from: String?,
    text: String,
    isAction: Boolean,
    localTs: Long,
    encryption: fail.terrible.dev.heidrun.crypto.E2eScheme?,
): Boolean {
    val dq = pendingOwnEchoes[splitKey(bufferKey).first] ?: return false
    synchronized(dq) {
        val sent = dq.firstOrNull {
            it.heldLog == null && it.bufferKey == bufferKey && it.isAction == isAction && it.text == text
        } ?: return false
        sent.heldLog = HeldOwnLine(bufferKey, from, text, isAction, localTs)
    }
    return true
}

/** Log every held line as it stands, for teardown. */
internal fun IrcViewModel.flushHeldOwnLines() {
    for (netId in pendingOwnEchoes.keys.toList()) flushOwnSends(netId, scope = appScope)
}
