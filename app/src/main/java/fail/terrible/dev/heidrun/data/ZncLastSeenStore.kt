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

package fail.terrible.dev.heidrun.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * When each buffer on a ZNC network last had a line, in epoch seconds, so playback asks only
 * for what came in since. ZNC's playback module doesn't tell clients this; it's taken from the
 * server-time of the lines themselves. Saved a few seconds after a change, not on every line.
 * Also how far each buffer had caught up, which chat history catches up from too.
 */
class ZncLastSeenStore(context: Context, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("heidrun_znc_last_seen", Context.MODE_PRIVATE)
    private val seen = HashMap<String, Double>()
    private var loaded = false
    private var saveJob: Job? = null

    private fun key(netId: String, buffer: String) = netId + "\n" + buffer.lowercase(Locale.ROOT)

    private fun load() {
        if (loaded) return
        loaded = true
        for ((k, v) in prefs.all) (v as? String)?.toDoubleOrNull()?.let { seen[k] = it }
    }

    /** Records a line in [buffer] at [timeMs], if it's newer than the last one seen. */
    @Synchronized
    fun note(netId: String, buffer: String, timeMs: Long) = bump(key(netId, buffer), timeMs)

    /** Kept apart from the buffers' own, so [forNetwork] doesn't list them. */
    private fun caughtUpKey(netId: String, buffer: String) = "live\n" + key(netId, buffer)

    /**
     * Records that everything [netId]'s server sent for [buffer] up to [timeMs], by server-time,
     * has arrived: a line sent live once the buffer had caught up, of any kind, shown or not.
     */
    @Synchronized
    fun noteCaughtUp(netId: String, buffer: String, timeMs: Long) = bump(caughtUpKey(netId, buffer), timeMs)

    private val secondPrefs = context.getSharedPreferences("heidrun_last_live_second", Context.MODE_PRIVATE)
    private val lastSecond = HashMap<String, Pair<Long, Set<String>>>()
    private var secondsLoaded = false
    private var secondSaveJob: Job? = null

    /** The newest second [netId]'s server sent lines live in, and a key for each; see [noteLiveSecond]. */
    @Synchronized
    fun lastLiveSecond(netId: String): Pair<Long, Set<String>> {
        loadSeconds()
        return lastSecond[netId] ?: (0L to emptySet())
    }

    /** Records that [netId]'s server sent the lines [keys] live in second [sec]. */
    @Synchronized
    fun noteLiveSecond(netId: String, sec: Long, keys: Set<String>) {
        loadSeconds()
        if (sec < (lastSecond[netId]?.first ?: 0L)) return
        lastSecond[netId] = sec to keys
        if (secondSaveJob?.isActive == true) return
        secondSaveJob = scope.launch(Dispatchers.IO) {
            delay(5_000L)
            val snapshot = synchronized(this@ZncLastSeenStore) { HashMap(lastSecond) }
            secondPrefs.edit().apply {
                for ((net, v) in snapshot) putString(net, (listOf(v.first.toString()) + v.second).joinToString("\n"))
            }.apply()
        }
    }

    private fun loadSeconds() {
        if (secondsLoaded) return
        secondsLoaded = true
        for ((net, v) in secondPrefs.all) {
            val lines = (v as? String)?.split('\n') ?: continue
            val sec = lines.firstOrNull()?.toLongOrNull() ?: continue
            lastSecond[net] = sec to lines.drop(1).toSet()
        }
    }

    /** How far each of [netId]'s buffers had caught up, in epoch seconds, keyed by lower-cased name. */
    @Synchronized
    fun caughtUpForNetwork(netId: String): Map<String, Double> {
        load()
        val prefix = "live\n$netId\n"
        return seen.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
    }

    private fun bump(k: String, timeMs: Long) {
        load()
        val secs = timeMs / 1000.0
        if ((seen[k] ?: 0.0) >= secs) return
        seen[k] = secs
        if (saveJob?.isActive == true) return
        saveJob = scope.launch(Dispatchers.IO) {
            delay(5_000L)
            save()
        }
    }

    /** Last-seen times for one network, keyed by lower-cased buffer name. */
    @Synchronized
    fun forNetwork(netId: String): Map<String, Double> {
        load()
        val prefix = netId + "\n"
        return seen.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
    }

    private fun save() {
        val snapshot = synchronized(this) { HashMap(seen) }
        prefs.edit().apply {
            for ((k, v) in snapshot) putString(k, v.toString())
        }.apply()
    }
}
