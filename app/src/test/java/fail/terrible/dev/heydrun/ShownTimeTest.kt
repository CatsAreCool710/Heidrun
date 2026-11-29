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

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which time a line shows: when it arrived, as irssi has it, or the server's, as Textual does. */
class ShownTimeTest {

    private val serverSlow = UiMessage(id = 1, timeMs = 1_000_000L, from = "dan", text = "hi", arrivedMs = 1_100_000L)
    private val ours = UiMessage(id = 2, timeMs = 1_100_500L, from = "me", text = "hello", echoedMs = 1_000_600L)
    private val replayed = UiMessage(id = 3, timeMs = 900_000L, from = "dan", text = "earlier")

    @Test
    fun byDefaultLiveLinesShowWhenTheyArrived() {
        assertEquals(1_100_000L, serverSlow.shownTimeMs(serverTime = false))
        assertEquals(1_100_500L, ours.shownTimeMs(serverTime = false))
    }

    @Test
    fun theServersTimeIsShownForEveryLineYoursFromItsEcho() {
        assertEquals(1_000_000L, serverSlow.shownTimeMs(serverTime = true))
        assertEquals(1_000_600L, ours.shownTimeMs(serverTime = true))
    }

    @Test
    fun replayedLinesShowTheServersTimeEitherWay() {
        assertEquals(900_000L, replayed.shownTimeMs(serverTime = false))
        assertEquals(900_000L, replayed.shownTimeMs(serverTime = true))
    }
}
