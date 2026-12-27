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
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * You're about to talk in [bufferName]: marks you back first, with Mark me back when I talk on.
 * Away for Do not disturb lasts as long as it does, and a service or a bouncer isn't someone to
 * talk to.
 */
internal suspend fun IrcViewModel.backByTalking(netId: String, bufferName: String, client: IrcClient) {
    if (!_state.value.settings.away.backWhenTalking || isServiceNick(bufferName)) return
    // Auto-away's, as when a reply is sent from its notification: over everywhere, as you're here.
    if (netId in autoAwayNets) onAutoAwayInteraction()
    else if (netId in awayByCommand) comeBack(netId, client)
}

/**
 * /away, as [cmdLine], or /back, from [bufferName]. Going away tells the channels whose settings say
 * so, but not one told within the last Minutes before a channel is told again; a changed message, or
 * a script's /away, tells none.
 */
internal suspend fun IrcViewModel.awayCommand(netId: String, bufferName: String, client: IrcClient, cmdLine: String) {
    if (cmdLine.substringBefore(' ').equals("back", ignoreCase = true)) return comeBack(netId, client)
    val wentAway = awayByCommand.add(netId)
    client.handleSlashCommand(cmdLine, bufferName)
    if (!wentAway || currentCoroutineContext()[IrcClient.AutomaticSend] != null) return
    val now = SystemClock.elapsedRealtime()
    val gapMs = _state.value.settings.away.toldGapMinutes * 60_000L
    val told = client.joinedChannelCases.values.filter { c ->
        val key = resolveBufferKey(netId, c)
        channelPrefsFor(key).tellAway && awayToldAt[key]?.let { now - it < gapMs } != true
    }
    if (told.isEmpty()) return
    for (c in told) awayToldAt[resolveBufferKey(netId, c)] = now
    awayToldIn[netId] = told
    val reason = cmdLine.substringAfter(' ', "").trim()
    tellChannels(netId, told, if (reason.isEmpty()) appContext.getString(R.string.away_told_gone) else appContext.getString(R.string.away_told_gone_why, reason))
}

/** Marks you back, telling the channels that were told you went, those you're still in and still tell. */
private suspend fun IrcViewModel.comeBack(netId: String, client: IrcClient) {
    awayByCommand.remove(netId)
    // Under a minute isn't worth saying.
    val seconds = ownAwaySince[netId]?.let { (SystemClock.elapsedRealtime() - it) / 1000 }?.takeIf { it >= 60 }
    client.handleSlashCommand("back", "*server*")
    val told = awayToldIn.remove(netId)?.filter { client.joinedChannelCases.containsValue(it) && channelPrefsFor(resolveBufferKey(netId, it)).tellAway }.orEmpty()
    tellChannels(netId, told, if (seconds == null) appContext.getString(R.string.away_told_back)
        else appContext.getString(R.string.away_told_back_after, spokenWhile(seconds)))
}

/** Says [what] as an action in each of [channels], after anything you type meanwhile. */
private fun IrcViewModel.tellChannels(netId: String, channels: List<String>, what: String) {
    if (channels.isEmpty()) return
    viewModelScope.launch(IrcClient.AutomaticSend()) {
        for (c in channels) runInput("/me $what", 0, resolveBufferKey(netId, c), fromUser = false, pasteConfirmed = true)
    }
}

/**
 * [ev], someone's private message as it came in, shown in [key]: with Answer private messages while
 * I'm away on, tells them you're away, once until you're back or as often as its settings say.
 * As a notice, which nothing answers by itself, so two people away can't go on answering each other.
 * Not to services, bots or a bridge's people, nor in an Off-the-Record conversation, where a notice
 * would go in the clear.
 */
internal fun IrcViewModel.answerWhileAway(netId: String, ev: IrcEvent.ChatMessage, key: String) {
    val s = _state.value.settings.away
    if (!s.reply || !ev.isPrivate || ev.isHistory) return
    val message = awayMessages[netId] ?: return
    val client = runtimes[netId]?.client ?: return
    val bot = ev.fromBot || _state.value.connections[netId]?.botNicks?.contains(ev.from.lowercase()) == true
    // A dot is in a server's name, never in a nick.
    if (bot || ev.relayedBy != null || '.' in ev.from || isServiceNick(ev.from) || client.noticeRefused(ev.from)) return
    // One a bouncer kept and sent as if it were new.
    if (ev.timeMs != null && client.serverNowMs(System.currentTimeMillis()) - ev.timeMs > s.replyAgeMinutes * 60_000L) return
    val answered = awayAnswered.getOrPut(netId) { mutableMapOf() }
    val who = casefoldText(netId, ev.from)
    val now = SystemClock.elapsedRealtime()
    if (answered[who]?.let { s.replyAgainMinutes == 0 || now - it < s.replyAgainMinutes * 60_000L } == true) return
    // Past the limit they aren't answered now, but can be at their next message.
    while (awayReplyTimes.isNotEmpty() && now - awayReplyTimes.first() >= s.replySeconds * 1000L) awayReplyTimes.removeFirst()
    if (awayReplyTimes.size >= s.replyMax) return
    awayReplyTimes.addLast(now)
    answered[who] = now
    val noReason = message == appContext.getString(R.string.core_away_default) || message == appContext.getString(R.string.auto_away_default)
    val text = if (noReason) appContext.getString(R.string.away_reply_plain) else appContext.getString(R.string.away_reply, message)
    launchLogged("away reply") {
        // One line, and after anything you've typed.
        withContext(IrcClient.AutomaticSend()) { client.sendTypedNotice(ev.from, outgoingChunks(netId, ev.from, text).first()) }
        append(key, from = null, text = "*** " + appContext.getString(R.string.vm_away_reply_sent, ev.from), isLocal = true, doNotify = false)
    }
}
