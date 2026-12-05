/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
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

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import java.util.Locale

// More /sysinfo parts and details. Like the rest, each comes from what Android gives an app
// without a permission Heidrun doesn't have; any one a phone refuses is left out, not the part.

/** The context these read from, named as in the view model they were written for. */
private val Context.appContext: Context get() = this

/** [block]'s value, or null when the phone refuses it or doesn't have it; a refusal is logged. */
private inline fun <T> quietly(block: () -> T?): T? = runCatching(block)
    .onFailure { android.util.Log.d("Sysinfo", "A detail wasn't read", it) }.getOrNull()

/** Swap, such as zram or Samsung's RAM Plus, from /proc/meminfo; null with none. */
internal fun swapTotalBytes(): Long? = quietly {
    java.io.File("/proc/meminfo").readLines().firstOrNull { it.startsWith("SwapTotal:") }
        ?.substringAfter(':')?.trim()?.substringBefore(' ')?.toLongOrNull()?.times(1024)
}?.takeIf { it > 0 }

/** Removable storage mounted now, such as an SD card or USB drive, by kind. */
internal fun Context.removableStorage(): String? = quietly {
    val sm = appContext.getSystemService(android.os.storage.StorageManager::class.java)
    sm.storageVolumes.filter { it.isRemovable && it.state == android.os.Environment.MEDIA_MOUNTED }
        .map { v -> if (v.getDescription(appContext).contains("USB", ignoreCase = true)) "USB storage" else "SD card" }
        .distinct().joinToString(", ").ifBlank { null }
}

/** The Vulkan version the GPU supports, such as "Vulkan 1.3"; null without Vulkan. */
internal fun Context.vulkanVersion(): String? = quietly {
    val v = appContext.packageManager.systemAvailableFeatures
        .firstOrNull { it.name == android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }?.version
        ?: return@quietly null
    "Vulkan ${v shr 22}.${(v shr 12) and 0x3ff}"
}

/** How near the phone is to slowing itself for heat, as Android forecasts it. */
internal fun Context.thermalHeadroom(): String? = quietly {
    if (Build.VERSION.SDK_INT < 30) return@quietly null
    val pm = appContext.getSystemService(android.os.PowerManager::class.java)
    val h = pm.getThermalHeadroom(10)
    if (h.isNaN() || h < 0f) null else "${kotlin.math.round(h * 100).toInt()}% of the way to slowing for heat"
}

/** The refresh rates the screen offers at its resolution now, such as "1 to 120 Hz". */
internal fun Context.refreshRange(): String? = quietly {
    val display = appContext.getSystemService(android.hardware.display.DisplayManager::class.java)
        .getDisplay(android.view.Display.DEFAULT_DISPLAY)
    val now = display.mode
    val rates = display.supportedModes
        .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
        .map { kotlin.math.round(it.refreshRate).toInt() }.distinct().sorted()
    when {
        rates.size > 1 -> "${rates.first()} to ${rates.last()} Hz"
        else -> null
    }
}

/** Which kinds of HDR the screen shows, such as "HDR10, HDR10+, HLG". */
internal fun Context.hdrKinds(): String? = quietly {
    val display = appContext.getSystemService(android.hardware.display.DisplayManager::class.java)
        .getDisplay(android.view.Display.DEFAULT_DISPLAY)
    val types = if (Build.VERSION.SDK_INT >= 34) display.mode.supportedHdrTypes.toList()
        else @Suppress("DEPRECATION") display.hdrCapabilities?.supportedHdrTypes?.toList().orEmpty()
    types.mapNotNull {
        when (it) {
            android.view.Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
            android.view.Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> "HDR10+"
            android.view.Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
            android.view.Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"
            else -> null
        }
    }.distinct().joinToString(", ").ifBlank { null }
}

/** Whether the screen shows wide colour. */
internal fun Context.wideColour(): String? = quietly {
    if (appContext.resources.configuration.isScreenWideColorGamut) "wide colour" else null
}

/** The screen's brightness as set, and whether it adjusts itself. */
internal fun Context.brightness(): String? = quietly {
    val cr = appContext.contentResolver
    val auto = android.provider.Settings.System.getInt(cr, android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE, -1) ==
        android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    val level = android.provider.Settings.System.getInt(cr, android.provider.Settings.System.SCREEN_BRIGHTNESS, -1)
    // At least 1% when it's on at all, so the lowest setting isn't read as off.
    val pct = level.takeIf { it in 0..255 }?.let {
        "brightness ${kotlin.math.round(it * 100 / 255.0).toInt().coerceAtLeast(if (it > 0) 1 else 0)}%"
    }
    listOfNotNull(pct, if (auto) "adaptive brightness" else null).joinToString(", ").ifBlank { null }
}

/**
 * A media performance class, named for the Android version whose requirements it meets: API 30
 * is 11, 31 is 12, 33 is 13, on from there. Null for none.
 */
internal fun performanceClassName(cls: Int): String? = when {
    cls >= 33 -> "${cls - 20}"
    cls >= 31 -> "12"
    cls == 30 -> "11"
    else -> null
}

/** Audio the phone has: spatial audio, low-latency and pro audio. */
internal fun Context.audioFeatures(): List<String> = buildList {
    val pm = appContext.packageManager
    if (Build.VERSION.SDK_INT >= 32) quietly {
        val sp = appContext.getSystemService(android.media.AudioManager::class.java).spatializer
        if (sp.immersiveAudioLevel != android.media.Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE) "spatial audio" else null
    }?.let { add(it) }
    if (pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_AUDIO_PRO)) add("pro audio")
    else if (pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_AUDIO_LOW_LATENCY)) add("low-latency audio")
}

/** The WebView in use and its version, the Android performance class and extension level. */
internal fun Context.moreSoftware(): List<String> = buildList {
    quietly { android.webkit.WebView.getCurrentWebViewPackage()?.versionName?.substringBefore(' ') }
        ?.let { add("WebView $it") }
    if (Build.VERSION.SDK_INT >= 31) performanceClassName(Build.VERSION.MEDIA_PERFORMANCE_CLASS)
        ?.let { add("performance class $it") }
    if (Build.VERSION.SDK_INT >= 30) quietly { android.os.ext.SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R) }
        ?.takeIf { it > 0 }?.let { add("extension level $it") }
}

/** The SIM's and the network's country, roaming, and the signal, for the carrier part. */
internal fun Context.carrierMore(): List<String> = buildList {
    val tm = appContext.getSystemService(android.telephony.TelephonyManager::class.java) ?: return@buildList
    quietly { tm.simCountryIso }?.takeIf { it.isNotBlank() }?.let { add("SIM ${it.uppercase(Locale.US)}") }
    quietly { tm.networkCountryIso }?.takeIf { it.isNotBlank() }?.let { add("network ${it.uppercase(Locale.US)}") }
    if (quietly { tm.isNetworkRoaming } == true) add("roaming")
    if (Build.VERSION.SDK_INT >= 28) quietly { tm.signalStrength?.level }
        ?.takeIf { it in 0..4 }?.let { add("signal $it of 4") }
}

/** Widevine's security level, L1 for HD streaming or L3, and the highest HDCP level. */
internal fun widevineInfo(): String? = quietly {
    val widevine = java.util.UUID.fromString("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed")
    if (!android.media.MediaDrm.isCryptoSchemeSupported(widevine)) return@quietly null
    val drm = android.media.MediaDrm(widevine)
    try {
        val level = quietly { drm.getPropertyString("securityLevel") }?.takeIf { it.isNotBlank() }
        val hdcp = if (Build.VERSION.SDK_INT >= 28) quietly {
            when (drm.maxHdcpLevel) {
                android.media.MediaDrm.HDCP_V1 -> "HDCP 1"
                android.media.MediaDrm.HDCP_V2 -> "HDCP 2.0"
                android.media.MediaDrm.HDCP_V2_1 -> "HDCP 2.1"
                android.media.MediaDrm.HDCP_V2_2 -> "HDCP 2.2"
                android.media.MediaDrm.HDCP_V2_3 -> "HDCP 2.3"
                else -> null
            }
        } else null
        listOfNotNull(level?.let { "Widevine $it" } ?: "Widevine", hdcp).joinToString(", ")
    } finally {
        if (Build.VERSION.SDK_INT >= 28) drm.close() else @Suppress("DEPRECATION") drm.release()
    }
}

/** Video formats the phone decodes and encodes in hardware. */
internal fun videoCodecs(): String? = quietly {
    if (Build.VERSION.SDK_INT < 29) return@quietly null
    val formats = listOf(
        android.media.MediaFormat.MIMETYPE_VIDEO_AVC to "H.264",
        android.media.MediaFormat.MIMETYPE_VIDEO_HEVC to "H.265",
        android.media.MediaFormat.MIMETYPE_VIDEO_VP9 to "VP9",
        android.media.MediaFormat.MIMETYPE_VIDEO_AV1 to "AV1",
        android.media.MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION to "Dolby Vision",
    )
    val infos = android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
        .filter { it.isHardwareAccelerated && !it.isAlias }
    fun names(encoder: Boolean) = formats.filter { (mime, _) ->
        infos.any { it.isEncoder == encoder && it.supportedTypes.any { t -> t.equals(mime, ignoreCase = true) } }
    }.map { it.second }
    val dec = names(false)
    val enc = names(true)
    listOfNotNull(
        dec.takeIf { it.isNotEmpty() }?.let { "decodes ${it.joinToString(", ")}" },
        enc.takeIf { it.isNotEmpty() }?.let { "encodes ${it.joinToString(", ")}" },
    ).joinToString("; ").ifBlank { null }
}

/** How the phone is charging: from what, at what voltage and power, and how long until full. */
internal fun Context.chargingInfo(): String? = quietly {
    val i = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return@quietly null
    val from = when (i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
        BatteryManager.BATTERY_PLUGGED_AC -> "charger"
        BatteryManager.BATTERY_PLUGGED_USB -> "USB"
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
        BatteryManager.BATTERY_PLUGGED_DOCK -> "dock"
        else -> null
    }
    val millivolts = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1).takeIf { it > 0 }
    val volts = millivolts?.let { String.format(Locale.US, "%.2f V", it / 1000.0) }
    if (from == null) return@quietly listOfNotNull("not charging", volts).joinToString(", ")
    val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    // Microamps, positive or negative by maker: its size is what matters.
    val microamps = quietly { bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }
        ?.takeIf { it != Int.MIN_VALUE && it != 0 }?.let { kotlin.math.abs(it.toLong()) }
    val watts = if (microamps != null && millivolts != null)
        String.format(Locale.US, "%.1f W", microamps / 1_000_000.0 * millivolts / 1000.0) else null
    val toFull = if (Build.VERSION.SDK_INT >= 28) quietly { bm.computeChargeTimeRemaining() }
        ?.takeIf { it > 0 }?.let { ms ->
            val minutes = (ms + 59_999) / 60_000
            "full in " + if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
        } else null
    listOfNotNull("from $from", volts, watts, toFull).joinToString(", ")
}

/** Airplane mode, Bluetooth, NFC, location, Do Not Disturb, sound, data saver, automatic time and mode. */
internal fun Context.phoneState(): String? = quietly {
    val cr = appContext.contentResolver
    fun onOff(name: String, on: Boolean?) = on?.let { "$name ${if (it) "on" else "off"}" }
    val airplane = quietly { android.provider.Settings.Global.getInt(cr, android.provider.Settings.Global.AIRPLANE_MODE_ON) == 1 }
    val bluetooth = quietly { appContext.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.isEnabled }
    val nfc = quietly { android.nfc.NfcAdapter.getDefaultAdapter(appContext)?.isEnabled }
    val location = if (Build.VERSION.SDK_INT >= 28)
        quietly { appContext.getSystemService(android.location.LocationManager::class.java).isLocationEnabled } else null
    val dnd = quietly {
        when (appContext.getSystemService(android.app.NotificationManager::class.java).currentInterruptionFilter) {
            android.app.NotificationManager.INTERRUPTION_FILTER_ALL -> "Do Not Disturb off"
            android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "Do Not Disturb, priority only"
            android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS -> "Do Not Disturb, alarms only"
            android.app.NotificationManager.INTERRUPTION_FILTER_NONE -> "Do Not Disturb, total silence"
            else -> null
        }
    }
    val sound = quietly {
        when (appContext.getSystemService(android.media.AudioManager::class.java).ringerMode) {
            android.media.AudioManager.RINGER_MODE_NORMAL -> "sound on"
            android.media.AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
            android.media.AudioManager.RINGER_MODE_SILENT -> "silent"
            else -> null
        }
    }
    val dataSaver = quietly {
        appContext.getSystemService(android.net.ConnectivityManager::class.java).restrictBackgroundStatus ==
            android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }
    val autoTime = quietly { android.provider.Settings.Global.getInt(cr, android.provider.Settings.Global.AUTO_TIME) == 1 }
    val mode = quietly {
        when (appContext.getSystemService(android.app.UiModeManager::class.java).currentModeType) {
            android.content.res.Configuration.UI_MODE_TYPE_DESK -> "desk mode"
            android.content.res.Configuration.UI_MODE_TYPE_CAR -> "car mode"
            android.content.res.Configuration.UI_MODE_TYPE_TELEVISION -> "TV"
            android.content.res.Configuration.UI_MODE_TYPE_WATCH -> "watch"
            android.content.res.Configuration.UI_MODE_TYPE_VR_HEADSET -> "VR headset"
            else -> null
        }
    }
    listOfNotNull(
        onOff("airplane mode", airplane), onOff("Bluetooth", bluetooth), onOff("NFC", nfc),
        onOff("location", location), dnd, sound, onOff("data saver", dataSaver), onOff("automatic time", autoTime), mode,
    ).joinToString(", ").ifBlank { null }
}

/** The languages set, the clock, temperature unit and first day of the week. */
internal fun Context.regionInfo(): String? = quietly {
    val languages = androidx.core.os.LocaleListCompat.getAdjustedDefault().let { list ->
        (0 until list.size()).mapNotNull { list[it]?.getDisplayName(Locale.ENGLISH) }
    }.distinct()
    val clock = if (android.text.format.DateFormat.is24HourFormat(appContext)) "24-hour clock" else "12-hour clock"
    val temperature = quietly {
        when (androidx.core.text.util.LocalePreferences.getTemperatureUnit()) {
            androidx.core.text.util.LocalePreferences.TemperatureUnit.CELSIUS -> "Celsius"
            androidx.core.text.util.LocalePreferences.TemperatureUnit.FAHRENHEIT -> "Fahrenheit"
            androidx.core.text.util.LocalePreferences.TemperatureUnit.KELVIN -> "Kelvin"
            else -> null
        }
    }
    val weekStart = quietly {
        when (androidx.core.text.util.LocalePreferences.getFirstDayOfWeek()) {
            androidx.core.text.util.LocalePreferences.FirstDayOfWeek.MONDAY -> "week starts Monday"
            androidx.core.text.util.LocalePreferences.FirstDayOfWeek.SUNDAY -> "week starts Sunday"
            androidx.core.text.util.LocalePreferences.FirstDayOfWeek.SATURDAY -> "week starts Saturday"
            androidx.core.text.util.LocalePreferences.FirstDayOfWeek.FRIDAY -> "week starts Friday"
            else -> null
        }
    }
    listOfNotNull(languages.joinToString(", ").ifBlank { null }, clock, temperature, weekStart).joinToString("; ")
}

/** Mice, touchpads, game controllers and styluses attached, by kind and name. */
internal fun Context.otherInputs(): String? = quietly {
    val im = appContext.getSystemService(android.hardware.input.InputManager::class.java)
    im.inputDeviceIds.toList().mapNotNull { im.getInputDevice(it) }
        .filter { !it.isVirtual && (Build.VERSION.SDK_INT < 29 || it.isExternal) }
        .mapNotNull { d ->
            fun has(s: Int) = (d.sources and s) == s
            val kind = when {
                has(android.view.InputDevice.SOURCE_GAMEPAD) || has(android.view.InputDevice.SOURCE_JOYSTICK) -> "game controller"
                has(android.view.InputDevice.SOURCE_STYLUS) -> "stylus"
                has(android.view.InputDevice.SOURCE_TOUCHPAD) -> "touchpad"
                has(android.view.InputDevice.SOURCE_MOUSE) -> "mouse"
                else -> null
            } ?: return@mapNotNull null
            "$kind (${d.name})"
        }.distinct().joinToString(", ").ifBlank { "none" }
}

/** Whether a screen lock is set, the storage encrypted, and a StrongBox security chip there. */
internal fun Context.securityInfo(): String? = quietly {
    val lock = quietly { appContext.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure }
        ?.let { if (it) "screen lock set" else "no screen lock" }
    val encrypted = quietly {
        when (appContext.getSystemService(android.app.admin.DevicePolicyManager::class.java).storageEncryptionStatus) {
            android.app.admin.DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE,
            android.app.admin.DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER,
            android.app.admin.DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_DEFAULT_KEY -> "encrypted"
            android.app.admin.DevicePolicyManager.ENCRYPTION_STATUS_INACTIVE -> "not encrypted"
            else -> null
        }
    }
    val strongBox = if (appContext.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_STRONGBOX_KEYSTORE))
        "StrongBox" else null
    listOfNotNull(lock, encrypted, strongBox).joinToString(", ").ifBlank { null }
}

/** Private DNS, and the DNS servers the connection uses. */
internal fun Context.dnsInfo(): String? = quietly {
    val cm = appContext.getSystemService(android.net.ConnectivityManager::class.java)
    val lp = cm.getLinkProperties(cm.activeNetwork) ?: return@quietly null
    val private = if (Build.VERSION.SDK_INT >= 28) {
        when {
            lp.privateDnsServerName != null -> "Private DNS ${lp.privateDnsServerName}"
            lp.isPrivateDnsActive -> "Private DNS automatic"
            else -> "Private DNS off"
        }
    } else null
    val servers = lp.dnsServers.mapNotNull { it.hostAddress?.substringBefore('%') }.distinct()
        .takeIf { it.isNotEmpty() }?.let { "servers ${it.joinToString(", ")}" }
    listOfNotNull(private, servers).joinToString(", ").ifBlank { null }
}
