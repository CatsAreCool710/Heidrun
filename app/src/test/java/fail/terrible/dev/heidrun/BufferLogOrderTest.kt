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
import org.junit.Test

/** Where live and replayed lines land when the server's clock and the phone's disagree. */
class BufferLogOrderTest {

    private fun line(id: Long, at: Long, from: String, text: String) = UiMessage(id = id, timeMs = at, from = from, text = text)

    private fun BufferLog.add(m: UiMessage, origin: MessageOrigin, now: Long): BufferLog =
        (insert(m, origin, cap = 500, nowMs = now) as BufferLog.Insert.Added).log

    @Test
    fun repliesStampedByASlowServerStayBelowWhatWeSent() {
        val now = 1_000_000_000L
        // Ours, stamped by the phone; replies stamped by a server 50 seconds behind, arriving after.
        var log = BufferLog()
            .add(line(1, now, "me", "Testing."), MessageOrigin.LIVE, now)
            .add(line(2, now - 48_000, "dan", "untesting"), MessageOrigin.LIVE, now + 2_000)
            .add(line(3, now - 40_000, "dan", "hugs"), MessageOrigin.LIVE, now + 10_000)
        log = log.add(line(4, now + 15_000, "me", "Again."), MessageOrigin.LIVE, now + 15_000)
        log = log.add(line(5, now - 30_000, "dan", "good"), MessageOrigin.LIVE, now + 20_000)
        assertEquals(listOf("Testing.", "untesting", "hugs", "Again.", "good"), log.messages.map { it.text })
    }

    @Test
    fun replayedLinesStillGoInTimeOrder() {
        val now = 1_000_000_000L
        val log = BufferLog()
            .add(line(1, now - 60_000, "a", "first"), MessageOrigin.LIVE, now - 60_000)
            .add(line(2, now, "a", "third"), MessageOrigin.LIVE, now)
            .add(line(3, now - 30_000, "b", "second"), MessageOrigin.REPLAY, now + 1_000)
        assertEquals(listOf("first", "second", "third"), log.messages.map { it.text })
    }

    @Test
    fun aLiveLineFromLongAgoIsPlacedByItsTime() {
        val now = 1_000_000_000L
        val log = BufferLog()
            .add(line(1, now - 3_600_000, "a", "an hour ago"), MessageOrigin.LIVE, now - 3_600_000)
            .add(line(2, now, "a", "now"), MessageOrigin.LIVE, now)
            .add(line(3, now - 1_800_000, "b", "half an hour ago"), MessageOrigin.LIVE, now + 1_000)
        assertEquals(listOf("an hour ago", "half an hour ago", "now"), log.messages.map { it.text })
    }
}
