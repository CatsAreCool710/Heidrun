/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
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

import android.os.Build
import java.util.Locale

// More of /sysinfo's parts, each from what Android gives an app without asking, and the preview
// Settings shows of what each sends.

/** Each part as /sysinfo would send it now, for Settings to show under its switch. Off the main thread. */
internal fun IrcViewModel.sysinfoPreview(): Map<String, String?> = SYSINFO_PARTS.associateWith { sysInfoPart(it) }

/** The cameras, back ones first, by megapixels at their largest, such as "back 50 MP, back 12 MP, front 10 MP". */
internal fun IrcViewModel.camerasInfo(): String? {
    val cm = appContext.getSystemService(android.hardware.camera2.CameraManager::class.java) ?: return null
    val cams = cm.cameraIdList.mapNotNull { id ->
        val c = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: return@mapNotNull null
        val facing = when (c.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING)) {
            android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK -> "back"
            android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT -> "front"
            android.hardware.camera2.CameraCharacteristics.LENS_FACING_EXTERNAL -> "external"
            else -> return@mapNotNull null
        }
        val sizes = listOfNotNull(
            c.get(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE),
            if (Build.VERSION.SDK_INT >= 31) c.get(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE_MAXIMUM_RESOLUTION) else null,
        )
        val mp = sizes.maxOfOrNull { it.width.toLong() * it.height } ?: return@mapNotNull null
        facing to (mp + 500_000) / 1_000_000
    }
    if (cams.isEmpty()) return null
    val order = listOf("back", "front", "external")
    return cams.sortedWith(compareBy({ order.indexOf(it.first) }, { -it.second }))
        .joinToString(", ") { "${it.first} ${it.second} MP" }
}

/** The vibration motor: none, simple, with strength control, or rich effects and how many of the eight. */
internal fun IrcViewModel.hapticsInfo(): String? {
    val v = if (Build.VERSION.SDK_INT >= 31) {
        appContext.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(android.os.Vibrator::class.java)
    } ?: return null
    if (!v.hasVibrator()) return "none"
    val strength = if (v.hasAmplitudeControl()) "strength control" else null
    val rich = if (Build.VERSION.SDK_INT >= 31) {
        // The eight effects Heydrun's vibrations are made of.
        val n = v.arePrimitivesSupported(
            android.os.VibrationEffect.Composition.PRIMITIVE_CLICK, android.os.VibrationEffect.Composition.PRIMITIVE_THUD,
            android.os.VibrationEffect.Composition.PRIMITIVE_SPIN, android.os.VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
            android.os.VibrationEffect.Composition.PRIMITIVE_SLOW_RISE, android.os.VibrationEffect.Composition.PRIMITIVE_QUICK_FALL,
            android.os.VibrationEffect.Composition.PRIMITIVE_TICK, android.os.VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
        ).count { it }
        if (n > 0) "rich effects, $n of 8" else null
    } else null
    return listOfNotNull(rich, strength).joinToString(", ").ifEmpty { "simple" }
}

/**
 * Where sound plays now: the speaker, wired headphones, Bluetooth, USB, HDMI or a hearing aid,
 * by kind rather than name, as a name may be one you gave it. A device that's connected but not
 * playing isn't said: on Android 13 and up, from where media is sent; before, from whether
 * Bluetooth or wired headphones are in use.
 */
internal fun IrcViewModel.audioOutInfo(): String? {
    val am = appContext.getSystemService(android.media.AudioManager::class.java) ?: return null
    if (Build.VERSION.SDK_INT >= 33) {
        val media = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).build()
        val kinds = runCatching { am.getAudioDevicesForAttributes(media) }.getOrDefault(emptyList())
            .mapNotNull { audioOutKind(it.type) }.distinct()
        if (kinds.isNotEmpty()) return kinds.joinToString(", ")
    }
    @Suppress("DEPRECATION")
    return when {
        am.isBluetoothA2dpOn -> "Bluetooth"
        am.isWiredHeadsetOn -> "wired headphones"
        else -> "speaker"
    }
}

/** A sound output's kind, from AudioDeviceInfo's TYPE_ numbers; null for one not said. */
internal fun audioOutKind(type: Int): String? = when (type) {
    android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> "speaker"
    android.media.AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "earpiece"
    android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES, android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET -> "wired headphones"
    android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
    android.media.AudioDeviceInfo.TYPE_HEARING_AID -> "hearing aid"
    android.media.AudioDeviceInfo.TYPE_USB_HEADSET, android.media.AudioDeviceInfo.TYPE_USB_DEVICE -> "USB audio"
    android.media.AudioDeviceInfo.TYPE_HDMI -> "HDMI"
    // TYPE_BLE_HEADSET, TYPE_BLE_SPEAKER and TYPE_BLE_BROADCAST, by number: they're from Android 12 and 13.
    26, 27, 30 -> "Bluetooth LE"
    else -> null
}

/** Keyboards plugged in or paired, such as a Bluetooth keyboard or a braille display's keys, by name; "none" without. */
internal fun IrcViewModel.physicalKeyboards(): String? {
    if (Build.VERSION.SDK_INT < 29) return null
    val ids: IntArray = android.view.InputDevice.getDeviceIds() ?: IntArray(0)
    val names = ids.toList().mapNotNull { id -> android.view.InputDevice.getDevice(id) }
        .filter { !it.isVirtual && it.isExternal && it.keyboardType == android.view.InputDevice.KEYBOARD_TYPE_ALPHABETIC }
        .map { it.name }.distinct()
    return names.ifEmpty { listOf("none") }.joinToString(", ")
}

/** The keyboard you type with on screen, by its own name, such as "Braille keyboard". */
internal fun IrcViewModel.typingKeyboard(): String? {
    val imm = appContext.getSystemService(android.view.inputmethod.InputMethodManager::class.java) ?: return null
    val info = if (Build.VERSION.SDK_INT >= 34) imm.currentInputMethodInfo else {
        val id = android.provider.Settings.Secure.getString(appContext.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)
        imm.inputMethodList.firstOrNull { it.id == id }
    }
    return info?.loadLabel(appContext.packageManager)?.toString()
}

/** Developer options, USB debugging and wireless debugging, each on or off. */
internal fun IrcViewModel.developerInfo(): String {
    val cr = appContext.contentResolver
    fun on(key: String) = android.provider.Settings.Global.getInt(cr, key, 0) == 1
    fun said(on: Boolean) = if (on) "on" else "off"
    return "developer options ${said(on(android.provider.Settings.Global.DEVELOPMENT_SETTINGS_ENABLED))}, " +
        "USB debugging ${said(on(android.provider.Settings.Global.ADB_ENABLED))}, " +
        // Settings.Global.ADB_WIFI_ENABLED, by its name: it isn't in the SDK.
        "wireless debugging ${said(on("adb_wifi_enabled"))}"
}

/** Samsung's One UI version, from its own Build.VERSION.SEM_PLATFORM_INT (180000 is 9.0); null elsewhere. */
internal fun oneUiVersion(): String? {
    val sem = runCatching { Build.VERSION::class.java.getField("SEM_PLATFORM_INT").getInt(null) }.getOrNull() ?: return null
    val v = sem - 90_000
    if (v < 10_000) return null
    return "One UI ${v / 10_000}.${(v % 10_000) / 100}"
}

/**
 * Another maker's own Android, from the system property it sets: Xiaomi's HyperOS or MIUI,
 * Oppo's and OnePlus's ColorOS, Huawei's EMUI and vivo's; null elsewhere. One UI is read apart.
 */
internal fun makerAndroidVersion(): String? {
    fun prop(name: String): String? = runCatching {
        Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, name) as? String
    }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    prop("ro.mi.os.version.name")?.let { return "HyperOS ${it.removePrefix("OS")}" }
    prop("ro.miui.ui.version.name")?.let { return "MIUI ${it.removePrefix("V")}" }
    prop("ro.build.version.opporom")?.let { return "ColorOS ${it.removePrefix("V")}" }
    prop("ro.build.version.emui")?.let { return it.replace('_', ' ') }
    prop("ro.vivo.os.build.display.id")?.let { return it }
    return null
}

/** The Wi-Fi standard, Wi-Fi 6 and so on, from ScanResult's WIFI_STANDARD_ numbers. */
internal fun wifiStandardName(standard: Int): String? = when (standard) {
    1 -> "Wi-Fi 1 to 3"
    4 -> "Wi-Fi 4"
    5 -> "Wi-Fi 5"
    6 -> "Wi-Fi 6"
    7 -> "WiGig"
    8 -> "Wi-Fi 7"
    else -> null
}

/** The security of the Wi-Fi network, from WifiInfo's SECURITY_TYPE_ numbers. */
internal fun wifiSecurityName(type: Int): String? = when (type) {
    0 -> "open"
    1 -> "WEP"
    2 -> "WPA2"
    3 -> "WPA enterprise"
    4 -> "WPA3"
    5 -> "WPA3 enterprise 192-bit"
    9 -> "WPA3 enterprise"
    6 -> "enhanced open"
    else -> null
}

/**
 * The Wi-Fi you're on: its standard, band, link speed and security, without its name, which
 * would need location. Null off Wi-Fi.
 */
internal fun IrcViewModel.wifiDetails(): String? {
    if (Build.VERSION.SDK_INT < 29) return null
    val cm = appContext.getSystemService(android.net.ConnectivityManager::class.java) ?: return null
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return null
    if (!caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) return null
    val info = caps.transportInfo as? android.net.wifi.WifiInfo ?: return null
    return listOfNotNull(
        if (Build.VERSION.SDK_INT >= 30) wifiStandardName(info.wifiStandard) else null,
        info.frequency.takeIf { it > 0 }?.let { f -> when { f < 3000 -> "2.4 GHz"; f < 5925 -> "5 GHz"; else -> "6 GHz" } },
        info.linkSpeed.takeIf { it > 0 }?.let { "$it Mbps" },
        if (Build.VERSION.SDK_INT >= 31) wifiSecurityName(info.currentSecurityType) else null,
    ).joinToString(", ").takeIf { it.isNotEmpty() }
}

/** Data received and sent since the phone started, and by Heydrun. */
internal fun IrcViewModel.dataTraffic(): String? {
    val inAll = android.net.TrafficStats.getTotalRxBytes()
    val outAll = android.net.TrafficStats.getTotalTxBytes()
    if (inAll < 0 || outAll < 0) return null
    val uid = android.os.Process.myUid()
    val inOwn = android.net.TrafficStats.getUidRxBytes(uid)
    val outOwn = android.net.TrafficStats.getUidTxBytes(uid)
    val own = if (inOwn >= 0 && outOwn >= 0) ", Heydrun ${fmtBytes(inOwn)} in, ${fmtBytes(outOwn)} out" else ""
    return "${fmtBytes(inAll)} in, ${fmtBytes(outAll)} out$own"
}

/** Google Play system update, its date, from the module metadata package; null where there is none. */
internal fun IrcViewModel.playSystemUpdate(): String? {
    val name = runCatching { appContext.packageManager.getPackageInfo("com.google.android.modulemetadata", 0).versionName }.getOrNull()
    val date = name?.let { Regex("""\d{4}-\d{2}-\d{2}""").find(it)?.value } ?: return null
    return "Play system update $date"
}

/** "dual SIM" with two SIM slots or more, as an eSIM and a card. */
internal fun IrcViewModel.dualSim(): String? {
    val tm = appContext.getSystemService(android.telephony.TelephonyManager::class.java) ?: return null
    val n = if (Build.VERSION.SDK_INT >= 30) tm.activeModemCount else {
        @Suppress("DEPRECATION") tm.phoneCount
    }
    return if (n >= 2) "dual SIM" else null
}

/** "AV1 video" with a hardware AV1 decoder. */
internal fun av1Video(): String? {
    val list = android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
    val has = list.any { c ->
        !c.isEncoder && c.supportedTypes.any { it.equals("video/av01", ignoreCase = true) } &&
            (Build.VERSION.SDK_INT < 29 || c.isHardwareAccelerated)
    }
    return if (has) "AV1 video" else null
}

/** How long the screen waits before turning off, such as "turns off after 30 s". */
internal fun IrcViewModel.screenTimeout(): String? {
    val ms = android.provider.Settings.System.getLong(appContext.contentResolver, android.provider.Settings.System.SCREEN_OFF_TIMEOUT, -1L)
    if (ms <= 0) return null
    val s = ms / 1000
    val said = when {
        s >= 3600 && s % 3600 == 0L -> "${s / 3600} h"
        s >= 60 && s % 60 == 0L -> "${s / 60} min"
        else -> "$s s"
    }
    return String.format(Locale.US, "turns off after %s", said)
}
