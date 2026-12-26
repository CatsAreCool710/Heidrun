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

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import android.view.accessibility.AccessibilityManager
import fail.terrible.dev.heidrun.data.SettingsJson
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * What a debug report holds beyond the basics. Each part that can reveal more about you, your
 * phone or your conversations is left out unless chosen; [hideNames] replaces names with stand-ins.
 */
data class DebugParts(
    /** Raw lines per network, 0 for none. */
    val rawLines: Int = 0,
    /** The last lines read aloud, with their words. */
    val speech: Boolean = false,
    /** Settings changed from their defaults. */
    val settings: Boolean = false,
    /** Screen reader and accessibility services, battery and background limits, network type. */
    val phone: Boolean = false,
    /** The last crash's stack trace. */
    val crash: Boolean = false,
    val hideNames: Boolean = true,
)

/** Notes a line read aloud, or held back, and [how], for the debug report; [said], for /again too. */
internal fun IrcViewModel.noteSpeech(how: String, text: String, said: Boolean = false): IrcViewModel.SpeechNote {
    return keepSpeechNote(IrcViewModel.SpeechNote(System.currentTimeMillis(), how, text, said))
}

/** Keeps [note], unless [noteSaid] has already. */
internal fun IrcViewModel.keepSpeechNote(note: IrcViewModel.SpeechNote): IrcViewModel.SpeechNote {
    synchronized(speechNotes) {
        if (note !in speechNotes) speechNotes.addLast(note)
        trimSpeechNotes()
    }
    return note
}

/** Heidrun's voice has started on [note]'s line, so it's the last thing said. */
internal fun IrcViewModel.noteSaid(note: IrcViewModel.SpeechNote) {
    synchronized(speechNotes) {
        speechNotes.remove(note)
        note.said = true
        speechNotes.addLast(note)
        trimSpeechNotes()
    }
}

/** Keeps the latest of those said and of the rest, each on their own, so a flood held back doesn't push out what /again can say. */
private fun IrcViewModel.trimSpeechNotes() {
    for (said in listOf(true, false)) {
        while (speechNotes.count { it.said == said } > MAX_SPEECH_NOTES) speechNotes.remove(speechNotes.first { it.said == said })
    }
}

/** How many lines read aloud the debug report has, and /again goes back. */
private const val MAX_SPEECH_NOTES = 20

/** Notes a sound asked for, [sound], and what became of it, [outcome], for the debug report. */
internal fun IrcViewModel.noteSound(sound: String, outcome: String) {
    synchronized(soundNotes) {
        soundNotes.addLast(IrcViewModel.SpeechNote(System.currentTimeMillis(), outcome, sound))
        while (soundNotes.size > MAX_SOUND_NOTES) soundNotes.removeFirst()
    }
}

private const val MAX_SOUND_NOTES = 30

fun IrcViewModel.buildDebugInfo(parts: DebugParts): String {
    val st = _state.value
    val s = st.settings
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss")
    fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(timeFmt)
    val out = StringBuilder()
    out.appendLine("Heidrun debug info")
    out.appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), ${BuildStamp.kind} build")
    out.appendLine("Build: ${BuildStamp.text}")
    out.appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}")
    out.appendLine("Generated: ${Instant.now()}")
    out.appendLine(
        "Settings: keepAlive=${s.keepAliveInBackground} webPush=${s.webPushEnabled} " +
            "logging=${s.loggingEnabled} rawLog=${s.rawLog} smartFilter=${s.smartFilter}"
    )

    if (parts.crash) {
        out.appendLine()
        out.appendLine("Last crash:")
        val crash = LastCrash.read(appContext)
        if (crash == null) out.appendLine("  (none kept)") else crash.lineSequence().forEach { out.appendLine("  $it") }
    }

    if (parts.phone) {
        out.appendLine()
        out.appendLine("Phone:")
        phoneDetails(appContext).forEach { out.appendLine("  $it") }
    }

    if (parts.settings) {
        out.appendLine()
        out.appendLine("Settings changed from the defaults (passwords, keys and tokens left out):")
        val changed = changedSettings(s)
        if (changed.isEmpty()) out.appendLine("  (none)")
        changed.forEach { out.appendLine("  $it") }
    }

    // Speech: always how it's set and how it's going; the words read only when chosen.
    out.appendLine()
    out.appendLine("Speech:")
    val voice = if (s.speechEngine == SpeechEngine.TEXT_TO_SPEECH) ", voice engine ${ttsSpeaker.engineName() ?: "not started"}" else ""
    out.appendLine("  Reads with: ${s.speechEngine}$voice")
    // Read aloud when Heidrun isn't open: always Heidrun's voice, so its engine too.
    out.appendLine(
        "  When Heidrun isn't open: " + if (!s.speech.inBackground) "off" else
            "on, reads ${s.speech.backgroundReads}, while locked: ${if (s.speech.whileLocked) "on" else "off"}, " +
                "voice engine ${ttsSpeaker.engineName() ?: "not started"}"
    )
    out.appendLine("  Read aloud: ${s.readMessagesAloud}, busy summary: ${s.speechBusySummary}")
    out.appendLine("  Voice queue: ${ttsSpeaker.queued} waiting, ${ttsSpeaker.dropped} cut since start")
    val notes = synchronized(speechNotes) { speechNotes.sortedBy { it.timeMs } }.takeLast(MAX_SPEECH_NOTES)
    val byHow = notes.groupingBy { it.how }.eachCount().entries.joinToString(", ") { "${it.value} ${it.key}" }
    out.appendLine("  Lately: ${notes.size} lines" + if (byHow.isEmpty()) "" else "; $byHow")
    if (parts.speech) {
        for (n in notes) out.appendLine("  ${clock(n.timeMs)} ${n.how}: ${n.text.take(300)}")
    }

    out.appendLine()
    out.appendLine("Sounds: ${if (s.appSoundsEnabled) "on" else "off"}, ${s.appSoundStream}, volume ${Math.round(s.appSoundVolume * 100)}%, loaded ${soundsLoaded() ?: "not yet"}")
    out.appendLine("  In the background: ${s.appSoundsInBackground}, keep alive ${s.keepAliveInBackground}, service running ${KeepAliveService.isRunning}, now ${backgroundSoundsOffWhy()?.let { "off: $it" } ?: "on"}")
    out.appendLine("  Vibrate in the background: ${s.sounds.vibrateInBackground}, now ${backgroundVibrationOffWhy()?.let { "off: $it" } ?: "on"}")
    // Sound flood protection's settings, and how many sounds and vibrations it held back.
    val f = s.sounds
    out.appendLine("  Flood protection: " + if (!f.limitFloods) "off" else
        "on, time between sounds ${f.soundGapMs} ms, between alerts ${f.alertGapMs} ms, important events " +
            (if (f.importantAlways) "always play" else "wait") + "; quiet floods " +
            (if (f.quietFloods) "on, ${f.floodCount} alerts in ${f.floodWindowSeconds} s, sound back after ${f.floodLullSeconds} s" else "off") +
            "; catching up: ${f.catchUp}, missed after ${f.catchUpMinutes} min")
    out.appendLine("  Held back since Heidrun started: ${SoundGate.shared.heldBack}")
    // Each sound asked for lately, and what became of it: no words of anyone's, only its kind.
    val sounds = synchronized(soundNotes) { soundNotes.toList() }
    if (sounds.isEmpty()) out.appendLine("  None asked for since Heidrun started")
    for (n in sounds) out.appendLine("  ${clock(n.timeMs)} ${n.text}: ${n.how}")

    val scripts = runCatching { scriptManager.list() }.getOrDefault(emptyList())
    out.appendLine()
    out.appendLine("Scripts:")
    if (scripts.isEmpty()) out.appendLine("  (none)")
    for (sc in scripts) {
        val from = sc.catalogueVersion?.let { "catalogue $it${if (sc.edited) ", edited" else ""}" } ?: "own"
        out.appendLine("  ${sc.name}: ${if (sc.enabled) "on" else "off"}, $from${sc.error?.let { ", error: $it" } ?: ""}")
    }

    for (net in st.networks) {
        val conn = st.connections[net.id]
        val rt = runtimes[net.id]
        val hist = netHistory[net.id]
        out.appendLine()
        out.appendLine("Network: ${net.name} (${net.host}:${net.port}${if (net.useTls) ", TLS" else ", plaintext"}${if (net.bouncerKind != BouncerKind.NONE) ", ${net.bouncerKind}" else ""})")
        val stateText = when {
            conn?.connected == true -> "connected"
            conn?.connecting == true -> "connecting"
            else -> "not connected"
        }
        out.appendLine("  State: $stateText${conn?.status?.let { ", \"$it\"" } ?: ""}${conn?.lagMs?.let { ", lag ${it} ms" } ?: ""}")
        if (hist != null) {
            val since = if (hist.upSinceMs > 0) ", up since ${clock(hist.upSinceMs)}" else ""
            out.appendLine("  Connections since start: ${hist.connects}$since")
            hist.lastDrop?.let { out.appendLine("  Last dropped: ${clock(hist.lastDropAtMs)} $it") }
        }
        out.appendLine("  Reconnect attempts now: ${reconnectAttempts[net.id] ?: 0}")
        val bouncerSeen = conn?.detectedBouncer?.let { ", bouncer seen: $it" } ?: ""
        out.appendLine("  Proxy: ${net.proxyType}, SASL: ${if (net.saslEnabled) net.saslMechanism.name else "off"}$bouncerSeen")
        if (conn?.tlsPinMismatch == true) out.appendLine("  TLS: the certificate doesn't match the one pinned")
        if (rt != null) {
            rt.client.serverVersion?.let { out.appendLine("  Server: $it") }
            rt.client.tlsSummary?.let { out.appendLine("  TLS: $it") }
            val caps = runCatching { rt.client.enabledCaps() }.getOrDefault(emptyList())
            val offered = runCatching { rt.client.offeredCaps() }.getOrDefault(emptyList())
            out.appendLine("  Caps: ${if (caps.isEmpty()) "(none)" else caps.joinToString(" ")}")
            val notTaken = offered.filterNot { it in caps }
            if (notTaken.isNotEmpty()) out.appendLine("  Offered, not enabled: ${notTaken.joinToString(" ")}")
            val sup = rt.support
            out.appendLine("  ISUPPORT: CASEMAPPING=${sup.caseMapping} CHANTYPES=${sup.chantypes} PREFIX=(${sup.prefixModes})${sup.prefixSymbols}${sup.linelen?.let { " LINELEN=$it" } ?: ""}")
            out.appendLine("  Pending send: ${rt.client.sendBacklogMs()} ms")
        }
        val keys = st.buffers.keys.filter { it.startsWith("${net.id}::") }
        val chantypes = chanTypesFor(net.id)
        out.appendLine("  Buffers: ${keys.size}, channels: ${keys.count { splitKey(it).second.firstOrNull()?.let { c -> c in chantypes } == true }}")
    }
    val errors = synchronized(recentErrors) { recentErrors.toList() }
    out.appendLine()
    out.appendLine("Recent errors:")
    if (errors.isEmpty()) out.appendLine("  (none)")
    for (e in errors) {
        val name = st.networks.firstOrNull { it.id == e.netId }?.name ?: e.netId
        out.appendLine("  ${clock(e.timeMs)} $name: ${e.text}")
    }
    if (parts.rawLines > 0) {
        for (net in st.networks) {
            val rt = runtimes[net.id] ?: continue
            val lines = runCatching { rt.client.recentRawLines(parts.rawLines) }.getOrDefault(emptyList())
            if (lines.isEmpty()) continue
            out.appendLine()
            out.appendLine("Raw lines, ${net.name} (last ${lines.size}, passwords hidden):")
            for ((t, outgoing, line) in lines) {
                out.appendLine("  ${clock(t)} ${if (outgoing) ">>" else "<<"} $line")
            }
        }
    }
    if (!parts.hideNames) return out.toString()
    // Every name Heidrun knows, then those the lines themselves hold.
    val names = DebugNames()
    for (net in st.networks) {
        names.network(net.name)
        names.server(net.host)
        names.server(net.proxyHost)
        names.nick(net.nick)
        net.altNick?.let { names.nick(it) }
        names.user(net.username)
        runtimes[net.id]?.myNick?.let { names.nick(it) }
        // The name of the server connected to, on the report's Server line.
        runtimes[net.id]?.client?.serverVersion?.substringBefore(' ')?.let { names.server(it) }
        val chantypes = chanTypesFor(net.id)
        for (key in st.buffers.keys.filter { it.startsWith("${net.id}::") }) {
            val name = splitKey(key).second
            if (name.startsWith("*")) continue
            if (name.firstOrNull()?.let { it in chantypes } == true) names.channel(name) else names.nick(name)
        }
    }
    return names.hide(out.toString())
}

/** The phone's side: what reads aloud, what may stop Heidrun in the background, and how it's online. */
private fun phoneDetails(ctx: Context): List<String> {
    val out = mutableListOf<String>()
    val am = ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    if (am != null) {
        fun enabled(kind: Int) = runCatching {
            am.getEnabledAccessibilityServiceList(kind).map { it.resolveInfo.serviceInfo.packageName }.distinct()
        }.getOrDefault(emptyList())
        val spoken = enabled(AccessibilityServiceInfo.FEEDBACK_SPOKEN)
        out += "Screen readers: ${spoken.joinToString(", ").ifEmpty { "none" }}, touch exploration ${am.isTouchExplorationEnabled}"
        val others = enabled(AccessibilityServiceInfo.FEEDBACK_ALL_MASK) - spoken.toSet()
        if (others.isNotEmpty()) out += "Other accessibility services: ${others.joinToString(", ")}"
    }
    out += "Keep alive service running: ${KeepAliveService.isRunning}"
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val optimised = if (pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true) "off for Heidrun" else "on"
    out += "Battery optimisation: $optimised, battery saver ${pm?.isPowerSaveMode == true}"
    if (Build.VERSION.SDK_INT >= 28) {
        val actm = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        out += "Background restricted: ${actm?.isBackgroundRestricted == true}"
    }
    out += "Notifications allowed: ${androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled()}"
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    if (cm != null) {
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val kinds = listOfNotNull(
            "Wi-Fi".takeIf { caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true },
            "mobile".takeIf { caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true },
            "ethernet".takeIf { caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true },
            "VPN".takeIf { caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true },
        )
        val saver = cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        out += "Network: ${kinds.joinToString(" + ").ifEmpty { "none" }}, metered ${cm.isActiveNetworkMetered}, data saver $saver"
    }
    return out
}

/** A setting whose value is never put in a report, by its saved name. */
private val SECRET_SETTING = Regex("pass|secret|token|apikey|api_key|privkey|private|cert|cookie|endpoint|auth", RegexOption.IGNORE_CASE)

/**
 * Each setting changed from its default, as "name = value". Secret ones say only that they're
 * set; lists and maps give only how many entries, as they hold names and words of your own.
 */
internal fun changedSettings(s: UiSettings): List<String> {
    val now = SettingsJson.toSettingsJson(s)
    val defaults = SettingsJson.toSettingsJson(UiSettings())
    return now.keys().asSequence().sorted().mapNotNull { k ->
        val v = now.opt(k)
        if (v?.toString() == defaults.opt(k)?.toString()) return@mapNotNull null
        val shown = when {
            SECRET_SETTING.containsMatchIn(k) -> "(set, not shown)"
            v is JSONArray -> "(${v.length()} entries)"
            v is JSONObject -> "(${v.length()} entries)"
            v is String && v.length > 200 -> v.take(200) + "…"
            else -> v.toString()
        }
        "$k = $shown"
    }.toList()
}
