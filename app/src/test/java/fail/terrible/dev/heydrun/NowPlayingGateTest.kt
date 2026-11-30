/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun

import fail.terrible.dev.heydrun.NowPlayingGate.Step
import org.junit.Assert.assertEquals
import org.junit.Test

/** When what's playing is said: after it has played a while, never twice running, not too often in one buffer. */
class NowPlayingGateTest {
    private val after = 30_000L
    private val every = 180_000L
    private val chans = listOf("#a", "#b")
    private val gate = NowPlayingGate()
    private fun at(ms: Long, key: String? = "song", playing: Boolean = true, to: List<String> = chans) =
        gate.step(key, playing, to, ms, after, every)

    @Test
    fun aTrackIsSaidOnceItHasPlayedAWhile() {
        assertEquals(Step.WaitUntil(30_000), at(0))
        // Woken early, by a pause and play or a seek, it still waits for the same moment.
        assertEquals(Step.WaitUntil(30_000), at(10_000))
        assertEquals(Step.Announce(chans), at(30_000))
        // And never again while it plays on.
        assertEquals(Step.Nothing, at(40_000))
    }

    @Test
    fun aTrackSkippedPastIsNotSaid() {
        assertEquals(Step.WaitUntil(30_000), at(0, "first"))
        // The next starts its own wait from when it began.
        assertEquals(Step.WaitUntil(40_000), at(10_000, "second"))
        assertEquals(Step.Announce(chans), at(40_000, "second"))
    }

    @Test
    fun aPauseStartsTheWaitAgain() {
        at(0)
        assertEquals(Step.Nothing, at(20_000, playing = false))
        assertEquals(Step.WaitUntil(55_000), at(25_000))
        assertEquals(Step.Nothing, at(0, key = null))
    }

    @Test
    fun theSameTrackAgainIsNotSaidTwiceRunning() {
        at(0)
        at(30_000)
        // Paused and played again, it's still the last one said.
        at(40_000, playing = false)
        at(50_000)
        assertEquals(Step.Nothing, at(90_000))
    }

    @Test
    fun eachBufferHearsAtMostOnceInItsTime() {
        at(0, "one"); assertEquals(Step.Announce(chans), at(30_000, "one"))
        at(40_000, "two")
        // Too soon after "one": said nowhere, and counted as said.
        assertEquals(Step.Announce(emptyList<String>()), at(70_000, "two"))
        at(200_000, "three")
        assertEquals(Step.Announce(chans), at(230_000, "three"))
    }

    @Test
    fun aBufferSetToAnnounceLaterHasItsOwnLimit() {
        at(0, "one"); at(30_000, "one", to = listOf("#a"))
        at(40_000, "two")
        assertEquals(Step.Announce(listOf("#b")), at(70_000, "two"))
    }

    @Test
    fun rightAwayAndEveryTrack() {
        val g = NowPlayingGate()
        assertEquals(Step.Announce(chans), g.step("one", true, chans, 0, 0, 0))
        assertEquals(Step.Announce(chans), g.step("two", true, chans, 1_000, 0, 0))
    }

    @Test
    fun aResetForgetsTheWaitingTrackButNotTheLastSaid() {
        at(0); at(30_000)
        at(40_000, "two")
        gate.reset()
        // "two" starts its wait again from now.
        assertEquals(Step.WaitUntil(80_000), at(50_000, "two"))
        // Its time comes, but each buffer still has its limit from "song".
        assertEquals(Step.Announce(emptyList<String>()), at(80_000, "two"))
        // And "song" again, after "two", is a new track to say.
        assertEquals(Step.WaitUntil(120_000), at(90_000, "song"))
    }
}
