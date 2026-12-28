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

import android.os.SystemClock
import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heidrun.IrcViewModel.ChannelEventKind
import fail.terrible.dev.heidrun.IrcViewModel.Companion.AUTO_REJOIN_DELAY_MS
import fail.terrible.dev.heidrun.IrcViewModel.Companion.AUTO_REJOIN_SUPPRESS_MS
import fail.terrible.dev.heidrun.IrcViewModel.Companion.CHANNEL_LIST_FLUSH_INTERVAL_MS
import fail.terrible.dev.heidrun.IrcViewModel.Companion.WHO_ON_JOIN_MAX_MEMBERS
import fail.terrible.dev.heidrun.IrcViewModel.NamesRequest
import fail.terrible.dev.heidrun.data.ChannelListEntry
import fail.terrible.dev.heidrun.data.IgnoreType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Channel membership, topics, modes and the channel list. */
internal fun IrcViewModel.handleChannelEvent(netId: String, ev: IrcEvent) {
    when (ev) {
        is IrcEvent.ChannelModeLine -> {
            val st = _state.value
            val chanKey = resolveBufferKey(netId, ev.channel)
            if (showsEvent(chanKey, ChannelEventKind.MODE)) {
                val suppressUnread = ev.isHistory && !st.settings.ircHistoryCountsAsUnread
                ensureBuffer(chanKey)
                append(chanKey, from = null, speechKind = "mode", text = ev.line, isLocal = suppressUnread, timeMs = ev.timeMs, doNotify = false, isHistory = ev.isHistory)
            }
        }

        is IrcEvent.Names -> {
            // Treat NAMES as a bounded snapshot (353...366). Even if we didn't explicitly request it,
            // servers send NAMES after JOIN and some bouncers can replay it. We accumulate until
            // NamesEnd then replace the channel's userlist.
                val rt = runtimes[netId]
                if (rt == null) {
                    // Network is no longer active; ignore.
                } else {
            val keyFold = namesKeyFold(ev.channel)
                    val existing = rt.namesRequests[keyFold]
                    if (existing != null) {
                        existing.names.addAll(ev.names)
                    } else {
                        val chanKey = resolveBufferKey(netId, ev.channel)
                        ensureBuffer(chanKey)
                        val nr = NamesRequest(replyBufferKey = chanKey, printToBuffer = false)
                        nr.names.addAll(ev.names)
                        rt.namesRequests[keyFold] = nr
                    }
                }
        }

        is IrcEvent.NamesEnd -> {
            val rt = runtimes[netId]
            val keyFold = namesKeyFold(ev.channel)
            val req = rt?.namesRequests?.remove(keyFold)
            rt?.entering?.remove(keyFold)
            if (req != null) {
                val st1 = _state.value
                val meFold = casefoldText(netId, st1.connections[netId]?.myNick ?: st1.myNick)
                val includesMe = req.names.any {
                    casefoldText(netId, parseNickWithPrefixes(netId, it).first) == meFold
                }
                val names = if (includesMe) {
                    val chanKey = resolveBufferKey(netId, ev.channel)
                    ensureBuffer(chanKey)
                    applyNamesSnapshot(netId, chanKey, req.names.toList())
                    rebuildNicklist(netId, chanKey)
                } else {
                    val ps = prefixSymbols(netId)
                    req.names.sortedWith(
                        compareBy<String> { n -> ps.indexOf(n.firstOrNull() ?: ' ').let { if (it < 0) ps.length else it } }
                            .thenBy { casefoldText(netId, parseNickWithPrefixes(netId, it).first) }
                    )
                }
                if (req.printToBuffer) {
                    appendNamesList(req.replyBufferKey, ev.channel, names, req.options)
                }
                // The join's member list is in: fetch hosts, accounts and away state now for a
                // channel of modest size, or when a large one's member list is first shown.
                if (includesMe && rt.whoAfterJoin.remove(keyFold) && rt.client.whoxAvailable()) {
                    if (names.size <= WHO_ON_JOIN_MAX_MEMBERS) {
                        launchLogged { rt.client.refreshChannelWho(ev.channel) }
                    } else {
                        rt.whoDeferred.add(keyFold)
                    }
                }
            }
        }

        is IrcEvent.Joined -> {
            if (!ev.isHistory) scriptEvent(
                "JOIN", netId, ev.channel, ev.nick, isMe = isMyNick(netId, ev.nick),
                fields = mapOf("account" to (ev.account ?: "")),
            )
            val st0 = _state.value
            val suppressUnread = ev.isHistory && !st0.settings.ircHistoryCountsAsUnread
            // Recorded even when joins are hidden: a join is what precedes a replay.
            if (!ev.isHistory) ev.timeMs?.let { newestLiveServerTimeMs.merge(netId, it, ::maxOf) }

            val chanKey = resolveBufferKey(netId, ev.channel)
            ensureBuffer(chanKey)

            val myNickJ = st0.connections[netId]?.myNick ?: st0.myNick
            val isSelfJoin = casefoldText(netId, ev.nick) == casefoldText(netId, myNickJ)
            if (!isSelfJoin && !ev.isHistory) {
                runtimes[netId]?.lastJoin = casefoldText(netId, ev.nick) to android.os.SystemClock.elapsedRealtime()
            }
            if (isSelfJoin && !ev.isHistory) {
                // Catch-up for this join starts from what was held before it.
                joinStartId[chanKey] = nextUiMsgId.get()
                sessionFirstLive.remove(chanKey)
                catchupCursor.remove(chanKey)
                openOnJoin(netId, ev.channel, chanKey)
            }

            // With draft/event-playback, CHATHISTORY replays our own JOIN straight back
            // at us, so "Now talking on #chan" printed once live and again from history.
            // Someone else's join under the smart filter is held rather than shown, unless
            // they spoke here recently.
            // A netjoin folded into one line shows no join of its own.
            val folded = ev.netsplit && st0.settings.foldNetsplits
            // Your own is always shown, as your own nick changes are.
            val joinShown = isSelfJoin || (!folded &&
                showsOthersEvent(netId, chanKey, ChannelEventKind.JOIN, ev.nick, ev.timeMs))
            // Sounds follow what's shown, so hidden or smart-filtered joins stay quiet unless
            // Play sounds for hidden events is on.
            if (!folded && soundsEvent(netId, ChannelEventKind.JOIN, ev.nick, joinShown) && !ev.isHistory && bufferSoundsFor(chanKey))
                playAppSound(if (isSelfJoin) ownSoundOr(AppSound.OWN_JOIN, AppSound.JOIN) else AppSound.JOIN, ev.nick)
            val holdJoin = !folded && !joinShown && !isSelfJoin && showsEvent(chanKey, ChannelEventKind.JOIN) && smartFilterOn(chanKey) &&
                !isIgnoredSender(netId, ev.nick, IgnoreType.EVENTS, ev.userHost)
            if ((joinShown || holdJoin) && !(ev.isHistory && isSelfJoin)) {
                val myNick = myNickJ
                val msg = if (sameNick(netId, ev.nick, myNick)) {
                    "* " + appContext.getString(R.string.vm_ev_now_talking, ev.channel)
                } else {
                    val host = ev.userHost ?: "*!*@*"
                    // extended-join: include account name if logged in
                    val accountSuffix = ev.account?.let { " [" + appContext.getString(R.string.vm_ev_logged_in_as, it) + "]" } ?: ""
                    val line = if (st0.settings.hideHostnames) {
                        appContext.getString(R.string.vm_ev_has_joined_nohost, ev.nick, ev.channel)
                    } else {
                        appContext.getString(R.string.vm_ev_has_joined, ev.nick, host, ev.channel)
                    }
                    "* " + line + accountSuffix
                }
                if (holdJoin) {
                    smartFilter.holdJoin(
                        casefoldText(netId, ev.nick),
                        SmartFilter.HeldEvent(chanKey, colorEvent(msg, 3), ev.timeMs ?: System.currentTimeMillis(), ev.isHistory),
                    )
                } else {
                    append(
                        chanKey,
                        from = null,
                        speechKind = if (isSelfJoin) "ownjoin" else "join",
                        text = colorEvent(msg, 3),  // green
                        presence = Presence.JOIN,
                        isLocal = suppressUnread,
                        timeMs = ev.timeMs,
                        isHistory = ev.isHistory,
                        doNotify = false
                    )
                }
            }


            val myNickNow = st0.connections[netId]?.myNick ?: st0.myNick
            val isMeNow = casefoldText(netId, ev.nick) == casefoldText(netId, myNickNow)

            // Track our own join times for the notice-routing recently-joined-channel
            // fallback. Stamps the per-buffer key when WE join (not when other users
            // join), and only for live joins (history replays don't represent a "we
            // just walked into this channel" moment that bots would greet on).
            if (isMeNow && !ev.isHistory) {
                val now = System.currentTimeMillis()
                recentJoinAtMs[chanKey] = now
                // Cap map size: we only ever read entries within a 5 s window in the
                // notice handler, so there's no point holding older ones around. A
                // user who join-spams 32+ channels back-to-back would otherwise grow
                // this map unbounded.
                if (recentJoinAtMs.size > 32) {
                    val cutoff = now - 5_000L
                    recentJoinAtMs.entries.removeAll { it.value < cutoff }
                }
                // Arm the history divider for this join: if replayed history and then the first
                // live message arrive within the window, the divider is inserted. Later
                // playback or a manual request won't trigger it.
                chatHistory.armDivider(chanKey, ChatHistoryController.DIVIDER_WINDOW_MS)
            }

            if (isMeNow || shouldAffectLiveState(ev.isHistory, ev.timeMs)) {
                // Re-read state after append/ensureBuffer so we don't overwrite newly appended messages.
                val st1 = _state.value

                upsertNickInChannel(netId, chanKey, baseNick = ev.nick)
                val updated = rebuildNicklist(netId, chanKey)

                val myNick = st1.connections[netId]?.myNick ?: st1.myNick
                val isMe = casefoldText(netId, ev.nick) == casefoldText(netId, myNick)

                // On self-join, the server sends the member list (NAMES) unprompted, and IrcCore
                // asks for it under no-implicit-names. Live joins only: a CHATHISTORY replay of
                // our own JOIN is not a new join.
                if (isMe && !ev.isHistory) {
                    val rt = runtimes[netId]
                    rt?.whoAfterJoin?.add(namesKeyFold(ev.channel))
                    // A rejoin under no-implicit-names gets no list from IrcCore, which asks
                    // once per session, so ask here. Not printed to the buffer.
                    val keyFold = namesKeyFold(ev.channel)
                    val noImplicitNames = rt?.client?.let {
                        it.hasCap("soju.im/no-implicit-names") || it.hasCap("draft/no-implicit-names") || it.hasCap("no-implicit-names")
                    } == true
                    if (rt != null && noImplicitNames && !rt.namesRequests.containsKey(keyFold)) {
                        rt.namesRequests[keyFold] = NamesRequest(replyBufferKey = chanKey, printToBuffer = false)
                        launchLogged { rt.client.sendBackground("NAMES ${ev.channel}") }
                    }

                    // Ask for the channel's modes so the title bar can show them
                    rt?.let { r -> launchLogged { r.client.querySilentModes(ev.channel) } }

                    // Track for reconnect rejoin if not already covered by autoJoin.
                    // Skip history/playback - we only care about live self-joins.
                    if (!ev.isHistory && rt != null) {
                        val profile = st1.networks.firstOrNull { it.id == netId }
                        val isAutoJoin = profile?.autoJoin?.any {
                            casefoldText(netId, it.channel.split(",")[0].trim()) == casefoldText(netId, ev.channel)
                        } == true
                        if (!isAutoJoin) rememberManualJoin(netId, rt, ev.channel, ev.key)
                    }
                }
                // As an update, so any other write made meanwhile is kept.
                _state.update { st2 ->
                    syncActiveNetworkSummary(st2.copy(nicklists = st2.nicklists + (chanKey to updated)))
                }
            }
        }


        is IrcEvent.Parted -> {
            if (!ev.isHistory) scriptEvent("PART", netId, ev.channel, ev.nick, ev.reason.orEmpty(), isMyNick(netId, ev.nick))
            val st0 = _state.value
            val suppressUnread = ev.isHistory && !st0.settings.ircHistoryCountsAsUnread

            // If this PART is the result of closing the buffer, don't recreate the buffer on the echo.
            val myNickNow = st0.connections[netId]?.myNick ?: st0.myNick
            val isMe = casefoldText(netId, ev.nick) == casefoldText(netId, myNickNow)
            // Our own earlier departures, replayed: nothing to show or act on.
            if (ev.isHistory && isOwnNickForReplay(netId, ev.nick, myNickNow)) return
            var closeAfter = false
            if (isMe) {
                val leftKey = resolveBufferKey(netId, ev.channel)
                chatHistory.releaseCatchup(leftKey)
                // Out of it, what's said there doesn't arrive, however much else does.
                caughtUpBuffers.remove(leftKey)
                leftChannelAtMs[leftKey] = ev.timeMs ?: System.currentTimeMillis()
                val pendingKey = popPendingCloseForChannel(netId, ev.channel)
                // Closed with its history deleted: what came in before the part went too.
                if (pendingKey != null && deleteOnPartEcho.remove(pendingKey)) {
                    launchLogged("forgetting history", historyLane) { history.forget(netId, splitKey(pendingKey).second) }
                }
                // User explicitly left - remove from reconnect rejoin list.
                runtimes[netId]?.let { forgetManualJoin(netId, it, ev.channel) }
                if (pendingKey != null) {
                    append(
                        serverKey(netId),
                        from = null,
                        text = "*** " + appContext.getString(R.string.vm_left_channel, ev.channel),
                        isLocal = suppressUnread,
                        timeMs = ev.timeMs,
                        isHistory = ev.isHistory,
                        doNotify = false
                    )
                    return
                }
                // Only a part you asked for: not detaching from a bouncer, nor the server parting you.
                val mine = ownParts.remove(leftKey)
                closeAfter = !ev.isHistory && mine && st0.settings.partClosesBuffer
            }

            val chanKey = resolveBufferKey(netId, ev.channel)

            val partShown = if (isMe) showsEvent(chanKey, ChannelEventKind.PART)
                else showsOthersEvent(netId, chanKey, ChannelEventKind.PART, ev.nick, ev.timeMs)
            // One that closes its channel too has the closing's sound, when that's on.
            if (soundsEvent(netId, ChannelEventKind.PART, ev.nick, partShown) && !ev.isHistory && bufferSoundsFor(chanKey) &&
                !(closeAfter && appSoundOn(AppSound.BUFFER_CLOSED)))
                playAppSound(if (isMe) ownSoundOr(AppSound.OWN_PART, AppSound.PART) else AppSound.PART, ev.nick)
            if (!isMe) smartFilter.left(chanKey, casefoldText(netId, ev.nick))
            if (partShown) {
                val msg = if (isMe) {
                    "* " + appContext.getString(R.string.vm_ev_you_left, ev.channel)
                } else {
                    val host = ev.userHost ?: "*!*@*"
                    val line = if (st0.settings.hideHostnames) {
                        appContext.getString(R.string.vm_ev_has_left_nohost, ev.nick, ev.channel)
                    } else {
                        appContext.getString(R.string.vm_ev_has_left, ev.nick, host, ev.channel)
                    }
                    "* " + line + (ev.reason?.takeIf { it.isNotBlank() }?.let { " [$it]" } ?: "")
                }
                append(
                    chanKey,
                    from = null,
                    speechKind = "part",
                    text = colorEvent(msg, 7),  // orange
                    presence = Presence.PART,
                    isLocal = suppressUnread,
                    timeMs = ev.timeMs,
                    isHistory = ev.isHistory,
                    doNotify = false
                )
            }

            // Nicklist removal, for live PARTs only. A replayed PART is from before the
            // member list the server sent on join: someone listed now came back since.
            val affectLivePart = shouldAffectLiveState(ev.isHistory, ev.timeMs)
            if (affectLivePart) {
                removeNickFromChannel(netId, chanKey, ev.nick)
                if (!isMe) forgetAwayIfUnseen(netId, ev.nick)
                // Leaving yourself empties the list, as being kicked does: no one in it is seen
                // from here any more, so their quits and nick changes aren't shown in it.
                if (isMe) {
                    chanNickCase[chanKey] = mutableMapOf()
                    chanNickStatus[chanKey] = mutableMapOf()
                }
                val updated = if (isMe) emptyList() else rebuildNicklist(netId, chanKey)
                // Clear any pending typing indicator for the parted nick,
                // and cancel the expiry coroutine so it doesn't linger for 30 s.
                receivedTypingExpiryJobs.remove("$chanKey/${ev.nick}")?.cancel()
                // As an update, so the away state forgotten above and any change made meanwhile are kept.
                _state.update { st1 ->
                    val bufAfterPart = st1.buffers[chanKey]
                    val newBufs = if (bufAfterPart != null && ev.nick in bufAfterPart.typingNicks)
                        st1.buffers + (chanKey to bufAfterPart.copy(typingNicks = bufAfterPart.typingNicks - ev.nick)) else st1.buffers
                    syncActiveNetworkSummary(st1.copy(nicklists = st1.nicklists + (chanKey to updated), buffers = newBufs))
                }
            }
            if (closeAfter) requestClose(chanKey, parted = true)
        }

        is IrcEvent.Kicked -> {
            if (!ev.isHistory) scriptEvent(
                "KICK", netId, ev.channel, ev.byNick, ev.reason.orEmpty(), isMyNick(netId, ev.victim),
                fields = mapOf("victim" to ev.victim),
            )
            val st0 = _state.value
            val suppressUnread = ev.isHistory && !st0.settings.ircHistoryCountsAsUnread

            val chanKey = resolveBufferKey(netId, ev.channel)
            ensureBuffer(chanKey)

            run {
                val myNick = st0.connections[netId]?.myNick ?: st0.myNick
                val kickedMe = sameNick(netId, ev.victim, myNick)
                if (!kickedMe) smartFilter.left(chanKey, casefoldText(netId, ev.victim))
                if (!kickedMe && !showsEvent(chanKey, ChannelEventKind.KICK)) {
                    // Hidden, so not shown; heard only with Play sounds for hidden events on.
                    if (!ev.isHistory && soundsEvent(netId, ChannelEventKind.KICK, ev.victim, false) && bufferSoundsFor(chanKey)) {
                        val byMe = ev.byNick?.let { sameNick(netId, it, myNick) } == true
                        playAppSound(if (byMe) AppSound.OWN_KICK else AppSound.KICK, ev.victim)
                    }
                    return@run
                }
                // Someone else's kick, and yours, have sounds of their own in the buffer, as
                // parts do; being kicked yourself has its own, wherever you are in the app. Said
                // aloud by the alert, its line isn't read too.
                val alerting = !ev.isHistory && kickedMe
                val said = alerting && alert(
                    AlertEvent.KICKED, netId,
                    title = appContext.getString(R.string.alert_kicked_title, ev.channel),
                    text = ev.reason?.takeIf { it.isNotBlank() }
                        ?.let { appContext.getString(R.string.alert_kicked_by_reason, ev.byNick ?: "?", stripIrcFormatting(it)) }
                        ?: appContext.getString(R.string.alert_kicked_by, ev.byNick ?: "?"),
                    key = ev.channel,
                    detail = listOfNotNull(ev.channel, ev.byNick).joinToString(", "),
                    buffer = ev.channel,
                )
                if (!alerting && !ev.isHistory && bufferSoundsFor(chanKey)) {
                    val byMe = ev.byNick?.let { sameNick(netId, it, myNick) } == true
                    playAppSound(if (byMe) AppSound.OWN_KICK else AppSound.KICK, ev.victim)
                }
                val by = ev.byNick ?: "?"
                val reason = ev.reason?.takeIf { it.isNotBlank() }
                val msg = if (kickedMe) {
                    "* " + appContext.getString(R.string.vm_ev_you_kicked, ev.channel, by) + (reason?.let { " [$it]" } ?: "")
                } else {
                    "* " + appContext.getString(R.string.vm_ev_kicked, ev.victim, by) + (reason?.let { " [$it]" } ?: "")
                }

                append(
                    chanKey,
                    from = null,
                    speechKind = "kick",
                    text = colorEvent(msg, 4),  // red
                    isLocal = suppressUnread,
                    timeMs = ev.timeMs,
                    isHistory = ev.isHistory,
                    doNotify = false,
                    readAloud = !said,
                )
            }

            if (shouldAffectLiveState(ev.isHistory, ev.timeMs)) {
                // Re-read state after append so we don't overwrite the message we just appended.
                val st1 = _state.value

                val myNick = st1.connections[netId]?.myNick ?: st1.myNick
                val victimIsMe = casefoldText(netId, ev.victim) == casefoldText(netId, myNick)
                val kickedKey = if (victimIsMe) {
                    runtimes[netId]?.let { forgetManualJoin(netId, it, ev.channel) }
                        ?: autoJoinKey(netId, ev.channel)
                } else null

                removeNickFromChannel(netId, chanKey, ev.victim)
                if (!victimIsMe) forgetAwayIfUnseen(netId, ev.victim)
                if (victimIsMe) {
                    chatHistory.releaseCatchup(chanKey)
                    caughtUpBuffers.remove(chanKey)
                    leftChannelAtMs[chanKey] = ev.timeMs ?: System.currentTimeMillis()
                    chanNickCase[chanKey] = mutableMapOf()
                    chanNickStatus[chanKey] = mutableMapOf()
                }

                val finalList = if (victimIsMe) emptyList() else rebuildNicklist(netId, chanKey)
                // As an update, so the away state forgotten above and any change made meanwhile are kept.
                _state.update { s -> syncActiveNetworkSummary(s.copy(nicklists = s.nicklists + (chanKey to finalList))) }

                // Auto-rejoin on kick. Off by default. Throttled to one rejoin per channel per
                // AUTO_REJOIN_SUPPRESS_MS so we don't loop against +i/+k/+b modes or against an
                // op who is actively kick-banning. The small AUTO_REJOIN_DELAY_MS makes it feel
                // less adversarial than an instant rejoin.
                if (victimIsMe && st1.settings.rejoinOnKick) {
                    val rejoinKey = "$netId::${ev.channel.lowercase()}"
                    val now = System.currentTimeMillis()
                    // Opportunistic eviction: if the map has grown past a small bound, drop entries
                    // older than 2× the suppress window so it can't grow without limit on a busy
                    // channel-hopping user.
                    if (recentKickRejoins.size > 32) {
                        val cutoff = now - (AUTO_REJOIN_SUPPRESS_MS * 2)
                        recentKickRejoins.entries.removeAll { it.value < cutoff }
                    }
                    val last = recentKickRejoins[rejoinKey] ?: 0L
                    if (now - last > AUTO_REJOIN_SUPPRESS_MS) {
                        recentKickRejoins[rejoinKey] = now
                        viewModelScope.launch {
                            delay(AUTO_REJOIN_DELAY_MS)
                            val join = if (kickedKey.isNullOrBlank()) "JOIN ${ev.channel}" else "JOIN ${ev.channel} $kickedKey"
                            runtimes[netId]?.client?.sendRaw(join)
                        }
                    } else {
                        append(chanKey, from = null,
                            text = "*** " + appContext.getString(R.string.vm_autorejoin_suppressed, (AUTO_REJOIN_SUPPRESS_MS / 1000).toString()),
                            doNotify = false)
                    }
                }
            }
        }

        is IrcEvent.Quit -> {
            if (!ev.isHistory) scriptEvent("QUIT", netId, "", ev.nick, ev.reason.orEmpty(), isMyNick(netId, ev.nick))
            val st0 = _state.value
            val suppressUnread = ev.isHistory && !st0.settings.ircHistoryCountsAsUnread
            val reason = ev.reason?.takeIf { it.isNotBlank() }

            val affectLive = shouldAffectLiveState(ev.isHistory, ev.timeMs)

            // Compute which channels the quitting nick is currently in, REGARDLESS of
            // affectLive. The flag only gates state *mutation*; we still need an accurate
            // target list to display the QUIT line only in channels the user actually
            // shared with us.
            val foldedNick = casefoldText(netId, ev.nick)
            val affected = st0.nicklists
                .asSequence()
                .filter { (k, _) -> k.startsWith("$netId::") }
                .filter { (_, list) ->
                    list.any { display ->
                        casefoldText(netId, parseNickWithPrefixes(netId, display).first) == foldedNick
                    }
                }
                .map { it.key }
                .toList()

            // Targets: only channels where the quitting user shared a nicklist with us; with no
            // such evidence the line is dropped. A replayed QUIT is for someone no longer in
            // any nicklist, so it goes to the channel named by its CHATHISTORY batch.
            val targets = when {
                ev.isHistory && ev.historyChannel != null -> listOf(resolveBufferKey(netId, ev.historyChannel))
                affected.isNotEmpty() -> affected
                ev.historyChannel != null -> listOf(resolveBufferKey(netId, ev.historyChannel))
                else -> emptyList()
            }
            // Our own earlier connections quitting, replayed, say nothing about this one.
            val ownReplay = ev.isHistory &&
                isOwnNickForReplay(netId, ev.nick, st0.connections[netId]?.myNick ?: st0.myNick)
            val isMeQuit = casefoldText(netId, ev.nick) == casefoldText(netId, st0.connections[netId]?.myNick ?: st0.myNick)
            // A netsplit folded into one line shows no quit of its own.
            val folded = ev.netsplit && st0.settings.foldNetsplits
            val shownTargets = if (folded) emptyList() else targets.filter { k ->
                if (isMeQuit) showsEvent(k, ChannelEventKind.QUIT)
                else showsOthersEvent(netId, k, ChannelEventKind.QUIT, ev.nick, ev.timeMs)
            }
            if (!isMeQuit) for (k in targets) smartFilter.left(k, foldedNick)
            // A netsplit's quits sound once, as a netsplit, wherever you are; others as quits.
            if (!ev.isHistory && !ownReplay && isNetsplitReason(reason)) playAppSoundOnce(netId, AppSound.NETSPLIT, reason, windowMs = 30_000L)
            else if (!ev.isHistory && !ownReplay && !folded &&
                targets.any { soundsEvent(netId, ChannelEventKind.QUIT, ev.nick, it in shownTargets) && bufferSoundsFor(it) }) playAppSound(AppSound.QUIT, ev.nick)
            if (shownTargets.isNotEmpty() && !ownReplay) {
                val host = ev.userHost ?: "*!*@*"
                val line = if (st0.settings.hideHostnames) {
                    appContext.getString(R.string.vm_ev_has_quit_nohost, ev.nick)
                } else {
                    appContext.getString(R.string.vm_ev_has_quit, ev.nick, host)
                }
                val msg = "* " + line + (reason?.let { " [$it]" } ?: "")
                val coloured = colorEvent(msg, 5)  // brown — distinguishes server-side QUIT from client-side PART
                for (k in shownTargets) {
                    append(
                        k,
                        from = null,
                        speechKind = "quit",
                        text = coloured,
                        presence = Presence.QUIT,
                        isLocal = suppressUnread,
                        timeMs = ev.timeMs,
                        isHistory = ev.isHistory,
                        doNotify = false
                    )
                }
            }


            // Nicklist removal, for live QUITs only (a recent one counts as live, which
            // covers clock skew). A replayed QUIT is from before the member lists the
            // server sent on join: someone listed now came back since.
            if (affectLive) {
                // The nick is back in the pool, so whatever draft/metadata-2 values it
                // carried describe someone who is no longer here. Left behind, they are
                // shown as the next holder's display name, avatar and colour.
                dropMetadataForNick(netId, ev.nick)
                val keys = _state.value.nicklists.keys.filter { it.startsWith("$netId::") }
                for (k in keys) removeNickFromChannel(netId, k, ev.nick)
                val rebuilt = keys.associateWith { rebuildNicklist(netId, it) }
                // Also remove from away state map - only on truly live events; a stale replay
                // shouldn't reset somebody's current away status.
                nickAwayState[netId]?.remove(casefoldText(netId, ev.nick))
                markAwayInState(netId, ev.nick, false)
                // Clear any pending typing indicator for the quitting nick across all buffers on this network.
                _state.value.buffers.forEach { (k, buf) ->
                    if (k.startsWith("$netId::") && ev.nick in buf.typingNicks) {
                        receivedTypingExpiryJobs.remove("$k/${ev.nick}")?.cancel()
                    }
                }
                _state.update { cur ->
                    val newBufs = cur.buffers.mapValues { (k, buf) ->
                        if (k.startsWith("$netId::") && ev.nick in buf.typingNicks)
                            buf.copy(typingNicks = buf.typingNicks - ev.nick)
                        else buf
                    }
                    syncActiveNetworkSummary(cur.copy(nicklists = cur.nicklists + rebuilt, buffers = newBufs))
                }
            }
        }

        is IrcEvent.TopicReply -> {
            val st0 = _state.value
            val suppressUnread = ev.isHistory && !st0.settings.ircHistoryCountsAsUnread

            val chanKey = resolveBufferKey(netId, ev.channel)
            ensureBuffer(chanKey)

            // Unconditional: a replayed 332 carries the topic the server holds now, and
            // skipping it left the bar stale after a bouncer attach.
            setTopic(chanKey, ev.topic)

            val topicKind = topicSpeechKind(netId, ev.channel, ev.isHistory)
            if (!st0.settings.hideTopicOnEntry || topicKind == "topicreply") {
                // The topic line shown on joining, stamped locally. A replayed server-time
                // tag would sort it into the scrollback and collide with the logged copy.
                val topicText = ev.topic ?: ""
                val msg = "* " + appContext.getString(R.string.vm_ev_topic_is, ev.channel, topicText)
                append(
                    chanKey,
                    from = null,
                    speechKind = topicKind,
                    text = msg,
                    isLocal = suppressUnread,
                    doNotify = false
                )
            }
        }
        is IrcEvent.TopicWhoTime -> {
            val st0 = _state.value
            val suppressUnread = ev.isHistory && !st0.settings.ircHistoryCountsAsUnread

            val chanKey = resolveBufferKey(netId, ev.channel)
            ensureBuffer(chanKey)

            val topicKind = topicSpeechKind(netId, ev.channel, ev.isHistory)
            if (!st0.settings.hideTopicOnEntry || topicKind == "topicreply") {
                val whenStr = ev.setAtMs?.let {
                    try {
                        // In the phone's own way of writing a date and time.
                        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.MEDIUM, java.util.Locale.getDefault())
                            .format(java.util.Date(it))
                    } catch (_: Throwable) {
                        java.util.Date(it).toString()
                    }
                } ?: appContext.getString(R.string.vm_ev_unknown_time)

                val msg = "* " + appContext.getString(R.string.vm_ev_topic_set_by, ev.channel, ev.setter, whenStr)
                append(
                    chanKey,
                    from = null,
                    speechKind = topicKind,
                    text = msg,
                    isLocal = suppressUnread,
                    doNotify = false
                )
            }
        }
        is IrcEvent.Topic -> {
            if (!ev.isHistory) scriptEvent("TOPIC", netId, ev.channel, ev.setter, ev.topic.orEmpty(), isMyNick(netId, ev.setter))
            val chanKey = resolveBufferKey(netId, ev.channel)
            ensureBuffer(chanKey)
            // The topic bar follows a live change; isHistory only gates the chat line below, since
            // a live TOPIC can carry a server time well in the past. One from a history page is
            // from then: the topic now came with the join.
            if (!ev.replayed) setTopic(chanKey, ev.topic)
            if (ev.setter != null && !isMyNick(netId, ev.setter)) noteChannelSpeaker(netId, chanKey, ev.setter, ev.timeMs)
            // Your own change is heard whether or not its line shows, as what else you do is.
            val mine = ev.setter != null && isMyNick(netId, ev.setter)
            if (!ev.isHistory && mine && bufferSoundsFor(chanKey)) playAppSound(AppSound.OWN_TOPIC, ev.channel)
            if (!ev.isHistory && showsEvent(chanKey, ChannelEventKind.TOPIC)) {
                if (bufferSoundsFor(chanKey) && !mine) playAppSound(AppSound.TOPIC, ev.setter)
                // Append a status line so the change is visible in the buffer.
                val topicText = ev.topic?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.vm_topic_cleared)
                val line = if (ev.setter != null)
                    "* " + appContext.getString(R.string.vm_ev_topic_changed_by, ev.setter, topicText)
                else
                    "* " + appContext.getString(R.string.vm_ev_topic_changed, topicText)
                append(chanKey, from = null, speechKind = "topic", text = line, doNotify = false, timeMs = ev.timeMs, isHistory = ev.isHistory)
            }
        }
        is IrcEvent.ChannelUserMode -> {
            if (!ev.isHistory) {
                val chanKey = resolveBufferKey(netId, ev.channel)
                updateUserMode(netId, chanKey, ev.nick, ev.prefix, ev.adding)
                // Scripts see the change as a mode letter ("+v"), mapped from the prefix symbol.
                val conn = _state.value.connections[netId]
                val symbols = conn?.prefixSymbols ?: "~&@%+"
                val modes = conn?.prefixModes ?: "qaohv"
                val letter = ev.prefix?.let { p -> modes.getOrNull(symbols.indexOf(p)) }
                if (letter != null) {
                    val fields = mapOf(
                        "mode" to (if (ev.adding) "+" else "-") + letter,
                        "victim" to ev.nick,
                        "prefix" to ev.prefix.toString(),
                        // The names mIRC scripts use for the affected nick
                        "opnick" to ev.nick, "vnick" to ev.nick, "hnick" to ev.nick,
                    )
                    val isMe = isMyNick(netId, ev.nick)
                    scriptEvent("MODE", netId, ev.channel, ev.byNick, isMe = isMe, fields = fields)
                    // The per-status events mIRC scripts use
                    val named = when (letter) {
                        'o' -> if (ev.adding) "OP" else "DEOP"
                        'v' -> if (ev.adding) "VOICE" else "DEVOICE"
                        'h' -> if (ev.adding) "HELP" else "DEHELP"
                        else -> null
                    }
                    if (named != null) scriptEvent(named, netId, ev.channel, ev.byNick, isMe = isMe, fields = fields)
                    // Your own status changing, wherever you are.
                    if (isMe) when (letter) {
                        'o' -> playAppSound(if (ev.adding) AppSound.OP else AppSound.DEOP, ev.byNick)
                        'v' -> playAppSound(if (ev.adding) AppSound.VOICE else AppSound.DEVOICE, ev.byNick)
                    } else if (ev.byNick != null && isMyNick(netId, ev.byNick) && bufferSoundsFor(chanKey)) {
                        // You changing someone's: voice, or a status above it, as an operator's.
                        playAppSound(when {
                            letter == 'v' -> if (ev.adding) AppSound.OWN_VOICE else AppSound.OWN_DEVOICE
                            else -> if (ev.adding) AppSound.OWN_OP else AppSound.OWN_DEOP
                        }, ev.nick)
                    }
                }
            }
        }
        is IrcEvent.ChannelListStart -> {
            if (netId != _channelListNetId) return
            _channelListBuffer.clear()
            _channelListLastFlushMs = 0L
            _state.update { st -> st.copy(listInProgress = true, channelDirectory = emptyList(), listTryAgainMessage = null) }
        }
        is IrcEvent.ChannelListItem -> {
            if (netId != _channelListNetId) return
            _channelListBuffer.add(ChannelListEntry(ev.channel, ev.users, ev.topic))
            // Time-throttled flush (not every-N-items): keeps the socket draining fast on
            // huge networks so the server's slow-reader LIST cutoff isn't tripped. The
            // first item flushes immediately (lastFlush == 0), then at most every
            // CHANNEL_LIST_FLUSH_INTERVAL_MS. ListEnd always does a final flush.
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - _channelListLastFlushMs >= CHANNEL_LIST_FLUSH_INTERVAL_MS) {
                _channelListLastFlushMs = now
                val snapshot = _channelListBuffer.toList()
                _state.update { it.copy(channelDirectory = snapshot) }
            }
        }
        is IrcEvent.ChannelListEnd -> {
            if (netId != _channelListNetId) return
            val snapshot = _channelListBuffer.toList()
            _channelListBuffer.clear()
            _state.update { it.copy(channelDirectory = snapshot, listInProgress = false) }
        }
        is IrcEvent.TryAgain -> {
            // Only the LIST command drives the channel directory UI; other TRYAGAIN
            // targets (rare) just get a server-buffer line via the generic path.
            if (ev.command == "LIST" && netId == _channelListNetId) {
                val msg = ev.message ?: appContext.getString(R.string.vm_ev_list_ratelimited)
                _state.update { it.copy(listInProgress = false, listTryAgainMessage = msg) }
            }
            append(serverKey(netId), from = null,
                text = "*** " + appContext.getString(R.string.vm_command_error, ev.command, ev.message ?: appContext.getString(R.string.vm_try_again)),
                doNotify = false, isLocal = true)
        }
        else -> Unit
    }
}

/**
 * Opens [channel], just joined, when joining it should: before its first lines come, so they're
 * read aloud and aren't counted as unread.
 *
 * It should for a join you asked for (typed /join or the join button), recorded in
 * pendingUserJoinSwitch. It should NOT for the automatic rejoin burst after a reconnect
 * (client-sent rejoins and bouncer-replayed JOINs), which is what suppressAutoJoinSwitchUntilMs
 * guards. A join you asked for always wins, even inside the suppression window. For live joins of
 * your own only: a replayed JOIN (e.g. in a history reply) is a record, not a request.
 */
private fun IrcViewModel.openOnJoin(netId: String, channel: String, chanKey: String) {
    val rt = runtimes[netId]
    // The intent is used up only here, so a JOIN by someone else never clears it.
    val asked = rt?.pendingUserJoinSwitch?.remove(casefoldText(netId, channel)) == true
    rt?.entering?.put(namesKeyFold(channel), asked)
    val suppressed = rt != null && System.currentTimeMillis() < rt.suppressAutoJoinSwitchUntilMs
    val st = _state.value
    if (st.activeNetworkId != netId || (st.screen != AppScreen.CHAT && st.screen != AppScreen.NETWORKS) ||
        (!asked && suppressed)) return
    val leaving = st.selectedBuffer
    if (leaving.isNotBlank() && leaving != chanKey) stampReadMarker(leaving)
    // As an update, so stampReadMarker's write and any other made meanwhile are kept.
    _state.update { syncActiveNetworkSummary(it.copy(selectedBuffer = chanKey, screen = AppScreen.CHAT)) }
}

/**
 * What a topic from the server is, for reading aloud: topicjoin as you join [channel] yourself,
 * topicauto when it was joined for you, and otherwise topicreply, the answer to /topic.
 */
private fun IrcViewModel.topicSpeechKind(netId: String, channel: String, isHistory: Boolean): String =
    when (runtimes[netId]?.entering?.get(namesKeyFold(channel))) {
        true -> "topicjoin"
        false -> "topicauto"
        null -> if (isHistory) "topicauto" else "topicreply"
    }
