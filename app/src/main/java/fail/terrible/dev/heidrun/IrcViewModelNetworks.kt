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
import fail.terrible.dev.heidrun.BuildConfig
import fail.terrible.dev.heidrun.IrcViewModel.Companion.MAX_DEBUG_ERRORS
import fail.terrible.dev.heidrun.IrcViewModel.DebugError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import fail.terrible.dev.heidrun.data.NetworkProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

internal fun IrcViewModel.syncActiveNetworkSummary(st: UiState): UiState {
    val id = st.activeNetworkId ?: return st.copy(connected = false, connecting = false, status = appContext.getString(R.string.vm_status_disconnected), myNick = "me")
    val conn = st.connections[id] ?: NetConnState()
    return st.copy(connected = conn.connected, connecting = conn.connecting, status = conn.status, myNick = conn.myNick)
}

// Network

/**
 * Update the nick (and altNick) on all default server profiles that still have
 * the factory-default "HeidrunUser" / "Heidrun" nick. Called from the welcome screen
 * so the user's chosen nickname is applied everywhere before they even connect.
 */
fun IrcViewModel.updateAllDefaultNetworkNicks(nick: String) {
    viewModelScope.launch {
        val st = _state.value
        val defaultNicks = setOf("HeidrunUser", "Heidrun", "HeidrunUser_")
        // Said once if they can't be saved, not once a network.
        savedOrSaid {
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

/**
 * One of the phone's variables ([CLIENT_VAR_NAMES]), worded short, read when asked; null where
 * there's no value. All come from what Android gives without asking: the network's kind needs
 * ACCESS_NETWORK_STATE, which Heidrun has to connect, and nothing here needs location or phone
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
        "gpu", "graphics" -> cachedGpu ?: readGpuRendererBestEffort().also { cachedGpu = it }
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
        else -> sysinfoValue(name) ?: nowPlayingVar(name)
    }
}.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

/** What's playing, as a variable: $track, $artist, $output and the rest, $playstate for /np's {state}. */
internal fun IrcViewModel.nowPlayingVar(name: String): String? {
    val key = if (name == "playstate") "state" else name
    if (key !in NowPlayingReader.PLACEHOLDERS) return null
    val np = NowPlayingReader.current(appContext) ?: return null
    return NowPlayingReader.values(np)[key]?.takeIf { it.isNotBlank() }
}

/**
 * One of the phone's variables as your messages, replies and aliases get it: empty while its
 * extra, System info or Now playing, is off in Extras, so nothing of it goes out.
 */
internal fun IrcViewModel.sharedVar(name: String): String? {
    val s = _state.value.settings
    return if (if (isNowPlayingVar(name)) s.nowPlayingEnabled else s.sysinfoEnabled) deviceVar(name) else ""
}

/** Whether [name] is one of what's playing, $playstate for its {state}; $state is System info's. */
internal fun isNowPlayingVar(name: String): Boolean =
    name == "playstate" || (name in NowPlayingReader.PLACEHOLDERS && name !in SYSINFO_PARTS)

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
    "com.sarperarikan.accessimindreader" to "Accessimind Screen Reader",
    "com.ferda.md" to "Ferda Screen Reader",
)

/**
 * The screen reader on, such as TalkBack; "none" when none is. Read from the enabled services
 * Android lists in its settings, which every app may read: Android 11 and later hide other apps'
 * own details from Heidrun, so the accessibility services it can see come back empty.
 */
private fun IrcViewModel.screenReaderName(): String {
    // With the services visible (the manifest's queries), the screen reader by its own name.
    enabledServices().firstOrNull { it.kind == ServiceKind.SCREEN_READER }?.let { return it.name }
    val services = runCatching {
        android.provider.Settings.Secure.getString(appContext.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
    }.getOrNull().orEmpty().split(':').map { it.trim() }.filter { it.isNotEmpty() }
    services.firstNotNullOfOrNull { SCREEN_READERS[it.substringBefore('/')] }?.let { return it }
    // Another screen reader built on TalkBack runs its TalkBackService.
    if (services.any { it.substringAfter('/').endsWith("TalkBackService") }) return "TalkBack"
    val am = appContext.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
    // One Heidrun can see, by its own label.
    am?.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN)
        ?.firstNotNullOfOrNull { it.resolveInfo?.loadLabel(appContext.packageManager)?.toString()?.takeIf { l -> l.isNotBlank() } }
        ?.let { return it }
    // Touch exploration on means a screen reader is, whichever it is.
    return if (am?.isTouchExplorationEnabled == true) "a screen reader" else "none"
}

/**
 * A /sysinfo part: its key, as /sysinfo <part>, its switch's label, whether it's in the usual
 * line, and whether it tells others much about you or your phone, so stays off until chosen;
 * [veryRevealing] for one that says who you are or where, under a heading of its own.
 */
internal data class SysinfoPart(
    val key: String,
    val labelRes: Int,
    val usual: Boolean = false,
    val veryRevealing: Boolean = false,
    val revealing: Boolean = veryRevealing,
)

/** Every /sysinfo part, in the order they're sent. None needs a permission Heidrun doesn't have. */
internal val SYSINFO_PART_LIST = listOf(
    SysinfoPart("app", R.string.sysinfo_part_app, usual = true),
    SysinfoPart("device", R.string.sysinfo_part_device, usual = true),
    SysinfoPart("cpu", R.string.sysinfo_part_cpu, usual = true),
    SysinfoPart("memory", R.string.sysinfo_part_memory, usual = true),
    SysinfoPart("storage", R.string.sysinfo_part_storage, usual = true),
    SysinfoPart("graphics", R.string.sysinfo_part_graphics, usual = true),
    SysinfoPart("uptime", R.string.sysinfo_part_uptime, usual = true),
    SysinfoPart("battery", R.string.sysinfo_part_battery),
    SysinfoPart("batteryhealth", R.string.sysinfo_part_batteryhealth),
    SysinfoPart("power", R.string.sysinfo_part_power),
    SysinfoPart("charging", R.string.sysinfo_part_charging),
    SysinfoPart("chip", R.string.sysinfo_part_chip),
    SysinfoPart("cpufreq", R.string.sysinfo_part_cpufreq),
    SysinfoPart("gles", R.string.sysinfo_part_gles),
    SysinfoPart("codecs", R.string.sysinfo_part_codecs),
    SysinfoPart("drm", R.string.sysinfo_part_drm),
    SysinfoPart("display", R.string.sysinfo_part_display),
    SysinfoPart("screen", R.string.sysinfo_part_screen),
    SysinfoPart("screens", R.string.sysinfo_part_screens),
    SysinfoPart("fold", R.string.sysinfo_part_fold),
    SysinfoPart("hardware", R.string.sysinfo_part_hardware),
    SysinfoPart("features", R.string.sysinfo_part_features),
    SysinfoPart("sensors", R.string.sysinfo_part_sensors),
    SysinfoPart("cameras", R.string.sysinfo_part_cameras),
    SysinfoPart("haptics", R.string.sysinfo_part_haptics),
    SysinfoPart("software", R.string.sysinfo_part_software),
    SysinfoPart("sleep", R.string.sysinfo_part_sleep),
    SysinfoPart("traffic", R.string.sysinfo_part_traffic),
    SysinfoPart("restarts", R.string.sysinfo_part_restarts),
    SysinfoPart("heidrun", R.string.sysinfo_part_heidrun),
    SysinfoPart("heidrunuse", R.string.sysinfo_part_heidrunuse),
    SysinfoPart("volumes", R.string.sysinfo_part_volumes),
    // These say more about you: how you're online, through a VPN or not, and a screen reader or
    // other aid tells of a disability. Off until chosen, as all but the usual ones are.
    SysinfoPart("network", R.string.sysinfo_part_network, revealing = true),
    SysinfoPart("netdetail", R.string.sysinfo_part_netdetail, revealing = true),
    // The server this is sent on, and whether through a bouncer.
    SysinfoPart("ircserver", R.string.sysinfo_part_ircserver, revealing = true),
    SysinfoPart("wifi", R.string.sysinfo_part_wifi, revealing = true),
    SysinfoPart("screenreader", R.string.sysinfo_part_screenreader, revealing = true),
    SysinfoPart("accessibility", R.string.sysinfo_part_accessibility, revealing = true),
    SysinfoPart("automation", R.string.sysinfo_part_automation, revealing = true),
    SysinfoPart("services", R.string.sysinfo_part_services, revealing = true),
    // A hearing aid among them tells of a disability; a braille display's keys, or a braille
    // keyboard, too.
    SysinfoPart("audio", R.string.sysinfo_part_audio, revealing = true),
    SysinfoPart("keyboards", R.string.sysinfo_part_keyboards, revealing = true),
    SysinfoPart("keyboard", R.string.sysinfo_part_keyboard, revealing = true),
    SysinfoPart("inputs", R.string.sysinfo_part_inputs, revealing = true),
    // What the phone is set to, its languages and region, and how it's secured.
    SysinfoPart("state", R.string.sysinfo_part_state, revealing = true),
    SysinfoPart("region", R.string.sysinfo_part_region, revealing = true),
    SysinfoPart("security", R.string.sysinfo_part_security, revealing = true),
    // Whether the phone can be reached over USB or Wi-Fi debugging.
    SysinfoPart("developer", R.string.sysinfo_part_developer, revealing = true),
    SysinfoPart("build", R.string.sysinfo_part_build, revealing = true),
    SysinfoPart("baseband", R.string.sysinfo_part_baseband, revealing = true),
    // These say who you are or where: the time zone and carrier your region, the addresses
    // where you're online, and the phone's name often your own.
    SysinfoPart("timezone", R.string.sysinfo_part_timezone, veryRevealing = true),
    SysinfoPart("carrier", R.string.sysinfo_part_carrier, veryRevealing = true),
    SysinfoPart("privateaddresses", R.string.sysinfo_part_private_addresses, veryRevealing = true),
    SysinfoPart("publicaddresses", R.string.sysinfo_part_public_addresses, veryRevealing = true),
    // The DNS servers often name the internet provider, and so roughly where.
    SysinfoPart("dns", R.string.sysinfo_part_dns, veryRevealing = true),
    SysinfoPart("devicename", R.string.sysinfo_part_devicename, veryRevealing = true),
)

/**
 * Whether [a] is reached only from its own network: home and office ranges, a carrier's shared
 * 100.64.0.0/10, link-local addresses, and unique local IPv6 (fc00::/7).
 */
internal fun isPrivateAddress(a: java.net.InetAddress): Boolean = when (a) {
    is java.net.Inet4Address -> a.isSiteLocalAddress || a.isLinkLocalAddress || a.isLoopbackAddress ||
        ((a.address[0].toInt() and 0xff) == 100 && (a.address[1].toInt() and 0xc0) == 64)
    is java.net.Inet6Address -> a.isSiteLocalAddress || a.isLinkLocalAddress || a.isLoopbackAddress ||
        (a.address[0].toInt() and 0xfe) == 0xfc
    else -> false
}

/** The parts /sysinfo can send, by key. */
internal val SYSINFO_PARTS: List<String> = SYSINFO_PART_LIST.map { it.key }

/** The parts in the usual line, switched on to start with. */
internal val SYSINFO_USUAL: Set<String> = SYSINFO_PART_LIST.filter { it.usual }.map { it.key }.toSet()

/** The line /sysinfo sends: the parts switched on, in order, the app's first and then " | ". */
internal fun IrcViewModel.buildSysInfoLine(enabled: Set<String>): String =
    sysInfoLine(SYSINFO_PARTS.filter { it in enabled }.mapNotNull { k -> sysInfoPart(k)?.let { k to it } }, _state.value.settings.sysinfoSeparator.sep)

/** [parts], each as it's sent, in one line: the app's first and " | " after it, the rest by [sep]. */
internal fun sysInfoLine(parts: List<Pair<String, String>>, sep: String = ", "): String {
    val app = parts.firstOrNull { it.first == "app" }?.second
    val rest = parts.filter { it.first != "app" }.joinToString(sep) { it.second }
    return listOfNotNull(app, rest.takeIf { it.isNotBlank() }).joinToString(" | ").replace('\r', ' ').replace('\n', ' ').trim()
}

/** One /sysinfo part, worded as it's sent, read when asked; null where the phone doesn't say. */
internal fun IrcViewModel.sysInfoPart(key: String): String? = runCatching {
    fun labelled(label: String, value: String?) = value?.takeIf { it.isNotBlank() }?.let { "$label: $it" }
    when (key) {
        "app" -> "Heidrun v${BuildConfig.VERSION_NAME}"
        "device" -> "Device: ${Build.MANUFACTURER} ${Build.MODEL} running Android ${Build.VERSION.RELEASE} ${Build.VERSION.CODENAME} (API ${Build.VERSION.SDK_INT})"
        "cpu" -> "CPU: ${Runtime.getRuntime().availableProcessors()}-core ${readCpuModel().ifBlank { "Unknown" }}"
        "memory" -> {
            val mi = ActivityManager.MemoryInfo()
            (appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
            "Memory: " + fmtAmounts(mi.totalMem, mi.availMem) + (swapTotalBytes()?.let { ", swap ${fmtBytes(it)}" } ?: "") +
                (if (mi.lowMemory) ", low on memory" else "")
        }
        "storage" -> {
            val stat = StatFs(android.os.Environment.getDataDirectory().absolutePath)
            val total = stat.blockCountLong * stat.blockSizeLong
            val free = stat.availableBlocksLong * stat.blockSizeLong
            "Storage: " + fmtAmounts(total, free) + (appContext.removableStorage()?.let { ", $it" } ?: "")
        }
        "graphics" -> "Graphics: " + (cachedGpu ?: readGpuRendererBestEffort().also { cachedGpu = it })
        "uptime" -> "Uptime: ${fmtUptime(SystemClock.elapsedRealtime())}"
        "battery" -> labelled("Battery", deviceVar("battery"))
        else -> sysinfoValue(key)?.let { labelled(SYSINFO_LABELS[key] ?: key, it) }
    }
}.getOrNull()

/** How each part beyond the usual ones is labelled in the line sent. */
private val SYSINFO_LABELS = mapOf(
    "batteryhealth" to "Battery health", "power" to "Power", "chip" to "Chip", "cpufreq" to "CPU speed",
    "gles" to "Graphics APIs", "display" to "Display", "screen" to "Screen", "screens" to "Screens", "fold" to "Fold",
    "hardware" to "Hardware", "features" to "Has", "sensors" to "Sensors", "cameras" to "Cameras", "haptics" to "Vibration",
    "audio" to "Audio out", "keyboards" to "Keyboards attached", "keyboard" to "Typing with", "developer" to "Developer", "software" to "Software",
    "sleep" to "Since restart", "network" to "Network", "netdetail" to "Connection",
    "screenreader" to "Screen reader", "accessibility" to "Accessibility", "heidrun" to "Heidrun",
    "automation" to "Automation", "services" to "Other accessibility services", "build" to "Build", "baseband" to "Baseband",
    "timezone" to "Time zone", "carrier" to "Carrier", "privateaddresses" to "Private addresses", "publicaddresses" to "Public addresses", "devicename" to "Device name",
    "traffic" to "Data since restart", "restarts" to "Times started", "wifi" to "Wi-Fi",
    "charging" to "Charging", "codecs" to "Video", "drm" to "DRM", "inputs" to "Other input", "state" to "Phone state",
    "region" to "Region", "security" to "Security", "dns" to "DNS",
    "heidrunuse" to "Heidrun is using", "volumes" to "Volume", "ircserver" to "Server",
)

/**
 * A part's value alone, short, as its variable gives it ($fold, $services); null where there's
 * none. Everything comes from what Android gives an app without asking.
 */
internal fun IrcViewModel.sysinfoValue(key: String): String? = runCatching {
    when (key) {
        "batteryhealth" -> {
            val i = appContext.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)) ?: return@runCatching null
            val health = when (i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
                BatteryManager.BATTERY_HEALTH_GOOD -> "good"
                BatteryManager.BATTERY_HEALTH_OVERHEAT -> "overheating"
                BatteryManager.BATTERY_HEALTH_DEAD -> "dead"
                BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "over voltage"
                BatteryManager.BATTERY_HEALTH_COLD -> "cold"
                BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "failing"
                else -> null
            }
            val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
                ?.let { tenths ->
                    val c = tenths / 10.0
                    if (_state.value.settings.sysinfoFahrenheit) String.format(Locale.US, "%.1f°F", c * 9 / 5 + 32)
                    else String.format(Locale.US, "%.1f°C", c)
                }
            val tech = i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)
            val cycles = if (Build.VERSION.SDK_INT >= 34) {
                i.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1).takeIf { it >= 0 }?.let { "$it cycles" }
            } else null
            listOfNotNull(health, temp, tech, cycles).joinToString(", ")
        }
        "power" -> {
            val pm = appContext.getSystemService(android.os.PowerManager::class.java)
            val saver = if (pm?.isPowerSaveMode == true) "battery saver on" else "battery saver off"
            val heat = if (Build.VERSION.SDK_INT >= 29) when (pm?.currentThermalStatus) {
                android.os.PowerManager.THERMAL_STATUS_NONE -> "running cool"
                android.os.PowerManager.THERMAL_STATUS_LIGHT -> "running warm"
                android.os.PowerManager.THERMAL_STATUS_MODERATE -> "running hot"
                android.os.PowerManager.THERMAL_STATUS_SEVERE, android.os.PowerManager.THERMAL_STATUS_CRITICAL -> "overheating"
                android.os.PowerManager.THERMAL_STATUS_EMERGENCY, android.os.PowerManager.THERMAL_STATUS_SHUTDOWN -> "about to shut down from heat"
                else -> null
            } else null
            listOfNotNull(saver, heat, appContext.thermalHeadroom()).joinToString(", ")
        }
        "chip" -> chipName()
        "cpufreq" -> {
            val max = (0 until Runtime.getRuntime().availableProcessors()).mapNotNull { n ->
                runCatching { File("/sys/devices/system/cpu/cpu$n/cpufreq/cpuinfo_max_freq").readText().trim().toLong() }.getOrNull()
            }.maxOrNull()
            max?.let { String.format(Locale.US, "up to %.2f GHz", it / 1_000_000.0) }
        }
        "gles" -> {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val gl = am.deviceConfigurationInfo.glEsVersion?.let { "OpenGL ES $it" }
            val vulkan = if (appContext.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)) "Vulkan" else null
            listOfNotNull(gl, appContext.vulkanVersion() ?: vulkan).joinToString(", ")
        }
        "display" -> listOfNotNull(deviceVar("resolution"), appContext.refreshRange() ?: deviceVar("refresh"), "${appContext.resources.displayMetrics.densityDpi} dpi").joinToString(", ")
        "screen" -> {
            val display = appContext.getSystemService(android.hardware.display.DisplayManager::class.java)?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
            val mode = display?.mode
            val metrics = appContext.resources.displayMetrics
            val inches = mode?.let {
                val w = it.physicalWidth / metrics.xdpi.toDouble()
                val h = it.physicalHeight / metrics.ydpi.toDouble()
                String.format(Locale.US, "%.1f inches", kotlin.math.sqrt(w * w + h * h))
            }
            @Suppress("DEPRECATION")
            val hdr = if (display?.hdrCapabilities?.supportedHdrTypes?.isNotEmpty() == true) "HDR" else null
            val config = appContext.resources.configuration
            val night = config.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
            val dark = if (night == android.content.res.Configuration.UI_MODE_NIGHT_YES) "dark mode" else "light mode"
            val font = "font ${kotlin.math.round(config.fontScale * 100).toInt()}%"
            val size = "display size ${kotlin.math.round(metrics.densityDpi * 100.0 / android.util.DisplayMetrics.DENSITY_DEVICE_STABLE).toInt()}%"
            listOfNotNull(inches, appContext.hdrKinds() ?: hdr, appContext.wideColour(), appContext.brightness(), dark, font, size, screenTimeout()).joinToString(", ")
        }
        "screens" -> screensInfo()
        "fold" -> foldState()
        "hardware" -> listOfNotNull(
            Build.BRAND.takeIf { it.isNotBlank() }?.let { "brand $it" },
            Build.BOARD.takeIf { it.isNotBlank() }?.let { "board $it" },
            Build.HARDWARE.takeIf { it.isNotBlank() }?.let { "hardware $it" },
        ).joinToString(", ")
        "features" -> {
            val pm = appContext.packageManager
            listOf(
                android.content.pm.PackageManager.FEATURE_NFC to "NFC",
                android.content.pm.PackageManager.FEATURE_FINGERPRINT to "fingerprint",
                android.content.pm.PackageManager.FEATURE_FACE to "face unlock",
                android.content.pm.PackageManager.FEATURE_UWB to "UWB",
                android.content.pm.PackageManager.FEATURE_TELEPHONY_EUICC to "eSIM",
                android.content.pm.PackageManager.FEATURE_WIFI_AWARE to "Wi-Fi Aware",
                android.content.pm.PackageManager.FEATURE_BLUETOOTH_LE to "Bluetooth LE",
                android.content.pm.PackageManager.FEATURE_SENSOR_HINGE_ANGLE to "hinge",
            ).filter { pm.hasSystemFeature(it.first) }.map { it.second }.plus(listOfNotNull(dualSim())).plus(appContext.audioFeatures()).joinToString(", ")
        }
        "cameras" -> camerasInfo()
        "haptics" -> hapticsInfo()
        "audio" -> audioOutInfo()
        "keyboards" -> physicalKeyboards()
        "keyboard" -> typingKeyboard()
        "developer" -> developerInfo()
        "sensors" -> appContext.getSystemService(android.hardware.SensorManager::class.java)
            ?.getSensorList(android.hardware.Sensor.TYPE_ALL)?.size?.toString()
        "software" -> listOfNotNull(
            oneUiVersion() ?: makerAndroidVersion(), deviceVar("patch")?.let { "security patch $it" }, playSystemUpdate(),
            deviceVar("kernel")?.let { "kernel $it" },
            // Not the language: region says it, a part that tells more about you.
        ).plus(appContext.moreSoftware()).joinToString(", ")
        "sleep" -> {
            val since = SystemClock.elapsedRealtime()
            val awake = SystemClock.uptimeMillis()
            "awake ${fmtPct(if (since > 0) awake.toDouble() / since else 0.0)} of ${fmtUptime(since)}"
        }
        "traffic" -> dataTraffic()
        "restarts" -> android.provider.Settings.Global.getInt(appContext.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1)
            .takeIf { it > 0 }?.let { "$it" }
        "wifi" -> wifiDetails()
        "network" -> networkKind()
        "netdetail" -> {
            val cm = appContext.getSystemService(android.net.ConnectivityManager::class.java)
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork) ?: return@runCatching null
            val metered = if (caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) "not metered" else "metered"
            val down = caps.linkDownstreamBandwidthKbps.takeIf { it > 0 }?.let { "${it / 1000} Mbps down" }
            val up = caps.linkUpstreamBandwidthKbps.takeIf { it > 0 }?.let { "${it / 1000} Mbps up" }
            listOfNotNull(metered, down, up).joinToString(", ")
        }
        "screenreader" -> screenReaderName()
        "accessibility" -> accessibilityFeatures()
        "heidrun" -> {
            val build = if (BuildConfig.VERSION_NAME.contains("dev", ignoreCase = true)) "dev build" else "stable"
            val running = fmtUptime(SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime())
            val st = _state.value
            val nets = st.connections.values.count { it.connected }
            val chans = st.buffers.keys.count { k -> splitKey(k).second.let { it.isNotEmpty() && it[0] in LIKELY_CHANNEL_PREFIXES } }
            "$build, running $running, on $nets ${if (nets == 1) "network" else "networks"}, $chans ${if (chans == 1) "channel" else "channels"}"
        }
        "heidrunuse" -> listOfNotNull(
            "${fmtBytes(android.os.Debug.getPss() * 1024)} memory",
            "${fmtUptime(android.os.Process.getElapsedCpuTime())} CPU time",
            "${fmtBytes(logs.internalLogsSize())} of logs",
            scriptManager.list().count { it.enabled && it.error == null }.let { "$it ${if (it == 1) "script" else "scripts"}" },
        ).joinToString(", ")
        "volumes" -> {
            val am = appContext.getSystemService(android.media.AudioManager::class.java) ?: return@runCatching null
            listOf(
                android.media.AudioManager.STREAM_MUSIC to "media", android.media.AudioManager.STREAM_RING to "ring",
                android.media.AudioManager.STREAM_NOTIFICATION to "notifications", android.media.AudioManager.STREAM_ACCESSIBILITY to "accessibility",
            ).mapNotNull { (stream, name) ->
                am.getStreamMaxVolume(stream).takeIf { it > 0 }?.let { "$name ${fmtPct(am.getStreamVolume(stream).toDouble() / it)}" }
            }.joinToString(", ")
        }
        // This network's: its server's software, the encryption, a bouncer seen, and the lag.
        "ircserver" -> {
            val st = _state.value
            val netId = splitKey(st.selectedBuffer).first
            val conn = st.connections[netId]?.takeIf { it.connected } ?: return@runCatching null
            val client = runtimes[netId]?.client
            listOfNotNull(
                client?.serverVersion, client?.tlsSummary?.let { "TLS $it" },
                conn.detectedBouncer?.let { "through $it" }, conn.lagMs?.let { "lag $it ms" },
            ).joinToString(", ")
        }
        "automation" -> enabledServices().filter { it.kind == ServiceKind.AUTOMATION }.joinToString(", ") { it.name }.ifBlank { "none" }
        "services" -> enabledServices().filter { it.kind == ServiceKind.OTHER }.joinToString(", ") { it.name }.ifBlank { "none" }
        "build" -> listOfNotNull(
            Build.DISPLAY.takeIf { it.isNotBlank() }, Build.VERSION.INCREMENTAL.takeIf { it.isNotBlank() },
            Build.BOOTLOADER.takeIf { it.isNotBlank() && it != Build.UNKNOWN }?.let { "bootloader $it" },
        ).distinct().joinToString(", ")
        // One per SIM on a dual SIM phone, usually the same: each version once.
        "baseband" -> Build.getRadioVersion()?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct()?.joinToString(", ")
        "timezone" -> {
            val zone = java.time.ZoneId.systemDefault()
            val offset = zone.rules.getOffset(java.time.Instant.now()).id.let { if (it == "Z") "+00:00" else it }
            "${zone.id} (UTC$offset)"
        }
        "carrier" -> listOfNotNull(
            appContext.getSystemService(android.telephony.TelephonyManager::class.java)?.networkOperatorName?.takeIf { it.isNotBlank() },
        ).plus(appContext.carrierMore()).joinToString(", ")
        "charging" -> appContext.chargingInfo()
        "codecs" -> videoCodecs()
        "drm" -> widevineInfo()
        "inputs" -> appContext.otherInputs()
        "state" -> appContext.phoneState()
        "region" -> appContext.regionInfo()
        "security" -> appContext.securityInfo()
        "dns" -> appContext.dnsInfo()
        // Those only the network itself reaches, and those reachable from the internet. The
        // address a router or carrier shows the internet for IPv4 isn't the phone's to know.
        "privateaddresses", "publicaddresses" -> {
            val cm = appContext.getSystemService(android.net.ConnectivityManager::class.java)
            val private = key == "privateaddresses"
            cm?.getLinkProperties(cm.activeNetwork)?.linkAddresses
                ?.mapNotNull { it.address }
                ?.filter { isPrivateAddress(it) == private }
                ?.mapNotNull { it.hostAddress?.substringBefore('%') }
                ?.joinToString(", ")
        }
        // The name the phone was given in its settings, which is often its owner's.
        "devicename" -> android.provider.Settings.Global.getString(appContext.contentResolver, android.provider.Settings.Global.DEVICE_NAME)
        else -> null
    }
}.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

/**
 * Whether the phone folds, and how it's folded now, from its hinge angle; null on a phone that
 * doesn't fold. The angle comes from a sensor read for at most half a second, off the main thread.
 */
/**
 * How many screens, and each one's size, resolution and top refresh rate, and whether it's off.
 * From Android 16 QPR2, every built-in screen, the one that's off too, as a flip phone's cover
 * screen while it's open; before, the screens that are on. External ones are counted too.
 */
@Suppress("DEPRECATION") // getRealMetrics: its dpi is the screen's own, as WindowMetrics doesn't give.
private fun IrcViewModel.screensInfo(): String? {
    val dm = appContext.getSystemService(android.hardware.display.DisplayManager::class.java) ?: return null
    // DisplayManager.DISPLAY_CATEGORY_BUILT_IN_DISPLAYS, by its value: earlier Android lists none for it.
    val builtIn = runCatching { dm.getDisplays("android.hardware.display.category.BUILT_IN_DISPLAYS").toList() }
        .getOrDefault(emptyList())
    val builtInIds = builtIn.map { it.displayId }.toSet()
    val screens = (builtIn + dm.displays.toList()).distinctBy { it.displayId }
    if (screens.isEmpty()) return null
    val each = screens.map { d ->
        val mode = d.mode
        val m = android.util.DisplayMetrics().also { d.getRealMetrics(it) }
        val inches = if (m.xdpi > 0 && m.ydpi > 0) {
            val w = mode.physicalWidth / m.xdpi.toDouble()
            val h = mode.physicalHeight / m.ydpi.toDouble()
            String.format(Locale.US, "%.1f inches", kotlin.math.sqrt(w * w + h * h))
        } else null
        val hz = d.supportedModes.maxOfOrNull { it.refreshRate }?.let { "up to ${kotlin.math.round(it).toInt()} Hz" }
        val off = if (d.state == android.view.Display.STATE_OFF) "off" else null
        val external = if (builtIn.isNotEmpty() && d.displayId !in builtInIds) "external" else null
        listOfNotNull(external, inches, "${mode.physicalWidth}x${mode.physicalHeight}", hz, off).joinToString(", ")
    }
    return (if (screens.size == 1) "1 screen: " else "${screens.size} screens: ") + each.joinToString("; ")
}

private fun IrcViewModel.foldState(): String? {
    if (!appContext.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_SENSOR_HINGE_ANGLE)) return null
    if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) return "foldable"
    val sm = appContext.getSystemService(android.hardware.SensorManager::class.java) ?: return "foldable"
    val sensor = sm.getDefaultSensor(android.hardware.Sensor.TYPE_HINGE_ANGLE) ?: return "foldable"
    val latch = java.util.concurrent.CountDownLatch(1)
    var angle: Float? = null
    val listener = object : android.hardware.SensorEventListener {
        override fun onSensorChanged(e: android.hardware.SensorEvent) {
            angle = e.values.firstOrNull()
            latch.countDown()
        }
        override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
    }
    val thread = android.os.HandlerThread("hinge").apply { start() }
    sm.registerListener(listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_NORMAL, android.os.Handler(thread.looper))
    latch.await(500, java.util.concurrent.TimeUnit.MILLISECONDS)
    sm.unregisterListener(listener)
    thread.quitSafely()
    val a = angle ?: return "foldable"
    val pose = when {
        a < 20f -> "folded"
        a < 160f -> "half open"
        else -> "open"
    }
    return "foldable, $pose (${a.toInt()}°)"
}

/** Accessibility features on: magnification, high-contrast text, colour correction and so on. */
private fun IrcViewModel.accessibilityFeatures(): String {
    val cr = appContext.contentResolver
    fun secure(key: String) = runCatching { android.provider.Settings.Secure.getInt(cr, key, 0) == 1 }.getOrDefault(false)
    val out = mutableListOf<String>()
    if (secure("accessibility_display_magnification_enabled")) out += "magnification"
    if (secure("high_text_contrast_enabled")) out += "high-contrast text"
    if (secure("accessibility_display_inversion_enabled")) out += "colour inversion"
    if (secure("accessibility_display_daltonizer_enabled")) out += "colour correction"
    if (secure("accessibility_captioning_enabled")) out += "captions"
    val anim = runCatching { android.provider.Settings.Global.getFloat(cr, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f)
    if (anim == 0f) out += "animations off"
    // The accessibility tools on, such as Voice Access or Switch Access, by their own names.
    enabledServices().filter { it.kind == ServiceKind.AID }.forEach { out += it.name }
    return out.joinToString(", ").ifBlank { "none" }
}

/** What an accessibility service is for, as far as can be told. */
internal enum class ServiceKind { SCREEN_READER, AID, AUTOMATION, OTHER }

/** An accessibility service on, by its own name where Android shows it, and what it's for. */
internal data class EnabledService(val pkg: String, val name: String, val kind: ServiceKind)

/** Accessibility tools by package, where the app doesn't say so itself. */
private val ACCESSIBILITY_AIDS = setOf(
    "com.google.android.apps.accessibility.voiceaccess",
    "com.google.android.accessibility.switchaccess",
    "com.google.android.accessibility.selecttospeak",
    "com.google.android.accessibility.brailleback",
    "com.google.android.apps.accessibility.maui.actionblocks",
)

/** Automation apps that use an accessibility service, by package; joaomgcd's AutoApps by prefix. */
private val AUTOMATION_APPS = mapOf(
    "net.dinglisch.android.taskerm" to "Tasker",
    "com.arlosoft.macrodroid" to "MacroDroid",
    "com.llamalab.automate" to "Automate",
    "io.github.sds100.keymapper" to "Key Mapper",
    "flar2.homebutton" to "Button Mapper",
    "com.jarsilio.android.autoautorotate" to "Auto Auto-Rotate",
    "ch.gridvision.ppam.androidautomagic" to "Automagic",
    "com.twofortyfouram.locale" to "Locale",
    "ryey.easer" to "Easer",
)

/** Which kind [pkg] is by its package alone, where Android doesn't say. */
internal fun serviceKindByPackage(pkg: String): ServiceKind = when {
    pkg in SCREEN_READERS -> ServiceKind.SCREEN_READER
    pkg in ACCESSIBILITY_AIDS -> ServiceKind.AID
    pkg in AUTOMATION_APPS || pkg.startsWith("com.joaomgcd.") -> ServiceKind.AUTOMATION
    else -> ServiceKind.OTHER
}

/**
 * The accessibility services on, sorted by what they're for. Heidrun declares in its manifest
 * that it looks for them, so Android shows it their names and what they say of themselves,
 * which needs no permission: one giving spoken feedback is a screen reader, and one its maker
 * marks as an accessibility tool (Android 12 and later, which Play holds them to) is one.
 * Automation apps don't say, so they're known by package; anything else is other.
 */
private fun IrcViewModel.enabledServices(): List<EnabledService> {
    val am = appContext.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
    val pm = appContext.packageManager
    val visible = am?.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK).orEmpty()
        .mapNotNull { info ->
            val pkg = info.resolveInfo?.serviceInfo?.packageName ?: return@mapNotNull null
            val name = runCatching { info.resolveInfo.loadLabel(pm).toString() }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: SCREEN_READERS[pkg] ?: AUTOMATION_APPS[pkg] ?: pkg
            val byPackage = serviceKindByPackage(pkg)
            val kind = when {
                byPackage == ServiceKind.SCREEN_READER -> ServiceKind.SCREEN_READER
                (info.feedbackType and android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN) != 0 &&
                    byPackage != ServiceKind.AUTOMATION -> ServiceKind.SCREEN_READER
                byPackage == ServiceKind.AUTOMATION -> ServiceKind.AUTOMATION
                Build.VERSION.SDK_INT >= 31 && info.isAccessibilityTool -> ServiceKind.AID
                else -> byPackage
            }
            EnabledService(pkg, name, kind)
        }
    if (visible.isNotEmpty()) return visible.distinctBy { it.pkg }
    // Where the list is hidden, Android's setting of enabled services, by package.
    return runCatching {
        android.provider.Settings.Secure.getString(appContext.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
    }.getOrNull().orEmpty().split(':').map { it.substringBefore('/').trim() }.filter { it.isNotEmpty() }.distinct()
        .map { pkg -> EnabledService(pkg, SCREEN_READERS[pkg] ?: AUTOMATION_APPS[pkg] ?: pkg, serviceKindByPackage(pkg)) }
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

/** A size as /sysinfo writes it: GB or MB counted in 1024s, in 1000s, or GiB and MiB, as set. */
internal fun IrcViewModel.fmtBytes(b: Long): String {
    val s = _state.value.settings
    val k = if (s.sysinfoSizes == SysinfoSizes.GB_1000) 1000.0 else 1024.0
    val (g, m) = if (s.sysinfoSizes == SysinfoSizes.GIB) "GiB" to "MiB" else "GB" to "MB"
    return when {
        b >= k * k * k -> String.format(Locale.US, "%.${s.sysinfoDecimals.coerceIn(0, 2)}f%s", b / (k * k * k), g)
        b >= k * k -> String.format(Locale.US, "%.0f%s", b / (k * k), m)
        else -> "${b}B"
    }
}

internal fun IrcViewModel.fmtPct(v: Double): String =
    String.format(Locale.US, "%.${_state.value.settings.sysinfoDecimals.coerceIn(0, 2)}f%%", (v * 100.0).coerceIn(0.0, 100.0))

/** Memory's or storage's [total] and [free], as much of them as set: the total, used and free, and their percentages. */
internal fun IrcViewModel.fmtAmounts(total: Long, free: Long): String {
    val used = (total - free).coerceAtLeast(0L)
    val pct = if (total > 0) used.toDouble() / total else 0.0
    return when (_state.value.settings.sysinfoAmounts) {
        SysinfoAmounts.TOTAL -> fmtBytes(total)
        SysinfoAmounts.USED_FREE -> "${fmtBytes(total)} total, ${fmtBytes(used)} used, ${fmtBytes(free)} free"
        SysinfoAmounts.PERCENT -> "${fmtBytes(total)} total, ${fmtBytes(used)} (${fmtPct(pct)}) used, ${fmtBytes(free)} (${fmtPct(1.0 - pct)}) free"
    }
}

/** A length of time as /sysinfo writes it: "2d 3h 4m 5s", without the seconds, or "2 days, 3 hours, 4 minutes". */
internal fun IrcViewModel.fmtUptime(ms: Long): String = fmtDuration(ms, _state.value.settings.sysinfoUptime)

internal fun fmtDuration(ms: Long, style: SysinfoUptime): String {
    val s = ms / 1000
    val days = s / 86400
    val h = (s % 86400) / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return when (style) {
        SysinfoUptime.SHORT -> if (days > 0) "${days}d ${h}h ${m}m ${sec}s" else "${h}h ${m}m ${sec}s"
        SysinfoUptime.NO_SECONDS -> if (days > 0) "${days}d ${h}h ${m}m" else "${h}h ${m}m"
        SysinfoUptime.LONG -> {
            fun n(v: Long, one: String) = "$v $one" + if (v == 1L) "" else "s"
            listOfNotNull(n(days, "day").takeIf { days > 0 }, n(h, "hour").takeIf { days > 0 || h > 0 }, n(m, "minute"))
                .joinToString(", ")
        }
    }
}

fun IrcViewModel.setNetworkAutoConnect(netId: String, enabled: Boolean) {
    val n = _state.value.networks.firstOrNull { it.id == netId } ?: return
    viewModelScope.launch { savedOrSaid { repo.upsertNetwork(n.copy(autoConnect = enabled)) } }

    // Turning autoConnect off also clears pending auto-reconnect state, so the network is
    // neither restored on the next process start nor retried by a running backoff. A current
    // connection is left up: the user is asking not to bring it back automatically, not to drop
    // it now. It stays wanted, so Auto-reconnect still decides whether it comes back when it
    // drops. Opening Heidrun again doesn't restore it, as maybeRestoreDesiredConnections then
    // restores only networks with autoConnect on; the connection service restarted by Android
    // after it ended the process does.
    val conn = _state.value.connections[netId]
    val live = conn?.connected == true || conn?.connecting == true
    if (!enabled && !live) {
        val removed = desiredConnected.remove(netId)
        if (removed) persistDesiredNetworkIds()
        startConnects.remove(netId)
        // Cancel any backoff coroutine waiting to retry. If it's currently sleeping,
        // its next wake-up will see desiredConnected no longer contains netId and exit.
        autoReconnectJobs.remove(netId)?.cancel()
        reconnectAttempts.remove(netId)
    }
}

fun IrcViewModel.saveEditingNetwork(profile: NetworkProfile, clientCertDraft: ClientCertDraft?, removeClientCert: Boolean) {
    viewModelScope.launch {
        _state.update { st -> st.copy(networkEditError = null) }
        // A network needs a server, and a name no other network has: logs and notification
        // channels are kept by name, so two of one name would share them. Two named alike from
        // before are left to be saved as they are.
        val was = _state.value.networks.firstOrNull { it.id == profile.id }
        val problem = when {
            profile.host.isBlank() -> appContext.getString(R.string.bouncer_net_host_required)
            was?.name != profile.name && _state.value.networks.any { it.id != profile.id && sameLogName(it.name, profile.name) } ->
                appContext.getString(R.string.vm_network_name_taken, profile.name)
            else -> null
        }
        if (problem != null) {
            _state.update { st -> st.copy(screen = AppScreen.NETWORK_EDIT, editingNetwork = profile, networkEditError = problem) }
            return@launch
        }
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
            if (profile.proxyType != fail.terrible.dev.heidrun.connection.ProxyType.NONE && !pp.isNullOrBlank()) {
                repo.secretStore.setProxyPassword(profile.id, pp)
            } else {
                repo.secretStore.clearProxyPassword(profile.id)
            }

            val np = profile.nickServPassword?.trim()
            if (!np.isNullOrBlank()) {
                repo.secretStore.setNickServPassword(profile.id, np)
            } else {
                repo.secretStore.clearNickServPassword(profile.id)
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
            nickServPassword = null,
            tlsClientCertLabel = profile.tlsClientCertLabel
        )

        // A soju netid belongs to the account and network it was learned for; pointing the
        // profile elsewhere drops it, or a rename seen on the old network would undo the edit.
        val stored = _state.value.networks.firstOrNull { it.id == profile.id }
        // Set up push notifications sets this, maybe while the editor was open.
        if (stored != null) updated = updated.copy(zncPushMode = stored.zncPushMode)
        // Connecting once vouches only for the host and port it connected to.
        updated = updated.copy(hasConnected = stored != null && stored.hasConnected &&
            stored.host.equals(updated.host, ignoreCase = true) && stored.port == updated.port)
        if (stored != null && updated.bouncerNetworkId != null && (
                stored.bouncerKind != updated.bouncerKind ||
                !stored.host.equals(updated.host, ignoreCase = true) || stored.port != updated.port ||
                stored.bouncerAccount() != updated.bouncerAccount() ||
                !stored.bouncerNetworkName.equals(updated.bouncerNetworkName, ignoreCase = true))
        ) {
            updated = updated.copy(bouncerNetworkId = null)
        }

        // A certificate given up goes only once the network is saved without it: one that
        // can't be saved still uses it.
        var certGone: String? = null
        if (removeClientCert) {
            certGone = profile.tlsClientCertId
            updated = updated.copy(tlsClientCertId = null, tlsClientCertLabel = null)
        }

        var certNew: String? = null
        if (clientCertDraft != null) {
            val oldCertId = updated.tlsClientCertId
            val stored = try {
                // A file that won't import leaves the network with the certificate it had, not none.
                withContext(Dispatchers.IO) { repo.secretStore.importClientCert(profile.id, clientCertDraft) }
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
            certGone = oldCertId ?: certGone
            certNew = stored.certId
        }

        // Logs and notification channels are kept by network name; follow a rename, unless
        // another network still has the old name and uses them. Until the logs have moved, its
        // lines go where they are, whichever name is known by then.
        val renamedFrom = stored?.name?.takeIf { old -> old != updated.name &&
            _state.value.networks.none { it.id != updated.id && sameLogName(it.name, old) } }
        if (renamedFrom != null) logNames[updated.id] = renamedFrom

        try {
            repo.upsertNetwork(updated)
        } catch (e: java.io.IOException) {
            logNames.remove(updated.id)
            // Not saved: the editor stays open with what was typed, and says so. The network
            // keeps its certificate, and one just imported for it isn't left unused.
            android.util.Log.w("IrcViewModel", "Couldn't save a network", e)
            withContext(Dispatchers.IO) { runCatching { repo.secretStore.removeClientCert(profile.id, certNew) } }
            _state.update { st -> st.copy(
                screen = AppScreen.NETWORK_EDIT,
                editingNetwork = profile,
                networkEditError = appContext.getString(R.string.vm_not_saved)
            ) }
            return@launch
        }
        withContext(Dispatchers.IO) { runCatching { repo.secretStore.removeClientCert(profile.id, certGone) } }
        runCatching { repo.setLastNetworkId(updated.id) }
        // Sharing mutes or pins with soju switched: take effect on this connection now.
        if (stored != null) applySojuSharing(updated.id, stored, updated)
        if (renamedFrom != null) {
            val folder = _state.value.settings.logFolderUri
            // In turn with the lines being logged, so none is written to the old folder after.
            withContext(logLane) {
                runCatching { logs.renameNetwork(renamedFrom, updated.name, folder) }
                logNames[updated.id] = updated.name
            }
            // Once the state has the new name, and the lines queued before it did are written,
            // the name is the network's own again.
            launch {
                _state.first { st -> st.networks.none { it.id == updated.id && it.name == renamedFrom } }
                withContext(logLane) { logNames.remove(updated.id, updated.name) }
            }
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

/** Whether networks named [a] and [b] would share logs, as shared storage doesn't tell capitals apart. */
internal fun IrcViewModel.sameLogName(a: String, b: String): Boolean =
    logs.networkDirName(a).equals(logs.networkDirName(b), ignoreCase = true)

/**
 * [name] for a network made from a backup or a bouncer, or, when one of [others] would share its
 * logs, [name] with the first number from 2 that none of them has, as "Libera (2)".
 */
internal fun IrcViewModel.nameOfItsOwn(name: String, others: Collection<String>): String {
    if (others.none { sameLogName(it, name) }) return name
    // Short enough that the number is never cut from the log folder's name.
    val base = name.trim().take(70)
    return generateSequence(2) { it + 1 }.map { "$base ($it)" }.first { c -> others.none { sameLogName(it, c) } }
}

/**
 * Forgets what network [id] kept outside its profile, now the profile is gone: its passwords, its
 * FiSH and Off-the-Record keys, its certificates and ECDSA login key, and its per-channel
 * settings. Left behind, a later network given the same id would pick them up. [certId] is its
 * imported client certificate, read from the profile before it went.
 */
internal suspend fun IrcViewModel.forgetNetworkSecrets(id: String, certId: String?) {
    repo.secretStore.clearSaslPassword(id)
    repo.secretStore.clearServerPassword(id)
    repo.secretStore.clearProxyPassword(id)
    repo.secretStore.clearNickServPassword(id)
    // Drop every E2E key configured for this network's targets - the profile
    // is gone, the keys would dangle and leak storage (and confusing UI if
    // the same network slug is later re-created).
    runCatching { repo.secretStore.clearAllE2eKeysForNetwork(id) }
    e2eKeyStore.forgetNetwork(id)
    // Its own Off-the-Record key goes with it.
    runCatching { otrKeys.removeKey(id) }
    otrBridges.remove(id)
    otrOurFingerprints.remove(id)
    runCatching { repo.removeChannelPrefsForNetwork(id) }
    withContext(Dispatchers.IO) {
        runCatching { repo.secretStore.removeClientCert(id, certId) }
        NetworkCertificates.delete(NetworkCertificates.aliasFor(id))
        SaslEcdsaKeys.delete(id)
    }
}

fun IrcViewModel.deleteNetwork(id: String) {
    deletedNetworkIds.add(id)
    // Read before the profile goes: its imported certificate's file goes with it.
    val certId = _state.value.networks.firstOrNull { it.id == id }?.tlsClientCertId
    viewModelScope.launch {
        // A connected server is told to forget our push endpoint before the network goes,
        // or it keeps pushing to it.
        runtimes[id]?.client?.takeIf { it.hasWebPushCap() }?.let { c ->
            fail.terrible.dev.heidrun.push.WebPushManager.subscription(appContext, c.webPushVapidKey())
                ?.let { sub -> runCatching { c.webPushUnregister(sub.endpoint) } }
        }
        // Not deleted: it stays on the list, with its passwords and keys, and the person is told.
        if (!savedOrSaid { repo.deleteNetwork(id) }) {
            deletedNetworkIds.remove(id)
            return@launch
        }
        forgetNetworkSecrets(id, certId)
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
