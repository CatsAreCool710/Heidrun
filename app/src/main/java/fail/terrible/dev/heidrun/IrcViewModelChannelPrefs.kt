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

import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heidrun.data.ChannelPrefs
import fail.terrible.dev.heidrun.data.ChannelPrefsCodec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A conversation's own settings, kept by buffer: mutes, speech, pins and their order.
 */

/** The settings stored for [bufferKey], or the defaults. */
/**
 * What [bufferKey] reads aloud: its own choice, else its network's, else null for the app setting.
 */
internal fun IrcViewModel.speechChoiceFor(bufferKey: String): fail.terrible.dev.heidrun.data.ChannelSpeech? =
    channelPrefsFor(bufferKey).speech
        ?: splitKey(bufferKey).first.let { netId -> _state.value.networks.firstOrNull { it.id == netId }?.speech }

fun IrcViewModel.channelPrefsFor(bufferKey: String): ChannelPrefs =
    _state.value.channelPrefs[ChannelPrefsCodec.keyFor(bufferKey)] ?: ChannelPrefs()

/**
 * Saves [prefs] for [bufferKey]. Default values clear what was stored. A change of mute or
 * pin is passed on to a soju bouncer that shares them.
 */
fun IrcViewModel.setChannelPrefs(bufferKey: String, prefs: ChannelPrefs) {
    val before = channelPrefsFor(bufferKey)
    // A pin goes after the network's others whichever way it was made (dialog, /chanset,
    // /pin), keeps its place while pinned, and has none once unpinned.
    val order = when {
        !prefs.pinned -> 0
        before.pinned -> before.pinOrder
        else -> nextPinOrder(bufferKey)
    }
    storeChannelPrefs(bufferKey, prefs.copy(syncedMute = before.syncedMute, syncedPin = before.syncedPin, pinOrder = order), asked = true)
    if (prefs.muted != before.muted) shareSojuFlag(bufferKey, SojuFlag.MUTED, prefs.muted)
    if (prefs.pinned != before.pinned) shareSojuFlag(bufferKey, SojuFlag.PINNED, prefs.pinned)
    // Set to announce what's playing: the track playing now is announced too, once it's played a while.
    if (prefs.announceNowPlaying && !before.announceNowPlaying) NowPlayingChanges.poke()
}

/**
 * Pin [bufferKey] to the top of its network's conversations, or unpin it, and say so.
 * The server buffer is always first and isn't pinned.
 */
fun IrcViewModel.setBufferPinned(bufferKey: String, pinned: Boolean) {
    val (_, name) = splitKey(bufferKey)
    if (name.isBlank() || name == "*server*") return
    val p = channelPrefsFor(bufferKey)
    if (p.pinned != pinned) setChannelPrefs(bufferKey, p.copy(pinned = pinned))
    toastText(appContext.getString(if (pinned) R.string.vm_pinned else R.string.vm_unpinned, name))
}

/** The settings keys of [bufferKey]'s network's pinned buffers, in their order. */
internal fun IrcViewModel.pinnedInNetwork(bufferKey: String): List<String> = _state.value.openPins(splitKey(bufferKey).first)

/** The order for a new pin in [bufferKey]'s network: after the others. */
internal fun IrcViewModel.nextPinOrder(bufferKey: String): Int {
    val prefix = ChannelPrefsCodec.keyFor(splitKey(bufferKey).first + "::")
    return (_state.value.channelPrefs.filter { (k, p) -> p.pinned && k.startsWith(prefix) }.values.maxOfOrNull { it.pinOrder } ?: 0) + 1
}

/** Move pinned [bufferKey] one place up or down among its network's pins, and say where it is. */
fun IrcViewModel.moveBufferPin(bufferKey: String, up: Boolean) {
    val pins = pinnedInNetwork(bufferKey).toMutableList()
    val i = pins.indexOf(ChannelPrefsCodec.keyFor(bufferKey))
    val j = if (up) i - 1 else i + 1
    if (i < 0 || j !in pins.indices) return
    pins[i] = pins[j].also { pins[j] = pins[i] }
    // Renumbered from 1, so the order stays plain however often pins move.
    pins.forEachIndexed { n, k ->
        val p = _state.value.channelPrefs[k] ?: return@forEachIndexed
        if (p.pinOrder != n + 1) storeChannelPrefs(k, p.copy(pinOrder = n + 1))
    }
    toastText(appContext.getString(R.string.vm_pin_moved, splitKey(bufferKey).second, j + 1, pins.size))
}

/**
 * The conversations' saved settings, [saved], as read in. While changes made here are still being
 * saved they're kept, even over the first read, which can come late; once they're saved, what's
 * saved is read in whole (see [storeChannelPrefs]).
 */
internal fun IrcViewModel.channelPrefsRead(saved: Map<String, ChannelPrefs>) {
    val first = !channelPrefsLoaded
    if (channelPrefsWritesPending.get() == 0) _state.update { it.copy(channelPrefs = saved) }
    channelPrefsLoaded = true
    syncPushNotifyPolicy()
    // Buffers made before these were read get their scrollback now, kept or logged as they say.
    if (first) _state.value.buffers.keys.forEach { ensureBuffer(it) }
}

/** [setChannelPrefs] without telling the bouncer. [asked]: by the person, who's told if it couldn't be saved. */
internal fun IrcViewModel.storeChannelPrefs(bufferKey: String, prefs: ChannelPrefs, asked: Boolean = false) {
    val key = ChannelPrefsCodec.keyFor(bufferKey)
    fun List<String>.cleaned() = map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val cleaned = prefs.copy(highlightWords = prefs.highlightWords.cleaned(), lineFilters = prefs.lineFilters.cleaned())
    _state.update { st ->
        st.copy(channelPrefs = if (cleaned.isDefault) st.channelPrefs - key else st.channelPrefs + (key to cleaned))
    }
    // In the state at once and saved after; until every such change is saved, what's read back
    // is left out, as it can be from before a later change. Then what's saved is read in.
    channelPrefsWritesPending.incrementAndGet()
    viewModelScope.launch {
        try {
            runCatching { repo.setChannelPrefs(bufferKey, cleaned) }
                .onFailure {
                    android.util.Log.w("IrcViewModel", "Couldn't save a conversation's settings", it)
                    if (asked && it is java.io.IOException) notSaved()
                }
        } finally {
            if (channelPrefsWritesPending.decrementAndGet() == 0) {
                val saved = runCatching { repo.channelPrefsFlow.first() }.getOrNull()
                if (saved != null && channelPrefsWritesPending.get() == 0) _state.update { it.copy(channelPrefs = saved) }
            }
        }
    }
}
