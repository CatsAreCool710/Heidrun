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

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TtsSpeakerTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun anEngineThatCantStartHandsSpeechToTheScreenReader() {
        // With no engine to bind, Android says so before the engine is even returned.
        val speaker = TtsSpeaker(ctx)
        speaker.newEngine = { c, listener, _ ->
            listener.onInit(TextToSpeech.ERROR)
            TextToSpeech(c) { }
        }
        speaker.speak("first")
        assertFalse(speaker.speak("second"))
    }

    /** An engine that keeps what each line was spoken with, and the audio attributes it was given. */
    private class Kept(c: Context, l: TextToSpeech.OnInitListener) : TextToSpeech(c, l) {
        val params = mutableListOf<Bundle?>()
        var attributes: AudioAttributes? = null
        override fun speak(text: CharSequence?, queueMode: Int, params: Bundle?, utteranceId: String?): Int {
            this.params += params
            return super.speak(text, queueMode, params, utteranceId)
        }
        override fun setAudioAttributes(audioAttributes: AudioAttributes?): Int {
            attributes = audioAttributes
            return SUCCESS
        }
    }

    /** A speaker whose engines are [Kept], each listed in [started] with the package it was asked for. */
    private fun speaker(started: MutableList<Pair<String?, Kept>>) = TtsSpeaker(ctx).also { sp ->
        sp.newEngine = { c, l, e -> Kept(c, l).also { started += e to it } }
    }

    private fun ready(engine: Kept) = shadowOf(engine).onInitListener.onInit(TextToSpeech.SUCCESS)

    @Test
    fun theChosenEngineIsStartedAndAnotherChoiceStartsThatOne() {
        val started = mutableListOf<Pair<String?, Kept>>()
        val sp = speaker(started)
        sp.speak("first")
        // The phone's default, as before there was a choice.
        assertEquals(null, started.single().first)
        ready(started[0].second)
        sp.choices = SpeechChoices(engine = "com.example.tts")
        sp.speak("second")
        assertEquals("com.example.tts", started.last().first)
        assertTrue(shadowOf(started[0].second).isShutdown)
        ready(started.last().second)
        assertEquals("second", shadowOf(started.last().second).lastSpokenText)
        // The same choice keeps the engine it started.
        sp.speak("third")
        assertEquals(2, started.size)
    }

    @Test
    fun theChosenVoiceIsUsedAndOneThatsGoneIsntAFailure() {
        val uk = Voice("en-gb-x-rjs-local", Locale.UK, Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false, emptySet())
        ShadowTextToSpeech.addVoice(uk)
        val started = mutableListOf<Pair<String?, Kept>>()
        val sp = speaker(started)
        sp.choices = SpeechChoices(voice = "en-gb-x-rjs-local")
        sp.speak("hello")
        val engine = started.single().second
        ready(engine)
        assertEquals(uk, shadowOf(engine).currentVoice)
        assertEquals("hello", shadowOf(engine).lastSpokenText)
        // Uninstalled since it was chosen: the line is still said, in the engine's own voice.
        sp.choices = SpeechChoices(voice = "a-voice-since-removed")
        assertTrue(sp.speak("still said"))
        assertEquals("still said", shadowOf(engine).lastSpokenText)
    }

    @Test
    fun theVoiceIsAsLoudAsChosenOnTheVolumeItFollows() {
        val started = mutableListOf<Pair<String?, Kept>>()
        val sp = speaker(started)
        sp.speak("as before")
        val engine = started.single().second
        ready(engine)
        // As before there was a choice: the accessibility volume, at full.
        assertEquals(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, engine.attributes?.usage)
        assertEquals(1f, engine.params.last()?.getFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f))
        sp.choices = SpeechChoices(volume = 0.4f, stream = SpeechStream.MEDIA)
        sp.speak("quieter")
        assertEquals(AudioAttributes.USAGE_MEDIA, engine.attributes?.usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SPEECH, engine.attributes?.contentType)
        assertEquals(0.4f, engine.params.last()?.getFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f))
    }

    private val audio get() = shadowOf(ctx.getSystemService(AudioManager::class.java))

    @Test
    fun readingWithHeidrunLeftTurnsOtherSoundDownUntilItsDone() {
        val started = mutableListOf<Pair<String?, Kept>>()
        val sp = speaker(started)
        sp.speak("away", away = true)
        ready(started.single().second)
        val asked = audio.lastAudioFocusRequest
        assertTrue(asked != null)
        // Other sound turned down for a while, not stopped, on the volume the voice follows.
        assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK, asked!!.audioFocusRequest.focusGain)
        assertEquals(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY, asked.audioFocusRequest.audioAttributes.usage)
        assertEquals(null, audio.lastAbandonedAudioFocusRequest)
        // Given back once all that was waiting is said.
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(asked.audioFocusRequest, audio.lastAbandonedAudioFocusRequest)
    }

    @Test
    fun linesHeldForANotificationsSoundAreSaidAfterItInOrder() {
        val started = mutableListOf<Pair<String?, Kept>>()
        val sp = speaker(started)
        sp.speak("before")
        val engine = started.single().second
        ready(engine)
        sp.holdFor(1_000)
        sp.speak("first", away = true)
        sp.speak("second", away = true)
        // Not over the sound.
        assertEquals(listOf("before"), shadowOf(engine).spokenTextList)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1_000))
        assertEquals(listOf("before", "first", "second"), shadowOf(engine).spokenTextList)
        // Stopped meanwhile, as on coming back to Heidrun: what was held goes too.
        sp.holdFor(1_000)
        sp.speak("dropped", away = true)
        sp.stop()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1_000))
        assertFalse("dropped" in shadowOf(engine).spokenTextList)
    }

    /**
     * A speaker whose engine fails to start the first [fails] times, then starts as a [Kept] one,
     * listed in [started]; [attempts] counts every start.
     */
    private fun failing(fails: Int, started: MutableList<Kept>, attempts: IntArray = IntArray(1)) = TtsSpeaker(ctx).also { sp ->
        var left = fails
        sp.newEngine = { c, l, _ ->
            attempts[0]++
            if (left-- > 0) { l.onInit(TextToSpeech.ERROR); TextToSpeech(c) { } } else Kept(c, l).also { started += it }
        }
    }

    private fun idleFor(ms: Long) = shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))

    @Test
    fun withHeidrunLeftALineTheEngineCantSayYetWaitsForItsRetry() {
        val started = mutableListOf<Kept>()
        val sp = failing(1, started)
        // No screen reader reads for an app that isn't on screen: kept for the voice.
        assertTrue(sp.speak("first", away = true))
        assertTrue(sp.speak("second", away = true))
        // With Heidrun open, the screen reader says it, as before.
        assertFalse(sp.speak("open"))
        assertEquals(2, sp.queued)
        assertTrue(started.isEmpty())
        // Tried again a minute later, and what was kept is said, in order.
        idleFor(60_000)
        ready(started.single())
        assertEquals(listOf("first", "second"), shadowOf(started.single()).spokenTextList)
    }

    @Test
    fun aLineHeldForANotificationsSoundIsntLostWhenTheEngineFailsAsItsSaid() {
        val started = mutableListOf<Kept>()
        val sp = failing(1, started)
        sp.holdFor(1_000)
        assertTrue(sp.speak("held", away = true))
        // The hold ends and the engine fails: the line waits for the retry, not lost.
        idleFor(1_000)
        assertEquals(1, sp.queued)
        idleFor(60_000)
        ready(started.single())
        assertEquals(listOf("held"), shadowOf(started.single()).spokenTextList)
    }

    @Test
    fun whenTheRetryFailsTooItsSaidOnceAndBackInHeidrunTheLinesGo() {
        val attempts = IntArray(1)
        val sp = failing(Int.MAX_VALUE, mutableListOf(), attempts)
        var told = 0
        sp.onCantStart = { told++ }
        sp.speak("first", away = true)
        // The first failure isn't said: the retry may well work.
        assertEquals(0, told)
        idleFor(60_000)
        assertEquals(2, attempts[0])
        assertEquals(1, told)
        // Still tried each minute, but said only once, however many lines come.
        repeat(60) { sp.speak("line $it", away = true) }
        idleFor(120_000)
        assertEquals(4, attempts[0])
        assertEquals(1, told)
        // A busy channel can't build an endless backlog.
        assertTrue(sp.queued <= 50)
        // Back in Heidrun with Speak with the screen reader: dropped, and no more retries.
        sp.stop()
        assertEquals(0, sp.queued)
        idleFor(120_000)
        assertEquals(4, attempts[0])
    }

    @Test
    fun withHeidrunOpenTheVoiceTurnsNothingDown() {
        val started = mutableListOf<Pair<String?, Kept>>()
        val sp = speaker(started)
        sp.speak("open")
        ready(started.single().second)
        assertEquals(null, audio.lastAudioFocusRequest)
    }

    @Test
    fun aCallStopsTheVoiceAndRefusedFocusKeepsItQuiet() {
        val started = mutableListOf<Pair<String?, Kept>>()
        val sp = speaker(started)
        sp.speak("away", away = true)
        val engine = started.single().second
        ready(engine)
        // A call coming in takes the sound for a while: what's being read stops.
        audio.lastAudioFocusRequest!!.listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(shadowOf(engine).isStopped)
        // Refused, as during a call: nothing is said.
        audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        val before = shadowOf(engine).spokenTextList.size
        assertTrue(sp.speak("during the call", away = true))
        assertEquals(before, shadowOf(engine).spokenTextList.size)
    }
}
