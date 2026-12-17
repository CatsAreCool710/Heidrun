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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Lines read in one conversation lately, and how many were counted instead while it was busy. */
internal class SpeechBurst {
    val spokenAt = ArrayDeque<Long>()
    var counted = 0
    /** When the first of the lines now counted came. */
    var countingSince = 0L
    var summary: Job? = null
}

/** Per conversation, for [speechBusy]. */
internal val speechBursts = ConcurrentHashMap<String, SpeechBurst>()

/** More than this many lines read within [BUSY_WINDOW_MS] makes a conversation busy. */
private const val BUSY_LINES = 4
private const val BUSY_WINDOW_MS = 8_000L
/** The count is read once the conversation has been quiet this long. */
private const val SUMMARY_AFTER_MS = 4_000L

/** And no later than this after the first line was counted, however busy it stays. */
private const val SUMMARY_AT_MOST_MS = 20_000L

/**
 * How long to wait before reading the count, [countingForMs] after the first line was counted:
 * until the conversation has been quiet a while, but not for ever in one that never is.
 */
internal fun busySummaryDelayMs(countingForMs: Long): Long =
    minOf(SUMMARY_AFTER_MS, SUMMARY_AT_MOST_MS - countingForMs).coerceAtLeast(0L)

/**
 * True when [bufferKey] is too busy to read every line: the line is counted instead, and once
 * the conversation pauses the count is read, "12 more messages in #linux", rather than lines
 * being dropped without a word. Off with Summarise busy conversations.
 */
internal fun IrcViewModel.speechBusy(bufferKey: String): Boolean {
    if (!_state.value.settings.speechBusySummary) return false
    val now = monotonicMs()
    val b = speechBursts.getOrPut(bufferKey) { SpeechBurst() }
    synchronized(b) {
        while (b.spokenAt.isNotEmpty() && now - b.spokenAt.first() > BUSY_WINDOW_MS) b.spokenAt.removeFirst()
        if (b.spokenAt.size < BUSY_LINES && b.counted == 0) {
            b.spokenAt.addLast(now)
            return false
        }
        if (b.counted++ == 0) b.countingSince = now
        noteSpeech("held for a count", splitKey(bufferKey).second)
        b.summary?.cancel()
        b.summary = viewModelScope.launch {
            delay(busySummaryDelayMs(now - b.countingSince))
            val n = synchronized(b) { b.counted.also { b.counted = 0; b.spokenAt.clear() } }
            // Not once Heidrun has been left, or Do not disturb has come on, since the lines came;
            // a conversation open as a bubble is in view, though Heidrun isn't in front. Left, it's
            // read only as Read aloud when Heidrun isn't open has it, in Heidrun's voice.
            val inView = AppVisibility.isForeground || bufferKey in bubblesShowing
            val away = !inView && readsWhileAway() && !isBufferMuted(bufferKey)
            if (n > 0 && (inView || away) && !dndOn(_state.value.settings.dndUntilMs)) {
                val name = splitKey(bufferKey).second
                speakNow(appContext.resources.getQuantityString(R.plurals.busy_summary, n, n, name), away = away)
            }
        }
        return true
    }
}
