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

import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heidrun.IrcViewModel.IrcUri
import fail.terrible.dev.heidrun.data.AutoJoinChannel
import fail.terrible.dev.heidrun.data.NetworkProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.format.DateTimeFormatter

internal fun IrcViewModel.launchExpandedNetworkIdsSync() {
    viewModelScope.launch {
        _collapsedNetworkIds.collect { ids ->
            _state.update { it.copy(collapsedNetworkIds = ids) }
        }
    }
}

/**
 * Parse irc://, ircs:// and irc+ssl:// URIs into an [IrcUri]:
 *   irc://host/channel            plain, port 6667
 *   irc://host:+6697/channel      TLS via +port
 *   ircs:// or irc+ssl://host/... TLS via scheme
 *   irc://host/#channel           # recovered from the fragment
 *   irc://host/%23channel         percent-encoded
 *   irc://host/chan?key=secret    channel key
 *   irc://host/nick,isnick        a private conversation with nick
 * Flags after the target (isnick, ischannel, needkey, needpass, isserver) are read as flags, never
 * as channel names.
 */
internal fun IrcViewModel.parseIrcUri(raw: String): IrcUri? {
    // Detect the +port TLS flag before Uri.parse() silently drops the '+'.
    val plusPortTls = Regex("""://[^/]*:\+\d+""").containsMatchIn(raw)
    // Normalise +port → plain port so android.net.Uri can parse correctly.
    val normalised = raw.replace(Regex("""(://[^/]*):(\+)(\d+)"""), "$1:$3")

    val uri = Uri.parse(normalised) ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "irc" && scheme != "ircs" && scheme != "irc+ssl") return null

    val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
    val useTls = scheme == "ircs" || scheme == "irc+ssl" || plusPortTls
    val port = uri.port.takeIf { it in 1..65535 } ?: if (useTls) 6697 else 6667

    // Channel in path segments (irc://host/channel or irc://host/%23channel).
    // If '#' was unencoded, android.net.Uri puts it in the fragment instead, with any ?key= too.
    val fragment = uri.fragment?.takeIf { it.isNotBlank() }
    val fragmentQuery = fragment?.substringAfter('?', "")?.split('&')?.associate {
        it.substringBefore('=').lowercase() to Uri.decode(it.substringAfter('=', ""))
    }.orEmpty()
    val rawChannel = uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
        ?: fragment?.substringBefore('?')?.takeIf { it.isNotBlank() }

    val urlFlags = setOf("isnick", "ischannel", "needkey", "needpass", "isserver")
    val pieces = rawChannel?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    val flags = pieces.filter { it.lowercase() in urlFlags }.map { it.lowercase() }.toSet()
    // A link is decoded, so %20 or %0A could put a space or line break in a name: drop those.
    val targets = pieces.filterNot { it.lowercase() in urlFlags }.filter { isIrcName(it) }
    val nick = targets.firstOrNull()?.takeIf { "isnick" in flags }
    val channels = if (nick != null) emptyList()
        else targets.map { ch -> if (ch[0] in LIKELY_CHANNEL_PREFIXES) ch else "#$ch" }

    val channelKey = (uri.getQueryParameter("key") ?: uri.getQueryParameter("pass")
        ?: fragmentQuery["key"] ?: fragmentQuery["pass"])?.takeIf { isLinkKey(it) }
    val serverPassword = uri.userInfo?.split(":", limit = 2)?.getOrNull(1)
        ?.takeIf { it.isNotEmpty() }

    return IrcUri(host, port, useTls, channels, channelKey, serverPassword, nick)
}

/**
 * An IRC link from another app or a web page: asks first, when the setting is on, before it
 * connects to or joins on a network already saved (a web page could otherwise put you in a
 * channel unasked). A new server opens the network editor to review either way.
 */
internal fun IrcViewModel.askIrcUri(ircUri: IrcViewModel.IrcUri) {
    val st = _state.value
    val existing = st.networks.firstOrNull { it.host.equals(ircUri.host, ignoreCase = true) }
    if (!st.settings.confirmIrcLinks || existing == null) {
        handleIrcUri(ircUri)
        return
    }
    pendingIrcLink = ircUri
    val prompt = if (ircUri.nick != null) appContext.getString(R.string.irc_link_query, ircUri.nick, existing.name)
        else if (ircUri.channels.isEmpty()) appContext.getString(R.string.irc_link_connect, existing.name)
        else appContext.getString(R.string.irc_link_join, ircUri.channels.joinToString(", "), existing.name)
    _state.update { it.copy(ircLinkPrompt = prompt) }
}

/** The answer to [askIrcUri]. */
fun IrcViewModel.answerIrcLink(open: Boolean) {
    val link = pendingIrcLink
    pendingIrcLink = null
    _state.update { it.copy(ircLinkPrompt = null) }
    if (open && link != null) handleIrcUri(link)
}

/**
 * Open the network matching an IRC URI: an exact host, port and TLS match, else a host match,
 * else a new pre-filled profile opened in the editor with the URI's channels in its auto-join.
 * A matched network connects if needed, joins the URI's channels and opens the first.
 */
internal fun IrcViewModel.handleIrcUri(ircUri: IrcUri) {
    viewModelScope.launch {
        val st = _state.value

        // Inherit the nick from an existing network, or fall back to app default.
        val defaultNick = st.networks.firstOrNull()?.nick
            ?: st.myNick.takeIf { it != "me" }
            ?: "HeidrunUser"

        val existing = st.networks.firstOrNull { n ->
            n.host.equals(ircUri.host, ignoreCase = true) &&
            n.port == ircUri.port &&
            n.useTls == ircUri.useTls
        } ?: st.networks.firstOrNull { n ->
            n.host.equals(ircUri.host, ignoreCase = true)
        }

        val newAutoJoin = ircUri.channels.map { ch ->
            AutoJoinChannel(ch, ircUri.channelKey)
        }

        if (existing != null) {
            val netId = existing.id
            setActiveNetwork(netId)
            val rt = runtimes[netId]
            if (rt != null && rt.client.registered && hasLiveConnection(netId)) {
                for (c in newAutoJoin) {
                    rt.pendingUserJoinSwitch.add(casefoldText(netId, c.channel))
                    rt.client.sendRaw(if (c.key.isNullOrBlank()) "JOIN ${c.channel}" else "JOIN ${c.channel} ${c.key}")
                }
            } else {
                if (newAutoJoin.isNotEmpty()) {
                    pendingUriJoins.merge(netId, newAutoJoin) { old, add ->
                        (old + add).distinctBy { casefoldText(netId, it.channel) }
                    }
                }
                connectNetwork(netId)
            }
            if (ircUri.nick != null) {
                openBuffer(resolveBufferKey(netId, ircUri.nick))
            } else if (ircUri.channels.isNotEmpty()) {
                openBuffer(resolveBufferKey(netId, ircUri.channels.first()), switchToChat = true, joining = true)
            } else {
                backToChat()
            }
        } else {
            // New server - pre-fill from URI and open the edit screen for review.
            val n = NetworkProfile(
                id = "net_" + java.util.UUID.randomUUID().toString().replace("-", ""),
                name = ircUri.host,
                host = ircUri.host,
                port = ircUri.port,
                useTls = ircUri.useTls,
                allowInvalidCerts = false,
                nick = defaultNick,
                altNick = "${defaultNick}_",
                username = defaultNick.lowercase(),
                realname = "Heidrun IRC for Android",
                serverPassword = ircUri.serverPassword,
                saslEnabled = false,
                saslMechanism = SaslMechanism.PLAIN,
                caps = CapPrefs(),
                autoJoin = newAutoJoin,
            )
            _state.update { st -> st.copy(
                screen = AppScreen.NETWORK_EDIT,
                editingNetwork = n,
                networkEditError = null,
            ) }
        }
    }
}

fun IrcViewModel.handleIntent(intent: Intent?) {
    if (intent == null) return

    // Text or files shared from another app, directly to a conversation or through the chooser.
    if (handleShareIntent(intent)) return

    // Started by this intent: the saved networks are still being read, and a link or a
    // notification is checked against them.
    if (!networksRead.value) {
        viewModelScope.launch {
            withTimeoutOrNull(NETWORKS_READ_WAIT_MS) { networksRead.first { it } }
            handleIntentWithNetworks(intent)
        }
        return
    }
    handleIntentWithNetworks(intent)
}

/** How long what opened Heidrun waits for the saved networks to be read. */
private const val NETWORKS_READ_WAIT_MS = 5_000L

/** [handleIntent], once the saved networks are known. */
private fun IrcViewModel.handleIntentWithNetworks(intent: Intent) {
    // Somewhere to go, such as a notification's conversation, rather than the editor Heidrun was reopening.
    if (intent.hasExtra(NotificationHelper.EXTRA_NETWORK_ID) || intent.hasExtra(NotificationHelper.EXTRA_BUFFER) ||
        intent.hasExtra(NotificationHelper.EXTRA_ACTION) || intent.action == Intent.ACTION_VIEW) reopeningEditor = false
    // Handle irc:// and ircs:// deep links before any notification extras.
    if (intent.action == Intent.ACTION_VIEW) {
        val uriString = intent.dataString
        if (!uriString.isNullOrBlank()) {
            val scheme = Uri.parse(uriString)?.scheme?.lowercase()
            if (scheme == "irc" || scheme == "ircs" || scheme == "irc+ssl") {
                parseIrcUri(uriString)?.let { askIrcUri(it) }
                return
            }
        }
    }

    // Any app can start Heidrun with these, so only an IRC name opens a conversation, and only on
    // a network that's here: a notification can outlast its network.
    val netId = intent.getStringExtra(NotificationHelper.EXTRA_NETWORK_ID)
        ?.takeIf { id -> isIrcName(id) && _state.value.networks.any { it.id == id } }
    val buf = intent.getStringExtra(NotificationHelper.EXTRA_BUFFER)?.takeIf { isIrcName(it) }
    val action = intent.getStringExtra(NotificationHelper.EXTRA_ACTION)
    val highlightMsgId = intent.getLongExtra(NotificationHelper.EXTRA_MSG_ID, -1L)
        .takeIf { it >= 0L }
    val highlightAnchor = intent.getStringExtra(NotificationHelper.EXTRA_MSG_ANCHOR)

    if (action == NotificationHelper.ACTION_OPEN_TRANSFERS) {
        if (!netId.isNullOrBlank()) setActiveNetwork(netId)
        _state.update { st -> st.copy(screen = AppScreen.TRANSFERS) }
        return
    }

    if (action == NotificationHelper.ACTION_ACCEPT_DCC && NotificationHelper.hasActionToken(appContext, intent)) {
        val from     = intent.getStringExtra(NotificationHelper.EXTRA_DCC_FROM)     ?: ""
        val filename = intent.getStringExtra(NotificationHelper.EXTRA_DCC_FILENAME) ?: ""
        val notifId  = intent.getIntExtra(NotificationHelper.EXTRA_NOTIF_ID, -1)
        if (!netId.isNullOrBlank()) setActiveNetwork(netId)
        _state.update { st -> st.copy(screen = AppScreen.TRANSFERS) }
        // Dismiss the incoming-file notification immediately so the user
        // doesn't see a stale "incoming file" banner after accepting.
        if (notifId >= 0) NotificationManagerCompat.from(appContext).cancel(notifId)
        // Find the matching pending offer and accept it automatically.
        val offer = _state.value.dccOffers.firstOrNull { o ->
            (netId.isNullOrBlank() || o.netId == netId) &&
            o.from.equals(from, ignoreCase = true) &&
            o.filename == filename
        }
        if (offer != null) acceptDcc(offer)
        return
    }

    if (netId.isNullOrBlank() && buf.isNullOrBlank()) return

    if (!netId.isNullOrBlank()) setActiveNetwork(netId)

    val key = if (!netId.isNullOrBlank() && !buf.isNullOrBlank()) resolveBufferKey(netId, buf) else null
    if (key != null) openBuffer(key) else _state.update { st -> st.copy(screen = AppScreen.CHAT) }
    if (highlightAnchor != null) {
        _state.update { st -> st.copy(
            pendingHighlightAnchor = highlightAnchor,
            pendingHighlightSetAtMs = System.currentTimeMillis(),
            pendingHighlightBufferKey = key,
        ) }
    } else if (highlightMsgId != null) {
        // old notifications stored a Long id, keep compat for stale notifs
        _state.update { st -> st.copy(
            pendingHighlightAnchor = "uiid:$highlightMsgId",
            pendingHighlightSetAtMs = System.currentTimeMillis(),
            pendingHighlightBufferKey = key,
        ) }
    }
}

/** The buffer key for [bufferName] on [netId], matching an existing buffer under CASEMAPPING. */
fun IrcViewModel.bufferKeyFor(netId: String, bufferName: String): String = resolveBufferKey(netId, bufferName)

/** Called as a bubble showing [key] comes into view ([showing]) or leaves it. */
fun IrcViewModel.setBubbleShowing(key: String, showing: Boolean) {
    if (showing) {
        bubblesShowing.add(key)
        markBufferSeen(key)
        onAutoAwayInteraction()
    } else {
        bubblesShowing.remove(key)
    }
}

/**
 * Clears [key]'s unread and highlight counts without selecting it, for a conversation being
 * read outside the main window (a bubble).
 */
fun IrcViewModel.markBufferSeen(key: String) {
    _state.update { st ->
        val buf = st.buffers[key] ?: return@update st
        if (buf.unread == 0 && buf.highlights == 0) st
        else st.copy(buffers = st.buffers + (key to buf.copy(unread = 0, highlights = 0)))
    }
}

/**
 * Opens [key]. [sound]: whether going there sounds; connecting opens the server's by itself.
 * [joining]: a channel being joined, whose join sounds instead of its opening.
 */
internal fun IrcViewModel.openBuffer(key: String, switchToChat: Boolean, sound: Boolean = true, joining: Boolean = false) {
    if (sound && switchToChat && key != _state.value.selectedBuffer) {
        if (key in _state.value.buffers) playAppSound(AppSound.SWITCHED)
        else if (!joining) playAppSound(AppSound.BUFFER_OPENED)
    }
    ensureBuffer(key)
    val (netId, bufName) = splitKey(key)
    // BUFFER for scripts: the user moved to another buffer.
    if (switchToChat && key != _state.value.selectedBuffer) runCatching {
        scriptEngine.dispatch("BUFFER", fail.terrible.dev.heidrun.script.EventData(network = netId, buffer = bufName))
    }

    // Opening the conversation is the user reading it, so anything pending in the
    // shade for it has served its purpose.
    notifier.cancelBuffer(netId, bufName)

    val actualConnected = runtimes[netId]?.client?.isConnectedNow() == true
    val conn0 = _state.value.connections[netId]
    if (conn0?.connected == true && !actualConnected) {
        setNetConn(netId) { it.copy(connected = false, connecting = false, status = appContext.getString(R.string.vm_status_disconnected)) }
    } else if (conn0?.connected != true && actualConnected) {
        setNetConn(netId) { it.copy(connected = true, connecting = false, registered = runtimes[netId]?.client?.registered == true, status = appContext.getString(R.string.vm_status_connected)) }
    }
    if (_state.value.activeNetworkId != netId) setActiveNetwork(netId)

    // Collect MARKREAD params here so we can fire the coroutine after _state.update returns.
    // Launching inside update {} is wrong: the CAS loop can retry, sending MARKREAD multiple times.
    var markReadNet: String? = null
    var markReadName: String? = null
    var markReadTs: String? = null

    // One atomic update: stamp leaving buffer, anchor separator, switch buffer, clear badge.
    _state.update { st ->
        // Stamp the leaving buffer so new messages appear after the separator on return.
        val leaving = st.selectedBuffer
        var buffers = st.buffers
        if (leaving.isNotBlank() && leaving != key) {
            val leavingBuf = buffers[leaving]
            if (leavingBuf != null) {
                val lastMsg = leavingBuf.messages.lastOrNull()
                if (lastMsg != null) {
                    // Here, every line shown is read, Heidrun's own too.
                    val ts = markReadStamp(lastMsg.timeMs + 1L)
                    buffers = buffers + (leaving to leavingBuf.copy(lastReadTimestamp = ts))

                    // The server is told the time of the last message it sent, exactly, as the
                    // spec asks: a line of Heidrun's own has only the phone's clock. Only when
                    // it's later than the server has, as the marker only goes forward.
                    val (leavingNet, leavingName) = splitKey(leaving)
                    val rt = runtimes[leavingNet]
                    val lastReal = leavingBuf.messages.lastOrNull { it.from != null }
                    if (rt != null && rt.client.hasReadMarkerCap() && lastReal != null &&
                        lastReal.timeMs > (markReadSentMs[leaving] ?: Long.MIN_VALUE)) {
                        markReadNet = leavingNet
                        markReadName = leavingName
                        markReadTs = markReadStamp(lastReal.timeMs)
                    }
                }
            }
        }

        // Anchor a read marker if there isn't one yet, so the separator shows in the right place.
        val openingBuf = buffers[key]
        if (openingBuf != null && openingBuf.lastReadTimestamp == null && openingBuf.unread > 0) {
            val msgs = openingBuf.messages
            val firstUnreadPos = msgs.size - openingBuf.unread
            val anchorMs = if (firstUnreadPos > 0) msgs[firstUnreadPos - 1].timeMs + 1L else 0L
            val anchorTs = java.time.Instant.ofEpochMilli(anchorMs).toString()
            buffers = buffers + (key to openingBuf.copy(lastReadTimestamp = anchorTs))
        }

        val afterOpen = buffers[key]
        if (afterOpen != null && (afterOpen.unread > 0 || afterOpen.highlights > 0)) {
            buffers = buffers + (key to afterOpen.copy(unread = 0, highlights = 0))
        }

        st.copy(
            buffers = buffers,
            selectedBuffer = key,
            screen = if (switchToChat) AppScreen.CHAT else st.screen,
        )
    }

    // Send MARKREAD once, after the state update has settled.
    val mrNet = markReadNet; val mrName = markReadName; val mrTs = markReadTs
    // MARKREAD targets must be a real channel or query; the server buffer ("*server*")
    // is not a valid target and draws FAIL MARKREAD INVALID_PARAMS.
    if (mrNet != null && mrName != null && !isPseudoBuffer(mrName) && !isDccChatBufferName(mrName) && mrTs != null) {
        val rt = runtimes[mrNet]
        val verb = rt?.client?.readMarkerVerb()
        if (verb != null) {
            parseMarkReadMs(mrTs)?.let { markReadSentMs.merge(resolveBufferKey(mrNet, mrName), it, ::maxOf) }
            launchLogged { rt.client.sendBackground("$verb $mrName timestamp=$mrTs") }
        }
    }
    // The read marker for the opening buffer is stamped when the user reaches the bottom, not here.
    resumeHistoryGap(key)
    // Where +AGE or +AGM was on, it's said once that messages here are no longer encrypted.
    if (switchToChat) sayEncryptionRemoved(netId, bufName)
}

/**
 * Set [UiBuffer.lastReadTimestamp] to the timestamp of the last message currently in [key],
 * then send MARKREAD to the server if the cap is available.
 * No-op if the buffer has no messages.
 */
internal fun IrcViewModel.stampReadMarker(key: String) {
    val st = _state.value
    val buf = st.buffers[key] ?: return
    // The spec requires the timestamp to "correspond to a previous message time tag", so
    // it is a message's own time, not that time nudged forward. Locally generated system
    // lines have no server timestamp to quote, so the newest real message is used.
    val lastMsg = buf.messages.lastOrNull { it.from != null } ?: buf.messages.lastOrNull() ?: return
    val ts = markReadStamp(lastMsg.timeMs)

    // The marker here only goes forward. Reading a conversation as lines come moves it already,
    // while the server hears only on leaving, so what the server holds is checked apart.
    val known = buf.lastReadTimestamp?.let { parseMarkReadMs(it) }
    if (known == null || lastMsg.timeMs > known) {
        _state.update { st -> st.copy(buffers = st.buffers + (key to buf.copy(lastReadTimestamp = ts))) }
    }
    // "The last read timestamp of a target MUST only ever increase." Sending a value at
    // or below what the server already holds makes it answer with its own stored value,
    // which is a wasted exchange that also drags the local marker backwards.
    if (lastMsg.timeMs <= (markReadSentMs[key] ?: Long.MIN_VALUE)) return
    val (netId, bufferName) = splitKey(key)
    val rt = runtimes[netId] ?: return
    val verb = rt.client.readMarkerVerb()
    if (verb != null && !isPseudoBuffer(bufferName) && !isDccChatBufferName(bufferName)) {
        markReadSentMs.merge(key, lastMsg.timeMs, ::maxOf)
        viewModelScope.launch { rt.client.sendBackground("$verb $bufferName timestamp=$ts") }
    }
}

/**
 * The server echoed a message we sent to [bufferKey]. The echo is dropped as a duplicate of
 * our local copy, but it is the only one carrying the msgid and the server's time, so give
 * them to the newest line of ours with the same content still without them. With no such
 * line the id is still recorded, so a second echo of the same message is dropped.
 */
internal fun IrcViewModel.attachEchoMsgId(bufferKey: String, text: String, isAction: Boolean, msgId: String?, myNick: String, serverMs: Long? = null) {
    val mid = msgId?.takeIf { it.isNotBlank() }
    if (mid == null && serverMs == null) return
    var sent: UiMessage? = null
    _state.update { s ->
        sent = null
        // Only a buffer that already exists: creating one here would open an empty
        // conversation for anything sent as a PRIVMSG under the hood, /ctcp included.
        val buf = s.buffers[bufferKey] ?: return@update s
        val idx = buf.messages.indexOfLast {
            (if (mid != null) it.msgId == null else it.echoedMs == null) &&
                it.isAction == isAction && echoTextMatches(it.text, text) &&
                it.from != null && sameNick(splitKey(bufferKey).first, it.from, myNick)
        }
        if (idx >= 0) {
            val old = buf.messages[idx]
            sent = old
            var newLog = buf.log.replaceAt(idx, old.copy(msgId = mid ?: old.msgId, echoedMs = serverMs ?: old.echoedMs))
            // A replay without an id has the server's time, so it's recognised by that too.
            if (serverMs != null) newLog = newLog.remembering(listOf(old.copy(timeMs = serverMs)))
            return@update s.copy(buffers = s.buffers + (bufferKey to buf.copy(log = newLog)))
        }
        if (mid == null) return@update s
        val seen = buf.log.seenIds.adding(mid)
        if (seen === buf.log.seenIds) return@update s
        s.copy(buffers = s.buffers + (bufferKey to buf.copy(log = buf.log.copy(seenIds = seen))))
    }
    sent?.let { keepEcho(bufferKey, it, mid, serverMs) }
}

/** Schedules a read receipt for query [key], replacing one already pending for it. */
internal fun IrcViewModel.sendReadReceipt(key: String) {
    if (!_state.value.settings.readReceiptsEnabled) return
    val (netId, name) = splitKey(key)
    if (name == "*server*" || isPseudoBuffer(name) || isDccChatBufferName(name)) return
    if (isChannelOnNet(netId, name)) return
    readReceiptJobs.remove(key)?.cancel()
    readReceiptJobs[key] = viewModelScope.launch {
        delay(READ_RECEIPT_DELAY_MS)
        readReceiptJobs.remove(key)
        sendReadReceiptNow(key)
    }
}

/**
 * Tells the other person in query [key] we've read up to their newest message, if it is on
 * screen now: this buffer, scrolled to its newest message, with the app in front. At most
 * once per message.
 */
internal fun IrcViewModel.sendReadReceiptNow(key: String) {
    val st = _state.value
    if (!st.settings.readReceiptsEnabled) return
    if (viewingLatestKey != key || st.selectedBuffer != key) return
    if (st.screen != AppScreen.CHAT || !AppVisibility.isForeground) return
    val (netId, name) = splitKey(key)
    val rt = runtimes[netId] ?: return
    val me = st.connections[netId]?.myNick ?: rt.myNick
    val newest = st.buffers[key]?.messages?.lastOrNull {
        it.from != null && !it.from.equals(me, ignoreCase = true) && !it.msgId.isNullOrBlank()
    } ?: return
    val id = newest.msgId ?: return
    if (readReceiptSentFor[key] == id) return
    readReceiptSentFor[key] = id
    launchLogged { rt.client.sendReadReceipt(name, id) }
}

/**
 * Ask the server for a query's read marker once per connection. draft/read-marker pushes
 * markers for channels on join, but a client has to request them for user targets.
 */
internal fun IrcViewModel.requestQueryReadMarker(netId: String, name: String) {
    val rt = runtimes[netId] ?: return
    val verb = rt.client.readMarkerVerb() ?: return
    if (name == "*server*" || isPseudoBuffer(name) || isDccChatBufferName(name)) return
    if (isChannelOnNet(netId, name)) return
    if (!rt.queryReadMarkersRequested.add(casefoldText(netId, name))) return
    launchLogged { rt.client.sendBackground("$verb $name") }
}

/**
 * Format [timeMs] the way the read-marker spec asks for: the server-time format, to
 * millisecond precision, in UTC.
 */
internal fun IrcViewModel.markReadStamp(timeMs: Long): String =
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
        .withZone(java.time.ZoneOffset.UTC)
        .format(Instant.ofEpochMilli(timeMs))

/** Parse a read-marker timestamp back to epoch millis, or null if it is "*" or malformed. */
internal fun IrcViewModel.parseMarkReadMs(ts: String): Long? =
    runCatching { Instant.parse(ts).toEpochMilli() }.getOrNull()

/**
 * Returns true when there is a live, registered IRC connection for [networkId].
 * Used by [NotificationReplyReceiver] to detect the dead-process restart case where
 * the ViewModel exists but has no active runtime, and suppress silent reply drops.
 */
fun IrcViewModel.hasLiveConnection(networkId: String): Boolean =
    runtimes[networkId]?.client?.isConnectedNow() == true

/** True when [buffer] (DCCCHAT:nick) on [networkId] has an open DCC chat. */
fun IrcViewModel.hasDccChatSession(networkId: String, buffer: String): Boolean =
    dccChatSessions.containsKey(findDccChatKey(networkId, buffer.removePrefix("DCCCHAT:")))

/**
 * Copy the notification settings that gate an alert to where the push service can
 * read them without a coroutine or a ViewModel.
 */
internal fun IrcViewModel.syncPushNotifyPolicy() {
    val st = _state.value
    runCatching {
        fail.terrible.dev.heidrun.push.PushNotifyPolicy.store(appContext, st.settings, st.networks, st.channelPrefs,
            nicks = runtimes.values.associate { it.netId to it.myNick })
    }
}

/** Your nick changed: a push for a line that a channel's filter would hide is checked for it, as it's a mention. */
internal fun IrcViewModel.tellPushMyNick() {
    if (_state.value.channelPrefs.values.any { it.lineFilters.isNotEmpty() }) syncPushNotifyPolicy()
}

/** Which run of Heidrun this is: a screen kept by [keptScreen] is reopened only in a later one. */
private val thisRun: String = java.util.UUID.randomUUID().toString()

internal const val KEPT_RUN = "run"
internal const val KEPT_SCREEN = "screen"
internal const val KEPT_NETWORK = "network"
internal const val KEPT_NEW_NETWORK = "newNetwork"
internal const val KEPT_LINKS_FILTER = "linksFilter"

/**
 * What's on screen, for the activity's saved state, so it can be reopened when Android has ended
 * Heidrun meanwhile: the screen, and the network being edited. What's typed on a screen is kept by
 * the screen itself.
 */
fun IrcViewModel.keptScreen(): android.os.Bundle {
    val st = _state.value
    return android.os.Bundle().apply {
        putString(KEPT_RUN, thisRun)
        putString(KEPT_SCREEN, st.screen.name)
        if (st.screen == AppScreen.NETWORK_EDIT) st.editingNetwork?.let { n ->
            putString(KEPT_NETWORK, n.id)
            putBoolean(KEPT_NEW_NETWORK, st.networks.none { it.id == n.id })
        }
        if (st.screen == AppScreen.LINKS) putString(KEPT_LINKS_FILTER, st.linksFilter)
    }
}

/**
 * Reopens the screen [kept] by [keptScreen] in an earlier run, as Android brings Heidrun back after
 * ending it. Within one run, what's on screen is still there, so nothing changes. The channel list
 * isn't reopened: it's the server's answer, which went with the connection.
 */
fun IrcViewModel.reopenScreen(kept: android.os.Bundle) {
    if (kept.getString(KEPT_RUN) == thisRun) return
    val screen = AppScreen.entries.firstOrNull { it.name == kept.getString(KEPT_SCREEN) } ?: return
    when (screen) {
        AppScreen.CHAT, AppScreen.LIST -> Unit
        AppScreen.NETWORK_EDIT -> {
            val id = kept.getString(KEPT_NETWORK) ?: return
            if (kept.getBoolean(KEPT_NEW_NETWORK)) {
                _state.update { it.copy(screen = AppScreen.NETWORK_EDIT, editingNetwork = newNetworkProfile(id), networkEditError = null) }
                return
            }
            // A saved network is opened once the networks are read, with its passwords. Until
            // then the first screen waits, rather than showing Networks for a moment.
            reopeningEditor = true
            viewModelScope.launch {
                try {
                    networksRead.first { it }
                    // Opening a conversation from a notification meanwhile comes first.
                    if (!openNetworkEditor(id) { reopeningEditor }) _state.update { st -> st.copy(screen = if (st.screen == AppScreen.CHAT) AppScreen.NETWORKS else st.screen) }
                } finally {
                    reopeningEditor = false
                }
            }
        }
        AppScreen.LINKS -> openLinks(kept.getString(KEPT_LINKS_FILTER).orEmpty())
        else -> _state.update { it.copy(screen = screen) }
    }
}
