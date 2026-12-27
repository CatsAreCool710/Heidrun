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

import android.os.SystemClock
import kotlinx.coroutines.withContext

/** The most people answered in [AWAY_REPLY_WINDOW_MS], so a flood of private messages doesn't make us flood the server. */
private const val AWAY_REPLY_MAX = 4
private const val AWAY_REPLY_WINDOW_MS = 10_000L

/**
 * You're about to talk in [bufferName]: marks you back first, with Mark me back when I talk on.
 * Away for Do not disturb lasts as long as it does, and a service or a bouncer isn't someone to
 * talk to.
 */
internal suspend fun IrcViewModel.backByTalking(netId: String, bufferName: String, client: IrcClient) {
    if (!_state.value.settings.away.backWhenTalking || isServiceNick(bufferName)) return
    // Auto-away's, as when a reply is sent from its notification: over everywhere, as you're here.
    if (netId in autoAwayNets) onAutoAwayInteraction()
    else if (awayByCommand.remove(netId)) client.handleSlashCommand("back", "*server*")
}

/**
 * [ev], someone's private message as it came in, shown in [key]: with Answer private messages while
 * I'm away on, tells them you're away, once until you're back. As a notice, which nothing answers by
 * itself, so two people away can't go on answering each other. Not to services, bots or a bridge's
 * people, nor in an Off-the-Record conversation, where a notice would go in the clear.
 */
internal fun IrcViewModel.answerWhileAway(netId: String, ev: IrcEvent.ChatMessage, key: String) {
    if (!_state.value.settings.away.reply || !ev.isPrivate || ev.isHistory) return
    val message = awayMessages[netId] ?: return
    val client = runtimes[netId]?.client ?: return
    val bot = ev.fromBot || _state.value.connections[netId]?.botNicks?.contains(ev.from.lowercase()) == true
    // A dot is in a server's name, never in a nick.
    if (bot || ev.relayedBy != null || '.' in ev.from || isServiceNick(ev.from) || client.noticeRefused(ev.from)) return
    val answered = awayAnswered.getOrPut(netId) { mutableSetOf() }
    val who = casefoldText(netId, ev.from)
    if (who in answered) return
    // Past the limit they aren't answered now, but can be at their next message.
    val now = SystemClock.elapsedRealtime()
    while (awayReplyTimes.isNotEmpty() && now - awayReplyTimes.first() >= AWAY_REPLY_WINDOW_MS) awayReplyTimes.removeFirst()
    if (awayReplyTimes.size >= AWAY_REPLY_MAX) return
    awayReplyTimes.addLast(now)
    answered += who
    val noReason = message == appContext.getString(R.string.core_away_default) || message == appContext.getString(R.string.auto_away_default)
    val text = if (noReason) appContext.getString(R.string.away_reply_plain) else appContext.getString(R.string.away_reply, message)
    launchLogged("away reply") {
        // One line, and after anything you've typed.
        withContext(IrcClient.AutomaticSend()) { client.sendTypedNotice(ev.from, outgoingChunks(netId, ev.from, text).first()) }
        append(key, from = null, text = "*** " + appContext.getString(R.string.vm_away_reply_sent, ev.from), isLocal = true, doNotify = false)
    }
}
