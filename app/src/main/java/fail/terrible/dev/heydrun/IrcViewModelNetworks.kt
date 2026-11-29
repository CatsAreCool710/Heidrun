/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun

import android.app.ActivityManager
import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.BatteryManager
import android.os.Build
import android.os.StatFs
import android.os.SystemClock
import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heydrun.BuildConfig
import fail.terrible.dev.heydrun.IrcViewModel.Companion.MAX_DEBUG_ERRORS
import fail.terrible.dev.heydrun.IrcViewModel.DebugError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import fail.terrible.dev.heydrun.data.NetworkProfile
import kotlinx.coroutines.flow.update

internal fun IrcViewModel.syncActiveNetworkSummary(st: UiState): UiState {
    val id = st.activeNetworkId ?: return st.copy(connected = false, connecting = false, status = appContext.getString(R.string.vm_status_disconnected), myNick = "me")
    val conn = st.connections[id] ?: NetConnState()
    return st.copy(connected = conn.connected, connecting = conn.connecting, status = conn.status, myNick = conn.myNick)
}

// Network

/**
 * Update the nick (and altNick) on all default server profiles that still have
 * the factory-default "HeydrunUser" / "Heydrun" nick. Called from the welcome screen
 * so the user's chosen nickname is applied everywhere before they even connect.
 */
fun IrcViewModel.updateAllDefaultNetworkNicks(nick: String) {
    viewModelScope.launch {
        val st = _state.value
        val defaultNicks = setOf("HeydrunUser", "Heydrun", "HeydrunUser_")
        for (net in st.networks) {
            if (net.nick in defaultNicks) {
                val updated = net.copy(
                    nick = nick,
                    altNick = "${nick}_",
                    username = nick.lowercase()
                )
                repo.upsertNetwork(updated)
            }
        }
    }
}

internal suspend fun IrcViewModel.logsToast(res: Int) = withContext(Dispatchers.Main) {
    feedback(appContext.getString(res), Feedback.RESULT)
}

/** Tell the user [text], from any thread, as [feedback] does. */
internal fun IrcViewModel.toastText(text: String) {
    android.os.Handler(android.os.Looper.getMainLooper()).post { feedback(text, Feedback.RESULT) }
}

internal fun IrcViewModel.toastShareError() = toastText(appContext.getString(R.string.vm_file_cannot_open))

// /SYSINFO

internal fun IrcViewModel.readGpuRendererBestEffort(): String {
    return try {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return "Unknown"

        val vers = IntArray(2)
        if (!EGL14.eglInitialize(display, vers, 0, vers, 1)) return "Unknown"

        // From here on, eglTerminate must be called in the finally block.
        var ctx: android.opengl.EGLContext = EGL14.EGL_NO_CONTEXT
        var surf: android.opengl.EGLSurface = EGL14.EGL_NO_SURFACE
        try {
            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val num = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, num, 0)) {
                return "Unknown"
            }
            val config = configs[0] ?: return "Unknown"

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            ctx = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            if (ctx == EGL14.EGL_NO_CONTEXT) return "Unknown"

            val surfAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            surf = EGL14.eglCreatePbufferSurface(display, config, surfAttribs, 0)
            if (surf == EGL14.EGL_NO_SURFACE) return "Unknown"

            EGL14.eglMakeCurrent(display, surf, surf, ctx)

            val vendor = GLES20.glGetString(GLES20.GL_VENDOR)?.trim().orEmpty()
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER)?.trim().orEmpty()

            val joined = listOf(vendor, renderer).filter { it.isNotBlank() }.joinToString(" ")
            if (joined.isBlank()) "Unknown" else joined
        } finally {
            // Always detach context and release resources even on early returns above.
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surf)
            if (ctx != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, ctx)
            EGL14.eglTerminate(display)
        }
    } catch (_: Throwable) {
        "Unknown"
    }
}

/** The parts /sysinfo can send, by name; battery and those after it aren't in the usual line. */
internal val SYSINFO_PARTS = listOf(
    "app", "device", "cpu", "memory", "storage", "graphics", "uptime", "battery",
    "chip", "display", "software", "network", "screenreader",
)

/**
 * One of the phone's variables ([CLIENT_VAR_NAMES]), worded short, read when asked; null where
 * there's no value. All come from what Android gives without asking: the network's kind needs
 * ACCESS_NETWORK_STATE, which Heydrun has to connect, and nothing here needs location or phone
 * state, so the Wi-Fi network's name and the carrier are left out.
 */
internal fun IrcViewModel.deviceVar(name: String): String? = runCatching {
    when (name) {
        "manufacturer" -> Build.MANUFACTURER
        "model" -> Build.MODEL
        "device" -> Build.DEVICE
        "sdk" -> Build.VERSION.SDK_INT.toString()
        "soc" -> chipName()
        "cpu" -> "${Runtime.getRuntime().availableProcessors()}-core ${readCpuModel().ifBlank { "CPU" }}"
        "gpu" -> cachedGpu ?: readGpuRendererBestEffort().also { cachedGpu = it }
        "memory" -> {
            val mi = ActivityManager.MemoryInfo()
            (appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
            fmtBytes(mi.totalMem)
        }
        "storage" -> {
            val stat = StatFs(android.os.Environment.getDataDirectory().absolutePath)
            "${fmtBytes(stat.availableBlocksLong * stat.blockSizeLong)} free of ${fmtBytes(stat.blockCountLong * stat.blockSizeLong)}"
        }
        "resolution" -> displayMode()?.let { "${it.physicalWidth}x${it.physicalHeight}" }
        "refresh" -> displayMode()?.let { "${kotlin.math.round(it.refreshRate).toInt()} Hz" }
        "locale" -> Locale.getDefault().toLanguageTag()
        "kernel" -> System.getProperty("os.version")
        "patch" -> Build.VERSION.SECURITY_PATCH
        "battery" -> {
            val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            when {
                level !in 0..100 -> null
                bm?.isCharging == true -> "$level%, charging"
                else -> "$level%"
            }
        }
        "uptime" -> fmtUptime(SystemClock.elapsedRealtime())
        "network" -> networkKind()
        "screenreader" -> screenReaderName()
        else -> null
    }
}.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

/** The chip by maker and model, from Android 12; before it, the hardware name the build gives. */
private fun chipName(): String =
    if (Build.VERSION.SDK_INT >= 31) {
        listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL).filter { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
            .joinToString(" ")
    } else {
        Build.HARDWARE
    }

/** The built-in display's own mode: its resolution and refresh rate, whatever the window's size. */
private fun IrcViewModel.displayMode(): android.view.Display.Mode? =
    appContext.getSystemService(android.hardware.display.DisplayManager::class.java)
        ?.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.mode

/** How the phone is online: Wi-Fi, mobile data, Ethernet or Bluetooth, through a VPN or not. */
private fun IrcViewModel.networkKind(): String {
    val cm = appContext.getSystemService(android.net.ConnectivityManager::class.java) ?: return "unknown"
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "offline"
    val kind = when {
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        else -> "online"
    }
    return if (kind != "VPN" && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) "$kind, through a VPN" else kind
}

/** Screen readers by package, as /sysinfo names them. */
private val SCREEN_READERS = mapOf(
    "com.google.android.marvin.talkback" to "TalkBack",
    "io.github.aaron_gh.sandfly" to "SandFly",
    "com.android.talkback" to "TalkBack",
    "com.samsung.android.accessibility.talkback" to "TalkBack",
    "com.samsung.accessibility" to "Samsung TalkBack",
    "com.nirenr.talkman" to "Jieshuo",
    "com.dianming.phoneapp" to "Dianming",
    "com.prudence.reader" to "Prudence Screen Reader",
    "com.bjbyhd.screenreader_huawei" to "Huawei ScreenReader",
    "com.vivo.accessibility" to "Vivo Jovi Screen Reader",
    "com.coloros.accessibilityassistant" to "OPPO TalkBack",
    "com.zte.talkback" to "ZTE TalkBack",
)

/**
 * The screen reader on, such as TalkBack; "none" when none is. Read from the enabled services
 * Android lists in its settings, which every app may read: Android 11 and later hide other apps'
 * own details from Heydrun, so the accessibility services it can see come back empty.
 */
private fun IrcViewModel.screenReaderName(): String {
    val services = runCatching {
        android.provider.Settings.Secure.getString(appContext.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
    }.getOrNull().orEmpty().split(':').map { it.trim() }.filter { it.isNotEmpty() }
    services.firstNotNullOfOrNull { SCREEN_READERS[it.substringBefore('/')] }?.let { return it }
    // Another screen reader built on TalkBack runs its TalkBackService.
    if (services.any { it.substringAfter('/').endsWith("TalkBackService") }) return "TalkBack"
    val am = appContext.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
    // One Heydrun can see, by its own label.
    am?.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN)
        ?.firstNotNullOfOrNull { it.resolveInfo?.loadLabel(appContext.packageManager)?.toString()?.takeIf { l -> l.isNotBlank() } }
        ?.let { return it }
    // Touch exploration on means a screen reader is, whichever it is.
    return if (am?.isTouchExplorationEnabled == true) "a screen reader" else "none"
}

/**
 * The line /sysinfo sends: [format] with {part} placeholders filled in, or the usual line when
 * it's blank. The device is named by maker and model, never by the name the user gave the phone.
 */
internal fun IrcViewModel.buildSysInfoLine(format: String = ""): String = sysInfoLine(format, sysInfoParts())

private val SYSINFO_PLACEHOLDER = Regex("\\{(" + SYSINFO_PARTS.joinToString("|") + ")\\}")

/** [format] filled from [parts] in one pass, or the usual line when it's blank. */
internal fun sysInfoLine(format: String, parts: Map<String, String>): String {
    if (format.isBlank()) {
        val p = parts
        return "${p["app"]} | ${p["device"]}, ${p["cpu"]}, ${p["memory"]}, ${p["storage"]}, ${p["graphics"]}, ${p["uptime"]}"
    }
    return SYSINFO_PLACEHOLDER.replace(format) { parts[it.groupValues[1]].orEmpty() }
        .replace('\r', ' ').replace('\n', ' ').trim()
}

/** Each /sysinfo part, worded as it's sent. */
internal fun IrcViewModel.sysInfoParts(): Map<String, String> {
    val device = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
    val api = android.os.Build.VERSION.SDK_INT
    val release = android.os.Build.VERSION.RELEASE ?: "?"
    val codename = android.os.Build.VERSION.CODENAME ?: "?"
    val cpuCores = Runtime.getRuntime().availableProcessors()
    val cpuModel = readCpuModel().ifBlank { "Unknown" }

    val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)
    val totalMem = mi.totalMem
    val availMem = mi.availMem
    val usedMem = (totalMem - availMem).coerceAtLeast(0L)

    val stat = StatFs(android.os.Environment.getDataDirectory().absolutePath)
    val totalStorage = stat.blockCountLong * stat.blockSizeLong
    val freeStorage = stat.availableBlocksLong * stat.blockSizeLong
    val usedStorage = (totalStorage - freeStorage).coerceAtLeast(0L)

    val usedMemPct = if (totalMem > 0) usedMem.toDouble() / totalMem.toDouble() else 0.0
    val usedStoPct = if (totalStorage > 0) usedStorage.toDouble() / totalStorage.toDouble() else 0.0

    val uptimeMs = SystemClock.elapsedRealtime()
    val uptime = fmtUptime(uptimeMs)

    val gpu = cachedGpu ?: readGpuRendererBestEffort().also { cachedGpu = it }

    val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    val battery = when {
        level !in 0..100 -> "Battery: unknown"
        bm?.isCharging == true -> "Battery: $level%, charging"
        else -> "Battery: $level%"
    }

    return mapOf(
        "app" to "Heydrun v${BuildConfig.VERSION_NAME}",
        "device" to "Device: $device running Android $release $codename (API $api)",
        "cpu" to "CPU: ${cpuCores}-core $cpuModel",
        "memory" to "Memory: ${fmtBytes(totalMem)} total, ${fmtBytes(usedMem)} (${fmtPct(usedMemPct)}) used, ${fmtBytes(availMem)} (${fmtPct(1.0 - usedMemPct)}) free",
        "storage" to "Storage: ${fmtBytes(totalStorage)} total, ${fmtBytes(usedStorage)} (${fmtPct(usedStoPct)}) used, ${fmtBytes(freeStorage)} (${fmtPct(1.0 - usedStoPct)}) free",
        "graphics" to "Graphics: $gpu",
        "uptime" to "Uptime: $uptime",
        "battery" to battery,
        "chip" to "Chip: ${deviceVar("soc") ?: "unknown"}",
        "display" to "Display: " + listOfNotNull(
            deviceVar("resolution"), deviceVar("refresh"), "${appContext.resources.displayMetrics.densityDpi} dpi",
        ).joinToString(", "),
        "software" to "Software: " + listOfNotNull(
            deviceVar("patch")?.let { "security patch $it" }, deviceVar("kernel")?.let { "kernel $it" }, deviceVar("locale"),
        ).joinToString(", "),
        "network" to "Network: ${deviceVar("network") ?: "unknown"}",
        "screenreader" to "Screen reader: ${deviceVar("screenreader") ?: "none"}",
    )
}

internal fun IrcViewModel.noteDebugError(netId: String, text: String) {
    synchronized(recentErrors) {
        recentErrors.addLast(DebugError(System.currentTimeMillis(), netId, text.take(400)))
        while (recentErrors.size > MAX_DEBUG_ERRORS) recentErrors.removeFirst()
    }
}

internal fun IrcViewModel.readCpuModel(): String {
    return runCatching {
        val txt = File("/proc/cpuinfo").readText()
        // Try common keys
        val keys = listOf("Hardware", "Model", "model name", "Processor", "CPU implementer")
        for (k in keys) {
            val m = Regex("^\\s*${Regex.escape(k)}\\s*:\\s*(.+)$", RegexOption.MULTILINE).find(txt)
            if (m != null) return m.groupValues[1].trim()
        }
        ""
    }.getOrDefault("")
}

internal fun IrcViewModel.fmtBytes(b: Long): String {
    val gb = 1024.0 * 1024.0 * 1024.0
    val mb = 1024.0 * 1024.0
    return when {
        b >= gb -> String.format(Locale.US, "%.1fGB", b / gb)
        b >= mb -> String.format(Locale.US, "%.0fMB", b / mb)
        else -> "${b}B"
    }
}

internal fun IrcViewModel.fmtPct(v: Double): String =
    String.format(Locale.US, "%.1f%%", (v * 100.0).coerceIn(0.0, 100.0))

internal fun IrcViewModel.fmtUptime(ms: Long): String {
    val s = ms / 1000
    val days = s / 86400
    val h = (s % 86400) / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (days > 0) "${days}d ${h}h ${m}m ${sec}s" else "${h}h ${m}m ${sec}s"
}

fun IrcViewModel.setNetworkAutoConnect(netId: String, enabled: Boolean) {
    val n = _state.value.networks.firstOrNull { it.id == netId } ?: return
    viewModelScope.launch { repo.upsertNetwork(n.copy(autoConnect = enabled)) }

    // Turning autoConnect off also clears pending auto-reconnect state, so the network is
    // neither restored on the next process start nor retried by a running backoff. A current
    // connection is left up: the user is asking not to bring it back automatically, not to drop
    // it now.
    if (!enabled) {
        val removed = desiredConnected.remove(netId)
        if (removed) persistDesiredNetworkIds()
        // Cancel any backoff coroutine waiting to retry. If it's currently sleeping,
        // its next wake-up will see desiredConnected no longer contains netId and exit.
        autoReconnectJobs.remove(netId)?.cancel()
        reconnectAttempts.remove(netId)
    }
}

fun IrcViewModel.saveEditingNetwork(profile: NetworkProfile, clientCertDraft: ClientCertDraft?, removeClientCert: Boolean) {
    viewModelScope.launch {
        _state.update { st -> st.copy(networkEditError = null) }
        // SecretStore writes go through Android Keystore, which throws when the keystore has
        // been invalidated (lock-screen or fingerprint change, OEM corruption) and its one
        // internal retry also fails. Report that on the edit screen and leave the stored
        // credentials untouched.
        val secretsResult = withContext(Dispatchers.IO) { runCatching {
            if (profile.saslEnabled) {
                val p = profile.saslPassword?.trim()
                if (!p.isNullOrBlank()) {
                    repo.secretStore.setSaslPassword(profile.id, p)
                } else {
                    // SASL is enabled but the password field was cleared - remove the
                    // stored secret so the old password does not persist in SecretStore.
                    repo.secretStore.clearSaslPassword(profile.id)
                }
            } else {
                repo.secretStore.clearSaslPassword(profile.id)
            }

            val sp = profile.serverPassword?.trim()
            if (!sp.isNullOrBlank()) {
                repo.secretStore.setServerPassword(profile.id, sp)
            } else {
                repo.secretStore.clearServerPassword(profile.id)
            }

            // Proxy password (SOCKS5 auth). Only meaningful when a proxy is configured;
            // clear it otherwise so a stale secret can't linger after the user turns the
            // proxy off.
            val pp = profile.proxyPassword?.trim()
            if (profile.proxyType != fail.terrible.dev.heydrun.connection.ProxyType.NONE && !pp.isNullOrBlank()) {
                repo.secretStore.setProxyPassword(profile.id, pp)
            } else {
                repo.secretStore.clearProxyPassword(profile.id)
            }
        } }
        if (secretsResult.isFailure) {
            val t = secretsResult.exceptionOrNull()
            _state.update { st -> st.copy(
                screen = AppScreen.NETWORK_EDIT,
                editingNetwork = profile,
                networkEditError = appContext.getString(R.string.vm_creds_save_failed, t?.message ?: t?.javaClass?.simpleName ?: appContext.getString(R.string.vm_keystore_error))
            ) }
            return@launch
        }

        var updated = profile.copy(
            saslPassword = null,
            serverPassword = null,
            proxyPassword = null,
            tlsClientCertLabel = profile.tlsClientCertLabel
        )

        // A soju netid belongs to the account and network it was learned for; pointing the
        // profile elsewhere drops it, or a rename seen on the old network would undo the edit.
        val stored = _state.value.networks.firstOrNull { it.id == profile.id }
        // Set up push notifications sets this, maybe while the editor was open.
        if (stored != null) updated = updated.copy(zncPushMode = stored.zncPushMode)
        if (stored != null && updated.bouncerNetworkId != null && (
                stored.bouncerKind != updated.bouncerKind ||
                !stored.host.equals(updated.host, ignoreCase = true) || stored.port != updated.port ||
                stored.bouncerAccount() != updated.bouncerAccount() ||
                !stored.bouncerNetworkName.equals(updated.bouncerNetworkName, ignoreCase = true))
        ) {
            updated = updated.copy(bouncerNetworkId = null)
        }

        if (removeClientCert) {
            withContext(Dispatchers.IO) { repo.secretStore.removeClientCert(profile.id, profile.tlsClientCertId) }
            updated = updated.copy(tlsClientCertId = null, tlsClientCertLabel = null)
        }

        if (clientCertDraft != null) {
            val oldCertId = updated.tlsClientCertId
            val stored = try {
                withContext(Dispatchers.IO) {
                    repo.secretStore.removeClientCert(profile.id, oldCertId)
                    repo.secretStore.importClientCert(profile.id, clientCertDraft)
                }
            } catch (t: Throwable) {
                _state.update { st -> st.copy(
                    screen = AppScreen.NETWORK_EDIT,
                    editingNetwork = profile,
                    networkEditError = t.message ?: appContext.getString(R.string.vm_cert_import_failed)
                ) }
                return@launch
            }
            updated = updated.copy(
                tlsClientCertId = stored.certId,
                tlsClientCertLabel = stored.label
            )
        }

        repo.upsertNetwork(updated)
        repo.setLastNetworkId(updated.id)
        // Sharing mutes or pins with soju switched: take effect on this connection now.
        if (stored != null) applySojuSharing(updated.id, stored, updated)
        // Logs and notification channels are kept by network name; follow a rename.
        val renamedFrom = stored?.name?.takeIf { it != updated.name }
        if (renamedFrom != null) {
            val folder = _state.value.settings.logFolderUri
            withContext(Dispatchers.IO) { runCatching { logs.renameNetwork(renamedFrom, updated.name, folder) } }
            runCatching { notifier.deleteNetworkChannels(renamedFrom) }
        }
        // Editing the profile gives the user a chance to fix bad credentials, so
        // clear the auth-failure block. Even if they didn't actually touch the
        // password fields, the next manual reconnect deserves the same one-shot
        // policy as connectNetwork().
        authBlockedReconnect.remove(updated.id)

        _state.update { st -> st.copy(
            screen = AppScreen.NETWORKS,
            editingNetwork = null,
            activeNetworkId = updated.id,
            networkEditError = null
        ) }
    }
}

fun IrcViewModel.deleteNetwork(id: String) {
    viewModelScope.launch {
        // A connected server is told to forget our push endpoint before the network goes,
        // or it keeps pushing to it.
        runtimes[id]?.client?.takeIf { it.hasWebPushCap() }?.let { c ->
            fail.terrible.dev.heydrun.push.WebPushManager.subscription(appContext, c.webPushVapidKey())
                ?.let { sub -> runCatching { c.webPushUnregister(sub.endpoint) } }
        }
        repo.deleteNetwork(id)
        repo.secretStore.clearSaslPassword(id)
        repo.secretStore.clearServerPassword(id)
        repo.secretStore.clearProxyPassword(id)
        // Drop every E2E key configured for this network's targets - the profile
        // is gone, the keys would dangle and leak storage (and confusing UI if
        // the same network slug is later re-created).
        runCatching { repo.secretStore.clearAllE2eKeysForNetwork(id) }
        e2eKeyStore.forgetNetwork(id)
        runCatching { repo.removeChannelPrefsForNetwork(id) }
        withContext(Dispatchers.IO) {
            NetworkCertificates.delete(NetworkCertificates.aliasFor(id))
            SaslEcdsaKeys.delete(id)
        }
        // Drop self-send replay-dedup signatures for this network's buffers.
        val pfx = "$id::"
        recentSelfSends.keys.filter { it.startsWith(pfx) }.forEach { recentSelfSends.remove(it) }
    }
    disconnectNetwork(id)
    cleanupNetworkMaps(id, resetReconnectState = true)
    // Profile is gone; drop any auth-failure block that pinned it. (cleanupNetworkMaps
    // doesn't touch authBlockedReconnect, see the note there.)
    authBlockedReconnect.remove(id)
    smartFilter.forgetPrefix("$id::")
    // Profile is gone for good; drop its session-registration marker too. (Unlike a
    // disconnect, a delete means there's no reconnect that should still count as one.)
    everRegisteredThisSession.remove(id)
    // Profile is gone, so its unsent composer text is too. removeBuffer() handles the
    // per-buffer case, but a delete drops every buffer at once without going through it.
    draftStore.clearNetwork(id)
    // Its DCC chats too, for the same reason.
    dccChatPending.keys.filter { it.startsWith("$id::") }.forEach { dccChatPending.remove(it)?.cancel() }
    dccChatSessions.keys.filter { it.startsWith("$id::") }.forEach { closeDccChatSession(it) }
    // Purge the deleted network's buffers, connection record and chathistory marker tracker.
    // cleanupNetworkMaps doesn't touch _state, since most of its callers keep buffer history
    // across reconnects.
    val prefix = "$id::"
    chatHistory.forgetNetwork(id)
    // Its conversations' notifications and shortcuts go with it.
    for (key in _state.value.buffers.keys.filter { it.startsWith(prefix) }) {
        runCatching { notifier.removeConversation(id, splitKey(key).second) }
    }
    // The profile is gone, so its away message has nothing left to be restored onto.
    awayMessages.remove(id)
    _state.update { st ->
        val orphanKeys = st.buffers.keys.filter { it.startsWith(prefix) }
        val newBuffers = if (orphanKeys.isEmpty()) st.buffers else st.buffers - orphanKeys.toSet()
        val newConns = if (st.connections.containsKey(id)) st.connections - id else st.connections
        val newSelected = if (st.selectedBuffer.startsWith(prefix)) "" else st.selectedBuffer
        val newActive = if (st.activeNetworkId == id) {
            st.networks.firstOrNull { it.id != id }?.id
        } else st.activeNetworkId
        syncActiveNetworkSummary(st.copy(
            buffers = newBuffers,
            connections = newConns,
            selectedBuffer = newSelected,
            activeNetworkId = newActive,
        ))
    }
}
