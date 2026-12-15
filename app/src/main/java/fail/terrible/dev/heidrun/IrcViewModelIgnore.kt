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

import fail.terrible.dev.heidrun.data.IgnoreRules
import fail.terrible.dev.heidrun.data.IgnoreType
import fail.terrible.dev.heidrun.data.NetworkProfile

/**
 * Ignoring people: their messages, or only their notifications, kept per network.
 */

/**
 * Says [text], what a change to a list on [netId] did: as a line in the conversation open on that
 * network, or its server buffer, as the record; and, on any screen but chat, such as the ignore
 * list or Trusted senders, as feedback there too, where the person is.
 */
internal fun IrcViewModel.sayListChange(netId: String, text: String) {
    val st = _state.value
    val sel = st.selectedBuffer
    val dest = if (sel.isNotBlank() && splitKey(sel).first == netId) sel else serverKey(netId)
    append(dest, from = null, text = "*** $text", isLocal = true, doNotify = false)
    if (st.screen != AppScreen.CHAT) feedback(text, Feedback.RESULT)
}

fun IrcViewModel.ignoreNick(netId: String, nick: String) {
    val base = canonicalIgnoreNick(nick) ?: return
    val st = _state.value
    val net = st.networks.firstOrNull { it.id == netId } ?: return
    val nextList = (net.ignoredNicks + base)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinctBy { it.lowercase() }
    val updated = net.copy(ignoredNicks = nextList)
    saveNetworkNow(updated)
    syncSilence(netId)
    sayListChange(netId, appContext.getString(R.string.vm_ignoring, base))
}

/**
 * Ignores [nick]'s invites on [netId], and nothing else of theirs: an entry of its own, or invites
 * added to the one they have. Undone in the ignore list, as any entry.
 */
fun IrcViewModel.ignoreInvitesFrom(netId: String, nick: String) {
    val base = canonicalIgnoreNick(nick) ?: return
    val net = _state.value.networks.firstOrNull { it.id == netId } ?: return
    val key = IgnoreRules.key(base)
    val existing = net.ignoredNicks.firstOrNull { IgnoreRules.key(it) == key }
    val types = if (existing != null) IgnoreRules.typesFor(net.ignoreLevels, existing) + IgnoreType.INVITES else setOf(IgnoreType.INVITES)
    val updated = net.copy(
        ignoredNicks = if (existing != null) net.ignoredNicks else net.ignoredNicks + base,
        ignoreLevels = if (types == IgnoreRules.DEFAULT_TYPES) net.ignoreLevels - key else net.ignoreLevels + (key to types),
    )
    if (updated == net) return
    saveNetworkNow(updated)
    syncSilence(netId)
    sayListChange(netId, appContext.getString(R.string.vm_ignoring_invites, base))
}

/** Sets what the ignore entry [mask] drops on [netId]. The default set is stored as no entry. */
fun IrcViewModel.setIgnoreTypes(netId: String, mask: String, types: Set<IgnoreType>) {
    val st = _state.value
    val net = st.networks.firstOrNull { it.id == netId } ?: return
    val key = IgnoreRules.key(mask)
    if (net.ignoredNicks.none { IgnoreRules.key(it) == key }) return
    val levels = if (types == IgnoreRules.DEFAULT_TYPES) net.ignoreLevels - key else net.ignoreLevels + (key to types)
    if (levels == net.ignoreLevels) return
    val updated = net.copy(ignoreLevels = levels)
    saveNetworkNow(updated)
    syncSilence(netId)
}

fun IrcViewModel.unignoreNick(netId: String, nick: String) {
    val base = canonicalIgnoreNick(nick) ?: return
    val st = _state.value
    val net = st.networks.firstOrNull { it.id == netId } ?: return
    val nextList = net.ignoredNicks.filterNot { it.equals(base, ignoreCase = true) }
    val updated = net.copy(ignoredNicks = nextList, ignoreLevels = net.ignoreLevels - IgnoreRules.key(base))
    saveNetworkNow(updated)
    syncSilence(netId)
    sayListChange(netId, appContext.getString(R.string.vm_unignored, base))
}

/**
 * Mute highlight/PM notifications from [nick] on [netId] without ignoring the user:
 * their messages still land in the buffer (see [isNotifyIgnoredSender]), only the alert
 * is suppressed. Stores the bare nick in NetworkProfile.highlightIgnoreMasks, which the
 * notify gate matches case-insensitively as a plain nick.
 */
fun IrcViewModel.ignoreNotifications(netId: String, nick: String) {
    val base = canonicalIgnoreNick(nick) ?: return
    val st = _state.value
    val net = st.networks.firstOrNull { it.id == netId } ?: return
    val nextList = (net.highlightIgnoreMasks + base)
    .map { it.trim() }
    .filter { it.isNotBlank() }
    .distinctBy { it.lowercase() }
    val updated = net.copy(highlightIgnoreMasks = nextList)
    saveNetworkNow(updated)
    sayListChange(netId, appContext.getString(R.string.vm_notif_muted, base))
}

/**
 * Reverse [ignoreNotifications]. Removes only the exact bare-nick entry, leaving any
 * glob/regex masks the user added by hand in highlightIgnoreMasks intact.
 */
fun IrcViewModel.unignoreNotifications(netId: String, nick: String) {
    val base = canonicalIgnoreNick(nick) ?: return
    val st = _state.value
    val net = st.networks.firstOrNull { it.id == netId } ?: return
    val nextList = net.highlightIgnoreMasks.filterNot { it.trim().equals(base, ignoreCase = true) }
    val updated = net.copy(highlightIgnoreMasks = nextList)
    saveNetworkNow(updated)
    sayListChange(netId, appContext.getString(R.string.vm_notif_unmuted, base))
}

fun IrcViewModel.openIgnoreList() { goTo(AppScreen.IGNORE) }
