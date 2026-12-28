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
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heidrun.connection.ProxyType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Send [i] to the keep-alive service after a short pause, replacing any update still waiting.
 * Starts the service when it isn't running and the app may; otherwise shows a plain notification.
 */
internal fun IrcViewModel.postKeepAliveUpdate(i: Intent, netId: String, label: String, status: String) {
    keepAliveUpdateJob?.cancel()
    keepAliveUpdateJob = viewModelScope.launch {
        delay(KEEPALIVE_UPDATE_COALESCE_MS)
        runCatching {
            when {
                KeepAliveService.isRunning -> appContext.startService(i)
                AppVisibility.canStartForegroundService() -> {
                    KeepAliveService.startRequested = true
                    ContextCompat.startForegroundService(appContext, i)
                }
                else -> notifier.showConnection(netId, label, status)
            }
        }.onFailure {
            KeepAliveService.startRequested = false
            runCatching { notifier.showConnection(netId, label, status) }
        }
    }
}

/**
 * Stop the keep-alive service, dropping any update still waiting to be sent. Does nothing when
 * it is neither running nor starting, since the stop request would create it first.
 */
internal fun IrcViewModel.stopKeepAliveService() {
    keepAliveUpdateJob?.cancel()
    keepAliveUpdateJob = null
    lastNotifLabel = null
    lastNotifStatus = null
    if (!KeepAliveService.isRunning && !KeepAliveService.startRequested) return
    runCatching {
        appContext.startService(Intent(appContext, KeepAliveService::class.java).apply { action = KeepAliveService.ACTION_STOP })
    }
}

/** How long the plain connection notification waits for the keep-alive service to go. */
internal const val KEEPALIVE_STOP_WAIT_MS = 5_000L

/** How long between repeated alerts, as Signal waits. */
internal const val REPEAT_ALERT_INTERVAL_MS = 2 * 60_000L

/**
 * Waits [ms] by the clock, the time the phone sleeps included, waking it when it's due, as an
 * alarm does: a coroutine's delay counts only the time the phone is awake. Android may hold the
 * alarm back a little, or longer in its deepest sleep. Runs on, and resumes on, the main thread,
 * unless called elsewhere. The alarm keeps the phone awake only while it's handled: [holdAwakeMs]
 * keeps it awake that long after, at most, for what the caller does next on another thread.
 */
internal suspend fun IrcViewModel.awaitWakeUp(ms: Long, tag: String, holdAwakeMs: Long = 0L) {
    val am = appContext.getSystemService(android.app.AlarmManager::class.java) ?: return delay(ms)
    kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
        val listener = android.app.AlarmManager.OnAlarmListener {
            if (holdAwakeMs > 0) runCatching {
                appContext.getSystemService(android.os.PowerManager::class.java)
                    ?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, tag)?.acquire(holdAwakeMs)
            }
            if (cont.isActive) cont.resumeWith(Result.success(Unit))
        }
        am.set(
            android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, android.os.SystemClock.elapsedRealtime() + ms,
            tag, listener, android.os.Handler(android.os.Looper.getMainLooper()),
        )
        cont.invokeOnCancellation { runCatching { am.cancel(listener) } }
    }
}

/**
 * Alert again for [bufferKey]'s notification, up to Repeat alerts times, while it's still in the
 * shade and Heidrun isn't on screen. A newer message starts the count again; reading or
 * dismissing the conversation, or muting it, ends it, as does turning Repeat alerts or these
 * notifications off meanwhile. [sound] is Heidrun's own for it, from [from], played again with
 * each repeat when Play sounds in the background is on, as it was with the first alert, or
 * the reminder's in its place when that's on.
 */
internal fun IrcViewModel.scheduleRepeatAlerts(bufferKey: String, privateMessage: Boolean, sound: AppSound? = null, from: String? = null) {
    repeatAlertJobs.remove(bufferKey)?.cancel()
    val times = _state.value.settings.repeatAlerts
    if (times <= 0) return
    val (netId, bufferName) = splitKey(bufferKey)
    // Immediate: an alarm's wake lock lasts only while it's handled, so the repeat runs then.
    val job = appScope.launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
        repeat(times) { done ->
            awaitWakeUp(REPEAT_ALERT_INTERVAL_MS, "Heidrun:repeat-alert")
            if (AppVisibility.isForeground || isBufferMuted(bufferKey)) return@launch
            // The settings as they are now, not as they were when the message came in.
            val now = _state.value.settings
            if (done >= now.repeatAlerts || !now.notificationsEnabled || dndOn(now.dndUntilMs) ||
                !(if (privateMessage) now.notifyOnPrivateMessages else now.notifyOnHighlights)) return@launch
            // Read or dismissed meanwhile: that's the end of it, before it counts as an alert.
            if (!notifier.isShowing(netId, bufferName)) return@launch
            // A repeat is an alert as any other: several due together sound once, and not in a flood.
            val verdict = askSoundGate(sound ?: if (privateMessage) AppSound.PRIVATE else AppSound.MENTION)
            if (!verdict.sound && !verdict.vibrate) return@repeat
            val ownSound = backgroundSoundsOn()
            // With Vibrate in the background on, Heidrun's vibration in place of the category's
            // and Vibrate for mentions and private messages, as with the first alert.
            val repeated = sound?.let { ownSoundOr(AppSound.REMINDER, it) }
            val ownHaptic = repeated != null && vibratesInBackground(repeated, alert = true)
            if (!runCatching { notifier.realert(netId, bufferName, silent = ownSound, ownVibration = ownHaptic) }.getOrDefault(false)) return@launch
            if ((ownSound || ownHaptic) && repeated != null) playAlertSound(repeated, from, gate = { verdict })
            val s = _state.value.settings
            if (s.vibrateOnHighlight && !ownHaptic) runCatching { vibrateForHighlight(s.vibrateIntensity, private = privateMessage) }
        }
    }
    repeatAlertJobs[bufferKey] = job
    job.invokeOnCompletion { repeatAlertJobs.remove(bufferKey, job) }
}

/**
 * Notify [text], the server's ERROR that ended [netId]'s connection, as an error, if the network
 * is set to notify on errors. As other errors notify: not while its server buffer is on screen or
 * muted, and while Heidrun is open only with While you're using Heidrun on. Returns whether it did.
 */
internal fun IrcViewModel.notifyServerErrorDisconnect(netId: String, text: String): Boolean {
    val st = _state.value
    val net = st.networks.firstOrNull { it.id == netId } ?: return false
    if (!net.notifyOnErrors || !st.settings.notificationsEnabled) return false
    if (AppVisibility.isForeground && !st.settings.notifyWhileOpen) return false
    val key = serverKey(netId)
    if (isBufferMuted(key)) return false
    if (AppVisibility.isForeground && st.screen == AppScreen.CHAT && st.selectedBuffer == key) return false
    return runCatching { notifier.notifyError(netId, "*server*", text, net.name) }.isSuccess
}

/** Vibrate once at [intensity] */
internal fun IrcViewModel.vibrateForHighlight(intensity: VibrateIntensity, private: Boolean = false) =
    fail.terrible.dev.heidrun.vibrateForHighlight(appContext, intensity, private)

/**
 * Vibrate on highlight's vibration for a mention or ([private]) a private message, at the set
 * intensity, for Settings' Preview. With a screen reader on, after its activation tap.
 */
fun IrcViewModel.previewHighlightVibration(private: Boolean) {
    val intensity = _state.value.settings.vibrateIntensity
    val a11y = appContext.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
    val wait = if (a11y?.isTouchExplorationEnabled == true) 350L else 0L
    viewModelScope.launch {
        kotlinx.coroutines.delay(wait)
        AppHaptics(appContext).play(if (private) AppSound.PRIVATE else AppSound.MENTION, HapticType.EFFECTS, intensity, whenSilent = true)
    }
}

/**
 * Give [netId] the device's push endpoint, if there is one and the server wants it.
 *
 * Runs on every registration. When no endpoint exists yet this asks the distributor
 * for one instead; that reply is asynchronous and arrives at the push service.
 */
internal fun IrcViewModel.maybeRegisterWebPush(netId: String) {
    if (!_state.value.settings.webPushEnabled) return
    val client = runtimes[netId]?.client ?: return
    if (!client.hasWebPushCap()) return

    val serverVapid = client.webPushVapidKey()
    // This server's own subscription: one per server key (see WebPushManager).
    val sub = fail.terrible.dev.heidrun.push.WebPushManager.subscription(appContext, serverVapid)
    if (sub == null) {
        fail.terrible.dev.heidrun.push.WebPushManager.register(appContext, serverVapid)
        return
    }

    // A subscription requested before any server was connected has no key bound to it,
    // and a server that signs its pushes will have them dropped by the distributor.
    // Ask for a fresh endpoint now that a key is known. Only when the stored key is
    // absent: replacing one server's key with another's would flap between two
    // webpush servers, and the first key still wins by design (see
    // WebPushManager.register).
    if (serverVapid != null &&
        fail.terrible.dev.heidrun.push.WebPushManager.subscribedVapid(appContext) == null
    ) {
        fail.terrible.dev.heidrun.push.WebPushManager.register(appContext, serverVapid)
        return
    }

    // Sent on every registration rather than once per endpoint: a server may expire a subscription at any time
    viewModelScope.launch {
        runCatching { client.webPushRegister(sub.endpoint, sub.auth, sub.p256dh) }
        // Ergo pushes only while it keeps you connected (always-on): check, and say if it's off.
        if (client.hasCap("draft/persistence")) {
            client.persistenceHintPending = true
            runCatching { client.sendRaw("PERSISTENCE GET") }
        }
    }
}

internal fun IrcViewModel.updateConnectionNotification(status: String) {
    refreshConnectionNotification(statusOverride = status)
}

internal fun IrcViewModel.clearConnectionNotification() {
    refreshConnectionNotification(statusOverride = null)
}

internal fun IrcViewModel.refreshConnectionNotification(statusOverride: String? = null) {
    val st = _state.value
    if (appExitRequested) {
        // Don't resurrect the notification/FGS during an explicit user exit.
        runCatching { appContext.stopService(Intent(appContext, KeepAliveService::class.java)) }
        stopKeepAliveService()
        runCatching { notifier.cancelConnection() }
        return
    }
    if (!st.settings.showConnectionStatusNotification && !st.settings.keepAliveInBackground) {
        // Ensure we don't leave stale notifications behind.
        stopKeepAliveService()
        notifier.cancelConnection()
        return
    }

    val connectedIds = st.connections.filterValues { it.connected }.keys
    val connectingIds = st.connections.filterValues { it.connecting }.keys

    val displayIds: List<String> = when {
        connectedIds.isNotEmpty() -> connectedIds.toList()
        connectingIds.isNotEmpty() -> connectingIds.toList()
        else -> emptyList()
    }

    if (displayIds.isEmpty()) {
        // If keep-alive is enabled and the user still wants networks connected (auto-reconnect),
        // keep the foreground service alive so the process + reconnect loop can keep running.
        // Only for those that will come back by themselves: not with reconnecting off, nor
        // halted for a refused login or certificate, which wait for you to connect them.
        val wanted = desiredConnected.filter {
            it !in authBlockedReconnect && mayComeBack(it)
        }
        if (st.settings.keepAliveInBackground && wanted.isNotEmpty()) {
            val namesWanted = wanted.mapNotNull { id -> st.networks.firstOrNull { it.id == id }?.name }.ifEmpty { wanted }
            val labelWanted = if (wanted.size > 1) {
                appContext.getString(R.string.vm_notif_networks, wanted.size, namesWanted.joinToString(", "))
            } else {
                val net = st.networks.firstOrNull { it.id == wanted.first() }
                if (net != null) "${net.name}, ${net.host}:${net.port}" else appContext.getString(R.string.app_name)
            }
            val netIdForIntent = st.activeNetworkId?.takeIf { wanted.contains(it) } ?: wanted.first()
            val statusTxt = if (!hasInternetConnection()) appContext.getString(R.string.vm_status_waiting_network)
                    else appContext.getString(R.string.vm_status_reconnecting)
            if (lastNotifViaService && labelWanted == lastNotifLabel && statusTxt == lastNotifStatus &&
                KeepAliveService.isRunning) return
            lastNotifLabel = labelWanted
            lastNotifStatus = statusTxt
            lastNotifViaService = true
            val i = Intent(appContext, KeepAliveService::class.java).apply {
                action = KeepAliveService.ACTION_UPDATE
                putExtra(KeepAliveService.EXTRA_NETWORK_ID, netIdForIntent)
                putExtra(KeepAliveService.EXTRA_SERVER_LABEL, labelWanted)
                putExtra(KeepAliveService.EXTRA_STATUS, statusTxt)
            }
            postKeepAliveUpdate(i, netIdForIntent, labelWanted, statusTxt)
            return
        }

        stopKeepAliveService()
        notifier.cancelConnection()
        return
    }

    val netIdForIntent = st.activeNetworkId?.takeIf { displayIds.contains(it) } ?: displayIds.first()
    val names = displayIds.mapNotNull { id -> st.networks.firstOrNull { it.id == id }?.name }.ifEmpty { displayIds }

    val label = if (displayIds.size > 1) {
        appContext.getString(R.string.vm_notif_networks, displayIds.size, names.joinToString(", "))
    } else {
        val net = st.networks.firstOrNull { it.id == displayIds.first() }
        if (net != null) "${net.name}, ${net.host}:${net.port}" else appContext.getString(R.string.app_name)
    }

    val status = statusOverride ?: when {
        connectedIds.isNotEmpty() && connectingIds.isNotEmpty() ->
            appContext.getString(R.string.vm_notif_connected_connecting, connectedIds.size, connectingIds.size)
        connectedIds.isNotEmpty() -> appContext.getString(R.string.vm_status_connected)
        else -> appContext.getString(R.string.vm_status_connecting)
    }

    if (st.settings.keepAliveInBackground) {
        // Skip the Binder IPC if the visible text hasn't changed - avoids waking
        // NotificationManager on every lag update / ping cycle (once per minute).
        if (lastNotifViaService && label == lastNotifLabel && status == lastNotifStatus &&
            KeepAliveService.isRunning) return
        lastNotifLabel = label
        lastNotifStatus = status
        lastNotifViaService = true

        val i = Intent(appContext, KeepAliveService::class.java).apply {
            action = KeepAliveService.ACTION_UPDATE
            putExtra(KeepAliveService.EXTRA_NETWORK_ID, netIdForIntent)
            putExtra(KeepAliveService.EXTRA_SERVER_LABEL, label)
            putExtra(KeepAliveService.EXTRA_STATUS, status)
        }

        postKeepAliveUpdate(i, netIdForIntent, label, status)
        return
    }

    if (st.settings.showConnectionStatusNotification) {
        // Keep the connection alive was turned off while the service ran: it stops now, not when
        // every network is down. It takes its notification with it as it goes, so the plain one
        // is posted once it has gone.
        if (KeepAliveService.isRunning || KeepAliveService.startRequested) {
            stopKeepAliveService()
            keepAliveStopWait?.cancel()
            keepAliveStopWait = viewModelScope.launch {
                val gone = kotlinx.coroutines.withTimeoutOrNull(KEEPALIVE_STOP_WAIT_MS) {
                    while (KeepAliveService.isRunning || KeepAliveService.startRequested) delay(50)
                }
                if (gone != null) refreshConnectionNotification()
            }
            return
        }
        // Same rule without the service: repost only when the text changes.
        if (!lastNotifViaService && label == lastNotifLabel && status == lastNotifStatus) return
        lastNotifLabel = label
        lastNotifStatus = status
        lastNotifViaService = false
        notifier.showConnection(netIdForIntent, label, status)
    } else {
        lastNotifLabel = null
        lastNotifStatus = null
        notifier.cancelConnection()
    }
}

// DCC

/**
 * True when [buffer] is the conversation currently on screen in the foreground app.
 *
 * The name is compared under the selected network's CASEMAPPING, because a pushed
 * message names a target rather than one of our buffer keys. [netId], when known, must be the
 * network on screen too: the same name elsewhere is another conversation.
 */
fun IrcViewModel.isBufferActivelyVisible(buffer: String, netId: String = ""): Boolean {
    if (buffer.isBlank()) return false
    if (!AppVisibility.isForeground) return false
    val st = _state.value
    if (st.screen != AppScreen.CHAT) return false
    val selected = st.selectedBuffer.takeIf { it.isNotBlank() } ?: return false
    val (selNet, selBuf) = splitKey(selected)
    if (netId.isNotEmpty() && netId != selNet) return false
    return casefoldText(selNet, selBuf) == casefoldText(selNet, buffer)
}

/**
 * The network id and display name that a pushed message about [buffer] belongs to.
 */
fun IrcViewModel.networkForPushTarget(buffer: String): Pair<String, String>? {
    if (buffer.isBlank()) return null
    val st = _state.value
    val matches = runtimes.keys.toList().filter { netId ->
        if (!hasLiveConnection(netId)) return@filter false
        val fold = casefoldText(netId, buffer)
        st.buffers.keys.any { k ->
            val (nid, bn) = splitKey(k)
            nid == netId && casefoldText(netId, bn) == fold
        }
    }
    val netId = matches.singleOrNull() ?: return null
    return netId to (st.networks.firstOrNull { it.id == netId }?.name ?: "")
}

/**
 * The message_uri znc-push sends to: [endpoint] with the phone's [secret], the network and
 * znc-push's {context} and {nick}, which it fills in. {message} only with [withText]: the push
 * isn't encrypted, so the text is readable at the push server. With [zncNetwork], for a load
 * that covers the whole account, ZNC's {network} too, to tell its networks apart.
 */
internal fun zncPushUri(endpoint: String, secret: String, netId: String, withText: Boolean = false, zncNetwork: Boolean = false): String {
    val sep = if ('?' in endpoint) "&" else "?"
    val net = java.net.URLEncoder.encode(netId, "UTF-8")
    return endpoint + sep + "hxk=" + secret + "&hxn=" + net + "&c={context}&n={nick}" +
        (if (zncNetwork) "&zn={network}" else "") + if (withText) "&m={message}" else ""
}

/**
 * The network a ZNC push is about: [netId], the profile it was set up from, or, for one set up
 * for the whole account, the profile on that account with ZNC's network name [zncNetwork]. With
 * none imported for it, [netId] with ZNC's name added, so it's still told apart.
 */
fun IrcViewModel.zncPushNetwork(netId: String, zncNetwork: String?): Pair<String, String> {
    val nets = _state.value.networks
    val base = nets.firstOrNull { it.id == netId }
    val zn = zncNetwork?.takeIf { it.isNotBlank() && it != "(No network)" }
    if (base == null || zn == null) return netId to networkDisplayName(netId)
    val match = nets.firstOrNull { it.sameZncAccountAs(base) && it.bouncerNetworkName.equals(zn, ignoreCase = true) }
    return match?.let { it.id to networkDisplayName(it.id) } ?: (netId to networkDisplayName(netId) + " – " + zn)
}

/**
 * Point [netId]'s ZNC push module (znc-push) at this phone: its url service posts form data to
 * ZNC's own UnifiedPush endpoint, with our key, the network and who and where, but not the
 * message, since nothing encrypts it on the way. Once the phone has a push address, this asks
 * ZNC what's loaded and goes on from there (see [startZncPushSetup]).
 */
fun IrcViewModel.setUpZncPush(netId: String, mode: ZncPushMode = ZncPushMode.NETWORK) {
    val say = { res: Int -> zncPushSay(netId, appContext.getString(res)) }
    if (runtimes[netId]?.client == null) { say(R.string.vm_not_connected); return }
    if (!_state.value.settings.webPushEnabled) { say(R.string.push_znc_need_setting); return }
    val pm = fail.terrible.dev.heidrun.push.WebPushManager
    val endpoint = pm.zncEndpoint(appContext)
    if (endpoint == null) {
        if (!pm.registerZnc(appContext)) { say(R.string.setting_webpush_no_distributor); return }
        pendingZncPushSetup[netId] = mode
        say(R.string.push_znc_asking)
        return
    }
    startZncPushSetup(netId, mode)
}

/**
 * Hand the newly issued push endpoint to every connected server that wants one.
 *
 * The distributor answers [WebPushManager.register] asynchronously, so the endpoint does
 * not exist yet when the request is made. Called by the push service when it arrives.
 */
fun IrcViewModel.onPushEndpointChanged() {
    if (!_state.value.settings.webPushEnabled) return
    if (fail.terrible.dev.heidrun.push.WebPushManager.zncEndpoint(appContext) != null) {
        for ((netId, mode) in pendingZncPushSetup.toMap()) {
            pendingZncPushSetup.remove(netId)
            setUpZncPush(netId, mode)
        }
        for ((netId, mode) in pendingZncPushCommands.toMap()) {
            pendingZncPushCommands.remove(netId)
            showZncPushCommands(netId, mode)
        }
        repointZncPush()
    }
    for (netId in runtimes.keys.toList()) maybeRegisterWebPush(netId)
}

/**
 * Keep [Avatars] up to date with the metadata avatars notifications may fetch: those on
 * unproxied networks, while image previews are on.
 */
internal fun IrcViewModel.launchNotificationAvatarSync() {
    viewModelScope.launch {
        _state
            .map { st ->
                if (!st.settings.avatarsEnabled) emptyMap()
                else st.networks.mapNotNull { net ->
                    val urls = st.connections[net.id]?.avatarUrls
                    if (net.proxyType != ProxyType.NONE || urls.isNullOrEmpty()) null else net.id to urls
                }.toMap()
            }
            .distinctUntilChanged()
            .collect { Avatars.setAllowedUrls(it) }
    }
}

