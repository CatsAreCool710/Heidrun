/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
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

import android.os.SystemClock
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How often what's playing is looked at, while any buffer announces it. */
private const val NP_CHECK_MS = 10_000L

/**
 * Says what's playing in the buffers set to, as AMIP does in mIRC: through the /np template,
 * when a track has played for [UiSettings.npAnnounceAfterSec], so one skipped past isn't, never
 * the same track twice running nor while paused, and in each buffer at most once every
 * [UiSettings.npAnnounceEveryMin] minutes, so a channel isn't flooded. Only connected buffers,
 * and only with access to what's playing, which /np needs too.
 */
internal fun IrcViewModel.startNowPlayingAnnouncer() = viewModelScope.launch(Dispatchers.Default) {
    var candidate: String? = null
    var since = 0L
    var lastKey: String? = null
    val lastAt = HashMap<String, Long>()
    while (isActive) {
        delay(NP_CHECK_MS)
        val st = _state.value
        val targets = st.buffers.keys.filter { key ->
            channelPrefsFor(key).announceNowPlaying && runtimes[splitKey(key).first]?.client?.registered == true
        }
        if (targets.isEmpty() || !NowPlayingReader.hasAccess(appContext)) {
            candidate = null
            continue
        }
        val np = runCatching { NowPlayingReader.current(appContext) }.getOrNull()
        if (np == null || !np.playing) {
            candidate = null
            continue
        }
        val now = SystemClock.elapsedRealtime()
        if (np.key != candidate) {
            candidate = np.key
            since = now
        }
        if (now - since < st.settings.npAnnounceAfterSec * 1000L || np.key == lastKey) continue
        lastKey = np.key
        val format = st.settings.nowPlayingFormat
        val line = NowPlayingReader.line(format, np)
        if (line.isBlank()) continue
        val command = if (NowPlayingReader.isCommand(format)) line else "/say $line"
        val every = st.settings.npAnnounceEveryMin.coerceAtLeast(0) * 60_000L
        for (key in targets) {
            if (now - (lastAt[key] ?: Long.MIN_VALUE / 2) < every) continue
            lastAt[key] = now
            withContext(Dispatchers.Main) {
                runCatching { runInput(command, 1, key, fromUser = false, pasteConfirmed = true) }
            }
        }
    }
}
