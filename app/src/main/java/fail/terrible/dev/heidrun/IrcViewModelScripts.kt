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

import android.provider.OpenableColumns
import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heidrun.IrcViewModel.ScriptFilePick
import fail.terrible.dev.heidrun.IrcViewModel.ScriptLauncher
import fail.terrible.dev.heidrun.IrcViewModel.ScriptMediaGrant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun IrcViewModel.ageKey(networkId: String, target: String) = "$networkId\u0000${target.lowercase()}"

internal fun IrcViewModel.isChannelTarget(target: String) = target.firstOrNull() in setOf('#', '&', '+', '!')

internal fun IrcViewModel.refreshScripts() { runCatching { _scriptsState.value = scriptManager.state() } }

// ---- Scripts UI plumbing (every mutation refreshes the StateFlow) ----
fun IrcViewModel.scriptsUiState(): fail.terrible.dev.heidrun.script.ScriptsUiState = scriptManager.state()

/** Every reload drops the scripts that registered launchers and held file tokens. */
internal fun IrcViewModel.beforeScriptReload() {
    _scriptLaunchers.value = emptyList()
    scriptClearMediaTokens()
}

/** "#chan (Network)", or the network name alone for its server buffer. */
internal fun IrcViewModel.scriptPickPlace(network: String?, buffer: String?): String? {
    val netId = network ?: splitKey(_state.value.selectedBuffer).first
    val netName = _state.value.networks.firstOrNull { it.id == netId }?.name
    val name = buffer?.takeIf { it.isNotBlank() }
        ?: splitKey(_state.value.selectedBuffer).second.takeIf { network == null }
    return when {
        name.isNullOrBlank() || name == "*server*" -> netName
        netName == null -> name
        else -> "$name ($netName)"
    }
}

/** Forget every handed-out file token (script reload drops the scripts that held them). */
fun IrcViewModel.scriptClearMediaTokens() {
    scriptMediaTokens.clear()
    scriptPickQuietUntil.clear()
    val cb = scriptPickCallback
    scriptPickCallback = null
    scriptPickOwner = null
    _scriptFilePick.value = null
    cb?.invoke(null)
}

/**
 * Run a script-defined action by name. View-button actions and launchers may be written
 * either as an `alias` (a command) or as an `on SIGNAL:<name>` handler, so try the command
 * first and fall back to raising the signal.
 */
internal fun IrcViewModel.runScriptAction(name: String, args: List<String>) {
    viewModelScope.launch(Dispatchers.Main.immediate) {
        val net = _state.value.activeNetworkId
        val buf = splitKey(_state.value.selectedBuffer).second
        val ran = runCatching {
            scriptEngine.runCommand(name, args.joinToString(" "), net, buf)
        }.getOrDefault(false)
        if (!ran) runCatching {
            scriptEngine.dispatch(
                "SIGNAL:${name.uppercase()}",
                fail.terrible.dev.heidrun.script.EventData(network = net ?: "", buffer = buf, args = args),
            )
        }
    }
}

/**
 * Raise a live IRC event to scripts (`on JOIN`, `on PART`, ...). Only once the script engine
 * exists: an event never starts it. Handlers run synchronously, like `on TEXT`.
 */
internal fun IrcViewModel.scriptEvent(
    name: String,
    netId: String,
    buffer: String,
    nick: String? = null,
    text: String = "",
    isMe: Boolean = false,
    isPrivate: Boolean = false,
    fields: Map<String, String> = emptyMap(),
) {
    if (!scriptEngineDelegate.isInitialized()) return
    runCatching {
        scriptEngine.dispatch(
            name,
            fail.terrible.dev.heidrun.script.EventData(
                network = netId, buffer = buffer, from = nick, text = text,
                isPrivate = isPrivate, isMine = isMe, fields = fields,
            ),
        )
    }
}

/** True when [nick] is our current nick on [netId], under the network's case mapping. */
internal fun IrcViewModel.isMyNick(netId: String, nick: String?): Boolean {
    if (nick.isNullOrEmpty()) return false
    val st = _state.value
    val my = st.connections[netId]?.myNick ?: runtimes[netId]?.myNick ?: st.myNick
    return casefoldText(netId, nick) == casefoldText(netId, my)
}

/** The app came to the front or went to the background: scripts get APPACTIVE. */
fun IrcViewModel.onAppActiveChanged(active: Boolean) {
    if (appActiveForScripts == active) return
    appActiveForScripts = active
    onAutoAwayAppActive(active)
    scriptEvent("APPACTIVE", _state.value.activeNetworkId.orEmpty(), "", fields = mapOf("appactive" to active.toString()))
}

// ---- script `age.*` transport (loopback) -------------------------------------------------
// Makes scripted games actually play: a script's own `age.send`/`age.seal` are
// delivered back into the script as `age_msg` / `age_deal` events, so the local client's moves
// take effect immediately. `age.local <from> ..` injects an event as another seat (practice bots).
// Real encrypted multiplayer routes the same events through AgeScriptCapabilities + IRC instead
internal fun IrcViewModel.scriptMe(): String {
    val p = ageP
    if (p != null) {
        val me = runCatching { ageIdentityStore.loadOrCreate(p) }.getOrNull()
        if (me != null) return runCatching {
            fail.terrible.dev.heidrun.crypto.AgeFingerprint.hex(
                fail.terrible.dev.heidrun.crypto.AgeFingerprint.of(p, me.publicBundle()))
        }.getOrDefault(_state.value.myNick)
    }
    return _state.value.myNick
}

fun IrcViewModel.scriptAgeMe(): String = scriptMe()

/**
 * True if [channel] is a channel buffer the user is actually in on some network. This is the
 * gate for the +AGE bridge: real (joined) channels transmit over IRC; the practice loopback
 * channel (e.g. #practice, never joined) is skipped so the local game still runs via age.local.
 */
internal fun IrcViewModel.scriptInChannel(channel: String): Boolean {
    if (channel.isBlank()) return false
    return _state.value.buffers.keys.any { k ->
        val (net, name) = splitKey(k)
        name.equals(channel, ignoreCase = true) && isChannelOnNet(net, name)
    }
}

fun IrcViewModel.scriptAgeRand(n: Int): String {
    val bytes = ageP?.randomBytes(n)
        ?: ByteArray(n).also { java.security.SecureRandom().nextBytes(it) }
    return bytes.joinToString("") { "%02x".format(it) }
}

fun IrcViewModel.scriptAgeSha(s: String): String {
    val d = ageP?.sha256(s.encodeToByteArray())
        ?: java.security.MessageDigest.getInstance("SHA-256").digest(s.encodeToByteArray())
    return d.joinToString("") { "%02x".format(it) }
}

/** Host a real encrypted table for [members] = (nick, fpHex) on [channel] (mints + shares K_G). */
fun IrcViewModel.scriptHostTable(channel: String, members: List<Pair<String, String>>) =
    ageBridge?.hostTable(channel, members) ?: Unit

/**
 * Inbound tap: route an `AGE …` wire line to [netId]'s bridge; returns true if consumed. [live]
 * is false for a line played back from history, which never starts or answers a handshake.
 */
fun IrcViewModel.onAgeWireLine(netId: String?, channel: String, from: String, line: String, live: Boolean = true): Boolean =
    ageBridgeFor(netId)?.onAgeLine(channel, from, line, live) ?: false

internal fun IrcViewModel.raiseAgeMsg(from: String, tokens: List<String>, chan: String = "") =
    dispatchAge(
        "SIGNAL:AGE_MSG",
        if (chan.isNotEmpty()) mapOf("from" to from, "chan" to chan) else mapOf("from" to from),
        tokens,
    )

internal fun IrcViewModel.raiseAgeDeal(from: String, data: String) =
    dispatchAge("SIGNAL:AGE_DEAL", mapOf("from" to from, "data" to data), emptyList())

internal fun IrcViewModel.dispatchAge(event: String, fields: Map<String, String>, args: List<String>, netId: String? = null) {
    runCatching {
        scriptEngine.dispatch(
            event,
            fail.terrible.dev.heidrun.script.EventData(
                network = netId ?: _state.value.activeNetworkId ?: "",
                buffer = _state.value.selectedBuffer,
                fields = fields, args = args,
            ),
        )
    }
}

/** Whether [nick]'s messages in [target], a channel or a private conversation, are ignored. */
internal fun IrcViewModel.ageSenderIgnored(netId: String, target: String, nick: String): Boolean =
    isIgnoredSender(
        netId, nick,
        if (isChannelTarget(target)) fail.terrible.dev.heidrun.data.IgnoreType.CHANNEL else fail.terrible.dev.heidrun.data.IgnoreType.PRIVATE,
    )

/** Deliver a decrypted inbound +AGE channel message into the chat buffer (shown with a padlock). */
internal fun IrcViewModel.appendIncomingAgeChat(channel: String, fromNick: String, text: String, netId: String? = null) {
    val net = netId ?: _state.value.activeNetworkId ?: return
    // Decrypted here, after the ignore list was applied to the line it came in, so it's applied again.
    if (ageSenderIgnored(net, channel, fromNick)) return
    append(bufKey(net, channel), from = fromNick, text = text,
           encryption = fail.terrible.dev.heidrun.crypto.E2eScheme.AGE)
}

/**
 * The bridge has flushed [peer]'s held PM queue to the wire, so any local echoes we drew as
 * pending are now genuinely sent: clear their pending flag. Keyed to [netId]'s PM buffer, since
 * each bridge is per-network. Mirrors the in-place message-edit pattern used elsewhere.
 */
internal fun IrcViewModel.markAgePmDelivered(netId: String, peer: String) {
    val key = bufKey(netId, peer)
    _state.update { st ->
        val buf = st.buffers[key] ?: return@update st
        if (buf.messages.none { it.pending }) return@update st
        val newLog = buf.log.mapMessages { if (it.pending) it.copy(pending = false) else it }
        st.copy(buffers = st.buffers + (key to buf.copy(log = newLog)))
    }
}

/**
 * Per-network +AGE bridges: one [AgeScriptBridge] per netId, sending, delivering, dispatching
 * and reading our nick on that network. A failed build isn't cached: if the identity isn't
 * ready yet (an inbound AGE line during startup or a CHATHISTORY replay), this returns null and
 * the next access retries.
 */
internal fun IrcViewModel.ageBridgeFor(netId: String?): fail.terrible.dev.heidrun.script.cap.AgeScriptBridge? {
    val net = netId ?: _state.value.activeNetworkId ?: return null
    ageBridges[net]?.let { return it }
    return synchronized(ageBridges) {
        ageBridges[net] ?: run build@{
            // Each guard must bail out of THIS builder run (return@build), not the inner elvis-RHS
            // run. Without the label, return@run targets the nearest enclosing run (the little
            // logging block), so the elvis just yields null and p/store/me come out nullable.
            val p = ageP ?: run { android.util.Log.w("AGEDBG", "ageBridgeFor($net) NULL: ageP null"); return@build null }
            val store = ageStore ?: run { android.util.Log.w("AGEDBG", "ageBridgeFor($net) NULL: ageStore null"); return@build null }
            val me = runCatching { ageIdentityStore.loadOrCreate(p) }.getOrNull() ?: run { android.util.Log.w("AGEDBG", "ageBridgeFor($net) NULL: identity load failed"); return@build null }
            fail.terrible.dev.heidrun.script.cap.AgeScriptBridge(
                p = p,
                me = me,
                store = store,
                sendPrivmsg = { chan, line -> scriptSendRaw(net, "PRIVMSG $chan :$line") },
                raiseSignal = { ev, fields, args -> dispatchAge(ev, fields, args, net) },
                myNick = { scriptNick(net) ?: _state.value.myNick },
                deliverChat = { chan, nick, text -> appendIncomingAgeChat(chan, nick, text, net) },
                onPmFlushed = { peer -> markAgePmDelivered(net, peer) },
                saveOutbox = { blob -> runCatching { repo.secretStore.setAgePmOutbox(net, blob.toByteArray(Charsets.UTF_8)) } },
                loadOutbox = { runCatching { repo.secretStore.getAgePmOutbox(net)?.toString(Charsets.UTF_8) }.getOrNull() },
                // Saved at once (commit), as nothing under a reservation is sent before it's kept.
                savedSeq = { slot -> ageSeqPrefs.getInt("$net|$slot", 0) },
                saveSeq = { slot, through -> ageSeqPrefs.edit().putInt("$net|$slot", through).commit() },
                // What each sender was last read at, so a restart doesn't read it again.
                savedSeen = { slot ->
                    val prefix = "$net|$slot|seen|"
                    ageSeqPrefs.all.mapNotNull { (k, v) -> if (k.startsWith(prefix) && v is Int) k.removePrefix(prefix) to v else null }.toMap()
                },
                saveSeen = { slot, fp, seq -> ageSeqPrefs.edit().putInt("$net|$slot|seen|$fp", seq).apply() },
                debug = { },
                onPmState = { peer, state, detail ->
                    val line = when (state) {
                        "NEGOTIATING" -> "*** " + appContext.getString(R.string.vm_age_negotiating, peer)
                        "ESTABLISHED" -> "*** " + appContext.getString(R.string.vm_age_established, peer)
                        "FAILED"      -> "*** " + appContext.getString(R.string.vm_age_failed, peer, detail)
                        "UNREADABLE"  -> "*** " + appContext.getString(R.string.vm_age_unreadable, peer)
                        "RENEWED"     -> "*** " + appContext.getString(R.string.vm_age_renewed, peer)
                        else          -> "*** +AGE with $peer: $state"
                    }
                    append(bufKey(net, peer), from = null, text = line, isLocal = true, doNotify = false)
                    if (state == "ESTABLISHED") playAppSound(AppSound.ENCRYPTED, peer)
                },
                onPmInterest = { peer ->
                    append(
                        bufKey(net, peer), from = null,
                        text = "*** " + appContext.getString(R.string.vm_age_offer, peer),
                        isLocal = true, doNotify = false,
                    )
                },
                onIdentConflict = { target, nick, newFp, pinnedFp, pinnedNick ->
                    // The key was not pinned and waits for the user. Say so in the buffer
                    // they're looking at, and notify, so a changed key can't pass unnoticed.
                    // A key known as someone else's is said to be theirs. Not for someone
                    // ignored there: the key is held all the same, and /age pending lists it.
                    if (!ageSenderIgnored(net, target, nick)) append(
                        bufKey(net, target), from = null,
                        text = "*** " + if (pinnedNick.isNotEmpty()) appContext.getString(R.string.vm_age_key_other_nick, nick, newFp.take(16), pinnedNick)
                            else appContext.getString(R.string.vm_age_key_warning, nick, newFp.take(16), pinnedFp.take(16)),
                        isLocal = true, doNotify = true,
                    )
                },
            ).also { ageBridges[net] = it }
        }
    }
}

/**
 * Re-drive the handshake for +AGE PMs held for [peer]: once the ratchet comes up the bridge
 * has flushed them; until then they stay pending. [bridge] is captured so a network switch
 * retries the right one.
 */
internal fun IrcViewModel.scheduleAgePmGrace(netId: String, peer: String, bridge: fail.terrible.dev.heidrun.script.cap.AgeScriptBridge?) {
    bridge ?: return
    val key = "$netId\u0000$peer"
    if (!agePmGracePending.add(key)) return
    viewModelScope.launch {
        try {
            // Re-drive the handshake with exponential backoff until the ratchet is up or the
            // attempt cap is reached. A 1:1 PM is never self-keyed on timeout, since the peer
            // couldn't decrypt a key only we hold; the message stays pending until both ends
            // are ready.
            repeat(AGE_PM_MAX_RETRIES) { attempt ->
                delay((AGE_PM_GRACE_MS shl attempt).coerceAtMost(AGE_PM_RETRY_CAP_MS))
                if (bridge.pmReady(peer)) return@launch          // ratchet up: outbox already flushed
                if (!bridge.retryPmHandshake(peer)) return@launch // no longer pending (disabled / failed)
            }
        } finally {
            agePmGracePending.remove(key)
        }
    }
}

internal fun IrcViewModel.scriptNetworkAllowed(url: String, resolve: Boolean): Boolean {
    val u = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
    val scheme = u.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return false           // no file:/content:/ftp:/…
    val host = u.host?.lowercase()?.trim('[', ']')?.takeIf { it.isNotEmpty() } ?: return false
    // Deny while a proxied network is live. Checked against networks that actually have a runtime,
    // so an unused proxied profile doesn't disable scripting everywhere. The engine gives us only
    // the URL, not the requesting network, so we cannot narrow this to "the script's network".
    val proxiedLive = _state.value.networks.any { n ->
        n.proxyType != fail.terrible.dev.heidrun.connection.ProxyType.NONE && runtimes.containsKey(n.id)
    }
    if (proxiedLive) return false
    if (isLocalOrPrivateHost(host)) return false                       // no device-local or LAN targets
    // Resolve LAST: every check above is decidable from the text, and resolving first would put
    // a plaintext lookup on the wire for a request we refuse anyway - including while proxied.
    if (resolve) {
        val addrs = runCatching { java.net.InetAddress.getAllByName(host) }.getOrNull() ?: return false
        if (addrs.isEmpty()) return false
        if (addrs.any { isPrivateAddress(it) }) return false   // any private answer denies
    }
    return true
}

/**
 * True for hosts a script has no business reaching: the device itself and the local network.
 * Literal addresses only, deliberately: resolving a name here would mean a blocking DNS lookup on
 * the script thread. A name that resolves into private space (DNS rebinding) is therefore NOT
 * caught; closing that needs the check to move next to the socket, after resolution.
 */
internal fun IrcViewModel.isLocalOrPrivateHost(host: String): Boolean {
    if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return true
    if (host.contains(':')) {                                          // IPv6 literal
        val h = host.substringBefore('%')
        if (h == "::1" || h == "::") return true
        val p = h.removePrefix("::").lowercase()
        return p.startsWith("fc") || p.startsWith("fd") || p.startsWith("fe80")
    }
    val o = host.split('.')
    if (o.size != 4) return false                                      // not an IPv4 literal
    val b = o.map { it.toIntOrNull() ?: return false }
    if (b.any { it !in 0..255 }) return false
    return when {
        b[0] == 127 || b[0] == 0 -> true                               // loopback / this-host
        b[0] == 10 -> true                                             // 10/8
        b[0] == 192 && b[1] == 168 -> true                             // 192.168/16
        b[0] == 172 && b[1] in 16..31 -> true                          // 172.16/12
        b[0] == 169 && b[1] == 254 -> true                             // link-local (incl. metadata)
        b[0] == 100 && b[1] in 64..127 -> true                         // CGNAT 100.64/10
        else -> false
    }
}

/**
 * True for a RESOLVED address a script must not reach. CGNAT and IPv6 ULA are checked by hand:
 * the JDK covers loopback/any/link-local/IPv4-site-local, but Inet6Address.isSiteLocalAddress
 * only matches the deprecated fec0::/10, not fc00::/7.
 */
internal fun IrcViewModel.isPrivateAddress(a: java.net.InetAddress): Boolean {
    if (a.isLoopbackAddress || a.isAnyLocalAddress || a.isLinkLocalAddress ||
        a.isSiteLocalAddress || a.isMulticastAddress
    ) return true
    val raw = a.address
    if (raw.size == 4) {
        val o0 = raw[0].toInt() and 0xff
        val o1 = raw[1].toInt() and 0xff
        if (o0 == 100 && o1 in 64..127) return true                    // CGNAT 100.64/10
        return false
    }
    if (raw.size == 16) {
        val f = raw[0].toInt() and 0xfe
        if (f == 0xfc) return true                                      // ULA fc00::/7
    }
    return false
}

/**
 * Trivial recomposition trigger for the compose-input lock badge: bumped on
 * every key set/clear so UI observers re-read getE2eKeyInfo from a stable
 * snapshot. State-flow-driven so we don't need to plumb a separate event
 * bus or expose the keystore directly to compose.
 */
internal fun IrcViewModel.bumpE2eKeyVersion() {
    _state.update { it.copy(e2eKeyVersion = it.e2eKeyVersion + 1) }
}

fun IrcViewModel.scriptRegisterLauncher(id: String, label: String, command: String) {
    _scriptLaunchers.value = _scriptLaunchers.value.filterNot { it.id == id } + ScriptLauncher(id, label, command)
}

fun IrcViewModel.scriptUnregisterLauncher(id: String) { _scriptLaunchers.value = _scriptLaunchers.value.filterNot { it.id == id } }

/** Called by a script through the host: queue a pick for the UI to prompt about. */
fun IrcViewModel.scriptMediaPick(
    network: String?,
    buffer: String?,
    mimeFilter: String,
    owner: String,
    userInitiated: Boolean,
    onResult: (fail.terrible.dev.heidrun.script.ScriptMediaRef?) -> Unit,
) {
    viewModelScope.launch(Dispatchers.Main.immediate) {
        // One at a time: a second request while a prompt is up is refused rather than
        // queued, so a looping script cannot stack dialogs over the app.
        if (_scriptFilePick.value != null) {
            onResult(null)
            return@launch
        }
        val quietUntil = scriptPickQuietUntil[owner] ?: 0L
        if (!userInitiated && System.currentTimeMillis() < quietUntil) {
            onResult(null)
            return@launch
        }
        scriptPickCallback = onResult
        scriptPickOwner = owner
        _scriptFilePick.value = ScriptFilePick(
            id = java.util.UUID.randomUUID().toString(),
            mimeFilter = mimeFilter.ifBlank { "*/*" },
            buffer = scriptPickPlace(network, buffer),
        )
    }
}

/** Resolve [owner]'s token back to what the host needs to read the file. */
fun IrcViewModel.scriptMediaSource(token: String, owner: String): Triple<android.net.Uri, String, String>? {
    val grant = scriptMediaTokens[token]?.takeIf { it.owner == owner } ?: return null
    val uri = grant.uri
    val name = queryDisplayName(uri) ?: "file"
    val mime = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
        ?: "application/octet-stream"
    return Triple(uri, name, mime)
}

/**
 * Scratch directory for script uploads, which stage their body before sending it. Emptied
 * on first use in a process, which clears anything a killed upload left behind.
 */
fun IrcViewModel.scriptUploadCacheDir(): java.io.File = synchronized(scriptUploadDirLock) {
    val dir = java.io.File(appContext.cacheDir, "script_upload")
    if (!scriptUploadDirSwept) {
        scriptUploadDirSwept = true
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }
    dir.apply { mkdirs() }
}

fun IrcViewModel.scriptOpenMedia(uri: android.net.Uri): java.io.InputStream? =
    runCatching { appContext.contentResolver.openInputStream(uri) }.getOrNull()

fun IrcViewModel.scriptMountView(view: fail.terrible.dev.heidrun.script.ScriptView) { _scriptView.value = view }

/**
 * Show a transient toast for a script's `toast <text>` statement. Script work runs on the
 * engine thread, so hop to the main thread; [appContext] keeps it safe if no Activity is up.
 */
fun IrcViewModel.scriptToast(message: String) {
    if (message.isBlank()) return
    android.os.Handler(android.os.Looper.getMainLooper()).post {
        feedback(message, Feedback.RESULT)
    }
}

/**
 * A script's `speak`: said while Heidrun is open, Scripts can speak is on and Do not disturb is
 * off, a few lines at a time at most so a script can't chatter. [interrupt] stops what's being
 * said first.
 */
fun IrcViewModel.scriptSpeak(text: String, interrupt: Boolean) {
    val s = _state.value.settings
    if (!s.scriptsCanSpeak || dndActive() || !AppVisibility.isForeground) return
    if (!scriptSpeechAllowed(System.currentTimeMillis())) return
    // A script's line is cut at 500 characters, with "…" so the cut is heard.
    val line = fail.terrible.dev.heidrun.ui.shortened(stripIrcFormatting(text), 500)
    android.os.Handler(android.os.Looper.getMainLooper()).post {
        if (interrupt) stopSpeaking()
        speakNow(line)
    }
}

/** A script's `stfu`. */
fun IrcViewModel.scriptStopSpeaking() {
    android.os.Handler(android.os.Looper.getMainLooper()).post { stopSpeaking() }
}

/** A script's `dnd on | off | <minutes>`. */
fun IrcViewModel.scriptDnd(arg: String) {
    val until = when {
        arg.equals("on", ignoreCase = true) -> DND_UNTIL_OFF
        arg.equals("off", ignoreCase = true) -> null
        else -> arg.toLongOrNull()?.takeIf { it in 1..10_080 }?.let { System.currentTimeMillis() + it * 60_000L } ?: return
    }
    android.os.Handler(android.os.Looper.getMainLooper()).post { setDnd(until) }
}

/** A script's `flash`: the screen's edge flashes once, as for a mention, while Heidrun is open. */
fun IrcViewModel.scriptFlash() {
    if (dndActive() || !AppVisibility.isForeground || !scriptAlertAllowed("flash")) return
    mentionFlash.tryEmit(Unit)
}

/** A script's `vibrate [mention | private | short]`: one of Heidrun's patterns, if vibration is on. */
fun IrcViewModel.scriptVibrate(kind: String) {
    val s = _state.value.settings
    if (!s.appHapticsEnabled || dndActive() || !AppVisibility.isForeground || !scriptAlertAllowed("vibrate")) return
    val sound = when (kind.lowercase(java.util.Locale.ROOT)) {
        "mention" -> AppSound.MENTION
        "private" -> AppSound.PRIVATE
        else -> AppSound.MESSAGE
    }
    runCatching { appHaptics.play(sound, s.appHapticType, s.appHapticStrength, s.appHapticWhenSilent) }
}

/**
 * A script's `sound <name>`: one of Heidrun's own sounds, such as mention, join or dcc, as the
 * app sounds settings have them, with its caption when captions are on.
 */
fun IrcViewModel.scriptSound(name: String) {
    val sound = scriptSoundNamed(name) ?: return
    if (!scriptAlertAllowed("sound")) return
    android.os.Handler(android.os.Looper.getMainLooper()).post { playAppSound(sound) }
}

/** The app sound a script names, or null. */
internal fun scriptSoundNamed(name: String): AppSound? = when (name.lowercase(java.util.Locale.ROOT)) {
    "message" -> AppSound.MESSAGE; "action" -> AppSound.ACTION; "notice" -> AppSound.NOTICE
    "private" -> AppSound.PRIVATE; "mention" -> AppSound.MENTION; "highlight" -> AppSound.HIGHLIGHT_WORD
    "join" -> AppSound.JOIN; "part" -> AppSound.PART; "quit" -> AppSound.QUIT; "nick" -> AppSound.NICK
    "topic" -> AppSound.TOPIC; "typing" -> AppSound.TYPING; "invite" -> AppSound.INVITE
    "kick" -> AppSound.KICKED; "dcc" -> AppSound.DCC_OFFER; "online" -> AppSound.NOTIFY_ONLINE
    "offline" -> AppSound.NOTIFY_OFFLINE; "connected" -> AppSound.CONNECTED; "disconnected" -> AppSound.DISCONNECTED
    "op" -> AppSound.OP; "deop" -> AppSound.DEOP; "voice" -> AppSound.VOICE; "devoice" -> AppSound.DEVOICE
    "banned" -> AppSound.BANNED; "locked" -> AppSound.LOCKED; "netsplit" -> AppSound.NETSPLIT; "knock" -> AppSound.KNOCK
    "identify" -> AppSound.IDENTIFY; "identified" -> AppSound.IDENTIFIED; "identifyfailed" -> AppSound.IDENTIFY_FAILED
    "memo" -> AppSound.MEMO; "wallops" -> AppSound.WALLOPS
    "connectfailed" -> AppSound.CONNECT_FAILED
    "sendfailed" -> AppSound.SEND_FAILED
    "away" -> AppSound.AWAY
    "ctcp" -> AppSound.CTCP
    "dccdone" -> AppSound.DCC_DONE
    "dccfailed" -> AppSound.DCC_FAILED
    "encrypted" -> AppSound.ENCRYPTED
    "unencrypted" -> AppSound.UNENCRYPTED
    "laghigh" -> AppSound.LAG_HIGH
    "lagok" -> AppSound.LAG_OK
    else -> null
}

/**
 * A script's `notify <text>`: a notification in the Scripts category, opening the buffer the
 * script ran in. Posted without sound during Do not disturb.
 */
fun IrcViewModel.scriptNotify(text: String, network: String? = null, buffer: String? = null) {
    if (!_state.value.settings.notificationsEnabled || !scriptAlertAllowed("notify")) return
    // The buffer the script ran in; one with no buffer (a timer, say) uses the one on screen.
    val (netId, buffer) = if (!network.isNullOrBlank() && !buffer.isNullOrBlank()) network to buffer
        else splitKey(_state.value.selectedBuffer)
    runCatching { notifier.notifyScript(netId, buffer, stripIrcFormatting(text).take(1000), silent = dndActive()) }
}

/** Each kind of script alert: at most [SCRIPT_SPEECH_BURST] in any [SCRIPT_SPEECH_WINDOW_MS]. */
private fun IrcViewModel.scriptAlertAllowed(kind: String): Boolean {
    val now = System.currentTimeMillis()
    val times = scriptAlertTimes.getOrPut(kind) { ArrayDeque() }
    return synchronized(times) {
        while (times.isNotEmpty() && now - times.first() > SCRIPT_SPEECH_WINDOW_MS) times.removeFirst()
        if (times.size >= SCRIPT_SPEECH_BURST) false else { times.addLast(now); true }
    }
}

/** Script speech: at most [SCRIPT_SPEECH_BURST] lines in any [SCRIPT_SPEECH_WINDOW_MS]. */
private fun IrcViewModel.scriptSpeechAllowed(nowMs: Long): Boolean = synchronized(scriptSpeechTimes) {
    while (scriptSpeechTimes.isNotEmpty() && nowMs - scriptSpeechTimes.first() > SCRIPT_SPEECH_WINDOW_MS) scriptSpeechTimes.removeFirst()
    if (scriptSpeechTimes.size >= SCRIPT_SPEECH_BURST) return false
    scriptSpeechTimes.addLast(nowMs)
    true
}

private const val SCRIPT_SPEECH_BURST = 5
private const val SCRIPT_SPEECH_WINDOW_MS = 5_000L

/** Read-only display metrics for the script `$screen.*` capability (see HeidrunScriptHost). */
fun IrcViewModel.scriptScreenInfo(key: String): String {
    val cfg = appContext.resources.configuration
    return when (key) {
        "landscape" -> if (cfg.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) "1" else "0"
        "width" -> cfg.screenWidthDp.toString()
        "height" -> cfg.screenHeightDp.toString()
        "tv" -> if ((cfg.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK) ==
            android.content.res.Configuration.UI_MODE_TYPE_TELEVISION) "1" else "0"
        // A screen reader (or other spoken feedback) is on, so a script can describe more.
        "reader" -> if ((appContext.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)
            ?.isTouchExplorationEnabled == true) "1" else "0"
        "dnd" -> if (dndActive()) "1" else "0"
        // 0 when the system's Remove animations is on.
        "motion" -> if (android.provider.Settings.Global.getFloat(appContext.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) "0" else "1"
        else -> ""
    }
}

/**
 * Single entry point for every script `age.*` call (the host delegates here)
 * encrypts and transmits to peers through [ageBridge]. Solo practice needs no bridge at all.
 */
fun IrcViewModel.scriptAgeCapability(name: String, args: List<String>): String = when (name) {
    "age.me"   -> scriptAgeMe()
    "age.rand" -> scriptAgeRand(args.getOrNull(0)?.toIntOrNull() ?: 16)
    "age.sha"  -> scriptAgeSha(args.getOrNull(0) ?: "")
    "age.join" -> { if (scriptInChannel(args.getOrNull(0) ?: "")) ageBridge?.let { it.announceIdent(args.getOrNull(0) ?: ""); it.call("age.join", args) }; "" }
    "age.host" -> { if (scriptInChannel(args.getOrNull(0) ?: "")) ageBridge?.hostTable(args.getOrNull(0) ?: ""); "" }
    "age.send" -> {                                                          // [chan, tokens…]
        // local echo of my own move lands now, tagged with the channel it belongs to so a script
        // (or a game framework) can route it by $chan exactly like an inbound peer message.
        raiseAgeMsg(scriptMe(), args.drop(1), args.getOrNull(0) ?: "")
        if (scriptInChannel(args.getOrNull(0) ?: "")) ageBridge?.call("age.send", args)  // + peers (fail-closed until keyed)
        ""
    }
    "age.close" -> { args.getOrNull(0)?.takeIf { it.isNotEmpty() }?.let { ageBridge?.closeGame(it) }; "" }  // drop keys/roster for a closed table
    "age.purge" -> {                                                        // [chan] drop queued flood for a closed table
        val chan = args.getOrNull(0)?.takeIf { it.isNotEmpty() }
        val net = _state.value.activeNetworkId
        if (chan != null && net != null) {
            // Match by PRIVMSG target, not the AGE payload: FRAG hides its gameId inside a base64
            // wrapper, but the outbound line is `PRIVMSG <chan> :AGE (MSG|FRAG) …`, so the target
            // scopes the purge to this channel and never touches another game's / chat's fragments.
            val prefix = "PRIVMSG $chan :AGE "
            runtimes[net]?.client?.purgeOutbound { line ->
                line.startsWith(prefix) &&
                    line.substring(prefix.length).substringBefore(' ').let { it == "MSG" || it == "FRAG" }
            }
        }
        ""
    }
    "age.local" -> { args.firstOrNull()?.let { raiseAgeMsg(it, args.drop(1)) }; "" }  // practice bots (local only)
    "age.seal" -> {                                                         // [fp, c1, c2]
        val fp = args.firstOrNull()
        if (fp == scriptMe()) raiseAgeDeal(fp, args.drop(1).joinToString(" "))         // my hole, locally
        else ageBridge?.takeIf { it.ready(it.activeChannel()) }?.call("age.seal", args) // seal to a peer
        ""
    }
    else -> ageBridge?.call(name, args) ?: ""
}

fun IrcViewModel.scriptEcho(network: String?, buffer: String?, from: String?, text: String) {
    val net = network ?: _state.value.activeNetworkId ?: return
    val buf = buffer ?: _state.value.selectedBuffer.takeIf { it.isNotBlank() } ?: return
    // Local, so one right after a command you typed is read as that command's result.
    append(bufKey(net, buf), from = from, text = text, isLocal = true, doNotify = false)
}

fun IrcViewModel.scriptSendMessage(network: String?, buffer: String, text: String) {
    val net = network ?: _state.value.activeNetworkId ?: return
    // As for typed text: the server window and the raw log are not message targets, a DCC chat
    // goes over its own connection, and nothing is shown as sent while the network is down.
    if (isPseudoBuffer(buffer)) {
        append(resolveBufferKey(net, buffer), from = null, text = "*** " + appContext.getString(R.string.vm_server_buffer_text), isLocal = true, doNotify = false)
        return
    }
    if (isDccChatBufferName(buffer)) {
        sendDccChatLine(resolveBufferKey(net, buffer), text, isAction = false)
        return
    }
    val rt = runtimes[net] ?: return
    if (!rt.client.isConnectedNow() && _state.value.connections[net]?.connected != true) {
        append(resolveBufferKey(net, buffer), from = null, text = "*** " + appContext.getString(R.string.vm_not_connected), isLocal = true, doNotify = false)
        return
    }
    // Script output is generated rather than typed, so it often runs long, and it goes after
    // what the user types.
    viewModelScope.launch(IrcClient.AutomaticSend()) {
        runCatching {
            // With echo-message the server's copy shows the line; without it, it is shown here.
            // An +AGE target refuses plain sends, so nothing is shown for one.
            val showLocally = !rt.client.hasCap("echo-message") && !ageOn(net, buffer)
            val key = resolveBufferKey(net, buffer)
            if (encryptionRemovedHoldsBack(net, buffer)) return@runCatching
            if (otrHoldsBack(net, key, buffer)) return@runCatching
            val myNick = _state.value.connections[net]?.myNick ?: _state.value.myNick
            val enc = localEncryption(net, buffer)
            for (chunk in outgoingChunks(net, buffer, text)) {
                rt.client.privmsg(buffer, chunk)
                if (showLocally) append(key, from = myNick, text = chunk, isLocal = true, encryption = enc)
            }
        }
    }
}

fun IrcViewModel.scriptSendRaw(network: String?, line: String) {
    val net = network ?: _state.value.activeNetworkId
    if (net == null) {
        return
    }
    val rt = runtimes[net]
    if (rt == null) {
        return
    }
    launchLogged { withContext(IrcClient.AutomaticSend()) { rt.client.sendRaw(line) } }
}

fun IrcViewModel.scriptNick(network: String?): String? {
    val net = network ?: _state.value.activeNetworkId ?: return _state.value.myNick
    return _state.value.connections[net]?.myNick ?: _state.value.myNick
}

fun IrcViewModel.scriptActiveNetwork(): String? = _state.value.activeNetworkId

/** The network [named] by its name or id, else the script's own [network], else the active one. */
private fun IrcViewModel.scriptNetOf(named: String?, network: String?): String? {
    val st = _state.value
    val n = named?.trim()?.takeIf { it.isNotEmpty() }
    if (n != null) {
        return st.networks.firstOrNull { it.id == n }?.id
            ?: st.networks.firstOrNull { it.name.equals(n, ignoreCase = true) }?.id
    }
    return network ?: st.activeNetworkId
}

/** Membership prefixes of [netId]: the usual ones and any its PREFIX adds. */
private fun IrcViewModel.prefixChars(netId: String): String =
    "~&@%+" + (_state.value.connections[netId]?.prefixSymbols ?: "")

/** [chan]'s nicklist on [netId], each as (prefixes, nick). */
private fun IrcViewModel.scriptMembers(netId: String, chan: String): List<Pair<String, String>> {
    val st = _state.value
    val key = st.nicklists.keys.firstOrNull { k ->
        val (n, b) = splitKey(k); n == netId && casefoldText(netId, b) == casefoldText(netId, chan)
    } ?: return emptyList()
    val prefixes = prefixChars(netId)
    return st.nicklists[key].orEmpty().map { d -> d.takeWhile { it in prefixes } to d.trimStart { it in prefixes } }
}

/**
 * Lists for scripts: "networks", the connected networks by name; "chans", the channels you're in
 * on a network (args: network); "nicks", the people in a channel (args: channel, network).
 */
fun IrcViewModel.scriptIrcList(network: String?, name: String, args: List<String>): List<String> {
    val st = _state.value
    return when (name) {
        "networks" -> st.networks.filter { st.connections[it.id]?.connected == true }.map { it.name }
        "chans" -> {
            val net = scriptNetOf(args.getOrNull(0), network) ?: return emptyList()
            st.nicklists.keys.map { splitKey(it) }.filter { (n, b) -> n == net && b.isNotEmpty() && b[0] in LIKELY_CHANNEL_PREFIXES }.map { it.second }.sorted()
        }
        "nicks" -> {
            val chan = args.getOrNull(0)?.trim().orEmpty()
            val net = scriptNetOf(args.getOrNull(1), network) ?: return emptyList()
            scriptMembers(net, chan).map { it.second }
        }
        else -> emptyList()
    }
}

/**
 * Values for scripts: "usercount" and "topic" of a channel (args: channel, network); "isop",
 * "ishop", "isvoice" and "ison" for a nick in a channel (args: nick, channel, network), "true" or
 * "false". An owner or admin counts as op, as they are ops with more.
 */
fun IrcViewModel.scriptIrcValue(network: String?, name: String, args: List<String>): String {
    val st = _state.value
    return when (name) {
        "usercount", "topic" -> {
            val chan = args.getOrNull(0)?.trim().orEmpty()
            val net = scriptNetOf(args.getOrNull(1), network) ?: return ""
            if (name == "usercount") scriptMembers(net, chan).size.toString()
            else st.buffers.entries.firstOrNull { (k, _) ->
                val (n, b) = splitKey(k); n == net && casefoldText(net, b) == casefoldText(net, chan)
            }?.value?.topic.orEmpty()
        }
        "isop", "ishop", "isvoice", "ison" -> {
            val nick = args.getOrNull(0)?.trim().orEmpty()
            val chan = args.getOrNull(1)?.trim().orEmpty()
            val net = scriptNetOf(args.getOrNull(2), network) ?: return "false"
            val p = scriptMembers(net, chan).firstOrNull { casefoldText(net, it.second) == casefoldText(net, nick) }?.first
                ?: return "false"
            when (name) {
                "isop" -> p.any { it in "~&@" }
                "ishop" -> '%' in p
                "isvoice" -> '+' in p
                else -> true
            }.toString()
        }
        // $address(nick): their nick!user@host, when it's been seen.
        "address" -> {
            val nick = args.getOrNull(0)?.trim().orEmpty()
            val net = scriptNetOf(args.getOrNull(1), network) ?: return ""
            runtimes[net]?.client?.userHostOf(nick)?.let { "$nick!$it" }.orEmpty()
        }
        // $account: yours; $account(nick): theirs, as account-notify and account tags have told.
        "account" -> {
            val nick = args.getOrNull(0)?.trim().orEmpty()
            val net = scriptNetOf(args.getOrNull(1), network) ?: return ""
            if (nick.isEmpty()) st.connections[net]?.myAccount.orEmpty()
            else runtimes[net]?.client?.accountOf(nick).orEmpty()
        }
        "away", "awaymsg" -> {
            val net = scriptNetOf(args.getOrNull(0), network) ?: return if (name == "away") "false" else ""
            if (name == "away") (net in awayMessages).toString() else awayMessages[net].orEmpty()
        }
        "chanmodes" -> {
            val chan = args.getOrNull(0)?.trim().orEmpty()
            val net = scriptNetOf(args.getOrNull(1), network) ?: return ""
            st.buffers.entries.firstOrNull { (k, _) ->
                val (n, b) = splitKey(k); n == net && casefoldText(net, b) == casefoldText(net, chan)
            }?.value?.modeString.orEmpty()
        }
        "lag" -> scriptNetOf(args.getOrNull(0), network)?.let { st.connections[it]?.lagMs?.toString() }.orEmpty()
        "server" -> scriptNetOf(args.getOrNull(0), network)?.let { n -> st.networks.firstOrNull { it.id == n }?.host }.orEmpty()
        // $sysinfo: the line /sysinfo sends; $sysinfo(part): one part. A part that says more about
        // you only when it's switched on in Sysinfo, as /sysinfo itself sends it. Nothing while
        // System info is off.
        "sysinfo" -> {
            if (!st.settings.sysinfoEnabled) return ""
            val key = args.getOrNull(0)?.trim()?.lowercase().orEmpty()
            if (key.isEmpty()) return buildSysInfoLine(st.settings.sysinfoParts)
            val part = SYSINFO_PART_LIST.firstOrNull { it.key == key } ?: return ""
            if (part.revealing && key !in st.settings.sysinfoParts) "" else sysInfoPart(key).orEmpty()
        }
        else -> ""
    }
}

fun IrcViewModel.scriptActiveBuffer(): String? = _state.value.selectedBuffer.takeIf { it.isNotBlank() }

fun IrcViewModel.scriptSetting(key: String): String? = when (key) {
    "applang", "lang" -> java.util.Locale.getDefault().language.ifBlank { "en" }
    else -> null
}

/**
 * Egress policy for script HTTP (`http.get` / `http.post`). Fails closed. Script HTTP connects
 * directly with local DNS, so while any live network uses a proxy (e.g. Tor), scripts may not
 * make requests at all.
 */
fun IrcViewModel.scriptNetworkAllowed(url: String): Boolean = scriptNetworkAllowed(url, resolve = false)

/**
 * Enforcing check for the HTTP path: resolves the host and tests every address, closing the
 * literal-form gaps in [isLocalOrPrivateHost]. Blocking. Known gap: HttpURLConnection resolves
 * again when connecting.
 */
fun IrcViewModel.scriptNetworkAllowedResolved(url: String): Boolean = scriptNetworkAllowed(url, resolve = true)

/** Whether a script may load the image at [url]: Let scripts load images is on, and the address is one it may reach. Blocking. */
fun IrcViewModel.scriptImageAllowed(url: String): Boolean =
    _state.value.settings.scriptImagesEnabled && scriptNetworkAllowedResolved(url)

fun IrcViewModel.scriptAppCommand(network: String?, buffer: String?, line: String) {
    // One line: a value such as a multiline message's text can't start a second command.
    val cmd = scriptCommandLine(line)
    if (cmd.isEmpty()) return
    // The .hex backend forwards permitted bare verbs here (e.g. "join #chan", "mode #chan +m").
    // sendInput treats a leading '/' as a command and anything else as literal chat, so restore
    // the slash the script author omitted. An explicit '/' from the script is kept as-is.
    val raw = if (cmd.startsWith("/")) cmd else "/$cmd"
    // Run the command against the network and buffer the dispatch came from, not whichever
    // buffer is selected.
    val originKey = if (!network.isNullOrBlank() && !buffer.isNullOrBlank()) bufKey(network, buffer) else null
    // A script's commands go after what the user types, as its messages do.
    if (originKey != null && _state.value.buffers.containsKey(originKey)) {
        sendInputInternal(raw, 0, originKey, automatic = true)
        return
    }
    // No resolvable origin buffer (e.g. a signal raised with no buffer context). Falling back to
    // the selected buffer is only safe when the command belongs to the network being looked at;
    // otherwise drop it rather than fire it into an unrelated network, and say why.
    val active = _state.value.activeNetworkId
    if (!network.isNullOrBlank() && active != null && network != active) {
        android.util.Log.w(
            "IrcViewModel",
            // The verb only: the rest can hold a password, as an IDENTIFY does.
            "scriptAppCommand dropped: network=$network active=$active and no origin buffer for '${cmd.trim().substringBefore(' ')}'"
        )
        return
    }
    sendInputInternal(raw, 0, automatic = true)
}

// ── What the UI calls: managing scripts, their file picks and views ──

/**
 * Load scripts, once. Called as the ViewModel starts, so scripts run when the app starts in
 * the background (after a reboot, or restarted by the keep-alive service) with no screen
 * open; the UI's call is then a no-op.
 */
fun IrcViewModel.initScripts() {
    if (scriptsStarted) return
    scriptsStarted = true
    _scriptLaunchers.value = emptyList()
    runCatching { scriptManager.reloadAll() }
    refreshScripts()
}

/** Switch one of a script's options from the Scripts screen. */
fun IrcViewModel.setScriptOption(script: String, option: String, on: Boolean) { scriptManager.setOption(script, option, on); refreshScripts() }

/** Set one of a script's text or number options from the Scripts screen. */
fun IrcViewModel.setScriptOptionValue(script: String, option: String, value: String) { scriptManager.setOptionValue(script, option, value); refreshScripts() }

fun IrcViewModel.setScriptEnabled(name: String, enabled: Boolean) { beforeScriptReload(); scriptManager.setEnabled(name, enabled); refreshScripts() }

fun IrcViewModel.installScript(name: String, source: String) { beforeScriptReload(); scriptManager.install(name, source); refreshScripts() }

fun IrcViewModel.removeScript(name: String) { beforeScriptReload(); scriptManager.remove(name); refreshScripts() }

fun IrcViewModel.reloadScripts() { beforeScriptReload(); scriptManager.reloadAll(); refreshScripts() }

fun IrcViewModel.readScript(name: String): String? = scriptManager.read(name)

/** Called by the UI once the user has picked a file or declined. */
fun IrcViewModel.scriptFilePickResult(uri: android.net.Uri?) {
    val cb = scriptPickCallback
    val owner = scriptPickOwner
    scriptPickCallback = null
    scriptPickOwner = null
    _scriptFilePick.value = null
    if (cb == null || owner == null) return
    if (uri == null) {
        scriptPickQuietUntil[owner] = System.currentTimeMillis() + IrcViewModel.SCRIPT_PICK_QUIET_MS
        cb(null)
        return
    }
    viewModelScope.launch(Dispatchers.IO) {
        val name = queryDisplayName(uri) ?: "file"
        val mime = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
            ?: "application/octet-stream"
        val size = runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !c.isNull(idx)) c.getLong(idx) else -1L
                } else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        val token = java.util.UUID.randomUUID().toString()
        scriptMediaTokens[token] = ScriptMediaGrant(uri, owner)
        withContext(Dispatchers.Main) {
            cb(fail.terrible.dev.heidrun.script.ScriptMediaRef(token, name, mime, size))
        }
    }
}

fun IrcViewModel.closeScriptView() {
    _scriptView.value = null
    // Also tell the script to stop driving its view; otherwise a pending timer (e.g. poker's
    // scheduled bot loop) re-renders and the table pops straight back. Generic signal that any
    // view-mounting script can listen for to halt.
    runCatching {
        scriptEngine.dispatch(
            "SIGNAL:VIEW_CLOSED",
            fail.terrible.dev.heidrun.script.EventData(
                network = _state.value.activeNetworkId ?: "",
                buffer = splitKey(_state.value.selectedBuffer).second,
            ),
        )
    }
}

/** Run a launcher's command/signal (opens its view). */
fun IrcViewModel.runScriptLauncher(command: String) = runScriptAction(command, emptyList())

/** A tap inside a mounted script view -> run the alias or fire the signal named by the button. */
fun IrcViewModel.scriptViewAction(actionId: String, args: List<String>) = runScriptAction(actionId, args)

/**
 * Fired by the script view screen when the device rotates while a script view is mounted,
 * so a layout-aware script (poker) can re-render for the new orientation. Scripts opt in
 * with `on SIGNAL:screenchange { ... }`; scripts without a handler are unaffected.
 */
fun IrcViewModel.scriptScreenChanged() {
    viewModelScope.launch(Dispatchers.Main.immediate) {
        runCatching {
            scriptEngine.dispatch(
                "SIGNAL:screenchange",
                fail.terrible.dev.heidrun.script.EventData(network = "", buffer = ""),
            )
        }
    }
}
