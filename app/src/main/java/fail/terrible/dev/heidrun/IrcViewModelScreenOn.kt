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

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

// Keep the screen on: while Heidrun reads aloud, or all the time it's on screen. The screen
// reader doesn't say when it has finished a line, so how long reading goes on is reckoned from
// each line's length; lines that come while others are still being read wait their turn.

/** About how many characters a screen reader says a second at its usual speed; kept low, so the screen stays on rather than going off mid-line. */
private const val CHARS_PER_SECOND = 12.0

/** How long the screen stays on after the last line should have been read, to act on it. */
private const val AFTER_READING_MS = 10_000L

/** How long reading [text] takes, about: a moment to start, then its characters at the voice's speed. */
internal fun readingTimeMs(text: String, rate: Float = 1f): Long =
    1_500L + (text.length * 1_000.0 / (CHARS_PER_SECOND * rate.coerceAtLeast(0.5f))).toLong()

/** Notes [text] as handed to the screen reader or Heidrun's voice, after any still being read. */
internal fun IrcViewModel.noteReading(text: String, s: UiSettings) {
    if (s.keepScreenOn != KeepScreenOn.WHILE_READING) return
    val rate = if (s.speechEngine == SpeechEngine.TEXT_TO_SPEECH) s.speech.rate else 1f
    val now = System.currentTimeMillis()
    readingUntilMs.value = maxOf(readingUntilMs.value, now) + readingTimeMs(text, rate)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun IrcViewModel.keepScreenOnFlow(): StateFlow<Boolean> =
    _state.map { it.settings.keepScreenOn }.distinctUntilChanged()
        .combine(readingUntilMs) { mode, until -> mode to until }
        .transformLatest { (mode, until) ->
            when (mode) {
                KeepScreenOn.OFF -> emit(false)
                KeepScreenOn.WHILE_OPEN -> emit(true)
                KeepScreenOn.WHILE_READING -> {
                    val left = until + AFTER_READING_MS - System.currentTimeMillis()
                    if (until > 0 && left > 0) {
                        emit(true)
                        delay(left)
                    }
                    emit(false)
                }
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
