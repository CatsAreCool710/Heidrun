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
import fail.terrible.dev.heidrun.IrcViewModel.Companion.ENTRY_NOTICE_WINDOW_MS
import fail.terrible.dev.heidrun.IrcViewModel.Companion.STORED_NOTICE_MS
import fail.terrible.dev.heidrun.data.IgnoreType
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Messages, notices, CTCP replies and DCC offers. */
internal fun IrcViewModel.handleMessageEvent(netId: String, ev: IrcEvent) {
    when (ev) {
        is IrcEvent.DccOfferEvent -> {
            if (isIgnoredSender(netId, ev.offer.from, IgnoreType.DCC)) return

            val offer0 = ev.offer.copy(netId = netId)

            // If this is a passive/reverse DCC reply for one of our outgoing sends, consume it.
            val baseName = offer0.filename.substringAfterLast('/').substringAfterLast('\\')
            val token = offer0.token
            if (token != null) {
                val pending = pendingPassiveDccSends[token]
                if (pending != null
                    && sameName(netId, pending.target, offer0.from)
                    && pending.filename == baseName
                    && offer0.port > 0
                    && (offer0.size == 0L || pending.size == 0L || offer0.size == pending.size)
                ) {
                    pendingPassiveDccSends.remove(token)
                    pending.reply.complete(offer0)
                    return
                }
            } else {
                // Fallback: some clients (or bouncers) reply without a token; match by target+filename(+size).
                val match = pendingPassiveDccSends.entries.firstOrNull { (_, p) ->
                    sameName(netId, p.target, offer0.from)
                        && p.filename == baseName
                        && offer0.port > 0
                        && (offer0.size == 0L || p.size == 0L || offer0.size == p.size)
                }
                if (match != null) {
                    pendingPassiveDccSends.remove(match.key)
                    match.value.reply.complete(offer0)
                    return
                }
            }

            val st = _state.value
            // Offers arrive unasked, each with a sound and a notification: a few waiting per
            // sender and a few dozen in all, so a flood can't bury the real ones.
            if (tooManyDccOffers(st.dccOffers.map { it.netId to it.from } + st.dccChatOffers.map { it.netId to it.from }, netId, offer0.from)) {
                append(serverKey(netId), from = null, speechKind = "dcc", doNotify = false,
                    text = "*** " + appContext.getString(R.string.vm_dcc_offer_dropped, offer0.from))
                return
            }
            _state.update { st -> st.copy(dccOffers = st.dccOffers + offer0) }
            playAppSound(AppSound.DCC_OFFER, offer0.from)

            // Auto-accept: the user has explicitly trusted this nick on this network for
            // unattended receiving.
            // A trusted nick is taken at its word only when its sender is logged in to services as
            // that nick: anyone can use a nick while its owner is away.
            val trusted = st.settings.dccEnabled && isDccAutoAccepted(netId, offer0.from)
            val loggedInAsIt = ev.senderAccount?.let { casefoldText(netId, it) == casefoldText(netId, offer0.from) } == true
            if (trusted && !loggedInAsIt) {
                append(serverKey(netId), from = null, speechKind = "dcc",
                    text = "*** " + appContext.getString(R.string.vm_dcc_auto_not_confirmed, offer0.from))
            }
            if (trusted && loggedInAsIt
                // Only a stated size up to the limit: whoever holds a trusted nick could
                // otherwise fill the phone unattended. Anything else waits for the user.
                && offer0.size in 1..DCC_AUTO_ACCEPT_MAX_BYTES
                && getPartialFor(offer0) == null
                && !dccBlockedByLanPermission(offer0)
            ) {
                append(serverKey(netId), from = null, speechKind = "dcc",
                    text = "*** " + appContext.getString(
                        R.string.vm_dcc_auto_accepted, offer0.from, offer0.filename))
                acceptDcc(offer0)
                return
            }

            append(serverKey(netId), from = null, speechKind = "dcc", text = "*** " + appContext.getString(R.string.vm_dcc_incoming, offer0.from, offer0.filename))
            if (st.settings.notificationsEnabled) {
                notifier.notifyDccIncomingFile(netId, offer0.from, baseName, silent = notifiesSilently(AppSound.DCC_OFFER, offer0.from))
            }
        }

        is IrcEvent.DccResumeRequest -> {
            // Peer wants to resume one of our outgoing sends. Find the matching live
            // send by (peer, basename, port-or-token) and, if the position is in range,
            // reply with DCC ACCEPT so the send path can seek the file to that offset.
            val r = ev.resume
            val from = ev.from
            val baseName = r.filename.substringAfterLast('/').substringAfterLast('\\')
            if (isIgnoredSender(netId, from, IgnoreType.DCC)) return

            // Two ways to match: passive (token-based) or active (port-based).
            val match = liveOutgoingSends.values.firstOrNull { live ->
                if (!sameName(netId, live.target, from)) return@firstOrNull false
                val nameMatches = live.filename.substringAfterLast('/').substringAfterLast('\\') == baseName
                if (!nameMatches) return@firstOrNull false
                if (r.token != null && live.token != null) {
                    live.token == r.token
                } else {
                    live.port == r.port && r.port > 0
                }
            }
            if (match == null) {
                append(serverKey(netId), from = null, speechKind = "dcc",
                    text = "*** " + appContext.getString(R.string.vm_dcc_resume_nomatch, from, baseName),
                    doNotify = false)
                return
            }
            if (r.position < 0L || r.position >= match.size) {
                append(serverKey(netId), from = null, speechKind = "dcc",
                    text = "*** " + appContext.getString(R.string.vm_dcc_resume_oor, from, r.position.toString(), match.size.toString()),
                    doNotify = false)
                return
            }

            // Send DCC ACCEPT echoing the same triple/quadruple, then surface the offset
            // to whoever is waiting on the LiveOutgoingSend's resumeRequest deferred.
            // handleEvent isn't suspend, so the CTCP send hops to a coroutine; the
            // deferred-completion below stays on the event thread so the awaiting
            // sender sees the offset without an extra dispatch.
            val rt = runtimes[netId] ?: return
            val c = rt.client
            val name = quoteDccFilenameIfNeeded(match.filename)
            val tokenField = if (r.token != null) " ${r.token}" else if (match.token != null) " ${match.token}" else ""
            val payload = "DCC ACCEPT $name ${r.port} ${r.position}$tokenField"
            launchLogged { c.ctcp(from, payload) }
            append(serverKey(netId), from = null, speechKind = "dcc",
                text = "*** " + appContext.getString(R.string.vm_dcc_resume_honour, from, r.position.toString()),
                doNotify = false)
            // Don't blow up if multiple RESUMEs arrive (unusual but not illegal).
            if (!match.resumeRequest.isCompleted) match.resumeRequest.complete(r.position)
        }

        is IrcEvent.DccAcceptResponse -> {
            // The peer ACCEPTed a RESUME we sent. Hand the accept to the waiting
            // negotiateResumeOrZero() coroutine so it can proceed with the receive.
            val a = ev.accept
            val baseName = a.filename.substringAfterLast('/').substringAfterLast('\\')
            if (isIgnoredSender(netId, ev.from, IgnoreType.DCC)) return
            // The pending map is keyed by (peer, basename, size). We don't have `size`
            // in the ACCEPT payload, so we have to look up by (peer, basename) and
            // tolerate at most one match per peer/basename at a time. Realistically
            // a user never has two distinct in-flight RESUME requests for the same
            // basename from the same peer.
            val prefix = "${ev.from.lowercase()}|$baseName|"
            val key = pendingResumeRequests.keys.firstOrNull { it.startsWith(prefix) }
            if (key != null) {
                pendingResumeRequests[key]?.complete(a)
            }
        }

        is IrcEvent.DccChatOfferEvent -> {
            if (isIgnoredSender(netId, ev.offer.from, IgnoreType.DCC)) return

            val offer0 = ev.offer.copy(netId = netId)
            // The answer to one of our passive offers: its port, with our token.
            val tok = offer0.token
            if (tok != null && offer0.port > 0) {
                val pending = pendingPassiveDccChats[tok]
                if (pending != null && sameName(netId, pending.target, offer0.from)) {
                    pendingPassiveDccChats.remove(tok)
                    pending.reply.complete(offer0)
                    return
                }
            }
            val st = _state.value
            // De-dupe by peer + endpoint.
            val exists = st.dccChatOffers.any {
                it.netId == netId && it.from.equals(offer0.from, ignoreCase = true) && it.ip == offer0.ip && it.port == offer0.port && it.token == offer0.token
            }
            if (!exists && tooManyDccOffers(st.dccOffers.map { it.netId to it.from } + st.dccChatOffers.map { it.netId to it.from }, netId, offer0.from)) {
                append(serverKey(netId), from = null, speechKind = "dcc", doNotify = false,
                    text = "*** " + appContext.getString(R.string.vm_dcc_offer_dropped, offer0.from))
                return
            }
            if (!exists) {
                _state.update { st -> st.copy(dccChatOffers = st.dccChatOffers + offer0) }
                playAppSound(AppSound.DCC_OFFER, offer0.from)
                // Create the DCC chat buffer immediately so the user can see and act on the
                // offer without having to navigate to the Transfers screen.
                val chatKey = findDccChatKey(netId, offer0.from)
                ensureBuffer(chatKey)
                append(
                    serverKey(netId),
                    from = null, speechKind = "dcc",
                    text = "*** " + appContext.getString(R.string.vm_dcc_chat_incoming, offer0.from),
                    doNotify = false
                )
                // Show the offer inline inside the dedicated buffer with a clear prompt.
                append(
                    chatKey,
                    from = null, speechKind = "dcc",
                    text = "*** " + if (offer0.isPassive) appContext.getString(R.string.vm_dcc_chat_offer_passive, offer0.from)
                        else appContext.getString(R.string.vm_dcc_chat_offer, offer0.from, offer0.ip, dccChatPortLabel(offer0.port, offer0.secure)),
                    doNotify = false
                )
                if (st.settings.notificationsEnabled) {
                    // Pass the DCC chat buffer key so the notification deep-links directly
                    // into the buffer (where Accept/Reject inline actions live), rather than
                    // requiring the user to navigate to the generic Transfers screen first.
                    notifier.notifyDccIncomingChat(netId, offer0.from, dccBuffer = splitKey(chatKey).second,
                        silent = notifiesSilently(AppSound.DCC_OFFER, offer0.from))
                }
            }
        }

        is IrcEvent.NotOnChannel -> {
            val chan = normalizeIncomingBufferName(netId, ev.channel)
            val pendingKey = popPendingCloseForChannel(netId, chan)
            if (pendingKey != null) {
                // We tried to part/close a channel we're not in; drop the buffer anyway.
                removeBuffer(pendingKey)
                append(serverKey(netId), from = null, text = "*** " + appContext.getString(R.string.vm_closed_buffer, chan), doNotify = false)
            }
        }
        is IrcEvent.ChatMessage -> {
            // Bot Mode: a `bot`-tagged message is proof the sender is a bot; remember it
            // so the member list and nick sheet can badge them even before a WHO.
            if (ev.fromBot) markBotInState(netId, ev.from)
            // The echo of a line shown when it was sent, matched to its send by the client.
            val ownAnswer = ev.ownSendId?.let { takeOwnSend(netId, it) }
            if (ownAnswer?.finished == true) {
                // One batch is logged as the server has it; several are logged as typed.
                val line = ownAnswer.line
                logOwnLine(line, if (line.batches == 1) ev.text else line.text, ev.timeMs)
            }
            // +AGE transport tap: AGE MSG/DEAL/IDENT/INVITE/REKEY lines are protocol, not chat.
            // Hand them to the bridge (which raises age_msg/age_deal into scripts) and, if it
            // consumed the line, suppress it from the buffer. Cheap prefix guard first.
            val ageConv = if (isChannelTarget(ev.target)) ev.target else ev.from
            val my = _state.value.connections[netId]?.myNick ?: runtimes[netId]?.myNick ?: _state.value.myNick
            val fromMe = sameNick(netId, ev.from, my)
            // Someone whose private messages are ignored: their +AGE lines go with the rest of
            // what they say, so no identity of theirs is kept and nothing is answered. In a
            // channel their lines are still read, as its key is agreed among everyone there;
            // what they say with it isn't shown, and a warning about their key isn't given.
            val ageIgnored = ev.isPrivate && !fromMe && ev.text.startsWith("AGE ") &&
                isIgnoredSender(netId, ev.from, IgnoreType.PRIVATE)
            // Self-heal after a restart: the +AGE pref persists but the bridge is recreated
            // empty. An inbound AGE line for a target we have +AGE on, but no live session for, must (re)start key agreement.
            if (ev.text.startsWith("AGE ") && !ageIgnored &&
                ageEnabledPrefs.getBoolean(ageKey(netId, ageConv), false) &&
                ageBridgeFor(netId)?.isActive(ageConv) != true) {
                if (isChannelTarget(ev.target)) ageBridgeFor(netId)?.enableChat(ageConv)
                else ageBridgeFor(netId)?.enablePm(ageConv)
            }
            if (ev.text.startsWith("AGE ")) {
                if (!ageIgnored) onAgeWireLine(netId, ageConv, ev.from, ev.text, live = !ev.isHistory)
                // Never render raw +AGE protocol in the buffer, even if the bridge was momentarily
                // unavailable when the line arrived (it retries, so key agreement recovers). Only
                // what has a protocol line's shape: text that starts "AGE PM" is someone's message.
                if (fail.terrible.dev.heidrun.crypto.AgeWire.isWireLine(ev.text)) return
            }
            // Drop PRIVMSGs with a literally empty body (a stripped CTCP wrapper, `PRIVMSG
            // #chan :`), which would render as a bare "<nick> " line. Text that only looks
            // blank because of a wrong encoding is kept, so the problem stays visible.
            if (ev.text.isEmpty()) return
            // ZNC playback starts each buffer from its newest line seen, live or played back.
            if (runtimes[netId]?.client?.isBouncer == true) {
                zncLastSeen.note(netId, if (!ev.isPrivate || fromMe) ev.target else ev.from, ev.timeMs ?: System.currentTimeMillis())
                if (ev.isHistory) ev.timeMs?.let { playedServerMs.merge(netId, it, ::maxOf) }
            }
            if (!fromMe && isIgnoredSender(netId, ev.from, if (ev.isPrivate) IgnoreType.PRIVATE else IgnoreType.CHANNEL)) return
            val st = _state.value
            val suppressUnread = ev.isHistory && !st.settings.ircHistoryCountsAsUnread
            val allowNotify = if (ev.isHistory) st.settings.ircHistoryTriggersNotifications else true
            val targetKey = resolveIncomingBufferKey(netId, ev.target)

            if (ownAnswer != null) {
                attachEchoMsgId(targetKey, ev.text, ev.isAction, ev.msgId, my, ev.timeMs)
                return
            }

            // A replayed line from before a private conversation was closed here doesn't open it
            // again, whether a bouncer's playback or the server's own. A live line always does.
            if (ev.isPrivate && ev.isHistory && closedSince(targetKey, ev.timeMs)) return

            // A conversation someone else opened, for `on OPEN`.
            val opening = ev.isPrivate && !fromMe && !ev.isHistory && targetKey !in _state.value.buffers
            ensureBuffer(targetKey)
            if (opening) {
                scriptEvent("OPEN", netId, splitKey(targetKey).second, ev.from,
                    if (mayShareDecrypted(ev.encryption, st.settings.scriptsReadEncrypted)) ev.text else "", isPrivate = true)
            }
            // Clear this nick's typing indicator when they send a message (implicit "done").
            if (!fromMe) {
                _state.update { st ->
                    val buf = st.buffers[targetKey]
                    if (buf != null && ev.from in buf.typingNicks) {
                        st.copy(buffers = st.buffers + (targetKey to buf.copy(typingNicks = buf.typingNicks - ev.from)))
                    } else st
                }
            }
            // Script TEXT hook: lets scripts react to incoming lines (e.g. translate.hex echoes
            // a translation underneath) and optionally transform or suppress them. Runs only for
            // live messages, since history replays on reconnect must not re-fire it. No-op until the
            // script engine is started and only if a TEXT handler is registered. A decrypted line
            // reaches scripts only while they're allowed to read encrypted conversations.
            val dupByMsgId = !ev.msgId.isNullOrBlank() &&
                (_state.value.buffers[targetKey]?.log?.seenIds?.contains(ev.msgId) == true)
            val shownText: String = if (!ev.isHistory && !dupByMsgId &&
                mayShareDecrypted(ev.encryption, st.settings.scriptsReadEncrypted)) {
                val r = runCatching {
                    scriptEngine.onText(
                        fail.terrible.dev.heidrun.script.TextEvent(
                            network = netId, buffer = ev.target, from = ev.from, text = ev.text,
                            isAction = ev.isAction, isPrivate = ev.isPrivate, isMine = fromMe,
                        ),
                    )
                }.getOrNull()
                if (r?.halted == true) return
                r?.text ?: ev.text
            } else ev.text
            val highlight = if (fromMe) false else
                isHighlight(netId, shownText, ev.isPrivate, targetKey) || isMyMessage(netId, targetKey, ev.replyToMsgId)
            if (!ev.isPrivate && isChannelOnNet(netId, splitKey(targetKey).second)) {
                noteChannelSpeaker(netId, targetKey, ev.from, ev.timeMs)
            }
            append(
                targetKey,
                from = ev.from,
                // +draft/channel-context: a PM sent from a channel's context carries the
                // channel name; annotate the line so the recipient sees what it relates
                // to (Heidrun keeps PMs in their own buffer rather than rerouting them).
                text = if (ev.isPrivate && ev.channelContext != null) "[${ev.channelContext}] $shownText" else shownText,
                isAction = ev.isAction,
                isHighlight = highlight,
                isPrivate = ev.isPrivate,
                isLocal = fromMe || suppressUnread,
                timeMs = ev.timeMs,
                doNotify = allowNotify,
                msgId = ev.msgId,
                replyToMsgId = ev.replyToMsgId,
                isHistory = ev.isHistory,
                isChathistoryContext = ev.isChathistoryContext,
                encryption = ev.encryption,
                // Someone else's live line that wasn't decrypted, in a conversation with a key,
                // +AGE or OTR on: plain, or a line that failed to decrypt.
                unencrypted = arrivedUnencrypted(fromMe, ev.isHistory, ev.encryption, ev.text) {
                    isEncryptedConversation(netId, splitKey(targetKey).second)
                },
                fromOper = ev.fromOper,
                fromBot = ev.fromBot,
                relayedBy = ev.relayedBy,
                multiline = ev.multiline,
                fromServer = true,
            )
        }
        is IrcEvent.Notice -> {
            // Drop empty-bodied notices, as for PRIVMSG above; encoding-mangled but non-empty
            // text is kept.
            if (ev.text.isEmpty()) return
            // ZNC's answers while push is being set up, which are shown as usual too.
            if (!ev.isHistory && zncPushSetups.isNotEmpty()) onZncPushSetupReply(netId, ev.from, ev.text)
            if (!ev.isHistory && bouncerRequests.isNotEmpty()) onBouncerLine(netId, ev.from, stripIrcFormatting(ev.text).trim())
            if (!ev.isHistory && spokenReplies.isNotEmpty()) maybeSpeakReply(netId, ev.from, ev.text)
            val st = _state.value
            val suppressUnread = ev.isHistory && !st.settings.ircHistoryCountsAsUnread
            if (!ev.isServer && isIgnoredSender(netId, ev.from, IgnoreType.NOTICES)) return
            if (!ev.isHistory && ev.from.equals("AuthServ", ignoreCase = true)) authServNetworks += netId
            if (!ev.isHistory && mayShareDecrypted(ev.encryption, st.settings.scriptsReadEncrypted)) {
                scriptEvent(
                    "NOTICE", netId, if (ev.isPrivate) "" else ev.target, ev.from, ev.text,
                    isMyNick(netId, ev.from), isPrivate = ev.isPrivate,
                    fields = mapOf("isserver" to ev.isServer.toString()),
                )
                if (ev.isServer) scriptEvent("SNOTICE", netId, "", ev.from, ev.text)
            }
            val normTarget0 = normalizeIncomingBufferName(netId, ev.target)
            val normTarget = stripStatusMsgPrefix(netId, normTarget0)
            val isChanTarget = isChannelOnNet(netId, normTarget)
            val targetIsServerBuffer = normTarget == "*server*"
            // A stored notice being played back (a bouncer's buffer, chathistory), as opposed
            // to one sent just now. It keeps its own time, and the join heuristics skip it.
            // A replay is what the client marked as history: a playback batch, or the window after a
            // join or a bouncer's playback. Not by the clock: through a bouncer the clock Heidrun
            // knows is the bouncer's, and a server whose own clock is behind would have every live
            // notice taken for an old one, unsounded, as joins and quits never are.
            val replayedNotice = ev.isHistory

            // Notice routing:
            //   1. Server notices (hostname prefix) go to *server*.
            //   2. A notice to a channel we have a buffer for goes there.
            //   3. A notice naming a channel we have a buffer for goes there: any channel a
            //     service names, or the one a notice starts with in brackets, as "[#c] Welcome",
            //     as HexChat does. Anyone else naming a channel isn't put in it.
            //   4. Otherwise, a live one arriving within ~5 s of joining a single channel goes
            //     to that channel.
            //   5. Everything else goes to the selected buffer on this network, or *server*.
            // Rules 3 and 4 never create a buffer. A stored notice to you skips 3 to 5: see below.
            fun firstMentionedKnownChannelKey(): String? {
                val chantypes = chanTypesFor(netId)
                val text = ev.text
                var i = 0
                while (i < text.length) {
                    val c = text[i]
                    if (c in chantypes) {
                        // Walk forward over channel-name characters. RFC 2812 forbids
                        // space, control chars, comma, BEL, NUL inside channel names;
                        // we stop at any non-name char.
                        var j = i + 1
                        while (j < text.length) {
                            val ch = text[j]
                            if (ch == ' ' || ch == ',' || ch == '\u0007' || ch == '\u0000' ||
                                ch == '\r' || ch == '\n' || ch == ':') break
                            j++
                        }
                        // Trim trailing punctuation that's grammatically part of the
                        // sentence, not the channel name: ".", ",", "!", "?", ")", "]",
                        // ":", ";", and quotes. Don't strip "-" or "_" (legitimate in
                        // channel names like #foo-bar / #foo_bar).
                        var end = j
                        while (end > i + 1) {
                            val tail = text[end - 1]
                            if (tail in ".,!?)]:;\"'") end-- else break
                        }
                        if (end > i + 1) {
                            val candidate = text.substring(i, end)
                            val key = bufKey(netId, candidate)
                            val foldCandidate = casefoldText(netId, candidate)
                            val match = st.buffers.keys.firstOrNull { k ->
                                val (nid, bn) = splitKey(k)
                                nid == netId && casefoldText(netId, bn) == foldCandidate
                            }
                            if (match != null) return match
                            // Also accept an exact bufKey match (covers freshly-ensured
                            // buffers not yet in the casefold sweep).
                            if (st.buffers.containsKey(key)) return key
                        }
                        i = j
                    } else {
                        i++
                    }
                }
                return null
            }

            fun recentlyJoinedChannelKey(): String? {
                val now = System.currentTimeMillis()
                val cutoff = now - 5_000L
                // Find channels we joined in the last 5 s on this network. Multiple
                // matches: bail (ambiguous) — better to fall through to the selected
                // buffer than guess wrong.
                val matches = recentJoinAtMs.entries
                    .filter { (key, ts) ->
                        ts >= cutoff && key.startsWith("$netId::")
                    }
                    .map { it.key }
                return if (matches.size == 1) matches.single() else null
            }

            // The buffer holding the message this notice replies to. Services answer a
            // command with a notice carrying that command's msgid, which places the
            // answer beside the question with no guessing.
            fun replyParentBufferKey(): String? {
                val parent = ev.replyToMsgId ?: return null
                return st.buffers.entries.firstOrNull { (k, b) ->
                    k.startsWith("$netId::") && b.log.seenIds.contains(parent)
                }?.key
            }

            // An open conversation with the sender. Services reply to our nick rather
            // than into the conversation, so there is no target to route on.
            fun senderPrivateBufferKey(): String? {
                val sender = ev.from.takeIf { it.isNotBlank() } ?: return null
                val fold = casefoldText(netId, sender)
                return st.buffers.keys.firstOrNull { k ->
                    val (nid, bn) = splitKey(k)
                    nid == netId && !isPseudoBuffer(bn) && !isChannelOnNet(netId, bn) &&
                        casefoldText(netId, bn) == fold
                }
            }

            // A stored notice to you was written to you, maybe days ago: a channel its text names
            // or the buffer on screen now says nothing of where it belongs. One from before its
            // sender's conversation was closed here stays closed, as a replayed message does.
            // ZNC sends the notices it held for you with no batch, so an old one by the server's
            // clock is taken as stored too, for where it goes only.
            val storedNotice = replayedNotice || (ev.isPrivate &&
                ev.timeMs?.let { it < serverNowMs(netId) - STORED_NOTICE_MS } == true)
            if (storedNotice && !ev.isServer && !targetIsServerBuffer && !isChanTarget &&
                ev.from.isNotBlank() && closedSince(resolveBufferKey(netId, ev.from), ev.timeMs)
            ) return

            // Your own notice to someone, sent from another of your clients: where one typed here
            // is shown and worded the same, with who it was to, in the conversation with them if
            // it's open and the server buffer otherwise, not as a notice in whatever is on screen.
            val ownToPerson = !ev.isServer && isMyNick(netId, ev.from) && !isChanTarget &&
                !targetIsServerBuffer && !isMyNick(netId, normTarget)
            fun recipientBufferKey(): String? {
                val fold = casefoldText(netId, normTarget)
                return st.buffers.keys.firstOrNull { k ->
                    val (nid, bn) = splitKey(k)
                    nid == netId && !isPseudoBuffer(bn) && !isChannelOnNet(netId, bn) &&
                        casefoldText(netId, bn) == fold
                }
            }

            val destKey = when {
                ownToPerson -> recipientBufferKey() ?: serverKey(netId)
                ev.isServer -> serverKey(netId)
                targetIsServerBuffer -> serverKey(netId)
                isChanTarget -> resolveBufferKey(netId, normTarget)
                storedNotice -> replyParentBufferKey() ?: senderPrivateBufferKey() ?: serverKey(netId)
                else -> {
                    replyParentBufferKey()
                        ?: firstMentionedKnownChannelKey()?.takeIf {
                            isServiceNick(ev.from) || (ev.text.startsWith("[") && ev.text.getOrNull(1)?.let { it in chanTypesFor(netId) } == true)
                        }
                        ?: senderPrivateBufferKey()
                        ?: recentlyJoinedChannelKey()
                        ?: run {
                            val sel = st.selectedBuffer
                            val (selNet, _) = splitKey(sel)
                            if (sel.isNotBlank() && selNet == netId) sel
                            else serverKey(netId)
                        }
                }
            }

            ensureBuffer(destKey)
            // Notices render as `* <nick> text`, except bouncer pseudo-users (nicks starting
            // with '*', or BouncerServ), which render as `<nick> text` to avoid `* <*status>`.
            val fromNick = ev.from
            val isBouncerPseudo = ev.isServer && (
                fromNick.startsWith("*") ||
                fromNick.equals("BouncerServ", ignoreCase = true)
            )
            val rendered = if (ownToPerson) {
                "* >$normTarget< ${redactServiceText(normTarget, ev.text)}"
            } else if (isBouncerPseudo) {
                "<$fromNick> ${ev.text}"
            } else {
                "* <${ev.from}> ${ev.text}"
            }
            // A live notice arriving just after we joined is that channel's entry notice. It
            // keeps its own time like any other notice, but doesn't mark the channel unread.
            val entryNotice = !replayedNotice &&
                recentJoinAtMs[destKey]?.let { System.currentTimeMillis() - it <= ENTRY_NOTICE_WINDOW_MS } == true
            if (isChanTarget && !ev.isServer) noteChannelSpeaker(netId, destKey, ev.from, ev.timeMs)
            // A person's notice to you is written to you, as a private message is, so it alerts
            // as one. A service's answers to your own commands, the server's, and a bot's (by the
            // IRCv3 bot tag) don't.
            val personalNotice = ev.isPrivate && !ev.isServer && !replayedNotice && !entryNotice &&
                !ev.fromBot && !isMyNick(netId, ev.from) && !isServiceNick(ev.from)
            // An operator's server notice, by kind, shown, read, sounded and notified as Server
            // notices has it. Only here: the server, a bouncer and other clients still get it all.
            val snote = if (ev.isServer && !isBouncerPseudo) recogniseServerNotice(ev.text, ev.unrealJson)
                .takeIf { it.kind != ServerNoteKind.OTHER } else null
            if (snote != null && snote.kind.key in st.settings.snoteHidden) return
            val snoteRead = snote == null || snote.kind.key in st.settings.snoteRead
            // Shown in the buffer you're in or in every buffer as well: copies, read once, in the
            // buffer on screen, rather than in each.
            val copiesTo = if (snote != null && !replayedNotice) {
                alsoShownIn(netId, when (snote.kind.key) {
                    in st.settings.snoteEverywhere -> ShownWhere.EVERYWHERE
                    in st.settings.snoteHere -> ShownWhere.HERE
                    else -> ShownWhere.SERVER
                })
            } else {
                emptyList()
            }
            val readInCopy = st.selectedBuffer in copiesTo
            append(
                destKey,
                from = null,
                text = rendered,
                // Read aloud by level: the server's own, a channel's, or one to you.
                speechKind = when {
                    ev.isServer -> "snotice"
                    isChanTarget -> "pubnotice"
                    else -> "notice"
                },
                isHighlight = personalNotice,
                isPrivate = personalNotice,
                isLocal = suppressUnread || entryNotice,
                timeMs = ev.timeMs,
                isHistory = ev.isHistory,
                doNotify = personalNotice,
                msgId = ev.msgId,
                replyToMsgId = ev.replyToMsgId,
                encryption = ev.encryption,
                // As for a message: a readable notice from someone else in an encrypted conversation.
                unencrypted = !ev.isServer && arrivedUnencrypted(isMyNick(netId, ev.from), ev.isHistory, ev.encryption, ev.text) {
                    isEncryptedConversation(netId, splitKey(destKey).second)
                },
                noticeFrom = ev.from.takeIf { !ev.isServer && it.isNotBlank() },
                spokenText = snote?.takeIf { st.settings.snoteShort }?.let { serverNoteSpoken(it) },
                readAloud = snoteRead && !readInCopy,
            )
            // Not unread, notified or logged: the server buffer has it.
            for (key in copiesTo) {
                append(
                    key,
                    from = null,
                    text = rendered,
                    speechKind = "snotice",
                    isLocal = true,
                    timeMs = ev.timeMs,
                    doNotify = false,
                    spokenText = snote?.takeIf { st.settings.snoteShort }?.let { serverNoteSpoken(it) },
                    readAloud = snoteRead && key == st.selectedBuffer,
                    logged = false,
                )
            }
            // A personal notice has sounded as a private message above. A service's answer with
            // a sound of its own (identify, memos) plays that; any other notice written to you sounds
            // wherever it lands; the rest in the buffer on screen.
            val mine = isMyNick(netId, ev.from)
            val nickServ = st.networks.firstOrNull { it.id == netId }?.nickServ ?: "NickServ"
            val serviceSound = if (!replayedNotice && !ev.isServer) serviceNoticeSound(ev.from, ev.text, nickServ) else null
            if (!replayedNotice && !ev.isServer && ev.from.equals(nickServ, ignoreCase = true)) {
                ev.fromUserHost?.let { nickServUserHost.putIfAbsent(netId, it) }
            }
            if (serviceSound == AppSound.IDENTIFY) { maybeIdentifyAgain(netId, ev.fromUserHost); maybeOfferIdentify(netId, ev.fromUserHost) }
            if (!replayedNotice && !ev.isServer) answerQuakeNetChallenge(netId, ev.from, ev.fromUserHost, ev.text)
            if (serviceSound == AppSound.IDENTIFIED || serviceSound == AppSound.IDENTIFY_FAILED) identifyAnswered(netId)
            if (ev.isServer && !isBouncerPseudo && snote == null) noteSound("server notice", "not recognised as a kind with a sound")
            if (snote != null) {
                if (!replayedNotice) onServerNote(netId, snote)
                else noteSound(snote.kind.sound.name, "not played: taken for a replay (server time ${ev.timeMs}, server now ${serverNowMs(netId)})")
            } else if (serviceSound != null) {
                playAppSoundOnce(netId, serviceSound, ev.from)
            } else if (!replayedNotice && !personalNotice &&
                (bufferSoundsFor(destKey) || (ev.isPrivate && !ev.isServer && !mine))) {
                playAppSound(if (mine) AppSound.OWN_NOTICE else AppSound.NOTICE)
            }
        }

        is IrcEvent.CtcpReply -> {
            if (!isIgnoredSender(netId, ev.from, IgnoreType.CTCP)) scriptEvent(
                "CTCPREPLY", netId, "", ev.from,
                text = listOf(ev.command, ev.args).filter { it.isNotEmpty() }.joinToString(" "),
            )
            // Display CTCP replies in the current buffer or server buffer
            val st = _state.value
            val sel = st.selectedBuffer
            val (selNet, _) = splitKey(sel)
            val destKey = if (sel.isNotBlank() && selNet == netId) sel else serverKey(netId)
            ensureBuffer(destKey)

            val text = when (ev.command.uppercase()) {
                "PING" -> {
                    // Calculate round-trip time if args is a timestamp we sent
                    // Our timestamps are 13-digit millisecond values from System.currentTimeMillis()
                    val sent = ev.args.trim().toLongOrNull()
                    val now = System.currentTimeMillis()
                    if (sent != null && sent > 1000000000000L && sent < now + 60000) {
                        // Looks like a valid recent timestamp
                        val rtt = now - sent
                        "*** " + appContext.getString(R.string.vm_ev_ctcp_ping_ms, ev.from, rtt)
                    } else {
                        // Not our timestamp format, just show raw
                        "*** " + appContext.getString(R.string.vm_ev_ctcp_ping_raw, ev.from, ev.args)
                    }
                }
                else -> "*** " + appContext.getString(R.string.vm_ev_ctcp_reply, ev.command, ev.from, ev.args)
            }
            append(destKey, from = null, text = text, speechKind = "ctcp", isLocal = true, timeMs = ev.timeMs, doNotify = false)
        }
        else -> Unit
    }
}

/** Most DCC offers (files and chats) one sender may have waiting, and most waiting in all. */
internal const val DCC_OFFERS_PER_SENDER = 3
internal const val DCC_OFFERS_MAX = 20

/** Whether one more offer from [from] on [netId] is past the limits, given those [waiting] as (network, sender). */
internal fun tooManyDccOffers(waiting: List<Pair<String, String>>, netId: String, from: String): Boolean =
    waiting.size >= DCC_OFFERS_MAX ||
        waiting.count { it.first == netId && it.second.equals(from, ignoreCase = true) } >= DCC_OFFERS_PER_SENDER

/** The largest file a trusted sender's offer is accepted unattended for: 1 GiB. */
internal const val DCC_AUTO_ACCEPT_MAX_BYTES = 1L shl 30
