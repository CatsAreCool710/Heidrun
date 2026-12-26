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
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.concurrent.atomic.AtomicInteger

/**
 * Reads lines aloud with Android's text-to-speech engine, in order, for those who choose it over
 * screen reader announcements, with the engine, voice, volume and the volume it follows that
 * [choices] give: the phone's default engine and voice, at the accessibility volume, unless
 * others are chosen. The engine starts on first use; lines that come before it's ready wait for
 * it. Another engine chosen is started in its place for the next line; a voice that's gone, such
 * as one of an engine since uninstalled, leaves the engine's own.
 *
 * It never goes quiet for good: if the engine fails to start, [speak] says so by returning
 * false, so the caller can use the screen reader instead, and the engine is tried again a
 * minute later. A line read with Heidrun left has no screen reader to say it, so it waits for
 * that retry instead, and if the engine fails again, [onCantStart] says so. A busy channel can't build an endless backlog: past [MAX_BACKLOG] lines
 * waiting, the old ones are dropped, as they are when the conversation changes or the app
 * goes to the background ([stop]). Once Heidrun is left, the engine is let go after a minute
 * without speech ([releaseWhenIdle]), and starts again when next needed.
 *
 * Lines read with Heidrun left (away, for Read aloud when Heidrun isn't open) turn other sound
 * down while they're said, by asking for audio focus as a screen reader does, given back once
 * nothing is left to say. A call, or another app that needs quiet, taking it stops them; while
 * it's refused, as during a call, they aren't said. They can be held a moment ([holdFor]), so
 * they're said after a notification's sound rather than over it.
 */
internal class TtsSpeaker(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var failedAtMs = 0L
    /** The engine choice [tts] was started for: blank for the phone's default. */
    private var startedFor: String? = null
    /** The voice and the volume it follows the engine was last given, null for none yet. */
    private var voiceGiven: String? = null
    private var streamGiven: SpeechStream? = null
    private var lastKey: String? = null
    /** A line to say, from the conversation [key], read with Heidrun left ([away]); [onStart] as the voice starts on it. */
    private class Line(val text: String, val key: String?, val away: Boolean, val onStart: () -> Unit)
    /** Lines waiting for the engine to start, in order. */
    private val waiting = ArrayList<Line>()
    /** What to call as the engine starts on each line handed to it, by the line's id. */
    private val starts = java.util.concurrent.ConcurrentHashMap<String, () -> Unit>()
    /** Times in a row the engine has failed to start, since it last started. */
    private var failuresInARow = 0
    /** When [onCantStart] was last said, on the uptime clock; 0 since the engine last started. */
    private var toldAtMs = 0L
    private var retryPosted = false
    private val retry = Runnable { retryEngine() }
    private val ids = AtomicInteger()
    /** The engine, voice, speed, pitch and volume for the next line; see [SpeechChoices]. */
    @Volatile var choices: SpeechChoices = SpeechChoices()
    /** Lines handed to the engine and not yet finished. */
    private val pending = AtomicInteger()
    /** When a line was last given to speak, on the clock that counts sleep. */
    @Volatile private var lastUsedMs = 0L
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val audio: AudioManager? by lazy { runCatching { context.getSystemService(AudioManager::class.java) }.getOrNull() }
    /** The audio focus held while lines read with Heidrun left are said; null when none is. */
    private var focus: AudioFocusRequest? = null
    /** Lines held until a notification's sound has played, in order. */
    private val held = ArrayList<Line>()
    /** Until when lines are held, on the uptime clock; 0 for not. */
    private var heldUntilMs = 0L
    private val sayHeld = Runnable { sayHeld() }
    private val focusChange = AudioManager.OnAudioFocusChangeListener { change ->
        // A call, or another app that needs quiet, for a while or for good.
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) stop()
    }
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
    /**
     * Said, on the main thread, when the engine has failed to start again on its retry while
     * lines read with Heidrun left wait for it: once, until it has started and failed anew.
     */
    internal var onCantStart: () -> Unit = {}
    /** Said, on the main thread, when the engine starts after [onCantStart] was said. */
    internal var onStarted: () -> Unit = {}
    /** Starts an engine, the one whose package is given or the phone's default; a test's may fail as it starts. */
    internal var newEngine: (Context, TextToSpeech.OnInitListener, String?) -> TextToSpeech =
        { c, l, e -> if (e == null) TextToSpeech(c, l) else TextToSpeech(c, l, e) }

    /**
     * Speaks [text], from the conversation [key]. [interrupt], for what you asked to hear, says
     * it at once, in place of what's being read and waiting. Returns false when the engine can't
     * be used right now, so the caller can fall back to the screen reader. [onStart] is called as
     * the voice starts on it, on any thread, and never for a line skipped or stopped before that.
     */
    @Synchronized
    fun speak(text: String, key: String? = null, interrupt: Boolean = false, away: Boolean = false, onStart: () -> Unit = {}): Boolean {
        if (text.isBlank()) return true
        // Held for a notification's sound: after it, in turn. What you asked to hear goes first,
        // in place of them.
        if (heldUntilMs != 0L) {
            if (!interrupt) { held += Line(text, key, away, onStart); return true }
            dropped += held.size
            dropHeld()
        }
        // Another engine chosen: the one running goes, and the chosen one starts, at once even
        // if the one before it failed.
        val engineWanted = choices.engine
        if (startedFor != null && startedFor != engineWanted) {
            runCatching { tts?.shutdown() }
            tts = null
            ready = false
            failedAtMs = 0L
            pending.set(0)
            startedFor = null
        }
        // Failed a moment ago: the screen reader says it, with Heidrun open. With Heidrun left no
        // screen reader reads for it, so it waits for the engine to be tried again.
        val failedLately = failedAtMs != 0L && monotonicMs() - failedAtMs < RETRY_AFTER_MS
        if (failedLately && !away) return false
        // Refused, as during a call: not said, and not by the screen reader either.
        if (away && !failedLately && !takeFocus()) return true
        lastUsedMs = android.os.SystemClock.elapsedRealtime()
        // A new conversation starts afresh rather than after the old one's backlog.
        val flush = key != null && lastKey != null && key != lastKey
        lastKey = key ?: lastKey
        if (ready) {
            val full = pending.get() >= MAX_BACKLOG
            val cut = if (flush || full) pending.get() else 0
            if (say(skippedFirst(cut, text), flush || full || interrupt, onStart)) return true
            // The engine refused the line (its service died or restarted): drop it so the next
            // line starts a new one, and let the caller use the screen reader for this one. With
            // Heidrun left, it waits for that new one instead.
            runCatching { tts?.shutdown() }
            tts = null
            ready = false
            if (!away) return false
        }
        var cut = 0
        if (flush) { cut += waiting.size; waiting.clear() }
        else if (interrupt) { dropped += waiting.size; waiting.clear() }
        if (waiting.size >= MAX_BACKLOG) { waiting.removeAt(0); cut++ }
        dropped += cut
        waiting.add(Line(skippedFirst(cut, text), key, away, onStart))
        if (failedLately) { retryLater(); return true }
        // With no engine to bind, Android fails it before returning it: the screen reader says
        // the line, or with Heidrun left, it waits for the retry.
        if (tts == null && !startEngine(engineWanted)) return away
        return true
    }

    /** Starts the chosen engine, [engineWanted]; false when it failed as it started. */
    private fun startEngine(engineWanted: String): Boolean {
        failedAtMs = 0L
        startedFor = engineWanted
        voiceGiven = null
        streamGiven = null
        // A chosen engine that's been uninstalled is no failure: Android starts the default.
        val engine = newEngine(context.applicationContext, { status -> onInit(status) }, engineWanted.ifEmpty { null })
        // Failed before it was returned, so onInit has already said so: this one is dead.
        if (failedAtMs != 0L) {
            runCatching { engine.shutdown() }
            return false
        }
        tts = engine
        return true
    }

    /** The engine is tried again a minute from now, for the lines waiting for it. */
    private fun retryLater() {
        if (retryPosted) return
        retryPosted = true
        handler.postDelayed(retry, RETRY_AFTER_MS)
    }

    private fun cancelRetry() {
        retryPosted = false
        handler.removeCallbacks(retry)
    }

    @Synchronized
    private fun retryEngine() {
        retryPosted = false
        if (waiting.isEmpty() || tts != null) return
        startEngine(choices.engine)
    }

    /** Stops speaking and drops anything waiting. */
    /** Lines cut before they were said, by a newer conversation or a full queue, since Heidrun started. */
    @Volatile var dropped = 0
        private set

    /** Lines waiting to be said. */
    val queued: Int get() = pending.get() + waiting.size + held.size

    /** The voice engine's package, once it has started: the one chosen, or the phone's default. */
    fun engineName(): String? = runCatching { tts?.let { startedFor?.ifEmpty { null } ?: it.defaultEngine } }.getOrNull()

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

    /**
     * Holds what's to be read for [ms], such as the length of the sound of a notification posted
     * for the line about to be read, so it's said after the sound, not over it.
     */
    @Synchronized
    fun holdFor(ms: Long) {
        if (ms <= 0) return
        val until = android.os.SystemClock.uptimeMillis() + ms
        if (until <= heldUntilMs) return
        heldUntilMs = until
        handler.removeCallbacks(sayHeld)
        handler.postAtTime(sayHeld, until)
    }

    /** The hold is over: what it held is said, in turn. */
    @Synchronized
    private fun sayHeld() {
        val lines = ArrayList(held)
        dropHeld()
        for (l in lines) speak(l.text, l.key, away = l.away, onStart = l.onStart)
    }

    private fun dropHeld() {
        held.clear()
        heldUntilMs = 0L
        handler.removeCallbacks(sayHeld)
    }

    @Synchronized
    fun stop() {
        dropHeld()
        waiting.clear()
        cancelRetry()
        pending.set(0)
        runCatching { tts?.stop() }
        giveBackFocus()
    }

    /**
     * Turns other sound down for lines read with Heidrun left, on the volume the voice follows,
     * as a screen reader does: for a while, not stopping it. False when refused, as during a call.
     */
    private fun takeFocus(): Boolean {
        if (focus != null) return true
        val am = audio ?: return true
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributesFor(choices.stream))
            .setOnAudioFocusChangeListener(focusChange, handler)
            .build()
        val granted = runCatching { am.requestAudioFocus(request) }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        if (granted == AudioManager.AUDIOFOCUS_REQUEST_FAILED) return false
        focus = request
        return true
    }

    /** Lets other sound up again. */
    private fun giveBackFocus() {
        val f = focus ?: return
        focus = null
        runCatching { audio?.abandonAudioFocusRequest(f) }
    }

    /** One line said or failed: with nothing left to say, other sound comes back up. */
    @Synchronized
    private fun lineDone() {
        if (pending.updateAndGet { (it - 1).coerceAtLeast(0) } == 0 && waiting.isEmpty() && held.isEmpty()) giveBackFocus()
    }

    @Synchronized
    private fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            // Give up on this engine for now; speak() returns false until it's time to retry.
            // It may come before the engine is kept, which speak() then shuts down.
            runCatching { tts?.shutdown() }
            tts = null
            ready = false
            // With Heidrun open, the screen reader says what comes next; what was read with
            // Heidrun left has nobody else to say it, so it waits for the engine's retry.
            waiting.removeAll { !it.away }
            failedAtMs = monotonicMs()
            giveBackFocus()
            failuresInARow++
            if (waiting.isNotEmpty()) {
                retryLater()
                // Failed on its retry too: said once, not for each line, nor each minute.
                val now = android.os.SystemClock.uptimeMillis()
                if (failuresInARow > 1 && (toldAtMs == 0L || now - toldAtMs >= TELL_AGAIN_AFTER_MS)) {
                    toldAtMs = now
                    handler.post { onCantStart() }
                }
            }
            return
        }
        val engine = tts ?: return
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { utteranceId?.let { starts.remove(it) }?.invoke() }
            override fun onDone(utteranceId: String?) { lineDone() }
            // Stopped or cut before it was done: never started, if it's still here.
            override fun onStop(utteranceId: String?, interrupted: Boolean) { utteranceId?.let { starts.remove(it) } }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { utteranceId?.let { starts.remove(it) }; lineDone() }
        })
        ready = true
        failuresInARow = 0
        if (toldAtMs != 0L) { toldAtMs = 0L; handler.post { onStarted() } }
        // What waited with Heidrun left turns other sound down, unless refused, as during a call.
        if (waiting.any { it.away } && !takeFocus()) waiting.removeAll { it.away }
        waiting.forEach { say(it.text, false, it.onStart) }
        waiting.clear()
    }

    /** [text], after how many lines were skipped to reach it, "Lines skipped: 3", when any were. */
    private fun skippedFirst(cut: Int, text: String): String =
        if (cut <= 0) text else context.getString(R.string.tts_lines_skipped, cut) + " " + text

    /** Hands [text] to the engine, which calls [onStart] as it starts on it; false when it refused it. */
    private fun say(text: String, flush: Boolean, onStart: () -> Unit): Boolean {
        val engine = tts ?: return false
        val want = choices
        runCatching { engine.setSpeechRate(want.rate); engine.setPitch(want.pitch) }
        if (want.stream != streamGiven) {
            runCatching {
                engine.setAudioAttributes(attributesFor(want.stream))
            }
            streamGiven = want.stream
        }
        if (want.voice != voiceGiven) {
            // The engine's own voice when none is chosen, or the chosen one has gone.
            val voice = want.voice.takeIf { it.isNotEmpty() }
                ?.let { name -> runCatching { engine.voices?.firstOrNull { it.name == name } }.getOrNull() }
                ?: if (voiceGiven.isNullOrEmpty()) null else runCatching { engine.defaultVoice }.getOrNull()
            if (voice != null) runCatching { engine.setVoice(voice) }
            voiceGiven = want.voice
        }
        if (flush) dropped += pending.getAndSet(0)
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val params = android.os.Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, want.volume) }
        val id = "line" + ids.incrementAndGet()
        starts[id] = onStart
        if (engine.speak(text, mode, params, id) != TextToSpeech.SUCCESS) { starts.remove(id); return false }
        pending.incrementAndGet()
        return true
    }

    /** The voice's sound: speech, on the accessibility volume or the media volume. */
    private fun attributesFor(stream: SpeechStream): AudioAttributes = AudioAttributes.Builder()
        .setUsage(if (stream == SpeechStream.MEDIA) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    @Synchronized
    fun shutdown() {
        runCatching { tts?.shutdown() }
        tts = null
        startedFor = null
        ready = false
        starts.clear()
        waiting.clear()
        cancelRetry()
        dropHeld()
        giveBackFocus()
    }

    private companion object {
        /** Lines that may wait to be spoken before older ones are skipped, saying how many. */
        const val MAX_BACKLOG = 50
        /** How long after the engine failed to start before trying it again. */
        const val RETRY_AFTER_MS = 60_000L
        /** How long before failing to start, still, is said again. */
        const val TELL_AGAIN_AFTER_MS = 60 * 60_000L
        /** How long without speech, once Heidrun is left, before the engine is let go. */
        const val RELEASE_AFTER_MS = 60_000L
    }
}
