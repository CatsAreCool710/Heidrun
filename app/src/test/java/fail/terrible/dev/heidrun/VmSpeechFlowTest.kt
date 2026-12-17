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

import android.speech.tts.TextToSpeech
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** Reading aloud when lines come from more than one buffer, or faster than they can be read. */
class VmSpeechFlowTest : VmTest() {
    @Test
    fun tryVoiceSaysASampleAtOnceWithTheVoiceAsSet() {
        val h = app { copy(speechEngine = SpeechEngine.TEXT_TO_SPEECH, speech = SpeechChoices(engine = "com.example.tts", volume = 0.5f)) }
        var engine: TextToSpeech? = null
        var asked: String? = null
        h.vm.ttsSpeaker.newEngine = { c, l, e -> TextToSpeech(c, l).also { engine = it; asked = e } }
        h.vm.ttsSpeaker.shutdown()
        assertTrue(h.vm.tryVoice())
        h.waitFor { engine != null }
        shadowOf(engine).onInitListener.onInit(TextToSpeech.SUCCESS)
        val sample = h.ctx.getString(R.string.tts_try_sample)
        assertTrue(shadowOf(engine).spokenTextList.toString(), sample in shadowOf(engine).spokenTextList)
        // The engine chosen, not the phone's default.
        assertEquals("com.example.tts", asked)
    }

    @Test
    fun tryVoiceSaysSoWhenTheEngineCantStart() {
        val h = app { copy(speechEngine = SpeechEngine.TEXT_TO_SPEECH) }
        h.vm.ttsSpeaker.newEngine = { c, l, _ ->
            l.onInit(TextToSpeech.ERROR)
            TextToSpeech(c) { }
        }
        h.vm.ttsSpeaker.shutdown()
        // So Settings can say it couldn't start, rather than nothing being heard.
        assertFalse(h.vm.tryVoice())
    }

    @Test
    fun aLineFromAnotherBufferDoesntCutOffTheOneBeingRead() {
        val h = app { copy(readMessagesAloud = true, speechEngine = SpeechEngine.TEXT_TO_SPEECH, speechBuffers = BufferSounds.ALL) }
        var engine: TextToSpeech? = null
        h.vm.ttsSpeaker.newEngine = { c, l, _ -> TextToSpeech(c, l).also { engine = it } }
        h.join("#a", "alice")
        h.join("#b", "bob")
        h.look("#a")
        // The engine that read the lines of connecting and joining is put away, so the next
        // line starts this test's.
        h.vm.ttsSpeaker.shutdown()
        h.hear(":alice!a@h PRIVMSG #a :first")
        h.waitFor { engine != null }
        // The engine has started: what waited for it is said.
        shadowOf(engine).onInitListener.onInit(TextToSpeech.SUCCESS)
        h.waitFor { shadowOf(engine).spokenTextList.isNotEmpty() }
        h.hear(":bob!b@h PRIVMSG #b :second")
        h.waitFor { shadowOf(engine).spokenTextList.size >= 2 }
        // Added after the line being read, not in its place: you haven't changed buffer.
        assertEquals(TextToSpeech.QUEUE_ADD, shadowOf(engine).queueMode)
    }

    @Test
    fun aBufferThatStaysBusyIsStillSummedUp() {
        // The count is read after four seconds of quiet.
        assertEquals(4_000L, busySummaryDelayMs(0))
        assertEquals(4_000L, busySummaryDelayMs(10_000))
        // And no later than twenty seconds after counting began, however busy it stays.
        assertEquals(1_000L, busySummaryDelayMs(19_000))
        assertEquals(0L, busySummaryDelayMs(30_000))
    }

    /** In #a with the voice engine on, two of its lines handed to the engine and not yet said. */
    private fun busyInA(): Pair<VmHarness, TextToSpeech> {
        val h = app { copy(readMessagesAloud = true, speechEngine = SpeechEngine.TEXT_TO_SPEECH) }
        var engine: TextToSpeech? = null
        h.vm.ttsSpeaker.newEngine = { c, l, _ -> TextToSpeech(c, l).also { engine = it } }
        h.join("#a", "alice")
        h.join("#b", "bob")
        h.look("#a")
        h.vm.ttsSpeaker.shutdown()
        h.hear(":alice!a@h PRIVMSG #a :first")
        h.waitFor { engine != null }
        shadowOf(engine).onInitListener.onInit(TextToSpeech.SUCCESS)
        h.hear(":alice!a@h PRIVMSG #a :second")
        h.waitFor { shadowOf(engine).spokenTextList.any { "second" in it } }
        return h to engine!!
    }

    @Test
    fun leavingABufferStopsReadingIt() {
        val (h, engine) = busyInA()
        h.look("#b")
        h.hear(":srv NOTICE me :settled")
        // What #a's lines were being read stops, and what waited goes.
        assertTrue(shadowOf(engine).isStopped)
    }

    @Test
    fun whatYouAskToHearIsSaidAtOnce() {
        val (h, engine) = busyInA()
        val before = shadowOf(engine).spokenTextList.size
        h.vm.sendInput("/last", h.vm.bufKey(h.netId, "#a"))
        h.waitFor { shadowOf(engine).spokenTextList.size > before }
        // In place of what waited, not after it.
        assertEquals(TextToSpeech.QUEUE_FLUSH, shadowOf(engine).queueMode)
    }

    @Test
    fun aBusyBufferOpenAsABubbleIsSummedUp() {
        val h = app { copy(speechBusySummary = true) }
        h.join("#c", "alice")
        // #c open as a bubble, over another app.
        h.vm.bubblesShowing.add(h.vm.bufKey(h.netId, "#c"))
        h.background()
        h.newSpeech()
        for (i in 1..8) h.hear(":alice!a@h PRIVMSG #c :line $i")
        // Read the first few, then counted; the count is read once it's quiet.
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(25))
        val count = h.ctx.resources.getQuantityString(R.plurals.busy_summary, 4, 4, "#c")
        h.waitFor { h.newSpeech().any { it == count } }
    }

    @Test
    fun theVoiceEngineIsLetGoAMinuteAfterHeidrunIsLeft() {
        val h = app { copy(readMessagesAloud = true, speechEngine = SpeechEngine.TEXT_TO_SPEECH) }
        var engine: TextToSpeech? = null
        h.vm.ttsSpeaker.newEngine = { c, l, _ -> TextToSpeech(c, l).also { engine = it } }
        h.join("#a", "alice")
        h.look("#a")
        h.vm.ttsSpeaker.shutdown()
        h.hear(":alice!a@h PRIVMSG #a :hello")
        h.waitFor { engine != null }
        shadowOf(engine).onInitListener.onInit(TextToSpeech.SUCCESS)
        h.waitFor { shadowOf(engine).spokenTextList.isNotEmpty() }
        h.background()
        h.vm.stopReadingOnLeaving()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(61))
        h.waitFor { shadowOf(engine).isShutdown }
    }
}
