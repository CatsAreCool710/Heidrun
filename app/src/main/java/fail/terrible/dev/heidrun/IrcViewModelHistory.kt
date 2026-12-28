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
import fail.terrible.dev.heidrun.IrcViewModel.Companion.MAX_PENDING_REACTIONS
import fail.terrible.dev.heidrun.IrcViewModel.PendingReaction
import fail.terrible.dev.heidrun.IrcViewModel.ReactionResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import kotlin.math.roundToLong
import android.os.Build
import kotlinx.coroutines.job

/**
 * Loads [key]'s older lines, as the button at the top does, and says when they're in or that
 * there are none: from More actions or /scrollback older, away from the button and its own words.
 */
fun IrcViewModel.loadOlderAndSay(key: String) {
    if (!canLoadOlder(key)) return feedback(appContext.getString(R.string.chat_history_none_older), Feedback.RESULT)
    sayOlderLoaded.add(key)
    feedback(appContext.getString(R.string.chat_history_loading), Feedback.PROGRESS)
    loadOlderHistory(key)
}

/** Set [key]'s history flags in one update. */
internal fun IrcViewModel.setHistoryFlags(key: String, loading: Boolean, exhausted: Boolean) {
    _state.update { st ->
        val buf = st.buffers[key] ?: return@update st
        if (buf.historyLoading == loading && buf.historyExhausted == exhausted) return@update st
        st.copy(
            buffers = st.buffers + (key to buf.copy(
                historyLoading = loading,
                historyExhausted = exhausted,
            ))
        )
    }
    // Asked for away from the button: what came of it is said.
    if (!loading && sayOlderLoaded.remove(key)) {
        feedback(appContext.getString(if (exhausted) R.string.chat_history_none_older else R.string.chat_history_loaded), Feedback.RESULT)
    }
}

/**
 * Merge a completed backfill into its buffer. Ordering and deduplication are the log's
 * job. A page that deduplicates away is not exhaustion: the anchor pointed into a range
 * the disk logs already covered, and the next request anchors above it.
 */
internal fun IrcViewModel.onBackfillFinished(result: BackfillResult) {
    val key = result.bufferKey
    _state.update { st ->
        val buf = st.buffers[key] ?: return@update st
        val baseCap = st.settings.maxScrollbackLines.coerceIn(100, 5000)
        // Recognised on arrival: identity recorded, not shown.
        // Remember where this page started so the next request pages on from it, whether
        // or not any of it was new to the buffer. Only for a request that was walking
        // backwards: fetching a specific stretch says nothing about where paging is.
        if (result.kind == BackfillKind.OLDER) {
            (result.messages + result.suppressed)
                .filterNot { it.id in result.contextIds }
                .minByOrNull { it.timeMs }
                ?.let { historyAnchors[key] = it }
        }

        val base = buf.log.remembering(result.suppressed)
        val merged = base.merge(
            incoming = result.messages,
            baseCap = baseCap,
            maxExtra = ChatHistoryController.MAX_BACKFILL_EXTRA,
            growCapacity = true,
            isOwn = ownLinePredicate(splitKey(key).first),
        )
        // Nothing more to gain once the buffer has grown as far as it may.
        val capped = merged.log.extraCapacity >= ChatHistoryController.MAX_BACKFILL_EXTRA
        st.copy(
            buffers = st.buffers + (key to buf.copy(
                log = merged.log,
                historyLoading = false,
                historyExhausted =
                    if (result.kind == BackfillKind.OLDER) result.exhausted || capped
                    else buf.historyExhausted,
            ))
        )
    }
    flushTrailingDivider(key)
    settlePendingReactions(key)
}

/** Record [r] on the message it names in [bufKey], if that message is loaded. */
internal fun IrcViewModel.applyReaction(bufKey: String, r: PendingReaction): ReactionResult {
    val parentId = r.parentId ?: return ReactionResult.MISSING
    var result = ReactionResult.MISSING
    _state.update { st ->
        result = ReactionResult.MISSING
        val buf = st.buffers[bufKey] ?: return@update st
        val idx = buf.messages.indexOfLast { it.msgId == parentId }
        if (idx < 0) return@update st
        val target = buf.messages[idx]
        val who = target.reactions[r.reaction].orEmpty()
        val nextWho = if (r.adding) who + r.fromNick else who - r.fromNick
        val nextReactions =
            if (nextWho.isEmpty()) target.reactions - r.reaction
            else target.reactions + (r.reaction to nextWho)
        if (nextReactions == target.reactions) {
            result = ReactionResult.UNCHANGED
            return@update st
        }
        result = ReactionResult.ATTACHED
        st.copy(buffers = st.buffers + (bufKey to buf.copy(
            log = buf.log.replaceAt(idx, target.copy(reactions = nextReactions))
        )))
    }
    // The kept copy follows, so it has them after a restart too.
    if (result == ReactionResult.ATTACHED && keepsHistory(bufKey)) {
        val now = _state.value.buffers[bufKey]?.messages?.lastOrNull { it.msgId == parentId }?.reactions.orEmpty()
        val (netId, name) = splitKey(bufKey)
        launchLogged("saving reactions", historyLane) { history.setReactions(netId, name, parentId, now) }
    }
    return result
}

/**
 * Hold [r] until its message is fetched, starting the fetch when none is running.
 * Returns false when the message cannot be fetched here.
 */
internal fun IrcViewModel.queueReaction(bufKey: String, r: PendingReaction): Boolean {
    if (r.parentId == null) return false
    if (!supportsChatHistory(bufKey)) return false
    val queue = pendingReactions.getOrPut(bufKey) { ArrayDeque() }
    if (queue.size >= MAX_PENDING_REACTIONS) return false
    queue.addLast(r)
    // A replayed reaction's message may still be on its way in the same replay, so its
    // fetch waits for the replay to end.
    if (!r.isHistory) kickReactionFetch(bufKey)
    return true
}

/**
 * Attach whatever [bufKey]'s pending reactions can now reach, and fetch for the first
 * that is still missing. Waits while the buffer's saved log or held replay is pending,
 * or while a fetch is already running.
 */
internal fun IrcViewModel.kickReactionFetch(bufKey: String) {
    val queue = pendingReactions[bufKey] ?: return
    if (reactionFetchFor.containsKey(bufKey)) return
    if (scrollbackLoads.containsKey(bufKey) || !deferredReplays[bufKey].isNullOrEmpty()) return
    queue.removeAll { applyReaction(bufKey, it) != ReactionResult.MISSING }
    val next = queue.firstOrNull()?.parentId
    if (next == null) {
        pendingReactions.remove(bufKey)
        return
    }
    reactionFetchFor[bufKey] = next
    if (loadMessageContext(bufKey, next, ChatHistoryController.REACTION_CONTEXT_SIZE)) return
    reactionFetchFor.remove(bufKey)
    // Another fetch is running and will kick this one when it ends. With none running,
    // nothing can be fetched, so the reactions are reported as they are.
    val busy = chatHistory.isBackfilling(bufKey) || _state.value.buffers[bufKey]?.historyLoading == true
    if (!busy) failPendingReactions(bufKey)
}

/** Report every reaction waiting on [bufKey] in words. */
internal fun IrcViewModel.failPendingReactions(bufKey: String) {
    val queue = pendingReactions.remove(bufKey) ?: return
    reactionFetchFor.remove(bufKey)
    for (r in queue) reactionFallbackLine(bufKey, r)
}

/**
 * After any fetch into [bufKey]: attach what can be attached, report the reactions whose
 * message the finished fetch was for and did not bring, and fetch for the next one.
 */
internal fun IrcViewModel.settlePendingReactions(bufKey: String) {
    val queue = pendingReactions[bufKey] ?: return
    val fetched = reactionFetchFor.remove(bufKey)
    val left = ArrayDeque<PendingReaction>()
    for (r in queue) {
        when {
            applyReaction(bufKey, r) != ReactionResult.MISSING -> Unit
            fetched != null && r.parentId == fetched -> reactionFallbackLine(bufKey, r)
            else -> left.addLast(r)
        }
    }
    if (left.isEmpty()) {
        pendingReactions.remove(bufKey)
        return
    }
    pendingReactions[bufKey] = left
    kickReactionFetch(bufKey)
}

/** Say [r] in words, for a message that is not available. */
internal fun IrcViewModel.reactionFallbackLine(bufKey: String, r: PendingReaction) {
    // A removal from a message nobody can see tells the reader nothing.
    if (!r.adding) return
    val line = appContext.getString(R.string.reaction_added, r.fromNick, r.reaction)
    append(bufKey, from = null,
        text = "* $line",
        timeMs = r.timeMs, doNotify = false, isLocal = true,
        isHistory = r.isHistory)
}

/** Drop reactions waiting on [bufKey]. */
internal fun IrcViewModel.dropPendingReactions(bufKey: String) {
    pendingReactions.remove(bufKey)
    reactionFetchFor.remove(bufKey)
}

/** Draw the history divider as the last line of a catch-up replay. */
internal fun IrcViewModel.flushTrailingDivider(bufferKey: String) {
    val pending = chatHistory.claimTrailingDivider(bufferKey) ?: return
    _state.update { st ->
        val buf = st.buffers[bufferKey] ?: return@update st
        if (buf.messages.isEmpty()) return@update st
        // After the last replayed line: a catch-up reply arrives once the join, topic
        // and member list are already printed.
        val lastReplay = buf.messages.indexOfLast { it.fromHistory }
        if (lastReplay < 0) return@update st
        st.copy(
            buffers = st.buffers + (bufferKey to buf.copy(
                log = buf.log.insertDividerAt(lastReplay + 1, historyDivider(pending))
            ))
        )
    }
}

/** Build the "chat history" separator line for a boundary at [newestReplayMs]. */
internal fun IrcViewModel.historyDivider(newestReplayMs: Long): UiMessage {
    val newestStr = runCatching {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(newestReplayMs))
    }.getOrElse { java.util.Date(newestReplayMs).toString() }
    return UiMessage(
        id = nextUiMsgId.getAndIncrement(),
        timeMs = newestReplayMs + 1L,
        from = null,
        text = appContext.getString(R.string.vm_history_divider, newestStr),
    )
}

/**
 * Request what [key] missed while disconnected (CHATHISTORY AFTER), anchored on [after] when
 * continuing, otherwise on the newest message held from before this join or connection. Its
 * messages go at the bottom like live traffic. Registered with the controller so its batch
 * can't close a backfill.
 */
internal fun IrcViewModel.requestHistoryCatchup(
    netId: String,
    key: String,
    target: String,
    round: Int = 0,
    claimSlot: Boolean = true,
    after: UiMessage? = null,
    limit: Int = ChatHistoryController.PAGE_SIZE,
    maxSlots: Int = ChatHistoryController.MAX_CATCHUP_TARGETS,
    byTime: Boolean = false,
) {
    val rt = runtimes[netId] ?: return
    if (!rt.client.supportsChatHistory()) return
    if (claimSlot && !chatHistory.claimCatchup(netId, key, maxSlots)) return

    val buf = _state.value.buffers[key]
    // A server that takes no timestamp selector can only be anchored on a message it
    // sent, since only those carry a msgid.
    val needsMsgId = !rt.client.acceptsHistoryTimestamps()
    val usable = { m: UiMessage -> m.from != null && (!needsMsgId || m.msgId != null) }
    val heldBefore = joinStartId[key] ?: historySessionStartId[netId] ?: Long.MAX_VALUE

    val held = after?.takeIf(usable)
        ?: buf?.messages
            ?.filter { usable(it) && (it.fromLog || it.id < heldBefore) }
            ?.maxByOrNull { it.timeMs }
    // A line sent here is shown at the phone's time; its echo says when the server had it.
    val heldMs = held?.let { it.echoedMs ?: it.timeMs }
    // After leaving a channel, what was missed starts when we left, which is later than
    // the last message held when the channel was quiet.
    val leftAt = if (after == null && !needsMsgId) leftChannelAtMs.remove(key) else null
    // Nor before what it had caught up to last time, by the newest line the server sent live
    // once it had, of any kind, shown or not: joins, nick changes and the like are replayed
    // too. Not for a buffer holding nothing, which starts from the newest page instead.
    val caughtUp = rt.client.config.caughtUpTo[splitKey(key).second.lowercase(java.util.Locale.ROOT)] ?: 0.0
    val liveSeen = (caughtUp * 1000).roundToLong()
        .takeIf { after == null && !needsMsgId && it > 0L && (held != null || leftAt != null) }
    val fromMs = when {
        liveSeen != null && liveSeen > maxOf(heldMs ?: 0L, leftAt ?: 0L) -> liveSeen
        leftAt != null && (heldMs == null || leftAt > heldMs) -> leftAt
        else -> heldMs
    }
    val fromMsgId = if (held != null && fromMs == heldMs && !byTime) held.msgId else null
    // The far end: the oldest message this session saw arrive live, which bounds the
    // gap on both sides. Absent until traffic arrives, which is usually a moment after
    // connecting, and absent for a buffer whose catch-up beat the first message to it.
    val to = sessionFirstLive[key]
        ?.takeIf { usable(it) && fromMs != null && it.timeMs > fromMs }

    catchupAnchorMs[key] = fromMs ?: 0L
    if (held != null && fromMs == heldMs) catchupCursor[key] = held
    // A store may keep whole seconds, as soju's log files do, and AFTER is strict, so lines in the
    // held message's second would be skipped: by time, ask from just before that second, the overlap
    // dropped as copies. Not after a line not shown, as a page of only joins and quits, nor after
    // what it had caught up to: either would only bring those back again.
    // Likewise from the start of the second it had caught up to, when the lines sent live in that
    // second were saved, so they're dropped as they come again, hidden ones too.
    val savedSecond = rt.client.config.lastLiveSecond
    val askFromMs = when {
        held != null && heldMs != null && held.id >= 0 && fromMs == heldMs -> heldMs / 1000 * 1000 - 1
        liveSeen != null && fromMs == liveSeen && savedSecond > 0L && Math.floorDiv(liveSeen, 1000L) == savedSecond -> savedSecond * 1000 - 1
        else -> fromMs
    }
    val overlapsSaved = savedSecond > 0L && askFromMs != null && Math.floorDiv(askFromMs + 1, 1000L) == savedSecond
    val fromTs = askFromMs?.let { runCatching { ChatHistoryController.anchorTimestamp(it) }.getOrNull() }
    val toTs = to?.let { runCatching { ChatHistoryController.anchorTimestamp(it.timeMs) }.getOrNull() }

    viewModelScope.launch {
        val request = runCatching {
            when {
                // Nothing to anchor on, so ask for the most recent page instead.
                fromMs == null -> rt.client.requestChatHistoryLatest(target, limit)
                // Bounded at both ends, which is what the spec recommends for a gap.
                to != null -> rt.client.requestChatHistoryBetween(
                    target = target,
                    fromTimestamp = fromTs,
                    fromMsgId = fromMsgId,
                    toTimestamp = toTs,
                    toMsgId = to.msgId.takeUnless { byTime },
                    limit = limit,
                    overlapsLastSecond = overlapsSaved,
                )
                else -> rt.client.requestChatHistoryAfter(target, fromTs, fromMsgId, limit, overlapsSaved)
            }
        }.getOrNull()
        if (request != null) {
            chatHistory.expectCatchup(key, target, request.label, request.limit, round, request.byMsgId)
        }
    }
}

/**
 * Decide whether a catch-up page closed its gap: a short page, or one marked as the end, did; a
 * full page means more, so request the next. The run is capped, and anything still missing is
 * marked in the buffer.
 */
internal fun IrcViewModel.onCatchupPage(page: CatchupPage) {
    // A closed conversation that nothing new was said in: it stays closed.
    if (page.lines == 0 && page.bufferKey !in _state.value.buffers) return
    // A LATEST page had no gap to fill: older messages are reached by scrolling up.
    val anchored = (catchupAnchorMs[page.bufferKey] ?: 0L) > 0L
    // Nothing after a msgid can mean the server no longer has it, as Ergo and UnrealIRCd answer
    // for one they've dropped, so ask again by its time before taking it as caught up.
    val (netId, _) = splitKey(page.bufferKey)
    if (page.lines == 0 && page.byMsgId && anchored && runtimes[netId]?.client?.acceptsHistoryTimestamps() == true) {
        requestHistoryCatchup(
            netId, page.bufferKey, page.target, page.round,
            claimSlot = false, after = catchupCursor[page.bufferKey], limit = page.requested, byTime = true,
        )
        return
    }
    if (page.complete || page.lines < page.requested || !anchored) {
        clearHistoryGap(page.bufferKey)
        markCaughtUp(page.bufferKey)
        return
    }
    // A full page that ended where the last one started means the requests are going in
    // circles, which a server that answers BETWEEN from the far end does.
    // After the newest line of any kind: a page of only joins and quits, as after a netsplit,
    // ends after them, not on the last message before them.
    val next = page.newest?.takeIf { m -> page.newestLineMs == null || m.timeMs >= page.newestLineMs }
        ?: page.newestLineMs?.let { UiMessage(id = -1, timeMs = it, from = "", text = "", msgId = page.newestLineMsgId) }
    val advanced = next != null && next.timeMs > (catchupAnchorMs[page.bufferKey] ?: 0L)
    if (next != null && advanced) catchupCursor[page.bufferKey] = next
    if (!advanced || page.round + 1 >= ChatHistoryController.MAX_CATCHUP_ROUNDS) {
        markHistoryGap(page.bufferKey)
        return
    }
    requestHistoryCatchup(
        netId, page.bufferKey, page.target, page.round + 1,
        claimSlot = false, after = next, limit = page.requested,
    )
}

/**
 * [key] has caught up: everything up to the live conversation has arrived. From now on each line
 * its network sends live says how far, saved for catching up from next time. Until then, as
 * while a catch-up runs, stops at a gap, or wasn't made, the time saved before is kept, so
 * nothing in between is skipped if Heidrun is closed meanwhile.
 */
internal fun IrcViewModel.markCaughtUp(key: String) {
    caughtUpBuffers.add(key)
    val (netId, name) = splitKey(key)
    liveServerMs[netId]?.let { zncLastSeen.noteCaughtUp(netId, name, it) }
}

/**
 * ZNC has played [netId]'s buffers: every conversation, and every channel we're in, has caught
 * up, to the newest line played or seen live, as all of the playback is in. A channel kept while
 * detached is played on its own when it's joined again.
 */
internal fun IrcViewModel.markZncPlayed(netId: String) {
    val st = _state.value
    val upTo = maxOf(liveServerMs[netId] ?: 0L, playedServerMs[netId] ?: 0L)
    for (k in st.buffers.keys) {
        if (!k.startsWith("$netId::")) continue
        if (isChannelOnNet(netId, splitKey(k).second) && k !in st.nicklists) continue
        markCaughtUp(k)
        if (upTo > 0L) zncLastSeen.noteCaughtUp(netId, splitKey(k).second, upTo)
    }
}

/** [netId]'s server sent a line live at [timeMs]: each of its caught-up buffers has caught up to it. */
internal fun IrcViewModel.noteLiveLine(netId: String, timeMs: Long) {
    liveServerMs.merge(netId, timeMs, ::maxOf)
    val prefix = "$netId::"
    for (k in caughtUpBuffers) if (k.startsWith(prefix)) zncLastSeen.noteCaughtUp(netId, k.removePrefix(prefix), timeMs)
}

/** Fetch [channel]'s history once its saved log has been read, so the anchor is known. */
internal fun IrcViewModel.requestJoinCatchup(netId: String, key: String, channel: String, limit: Int) {
    if (scrollbackLoads.containsKey(key)) {
        pendingJoinCatchups[key] = limit
        return
    }
    requestHistoryCatchup(netId, key, channel, limit = limit, maxSlots = Int.MAX_VALUE)
}

/** Send the join catch-up [key] was waiting to send, if any. */
internal fun IrcViewModel.runPendingJoinCatchup(key: String) {
    val limit = pendingJoinCatchups.remove(key) ?: return
    val (netId, channel) = splitKey(key)
    requestHistoryCatchup(netId, key, channel, limit = limit, maxSlots = Int.MAX_VALUE)
}

/** Say in the buffer that messages between what it holds and the live conversation are missing. */
internal fun IrcViewModel.markHistoryGap(key: String) {
    _state.update { st ->
        val buf = st.buffers[key] ?: return@update st
        if (buf.historyGapOpen) return@update st
        // The gap follows the last message the catch-up reached.
        val cursor = catchupCursor[key]
        val cursorAt = cursor?.let { c ->
            buf.messages.indexOfLast { it.id == c.id || (c.msgId != null && it.msgId == c.msgId) }
                // A page's newest line that isn't shown, such as a join, is placed by its time.
                .takeIf { it >= 0 || c.id >= 0 } ?: buf.messages.indexOfLast { it.timeMs <= c.timeMs }
        } ?: -1
        val at = if (cursorAt >= 0) cursorAt + 1 else buf.messages.size
        val marker = UiMessage(
            id = nextUiMsgId.getAndIncrement(),
            timeMs = buf.messages.getOrNull(at - 1)?.timeMs ?: System.currentTimeMillis(),
            from = null,
            text = appContext.getString(R.string.vm_history_gap),
        )
        gapMarkers[key] = marker.id
        st.copy(
            buffers = st.buffers + (key to buf.copy(
                log = buf.log.insertDividerAt(at, marker),
                historyGapOpen = true,
            ))
        )
    }
}

/** Take the gap marker back out, for a catch-up that reached the live conversation. */
internal fun IrcViewModel.clearHistoryGap(key: String) {
    val markerId = gapMarkers.remove(key)
    _state.update { st ->
        val buf = st.buffers[key] ?: return@update st
        if (!buf.historyGapOpen) return@update st
        val log = if (markerId == null) buf.log
        else buf.log.retaining(buf.messages.map { it.id }.filterNot { it == markerId }.toSet())
        st.copy(buffers = st.buffers + (key to buf.copy(log = log, historyGapOpen = false)))
    }
}

/**
 * Pick up a catch-up that stopped with messages still missing. Called when the buffer is
 * opened, so the gap fills as the user reaches the conversations they care about rather
 * than all at once on connect.
 */
internal fun IrcViewModel.resumeHistoryGap(key: String) {
    val buf = _state.value.buffers[key] ?: return
    if (!buf.historyGapOpen) return
    val (netId, bufferName) = splitKey(key)
    if (isPseudoBuffer(bufferName) || isDccChatBufferName(bufferName)) return
    requestHistoryCatchup(netId, key, bufferName, round = 0, claimSlot = false, after = catchupCursor[key])
}

/**
 * Drop this network's history bookkeeping on registration. "Exhausted" described the
 * previous connection, so buffers get another chance rather than hiding the control.
 */
internal fun IrcViewModel.clearHistoryStateFor(netId: String) {
    // Fetches in flight die with the connection, so what they were for is reported now.
    pendingReactions.keys.filter { it.startsWith("$netId::") }.forEach { failPendingReactions(it) }
    chatHistory.forgetNetwork(netId)
    historySessionStartId[netId] = nextUiMsgId.get()
    val prefix = "$netId::"
    historyAnchors.keys.filter { it.startsWith(prefix) }.toList().forEach { historyAnchors.remove(it) }
    sessionFirstLive.keys.filter { it.startsWith(prefix) }.toList().forEach { sessionFirstLive.remove(it) }
    catchupAnchorMs.keys.filter { it.startsWith(prefix) }.toList().forEach { catchupAnchorMs.remove(it) }
    catchupCursor.keys.filter { it.startsWith(prefix) }.toList().forEach { catchupCursor.remove(it) }
    pendingJoinCatchups.keys.filter { it.startsWith(prefix) }.toList().forEach { pendingJoinCatchups.remove(it) }
    _state.update { st ->
        var changed = false
        var bufs = st.buffers
        for ((k, b) in st.buffers) {
            if (!k.startsWith(prefix)) continue
            if (!b.historyLoading && !b.historyExhausted) continue
            bufs = bufs + (k to b.copy(historyLoading = false, historyExhausted = false))
            changed = true
        }
        if (changed) st.copy(buffers = bufs) else st
    }
}

/**
 * Fetch the page of messages immediately older than the top of [key]'s scrollback.
 *
 * Called when the user reaches the top of the chat view. With no message to anchor on,
 * the server is asked for its most recent page instead, so a channel that is quiet and
 * has no local logs can still be filled.
 */
fun IrcViewModel.loadOlderHistory(key: String) {
    val st = _state.value
    val buf = st.buffers[key] ?: return
    if (buf.historyLoading || buf.historyExhausted) return
    if (chatHistory.isBackfilling(key)) return

    val (netId, bufferName) = splitKey(key)
    if (isPseudoBuffer(bufferName) || isDccChatBufferName(bufferName)) return
    // Kept history first: it's there at once, even with no connection. The server is asked
    // once nothing older is kept.
    if (keepsHistory(key) && key !in keptHistoryDone) return loadOlderKept(key)
    val rt = runtimes[netId] ?: return
    if (!rt.client.supportsChatHistory()) return

    // Anchor on the oldest message of the previous page where there was one, otherwise
    // on the oldest the buffer holds. System lines are generated locally, so their
    // timestamps and absent msgids mean nothing to the server.
    //
    // A server that takes no timestamp selector can only be anchored on a message it
    // sent, so lines read back from the log files are no use. With none to anchor on the
    // request below falls through to LATEST, whose reply carries msgids to page from.
    val needsMsgId = !rt.client.acceptsHistoryTimestamps()
    val usable = { m: UiMessage -> m.from != null && (!needsMsgId || m.msgId != null) }
    // The last page's oldest line is the server's own, with its time and id, whatever kind of
    // line it is: a page of nothing but joins and quits is paged on from too, or it would be
    // asked for again and again.
    val oldest = historyAnchors[key]?.takeIf { !needsMsgId || it.msgId != null } ?: buf.messages.firstOrNull(usable)
    val anchorTs = oldest?.let {
        runCatching { ChatHistoryController.anchorTimestamp(it.timeMs) }.getOrNull()
    }

    // Before sending: the send suspends and a reply can arrive before it resumes.
    if (!chatHistory.begin(key, BackfillKind.OLDER)) return
    setHistoryFlags(key, loading = true, exhausted = false)

    viewModelScope.launch {
        val request = runCatching {
            if (oldest == null) {
                rt.client.requestChatHistoryLatest(bufferName, ChatHistoryController.PAGE_SIZE)
            } else {
                rt.client.requestChatHistoryBefore(
                    target = bufferName,
                    beforeTimestamp = anchorTs,
                    beforeMsgId = oldest.msgId,
                    limit = ChatHistoryController.PAGE_SIZE,
                )
            }
        }.getOrNull()

        if (request == null) {
            // Nothing went out, so nothing comes back. Abandoned, not exhausted.
            chatHistory.finish(key, BackfillOutcome.ABANDONED)
            return@launch
        }
        chatHistory.attach(key, request.label, request.limit)
    }
}

/**
 * Fetch the messages either side of [msgId], or of the moment [timeMs], in [key]. The server
 * gets whichever of the two its selectors take.
 *
 * For a reply whose parent is older than the loaded window: the quote has nothing to
 * point at, so the surrounding stretch is fetched and merged into place. Registered as a
 * request in its own right so it does not disturb where paging had reached.
 */
fun IrcViewModel.loadMessageContext(
    key: String,
    msgId: String?,
    limit: Int = ChatHistoryController.PAGE_SIZE,
    timeMs: Long? = null,
): Boolean {
    if (msgId == null && timeMs == null) return false
    val st = _state.value
    val buf = st.buffers[key] ?: return false
    if (buf.historyLoading || chatHistory.isBackfilling(key)) return false

    val (netId, bufferName) = splitKey(key)
    if (isPseudoBuffer(bufferName) || isDccChatBufferName(bufferName)) return false
    val rt = runtimes[netId] ?: return false
    if (!rt.client.supportsChatHistory()) return false

    if (!chatHistory.begin(key, BackfillKind.CONTEXT)) return false
    setHistoryFlags(key, loading = true, exhausted = buf.historyExhausted)

    viewModelScope.launch {
        val request = runCatching {
            rt.client.requestChatHistoryAround(
                bufferName,
                timestamp = timeMs?.let { ChatHistoryController.anchorTimestamp(it) },
                msgId = msgId,
                limit = limit,
            )
        }.getOrNull()
        if (request == null) {
            chatHistory.finish(key, BackfillOutcome.ABANDONED)
            return@launch
        }
        chatHistory.attach(key, request.label, request.limit)
    }
    return true
}

/**
 * The page of kept history just older than the top of [key], put above it. With none older
 * kept, the server is asked instead where it keeps history.
 */
private fun IrcViewModel.loadOlderKept(key: String) {
    val (netId, bufferName) = splitKey(key)
    val loaded = _state.value.buffers[key]?.messages.orEmpty()
    val oldest = loaded.firstOrNull { !it.isSessionDivider }?.timeMs
    // The lines loaded at that very moment, which the page takes again and leaves out.
    val sameMoment = if (oldest == null) 0 else loaded.count { it.timeMs == oldest }
    setHistoryFlags(key, loading = true, exhausted = false)
    viewModelScope.launch {
        // Up to and including the oldest line's moment, so lines sharing it aren't skipped; those
        // already loaded are recognised and left out.
        val page = runCatching {
            withContext(historyLane) {
                history.lines(netId, bufferName, ChatHistoryController.PAGE_SIZE + sameMoment, { nextUiMsgId.getAndIncrement() }, beforeMs = oldest?.plus(1),
                    messagesOnly = _state.value.settings.historyMessagesOnly)
            }
        }.getOrNull()
        // A failed read, or the buffer gone meanwhile, says nothing about what's kept.
        if (page == null || _state.value.buffers[key] == null) {
            setHistoryFlags(key, loading = false, exhausted = false)
            return@launch
        }
        var added = 0
        if (page.isNotEmpty()) _state.update { st ->
            val buf = st.buffers[key] ?: return@update st
            val merged = buf.log.insertBlock(page, isOwn = ownLinePredicate(netId))
            added = merged.added
            st.copy(buffers = st.buffers + (key to buf.copy(log = merged.log)))
        }
        if (added == 0) keptHistoryDone.add(key)
        val serverToo = supportsChatHistory(key)
        setHistoryFlags(key, loading = false, exhausted = added == 0 && !serverToo)
        if (added == 0 && serverToo) loadOlderHistory(key)
    }
}

/**
 * Lines of the kept history that match [query], as log search hits: on [netId] only and in
 * [buffer] only when given. Narrowed by its longest word and sender, then matched as a log is.
 */
internal suspend fun IrcViewModel.searchKeptHistory(query: LogSearch.Query, netId: String?, buffer: String?, limit: Int = 300): List<LogSearchHit> {
    val longest = query.terms.maxByOrNull { it.length }.orEmpty()
    val found = runCatching {
        withContext(historyLane) { history.search(longest, limit * 4, { 0L }, netId, buffer, sender = query.fromTyped) }
    }.getOrDefault(emptyList())
    val networks = _state.value.networks
    val hits = found.mapNotNull { f ->
        val line = logLineOf(f.line)
        if (!LogSearch.matches(query, line)) return@mapNotNull null
        f to line
    }.take(limit)
    // A line or two either side, as a log's result has.
    return withContext(historyLane) {
        hits.map { (f, line) ->
            val m = f.line
            val near = runCatching { history.around(f.netId, f.buffer, m.timeMs, SEARCH_CONTEXT, SEARCH_CONTEXT + 1, { 0L }) }.getOrDefault(emptyList())
            val at = near.indexOfFirst { it.timeMs == m.timeMs && it.text == m.text }
            val before = if (at < 0) emptyList() else near.take(at).map { logLineOf(it) }
            val after = if (at < 0) emptyList() else near.drop(at + 1).map { logLineOf(it) }
            // A network since deleted is shown by its id; its lines can be read, not opened.
            val netName = networks.firstOrNull { it.id == f.netId }?.name ?: f.netId
            // The buffer as the logs name it, so the same line from both is seen as one.
            val shownBuffer = LogSearch.bufferForFileName(logs.bufferFileName(f.buffer))
            LogSearchHit(logs.networkDirName(netName), shownBuffer, 0, line, before, after, netId = f.netId, msgId = m.msgId, kept = true)
        }
    }
}

/**
 * Writes the whole kept history to [out] as a zip of text files, one for each conversation, in
 * folders and files named and lines written as the logs are, so either can be read the same way.
 * A network since deleted keeps its id as its folder's name. Two networks of one name, or names
 * that come out the same as files, get a number. What an export gives with nothing changed. On
 * [historyLane].
 */
internal fun IrcViewModel.writeKeptHistoryZip(out: java.io.OutputStream) =
    writeHistoryExport(HistoryExport(history.conversations(), zip = true), out)

/**
 * Puts the kept lines around [timeMs] into [key], as for a mention or search result older than
 * what's loaded, then calls [found] on the main thread with whether any were kept there.
 */
internal fun IrcViewModel.loadKeptAround(key: String, timeMs: Long, found: (Boolean) -> Unit = {}) {
    val (netId, bufferName) = splitKey(key)
    val messagesOnly = _state.value.settings.historyMessagesOnly
    // The oldest line loaded: a moment before it is joined to it, every kept line between
    // loaded too, so there's no gap between what was gone to and the rest.
    val oldestLoaded = _state.value.buffers[key]?.messages?.firstOrNull { !it.isSessionDivider }?.timeMs
    viewModelScope.launch {
        val read = runCatching {
            withContext(historyLane) {
                val next = { nextUiMsgId.getAndIncrement() }
                if (oldestLoaded == null || timeMs >= oldestLoaded) {
                    history.around(netId, bufferName, timeMs, KEPT_CONTEXT_LINES, KEPT_CONTEXT_LINES, next, messagesOnly = messagesOnly) to false
                } else {
                    val before = history.lines(netId, bufferName, KEPT_CONTEXT_LINES, next, beforeMs = timeMs, messagesOnly = messagesOnly)
                    val between = history.lines(netId, bufferName, KEPT_FILL_LINES, next, fromMs = timeMs, beforeMs = oldestLoaded + 1, messagesOnly = messagesOnly)
                    // More than that: what's still missing is marked, not passed over in silence.
                    (before + between) to (between.size >= KEPT_FILL_LINES)
                }
            }
        }.getOrNull()
        val lines = read?.first.orEmpty()
        if (lines.isNotEmpty()) _state.update { st ->
            val buf = st.buffers[key] ?: return@update st
            val merged = buf.log.insertBlock(lines, isOwn = ownLinePredicate(netId))
            val log = if (read?.second == true && merged.added > 0) {
                merged.log.insertDividerAt(merged.at + merged.added, UiMessage(
                    id = nextUiMsgId.getAndIncrement(), timeMs = lines.last().timeMs, from = null,
                    text = appContext.getString(R.string.vm_kept_gap),
                ))
            } else merged.log
            st.copy(buffers = st.buffers + (key to buf.copy(log = log)))
        }
        found(lines.isNotEmpty())
    }
}

/** The most kept lines loaded to join a moment gone to with what's loaded. */
internal const val KEPT_FILL_LINES = 5000

/** How many kept lines are loaded either side of one gone to. */
internal const val KEPT_CONTEXT_LINES = 50

/** Writes [buffer] on [netId]'s kept history to [out] as text, as its log would be. On [historyLane]. */
internal fun IrcViewModel.writeConversationText(netId: String, buffer: String, out: java.io.OutputStream) {
    // Not closed: a zip's entry goes on to the next one.
    val w = out.bufferedWriter()
    history.forEachLine(netId, buffer, { 0L }) { m ->
        w.write(logLineOf(m))
        w.write("\n")
    }
    w.flush()
}

/** [m] as its log writes it. */
internal fun IrcViewModel.logLineOf(m: UiMessage): String = formatLogLine(m.timeMs, m.from, m.text, m.isAction)

/** True when [key] is logged: as its own setting says, or as Keep text logs and what it covers do. */
internal fun IrcViewModel.logsBuffer(key: String): Boolean {
    channelPrefsFor(key).log?.let { return it }
    val s = _state.value.settings
    val (netId, name) = splitKey(key)
    return s.loggingEnabled && when {
        name == "*server*" -> s.logServerBuffer
        isChannelOnNet(netId, name) -> true
        else -> s.logQueries
    }
}

/** Lines of context shown either side of a kept line a search found. */
private const val SEARCH_CONTEXT = 2

/** True when [key]'s history is kept: as its own setting says, or as Keep history does. */
internal fun IrcViewModel.keepsHistory(key: String): Boolean =
    channelPrefsFor(key).history ?: _state.value.settings.keepHistory

/** True when [key] has older lines to offer: kept on the phone, or from a server that keeps them. */
fun IrcViewModel.canLoadOlder(key: String?): Boolean {
    if (key == null) return false
    val bufferName = splitKey(key).second
    if (isPseudoBuffer(bufferName) || isDccChatBufferName(bufferName)) return false
    return (keepsHistory(key) && key !in keptHistoryDone) || supportsChatHistory(key)
}

/**
 * True when [key]'s network negotiated chathistory, so a backfill request would actually
 * be answered. Read by the chat view to decide whether to offer the control at all.
 */
fun IrcViewModel.supportsChatHistory(key: String?): Boolean {
    if (key == null) return false
    val (netId, bufferName) = splitKey(key)
    if (isPseudoBuffer(bufferName) || isDccChatBufferName(bufferName)) return false
    return runtimes[netId]?.client?.supportsChatHistory() == true
}
