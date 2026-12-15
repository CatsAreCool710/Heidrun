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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Handles one non-numeric line (PRIVMSG, NOTICE, JOIN and the rest), emitting into [out].
 * Numeric replies go through the numeric handler table instead.
 */
internal suspend fun IrcClient.handleMessageCommand(
    out: ProducerScope<IrcEvent>,
    msg: IrcMessage,
    irc: IrcSession,
    serverTimeMs: Long?,
    playbackHistory: Boolean,
    nowMs: Long,
) {
    with(out) {
        when (msg.command.uppercase(Locale.ROOT)) {
            "NICK" -> {
                val old = msg.prefixNick()
                val newNick = (msg.trailing ?: msg.params.firstOrNull())
                if (old != null && newNick != null) {
                    send(IrcEvent.NickChanged(old, newNick, timeMs = serverTimeMs, isHistory = playbackHistory, historyChannel = playbackChannelFor(msg.tags)))
                }
                // A nick change replayed from history is an old one; our nick now is unchanged.
                if (!playbackHistory && old != null && newNick != null && nickEquals(old, currentNick)) {
                    currentNick = newNick
                }
                if (!playbackHistory && old != null) regainingNick?.let { if (nickEquals(old, it)) nickFreed.trySend(Unit) }
            }

            "PRIVMSG" -> onPrivmsg(out, msg, irc, serverTimeMs, playbackHistory, nowMs)

            "NOTICE" -> onNotice(out, msg, irc, serverTimeMs, playbackHistory, nowMs)

            "JOIN" -> onJoin(out, msg, irc, serverTimeMs, playbackHistory, nowMs)

            "PART" -> onPart(out, msg, irc, serverTimeMs, playbackHistory, nowMs)

            "KICK" -> onKick(out, msg, irc, serverTimeMs, playbackHistory, nowMs)

            "QUIT" -> {
                val nick = msg.prefixNick() ?: return
                if (!playbackHistory) regainingNick?.let { if (nickEquals(nick, it)) nickFreed.trySend(Unit) }
                // A QUIT in a netsplit batch is still a quit, for the member lists; it's also kept
                // for the one line naming everyone, shown in its place if Fold netsplits is on.
                val batchId = msg.tags["batch"]
                val inSplit = batchId != null && openNetsplitBatches[batchId] == "netsplit"
                if (inSplit) netsplitBuffer.getOrPut(batchId!!) { mutableListOf() }.add(msg)
                val userHost = msg.prefix?.substringAfter('!', missingDelimiterValue = "")
                    ?.takeIf { it.isNotBlank() }
                val reason = msg.trailing ?: msg.params.getOrNull(0)
                val quit = IrcEvent.Quit(nick = nick, userHost = userHost, reason = reason, timeMs = serverTimeMs, isHistory = playbackHistory, historyChannel = playbackChannelFor(msg.tags), netsplit = inSplit)
                // ircu's login quit, which only the server sends (it puts "Quit: " before a
                // user's own): held for the rejoin that follows, and shown only if none does.
                // Elsewhere a user's own quit message can be the word alone, so it's ircu's only.
                if (reason == "Registered" && wallchops && !playbackHistory && !inSplit && userHost != null) {
                    val fold = casefold(nick)
                    val at = System.currentTimeMillis()
                    registeredQuits[fold] = at
                    launch {
                        delay(REGISTERED_REJOIN_MS)
                        if (registeredQuits.remove(fold, at)) send(quit)
                    }
                    return
                }
                send(quit)
            }

            "WALLOPS", "GLOBOPS", "LOCOPS", "OPERWALL", "SNOTICE" -> {
                val sender = msg.prefixNick() ?: (msg.prefix ?: "server")
                val txt = (msg.trailing ?: msg.params.drop(0).joinToString(" ")).let { stripIrcFormatting(it) }
                if (txt.isNotBlank()) {
                    send(IrcEvent.ServerText(tr(R.string.core_ctcp_generic_from, msg.command.uppercase(Locale.ROOT), sender, txt), code = msg.command.uppercase(Locale.ROOT)))
                }
            }

            "TOPIC" -> onTopic(out, msg, irc, serverTimeMs, playbackHistory, nowMs)

            "MODE" -> onMode(out, msg, irc, serverTimeMs, playbackHistory, nowMs)

            // IRCv3 CHGHOST: ident or hostname changed (requires chghost CAP)
            // CHGHOST is "<user> <host>"; the host is the last param, so accept it from
            // the trailing parameter too (CHGHOST user :host) instead of dropping the event.
            "CHGHOST" -> {
                val nick = msg.prefixNick() ?: return
                val newUser = msg.params.getOrNull(0) ?: return
                val newHost = msg.params.getOrNull(1) ?: msg.trailing ?: return
                noteUser(nick, newUser, newHost)
                send(IrcEvent.Chghost(nick, newUser, newHost, timeMs = serverTimeMs, isHistory = playbackHistory))
            }

            // IRCv3 ACCOUNT: services account changed (requires account-notify CAP)
            // account name is params[0]; "*" means logged out
            // account-notify carries the account as a single param; accept it from the
            // trailing parameter too (ACCOUNT :name) so it isn't misread as a logout ("*").
            "ACCOUNT" -> {
                val nick = msg.prefixNick() ?: return
                val account = msg.params.getOrNull(0) ?: msg.trailing ?: "*"
                send(IrcEvent.AccountChanged(nick, account, timeMs = serverTimeMs, isHistory = playbackHistory))
            }

            // IRCv3 SETNAME: realname changed (requires setname CAP)
            "PERSISTENCE" -> onPersistence(this@handleMessageCommand, msg)
            "SETNAME" -> {
                val nick = msg.prefixNick() ?: return
                val newRealname = msg.trailing ?: msg.params.getOrNull(0) ?: return
                send(IrcEvent.Setname(nick, newRealname, timeMs = serverTimeMs, isHistory = playbackHistory))
            }

            // INVITE: received an invite to a channel
            "INVITE" -> onInvite(out, msg, irc, serverTimeMs, playbackHistory, nowMs)

            // ERROR: fatal server message, always followed by connection close
            "ERROR" -> {
                val message = msg.trailing ?: msg.params.joinToString(" ")
                // After our own QUIT, ERROR is the server's goodbye ("Closing Link: ... (Client
                // Quit)"), not an error. Shown in its own words, and the
                // disconnect is ours, said once as Disconnected.
                if (userClosing) {
                    send(IrcEvent.ServerError(message, goodbye = true))
                    sendDisconnectedOnce(message, DisconnectCode.USER_QUIT)
                    return
                }
                send(IrcEvent.ServerError(message))
                // Emit Disconnected immediately so the reconnect loop doesn't wait for EOF.
                sendDisconnectedOnce(
                    tr(R.string.core_disconnect_server_error, message),
                    DisconnectCode.SERVER_ERROR,
                )
            }

            // AWAY: another user's away status changed (requires away-notify CAP).
            // No trailing = returned from away; trailing = new away message.
            "AWAY" -> {
                val nick = msg.prefixNick() ?: return
                if (nickEquals(nick, currentNick)) return  // skip our own reflected echo
                send(IrcEvent.AwayChanged(nick, msg.trailing ?: msg.params.getOrNull(0), timeMs = serverTimeMs))
            }

            // draft/relaymsg: relay bot forwarded a message on behalf of another user.
            // Format: ":relaybot!u@h RELAYMSG #channel relayednick :message"
            // params[0] = channel/target, params[1] = relayed nick, trailing = message text.
            // TAGMSG: message-tags-only (no body text).
            // Used for typing indicators (draft/typing), reactions, and other tag-only events.
            "TAGMSG" -> onTagmsg(out, msg, irc, serverTimeMs, playbackHistory, nowMs)

            // IRCv3 MARKREAD (draft/read-marker) and READ (soju.im/read):
            // server confirms updated read pointer for a buffer.
            // Format: MARKREAD <target> [timestamp=<ISO8601>]
            //         READ <target> timestamp=<ISO8601>   (soju.im/read)
            // draft/metadata-2 server notification:
            //   METADATA <Target> <Key> <Visibility> <Value>
            "METADATA" -> {
                val ap = msg.allParams
                val mdTarget = ap.getOrNull(0) ?: return
                val mdKey = ap.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return
                send(IrcEvent.MetadataChanged(
                    target = mdTarget,
                    key = mdKey.lowercase(Locale.ROOT),
                    visibility = ap.getOrNull(2),
                    value = ap.getOrNull(3),
                ))
            }

            // draft/account-registration server responses:
            //   REGISTER SUCCESS <account> <message>
            //   REGISTER VERIFICATION_REQUIRED <account> <message>
            //   VERIFY SUCCESS <account> <message>
            // Failures arrive as FAIL REGISTER/VERIFY <code> via standard-replies.
            "REGISTER", "VERIFY" -> {
                val stage = msg.params.getOrNull(0) ?: return
                val account = msg.params.getOrNull(1)?.takeIf { it.isNotBlank() && it != "*" }
                val message = msg.allParams.getOrNull(2)?.takeIf { it.isNotBlank() }
                val line = when (stage.uppercase(Locale.ROOT)) {
                    "SUCCESS" -> {
                        pendingVerifyAccount = null
                        val who = account ?: currentNick
                        val done = if (msg.command == "VERIFY") tr(R.string.core_account_verified, who)
                                   else tr(R.string.core_account_registered, who)
                        "*** " + done + (message?.let { " ($it)" } ?: "")
                    }
                    "VERIFICATION_REQUIRED" -> {
                        pendingVerifyAccount = account
                        "*** " + tr(R.string.core_verification_required, account ?: currentNick, message ?: tr(R.string.core_check_your_email))
                    }
                    else -> "*** ${msg.command} $stage ${account ?: ""} ${message ?: ""}".trimEnd()
                }
                send(IrcEvent.ServerText(line, code = msg.command))
                send(IrcEvent.AccountRegUpdate(
                    command = msg.command,
                    stage = stage.uppercase(Locale.ROOT),
                    account = account,
                    message = message,
                ))
            }

            // IRCv3 draft/message-redaction: a message was deleted.
            // Format: :nick!u@h REDACT <target> <msgid> [:reason]
            "REDACT" -> {
                val ap = msg.allParams
                val rawTarget = ap.getOrNull(0) ?: return
                val redactId = ap.getOrNull(1) ?: return
                val reason = ap.getOrNull(2)?.takeIf { it.isNotBlank() }
                val fromNick = msg.prefixNick() ?: (msg.prefix ?: "?")
                // As with PRIVMSG and TAGMSG, one in a private conversation names whoever
                // received it: someone else's deletion is addressed to us, so report the
                // conversation with them, or the message stays and a buffer for our nick opens.
                val convo = normalizeMsgTarget(rawTarget)
                val target = when {
                    isChannelName(convo) -> convo
                    nickEquals(fromNick, currentNick) -> convo
                    msg.prefixNick() == null -> convo
                    else -> fromNick
                }
                send(IrcEvent.MessageRedacted(
                    fromNick = fromNick,
                    target = target,
                    msgId = redactId,
                    reason = reason,
                    timeMs = serverTimeMs,
                    isHistory = isReplayedLine(msg.tags),
                ))
            }

            // soju.im/client-cert: the echo of a CREATE or DELETE we sent, and LIST's entries,
            // <fingerprint> [name=… time=… ip=…]; failures arrive as FAIL CLIENTCERT.
            "CLIENTCERT" -> {
                val ap = msg.allParams
                when (ap.getOrNull(0)?.uppercase(Locale.ROOT)) {
                    "CREATE" -> send(IrcEvent.ServerText(tr(R.string.core_clientcert_created), code = "CLIENTCERT"))
                    "DELETE" -> send(IrcEvent.ServerText(tr(R.string.core_clientcert_deleted), code = "CLIENTCERT"))
                    "LIST" -> {
                        val fp = ap.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return
                        val meta = clientCertDetails(ap.drop(2))
                        msg.tags["batch"]?.let { b -> clientCertBatches[b]?.let { n -> clientCertBatches[b] = n + 1 } }
                        var line = tr(R.string.core_clientcert_entry, meta["name"]?.takeIf { it.isNotBlank() } ?: "?", fp)
                        meta["time"]?.takeIf { it.isNotBlank() }?.let { line += " " + tr(R.string.core_clientcert_added, it.replace('T', ' ').take(16)) }
                        meta["ip"]?.takeIf { it.isNotBlank() }?.let { line += " " + tr(R.string.core_clientcert_from, it) }
                        send(IrcEvent.ServerText(line, code = "CLIENTCERT"))
                    }
                }
            }
            // Server confirmation of a subscription change.
            // Format: WEBPUSH REGISTER <endpoint> | WEBPUSH UNREGISTER <endpoint>
            "WEBPUSH" -> {
                val ap = msg.allParams
                val sub = ap.getOrNull(0)?.uppercase(Locale.ROOT) ?: return
                val wpEndpoint = ap.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return
                when (sub) {
                    "REGISTER" -> send(IrcEvent.WebPushRegistered(wpEndpoint))
                    "UNREGISTER" -> send(IrcEvent.WebPushUnregistered(wpEndpoint))
                }
            }

            // CHATHISTORY TARGETS reply: one line per buffer the server stores
            // history for, delivered inside a draft/chathistory-targets batch.
            // Format: CHATHISTORY TARGETS <target> <timestamp>
            "CHATHISTORY" -> {
                val ap = msg.allParams
                if (!ap.getOrNull(0).equals("TARGETS", ignoreCase = true)) return
                val histTarget = ap.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return
                val histTs = ap.getOrNull(2)
                    ?.removePrefix("timestamp=")
                    ?.takeIf { it.isNotBlank() } ?: return
                send(IrcEvent.HistoryTarget(target = histTarget, timestamp = histTs))
            }

            "MARKREAD", "READ" -> {
                val target = msg.params.getOrNull(0) ?: return
                val tsParam = (msg.params.drop(1) + listOfNotNull(msg.trailing))
                    .firstOrNull { it.startsWith("timestamp=") }
                    ?.removePrefix("timestamp=")
                if (tsParam != null) {
                    send(IrcEvent.ReadMarker(target = target, timestamp = tsParam))
                }
            }

            // soju/pounce BOUNCER sub-protocol: upstream network info
            "BOUNCER" -> {
                val subCmd = msg.params.getOrNull(0)?.uppercase(Locale.ROOT) ?: return
                when (subCmd) {
                    "NETWORK" -> {
                        // BOUNCER NETWORK <id> <attrs> | BOUNCER NETWORK <id> *
                        // Per the soju.im/bouncer-networks spec, <attrs> is a single field of
                        // semicolon-separated key=value pairs (message-tag escaping rules apply
                        // to each value) NOT space-separated tokens.
                        val networkId = msg.params.getOrNull(1) ?: return
                        val attrTokens = (msg.params.drop(2) + listOfNotNull(msg.trailing))
                            .flatMap { it.split(';') }
                        send(parseBouncerNetworkAttrs(networkId, attrTokens))
                    }
                    // BOUNCER ADDNETWORK / DELNETWORK / CHANGENETWORK <netid>: the command worked.
                    "ADDNETWORK", "DELNETWORK", "CHANGENETWORK" -> {
                        val networkId = msg.allParams.getOrNull(1)?.takeIf { it.isNotBlank() }
                        val text = "BOUNCER $subCmd${networkId?.let { " $it" } ?: ""}"
                        send(IrcEvent.ServerText(text, code = "BOUNCER"))
                        send(IrcEvent.BouncerCommandResult(subCmd, networkId, failed = false))
                    }
                    "ERROR" -> {
                        val detail = msg.params.drop(1).joinToString(" ") + (msg.trailing?.let { " :$it" } ?: "")
                        send(IrcEvent.Error(tr(R.string.core_bouncer_error, detail)))
                    }
                }
            }

            // draft/channel-rename: server renamed a channel we're in.
            // Format: RENAME <old> <new> [:<reason>]
            // The client must update its buffer key and membership records.
            "RENAME" -> onRename(out, msg, irc, serverTimeMs, playbackHistory, nowMs)

            // standard-replies: FAIL/WARN/NOTE <command> <code> [<context>...]
            // :<description>.
            "FAIL", "WARN", "NOTE" -> {
                val srCmd = msg.params.getOrNull(0) ?: "?"
                val srCode = msg.params.getOrNull(1) ?: "?"
                // <command> <code> [<context>...] <description>: the description is the last
                // parameter, with its colon or, when it's one word, without; context is between.
                val ap = msg.allParams
                val contextTokens = if (ap.size > 3) ap.subList(2, ap.size - 1) else emptyList()
                val srDesc = ap.drop(2).lastOrNull() ?: "?"
                if (msg.command == "FAIL" && handleSojuFail(out, msg, srCmd, srCode, contextTokens, srDesc)) return
                // soju.im/webpush echoes the push endpoint back as a context token.
                if (srCmd.equals("WEBPUSH", true)) {
                    if (msg.command == "FAIL") {
                        send(IrcEvent.WebPushFailed(
                            subcommand = contextTokens.firstOrNull() ?: "?",
                            code = srCode,
                            message = srDesc,
                        ))
                    } else {
                        send(IrcEvent.ServerText(
                            "${msg.command} WEBPUSH $srCode: $srDesc", code = msg.command))
                    }
                    return
                }
                val srContextStr = if (contextTokens.isNotEmpty()) " [${contextTokens.joinToString(" ")}]" else ""
                val srText = "${msg.command} $srCmd $srCode$srContextStr: $srDesc"
                // draft/account-registration failures: append an actionable hint so the
                // user knows what to do next instead of just seeing the raw code.
                val srHint = if (msg.command == "FAIL" && (srCmd == "REGISTER" || srCmd == "VERIFY")) {
                    when (srCode) {
                        "ACCOUNT_EXISTS" -> " " + tr(R.string.core_reg_hint_account_exists)
                        "WEAK_PASSWORD", "UNACCEPTABLE_PASSWORD" -> " " + tr(R.string.core_reg_hint_weak_password)
                        "INVALID_EMAIL", "UNACCEPTABLE_EMAIL" -> " " + tr(R.string.core_reg_hint_invalid_email)
                        "INVALID_CODE" -> " " + tr(R.string.core_reg_hint_invalid_code)
                        "COMPLETE_CONNECTION_REQUIRED" -> " " + tr(R.string.core_reg_hint_not_connected)
                        "TEMPORARILY_UNAVAILABLE" -> " " + tr(R.string.core_reg_hint_temp_unavailable)
                        else -> ""
                    }
                } else ""
                if (msg.command == "FAIL") send(IrcEvent.Error(srText + srHint))
                else send(IrcEvent.ServerText(srText, code = msg.command))
                // A rejected multiline BATCH never landed. The FAIL carries no batch id, so
                // it answers the batch with its label, or else the oldest one outstanding.
                if (msg.command == "FAIL" && srCmd.equals("BATCH", true) &&
                    srCode.uppercase(Locale.ROOT).startsWith("MULTILINE_")
                ) {
                    val failed = takeAnsweredSend(msg.tags) { it.multiline }
                    send(IrcEvent.MultilineSendFailed(
                        failed?.target ?: lastMultilineTarget,
                        srCode,
                        srDesc,
                        sendIds = listOfNotNull(failed?.id),
                    ))
                }
                // A rejected CHATHISTORY gets no reply batch, so close the request here
                // rather than waiting for its watchdog. The target is the second context
                // item, after the subcommand, for every code that names one; INVALID_PARAMS
                // carries none.
                if (msg.command == "FAIL" && srCmd.equals("CHATHISTORY", true)) {
                    val code = srCode.uppercase(Locale.ROOT)
                    // FAIL <command> <code> <the_given_command> [<the_given_target>] :<desc>
                    val target = if (code == "INVALID_PARAMS") null else contextTokens.getOrNull(1)
                    // The server does not take the reference type we used, so record it and
                    // let the next request fall through to the other one.
                    if (code == "INVALID_MSGREFTYPE") {
                        lastHistoryRefType?.let { bad -> refusedRefTypes = refusedRefTypes + bad }
                    }
                    send(IrcEvent.HistoryRequestFailed(target, code, srDesc, label = msg.tags["label"]))
                }
                // Feed account-registration failures to the guided dialog too, so it
                // can show the error inline instead of only in the server buffer.
                if (msg.command == "FAIL" && (srCmd == "REGISTER" || srCmd == "VERIFY")) {
                    send(IrcEvent.AccountRegUpdate(
                        command = srCmd,
                        stage = "FAIL:$srCode",
                        account = null,
                        message = (srDesc + srHint).trim(),
                    ))
                }
            }

        }
    }
}

/**
 * A CLIENTCERT LIST entry's details, from the parameters after its fingerprint. soju sends them
 * as one parameter, name=…;time=…;ip=…, each value escaped as a tag value is (a space as \s);
 * the spec shows them as separate parameters. Either is read.
 */
internal fun clientCertDetails(params: List<String>): Map<String, String> =
    params.flatMap { it.split(';') }
        .mapNotNull { kv -> kv.split('=', limit = 2).takeIf { it.size == 2 && it[0].isNotEmpty() }?.let { it[0] to unescapeIrcTagValue(it[1]) } }
        .toMap()
