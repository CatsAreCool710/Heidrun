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

import android.os.Build
import fail.terrible.dev.heydrun.BuildConfig
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * A plain-text report for bug reports: app and device, each network's state and negotiated
 * capabilities, recent errors, and with [rawLines] above zero that many recent raw lines per
 * connected network. Passwords are hidden in the raw lines.
 */
fun IrcViewModel.buildDebugInfo(rawLines: Int): String {
    val st = _state.value
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss")
    fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(timeFmt)
    val out = StringBuilder()
    out.appendLine("Heydrun debug info")
    out.appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    out.appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}")
    out.appendLine("Generated: ${Instant.now()}")
    val s = st.settings
    out.appendLine(
        "Settings: keepAlive=${s.keepAliveInBackground} webPush=${s.webPushEnabled} " +
            "logging=${s.loggingEnabled} rawLog=${s.rawLog} smartFilter=${s.smartFilter}"
    )
    for (net in st.networks) {
        val conn = st.connections[net.id]
        val rt = runtimes[net.id]
        out.appendLine()
        out.appendLine("Network: ${net.name} (${net.host}:${net.port}${if (net.useTls) ", TLS" else ", plaintext"}${if (net.bouncerKind != BouncerKind.NONE) ", ${net.bouncerKind}" else ""})")
        val stateText = when {
            conn?.connected == true -> "connected"
            conn?.connecting == true -> "connecting"
            else -> "not connected"
        }
        out.appendLine("  State: $stateText${conn?.status?.let { ", \"$it\"" } ?: ""}${conn?.lagMs?.let { ", lag ${it} ms" } ?: ""}")
        if (rt != null) {
            val caps = runCatching { rt.client.enabledCaps() }.getOrDefault(emptyList())
            out.appendLine("  Caps: ${if (caps.isEmpty()) "(none)" else caps.joinToString(" ")}")
            val sup = rt.support
            out.appendLine("  ISUPPORT: CASEMAPPING=${sup.caseMapping} CHANTYPES=${sup.chantypes} PREFIX=(${sup.prefixModes})${sup.prefixSymbols}${sup.linelen?.let { " LINELEN=$it" } ?: ""}")
            out.appendLine("  Pending send: ${rt.client.sendBacklogMs()} ms")
        }
        out.appendLine("  Buffers: ${st.buffers.keys.count { it.startsWith("${net.id}::") }}")
    }
    val errors = synchronized(recentErrors) { recentErrors.toList() }
    out.appendLine()
    out.appendLine("Recent errors:")
    if (errors.isEmpty()) out.appendLine("  (none)")
    for (e in errors) {
        val name = st.networks.firstOrNull { it.id == e.netId }?.name ?: e.netId
        out.appendLine("  ${clock(e.timeMs)} $name: ${e.text}")
    }
    if (rawLines > 0) {
        for (net in st.networks) {
            val rt = runtimes[net.id] ?: continue
            val lines = runCatching { rt.client.recentRawLines(rawLines) }.getOrDefault(emptyList())
            if (lines.isEmpty()) continue
            out.appendLine()
            out.appendLine("Raw lines, ${net.name} (last ${lines.size}, passwords hidden):")
            for ((t, outgoing, line) in lines) {
                out.appendLine("  ${clock(t)} ${if (outgoing) ">>" else "<<"} $line")
            }
        }
    }
    return out.toString()
}
