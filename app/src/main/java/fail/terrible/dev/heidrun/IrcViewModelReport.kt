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

import kotlinx.coroutines.flow.update

// The terms of use, agreed to before anything you type is sent, and reporting someone to those
// who can act on it: Heidrun runs no network, so a report goes to a channel's operators or is
// copied for the network's staff.

/** The terms of use, only to read, as from About. */
fun IrcViewModel.showTerms() {
    _state.update { it.copy(termsPrompt = TermsPrompt(readOnly = true)) }
}

/** The terms of use, to agree to before sending; [pending] is sent once they're agreed to. */
fun IrcViewModel.askTerms(pending: PendingInput? = null) {
    _state.update { it.copy(termsPrompt = TermsPrompt(pending = pending)) }
}

/**
 * The terms' answer. Agreeing keeps that and sends what was held; not now puts what was held
 * back in its conversation's message box, so nothing typed is lost.
 */
fun IrcViewModel.answerTerms(agree: Boolean) {
    val p = _state.value.termsPrompt ?: return
    _state.update { it.copy(termsPrompt = null) }
    if (p.readOnly) return
    val pending = p.pending
    if (agree) {
        updateSettings { copy(termsAccepted = true) }
        if (pending != null) sendUserInput(pending.raw, pending.targetKey, pending.pasteGuard)
    } else if (pending != null) {
        val key = pending.targetKey ?: _state.value.selectedBuffer
        if (key.isNotBlank()) {
            val (netId, buffer) = splitKey(key)
            keepFailedReply(netId, buffer, pending.raw)
        }
    }
}

/**
 * Report [nick] on [netId], from [buffer], about the message [text] said at [timeMs] if it's one,
 * [encrypted] if it came so.
 */
fun IrcViewModel.openReport(netId: String, buffer: String?, nick: String, text: String? = null, timeMs: Long? = null, encrypted: Boolean = false) {
    _state.update { it.copy(reportTarget = ReportTarget(netId, buffer, nick, text, timeMs, encrypted)) }
}

fun IrcViewModel.closeReport() {
    _state.update { it.copy(reportTarget = null) }
}

/**
 * Servers that pass a notice to "@#channel" on from anyone in the channel, by the version they
 * give: InspIRCd, Ergo, ircu and those built on it (snircd, Nefarious), and Bahamut. Solanum,
 * charybdis, ratbox, UnrealIRCd and plexus refuse it without voice, and Hybrid drops it unsaid.
 */
private val STATUSMSG_FROM_ANYONE = listOf("inspircd", "ergo", "oragono", "u2.", "snircd", "nefarious", "bahamut")

/**
 * Whether a report can go to the operators of [t]'s channel: it's from a channel, on a server
 * that takes a notice to "@#channel" (STATUSMSG), which reaches its operators only, and the
 * server will pass it on: you have voice or more there, which every such server needs at most,
 * or the server passes it on from anyone.
 */
fun IrcViewModel.canReportToOps(t: ReportTarget): Boolean {
    val buffer = t.buffer ?: return false
    if (!isChannelOnNet(t.netId, buffer)) return false
    val c = runtimes[t.netId]?.client ?: return false
    if (c.statusMsg?.contains('@') != true) return false
    val me = _state.value.connections[t.netId]?.myNick ?: return false
    if (nickModes(t.netId, buffer, me).isNotEmpty()) return true
    val version = c.serverVersion?.lowercase() ?: return false
    return STATUSMSG_FROM_ANYONE.any { it in version }
}

/**
 * Whether the notice to [t]'s operators may quote what was said: not when it came encrypted or
 * the channel is, as the notice isn't and the server could read it.
 */
fun IrcViewModel.reportQuotesToOps(t: ReportTarget): Boolean {
    if (t.encrypted) return false
    val channel = t.buffer ?: return true
    return !ageOn(t.netId, channel) && runCatching { e2eKeyStore.get(t.netId, channel) }.getOrNull() == null
}

/**
 * The report, on one line: who, where, what they said and when, unless not [quote], and [why] if
 * given. The time is in UTC, so the network's staff can find it in their logs wherever they are.
 */
fun IrcViewModel.reportText(t: ReportTarget, why: String, quote: Boolean = true): String {
    fun oneLine(s: String) = stripIrcFormatting(s).replace(Regex("[\\r\\n\\u0000]+"), " ").trim()
    val netName = _state.value.networks.firstOrNull { it.id == t.netId }?.name?.takeIf { it.isNotBlank() } ?: t.netId
    val where = t.buffer?.takeIf { isChannelOnNet(t.netId, it) }?.let { "$it, $netName" } ?: netName
    val sb = StringBuilder(appContext.getString(R.string.report_about, t.nick, where))
    val text = t.text?.takeIf { quote }?.let(::oneLine)?.takeIf { it.isNotEmpty() }
    if (text != null) {
        val shown = if (text.length > REPORT_TEXT_MAX) text.take(REPORT_TEXT_MAX) + "…" else text
        val at = t.timeMs?.let {
            java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC)
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'"))
        }
        sb.append(' ').append(
            if (at != null) appContext.getString(R.string.report_said_at, at, shown)
            else appContext.getString(R.string.report_said, shown)
        )
    }
    oneLine(why).takeIf { it.isNotEmpty() }?.let { sb.append(' ').append(appContext.getString(R.string.report_why, it)) }
    return sb.toString()
}

/** Send the report to the operators of [t]'s channel, as a notice only they see. */
fun IrcViewModel.sendReportToOps(t: ReportTarget, why: String): Boolean {
    val channel = t.buffer ?: return false
    if (!canReportToOps(t)) return false
    val rt = runtimes[t.netId] ?: return false
    // In as many notices as it takes to stay within the server's line length: one line too
    // long is cut off by the server, with nothing to say the operators got only part.
    val parts = splitByUtf8Bytes(reportText(t, why, quote = reportQuotesToOps(t)), outgoingByteBudget(t.netId, "@$channel"))
    launchLogged { for (part in parts) rt.client.sendRaw("NOTICE @$channel :$part") }
    return true
}

/** The most of the reported message a report quotes, so it fits on one IRC line. */
private const val REPORT_TEXT_MAX = 300
