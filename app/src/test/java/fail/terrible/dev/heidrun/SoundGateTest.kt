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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sound gate's rules, on a clock the test moves. */
class SoundGateTest {
    private var now = 1_000_000L
    private val gate = SoundGate { now }

    private fun at(ms: Long) { now = 1_000_000L + ms }

    /** Whether a message or event sound at [ms] sounds. */
    private fun soundAt(ms: Long): Boolean { at(ms); return gate.sound().sound }

    /** Whether a mention at [ms], [ageMs] old, sounds. */
    private fun alertAt(ms: Long, ageMs: Long? = null): Boolean { at(ms); return gate.alert(ageMs).sound }

    private val old = 5 * 60_000L

    /** What was agreed, and what every other test here runs with unless it says otherwise. */
    @Test
    fun theDefaultsAreAsAgreed() {
        val d = SoundGateSettings()
        assertTrue(d.enabled)
        assertEquals(250L, d.soundGapMs)
        assertEquals(250L, d.alertGapMs)
        assertTrue(d.quietFloods)
        assertEquals(8, d.floodCount)
        assertEquals(10_000L, d.floodWindowMs)
        assertEquals(3_000L, d.floodLullMs)
        assertEquals(CatchUpSound.ONE, d.catchUp)
        assertEquals(2 * 60_000L, d.catchUpAgeMs)
        assertTrue(d.importantAlways)
        // Settings start the same, so a new install and one from before the settings behave alike.
        assertEquals(d, SoundChoices().gate)
        assertEquals(d, gate.settings)
    }

    @Test
    fun withTheLimitOffEverythingSounds() {
        gate.settings = SoundGateSettings(enabled = false)
        assertTrue((0..20).all { soundAt(it.toLong()) })
        assertTrue((0..20).all { alertAt(100L + it) })
        assertTrue((0..20).all { alertAt(200L + it, ageMs = old) })
        assertEquals(0, gate.heldBack)
    }

    @Test
    fun whenCatchingUpStartsAndAFloodsLengthAndLullAreSet() {
        gate.settings = SoundGateSettings(catchUpAgeMs = 10 * 60_000L)
        assertTrue(alertAt(0, ageMs = old))
        assertTrue(alertAt(300, ageMs = old))
        gate.reset()
        // Three within 3 seconds; once those are past, the next sounds.
        gate.settings = SoundGateSettings(floodCount = 3, floodWindowMs = 3_000L)
        assertTrue(alertAt(0))
        assertTrue(alertAt(300))
        assertTrue(alertAt(600))
        assertTrue(alertAt(3_700))
        gate.reset()
        // Quiet until a lull of a second.
        gate.settings = SoundGateSettings(floodCount = 3, floodLullMs = 1_000L)
        assertTrue(alertAt(0))
        assertTrue(alertAt(300))
        assertTrue(alertAt(600))
        assertFalse(alertAt(900))
        assertFalse(alertAt(1_800))
        assertTrue(alertAt(2_900))
    }

    @Test
    fun messageAndEventSoundsAreSpacedOut() {
        assertTrue(soundAt(0))
        assertFalse(soundAt(100))
        // From the last that sounded, not the last held back.
        assertFalse(soundAt(240))
        assertTrue(soundAt(250))
        at(260)
        assertEquals(SoundGate.TOO_SOON, gate.sound().why)
    }

    @Test
    fun withNoGapEverySoundSounds() {
        gate.settings = SoundGateSettings(soundGapMs = 0, alertGapMs = 0, quietFloods = false)
        assertTrue((0..20).all { soundAt(it.toLong()) })
        assertTrue((0..20).all { alertAt(it.toLong()) })
    }

    @Test
    fun mentionsHaveAGapOfTheirOwn() {
        assertTrue(soundAt(0))
        // A join just played doesn't hold a mention back.
        assertTrue(alertAt(10))
        assertFalse(alertAt(20))
        // Nor a mention a join.
        assertTrue(soundAt(300))
        gate.settings = SoundGateSettings(alertGapMs = 1_000)
        assertFalse(alertAt(900))
        assertTrue(alertAt(1_010))
    }

    @Test
    fun eightSoundInTenSecondsAndThreeQuietSecondsBringSoundBack() {
        // A lively private conversation, one every second and a half: none is held back.
        assertTrue((0..20).all { alertAt(it * 1_500L) })
        gate.reset()
        // Many at once: eight sound, and the rest are quiet while they keep coming.
        assertTrue((0..7).all { alertAt(it * 300L) })
        assertFalse(alertAt(2_400))
        assertTrue((1..20).none { alertAt(2_400L + it * 2_900L) })
        // Three seconds with none: it sounds again.
        assertTrue(alertAt(2_400L + 20 * 2_900L + 3_000L))
    }

    @Test
    fun aFloodOfMentionsGoesQuietUntilALull() {
        gate.settings = SoundGateSettings(floodCount = 3, floodLullMs = 5_000L)
        assertTrue(alertAt(0))
        assertTrue(alertAt(300))
        assertTrue(alertAt(600))
        at(900)
        assertEquals(SoundGate.FLOOD, gate.alert().why)
        // Mentions still coming hold it quiet, past the ten seconds.
        assertFalse(alertAt(4_000))
        assertFalse(alertAt(8_500))
        assertFalse(alertAt(13_000))
        // Five seconds with none: it sounds again.
        assertTrue(alertAt(18_000))
    }

    @Test
    fun afterALullMentionsCountAfresh() {
        gate.settings = SoundGateSettings(floodCount = 3, floodLullMs = 5_000L)
        assertTrue(alertAt(0))
        assertTrue(alertAt(300))
        assertTrue(alertAt(600))
        assertFalse(alertAt(900))
        // A lull well within ten seconds of the three that sounded.
        assertTrue(alertAt(5_900))
        assertTrue(alertAt(6_200))
        assertTrue(alertAt(6_500))
        assertFalse(alertAt(6_800))
    }

    @Test
    fun aFloodsSizeIsSetAndItCanBeLeftToSound() {
        gate.settings = SoundGateSettings(floodCount = 1)
        assertTrue(alertAt(0))
        assertFalse(alertAt(300))
        // Three in ten seconds, not three ever.
        gate.reset()
        gate.settings = SoundGateSettings(floodCount = 3)
        assertTrue(alertAt(0))
        assertTrue(alertAt(300))
        assertTrue(alertAt(5_000))
        assertTrue(alertAt(10_400))
        gate.settings = SoundGateSettings(quietFloods = false)
        assertTrue((1..10).all { alertAt(11_000L + it * 300) })
    }

    @Test
    fun catchingUpSoundsOnceWhileWhatsSaidNowStillSounds() {
        assertTrue(alertAt(0, ageMs = old))
        at(400)
        assertEquals(SoundGate.CATCHING_UP, gate.alert(old).why)
        // Said just now: it sounds.
        assertTrue(alertAt(800, ageMs = 1_000))
        assertFalse(alertAt(1_200, ageMs = old))
        // No server time: taken as said now.
        assertTrue(alertAt(1_600, ageMs = null))
        // More catching up, each within the half minute of the last, stays quiet.
        assertFalse(alertAt(25_000, ageMs = old))
        assertFalse(alertAt(50_000, ageMs = old))
        // Half a minute with none: the next catch-up sounds again.
        assertTrue(alertAt(80_000, ageMs = old))
    }

    @Test
    fun twoMinutesOldIsStillNew() {
        assertTrue(alertAt(0, ageMs = SoundGateSettings().catchUpAgeMs))
        assertTrue(alertAt(300, ageMs = SoundGateSettings().catchUpAgeMs))
        assertTrue(alertAt(600, ageMs = SoundGateSettings().catchUpAgeMs + 1))
        assertFalse(alertAt(900, ageMs = SoundGateSettings().catchUpAgeMs + 1))
    }

    @Test
    fun catchingUpCanBeSilentOrSoundForEveryMessage() {
        gate.settings = SoundGateSettings(catchUp = CatchUpSound.NONE)
        assertFalse(alertAt(0, ageMs = old))
        assertTrue(alertAt(300))
        gate.reset()
        gate.settings = SoundGateSettings(catchUp = CatchUpSound.EVERY, floodCount = 3)
        assertTrue(alertAt(0, ageMs = old))
        assertTrue(alertAt(300, ageMs = old))
        // The flood limit still applies.
        assertTrue(alertAt(600, ageMs = old))
        assertFalse(alertAt(900, ageMs = old))
    }

    @Test
    fun soundAndVibrationGoTogether() {
        at(0)
        assertEquals(SoundGate.PLAY, gate.alert())
        at(10)
        val held = gate.alert()
        assertFalse(held.sound)
        assertFalse(held.vibrate)
    }

    @Test
    fun whatsHeldBackIsCountedAndAPeekChangesNothing() {
        assertTrue(alertAt(0))
        at(10)
        assertFalse(gate.alert(peek = true).sound)
        assertEquals(0, gate.heldBack)
        at(300)
        // Only looked at: it would sound, and it still does.
        assertTrue(gate.alert(peek = true).sound)
        assertTrue(gate.alert().sound)
        assertFalse(alertAt(310))
        assertTrue(soundAt(320))
        assertFalse(soundAt(330))
        assertEquals(2, gate.heldBack)
        gate.reset()
        assertEquals(0, gate.heldBack)
    }

    @Test
    fun importantEventsPlayHoweverSoonAndWhatsSaidAfterWaits() {
        val important = listOf(
            AppSound.IDENTIFIED, AppSound.IDENTIFY_FAILED, AppSound.ENCRYPTED, AppSound.UNENCRYPTED,
            AppSound.DCC_DONE, AppSound.DCC_FAILED, AppSound.KICKED, AppSound.BANNED, AppSound.LOCKED,
            AppSound.CONNECT_FAILED, AppSound.SEND_FAILED,
        )
        for (s in important) assertEquals(s.name, SoundGate.Kind.IMPORTANT, SoundGate.kindOf(s))
        for (s in listOf(AppSound.IDENTIFY, AppSound.DCC_OFFER, AppSound.JOIN, AppSound.MESSAGE)) assertEquals(SoundGate.Kind.SOUND, SoundGate.kindOf(s))
        // NickServ asks, and says you're identified a moment later: both sound.
        at(0)
        assertTrue(gate.forSound(AppSound.IDENTIFY).sound)
        at(50)
        assertTrue(gate.forSound(AppSound.IDENTIFIED).sound)
        at(60)
        assertTrue(gate.forSound(AppSound.ENCRYPTED).sound)
        // A join just after one waits its turn, so it doesn't play over it.
        at(100)
        assertFalse(gate.forSound(AppSound.JOIN).sound)
        at(320)
        assertTrue(gate.forSound(AppSound.JOIN).sound)
        // Off, they wait like the rest.
        gate.settings = SoundGateSettings(importantAlways = false)
        at(330)
        assertFalse(gate.forSound(AppSound.BANNED).sound)
        at(600)
        assertTrue(gate.forSound(AppSound.BANNED).sound)
    }

    @Test
    fun yourOwnSoundsAndConnectionsArentLimited() {
        for (s in listOf(AppSound.OWN_MESSAGE, AppSound.OWN_ACTION, AppSound.OWN_NOTICE, AppSound.OWN_PRIVATE,
            AppSound.OWN_KICK, AppSound.OWN_REACTION, AppSound.CONNECTED, AppSound.DISCONNECTED, AppSound.REACTED,
            AppSound.BUFFER_OPENED, AppSound.BUFFER_CLOSED, AppSound.SWITCHED, AppSound.COPIED, AppSound.EDGE,
            AppSound.COMMAND_FAILED, AppSound.UPLOAD_DONE)) {
            assertNull(s.name, SoundGate.kindOf(s))
        }
        for (s in listOf(AppSound.MENTION, AppSound.HIGHLIGHT_WORD, AppSound.PRIVATE, AppSound.REMINDER)) assertEquals(SoundGate.Kind.ALERT, SoundGate.kindOf(s))
        assertEquals(SoundGate.Kind.SOUND, SoundGate.kindOf(AppSound.JOIN))
        at(0)
        assertTrue((1..10).all { gate.forSound(AppSound.OWN_MESSAGE).sound })
        assertTrue(gate.forSound(AppSound.JOIN).sound)
        assertFalse(gate.forSound(AppSound.MESSAGE).sound)
        assertTrue(gate.forSound(AppSound.PRIVATE).sound)
        assertFalse(gate.forSound(AppSound.MENTION).sound)
    }

    @Test
    fun aClockStartedAgainStartsTheGateAgain() {
        assertTrue(alertAt(5_000))
        // Only a test's clock goes back; then nothing held from before.
        assertTrue(alertAt(0))
    }
}
