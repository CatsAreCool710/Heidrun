/*
* HexDroidIRC - An IRC Client for Android
* Copyright (C) 2026 boxlabs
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

package com.boxlabs.hexdroid

/**
 * How the app tells the user something happened, one way for every feature:
 * - [PROGRESS], a step on the way such as "checking…": spoken, not toasted, as toasts queue and
 *   the result's would then come seconds late;
 * - [RESULT], what an action did: a toast, which screen readers read as it shows;
 * - [ERROR], what went wrong: a toast too, and kept in the network's server buffer when there is
 *   one, so it can be read again.
 * Progress and results also go to the server buffer when [netId] is given, as the record of what
 * was sent and why.
 */
enum class Feedback { PROGRESS, RESULT, ERROR }

/** Tell the user [text], as [kind] says; see [Feedback]. */
internal fun IrcViewModel.feedback(text: String, kind: Feedback, netId: String? = null) {
    if (text.isBlank()) return
    netId?.let { append(bufKey(it, "*server*"), from = null, text = "*** $text", isLocal = true, doNotify = false) }
    when (kind) {
        Feedback.PROGRESS -> speakNow(text)
        Feedback.RESULT, Feedback.ERROR -> toastText(text)
    }
}

/**
 * A command was just sent to bouncer pseudo-user [nick] from a screen, not the server buffer:
 * for [ms], what it answers is spoken too, so the answer, such as an error or a list, is heard
 * without going to the server buffer to read it.
 */
internal fun IrcViewModel.speakRepliesFrom(netId: String, nick: String, ms: Long = 8_000L) {
    spokenReplies[netId] = nick.lowercase(java.util.Locale.ROOT) to (System.currentTimeMillis() + ms)
}

/** A line from [from] on [netId]: spoken if a screen is waiting for that bouncer's answer. */
internal fun IrcViewModel.maybeSpeakReply(netId: String, from: String, text: String) {
    val (nick, until) = spokenReplies[netId] ?: return
    if (System.currentTimeMillis() > until) { spokenReplies.remove(netId); return }
    if (from.equals(nick, ignoreCase = true)) speakNow(stripIrcFormatting(text))
}
