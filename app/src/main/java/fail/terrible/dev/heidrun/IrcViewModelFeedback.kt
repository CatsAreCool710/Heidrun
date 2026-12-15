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

/**
 * How the app tells the user something happened, one way for every feature. While Heidrun is in
 * front, a message is a snackbar: text on screen for everyone, and a polite live region, which
 * every Android screen reader reads, where announcements are deprecated from Android 16 and may
 * be ignored. In the background, a toast. [netId] adds it to that network's server buffer too,
 * as the record of what was sent and why. The kinds:
 * - [PROGRESS], a step on the way such as "checking…";
 * - [RESULT], what an action did;
 * - [ERROR], what went wrong.
 * Only report what isn't plain on screen already: a switch that flipped says so itself.
 */
enum class Feedback { PROGRESS, RESULT, ERROR }

/** Tell the user [text], as [kind] says; see [Feedback]. */
internal fun IrcViewModel.feedback(text: String, kind: Feedback, netId: String? = null) {
    if (text.isBlank()) return
    netId?.let { append(serverKey(it), from = null, text = "*** $text", isLocal = true, doNotify = false) }
    if (AppVisibility.isForeground && feedbackMessages.tryEmit(text)) return
    // Shown here, once: toastText comes back to this function, so it would post it forever.
    android.os.Handler(android.os.Looper.getMainLooper()).post {
        runCatching { fail.terrible.dev.heidrun.ui.kit.showToast(appContext, text) }
    }
}

/**
 * A command was just sent to bouncer pseudo-user [nick] from a screen, not the server buffer:
 * for [ms], what it answers is shown as feedback too, so the answer, such as an error or a list,
 * is seen and heard without going to the server buffer to read it.
 */
internal fun IrcViewModel.speakRepliesFrom(netId: String, nick: String, ms: Long = 8_000L) {
    spokenReplies[netId] = nick.lowercase(java.util.Locale.ROOT) to (System.currentTimeMillis() + ms)
}

/** A line from [from] on [netId]: spoken if a screen is waiting for that bouncer's answer. */
internal fun IrcViewModel.maybeSpeakReply(netId: String, from: String, text: String) {
    val (nick, until) = spokenReplies[netId] ?: return
    if (System.currentTimeMillis() > until) { spokenReplies.remove(netId); return }
    if (sameNick(netId, from, nick)) feedback(stripIrcFormatting(text), Feedback.RESULT)
}
