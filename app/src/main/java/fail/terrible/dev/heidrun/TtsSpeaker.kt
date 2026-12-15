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

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.concurrent.atomic.AtomicInteger

/**
 * Reads lines aloud with Android's text-to-speech engine, in order, at the accessibility
 * volume, for those who choose it over screen reader announcements. The engine starts on first
 * use; lines that come before it's ready wait for it.
 *
 * It never goes quiet for good: if the engine fails to start, [speak] says so by returning
 * false, so the caller can use the screen reader instead, and the engine is tried again a
 * minute later. A busy channel can't build an endless backlog: past [MAX_BACKLOG] lines
 * waiting, the old ones are dropped, as they are when the conversation changes or the app
 * goes to the background ([stop]). Once Heidrun is left, the engine is let go after a minute
 * without speech ([releaseWhenIdle]), and starts again when next needed.
 */
internal class TtsSpeaker(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var failedAtMs = 0L
    private var lastKey: String? = null
    private val waiting = ArrayList<String>()
    private val ids = AtomicInteger()
    /** Speed and pitch for the next line, 1 being the engine's normal; see UiSettings.speechRate. */
    @Volatile var rate: Float = 1f
    @Volatile var pitch: Float = 1f
    /** Lines handed to the engine and not yet finished. */
    private val pending = AtomicInteger()
    /** When a line was last given to speak, on the clock that counts sleep. */
    @Volatile private var lastUsedMs = 0L
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val release = object : Runnable {
        override fun run() {
            synchronized(this@TtsSpeaker) {
                // Back in Heidrun: kept, until it's left again.
                if (tts == null || AppVisibility.isForeground) return
                val idleMs = android.os.SystemClock.elapsedRealtime() - lastUsedMs
                if (queued == 0 && idleMs >= RELEASE_AFTER_MS) shutdown()
                else handler.postDelayed(this, RELEASE_AFTER_MS)
            }
        }
    }
    /** Starts an engine; a test's may fail as it starts. */
    internal var newEngine: (Context, TextToSpeech.OnInitListener) -> TextToSpeech = { c, l -> TextToSpeech(c, l) }

    /**
     * Speaks [text], from the conversation [key]. [interrupt], for what you asked to hear, says
     * it at once, in place of what's being read and waiting. Returns false when the engine can't
     * be used right now, so the caller can fall back to the screen reader.
     */
    @Synchronized
    fun speak(text: String, key: String? = null, interrupt: Boolean = false): Boolean {
        if (text.isBlank()) return true
        if (failedAtMs != 0L && monotonicMs() - failedAtMs < RETRY_AFTER_MS) return false
        lastUsedMs = android.os.SystemClock.elapsedRealtime()
        // A new conversation starts afresh rather than after the old one's backlog.
        val flush = key != null && lastKey != null && key != lastKey
        lastKey = key ?: lastKey
        if (ready) {
            val full = pending.get() >= MAX_BACKLOG
            val cut = if (flush || full) pending.get() else 0
            if (say(skippedFirst(cut, text), flush || full || interrupt)) return true
            // The engine refused the line (its service died or restarted): drop it so the next
            // line starts a new one, and let the caller use the screen reader for this one.
            runCatching { tts?.shutdown() }
            tts = null
            ready = false
            return false
        }
        var cut = 0
        if (flush) { cut += waiting.size; waiting.clear() }
        else if (interrupt) { dropped += waiting.size; waiting.clear() }
        if (waiting.size >= MAX_BACKLOG) { waiting.removeAt(0); cut++ }
        dropped += cut
        waiting.add(skippedFirst(cut, text))
        if (tts == null) {
            failedAtMs = 0L
            val engine = newEngine(context.applicationContext) { status -> onInit(status) }
            // With no engine to bind, Android fails it before returning it, so onInit has
            // already said so: this one is dead, and the screen reader says the line.
            if (failedAtMs != 0L) {
                runCatching { engine.shutdown() }
                return false
            }
            tts = engine
        }
        return true
    }

    /** Stops speaking and drops anything waiting. */
    /** Lines cut before they were said, by a newer conversation or a full queue, since Heidrun started. */
    @Volatile var dropped = 0
        private set

    /** Lines waiting to be said. */
    val queued: Int get() = pending.get() + waiting.size

    /** The voice engine's package, once it has started. */
    fun engineName(): String? = runCatching { tts?.defaultEngine }.getOrNull()

    /**
     * The conversation on screen is now [key]: the one before it stops being read, and what of
     * it was waiting goes, rather than being read in this one.
     */
    @Synchronized
    fun bufferChanged(key: String) {
        if (lastKey != null && key != lastKey) {
            dropped += queued
            stop()
        }
        lastKey = key
    }

    /**
     * Lets the engine go once Heidrun has been left and a minute has passed without speech, such
     * as from a conversation open as a bubble, so its service isn't kept running for days.
     */
    fun releaseWhenIdle() {
        handler.removeCallbacks(release)
        handler.postDelayed(release, RELEASE_AFTER_MS)
    }

    @Synchronized
    fun stop() {
        waiting.clear()
        pending.set(0)
        runCatching { tts?.stop() }
    }

    @Synchronized
    private fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            // Give up on this engine for now; speak() returns false until it's time to retry.
            // It may come before the engine is kept, which speak() then shuts down.
            runCatching { tts?.shutdown() }
            tts = null
            ready = false
            waiting.clear()
            failedAtMs = monotonicMs()
            return
        }
        val engine = tts ?: return
        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { pending.updateAndGet { (it - 1).coerceAtLeast(0) } }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { pending.updateAndGet { (it - 1).coerceAtLeast(0) } }
        })
        ready = true
        waiting.forEach { say(it, false) }
        waiting.clear()
    }

    /** [text], after how many lines were skipped to reach it, "Lines skipped: 3", when any were. */
    private fun skippedFirst(cut: Int, text: String): String =
        if (cut <= 0) text else context.getString(R.string.tts_lines_skipped, cut) + " " + text

    /** Hands [text] to the engine; false when it refused it. */
    private fun say(text: String, flush: Boolean): Boolean {
        val engine = tts ?: return false
        runCatching { engine.setSpeechRate(rate); engine.setPitch(pitch) }
        if (flush) dropped += pending.getAndSet(0)
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        if (engine.speak(text, mode, null, "line" + ids.incrementAndGet()) != TextToSpeech.SUCCESS) return false
        pending.incrementAndGet()
        return true
    }

    @Synchronized
    fun shutdown() {
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
        waiting.clear()
    }

    private companion object {
        /** Lines that may wait to be spoken before older ones are skipped, saying how many. */
        const val MAX_BACKLOG = 50
        /** How long after the engine failed to start before trying it again. */
        const val RETRY_AFTER_MS = 60_000L
        /** How long without speech, once Heidrun is left, before the engine is let go. */
        const val RELEASE_AFTER_MS = 60_000L
    }
}
