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

import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heydrun.data.IgnoreRules
import fail.terrible.dev.heydrun.data.IgnoreType
import fail.terrible.dev.heydrun.data.NetworkProfile
import kotlinx.coroutines.launch

/**
 * Ignoring people: their messages, or only their notifications, kept per network.
 */

fun IrcViewModel.ignoreNick(netId: String, nick: String) {
    val base = canonicalIgnoreNick(nick) ?: return
    val st = _state.value
    val net = st.networks.firstOrNull { it.id == netId } ?: return
    val nextList = (net.ignoredNicks + base)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinctBy { it.lowercase() }
    val updated = net.copy(ignoredNicks = nextList)
    updateNetworkInState(updated)
    syncSilence(netId)
    viewModelScope.launch { repo.upsertNetwork(updated) }
    val sel = _state.value.selectedBuffer
    val (selNet, _) = splitKey(sel)
    val dest = if (sel.isNotBlank() && selNet == netId) sel else bufKey(netId, "*server*")
    append(dest, from = null, text = "*** " + appContext.getString(R.string.vm_ignoring, base), isLocal = true, doNotify = false)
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
    updateNetworkInState(updated)
    syncSilence(netId)
    viewModelScope.launch { repo.upsertNetwork(updated) }
    val sel = _state.value.selectedBuffer
    val dest = if (sel.isNotBlank() && splitKey(sel).first == netId) sel else bufKey(netId, "*server*")
    append(dest, from = null, text = "*** " + appContext.getString(R.string.vm_ignoring_invites, base), isLocal = true, doNotify = false)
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
    updateNetworkInState(updated)
    syncSilence(netId)
    viewModelScope.launch { repo.upsertNetwork(updated) }
}

fun IrcViewModel.unignoreNick(netId: String, nick: String) {
    val base = canonicalIgnoreNick(nick) ?: return
    val st = _state.value
    val net = st.networks.firstOrNull { it.id == netId } ?: return
    val nextList = net.ignoredNicks.filterNot { it.equals(base, ignoreCase = true) }
    val updated = net.copy(ignoredNicks = nextList, ignoreLevels = net.ignoreLevels - IgnoreRules.key(base))
    updateNetworkInState(updated)
    syncSilence(netId)
    viewModelScope.launch { repo.upsertNetwork(updated) }
    val sel = _state.value.selectedBuffer
    val (selNet, _) = splitKey(sel)
    val dest = if (sel.isNotBlank() && selNet == netId) sel else bufKey(netId, "*server*")
    append(dest, from = null, text = "*** " + appContext.getString(R.string.vm_unignored, base), isLocal = true, doNotify = false)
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
    updateNetworkInState(updated)
    viewModelScope.launch { repo.upsertNetwork(updated) }
    val sel = _state.value.selectedBuffer
    val (selNet, _) = splitKey(sel)
    val dest = if (sel.isNotBlank() && selNet == netId) sel else bufKey(netId, "*server*")
    append(dest, from = null, text = "*** " + appContext.getString(R.string.vm_notif_muted, base), isLocal = true, doNotify = false)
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
    updateNetworkInState(updated)
    viewModelScope.launch { repo.upsertNetwork(updated) }
    val sel = _state.value.selectedBuffer
    val (selNet, _) = splitKey(sel)
    val dest = if (sel.isNotBlank() && selNet == netId) sel else bufKey(netId, "*server*")
    append(dest, from = null, text = "*** " + appContext.getString(R.string.vm_notif_unmuted, base), isLocal = true, doNotify = false)
}

fun IrcViewModel.openIgnoreList() { goTo(AppScreen.IGNORE) }
