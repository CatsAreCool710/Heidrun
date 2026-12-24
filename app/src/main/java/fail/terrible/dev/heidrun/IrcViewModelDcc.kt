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

import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heidrun.IrcViewModel.DccChatSession
import fail.terrible.dev.heidrun.IrcViewModel.DccSendPick
import fail.terrible.dev.heidrun.IrcViewModel.LiveOutgoingSend
import fail.terrible.dev.heidrun.IrcViewModel.PendingPassiveDccSend
import fail.terrible.dev.heidrun.IrcViewModel.PreparedDccSend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.OutputStreamWriter
import java.net.Socket
import kotlin.random.Random
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.first

internal fun IrcViewModel.doAcceptDccCommon(offer: DccOffer, resumeFrom: PartialTransfer?) {
    val st = _state.value

    // DCC off: nothing is fetched, as for a chat; the offer waits until it's turned on.
    if (!st.settings.dccEnabled) {
        append(serverKey(offer.netId.ifBlank { st.activeNetworkId ?: "" }), from = null,
            text = "*** " + appContext.getString(R.string.vm_dcc_disabled), isHighlight = true)
        return
    }

    if (dccBlockedByLanPermission(offer)) {
        // Ask now, as connecting to a server on the network does; accepting goes on if allowed,
        // and only a refusal is explained.
        askDccLanPermission(then = { doAcceptDccCommon(offer, resumeFrom) }, denied = {
            append(serverKey(offer.netId.ifBlank { st.activeNetworkId ?: "" }),
                from = null,
                text = "*** " + appContext.getString(R.string.vm_dcc_lan_perm, offer.from),
                isHighlight = true)
        })
        return
    }

    _state.update { st -> st.copy(dccOffers = st.dccOffers.filterNot { it == offer }) }

    val resumeOffset = resumeFrom?.receivedBytes ?: 0L
    val incoming = DccTransferState.Incoming(
        offer = offer,
        received = resumeOffset,
        resumeOffset = resumeOffset,
        savedPath = resumeFrom?.savedPath,
    )
    _state.update { st -> st.copy(dccTransfers = st.dccTransfers + incoming) }

    // route the transfer through the network where the offer was received.
    val netId = offer.netId.takeIf { it.isNotBlank() } ?: _state.value.activeNetworkId ?: return
    val rt = runtimes[netId] ?: return
    val c = rt.client
    // A passive offer means WE must listen for the sender to connect back. A CONNECT-only
    // proxy (Tor) can't accept inbound connections, and listening on a local port while
    // proxied would expose our real IP/port to the sender outside the tunnel — defeating
    // the point. Refuse rather than leak. (Active offers, where we dial out, are fine and
    // get tunnelled below.) Use the cheap flag check here; the full proxy config (with the
    // encrypted password) is loaded off the main thread inside the launch below.
    if (isProxiedNetwork(netId) && offer.isPassive) {
        _state.update { st -> st.copy(dccTransfers = st.dccTransfers.filterNot {
            it is DccTransferState.Incoming && it.offer == offer
        }) }
        append(serverKey(netId), from = null,
            text = "*** " + appContext.getString(R.string.vm_dcc_passive_proxy, offer.from),
            isHighlight = true)
        return
    }
    // Active offer through a proxy: we dial out via the tunnel, which is fine for a
    // routable peer. But a private/loopback/link-local target can't be the peer's real
    // address once we're tunnelling. connecting to it would make the proxy probe its OWN
    // local network on our behalf. Refuse rather than turn the proxy into a scanner.
    if (isProxiedNetwork(netId) && !offer.isPassive && isLocalHost(offer.ip)) {
        _state.update { st -> st.copy(dccTransfers = st.dccTransfers.filterNot {
            it is DccTransferState.Incoming && it.offer == offer
        }) }
        append(serverKey(netId), from = null,
            text = "*** " + appContext.getString(R.string.vm_dcc_refuse_private, offer.from, offer.ip),
            isHighlight = true)
        return
    }
    val minP = st.settings.dccIncomingPortMin
    val maxP = st.settings.dccIncomingPortMax
    val customFolder = st.settings.dccDownloadFolderUri
    val baseName = offer.filename.substringAfterLast('/').substringAfterLast('\\')

    viewModelScope.launch {
        // Register the Job so cancelIncomingDcc() can find it. The map entry is
        // removed on completion regardless of how the coroutine ended (normal,
        // error, or cancellation) so we don't leak entries for finished transfers.
        incomingReceiveJobs[offer] = checkNotNull(coroutineContext[kotlinx.coroutines.Job]) {
            "No Job in coroutine context"
        }
        try {
            // Load the proxy (incl. encrypted password) off the main thread (this launch
            // runs on Main by default). Only the active (outbound) receive path uses it;
            // the passive branch can't be reached while proxied (guarded above).
            val proxy = withContext(Dispatchers.IO) { proxyForNetwork(netId) }
            // Resume from the bytes actually stored, which can be more than the last
            // progress report. A missing partial means a fresh download.
            val partial = resumeFrom?.let { p ->
                when (val onDisk = withContext(Dispatchers.IO) { dcc.storedSize(p.savedPath) }) {
                    null -> null
                    -1L -> p
                    else -> p.copy(receivedBytes = onDisk).takeIf { onDisk in 1 until p.size }
                }
            }
            if (resumeFrom != null && partial == null) dccPartials.remove(offer.from, baseName, offer.size, offer.netId)
            // If resuming, run the CTCP RESUME / ACCEPT handshake first. If the sender
            // doesn't ACCEPT within the timeout (it may not support RESUME), we silently
            // fall back to a fresh download — better UX than failing the transfer.
            val effectiveOffset: Long = if (partial != null) {
                negotiateResumeOrZero(netId, c, offer, partial)
            } else 0L
            // The sender continues from the agreed offset, so the file must end there.
            if (partial != null && effectiveOffset in 1 until partial.receivedBytes &&
                !withContext(Dispatchers.IO) { dcc.truncateStored(partial.savedPath, effectiveOffset) }
            ) {
                throw IOException("DCC RESUME: could not trim the partial file to $effectiveOffset bytes")
            }
            updateIncoming(offer) {
                it.copy(
                    received = effectiveOffset,
                    resumeOffset = effectiveOffset,
                    savedPath = if (effectiveOffset > 0L) partial?.savedPath else null,
                )
            }

            val savedPath = if (offer.isPassive) {
                // Passive/reverse DCC: we open a port and tell the sender to connect.
                dcc.receivePassive(
                    peer = dccPeer(netId, offer.from),
                    own = runtimes[netId]?.client?.localAddress(),
                    offer = offer,
                    portMin = minP,
                    portMax = maxP,
                    customFolderUri = customFolder,
                    resumeOffset = effectiveOffset,
                    resumeSavedPath = if (effectiveOffset > 0L) partial?.savedPath else null,
                    onSavedPath = { path ->
                        // Stamp the path on the Incoming state as soon as the file is opened
                        // so a mid-transfer error can still leave a useful partial pointer.
                        updateIncoming(offer) { it.copy(savedPath = path) }
                    },
                    onListening = { addrField, port, size, token ->
                        val name = quoteDccFilenameIfNeeded(offer.filename)
                        val tokenStr = if (offer.turbo) "${token}T" else token.toString()
                        val verb = if (offer.secure) "SSEND" else "SEND"
                        val payload = "DCC $verb $name $addrField $port $size $tokenStr"
                        c.ctcp(offer.from, payload)
                        val resumeNote = if (effectiveOffset > 0L) " (resuming from ${effectiveOffset} bytes)" else ""
                        append(serverKey(netId), from = null, text = "*** " + appContext.getString(R.string.vm_dcc_accepted_passive, offer.filename, port.toString(), resumeNote), doNotify = false)
                    }
                ) { got, _ ->
                    updateIncoming(offer) { it.copy(received = got) }
                }
            } else {
                dcc.receive(
                    peer = dccPeer(netId, offer.from),
                    offer = offer,
                    customFolderUri = customFolder,
                    resumeOffset = effectiveOffset,
                    resumeSavedPath = if (effectiveOffset > 0L) partial?.savedPath else null,
                    proxy = proxy,
                    onSavedPath = { path -> updateIncoming(offer) { it.copy(savedPath = path) } },
                ) { got, _ ->
                    updateIncoming(offer) { it.copy(received = got) }
                }
            }
            updateIncoming(offer) { it.copy(done = true, savedPath = savedPath, endTimeMs = System.currentTimeMillis()) }
            scriptEvent(
                "FILERCVD", offer.netId, "", offer.from, text = offer.filename,
                fields = mapOf("filename" to offer.filename, "filesize" to offer.size.toString(), "path" to savedPath),
            )
            // Clear the partial record on success (don't delete the file — it IS the completed download).
            dccPartials.remove(offer.from, baseName, offer.size, offer.netId)
            // One answer from the sound gate, for the notification and the sound alike.
            val doneGate = lazy { askSoundGate(AppSound.DCC_DONE) }
            if (_state.value.settings.notificationsEnabled) {
                notifier.notifyFileDone(netId, offer.filename, dccSavedWhere(savedPath),
                    silent = notifiesSilently(AppSound.DCC_DONE, offer.from) || !doneGate.value.sound,
                    ownVibration = vibratesInBackground(AppSound.DCC_DONE))
            }
            playAppSound(AppSound.DCC_DONE, offer.filename, gate = { doneGate.value })
        } catch (t: Throwable) {
            // A user cancel manifests in two ways depending on timing: as a
            // CancellationException at a suspension point, OR as an IOException
            // bubbling up from the socket close that DccManager's invokeOnCompletion
            // triggered. Either way, !isActive is true once cancel() has been called,
            // which is the reliable signal.
            val cancelled = !isActive || t is kotlinx.coroutines.CancellationException
            val msg = if (cancelled) appContext.getString(R.string.dcc_cancelled) else dccErrorText(t)
            val cur = _state.value.dccTransfers.firstOrNull {
                it is DccTransferState.Incoming && it.offer == offer
            } as? DccTransferState.Incoming
            updateIncoming(offer) {
                if (it.done || it.error != null) it
                else it.copy(error = msg, endTimeMs = System.currentTimeMillis())
            }
            if (!cancelled) {
                // One answer from the sound gate, for the sound and the alert alike.
                val failGate = lazy { askSoundGate(AppSound.DCC_FAILED) }
                playAppSound(AppSound.DCC_FAILED, offer.filename, gate = { failGate.value })
                alert(AlertEvent.TRANSFER_FAILED, offer.netId,
                    title = appContext.getString(R.string.alert_transfer_failed_title, offer.filename), text = msg, key = offer.filename,
                    sounded = playsInBackground(AppSound.DCC_FAILED), buzzed = vibratesInBackground(AppSound.DCC_FAILED), gate = { failGate.value })
            }
            // Record the partial so a future offer can be RESUMEd, sized by what is on disk.
            val partialPath = cur?.savedPath
            val onDisk = if (partialPath.isNullOrBlank()) null
                else withContext(NonCancellable + Dispatchers.IO) { dcc.storedSize(partialPath) }
            val partialBytes = if (onDisk == -1L) cur?.received ?: 0L else onDisk ?: 0L
            if (!partialPath.isNullOrBlank() && offer.size > 0L && partialBytes in 1 until offer.size) {
                dccPartials.put(
                    PartialTransfer(
                        from = offer.from,
                        filename = baseName,
                        size = offer.size,
                        savedPath = partialPath,
                        receivedBytes = partialBytes,
                        secure = offer.secure,
                        turbo = offer.turbo,
                        netId = offer.netId,
                    )
                )
            }
            if (t is kotlinx.coroutines.CancellationException) throw t
        } finally {
            incomingReceiveJobs.remove(offer)
        }
    }
}

/**
 * Where a received file at [savedPath] went, for "saved to": a folder you chose by its name, or
 * Downloads, where a file goes otherwise.
 */
internal fun IrcViewModel.dccSavedWhere(savedPath: String): String {
    if (savedPath.startsWith("content://") && !savedPath.startsWith("content://media/")) {
        val tree = runCatching { android.provider.DocumentsContract.getTreeDocumentId(android.net.Uri.parse(savedPath)) }.getOrNull()
        return tree?.substringAfterLast(':')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: appContext.getString(R.string.setting_dcc_downloads_custom)
    }
    return appContext.getString(R.string.dcc_saved_downloads)
}

/**
 * Send DCC RESUME and wait for the matching DCC ACCEPT. Returns the agreed offset, or 0 when
 * the peer doesn't answer in time, falling back to a fresh transfer (many clients don't support
 * RESUME).
 */
internal suspend fun IrcViewModel.negotiateResumeOrZero(
    netId: String,
    c: IrcClient,
    offer: DccOffer,
    partial: PartialTransfer,
    timeoutMs: Long = 10_000L,
): Long {
    val baseName = offer.filename.substringAfterLast('/').substringAfterLast('\\')
    val key = "$netId|${offer.from.lowercase()}|$baseName|${offer.size}"
    val def = CompletableDeferred<DccAccept>()
    pendingResumeRequests[key] = def

    val name = quoteDccFilenameIfNeeded(offer.filename)
    // Active offer: <port> is the sender's port from the offer.
    // Passive offer: <port> is 0 and <token> is required (echoes the offer's token).
    val portField = if (offer.isPassive) 0 else offer.port
    val tokenField = if (offer.isPassive) " ${offer.token}" else ""
    val resumePayload = "DCC RESUME $name $portField ${partial.receivedBytes}$tokenField"
    c.ctcp(offer.from, resumePayload)
    append(serverKey(netId), from = null,
        text = "*** " + appContext.getString(R.string.vm_dcc_resume_requested, offer.filename, partial.receivedBytes.toString()),
        doNotify = false)

    return try {
        val accept = withTimeout(timeoutMs) { def.await() }
        // Defensive: if the peer ACCEPTed a different position than we asked for, honour
        // their position (clamped to the partial's actual size). Some clients align to
        // block boundaries.
        val agreed = accept.position.coerceIn(0L, partial.receivedBytes)
        if (agreed != partial.receivedBytes) {
            append(serverKey(netId), from = null,
                text = "*** " + appContext.getString(R.string.vm_dcc_resume_agreed, agreed.toString(), partial.receivedBytes.toString()),
                doNotify = false)
        }
        agreed
    } catch (_: TimeoutCancellationException) {
        append(serverKey(netId), from = null,
            text = "*** " + appContext.getString(R.string.vm_dcc_resume_none, offer.from),
            doNotify = false)
        0L
    } finally {
        pendingResumeRequests.remove(key)
    }
}

internal fun IrcViewModel.isDccChatBufferName(name: String): Boolean = name.startsWith("DCCCHAT:")

internal fun IrcViewModel.dccChatBufferKey(netId: String, peerNick: String): String = bufKey(netId, "DCCCHAT:$peerNick")

/** Key of [netId]'s DCC chat buffer for [nick], matching an open one case-insensitively. */
internal fun IrcViewModel.findDccChatKey(netId: String, nick: String): String {
    val exact = dccChatBufferKey(netId, nick)
    return sequenceOf(dccChatSessions.keys, dccChatPending.keys, _state.value.buffers.keys)
        .flatten()
        .firstOrNull { it.equals(exact, ignoreCase = true) } ?: exact
}

/** Port text for DCC chat messages, marked when the chat is SDCC. */
internal fun IrcViewModel.dccChatPortLabel(port: Int, secure: Boolean): String =
    if (secure) "$port, SDCC/TLS" else port.toString()

internal fun IrcViewModel.closeDccChatSession(bufferKey: String, reason: String? = null) {
    val ses = dccChatSessions.remove(bufferKey) ?: return
    runCatching { ses.readJob.cancel() }
    launchLogged("closing a DCC socket", Dispatchers.IO) { ses.socket.close() }
    val r = reason?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
    append(bufferKey, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_disconnected, r), doNotify = false)
}

internal fun IrcViewModel.startDccChatSession(netId: String, peer: String, bufferKey: String, socket: Socket) {
    // Replace any existing session for this buffer.
    closeDccChatSession(bufferKey, reason = "replaced")

    runCatching {
        socket.tcpNoDelay = true
        socket.keepAlive = true
    }

    val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))

    val job = viewModelScope.launch(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.LAZY) {
        try {
            val reader = EncodingLineReader(java.io.BufferedInputStream(socket.getInputStream()), "auto")
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) continue
                val isAction = line.length > 9 && line.startsWith("\u0001ACTION ") && line.endsWith("\u0001")
                val text = if (isAction) {
                    line.removePrefix("\u0001ACTION ").removeSuffix("\u0001")
                } else line
                withContext(Dispatchers.Main) {
                    append(bufferKey, from = peer, text = text, isAction = isAction, isPrivate = true)
                }
            }
        } catch (t: Throwable) {
            if (isActive) {
                withContext(Dispatchers.Main) {
                    append(bufferKey, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_failed, dccErrorText(t)), isHighlight = true)
                }
            }
        } finally {
            runCatching { socket.close() }
            withContext(NonCancellable + Dispatchers.Main) {
                if (dccChatSessions[bufferKey]?.socket === socket) {
                    dccChatSessions.remove(bufferKey)
                    append(bufferKey, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_closed), doNotify = false)
                }
            }
        }
    }

    dccChatSessions[bufferKey] = DccChatSession(netId, peer, bufferKey, socket, writer, job)
    append(bufferKey, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_connected, peer), doNotify = false)
    job.start()
}

/** Show the protocol and certificate fingerprint of an SDCC chat; no-op for plain sockets. */
internal fun IrcViewModel.appendDccTlsInfo(bufferKey: String, socket: Socket, server: Boolean) {
    val ssl = socket as? javax.net.ssl.SSLSocket ?: return
    val info = runCatching { DccTls.describe(ssl, server) }.getOrNull() ?: return
    val res = if (server) R.string.vm_dcc_chat_tls_local else R.string.vm_dcc_chat_tls_peer
    append(bufferKey, from = null, text = "*** " + appContext.getString(res, info.protocol, info.serverFingerprint ?: "?"), doNotify = false)
}

/** Run [block] as [bufferKey]'s pending DCC chat connect, replacing any earlier one. */
internal fun IrcViewModel.launchDccChatConnect(bufferKey: String, block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) {
    val job = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
        try {
            block()
        } finally {
            coroutineContext[Job]?.let { dccChatPending.remove(bufferKey, it) }
        }
    }
    dccChatPending.put(bufferKey, job)?.cancel()
    job.start()
}

internal fun IrcViewModel.sendDccChatLine(bufferKey: String, line: String, isAction: Boolean) {
    val ses = dccChatSessions[bufferKey]
    if (ses == null) {
        append(bufferKey, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_not_connected), isHighlight = true)
        return
    }

    val text = line.replace("\r", "").replace('\n', ' ')
    val payload = if (isAction) "\u0001ACTION $text\u0001" else text

    // Writing to a socket on the main thread can throw (StrictMode / NetworkOnMainThreadException)
    // and will also make typing feel laggy if the peer/network is slow. Always write on IO.
    viewModelScope.launch(Dispatchers.IO) {
        try {
            synchronized(ses.writer) {
                ses.writer.write(payload)
                ses.writer.write("\r\n")
                ses.writer.flush()
            }
        } catch (t: Throwable) {
            withContext(Dispatchers.Main.immediate) {
                append(
                    bufferKey,
                    from = null,
                    text = "*** " + appContext.getString(R.string.vm_dcc_chat_send_failed, dccErrorText(t)),
                    isHighlight = true
                )
                if (dccChatSessions[bufferKey] === ses) closeDccChatSession(bufferKey, reason = t.message)
            }
            return@launch
        }

        withContext(Dispatchers.Main.immediate) {
            val myNick = _state.value.connections[ses.netId]?.myNick ?: _state.value.myNick
            append(bufferKey, from = myNick, text = text, isAction = isAction)
        }
    }
}

/**
 * Offer a DCC chat to [targetNick] on [netIdArg] (default: the active network). [secure] forces
 * SCHAT on or off; null follows the SDCC setting.
 */
fun IrcViewModel.startDccChatFlow(targetNick: String, secure: Boolean? = null, netIdArg: String? = null) {
    val st = _state.value
    val netId = netIdArg ?: st.activeNetworkId ?: return
    val rt = runtimes[netId] ?: return
    val c = rt.client
    val peer = targetNick.trim().withoutNickPrefix()
    if (peer.isBlank()) return

    if (!st.settings.dccEnabled) {
        append(serverKey(netId), from = "DCC", text = appContext.getString(R.string.vm_dcc_disabled), isHighlight = true)
        return
    }

    val key = findDccChatKey(netId, peer)
    openBuffer(key)

    val minP = st.settings.dccIncomingPortMin
    val maxP = st.settings.dccIncomingPortMax
    val useTls = secure ?: st.settings.dccSecure

    // Active DCC CHAT needs us to listen for the peer. A CONNECT-only proxy can't, and listening
    // outside it would expose our real address, so through a proxy, or when sends are set to
    // passive, offer passive: the peer listens, and we connect out (through the proxy).
    val proxied = isProxiedNetwork(netId)
    if (proxied || st.settings.dccSendMode == DccSendMode.PASSIVE) {
        if (proxied) append(key, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_proxy), doNotify = false)
        startPassiveDccChat(netId, peer, key, useTls, proxied)
        return
    }

    launchDccChatConnect(key) {
        try {
            val chatVerb = if (useTls) "SCHAT" else "CHAT"
            val secureLabel = if (useTls) " (SDCC/TLS)" else ""
            append(key, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_offering, secureLabel, peer), doNotify = false)
            val socket = dcc.startChat(
                peer = dccPeer(netId, peer),
                own = runtimes[netId]?.client?.localAddress(),
                portMin = minP,
                portMax = maxP,
                secure = useTls,
                onClient = { addrField, port ->
                    val payload = "DCC $chatVerb chat $addrField $port"
                    c.ctcp(peer, payload)
                    append(serverKey(netId), from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_sent, secureLabel, peer, port.toString()), doNotify = false)
                }
            )
            startDccChatSession(netId, peer, key, socket)
            appendDccTlsInfo(key, socket, server = true)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (isActive) {
                append(key, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_offer_failed, dccErrorText(t)), isHighlight = true)
            }
        }
    }
}

/** Update the incoming transfer for [offer]. Atomic, since transfers report from IO threads. */
internal fun IrcViewModel.updateIncoming(offer: DccOffer, f: (DccTransferState.Incoming) -> DccTransferState.Incoming) {
    _state.update { st ->
        st.copy(dccTransfers = st.dccTransfers.map {
            if (it is DccTransferState.Incoming && it.offer == offer) f(it) else it
        })
    }
}

internal fun IrcViewModel.quoteDccFilenameIfNeeded(nameRaw: String): String {
    val name = nameRaw.replace('"', '_').trim()
    return if (name.any { it.isWhitespace() }) "\"$name\"" else name
}

internal fun IrcViewModel.sendDccFile(uri: android.net.Uri, targetNick: String, netId: String, statusKeyArg: String? = null) {
    val rt = runtimes[netId] ?: return
    val c = rt.client
    if (targetNick.isBlank()) return
    val target = targetNick.withoutNickPrefix()

    if (!_state.value.settings.dccEnabled) {
        append(serverKey(netId), from = "DCC", text = appContext.getString(R.string.vm_dcc_disabled), isHighlight = true)
        return
    }

    val job = viewModelScope.launch {
        var offerNameForState: String? = null
        var outgoingId: Long? = null
        var stagedFile: File? = null
        // Buffer to show DCC status messages in: the one the send was typed in, else the
        // target's query buffer if open, otherwise the server buffer.
        val statusKey = statusKeyArg?.takeIf { _state.value.buffers.containsKey(it) } ?: run {
            val targetKey = resolveBufferKey(netId, target)
            if (_state.value.buffers.containsKey(targetKey)) targetKey
            else serverKey(netId)
        }
        try {
            val prepared = prepareDccSendFile(uri)
            val file = prepared.file
            stagedFile = file
            val offerName = prepared.offerName
            offerNameForState = offerName
            val st = _state.value
            val minP = st.settings.dccIncomingPortMin
            val maxP = st.settings.dccIncomingPortMax
            val mode = st.settings.dccSendMode

            val offerNamePayload = quoteDccFilenameIfNeeded(offerName)
            val fileSize = runCatching { file.length() }.getOrDefault(0L)

            // This network's proxy, captured once before the send helpers so the passive
            // connect can tunnel through it. Loaded off the main thread (this launch runs
            // on Main) since proxyForNetwork reads the encrypted password. Passed
            // explicitly to dcc.sendFileConnect rather than via shared state, so concurrent
            // transfers can't race over it.
            val sendProxy = withContext(Dispatchers.IO) { proxyForNetwork(netId) }

            // Each send is its own: the same file to the same person again, once the first has
            // ended, goes by the same name, and is told from it by its id.
            val outgoing = DccTransferState.Outgoing(target = target, filename = offerName, fileSize = fileSize)
            outgoingId = outgoing.id
            val jobKey = outgoing.id.toString()
            // coroutineContext[Job] is always non-null inside a launch block.
            outgoingSendJobs[jobKey] = checkNotNull(coroutineContext[kotlinx.coroutines.Job]) { "No Job in coroutine context" }
            _state.update { it.copy(dccTransfers = it.dccTransfers + outgoing) }

            fun updateOutgoing(sent: Long) {
                _state.update { st2 ->
                    st2.copy(dccTransfers = st2.dccTransfers.map {
                        if (it is DccTransferState.Outgoing && it.id == outgoing.id) it.copy(bytesSent = sent) else it
                    })
                }
            }

            suspend fun doActiveSend() {
                val secure = st.settings.dccSecure
                val verb = if (secure) "SSEND" else "SEND"
                // We need to know our listening port before we can register the live-send
                // entry that incoming DCC RESUME requests are matched against. Bind happens
                // inside dcc.sendFile; the port is delivered to us in `onClient`. To bridge
                // that we keep a placeholder key and rewrite it once the port is known.
                val baseName = offerName.substringAfterLast('/').substringAfterLast('\\')
                var liveKey: String? = null
                var live: IrcViewModel.LiveOutgoingSend? = null
                val liveDeferred = CompletableDeferred<Long>()
                val absolutePath = file.absolutePath
                try {
                    dcc.sendFile(
                        peer = dccPeer(netId, target),
                        own = runtimes[netId]?.client?.localAddress(),
                        file = file,
                        portMin = minP,
                        portMax = maxP,
                        secure = secure,
                        onClient = { addrField, port, size ->
                            val payload = "DCC $verb $offerNamePayload $addrField $port $size"
                            // Register BEFORE sending the CTCP so a quick RESUME reply finds us.
                            val key = "${target.lowercase()}|$baseName|$size"
                            liveKey = key
                            liveOutgoingSends[key] = LiveOutgoingSend(
                                target = target,
                                filename = offerName,
                                absolutePath = absolutePath,
                                size = size,
                                port = port,
                                token = null,
                                resumeRequest = liveDeferred,
                            ).also { live = it }
                            c.ctcp(target, payload)
                            val secureLabel = if (secure) " (SDCC/TLS)" else ""
                            append(statusKey, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_offering_active, offerName, target, secureLabel, port.toString()), doNotify = false)
                        },
                        awaitStartOffset = {
                            // Short window for a late RESUME; if the peer didn't ask for resume,
                            // proceed from byte 0. The receiver-side spec says RESUME, if used,
                            // is sent before the data connection, but a tiny race grace is cheap.
                            // withTimeoutOrNull keeps us off the experimental getCompleted() API.
                            val offset = withTimeoutOrNull(500L) { liveDeferred.await() } ?: 0L
                            if (offset > 0L) {
                                _state.update { st4 ->
                                    st4.copy(dccTransfers = st4.dccTransfers.map {
                                        if (it is DccTransferState.Outgoing && it.id == outgoing.id)
                                            it.copy(resumeOffset = offset, bytesSent = offset)
                                        else it
                                    })
                                }
                            }
                            offset
                        },
                        onProgress = { sent, _ -> updateOutgoing(sent) }
                    )
                } finally {
                    // However it ended: a RESUME is only for a send still going on. Its own entry
                    // alone, as a newer send of the same file may have taken its place.
                    liveKey?.let { key -> live?.let { liveOutgoingSends.remove(key, it) } }
                }
            }

            suspend fun doPassiveSend(timeoutMs: Long = 120_000L) {
                val secure = st.settings.dccSecure
                val verb = if (secure) "SSEND" else "SEND"
                val token = Random.nextLong(1L, 0x7FFFFFFFL)
                val def = CompletableDeferred<DccOffer>()
                val baseName = offerName.substringAfterLast('/').substringAfterLast('\\')
                pendingPassiveDccSends[token] = PendingPassiveDccSend(target, baseName, fileSize, def)
                val liveKey = "${target.lowercase()}|$baseName|$fileSize"
                val liveDeferred = CompletableDeferred<Long>()
                val live = LiveOutgoingSend(
                    target = target,
                    filename = offerName,
                    absolutePath = file.absolutePath,
                    size = fileSize,
                    port = 0,
                    token = token,
                    resumeRequest = liveDeferred,
                )
                liveOutgoingSends[liveKey] = live
                try {
                    // In passive DCC the advertised IP is unused for the connection (the
                    // receiver sends back its own address and we dial out). When proxied
                    // we deliberately advertise 0 rather than our real LAN IP: emitting
                    // the local address in the CTCP would leak network metadata about a
                    // user who turned the proxy on precisely for anonymity. Many clients
                    // already tolerate 0 here since the field is informational for passive.
                    val ipField = if (sendProxy.enabled) "0" else dcc.dccAddressField(runtimes[netId]?.client?.localAddress())
                    val payload = "DCC $verb $offerNamePayload $ipField 0 $fileSize $token"
                    c.ctcp(target, payload)
                    val secureLabel = if (secure) " (SDCC/TLS)" else ""
                    append(statusKey, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_offering_passive, offerName, target, secureLabel), doNotify = false)

                    val reply = withTimeout(timeoutMs) { def.await() }
                    if (reply.port <= 0) throw IOException(appContext.getString(R.string.vm_dcc_invalid_reply))
                    // As for an offer: through a proxy, an address on its own network isn't the
                    // peer's, and dialling it would make the proxy probe that network.
                    if (sendProxy.enabled && isLocalHost(reply.ip)) {
                        throw IOException(appContext.getString(R.string.vm_dcc_refuse_private, target, reply.ip))
                    }
                    // Resume race: per the DCC RESUME protocol the receiver sends RESUME
                    // *before* its DCC SEND reply opens the port, so by the time we get
                    // `reply` here the resume offset (if any) is already settled and the
                    // await() returns immediately. The small timeout is a generous safety
                    // margin for thread-scheduling races and avoids the experimental
                    // getCompleted() API.
                    val startOffset = withTimeoutOrNull(100L) { liveDeferred.await() } ?: 0L
                    if (startOffset > 0L) {
                        _state.update { st4 ->
                            st4.copy(dccTransfers = st4.dccTransfers.map {
                                if (it is DccTransferState.Outgoing && it.id == outgoing.id)
                                    it.copy(resumeOffset = startOffset, bytesSent = startOffset)
                                else it
                            })
                        }
                        append(statusKey, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_accepted_resume, target, startOffset.toString()), doNotify = false)
                    } else {
                        append(statusKey, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_accepted_connecting, target), doNotify = false)
                    }

                    dcc.sendFileConnect(
                        peer = dccPeer(netId, target),
                        file = file,
                        host = reply.ip,
                        port = reply.port,
                        secure = secure,
                        startOffset = startOffset,
                        proxy = sendProxy,
                        onProgress = { sent, _ -> updateOutgoing(sent) }
                    )
                } finally {
                    pendingPassiveDccSends.remove(token)
                    // Not a newer send's of the same file.
                    liveOutgoingSends.remove(liveKey, live)
                }
            }

            // With a proxy active we can't listen for an inbound connection, so an ACTIVE
            // send (where the peer dials us) is impossible. Force PASSIVE — we dial the
            // peer outbound through the proxy instead. If the user explicitly
            // pinned ACTIVE, tell them why we're overriding.
            val effectiveMode = if (sendProxy.enabled && mode != DccSendMode.PASSIVE) {
                if (mode == DccSendMode.ACTIVE) {
                    append(statusKey, from = null,
                        text = "*** " + appContext.getString(R.string.vm_dcc_proxy_passive),
                        doNotify = false)
                }
                DccSendMode.PASSIVE
            } else mode

            when (effectiveMode) {
                DccSendMode.ACTIVE -> doActiveSend()
                DccSendMode.PASSIVE -> doPassiveSend()
                DccSendMode.AUTO -> {
                    // AUTO tries passive first. If the peer doesn't respond within the
                    // timeout we give up rather than sending a second unsolicited CTCP -
                    // firing two DCC SEND offers for the same file confuses clients and
                    // can result in duplicate transfers. The user can retry manually.
                    try {
                        doPassiveSend()
                    } catch (t: TimeoutCancellationException) {
                        // Re-throw as a plain IOException so the outer catch marks the
                        // transfer as an error rather than falling through to the success path.
                        throw IOException(appContext.getString(R.string.vm_dcc_timeout, target))
                    }
                }
            }

            // An atomic update: this runs off the main thread, and a copy written back whole would
            // undo whatever changed meanwhile, such as a message arriving.
            _state.update { st3 -> st3.copy(dccTransfers = st3.dccTransfers.map {
                if (it is DccTransferState.Outgoing && it.id == outgoing.id) it.copy(done = true, endTimeMs = System.currentTimeMillis()) else it
            }) }
            outgoingSendJobs.remove(jobKey)
            append(statusKey, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_send_complete, offerName, target), doNotify = false)
            playAppSound(AppSound.DCC_DONE, offerName)
            scriptEvent("FILESENT", netId, "", target, text = offerName, fields = mapOf("filename" to offerName))

        } catch (t: Throwable) {
            // See incoming catch above for why !isActive is the reliable cancel signal:
            // a user cancel can manifest either as CancellationException at a suspension
            // point or as an IOException bubbling up from the closed socket. Surface
            // "Cancelled" as the error string (not null) so the Transfers screen renders
            // it as a stopped transfer rather than a successful one.
            val cancelled = !isActive || t is kotlinx.coroutines.CancellationException
            val msg = if (cancelled) appContext.getString(R.string.dcc_cancelled) else dccErrorText(t).trim()
            offerNameForState?.let { fn ->
                outgoingId?.let { outgoingSendJobs.remove(it.toString()) }
                _state.update { stErr -> stErr.copy(dccTransfers = stErr.dccTransfers.map {
                    if (it is DccTransferState.Outgoing && it.id == outgoingId)
                        it.copy(done = true, error = msg, endTimeMs = System.currentTimeMillis())
                    else it
                }) }
                if (!cancelled) {
                    val failGate = lazy { askSoundGate(AppSound.DCC_FAILED) }
                    playAppSound(AppSound.DCC_FAILED, fn, gate = { failGate.value })
                    append(statusKey, from = "DCC", text = "*** " + appContext.getString(R.string.vm_dcc_send_failed, msg), isHighlight = true, doNotify = false)
                    alert(AlertEvent.TRANSFER_FAILED, netId, title = appContext.getString(R.string.alert_transfer_failed_title, fn), text = msg, key = fn,
                        sounded = playsInBackground(AppSound.DCC_FAILED), buzzed = vibratesInBackground(AppSound.DCC_FAILED), gate = { failGate.value })
                }
                else append(statusKey, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_send_cancelled, fn), doNotify = false)
            } ?: run {
                _state.update { stErr -> stErr.copy(dccTransfers = stErr.dccTransfers + DccTransferState.Outgoing(target = target, filename = "(unknown)", done = true, error = msg, endTimeMs = System.currentTimeMillis())) }
                if (!cancelled) {
                    val failGate = lazy { askSoundGate(AppSound.DCC_FAILED) }
                    playAppSound(AppSound.DCC_FAILED, targetNick, gate = { failGate.value })
                    append(statusKey, from = "DCC", text = "*** " + appContext.getString(R.string.vm_dcc_send_failed, msg), isHighlight = true, doNotify = false)
                    alert(AlertEvent.TRANSFER_FAILED, netId, title = appContext.getString(R.string.alert_transfer_failed_title, targetNick), text = msg, key = targetNick,
                        sounded = playsInBackground(AppSound.DCC_FAILED), buzzed = vibratesInBackground(AppSound.DCC_FAILED), gate = { failGate.value })
                }
            }
            if (t is kotlinx.coroutines.CancellationException) throw t   // re-throw so coroutine completes correctly
        } finally {
            // The staged copy is only needed while this send runs.
            stagedFile?.let { f -> withContext(NonCancellable + Dispatchers.IO) { runCatching { f.delete() } } }
        }
    }

}

internal fun IrcViewModel.queryDisplayName(uri: android.net.Uri): String? {
    return try {
        val proj = arrayOf(
            OpenableColumns.DISPLAY_NAME,
            android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            "_display_name",
            "display_name"
        )
        appContext.contentResolver.query(uri, proj, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return@use null
            for (col in proj) {
                val idx = c.getColumnIndex(col)
                if (idx >= 0) {
                    val v = runCatching { c.getString(idx) }.getOrNull()
                    if (!v.isNullOrBlank()) return@use v
                }
            }
            null
        }
    } catch (_: Throwable) {
        null
    }
}

internal suspend fun IrcViewModel.prepareDccSendFile(uri: android.net.Uri): PreparedDccSend = withContext(Dispatchers.IO) {
    // Try hard to preserve a meaningful filename for the DCC offer.
    val raw = queryDisplayName(uri)
        ?: runCatching { java.net.URLDecoder.decode(uri.lastPathSegment ?: "", "UTF-8") }.getOrNull()
        ?: ("dcc_send_" + System.currentTimeMillis())

    // Document IDs often look like "primary:Download/foo.txt".
    val cleaned = raw
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .substringAfterLast(':')

    val offerName = cleaned
        .replace(Regex("[^A-Za-z0-9._ -]"), "_")
        .trim()
        .ifBlank { "dcc_send_" + System.currentTimeMillis() }
        .replace(' ', '_') // avoid spaces in CTCP DCC payload

    // Own subdirectory so the FileProvider root can name it without exposing cacheDir.
    val stageDir = File(appContext.cacheDir, "dcc_out").apply { mkdirs() }
    // Copies left behind by sends that never finished (process killed mid-send).
    val staleBefore = System.currentTimeMillis() - 24L * 60 * 60 * 1000
    stageDir.listFiles()?.forEach { if (it.isFile && it.lastModified() < staleBefore) it.delete() }
    val out = run {
        val candidate = File(stageDir, offerName)
        if (!candidate.exists()) candidate else {
            val dot = offerName.lastIndexOf('.')
            val stem = if (dot > 0) offerName.take(dot) else offerName
            val ext = if (dot > 0) offerName.drop(dot) else ""
            File(stageDir, "${stem}_${System.currentTimeMillis()}$ext")
        }
    }

    val inp = appContext.contentResolver.openInputStream(uri) ?: throw IOException(appContext.getString(R.string.vm_file_open_failed))
    inp.use { input ->
        out.outputStream().use { fos -> input.copyTo(fos) }
    }

    PreparedDccSend(file = out, offerName = out.name)
}

/** Offer [peer] a passive DCC chat: wait for their port, then connect to it. */
private fun IrcViewModel.startPassiveDccChat(netId: String, peer: String, key: String, useTls: Boolean, proxied: Boolean) {
    val c = runtimes[netId]?.client ?: return
    launchDccChatConnect(key) {
        val token = Random.nextLong(1L, 0x7FFFFFFFL)
        val def = CompletableDeferred<DccChatOffer>()
        pendingPassiveDccChats[token] = IrcViewModel.PendingPassiveDccChat(peer, def)
        try {
            val chatVerb = if (useTls) "SCHAT" else "CHAT"
            val secureLabel = if (useTls) " (SDCC/TLS)" else ""
            // The address is unused in passive; through a proxy, 0 keeps ours private.
            val ipField = if (proxied) "0" else dcc.dccAddressField(runtimes[netId]?.client?.localAddress())
            c.ctcp(peer, "DCC $chatVerb chat $ipField 0 $token")
            append(key, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_offering_passive, secureLabel, peer), doNotify = false)
            val reply = withTimeoutOrNull(120_000L) { def.await() }
                ?: throw IOException(appContext.getString(R.string.vm_dcc_chat_no_reply, peer))
            if (proxied && isLocalHost(reply.ip)) {
                append(key, from = null,
                    text = "*** " + appContext.getString(R.string.vm_dcc_chat_refuse_private, peer, reply.ip),
                    isHighlight = true)
                return@launchDccChatConnect
            }
            append(key, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_connecting, peer, reply.ip, dccChatPortLabel(reply.port, useTls)), doNotify = false)
            val chatProxy = withContext(Dispatchers.IO) { proxyForNetwork(netId) }
            val socket = dcc.connectChat(reply.copy(secure = useTls), proxy = chatProxy, peer = dccPeer(netId, peer))
            startDccChatSession(netId, peer, key, socket)
            appendDccTlsInfo(key, socket, server = false)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (isActive) {
                append(key, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_offer_failed, dccErrorText(t)), isHighlight = true)
            }
        } finally {
            pendingPassiveDccChats.remove(token)
        }
    }
}

/** Accept a passive chat offer: listen, and answer with our port and their token. */
private fun IrcViewModel.acceptPassiveDccChat(netId: String, offer: DccChatOffer, key: String) {
    val st = _state.value
    val c = runtimes[netId]?.client ?: return
    val token = offer.token ?: return
    if (isProxiedNetwork(netId)) {
        append(key, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_passive_proxy, offer.from), isHighlight = true)
        return
    }
    launchDccChatConnect(key) {
        try {
            val chatVerb = if (offer.secure) "SCHAT" else "CHAT"
            val socket = dcc.startChat(
                peer = dccPeer(netId, offer.from),
                own = runtimes[netId]?.client?.localAddress(),
                portMin = st.settings.dccIncomingPortMin,
                portMax = st.settings.dccIncomingPortMax,
                secure = offer.secure,
                onClient = { addrField, port ->
                    c.ctcp(offer.from, "DCC $chatVerb chat $addrField $port $token")
                    append(key, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_passive_listening, offer.from, dccChatPortLabel(port, offer.secure)), doNotify = false)
                }
            )
            startDccChatSession(netId, offer.from, key, socket)
            appendDccTlsInfo(key, socket, server = true)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (isActive) {
                append(key, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_connect_failed, dccErrorText(t)), isHighlight = true)
            }
        }
    }
}

fun IrcViewModel.acceptDccChat(offer: DccChatOffer) {
    val st = _state.value
    val netId = offer.netId.takeIf { it.isNotBlank() } ?: st.activeNetworkId ?: return
    val peer = offer.from
    val key = findDccChatKey(netId, peer)

    if (!st.settings.dccEnabled) {
        append(key, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_disabled), isHighlight = true)
        return
    }

    _state.update { st -> st.copy(dccChatOffers = st.dccChatOffers.filterNot { it == offer }) }
    openBuffer(key)

    if (offer.isPassive) {
        acceptPassiveDccChat(netId, offer, key)
        return
    }

    // See acceptDcc: a private/LAN target can't be the real peer through a proxy tunnel,
    // and dialling it would make the proxy probe its own local network. Refuse.
    if (isProxiedNetwork(netId) && isLocalHost(offer.ip)) {
        append(key, from = null,
            text = "*** " + appContext.getString(R.string.vm_dcc_chat_refuse_private, peer, offer.ip),
            isHighlight = true)
        return
    }

    // Android 17+: connecting to a LAN peer requires ACCESS_LOCAL_NETWORK.
    if (isLanHost(offer.ip) && !hasLocalNetworkPermission()) {
        // Ask now, as connecting to a server on the network does; accepting goes on if
        // allowed, and only a refusal is explained.
        askDccLanPermission(then = { acceptDccChat(offer) }, denied = {
            append(key, from = null,
                text = "*** " + appContext.getString(R.string.vm_dcc_chat_lan_perm, peer),
                isHighlight = true)
        })
        return
    }

    launchDccChatConnect(key) {
        try {
            append(key, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_connecting, offer.from, offer.ip, dccChatPortLabel(offer.port, offer.secure)), doNotify = false)
            val chatProxy = withContext(Dispatchers.IO) { proxyForNetwork(netId) }
            val socket = dcc.connectChat(offer, proxy = chatProxy, peer = dccPeer(netId, peer))
            startDccChatSession(netId, peer, key, socket)
            appendDccTlsInfo(key, socket, server = false)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (isActive) {
                append(key, from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_connect_failed, dccErrorText(t)), isHighlight = true)
            }
        }
    }
}

// ── What the UI calls: accepting, declining and cancelling transfers, and picking a file to send ──

fun IrcViewModel.setDccEnabled(enabled: Boolean) { updateSettings { copy(dccEnabled = enabled) } }

fun IrcViewModel.setDccSendMode(mode: DccSendMode) { updateSettings { copy(dccSendMode = mode) } }

fun IrcViewModel.setDccAutoAccept(netId: String, nick: String, enabled: Boolean) {
    val base = nick.trim().takeIf { it.isNotBlank() } ?: return
    if (_state.value.networks.none { it.id == netId }) return
    saveNetworkNow(netId) { net ->
        net.copy(dccAutoAcceptNicks = if (enabled) {
            (net.dccAutoAcceptNicks + base)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
        } else {
            net.dccAutoAcceptNicks.filterNot { it.equals(base, ignoreCase = true) }
        })
    }
    val msg = if (enabled) R.string.vm_dcc_auto_accept_on else R.string.vm_dcc_auto_accept_off
    sayListChange(netId, appContext.getString(msg, base))
}

fun IrcViewModel.acceptDcc(offer: DccOffer) {
    doAcceptDccCommon(offer, resumeFrom = null)
}

/**
 * Look up a recorded partial for this offer and, if one exists, resume the transfer from
 * that offset. Falls back to a fresh accept if no partial is found.
 *
 * The actual CTCP RESUME / ACCEPT exchange happens inside [doAcceptDccCommon] so the
 * UI doesn't have to know which DCC mode (active vs passive) the offer was in.
 */
fun IrcViewModel.acceptDccResume(offer: DccOffer) {
    val partial = getPartialFor(offer)
    if (partial == null) {
        acceptDcc(offer)
        return
    }
    doAcceptDccCommon(offer, resumeFrom = partial)
}

/**
 * The partial recorded for [offer], if any, and currently usable.
 * Public so the UI can decide whether to render a "Resume" button.
 */
fun IrcViewModel.getPartialFor(offer: DccOffer): PartialTransfer? {
    val baseName = offer.filename.substringAfterLast('/').substringAfterLast('\\')
    return dccPartials.get(offer.from, baseName, offer.size, offer.netId)
}

/**
 * Remove a completed or errored transfer entry from the list.
 * Active in-progress transfers are silently ignored.
 */
fun IrcViewModel.clearDccTransfer(transfer: DccTransferState) {
    val canClear = when (transfer) {
        is DccTransferState.Incoming -> transfer.done || transfer.error != null
        is DccTransferState.Outgoing -> transfer.done || transfer.error != null
    }
    if (!canClear) return
    // Match by logical identity key rather than full structural equality:
    // the transfer state is updated frequently (progress ticks, endTimeMs stamp)
    // so a full == comparison against the rendered snapshot will fail once
    // any field has changed since the item was composed.
    _state.update { st ->
        st.copy(dccTransfers = st.dccTransfers.filterNot { t ->
            when {
                t is DccTransferState.Incoming && transfer is DccTransferState.Incoming ->
                    t.offer == transfer.offer
                t is DccTransferState.Outgoing && transfer is DccTransferState.Outgoing ->
                    t.id == transfer.id
                else -> false
            }
        })
    }
}

/** Decline the pending offer of [filename] from [from] on [netId], from its notification. */
fun IrcViewModel.declineDccFromNotification(netId: String, from: String, filename: String) {
    val offer = _state.value.dccOffers.firstOrNull { o ->
        o.netId == netId && o.from.equals(from, ignoreCase = true) && o.filename == filename
    } ?: return
    rejectDcc(offer)
}

fun IrcViewModel.rejectDcc(offer: DccOffer) {
    _state.update { st -> st.copy(dccOffers = st.dccOffers.filterNot { it == offer }) }
    val netId = offer.netId.takeIf { it.isNotBlank() } ?: _state.value.activeNetworkId ?: return
    // No resuming this offer's partial file now. The file stays, as in irssi and HexChat: it's
    // yours, and may be all you have of it.
    val baseName = offer.filename.substringAfterLast('/').substringAfterLast('\\')
    dccPartials.remove(offer.from, baseName, offer.size, offer.netId)
    append(serverKey(netId), from = null, text = "*** " + appContext.getString(R.string.vm_dcc_rejected, offer.filename), doNotify = false)
}

fun IrcViewModel.rejectDccChat(offer: DccChatOffer) {
    _state.update { st -> st.copy(dccChatOffers = st.dccChatOffers.filterNot { it == offer }) }
    val netId = offer.netId.takeIf { it.isNotBlank() } ?: _state.value.activeNetworkId ?: return
    append(serverKey(netId), from = null, text = "*** " + appContext.getString(R.string.vm_dcc_chat_rejected, offer.from), doNotify = false)
}

fun IrcViewModel.startDccChat(targetNick: String) = startDccChatFlow(targetNick)

/**
 * Ask the UI for a file to offer [targetNick] on [netIdArg] (default: the active network).
 * [confirm] shows a prompt naming the recipient before the picker; [statusKey] is where the
 * send reports. Replaces any pending request.
 */
fun IrcViewModel.requestDccSendPick(
    targetNick: String,
    netIdArg: String? = null,
    mimeFilter: String = "*/*",
    confirm: Boolean = false,
    statusKey: String? = null,
) {
    val st = _state.value
    val netId = netIdArg ?: st.activeNetworkId ?: return
    val nick = targetNick.trim().withoutNickPrefix()
    if (nick.isBlank()) return
    if (!st.settings.dccEnabled) {
        append(serverKey(netId), from = "DCC", text = appContext.getString(R.string.vm_dcc_disabled), isHighlight = true)
        return
    }
    _dccSendPick.value = DccSendPick(
        id = java.util.UUID.randomUUID().toString(),
        netId = netId,
        nick = nick,
        networkName = st.networks.firstOrNull { it.id == netId }?.name ?: netId,
        mimeFilter = mimeFilter,
        confirm = confirm,
        statusKey = statusKey,
    )
}

/** The UI has opened the picker for request [id]. */
fun IrcViewModel.dccSendPickLaunched(id: String) {
    _dccSendPick.update { p -> if (p?.id == id) p.copy(launched = true) else p }
}

/** The file chosen for the pending DCC send, or null when the user declined. */
fun IrcViewModel.dccSendPickResult(uri: android.net.Uri?) {
    val pick = _dccSendPick.value ?: return
    _dccSendPick.value = null
    if (uri != null) sendDccFile(uri, pick.nick, pick.netId, pick.statusKey)
}

/** No picker could be opened for the pending DCC send. */
fun IrcViewModel.dccSendPickUnavailable() {
    val pick = _dccSendPick.value ?: return
    _dccSendPick.value = null
    append(serverKey(pick.netId), from = "DCC", text = appContext.getString(R.string.no_file_picker), isHighlight = true)
}

/** Cancel an in-progress outgoing DCC send, [transfer], and no other. */
fun IrcViewModel.cancelOutgoingDcc(transfer: DccTransferState.Outgoing) {
    val jobKey = transfer.id.toString()
    outgoingSendJobs[jobKey]?.cancel()
    outgoingSendJobs.remove(jobKey)
    // We deliberately don't remove the transfer from dccTransfers here. The send
    // coroutine's catch block transitions it to error = "Cancelled" so the UI shows
    // the cancelled state; the user then taps the X (clearDccTransfer) to dismiss
    // it. Two buttons, two actions.
}

/**
 * Cancel an incoming DCC receive. Cancelling the job closes the socket, which ends the receive
 * loop; the transfer then shows "Cancelled" until dismissed.
 */
fun IrcViewModel.cancelIncomingDcc(offer: DccOffer) {
    incomingReceiveJobs[offer]?.cancel()
}

/** Who a DCC is with, for pinning their secure DCC certificate: the network and the nick. */
internal fun dccPeer(netId: String, nick: String): String = netId + "/" + nick.lowercase()

/** Secure DCC certificates, pinned the first time each person is met; see DccTls.wrap. */
internal fun IrcViewModel.dccPins(): DccTls.PeerPins {
    val prefs = appContext.getSharedPreferences("dcc_pins", android.content.Context.MODE_PRIVATE)
    return object : DccTls.PeerPins {
        override fun get(peer: String): String? = prefs.getString(peer, null)
        override fun set(peer: String, fingerprint: String) { prefs.edit().putString(peer, fingerprint).apply() }
    }
}

/** Forget [nick]'s pinned certificate on [netId], after they've reinstalled or changed device. */
internal fun IrcViewModel.forgetDccPin(netId: String, nick: String): Boolean {
    val prefs = appContext.getSharedPreferences("dcc_pins", android.content.Context.MODE_PRIVATE)
    val key = dccPeer(netId, nick)
    if (!prefs.contains(key)) return false
    prefs.edit().remove(key).apply()
    return true
}

/**
 * What went wrong with a DCC, in words: a secure DCC whose certificate changed, a download folder
 * that can't be written to, or a phone out of space says so and how to go on, in the user's language; anything else as it
 * was reported.
 */
internal fun IrcViewModel.dccErrorText(t: Throwable): String {
    var c: Throwable? = t
    while (c != null) {
        if (c is DccTls.PeerChanged) {
            val nick = c.peer.substringAfter('/')
            return appContext.getString(R.string.vm_dcc_cert_changed, nick)
        }
        if (c is DccManager.DccFolderUnusable) return appContext.getString(R.string.vm_dcc_folder_unusable)
        if ((c is android.system.ErrnoException && c.errno == android.system.OsConstants.ENOSPC) ||
            c.message?.let { "ENOSPC" in it || it.contains("No space left on device", ignoreCase = true) } == true
        ) return appContext.getString(R.string.vm_dcc_storage_full)
        c = c.cause
    }
    return t.message ?: t::class.java.simpleName
}
