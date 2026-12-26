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
import android.view.accessibility.AccessibilityManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** /again: the last thing said, wherever it came from, said again; only what was really said counts. */
class VmSayAgainTest : VmTest() {

    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))

    /** Types [line] and gives what was said for it, once something was. */
    private fun VmHarness.saidFor(line: String): List<String> {
        newSpeech()
        type(line)
        val heard = mutableListOf<String>()
        waitFor { heard += newSpeech(); heard.isNotEmpty() }
        return heard
    }

    /** In #c, with nothing said yet as far as /again knows. */
    private fun inChannel(settings: UiSettings.() -> UiSettings = { this }): VmHarness {
        val h = app(settings = settings)
        h.join("#c", "alice")
        h.join("#d", "bob")
        h.look("#c")
        h.hear(":srv NOTICE me :settled")
        synchronized(h.vm.speechNotes) { h.vm.speechNotes.clear() }
        h.newSpeech()
        return h
    }

    private fun VmHarness.str(id: Int, vararg a: Any) = ctx.getString(id, *a)
    private val none = R.string.speech_again_none
    private val far = R.string.speech_again_far

    @Test
    fun againSaysTheLastThingSaidAndARepeatIsNeverTheLast() {
        val h = inChannel()
        h.vm.speakNow("one")
        h.vm.speakNow("two")
        assertEquals(listOf("two"), h.saidFor("/again"))
        // Again, the same: the repeat isn't what's repeated, and doesn't move what's further back.
        assertEquals(listOf("two"), h.saidFor("/again"))
        assertEquals(listOf("one"), h.saidFor("/again 2"))
        assertEquals(listOf("one"), h.saidFor("/again 2"))
        assertEquals(listOf("two"), h.saidFor("/again 1"))
        h.vm.speakNow("three")
        assertEquals(listOf("two"), h.saidFor("/again 2"))
    }

    @Test
    fun itSaysAgainWhatWasReadFromAnotherBuffer() {
        val h = inChannel { copy(announceOtherConversations = true, readMessagesAloud = true) }
        h.hear(":bob!b@h PRIVMSG #d :me: over here")
        val first = h.newSpeech().single { "over here" in it }
        assertEquals(listOf(first), h.saidFor("/again"))
        // A script's speak, /speak and /last count too.
        h.type("/speak typed words")
        h.waitFor { h.newSpeech().any { it == "typed words" } }
        assertEquals(listOf("typed words"), h.saidFor("/again"))
        assertEquals(listOf(first), h.saidFor("/again 2"))
    }

    @Test
    fun withNothingSaidYetItSaysSoAndThatIsntTheLastThingSaid() {
        val h = inChannel()
        assertEquals(listOf(h.str(none)), h.saidFor("/again"))
        h.waitFor { h.lines("#c").last() == "*** " + h.str(none) }
        assertEquals(listOf(h.str(none)), h.saidFor("/again"))
        h.vm.speakNow("one")
        h.vm.speakNow("two")
        // Further back than there is: how far it goes, which isn't the last thing said either.
        assertEquals(listOf(h.str(far, 2)), h.saidFor("/again 3"))
        assertEquals(listOf("two"), h.saidFor("/again"))
        assertEquals(listOf(h.str(R.string.cmd_again)), h.saidFor("/again please"))
        assertEquals(listOf("two"), h.saidFor("/again"))
    }

    @Test
    fun aLineNotReallySaidDoesntCount() {
        val h = inChannel { copy(readMessagesAloud = true) }
        h.vm.speakNow("really said")
        // Nothing to read it: noted for the debug report as not read.
        val manager = shadowOf(h.ctx.getSystemService(AccessibilityManager::class.java))
        manager.setEnabled(false)
        h.vm.speakNow("nobody heard this")
        manager.setEnabled(true)
        // Held back for a count, more of them than are kept of either.
        repeat(30) { h.vm.noteSpeech("held for a count", "#c") }
        assertEquals(listOf("really said"), h.saidFor("/again"))
    }

    @Test
    fun itGoesAsFarBackAsTwentyWhateverWasHeldBackOrRepeated() {
        val h = inChannel()
        for (i in 1..25) h.vm.speakNow("line $i")
        repeat(3) { h.saidFor("/again") }
        assertEquals(listOf("line 6"), h.saidFor("/again 20"))
        assertEquals(listOf(h.str(far, 20)), h.saidFor("/again 21"))
    }

    @Test
    fun itWorksWithReadAloudOffAndInDoNotDisturb() {
        val h = inChannel { copy(readMessagesAloud = false, dndUntilMs = System.currentTimeMillis() + 3_600_000L) }
        h.vm.speakNow("said before")
        assertEquals(listOf("said before"), h.saidFor("/again"))
    }

    @Test
    fun aLongLineIsSaidAgainWholeAndTheDebugReportStaysShort() {
        val h = inChannel()
        val long = "start " + "word ".repeat(100) + "end"
        h.vm.speakNow(long)
        for (i in 1..3) assertEquals(listOf(long), h.saidFor("/again"))
        val report = h.vm.buildDebugInfo(DebugParts(speech = true, hideNames = false))
        assertTrue(report, "screen reader, again: start word" in report)
        assertFalse(report, "word end" in report)
        for (i in 1..30) { h.vm.speakNow("s$i"); h.vm.noteSpeech("held for a count", "#c") }
        assertTrue("  Lately: 20 lines;" in h.vm.buildDebugInfo(DebugParts(hideNames = false)))
    }

    @Test
    fun aLineTheVoiceSkippedDoesntCountAndOneItStartedDoes() {
        val h = app { copy(readMessagesAloud = true, speechEngine = SpeechEngine.TEXT_TO_SPEECH) }
        var engine: TextToSpeech? = null
        h.vm.ttsSpeaker.newEngine = { c, l, _ -> TextToSpeech(c, l).also { engine = it } }
        h.join("#c", "alice")
        h.look("#c")
        h.hear(":srv NOTICE me :settled")
        h.vm.ttsSpeaker.shutdown()
        synchronized(h.vm.speechNotes) { h.vm.speechNotes.clear() }
        // Waiting for the engine to start, then stopped: never said.
        h.vm.speakNow("never said")
        h.vm.stopSpeaking()
        h.waitFor { engine != null }
        shadowOf(engine).onInitListener.onInit(TextToSpeech.SUCCESS)
        h.type("/again")
        h.waitFor { shadowOf(engine).spokenTextList.lastOrNull() == h.str(none) }
        h.vm.speakNow("out loud")
        h.waitFor { synchronized(h.vm.speechNotes) { h.vm.speechNotes.any { it.text == "out loud" && it.said } } }
        h.type("/again")
        h.waitFor { shadowOf(engine).spokenTextList.takeLast(2) == listOf("out loud", "out loud") }
        assertEquals(TextToSpeech.QUEUE_FLUSH, shadowOf(engine).queueMode)
        assertTrue(shadowOf(engine).spokenTextList.none { "never said" in it })
    }

    @Test
    fun theKeyAndTheMessageFieldsActionRepeatItOrSayWhyNot() {
        val h = inChannel()
        h.vm.repeatLastSpeech()
        assertEquals(emptyList<String>(), h.newSpeech())
        h.vm.speakNow("one")
        h.newSpeech()
        h.vm.repeatLastSpeech()
        h.vm.repeatLastSpeech()
        assertEquals(listOf("one", "one"), h.newSpeech())
    }
}
