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

// Channel events: joins, parts, kicks, topics, modes, invites and renames. Called from handleMessageCommand.

internal suspend fun IrcClient.onJoin(
    out: ProducerScope<IrcEvent>,
    msg: IrcMessage,
    irc: IrcSession,
    serverTimeMs: Long?,
    playbackHistory: Boolean,
    nowMs: Long,
) {
    with(out) {
        val nick = msg.prefixNick() ?: return
        // JOIN can be "JOIN :#chan" or, with extended-join, "JOIN #chan account :realname".
        // Prefer the first param when it looks like a channel; otherwise fall back to trailing.
        val chanRaw = msg.params.firstOrNull()?.takeIf { isChannelName(it) }
            ?: msg.trailing?.takeIf { isChannelName(it) }
            ?: return

        // A JOIN in a netjoin batch is still a join, for the member lists; it's also kept for the
        // one line naming everyone, shown in its place if Fold netsplits is on.
        val batchId = msg.tags["batch"]
        val inJoin = batchId != null && openNetsplitBatches[batchId] == "netjoin"
        if (inJoin) netsplitBuffer.getOrPut(batchId!!) { mutableListOf() }.add(msg)

        // JOIN may include a comma-separated list (JOIN #a,#b). Emit one event per channel.
        var chans = chanRaw
            .split(',')
            .map { it.trim() }
            .filter { isChannelName(it) }
            .ifEmpty { listOf(chanRaw) }

        val userHost = msg.prefix?.substringAfter('!', missingDelimiterValue = "")
            ?.takeIf { it.isNotBlank() }

        // Back after ircu's "Registered" quit: they never left, their address changed. Said
        // once, as a CHGHOST would be, and the rejoin to each other channel dropped.
        if (!playbackHistory && !inJoin) {
            val fold = casefold(nick)
            if (registeredQuits.remove(fold) != null) {
                registeredRejoins[fold] = System.currentTimeMillis()
                val user = userHost?.substringBefore('@')
                val host = userHost?.substringAfter('@', "")?.takeIf { it.isNotBlank() }
                if (user != null && host != null) {
                    noteUser(nick, user, host)
                    send(IrcEvent.Chghost(nick, user, host, timeMs = serverTimeMs))
                }
                return
            }
            // The rest of the rejoin goes to each other channel they were in. One they weren't
            // in, as a script joins after logging in, is a join.
            if (rejoinedAfterRegistered(nick)) {
                chans = chans.filterNot { wasOnChannel(nick, it) }
                if (chans.isEmpty()) return
            }
        }

        // IRCv3 extended-join: params[1] = services account ("*" = not logged in),
        // trailing = realname (gecos). Standard JOIN has no params[1].
        val extAccount = if (irc.hasCap("extended-join")) {
            msg.params.getOrNull(1)?.takeIf { it.isNotBlank() && it != "*" }
        } else null
        val extRealname = if (irc.hasCap("extended-join")) msg.allParams.getOrNull(2) else null
        // Not from a replayed join: that's the account they had then.
        if (irc.hasCap("extended-join") && !playbackHistory) noteUser(nick, account = extAccount ?: "*")

        for (chan in chans) {
            val chanHist = playbackHistory || isHeuristicHistory(chan, serverTimeMs, nowMs)
            if (nickEquals(nick, currentNick) && !chanHist && serverTimeMs != null) {
                selfJoinServerMs[casefold(chan)] = serverTimeMs
            }
            val joinKey = if (nickEquals(nick, currentNick) && !chanHist) joinKeys.remove(casefold(chan)) else null
            // Back in a channel ZNC kept while you were detached from it: with the playback
            // module, ZNC holds its buffer back on the rejoin, and plays it once asked, now that
            // the channel is attached again. From the last line seen there, as at connecting.
            if (nickEquals(nick, currentNick) && !chanHist && joinsSent.remove(casefold(chan)) &&
                isBouncer && irc.hasCap("znc.in/playback")
            ) {
                val fold = casefold(chan)
                val from = if (config.zncPlayback == ZncPlayback.ALL) 0.0
                    // No earlier than it had caught up to, by any kind of line, before connecting.
                    // The saved times are filed under the name lower-cased, as [chan] may fold otherwise.
                    else chan.lowercase(java.util.Locale.ROOT).let { saved ->
                        maxOf(zncLastSeen[fold] ?: config.zncLastSeen[saved] ?: zncNewestSeen(), config.caughtUpTo[saved] ?: 0.0)
                    }
                historyExpectUntil[fold] = monotonicMs() + 15_000L
                zncCommandLine("*playback", "PLAY $chan ${zncTime(from)}")?.let { sendBackground(it) }
            }
            send(
                IrcEvent.Joined(
                    channel = chan,
                    nick = nick,
                    userHost = userHost,
                    timeMs = serverTimeMs,
                    isHistory = chanHist,
                    netsplit = inJoin,
                    account = extAccount,
                    realname = extRealname,
                    key = joinKey,
                )
            )
            if (nickEquals(nick, currentNick) && !chanHist) {
                val fold = casefold(chan)
                joinedChannelCases[fold] = chan
            }

            // soju.im/no-implicit-names and draft/no-implicit-names
            // the server won't send an automatic 353/366 NAMES list on JOIN when this cap is negotiated
            if (nickEquals(nick, currentNick)
                && !chanHist
                && (hasCap("soju.im/no-implicit-names") || hasCap("draft/no-implicit-names") || hasCap("no-implicit-names"))
                && namesRequested.add(casefold(chan))
            ) {
                sendBackground("NAMES $chan")
            }

            // IRCv3 chathistory: request recent messages when we (re)join. Only
            // "draft/chathistory" is requested, as the unratified spec requires; the bare
            // name is checked too, for when it's ratified.
            //
            // Skip when chanHist is true: a JOIN arriving as part of buffer playback
            // represents our PRIOR session, not the current one. Firing CHATHISTORY
            // LATEST against it re-requests history we're already in the middle of
            // receiving — same rationale as the znc.in/playback guard below.
            if (nickEquals(nick, currentNick)
                && config.capPrefs.draftChathistory
                && hasChathistoryCap()
                && !chanHist
                && historyRequested.add(casefold(chan))
            ) {
                val lim = clampHistoryLimit(config.historyLimit.coerceIn(0, 500))
                if (lim > 0) {
                    send(IrcEvent.JoinHistoryWanted(chan, lim))
                    // Long enough to cover the wait for the buffer's saved log.
                    historyExpectUntil[casefold(chan)] = monotonicMs() + 20_000L
                }
            }

            // The member WHO that fills in hosts, accounts and away state is sent by the
            // ViewModel once the member list is in, so it can skip large channels.
        }
    }
}

internal suspend fun IrcClient.onPart(
    out: ProducerScope<IrcEvent>,
    msg: IrcMessage,
    irc: IrcSession,
    serverTimeMs: Long?,
    playbackHistory: Boolean,
    nowMs: Long,
) {
    with(out) {
        val nick = msg.prefixNick() ?: return

        // Most servers send:  PART <channel>[,<channel>...] [:reason]
        // But some bouncers/bridges send malformed variants
        // where the channel list lands in the trailing field (with no params).
        // Accept both so we still update nicklists.

        val trailing0 = msg.trailing?.trim()
        val chanRaw = when {
            msg.params.isNotEmpty() -> msg.params[0]
            // Only treat trailing as channel list if it's a single token and looks like a channel.
            trailing0 != null && !trailing0.contains(' ') && (trailing0.startsWith('#') || trailing0.startsWith('&')) -> trailing0
            else -> return
        }

        // PART may include a comma-separated list (PART #a,#b :reason). Emit one event per channel.
        val chans = chanRaw
            .split(',')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .ifEmpty { listOf(chanRaw) }

        val userHost = msg.prefix?.substringAfter('!', missingDelimiterValue = "")
            ?.takeIf { it.isNotBlank() }
        // Reason can be the IRC trailing parameter, or a second param without ':'
        // e.g. "PART #chan goodbye".
        val reason = when {
            msg.params.size >= 2 && msg.trailing == null -> msg.params[1]
            // If we had to read the channel from trailing (malformed form), don't reuse it as reason.
            msg.params.isEmpty() -> null
            else -> msg.trailing
        }

        for (chan in chans) {
            val chanHist = playbackHistory || isHeuristicHistory(chan, serverTimeMs, nowMs)
            send(
                IrcEvent.Parted(
                    channel = chan,
                    nick = nick,
                    userHost = userHost,
                    reason = reason,
                    timeMs = serverTimeMs,
                    isHistory = chanHist
                )
            )
            if (nickEquals(nick, currentNick) && !chanHist) {
                joinedChannelCases.remove(casefold(chan))
                // A rejoin fetches what was missed while away.
                historyRequested.remove(casefold(chan))
            }
        }
    }
}

internal suspend fun IrcClient.onKick(
    out: ProducerScope<IrcEvent>,
    msg: IrcMessage,
    irc: IrcSession,
    serverTimeMs: Long?,
    playbackHistory: Boolean,
    nowMs: Long,
) {
    with(out) {
        val kicker = msg.prefixNick() ?: return
        val kickerHost = msg.prefix?.substringAfter('!', missingDelimiterValue = "")
            ?.takeIf { it.isNotBlank() }
        val chan = msg.params.getOrNull(0) ?: return
        // KICK is "<channel> <user> [<comment>]". The comment is normally the
        // trailing parameter, but a server may send the user itself as
        // the trailing parameter when there's no comment (KICK #chan :user).
        val victim = msg.params.getOrNull(1) ?: msg.trailing ?: return
        val reason = msg.params.getOrNull(2) ?: if (msg.params.size >= 2) msg.trailing else null
        val chanHist = playbackHistory || isHeuristicHistory(chan, serverTimeMs, nowMs)
        send(
            IrcEvent.Kicked(
                channel = chan,
                victim = victim,
                byNick = kicker,
                byHost = kickerHost,
                reason = reason,
                timeMs = serverTimeMs,
                isHistory = chanHist
            )
        )
        if (nickEquals(victim, currentNick) && !chanHist) {
            joinedChannelCases.remove(casefold(chan))
            historyRequested.remove(casefold(chan))
        }
    }
}

internal suspend fun IrcClient.onTopic(
    out: ProducerScope<IrcEvent>,
    msg: IrcMessage,
    irc: IrcSession,
    serverTimeMs: Long?,
    playbackHistory: Boolean,
    nowMs: Long,
) {
    with(out) {
        val chan = msg.params.firstOrNull() ?: return
        val topic = msg.trailing ?: msg.params.getOrNull(1)
        val setter = msg.prefixNick()
        send(IrcEvent.Topic(chan, topic, setter = setter, timeMs = serverTimeMs, isHistory = (playbackHistory || isHeuristicHistory(chan, serverTimeMs, nowMs)),
            replayed = isReplayedLine(msg.tags)))
    }
}

/** The user modes [current], letters in order, after the change [modes], such as "+x-w". */
internal fun withUserModes(current: String, modes: String): String {
    val letters = current.toCollection(mutableSetOf())
    var adding = true
    for (ch in modes) when {
        ch == '+' -> adding = true
        ch == '-' -> adding = false
        ch.isLetter() -> if (adding) letters += ch else letters -= ch
    }
    return letters.sorted().joinToString("")
}

internal suspend fun IrcClient.onMode(
    out: ProducerScope<IrcEvent>,
    msg: IrcMessage,
    irc: IrcSession,
    serverTimeMs: Long?,
    playbackHistory: Boolean,
    nowMs: Long,
) {
    with(out) {
        val rawTarget = msg.params.getOrNull(0) ?: return
        val target = normalizeMsgTarget(rawTarget)
        if (!isChannelName(target)) {
            // User MODE change (target is a nick, not a channel).
            // Detect +o/+O on our own nick - covers auto-oper via services,
            // not just explicit /OPER (which triggers 381 RPL_YOUREOPER).
            if (nickEquals(target, currentNick)) {
                // Servers send the modes as the trailing parameter, :me!u@h MODE me :+iw, and a
                // snomask after +s as another, :me!u@h MODE me +s :+cF.
                val words = (msg.params.drop(1) + listOfNotNull(msg.trailing)).filter { it.isNotBlank() }
                val modeStr = words.firstOrNull() ?: ""
                val before = userModes
                userModes = withUserModes(before, modeStr)
                val now = if (userModes.isEmpty()) tr(R.string.core_your_modes_none) else "+$userModes"
                val change = words.joinToString(" ")
                val setter = msg.prefixNick()
                val byOther = msg.prefix?.contains('!') == true && setter != null && !nickEquals(setter, currentNick)
                val text = when {
                    byOther -> tr(R.string.core_your_mode_change_by, setter!!, change, now)
                    // All of them at once, as the server or a bouncer says after connecting.
                    before.isEmpty() && '-' !in modeStr && words.size == 1 -> tr(R.string.core_your_modes, now)
                    else -> tr(R.string.core_your_mode_change, change, now)
                }
                if (modeStr.isNotEmpty()) send(IrcEvent.ServerText(text, code = "MODE"))
                var adding = true
                for (ch in modeStr) {
                    when (ch) {
                        '+' -> adding = true
                        '-' -> adding = false
                        'o', 'O' -> {
                            if (adding) {
                                send(IrcEvent.YoureOper(tr(R.string.core_youre_oper)))
                            } else {
                                send(IrcEvent.YoureDeOpered)
                            }
                        }
                    }
                }
            }
            return
        }

        val modeParams = msg.params + listOfNotNull(msg.trailing)
        val modeStr = modeParams.getOrNull(1) ?: return
        val args = modeParams.drop(2)

        // The server giving ops or voice back after ircu's "Registered" rejoin: they kept them.
        if (!playbackHistory && msg.prefix?.contains('!') != true && args.isNotEmpty() &&
            modeStr.all { it in "+ov" } && args.all { rejoinedAfterRegistered(it) }
        ) return

        val isHistoryMode = playbackHistory || isHeuristicHistory(target, serverTimeMs, nowMs)

        // Update nick prefixes for rank modes (op/voice/etc).
        parseChannelUserModes(target, modeStr, args).forEach { (nick, prefix, adding) ->
            send(IrcEvent.ChannelUserMode(target, nick, prefix, adding, timeMs = serverTimeMs, isHistory = isHistoryMode, byNick = msg.prefixNick()))
        }
        send(IrcEvent.ChannelModeChanges(
            target, msg.prefixNick(), (listOf(modeStr) + args).joinToString(" "),
            parseModeChanges(modeStr, args), isHistory = isHistoryMode,
        ))

        // Surface the simple-mode delta so the ViewModel can keep the channel's
        // stored mode string current (drives the Channel Tools toggles).
        if (!isHistoryMode) {
            send(IrcEvent.ChannelModeChanged(target, modeStr))
        }

        // Also surface the mode change as a readable line in the channel buffer.
        val setter = msg.prefixNick() ?: (msg.prefix ?: "server")
        val extra = if (args.isEmpty()) "" else " " + args.joinToString(" ")
        send(IrcEvent.ChannelModeLine(target, "*** " + tr(R.string.core_sets_mode, setter, modeStr, extra), timeMs = serverTimeMs, isHistory = isHistoryMode))
    }
}

internal suspend fun IrcClient.onInvite(
    out: ProducerScope<IrcEvent>,
    msg: IrcMessage,
    irc: IrcSession,
    serverTimeMs: Long?,
    playbackHistory: Boolean,
    nowMs: Long,
) {
    with(out) {
        // :inviter INVITE targetNick #channel
        val from = msg.prefixNick() ?: return
        val targetNick = msg.params.getOrNull(0) ?: return
        val channel = msg.trailing ?: msg.params.getOrNull(1) ?: return
        if (nickEquals(targetNick, currentNick)) {
            // This invite is for us.
            send(IrcEvent.InviteReceived(from, channel, timeMs = serverTimeMs, isHistory = isReplayedLine(msg.tags), msgId = msg.tags["msgid"]?.takeIf { it.isNotBlank() }))
        } else if (irc.hasCap("invite-notify")) {
            // IRCv3 invite-notify: server broadcasts invites to others in shared channels.
            // Surface as a status line in the channel buffer (and server buffer as fallback).
            val bufTarget = if (isChannelName(channel)) channel else "*server*"
            send(IrcEvent.ServerText(
                "*** " + tr(R.string.core_invited_to, from, targetNick, channel),
                code = "INVITE",
                bufferName = bufTarget
            ))
        }
    }
}

internal suspend fun IrcClient.onRename(
    out: ProducerScope<IrcEvent>,
    msg: IrcMessage,
    irc: IrcSession,
    serverTimeMs: Long?,
    playbackHistory: Boolean,
    nowMs: Long,
) {
    with(out) {
        if (!config.capPrefs.channelRename) return
        val oldName = msg.params.getOrNull(0) ?: return
        val newName = msg.params.getOrNull(1) ?: return
        send(IrcEvent.ChannelRenamed(oldName = oldName, newName = newName, timeMs = serverTimeMs))
        // Also emit a status line so the rename appears in the buffer history.
        val reason = msg.trailing ?: msg.params.getOrNull(2)
        val text = if (reason.isNullOrBlank()) tr(R.string.core_channel_renamed, oldName, newName)
                  else tr(R.string.core_channel_renamed_reason, oldName, newName, reason)
        send(IrcEvent.ServerText(text, code = "RENAME"))
    }
}
