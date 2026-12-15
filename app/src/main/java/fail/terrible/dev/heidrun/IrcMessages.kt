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
import java.text.SimpleDateFormat
import java.util.Locale

// PRIVMSG, NOTICE and TAGMSG: messages, notices and tag-only messages. Called from handleMessageCommand.

/** The longest CTCP VERSION reply of the user's own we send; the settings field stops there too. */
internal const val CTCP_VERSION_REPLY_MAX = 200

/**
 * What a variable stands for on this connection, now: the irssi ones here, the phone's from
 * [IrcClient.deviceVars]. The time is UTC through a proxy, as the TIME reply has it, so it
 * doesn't give away the time zone the proxy hides. Android's Build is read defensively: off a
 * phone, as in unit tests, it has none of these.
 */
internal fun IrcClient.clientVar(name: String): String? = when (name) {
    "J" -> BuildConfig.VERSION_NAME
    "sysname" -> "Android"
    "sysrelease" -> runCatching { android.os.Build.VERSION.RELEASE }.getOrNull()
    "sysarch" -> runCatching { android.os.Build.SUPPORTED_ABIS?.firstOrNull() }.getOrNull()
    "N" -> currentNick
    "Y" -> config.realname
    "usermode" -> userModes.takeIf { it.isNotEmpty() }?.let { "+$it" } ?: ""
    "Z" -> java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).apply {
        if (config.proxy.enabled) timeZone = java.util.TimeZone.getTimeZone("UTC")
    }.format(java.util.Date())
    else -> deviceVars?.invoke(name)
}

/**
 * BitlBee's CTCP TYPING as Heidrun's typing states: 1 typing, 2 typed something but stopped
 * (BitlBee's "thinking"), 0 not typing; null for anything else.
 */
internal fun bitlbeeTypingState(arg: String): String? = when (arg.trim().take(1)) {
    "1" -> "active"
    "2" -> "paused"
    "0" -> "done"
    else -> null
}

/** Heidrun's typing state as BitlBee's CTCP TYPING number. */
internal fun bitlbeeTypingNumber(state: String): Int? = when (state) {
    "active" -> 1
    "paused" -> 2
    "done" -> 0
    else -> null
}

/** PART [chan], with [reason] or else the part message from Settings, its variables filled in. */
internal fun IrcClient.partCommand(chan: String, reason: String = ""): String {
    val why = reason.ifBlank { expandClientVars(config.partMessage) { clientVar(it) } }
        .replace(Regex("[\r\n\u0000]"), " ").trim()
    return if (why.isBlank()) "PART $chan" else "PART $chan :$why"
}

/** The longest FINGER/USERINFO reply we send; the settings field stops there too. */
internal const val CTCP_USERINFO_REPLY_MAX = 100

internal suspend fun IrcClient.onPrivmsg(
    out: ProducerScope<IrcEvent>,
    msg: IrcMessage,
    irc: IrcSession,
    serverTimeMs: Long?,
    playbackHistory: Boolean,
    nowMs: Long,
) {
    with(out) {
        val from = msg.prefixNick() ?: "?"
        val rawTarget = msg.params.getOrNull(0) ?: return
        val target = normalizeMsgTarget(rawTarget)
        // The text is the last parameter, sent without a colon when it is one word.
        var textRaw = msg.trailing ?: msg.params.getOrNull(1) ?: ""

        // IRCv3 multiline: if this line is part of an open multiline batch
        // for our session, accumulate its body into the batch state instead
        // of emitting normally. The flush happens on BATCH -<id> close, which
        // emits a single ChatMessage with the joined text. Per spec, any
        // PRIVMSG line in the batch MUST target the same recipient as the
        // batch open; we trust the server here rather than re-validating.
        val multilineBatchIdPm = msg.tags["batch"]
        if (multilineBatchIdPm != null) {
            val mlState = openMultilineBatches[multilineBatchIdPm]
            if (mlState != null) {
                // Lock in the inner-line command (PRIVMSG vs NOTICE) AND
                // capture the inner-line sender on the first inner line.
                // Per spec the BATCH open MAY have a prefix, but the
                // authoritative sender is on the inner lines. Subsequent
                // lines must match the same sender (mixing is forbidden);
                // we don't try to handle that case.
                if (mlState.parts.isEmpty()) {
                    openMultilineBatches[multilineBatchIdPm] =
                        mlState.copy(
                            command = "PRIVMSG",
                            innerSenderPrefix = msg.prefix,
                        )
                }
                openMultilineBatches[multilineBatchIdPm]?.let {
                    appendMultilinePart(it, textRaw, hasConcatTag(msg.tags))
                }
                return  // Don't emit individually - flushed on BATCH -<id>.
            }
        }

        // znc.in/playback: *playback module sends TIMESTAMP <buffer> <epoch>
        // so we know when we were last seen and can request only missed messages.
        // Only consume TIMESTAMP messages here; other messages from *playback
        // (e.g. "Module not loaded") fall through to the generic pseudo-user
        // routing below and surface in the server buffer.
        if (isBouncer && from.equals("*playback", ignoreCase = true)) {
            val parts = textRaw.trim().split(" ")
            if (parts.size >= 2 && parts[0].equals("TIMESTAMP", ignoreCase = true)) {
                val bufName = parts[1]
                val epochSecs = parts.getOrNull(2)?.toDoubleOrNull()
                if (epochSecs != null) zncLastSeen[casefold(bufName)] = epochSecs
                return  // Internal plumbing only — never shown.
            }
            // Anything else: fall through.
        }

        // Our own message coming back: match it to its send.
        val ownSend = if (nickEquals(from, currentNick) && !playbackHistory) {
            confirmEcho(notice = false, rawTarget = rawTarget, text = textRaw, label = replyLabel(msg.tags), serverTimeMs = serverTimeMs)
        } else null

        // echo-message for messages we sent to a bouncer pseudo-user. `*playback`
        // echoes (PLAY commands) are dropped; any other pseudo-user (`*status`,
        // `*controlpanel`, BouncerServ) is shown in *server* as `<self> ...`, next
        // to its reply, instead of opening a query buffer.
        if (isBouncer
            && !isChannelName(target)
            && nickEquals(from, currentNick)
            && isBouncerPseudoUser(target)
        ) {
            // Shown here rather than as an echo, so the send is finished here too.
            if (ownSend != null && !ownSend.suppress) {
                send(IrcEvent.SendResolved(listOf(ownSend.id), failed = false))
            }
            if (target.equals("*playback", ignoreCase = true)) return
            // soju echoes the network status we asked for in the background.
            if (target.equals("BouncerServ", ignoreCase = true) && textRaw == "network status" &&
                System.currentTimeMillis() < quietSojuStatusUntilMs
            ) return
            send(IrcEvent.Notice(
                from = from,
                target = "*server*",
                text = "→ $target: ${maskBouncerSecrets(target, textRaw)}",
                isPrivate = false,
                isServer = true,
                timeMs = serverTimeMs,
                isHistory = (playbackHistory || isHeuristicHistory("*server*", serverTimeMs, nowMs))
            ))
            return
        }

        // ZNC's buffextras keeps joins, parts and the like in a channel's buffer, and
        // replays them as messages from *buffextras. Show them as the events they were.
        // A ZNC set to another language words them differently; those stay as they are.
        if (isBouncer && isChannelName(target) && from.equals("*buffextras", ignoreCase = true)) {
            val ev = zncBuffextrasEvent(target, textRaw, serverTimeMs) { setter, modes ->
                "*** " + tr(R.string.core_sets_mode, setter, modes, "")
            }
            if (ev != null) {
                send(ev)
                return
            }
        }

        // Bouncer pseudo-users (ZNC modules, whose nicks start with '*', and soju's
        // BouncerServ) go to the server buffer rather than opening a query.
        if (isBouncer && !isChannelName(target) && isBouncerPseudoUser(from)) {
            // The network status asked for in the background: read, not shown.
            if (from.equals("BouncerServ", ignoreCase = true) && System.currentTimeMillis() < quietSojuStatusUntilMs) {
                parseSojuNetworkStatusLine(textRaw)?.let { send(it); return }
                if (textRaw.startsWith("No network configured")) return
            }
            // ZNC discover-and-clone: opportunistically scrape any `*status` reply
            // for ListNetworks rows.
            if (effectiveBouncer == BouncerKind.ZNC && from.equals("*status", ignoreCase = true)) {
                parseZncListNetworksLine(textRaw)?.let { send(it) }
            }
            // Show the message but route it to the server buffer, any repeated password hidden.
            send(IrcEvent.Notice(
                from = from,
                target = "*server*",
                text = maskBouncerReply(from, textRaw),
                isPrivate = false,
                isServer = true,
                timeMs = serverTimeMs,
                isHistory = (playbackHistory || isHeuristicHistory("*server*", serverTimeMs, nowMs))
            ))
            return
        }

        val isChannel = isChannelName(target)
        val isPrivate = !isChannel

        // Echo of a /msg we already printed into the origin buffer.
        if (isPrivate && ownSend?.suppress == true) return

        // If this PRIVMSG comes from a server prefix (no '!'), route it to *server*.
        // Some networks replay our OWN historical PMs (via CHATHISTORY) with a bare
        // nick prefix and no !user@host - identical in shape to a real server prefix.
        // Check nickEquals() first so that case routes to the PM buffer instead of
        // being misclassified as a server message (our own nick is never a server name).
        val isServerPrefix = (msg.prefix != null && !msg.prefix.contains('!') && !msg.prefix.contains('@')
            && !nickEquals(from, currentNick))

        // For private messages, use the *other party* as the buffer name.
        val buf = if (isPrivate) {
            when {
                isServerPrefix -> "*server*"
                nickEquals(from, currentNick) -> target
                else -> from
            }
        } else {
            target
        }

        // Off-the-Record, in private conversations: its own lines (the key exchange,
        // verifying, fragments) are handled here, and encrypted ones read.
        var otrEncrypted = false
        val otrBridge = otr
        if (otrBridge != null && isPrivate && !isServerPrefix) {
            if (nickEquals(from, currentNick)) {
                // Ours, echoed back or sent from another client. OTR can't read its own
                // ciphertext; the echo settles the send, which already shows what was typed.
                if (textRaw.startsWith("?OTR")) {
                    if (ownSend != null && !ownSend.suppress) {
                        send(IrcEvent.SendResolved(listOf(ownSend.id), failed = false))
                    }
                    return
                }
            } else if (playbackHistory || isHeuristicHistory(buf, serverTimeMs, nowMs)) {
                // Played back by a bouncer: old OTR lines can't be read now, and mustn't
                // disturb the conversation going on.
                if (textRaw.startsWith("?OTR")) return
            } else if (runCatching { otrIgnored?.invoke(from, userHostOf(from)) }.getOrNull() == true) {
                // Someone whose private messages are ignored gets no answer, so no key exchange,
                // which would show them our key. Their OTR lines go with the rest of what they say.
                if (textRaw.startsWith("?OTR")) return
            } else {
                val r = otrBridge.receive(from, textRaw) ?: return
                textRaw = r.text
                otrEncrypted = r.encrypted
            }
        }

        // Handle CTCP requests
        val trimmedText = textRaw.trim()
        // Our own request, not /me nor DCC, echoed back or sent from another of our clients
        // through a bouncer: no message. Ours from here was said as it went; another client's
        // is said now, as /ctcp says it, and a replayed one is old news.
        if (trimmedText.startsWith("\u0001") && nickEquals(from, currentNick)) {
            val request = trimmedText.removePrefix("\u0001").removeSuffix("\u0001").trim()
            val cmd = request.substringBefore(' ').uppercase(Locale.ROOT)
            if (cmd.isNotEmpty() && cmd != "ACTION" && cmd != "DCC") {
                if (ownSend != null) {
                    if (!ownSend.suppress) send(IrcEvent.SendResolved(listOf(ownSend.id), failed = false))
                } else if (cmd != "TYPING" && !playbackHistory && !isHeuristicHistory(buf, serverTimeMs, nowMs)) {
                    send(IrcEvent.Status(tr(R.string.core_ctcp_sent, request, rawTarget)))
                }
                return
            }
        }
        if (trimmedText.startsWith("\u0001") && !nickEquals(from, currentNick)) {
            // Strip leading \x01 and optional trailing \x01
            val ctcpContent = trimmedText.removePrefix("\u0001").removeSuffix("\u0001").trim()
            if (ctcpContent.isNotEmpty()) {
                val spaceIdx = ctcpContent.indexOf(' ')
                val ctcpCmd = (if (spaceIdx > 0) ctcpContent.substring(0, spaceIdx) else ctcpContent).uppercase()
                val ctcpArgs = if (spaceIdx > 0) ctcpContent.substring(spaceIdx + 1) else ""
                // A replayed request is never answered, and a replayed DCC offer is stale.
                val replayed = playbackHistory || isHeuristicHistory(buf, serverTimeMs, nowMs)
                // BitlBee's typing, its own CTCP: shown as IRCv3 typing is, never as a request.
                if (ctcpCmd == "TYPING") {
                    val state = bitlbeeTypingState(ctcpArgs)
                    if (state != null && !replayed) {
                        send(IrcEvent.TypingStatus(target = from, nick = from, state = state, timeMs = serverTimeMs))
                    }
                    return
                }
                if (ctcpCmd != "ACTION") {
                    send(IrcEvent.CtcpRequest(from, target, ctcpCmd, ctcpArgs, isHistory = replayed))
                    if (replayed) return
                }

                // Sanitise the sender nick used in outgoing NOTICE targets: strip
                // CR/LF/NUL so a malicious server prefix cannot inject IRC commands.
                val safeSender = from.replace(Regex("[\r\n\u0000]"), "")

                // Rate-limit replies to at most one per CTCP_RATE_LIMIT_MS per nick
                // so a flood of CTCP requests cannot get us K-lined.
                // ACTION and DCC are never rate-limited (they don't generate replies).
                val now = System.currentTimeMillis()
                pruneCtcpReplyTimes(now)
                val senderKey = safeSender.lowercase()
                val lastReply = ctcpLastReplyMs[senderKey] ?: 0L
                // DCC is between two people: one sent to a whole channel is no offer to us, only
                // a request, shown as an unknown one is.
                val dccToChannel = ctcpCmd == "DCC" && isChannel
                val request = ctcpCmd != "ACTION" && (ctcpCmd != "DCC" || dccToChannel)
                if (request && runCatching { ctcpIgnored?.invoke(from, userHostOf(from)) }.getOrNull() == true) return
                // Only the requests we answer spend a reply slot; an unknown one, never answered,
                // mustn't use up the shared limit and block real replies to everyone else.
                val answerable = ctcpCmd in ANSWERED_CTCPS
                val rateLimited = answerable && (now - lastReply) < CTCP_RATE_LIMIT_MS
                if (rateLimited) {
                    send(IrcEvent.Status(tr(R.string.core_ctcp_ratelimited, ctcpCmd, safeSender)))
                    return
                }
                // The request is still reported, so the user sees who asked.
                if (answerable && !config.ctcpRepliesEnabled) {
                    send(IrcEvent.Status(tr(R.string.core_ctcp_reply_disabled, ctcpCmd, safeSender)))
                    return
                }
                // A cap across everyone too; said once per window, so a flood doesn't fill the buffer.
                if (answerable && !takeCtcpReplySlot(now)) {
                    if (noteCtcpFlood(now)) send(IrcEvent.Status(tr(R.string.core_ctcp_ratelimited, ctcpCmd, safeSender)))
                    return
                }

                when (ctcpCmd) {
                    "VERSION" -> {
                        // Build the reply at call time so it always reflects the
                        // installed app version - never stale from a saved config.
                        ctcpLastReplyMs[senderKey] = now
                        // A reply of the user's own, one line and short.
                        val own = expandClientVars(config.ctcpVersionReply) { clientVar(it) }
                            .replace(Regex("[\r\n\u0000\u0001]"), " ").trim().take(CTCP_VERSION_REPLY_MAX)
                        val reply = if (own.isNotEmpty()) "VERSION $own"
                            else "VERSION Heidrun v${BuildConfig.VERSION_NAME}, based on HexDroid - https://dev.terrible.fail/heidrun"
                        sendCtcpReply(safeSender, reply)
                        send(IrcEvent.CtcpExchange(fromNick = safeSender, request = ctcpContent, reply = reply))
                        return
                    }
                    "PING" -> {
                        // Strip CR/LF/NUL from the echoed payload to prevent IRC
                        // command injection via a crafted CTCP PING argument.
                        val safeArgs = ctcpArgs.replace(Regex("[\r\n\u0000\u0001]"), "").take(200)
                        ctcpLastReplyMs[senderKey] = now
                        val reply = "PING $safeArgs"
                        sendCtcpReply(safeSender, reply)
                        send(IrcEvent.CtcpExchange(fromNick = safeSender, request = ctcpContent, reply = reply))
                        return
                    }
                    "TIME" -> {
                        // Through a proxy, UTC: local time would give away the time zone the proxy hides.
                        val timeStr = java.text.SimpleDateFormat("EEE MMM dd HH:mm:ss yyyy", java.util.Locale.US).apply {
                            if (config.proxy.enabled) timeZone = java.util.TimeZone.getTimeZone("UTC")
                        }.format(java.util.Date())
                        ctcpLastReplyMs[senderKey] = now
                        val reply = "TIME $timeStr"
                        sendCtcpReply(safeSender, reply)
                        send(IrcEvent.CtcpExchange(fromNick = safeSender, request = ctcpContent, reply = reply))
                        return
                    }
                    "FINGER", "USERINFO" -> {
                        // The user's own reply, else the real name.
                        val own = expandClientVars(config.ctcpUserinfoReply) { clientVar(it) }
                            .replace(Regex("[\r\n\u0000\u0001]"), " ").trim()
                        val safeRealname = own.ifEmpty { config.realname }.take(CTCP_USERINFO_REPLY_MAX)
                        ctcpLastReplyMs[senderKey] = now
                        val reply = "$ctcpCmd $safeRealname"
                        sendCtcpReply(safeSender, reply)
                        send(IrcEvent.CtcpExchange(fromNick = safeSender, request = ctcpContent, reply = reply))
                        return
                    }
                    "CLIENTINFO" -> {
                        ctcpLastReplyMs[senderKey] = now
                        val reply = "CLIENTINFO ACTION PING VERSION TIME FINGER USERINFO CLIENTINFO SOURCE ERRMSG DCC"
                        sendCtcpReply(safeSender, reply)
                        send(IrcEvent.CtcpExchange(fromNick = safeSender, request = ctcpContent, reply = reply))
                        return
                    }
                    "ERRMSG" -> {
                        ctcpLastReplyMs[senderKey] = now
                        val asked = ctcpContent.substringAfter(' ', "").replace(Regex("[\r\n\u0000\u0001]"), "").take(200)
                        val reply = "ERRMSG $asked :No error"
                        sendCtcpReply(safeSender, reply)
                        send(IrcEvent.CtcpExchange(fromNick = safeSender, request = ctcpContent, reply = reply))
                        return
                    }
                    "SOURCE" -> {
                        ctcpLastReplyMs[senderKey] = now
                        val reply = "SOURCE https://dev.terrible.fail/heidrun"
                        sendCtcpReply(safeSender, reply)
                        send(IrcEvent.CtcpExchange(fromNick = safeSender, request = ctcpContent, reply = reply))
                        return
                    }
                    "ACTION" -> {
                        // ACTION is handled below as a message
                    }
                    "DCC" -> {
                        if (dccToChannel) {
                            send(IrcEvent.CtcpExchange(fromNick = safeSender, request = ctcpContent, reply = null))
                            return
                        }
                        // To us, DCC is handled below
                    }
                    else -> {
                        // Unknown CTCP — log but don't reply (no reply = no flood risk).
                        // Shown with a null reply so the request is still visible without
                        // implying we answered it.
                        send(IrcEvent.CtcpExchange(fromNick = safeSender, request = ctcpContent, reply = null))
                        return
                    }
                }
            }
        }

        // CTCP DCC: consume offers so the raw CTCP line doesn't show in chat.
        val dccSend = parseDccSend(textRaw)
        if (dccSend != null) {
            if (!nickEquals(from, currentNick)) {
                send(IrcEvent.DccOfferEvent(dccSend.copy(from = from), senderAccount = msg.tags["account"]?.takeIf { it.isNotBlank() && it != "*" }))
            }
            return
        }

        val dccChat = parseDccChat(textRaw)
        if (dccChat != null) {
            if (!nickEquals(from, currentNick)) {
                send(IrcEvent.DccChatOfferEvent(dccChat.copy(from = from)))
            }
            return
        }

        // DCC RESUME (peer wants to resume one of our outgoing sends).
        val dccResume = parseDccResume(textRaw)
        if (dccResume != null) {
            if (!nickEquals(from, currentNick)) {
                send(IrcEvent.DccResumeRequest(from = from, resume = dccResume))
            }
            return
        }

        // DCC ACCEPT (the sender confirmed our RESUME request).
        val dccAccept = parseDccAccept(textRaw)
        if (dccAccept != null) {
            if (!nickEquals(from, currentNick)) {
                send(IrcEvent.DccAcceptResponse(from = from, accept = dccAccept))
            }
            return
        }

        val actionBody = ctcpActionBody(textRaw)
        val isAction = actionBody != null
        val rawText = actionBody ?: textRaw

        // Decrypt after CTCP unwrapping, so an encrypted /me arrives here without
        // its ACTION framing. A failed decrypt keeps the wire text visible for
        // diagnosis.
        // Playback repeats ciphertexts already seen; append() deduplicates those.
        // Taken as a repeat by its old time alone, the server's word, it's held to that time.
        val historyLine = playbackHistory || isHeuristicHistory(buf, serverTimeMs, nowMs)
        val replayedLine = historyLine ||
            (serverTimeMs != null && serverTimeMs < serverNowMs(nowMs) - BufferLog.REPLAY_SUSPICION_MS)
        val codecResult = e2eCodec?.decryptIncoming(buf, rawText, currentNick, replay = replayedLine, sender = from,
            claimedAtMs = serverTimeMs.takeIf { replayedLine && !historyLine })
        // One refused as FiSH's older ECB mode says so, in place of its ciphertext.
        val text = if (codecResult?.outcome == fail.terrible.dev.heidrun.crypto.E2eCodec.Outcome.REFUSED_WEAK) tr(R.string.core_fish_ecb_refused)
            else codecResult?.text ?: rawText
        val encryption: fail.terrible.dev.heidrun.crypto.E2eScheme? = if (otrEncrypted) {
            fail.terrible.dev.heidrun.crypto.E2eScheme.OTR
        } else codecResult?.let { r ->
            when (r.outcome) {
                fail.terrible.dev.heidrun.crypto.E2eCodec.Outcome.PASSTHROUGH -> null
                fail.terrible.dev.heidrun.crypto.E2eCodec.Outcome.DECRYPTED -> r.scheme
                fail.terrible.dev.heidrun.crypto.E2eCodec.Outcome.FAILED,
                fail.terrible.dev.heidrun.crypto.E2eCodec.Outcome.REFUSED_WEAK -> null
            }
        }

        // Suppress messages whose body is literally empty (e.g. an empty
        // PRIVMSG trailing, or a stray "\u0001ACTION \u0001" with no payload
        // whose ACTION unwrap leaves "" behind). Otherwise the UI renders a
        // bare "<nick> " line. We do NOT filter messages that merely look
        // blank because of encoding misdecoding - that text is real content
        // and the user needs to see it to know to fix their encoding setting.
        if (text.isEmpty()) return

        // Keep raw formatting codes. UI chooses to strip or render them.
        send(
            IrcEvent.ChatMessage(
                from = from,
                target = buf,
                text = text,
                isPrivate = isPrivate,
                isAction = isAction,
                timeMs = serverTimeMs,
                isHistory = (playbackHistory || isHeuristicHistory(buf, serverTimeMs, nowMs)),
                isChathistoryContext = msg.tags.containsKey("draft/chathistory-context"),
                msgId = msg.tags["msgid"],
                // IRCv3 +draft/reply / +reply tag: msgid of message being replied to.
                replyToMsgId = msg.tags["+draft/reply"] ?: msg.tags["+reply"],
                // IRCv3 account-tag: services account of the sender.
                senderAccount = msg.tags["account"]?.takeIf { it.isNotBlank() && it != "*" },
                encryption = encryption,
                // draft/oper-tag: server-attached tag marking the sender as an oper.
                // Accept the draft name and the eventual ratified bare name.
                fromOper = msg.tags.containsKey("draft/oper") || msg.tags.containsKey("oper"),
                fromBot = msg.tags.containsKey("bot"),
                // draft/relaymsg: Ergo delivers a bridged line as a PRIVMSG from the
                // relayed nick, tagged with who relayed it; shown so no one can be passed
                // off as someone else.
                relayedBy = (msg.tags["draft/relaymsg"] ?: msg.tags["relaymsg"])?.takeIf { it.isNotBlank() },
                // +draft/channel-context: for PMs, which channel the message relates to.
                channelContext = (msg.tags["+draft/channel-context"] ?: msg.tags["+channel-context"])
                    ?.takeIf { isPrivate && isChannelName(it) && it.none { c -> c == ' ' || c == ',' || c.code < 0x20 } },
                ownSendId = ownSend?.id,
                fromUserHost = msg.prefix?.substringAfter('!', "")?.takeIf { it.isNotEmpty() },
            )
        )
    }
}

internal suspend fun IrcClient.onNotice(
    out: ProducerScope<IrcEvent>,
    msg: IrcMessage,
    irc: IrcSession,
    serverTimeMs: Long?,
    playbackHistory: Boolean,
    nowMs: Long,
) {
    with(out) {
        val from = msg.prefixNick() ?: (msg.prefix ?: "?")
        val rawTarget = msg.params.getOrNull(0) ?: "*server*"
        val target = normalizeMsgTarget(rawTarget)
        val text = msg.trailing ?: msg.params.getOrNull(1) ?: ""

        // IRCv3 multiline: same buffering path as PRIVMSG above. Multiline
        // batches can carry NOTICE rather than PRIVMSG (per spec - lines
        // must be all the same kind), so the flush at BATCH -<id> picks
        // the right event type from mlState.command.
        val multilineBatchIdN = msg.tags["batch"]
        if (multilineBatchIdN != null) {
            val mlState = openMultilineBatches[multilineBatchIdN]
            if (mlState != null) {
                if (mlState.parts.isEmpty()) {
                    openMultilineBatches[multilineBatchIdN] =
                        mlState.copy(
                            command = "NOTICE",
                            innerSenderPrefix = msg.prefix,
                        )
                }
                openMultilineBatches[multilineBatchIdN]?.let {
                    appendMultilinePart(it, text, hasConcatTag(msg.tags))
                }
                return
            }
        }

        // Echo of a notice we sent and already displayed
        val ownNotice = if (nickEquals(from, currentNick) && !playbackHistory) {
            confirmEcho(notice = true, rawTarget = rawTarget, text = text, label = replyLabel(msg.tags), serverTimeMs = serverTimeMs)
        } else null
        // To a channel too: /notice has printed it, wherever it went.
        if (ownNotice?.suppress == true) return

        // Check for CTCP reply (wrapped in \x01)
        // Only process if it's from someone else, not our own echoed reply
        if (text.startsWith("\u0001") && text.endsWith("\u0001") && !nickEquals(from, currentNick)) {
            // A reply replayed by a bouncer or from history is old: don't show it as new.
            if (playbackHistory || isHeuristicHistory(from, serverTimeMs, nowMs)) return
            val ctcpContent = text.trim('\u0001')
            val spaceIdx = ctcpContent.indexOf(' ')
            val ctcpCmd = if (spaceIdx > 0) ctcpContent.substring(0, spaceIdx) else ctcpContent
            val ctcpArgs = if (spaceIdx > 0) ctcpContent.substring(spaceIdx + 1) else ""
            send(
                IrcEvent.CtcpReply(
                    from = from,
                    command = ctcpCmd,
                    args = ctcpArgs,
                    timeMs = serverTimeMs
                )
            )
            return
        }

        val isChannel = isChannelName(target)
        val isServerPrefix = (msg.prefix != null && !msg.prefix.contains('!') && !msg.prefix.contains('@')
            && !nickEquals(from, currentNick))

        // Bouncer pseudo-user NOTICEs (ZNC replies to /msg *status and /znc by
        // NOTICE) render in the server log rather than a query buffer; see
        // [isBouncerPseudoUser].
        if (isBouncer && !isChannel && isBouncerPseudoUser(from)) {
            // ZNC discover-and-clone: also scrape NOTICE bodies. *status itself
            // almost always sends PRIVMSG (the primary hook is in that handler),
            // but a handful of modules and configurations route their replies
            // through NOTICE — keep the duplicate hook so neither delivery path
            // silently misses upstream rows.
            if (effectiveBouncer == BouncerKind.ZNC && from.equals("*status", ignoreCase = true)) {
                parseZncListNetworksLine(text)?.let { send(it) }
            }
            send(IrcEvent.Notice(
                from = from,
                target = "*server*",
                text = maskBouncerReply(from, text),
                isPrivate = false,
                isServer = true,
                timeMs = serverTimeMs,
                isHistory = (playbackHistory || isHeuristicHistory("*server*", serverTimeMs, nowMs)),
                msgId = msg.tags["msgid"],
                replyToMsgId = msg.tags["+draft/reply"] ?: msg.tags["+reply"]
            ))
            return
        }

        // Keep the IRC target intact and let the UI decide routing.
        // Use a stable buffer name for history heuristics.
        val histBuf = if (isChannel) target else "*server*"
        // E2E decrypt hook for NOTICE. Same pattern as PRIVMSG above: the
        // decrypted text replaces the wire text so downstream routing
        // (notice-to-channel rules, etc.) sees the plaintext content.
        // For non-channel NOTICE targets the key lookup uses the SENDER's
        // nick (since per-target keys for queries are keyed by remote
        // nick), so a NickServ NOTICE is never accidentally decrypted
        // against a #channel's key.
        val rawNoticeText = text
        val noticeLookupTarget = if (isChannel) target else from
        val noticeHistory = playbackHistory || isHeuristicHistory(histBuf, serverTimeMs, nowMs)
        val noticeReplayed = noticeHistory ||
            (serverTimeMs != null && serverTimeMs < serverNowMs(nowMs) - BufferLog.REPLAY_SUSPICION_MS)
        val noticeCodecResult = e2eCodec?.decryptIncoming(noticeLookupTarget, rawNoticeText, currentNick, replay = noticeReplayed, sender = from,
            claimedAtMs = serverTimeMs.takeIf { noticeReplayed && !noticeHistory })
        val noticeText = if (noticeCodecResult?.outcome == fail.terrible.dev.heidrun.crypto.E2eCodec.Outcome.REFUSED_WEAK) tr(R.string.core_fish_ecb_refused)
            else noticeCodecResult?.text ?: rawNoticeText
        val noticeEncryption: fail.terrible.dev.heidrun.crypto.E2eScheme? = noticeCodecResult?.let { r ->
            when (r.outcome) {
                fail.terrible.dev.heidrun.crypto.E2eCodec.Outcome.PASSTHROUGH -> null
                fail.terrible.dev.heidrun.crypto.E2eCodec.Outcome.DECRYPTED -> r.scheme
                fail.terrible.dev.heidrun.crypto.E2eCodec.Outcome.FAILED,
                fail.terrible.dev.heidrun.crypto.E2eCodec.Outcome.REFUSED_WEAK -> null
            }
        }
        // Drop notices with an empty body, matching the PRIVMSG check above.
        if (noticeText.isEmpty()) return
        send(
            IrcEvent.Notice(
                from = from,
                target = target,
                text = noticeText,
                isPrivate = !isChannel && !isServerPrefix,
                isServer = isServerPrefix,
                timeMs = serverTimeMs,
                isHistory = (playbackHistory || isHeuristicHistory(histBuf, serverTimeMs, nowMs)),
                msgId = msg.tags["msgid"],
                replyToMsgId = msg.tags["+draft/reply"] ?: msg.tags["+reply"],
                encryption = noticeEncryption,
                fromOper = msg.tags.containsKey("draft/oper") || msg.tags.containsKey("oper"),
                fromBot = msg.tags.containsKey("bot"),
                unrealJson = msg.tags["unrealircd.org/json-log"],
                fromUserHost = msg.prefix?.substringAfter('!', "")?.takeIf { it.isNotEmpty() },
            )
        )
    }
}

internal suspend fun IrcClient.onTagmsg(
    out: ProducerScope<IrcEvent>,
    msg: IrcMessage,
    irc: IrcSession,
    serverTimeMs: Long?,
    playbackHistory: Boolean,
    nowMs: Long,
) {
    with(out) {
        val fromNick = msg.prefixNick() ?: return
        val rawTarget = msg.params.getOrNull(0) ?: return
        val rawConvo = normalizeMsgTarget(rawTarget)
        // As with PRIVMSG, a PM names whoever received it, so an incoming one is
        // addressed to us. Report the conversation instead, or a reaction or a
        // typing notice on a PM lands in our own nick's buffer.
        val target = when {
            isChannelName(rawConvo) -> rawConvo
            nickEquals(fromNick, currentNick) -> rawConvo
            else -> fromNick
        }
        // draft/typing: +typing tag indicates composing status.
        // Values: "active" (typing), "paused" (stopped briefly), "done" (cleared/sent).
        // typing is a client-only tag
        // Libera permits it via CLIENTTAGDENY=*,-typing using message-tags.
        val typingState = msg.tags["+typing"] ?: msg.tags["typing"]
        if (typingState != null &&
            (irc.hasCap("draft/typing") || irc.hasCap("typing") || irc.hasCap("message-tags"))) {
            send(IrcEvent.TypingStatus(
                target = target,
                nick = fromNick,
                state = typingState,
                timeMs = serverTimeMs
            ))
        }
        // Read receipt: only meaningful in a private message to us.
        msg.tags["+$READ_RECEIPT_TAG"]?.takeIf { it.isNotBlank() }?.let { readId ->
            if (!isChannelName(rawConvo) && !nickEquals(fromNick, currentNick)) {
                send(IrcEvent.ReadReceipt(nick = fromNick, msgId = readId))
            }
        }
        // draft/message-reactions: +draft/react tag carries the emoji.
        // Format: TAGMSG <target> with tags +draft/react=<emoji> +draft/reply=<msgid-of-original>
        // Removal uses +draft/unreact (react client-tag spec, Feb 2026) or the
        // older +draft/react-removed (message-reactions); accept both.
        val reactEmoji = msg.tags["+draft/react"]
        val reactRemoved = msg.tags["+draft/unreact"] ?: msg.tags["+draft/react-removed"]
        if ((reactEmoji != null || reactRemoved != null) &&
            irc.hasCap("message-tags")) {
            val emoji = reactEmoji ?: reactRemoved!!
            val adding = reactEmoji != null
            // The target message's msgid is in "+draft/reply" (or "+reply" for the
            // graduated tag name), NOT in "msgid" which is the TAGMSG's own ID.
            val replyMsgId = msg.tags["+draft/reply"] ?: msg.tags["+reply"]
            send(IrcEvent.MessageReaction(
                fromNick = fromNick,
                target = target,
                reaction = emoji,
                msgId = replyMsgId,
                adding = adding,
                timeMs = serverTimeMs,
                isHistory = isReplayedLine(msg.tags),
            ))
        }
    }
}

/** The CTCP requests that get a reply, each costing one of the shared reply slots. */
private val ANSWERED_CTCPS = setOf("VERSION", "PING", "TIME", "FINGER", "USERINFO", "CLIENTINFO", "ERRMSG", "SOURCE")

/** One BouncerServ argument: a quoted word, with its escapes, or a plain one. */
private const val BOUNCER_ARG = """(?:"(?:\\.|[^"\\])*"|'[^']*'|\S+)"""
private val SOJU_SASL_SET = Regex("""^(\s*sasl\s+set-plain(?:\s+-network\s+$BOUNCER_ARG)?\s+$BOUNCER_ARG\s+)(.+)$""", RegexOption.IGNORE_CASE)
private val SOJU_PASS_FLAG = Regex("""(-(?:pass|password|connect-command)\s+)$BOUNCER_ARG""", RegexOption.IGNORE_CASE)
private val ZNC_PUSH_SECRET = Regex("""^(\s*set\s+(?:secret|message_uri)\s+)(.+)$""", RegexOption.IGNORE_CASE)
private val ZNC_SET_PASSWORD = Regex("""^(\s*set\s+password\s+\S+\s+)(.+)$""", RegexOption.IGNORE_CASE)
/** controlpanel's AddServer <user> <network> <host> <port> <password>, and *status's AddServer <host> <port> <password>. */
private val ZNC_CP_ADDSERVER = Regex("""^(\s*(?:AddServer|DelServer)\s+\S+\s+\S+\s+\S+\s+\S+\s+)(.+)$""", RegexOption.IGNORE_CASE)
private val ZNC_STATUS_ADDSERVER = Regex("""^(\s*(?:AddServer|DelServer)\s+\S+\s+\S+\s+)(.+)$""", RegexOption.IGNORE_CASE)
private const val MASK = "••••••"

/**
 * [text], a command we sent to bouncer pseudo-user [target], with its passwords and keys
 * dotted out, as it's shown and logged in the server buffer: BouncerServ's sasl set-plain,
 * -pass/-password and -connect-command, which often holds an identify password; *push's
 * secret and the message_uri holding this phone's push key; *controlpanel's Set Password;
 * and the server password in AddServer, to *controlpanel or *status.
 */
internal fun maskBouncerSecrets(target: String, text: String): String = when {
    target.equals("BouncerServ", ignoreCase = true) ->
        SOJU_PASS_FLAG.replace(SOJU_SASL_SET.replace(text) { it.groupValues[1] + MASK }) { it.groupValues[1] + MASK }
    target.equals("*push", ignoreCase = true) -> ZNC_PUSH_SECRET.replace(text) { it.groupValues[1] + MASK }
    target.equals("*controlpanel", ignoreCase = true) ->
        ZNC_CP_ADDSERVER.replace(ZNC_SET_PASSWORD.replace(text) { it.groupValues[1] + MASK }) { it.groupValues[1] + MASK }
    target.equals("*status", ignoreCase = true) -> ZNC_STATUS_ADDSERVER.replace(text) { it.groupValues[1] + MASK }
    else -> text
}

/** One of soju's network statuses: connected (maybe "as <nick>"), disabled, disconnected or current. */
private const val SOJU_STATUS = """(?:connected(?: as [^,\]]+)?|disabled|disconnected|current)"""
private val SOJU_STATUS_LINE = Regex("""^(.+?) \[($SOJU_STATUS(?:, $SOJU_STATUS)*)\](?:: .*)?$""")

/**
 * A line of BouncerServ's "network status", as soju writes it: `name [statuses]: details`, the
 * name followed by ` (address)` when the two differ. Null for any other line.
 */
internal fun parseSojuNetworkStatusLine(line: String): IrcEvent.SojuNetworkStatus? {
    val m = SOJU_STATUS_LINE.matchEntire(line.trim()) ?: return null
    var name = m.groupValues[1]
    if (name.endsWith(")")) name.lastIndexOf(" (").takeIf { it > 0 }?.let { name = name.substring(0, it) }
    val statuses = m.groupValues[2].split(", ")
    return IrcEvent.SojuNetworkStatus(name, disabled = "disabled" in statuses)
}

/** controlpanel's answer to AddServer or DelServer, which repeats the server's password. */
private val ZNC_CP_SERVER_REPLY = Regex("""^((?:Added|Deleted) IRC Server \S+ \+?\d+ )(\S+)( (?:to|from) network .*)$""")

/**
 * [text] from bouncer pseudo-user [from], with any password it repeats dotted out, as shown and
 * logged: controlpanel names the whole server, password included, when it adds or deletes one.
 */
internal fun maskBouncerReply(from: String, text: String): String = when {
    from.equals("*controlpanel", ignoreCase = true) -> ZNC_CP_SERVER_REPLY.replace(text) { it.groupValues[1] + MASK + it.groupValues[3] }
    else -> text
}
