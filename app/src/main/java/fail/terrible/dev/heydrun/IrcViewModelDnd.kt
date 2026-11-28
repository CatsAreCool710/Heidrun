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

import android.text.format.DateUtils
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Whether Heydrun's Do not disturb is on now. */
internal fun IrcViewModel.dndActive(): Boolean = dndOn(_state.value.settings.dndUntilMs)

/** Whether something from [from] gets through Do not disturb; see [dndLetsThrough]. */
internal fun IrcViewModel.dndThrough(from: String?, isPrivate: Boolean): Boolean {
    val s = _state.value.settings
    return dndLetsThrough(s.dndAllowPrivate, s.dndAllowNicks, from, isPrivate)
}

/** Whether Do not disturb holds back something from [from]: on, and not let through. */
internal fun IrcViewModel.dndHolds(from: String?, isPrivate: Boolean): Boolean =
    dndActive() && !dndThrough(from, isPrivate)

/**
 * Whether Do not disturb keeps [sound] quiet, for [detail] (usually the nick it's about).
 * Connecting and disconnecting always sound: nothing else says the connection has gone.
 */
internal fun IrcViewModel.dndHoldsSound(sound: AppSound, detail: String?): Boolean =
    sound != AppSound.CONNECTED && sound != AppSound.DISCONNECTED &&
        dndHolds(detail, isPrivate = sound == AppSound.PRIVATE)

/** When Do not disturb ends, in words: "14:30", or a date and time when it isn't today. */
internal fun IrcViewModel.dndUntilText(untilMs: Long): String =
    DateUtils.formatDateTime(appContext, untilMs,
        if (DateUtils.isToday(untilMs)) DateUtils.FORMAT_SHOW_TIME
        else DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)

/** What Do not disturb is doing now, in words. */
internal fun IrcViewModel.dndStatusText(): String {
    val until = _state.value.settings.dndUntilMs
    return when {
        !dndOn(until) -> appContext.getString(R.string.dnd_off)
        until == DND_UNTIL_OFF -> appContext.getString(R.string.dnd_on)
        else -> appContext.getString(R.string.dnd_on_until, dndUntilText(until))
    }
}

/**
 * Turns Do not disturb on until [untilMs] ([DND_UNTIL_OFF] for until turned off), or off with
 * null, setting away while it lasts when [away]. Returns what it now is, in words.
 */
internal fun IrcViewModel.setDnd(untilMs: Long?, away: Boolean = _state.value.settings.dndSetAway): String {
    if (untilMs == null) {
        updateSettings { copy(dndUntilMs = 0L, dndAwayNow = false) }
        return appContext.getString(R.string.dnd_off)
    }
    updateSettings { copy(dndUntilMs = untilMs, dndAwayNow = away) }
    return dndStatusText()
}

/**
 * What follows a change to Do not disturb, however it was made (the command, a switch, the
 * timer): away set or cleared, speech stopped, the end timer started. Called by updateSettings.
 */
internal fun IrcViewModel.onDndChanged(before: UiSettings, after: UiSettings) {
    dndEndJob?.cancel()
    dndEndJob = null
    // DND for scripts, as it turns on or off: \$text is on or off.
    val wasOn = dndOn(before.dndUntilMs)
    val isOn = dndOn(after.dndUntilMs)
    if (wasOn != isOn) runCatching {
        scriptEngine.dispatch("DND", fail.terrible.dev.heydrun.script.EventData(
            network = _state.value.activeNetworkId.orEmpty(), buffer = splitKey(_state.value.selectedBuffer).second,
            text = if (isOn) "on" else "off",
        ))
    }
    if (!dndOn(after.dndUntilMs)) {
        returnFromDndAway()
        return
    }
    // Whatever was being said stops too.
    if (!dndOn(before.dndUntilMs)) runCatching { ttsSpeaker.stop() }
    if (after.dndAwayNow) for (netId in runtimes.keys.toList()) maybeApplyDndAway(netId)
    scheduleDndEnd(after.dndUntilMs)
}

/** Turns Do not disturb on until turned off, or off, and says which. For a switch in the app. */
internal fun IrcViewModel.toggleDnd() {
    speakNow(setDnd(if (dndActive()) null else DND_UNTIL_OFF))
}

/** Ends Do not disturb at [untilMs], saying so, unless it's changed meanwhile. */
internal fun IrcViewModel.scheduleDndEnd(untilMs: Long) {
    if (untilMs == DND_UNTIL_OFF) return
    dndEndJob = viewModelScope.launch {
        delay((untilMs - System.currentTimeMillis()).coerceAtLeast(0))
        if (_state.value.settings.dndUntilMs != untilMs) return@launch
        updateSettings { copy(dndUntilMs = 0L, dndAwayNow = false) }
        speakNow(appContext.getString(R.string.dnd_off))
    }
}

/** On start: picks up a Do not disturb that was on when Heydrun closed, or ends one that ran out. */
internal fun IrcViewModel.resumeDnd() {
    val until = _state.value.settings.dndUntilMs
    if (until == 0L) return
    if (!dndOn(until)) {
        updateSettings { copy(dndUntilMs = 0L, dndAwayNow = false) }
        return
    }
    scheduleDndEnd(until)
}

/**
 * Marks [netId] away while a Do not disturb that sets away is on, unless it's away already.
 * Also called when a network registers, so one that connects meanwhile goes away too.
 */
internal fun IrcViewModel.maybeApplyDndAway(netId: String) {
    val s = _state.value.settings
    if (!dndOn(s.dndUntilMs) || !s.dndAwayNow) return
    if (awayMessages.containsKey(netId)) return
    val rt = runtimes[netId] ?: return
    if (!rt.client.registered) return
    dndAwayNets.add(netId)
    val msg = appContext.getString(R.string.dnd_away_message)
    launchLogged { rt.client.handleSlashCommand("away $msg", "*server*") }
}

/** Marks back the networks Do not disturb set away. */
private fun IrcViewModel.returnFromDndAway() {
    for (netId in dndAwayNets.toList()) {
        dndAwayNets.remove(netId)
        val c = runtimes[netId]?.client
        if (c != null && c.registered && c.isConnectedNow()) {
            launchLogged { c.handleSlashCommand("back", "*server*") }
        } else {
            awayMessages.remove(netId)
        }
    }
}

/** Lets [nick] through Do not disturb, or stops, when [allow] is false. */
internal fun IrcViewModel.setDndAllowed(nick: String, allow: Boolean) {
    updateSettings {
        val others = dndAllowNicks.filterNot { it.equals(nick, ignoreCase = true) }
        copy(dndAllowNicks = if (allow) others + nick else others)
    }
}

/** Whether [nick] is let through Do not disturb. */
internal fun IrcViewModel.isDndAllowed(nick: String): Boolean =
    _state.value.settings.dndAllowNicks.any { it.equals(nick, ignoreCase = true) }

/** /dnd [args] in [currentKey]: returns the line to show there. */
internal fun IrcViewModel.dndCommand(args: String): String =
    when (val r = parseDnd(args, System.currentTimeMillis())) {
        // With -a it always turns on (setting away), rather than off when it's already on.
        is DndRequest.Toggle -> setDnd(if (dndActive() && !r.away) null else DND_UNTIL_OFF, away = r.away || _state.value.settings.dndSetAway)
        is DndRequest.On -> setDnd(r.untilMs, away = r.away || _state.value.settings.dndSetAway)
        DndRequest.Off -> setDnd(null)
        is DndRequest.Allow -> { setDndAllowed(r.nick, true); appContext.getString(R.string.dnd_allowed, r.nick) }
        is DndRequest.Deny -> { setDndAllowed(r.nick, false); appContext.getString(R.string.dnd_denied, r.nick) }
        DndRequest.ListAllowed -> _state.value.settings.dndAllowNicks.let {
            if (it.isEmpty()) appContext.getString(R.string.dnd_list_empty)
            else appContext.getString(R.string.dnd_list, it.joinToString(", "))
        }
        DndRequest.Bad -> appContext.getString(R.string.dnd_usage)
    }
