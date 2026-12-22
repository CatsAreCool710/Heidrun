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

/** Read aloud when Heidrun isn't open: what Heidrun's voice reads once it's left, and what it doesn't. */
class VmBackgroundSpeechTest : VmTest() {
    /** Heidrun, its voice engines as each starts, and those made ready. */
    private class Away(val h: VmHarness) {
        val engines = java.util.concurrent.CopyOnWriteArrayList<TextToSpeech>()
        private val readied = HashSet<TextToSpeech>()

        /** Each engine started, ready, so it says what waited for it. */
        fun ready() {
            for (e in engines) if (readied.add(e)) shadowOf(e).onInitListener.onInit(TextToSpeech.SUCCESS)
        }

        /** Everything Heidrun's voice has said. */
        fun said(): List<String> { ready(); return engines.flatMap { shadowOf(it).spokenTextList } }

        /** [line] heard, and what the voice said for it, once its notification's sound has played. */
        fun hear(line: String): List<String> {
            val before = said().size
            h.hear(line)
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(6))
            return said().drop(before)
        }
    }

    /** Heidrun as [settings] has it, in #a with #b joined too, its voice put away, then left. */
    private fun leave(settings: UiSettings.() -> UiSettings): Away {
        val h = app { copy(readMessagesAloud = true).settings() }
        val a = Away(h)
        h.vm.ttsSpeaker.newEngine = { c, l, _ -> TextToSpeech(c, l).also { a.engines += it } }
        h.join("#a", "alice")
        h.join("#b", "bob")
        h.look("#a")
        h.vm.ttsSpeaker.shutdown()
        h.background()
        h.vm.stopReadingOnLeaving()
        h.newSpeech()
        return a
    }

    private val on: UiSettings.() -> UiSettings = { copy(speech = speech.copy(inBackground = true)) }

    @Test
    fun withTheSwitchOffNothingIsReadOnceHeidrunIsLeft() {
        // As before there was a switch: nothing by the voice, nothing to the screen reader.
        for (engine in SpeechEngine.entries) {
            val a = leave { copy(speechEngine = engine, announceOtherConversations = true, readOtherPrivate = true) }
            assertEquals(emptyList<String>(), a.hear(":bob!b@h PRIVMSG #b :me: look"))
            assertEquals(emptyList<String>(), a.hear(":carol!c@h PRIVMSG me :psst"))
            assertEquals(emptyList<String>(), a.hear(":alice!a@h PRIVMSG #a :hi"))
            assertTrue(a.engines.isEmpty())
            val toReader = a.h.newSpeech()
            assertTrue(toReader.toString(), toReader.none { "look" in it || "psst" in it || "hi" in it })
        }
    }

    @Test
    fun mentionsAndPrivateMessagesAreReadInHeidrunsVoiceOnceItsLeft() {
        // With Speak with the screen reader, which only speaks for the app on screen.
        val a = leave(on)
        val mention = a.hear(":bob!b@h PRIVMSG #b :me: look")
        assertTrue(mention.toString(), mention.any { "look" in it && "#b" in it })
        val private = a.hear(":carol!c@h PRIVMSG me :psst")
        assertTrue(private.toString(), private.any { "psst" in it })
        // Not the rest, not even in the buffer left on screen.
        assertEquals(emptyList<String>(), a.hear(":bob!b@h PRIVMSG #b :just chatting"))
        assertEquals(emptyList<String>(), a.hear(":alice!a@h PRIVMSG #a :hi"))
        // Nothing to the screen reader as well.
        assertTrue(a.h.newSpeech().none { "look" in it || "psst" in it })
    }

    @Test
    fun theSameAsWhenOpenFollowsReadAloudFromWithTheBufferLeftAsOnScreen() {
        val a = leave { on().copy(speechBuffers = BufferSounds.ON_SCREEN, speech = speech.copy(inBackground = true, backgroundReads = BackgroundReads.AS_WHEN_OPEN)) }
        val here = a.hear(":alice!a@h PRIVMSG #a :hi")
        // Said where it's from, as Heidrun isn't on screen.
        assertTrue(here.toString(), here.any { "hi" in it && "#a" in it })
        assertEquals(emptyList<String>(), a.hear(":bob!b@h PRIVMSG #b :just chatting"))
    }

    @Test
    fun backInHeidrunTheVoiceStopsAndTheScreenReaderReadsAgain() {
        val a = leave(on)
        assertTrue(a.hear(":carol!c@h PRIVMSG me :psst").isNotEmpty())
        AppVisibility.isForeground = true
        AppVisibility.isActivityStarted = true
        a.h.vm.backInHeidrun()
        // What the voice was reading stops at once.
        assertTrue(a.engines.all { shadowOf(it).isStopped })
        // And the screen reader reads the conversation on screen, once, the voice not.
        assertEquals(emptyList<String>(), a.hear(":alice!a@h PRIVMSG #a :welcome back"))
        assertTrue(a.h.newSpeech().any { "welcome back" in it })
    }

    @Test
    fun withTextToSpeechReadingCarriesOnWhenHeidrunIsLeft() {
        val h = app { copy(readMessagesAloud = true, speechEngine = SpeechEngine.TEXT_TO_SPEECH, speech = speech.copy(inBackground = true)) }
        val a = Away(h)
        h.vm.ttsSpeaker.newEngine = { c, l, _ -> TextToSpeech(c, l).also { a.engines += it } }
        h.join("#a", "alice")
        h.look("#a")
        h.vm.ttsSpeaker.shutdown()
        assertTrue(a.hear(":alice!a@h PRIVMSG #a :a long line").isNotEmpty())
        h.background()
        h.vm.stopReadingOnLeaving()
        // Not cut off as Heidrun is left, and the engine is kept past the minute.
        assertFalse(a.engines.any { shadowOf(it).isStopped })
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(61))
        assertFalse(a.engines.any { shadowOf(it).isShutdown })
        assertTrue(a.hear(":carol!c@h PRIVMSG me :still here").any { "still here" in it })
    }

    @Test
    fun aLineTheVoiceCantSayYetWaitsForItRatherThanTheScreenReader() {
        val a = leave(on)
        // The engine fails to start, and again on its retry, then starts.
        var fails = 2
        a.h.vm.ttsSpeaker.newEngine = { c, l, _ ->
            if (fails-- > 0) { l.onInit(TextToSpeech.ERROR); TextToSpeech(c) { } } else TextToSpeech(c, l).also { a.engines += it }
        }
        assertEquals(emptyList<String>(), a.hear(":carol!c@h PRIVMSG me :psst"))
        // Not handed to the screen reader, which doesn't read for an app that isn't on screen.
        assertTrue(a.h.newSpeech().none { "psst" in it })
        // The retry fails too: one notification says so, and opens Heidrun.
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(60))
        val failed = a.h.ctx.getString(R.string.tts_background_failed)
        assertEquals(1, a.h.notifications().count { failed in it })
        val posted = shadowOf(a.h.ctx.getSystemService(android.app.NotificationManager::class.java)).allNotifications.single { n -> n.extras.getCharSequence("android.text")?.toString() == failed }
        assertEquals(MainActivity::class.java.name, shadowOf(posted.contentIntent).savedIntent.component?.className)
        // A minute on, it starts, and the message is read.
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(60))
        assertTrue(a.said().toString(), a.said().any { "psst" in it })
        // And the notification saying it couldn't goes.
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(0, a.h.notifications().count { failed in it })
    }

    private fun VmHarness.lockPhone(locked: Boolean) =
        shadowOf(ctx.getSystemService(android.app.KeyguardManager::class.java)).setKeyguardLocked(locked)

    @Test
    fun onTheLockScreenNothingIsReadUnlessAskedFor() {
        val a = leave(on)
        a.h.lockPhone(true)
        assertEquals(emptyList<String>(), a.hear(":carol!c@h PRIVMSG me :while locked"))
        assertEquals(emptyList<String>(), a.hear(":bob!b@h PRIVMSG #b :me: also locked"))
        a.h.vm.updateSettings { copy(speech = speech.copy(whileLocked = true)) }
        assertTrue(a.hear(":carol!c@h PRIVMSG me :now read").any { "now read" in it })
        // Unlocked, it's read whatever that says.
        a.h.vm.updateSettings { copy(speech = speech.copy(whileLocked = false)) }
        a.h.lockPhone(false)
        assertTrue(a.hear(":carol!c@h PRIVMSG me :unlocked").any { "unlocked" in it })
    }

    @Test
    fun onTheLockScreenAnEncryptedMessageIsReadOnlyAsWhoAndWhere() {
        val a = leave { on().copy(speech = speech.copy(inBackground = true, whileLocked = true)) }
        val h = a.h
        h.lockPhone(true)
        val before = a.said().size
        h.vm.append(h.vm.bufKey(h.netId, "carol"), "carol", "the secret plan", isPrivate = true,
            encryption = fail.terrible.dev.heidrun.crypto.E2eScheme.BLOWFISH)
        a.hear(":srv NOTICE me :settled")
        val locked = a.said().drop(before)
        val hidden = h.ctx.getString(R.string.push_encrypted)
        assertTrue(locked.toString(), locked.any { "carol" in it && hidden in it })
        assertTrue(locked.toString(), locked.none { "secret" in it })
        // A mention in a channel, as well.
        h.vm.append(h.vm.bufKey(h.netId, "#b"), "bob", "me: the channel's secret", isHighlight = true,
            encryption = fail.terrible.dev.heidrun.crypto.E2eScheme.BLOWFISH)
        a.hear(":srv NOTICE me :settled again")
        val inChannel = a.said().drop(before + locked.size)
        assertTrue(inChannel.toString(), inChannel.any { "bob" in it && "#b" in it && hidden in it })
        assertTrue(inChannel.toString(), inChannel.none { "secret" in it })
        // Unlocked, what it says is read.
        h.lockPhone(false)
        val n = a.said().size
        h.vm.append(h.vm.bufKey(h.netId, "carol"), "carol", "the open plan", isPrivate = true,
            encryption = fail.terrible.dev.heidrun.crypto.E2eScheme.BLOWFISH)
        a.hear(":srv NOTICE me :settled once more")
        assertTrue(a.said().drop(n).any { "the open plan" in it })
    }

    @Test
    fun aPrivateMessageIsReadOnceItsNotificationHasSounded() {
        val a = leave(on)
        val h = a.h
        val before = a.said().size
        h.hear(":carol!c@h PRIVMSG me :after the sound")
        // Its notification is posted, its sound playing: the voice waits.
        assertTrue(h.notifications().any { "after the sound" in it })
        assertEquals(emptyList<String>(), a.said().drop(before))
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(6))
        assertTrue(a.said().drop(before).any { "after the sound" in it })
    }

    @Test
    fun aPrivateMessageWhoseSoundIsHeldBackIsReadAtOnce() {
        val a = leave(on)
        val h = a.h
        // Longer than the test takes: the second is held back, too soon after the first.
        SoundGate.shared.settings = SoundGateSettings(alertGapMs = 600_000)
        h.hear(":carol!c@h PRIVMSG me :the first")
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(6))
        assertTrue(a.said().any { "the first" in it })
        val before = a.said().size
        h.hear(":carol!c@h PRIVMSG me :the second")
        assertTrue(h.notifications().any { "the second" in it })
        // Its notification is silent, so there's no sound to wait for.
        assertTrue(a.said().drop(before).toString(), a.said().drop(before).any { "the second" in it })
    }

    @Test
    fun withNoNotificationSoundItsReadAtOnce() {
        val a = leave { on().copy(notifyOnPrivateMessages = false) }
        val before = a.said().size
        a.h.hear(":carol!c@h PRIVMSG me :no sound")
        assertTrue(a.said().drop(before).any { "no sound" in it })
    }

    @Test
    fun aConversationOpenAsABubbleIsReadAsBefore() {
        val a = leave(on)
        a.h.vm.bubblesShowing.add(a.h.vm.bufKey(a.h.netId, "#b"))
        // In view, so read as it was, by the screen reader, every line and not only mentions.
        assertEquals(emptyList<String>(), a.hear(":bob!b@h PRIVMSG #b :in the bubble"))
        assertTrue(a.h.newSpeech().any { "in the bubble" in it })
    }

    @Test
    fun nothingIsReadDuringACall() {
        val a = leave(on)
        val audio = a.h.ctx.getSystemService(android.media.AudioManager::class.java)
        for (mode in listOf(android.media.AudioManager.MODE_RINGTONE, android.media.AudioManager.MODE_IN_CALL, android.media.AudioManager.MODE_IN_COMMUNICATION)) {
            audio.mode = mode
            assertEquals("mode $mode", emptyList<String>(), a.hear(":carol!c@h PRIVMSG me :during the call"))
        }
        audio.mode = android.media.AudioManager.MODE_NORMAL
        assertTrue(a.hear(":carol!c@h PRIVMSG me :after the call").any { "after the call" in it })
    }

    @Test
    fun doNotDisturbMutesEachBuffersChoiceAndSpeechignoreStillApply() {
        val a = leave(on)
        val h = a.h
        h.vm.setDnd(DND_UNTIL_OFF, away = false)
        assertEquals(emptyList<String>(), a.hear(":carol!c@h PRIVMSG me :during dnd"))
        h.vm.setDnd(null)
        val b = h.vm.bufKey(h.netId, "#b")
        h.vm.muteBufferUntil(b, System.currentTimeMillis() + 3_600_000L)
        h.waitFor { h.vm.isBufferMuted(b) }
        h.hear(":srv NOTICE me :settled")
        h.waitFor { h.vm.isBufferMuted(b) }
        assertEquals(emptyList<String>(), a.hear(":bob!b@h PRIVMSG #b :me: muted"))
        h.join("#c", "carl")
        val c = h.vm.bufKey(h.netId, "#c")
        h.vm.setChannelPrefs(c, h.vm.channelPrefsFor(c).copy(speech = fail.terrible.dev.heidrun.data.ChannelSpeech.OFF))
        h.waitFor { h.vm.speechChoiceFor(c) == fail.terrible.dev.heidrun.data.ChannelSpeech.OFF }
        assertEquals(emptyList<String>(), a.hear(":carl!c@h PRIVMSG #c :me: read aloud off"))
        h.vm.updateSettings { copy(speechIgnore = listOf("carol")) }
        assertEquals(emptyList<String>(), a.hear(":carol!c@h PRIVMSG me :left out"))
        // Someone else still is.
        assertTrue(a.hear(":dave!d@h PRIVMSG me :still read").any { "still read" in it })
    }
}
