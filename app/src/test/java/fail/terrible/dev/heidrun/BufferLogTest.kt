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
import org.junit.Assert.assertTrue
import org.junit.Test

/** One buffer's lines: a line delivered twice shows once, a line said twice shows twice, and the cap holds. */
class BufferLogTest {
    private val now = 1_000_000_000L
    private var nextId = 1L
    private fun line(at: Long, from: String?, text: String, msgId: String? = null) =
        UiMessage(id = nextId++, timeMs = at, from = from, text = text, msgId = msgId)

    private fun BufferLog.offer(m: UiMessage, origin: MessageOrigin = MessageOrigin.LIVE, cap: Int = 500) =
        insert(m, origin, cap, nowMs = now)

    private fun BufferLog.add(m: UiMessage, origin: MessageOrigin = MessageOrigin.LIVE, cap: Int = 500) =
        (offer(m, origin, cap) as BufferLog.Insert.Added).log

    private val BufferLog.texts get() = messages.map { it.text }

    @Test
    fun theSameMessageIdShowsOnce() {
        val log = BufferLog().add(line(now, "a", "hello", msgId = "m1"))
        assertTrue(log.offer(line(now, "a", "hello", msgId = "m1")) is BufferLog.Insert.Duplicate)
    }

    @Test
    fun aLineReplayedWithoutAnIdIsRecognisedByItsContent() {
        val log = BufferLog().add(line(now, "a", "hello"))
        // History brings it back a second later by the server's clock, with formatting.
        val again = log.offer(line(now + 1_000, "a", "\u0002hello\u0002"), MessageOrigin.REPLAY)
        assertTrue(again is BufferLog.Insert.Duplicate)
        // And the copy's msgid is learned, so a later delivery by id is caught too.
        val learned = again.log.offer(line(now + 1_000, "a", "\u0002hello\u0002", msgId = "m9"), MessageOrigin.REPLAY)
        assertTrue(learned is BufferLog.Insert.Duplicate)
    }

    @Test
    fun saidTwiceLiveShowsTwice() {
        val log = BufferLog().add(line(now, "a", "lol")).add(line(now, "a", "lol"))
        assertEquals(listOf("lol", "lol"), log.texts)
    }

    @Test
    fun saidTwiceInOneBlockReadBackShowsTwice() {
        // Read back from the log, or replayed in one batch, without ids: "lol" said three times
        // within two seconds, once in capitals.
        val block = listOf(line(now, "a", "lol"), line(now + 1_000, "a", "lol"), line(now + 2_000, "a", "LOL"))
        assertEquals(3, BufferLog().insertBlock(block).added)
        assertEquals(3, BufferLog().merge(block, 500, 500, growCapacity = false).added)
        // The same block delivered again, by another route, is still recognised.
        val shown = BufferLog().insertBlock(block).log
        assertEquals(0, shown.merge(block.map { it.copy(id = nextId++) }, 500, 500, growCapacity = false).added)
    }

    @Test
    fun theSameWordsFromSomeoneElseOrLaterAreNew() {
        val log = BufferLog().add(line(now, "a", "hi"))
        assertTrue(log.offer(line(now, "b", "hi"), MessageOrigin.REPLAY) is BufferLog.Insert.Added)
        assertTrue(log.offer(line(now + 60_000, "a", "hi"), MessageOrigin.REPLAY) is BufferLog.Insert.Added)
    }

    @Test
    fun theOldestGoAtTheCapAndAreForgotten() {
        var log = BufferLog()
        for (i in 1..5) log = log.add(line(now + i, "a", "line $i", msgId = "m$i"), cap = 3)
        assertEquals(listOf("line 3", "line 4", "line 5"), log.texts)
        // A trimmed line coming back isn't a duplicate of something no longer shown.
        assertTrue(log.offer(line(now + 1, "a", "line 1", msgId = "m1"), MessageOrigin.REPLAY, cap = 10) is BufferLog.Insert.Added)
    }

    @Test
    fun historyMergesInTimeOrderWithoutRepeatsAndMakesRoom() {
        var log = BufferLog()
        log = log.add(line(now - 10_000, "a", "recent", msgId = "r"), cap = 2)
        log = log.add(line(now, "a", "newest"), cap = 2)
        val older = listOf(line(now - 50_000, "b", "older"), line(now - 40_000, "b", "old"), line(now - 10_000, "a", "recent", msgId = "r"))
        val m = log.merge(older, baseCap = 2, maxExtra = 100, growCapacity = true)
        assertEquals(2, m.added)
        assertEquals(listOf("older", "old", "recent", "newest"), m.log.texts)
        assertEquals(2, m.log.extraCapacity)
    }

    @Test
    fun aPreloadDoesntGrowTheCap() {
        val log = BufferLog().add(line(now, "a", "now"), cap = 2)
        val m = log.merge(listOf(line(now - 3, "a", "x"), line(now - 2, "a", "y")), baseCap = 2, maxExtra = 100, growCapacity = false)
        assertEquals(listOf("y", "now"), m.log.texts)
    }

    @Test
    fun clearingForgetsSoAReplayShowsAgain() {
        val log = BufferLog().add(line(now, "a", "hi", msgId = "m1")).cleared()
        assertTrue(log.messages.isEmpty())
        assertTrue(log.offer(line(now, "a", "hi", msgId = "m1"), MessageOrigin.REPLAY) is BufferLog.Insert.Added)
    }

    @Test
    fun aReplacedLineKeepsItsPlace() {
        val log = BufferLog().add(line(now, "a", "one")).add(line(now + 1, "a", "two"))
        val edited = log.replaceAt(0, log.messages[0].copy(text = "one, edited"))
        assertEquals(listOf("one, edited", "two"), edited.texts)
        assertEquals(log, log.replaceAt(9, log.messages[0]))
    }

    @Test
    fun dividersTakeNoPartInMatching() {
        val log = BufferLog().add(line(now, "a", "hi")).insertDividerAt(0, line(now, null, "--- earlier ---"))
        assertEquals(listOf("--- earlier ---", "hi"), log.texts)
        assertTrue(log.offer(line(now, null, "--- earlier ---"), MessageOrigin.REPLAY) is BufferLog.Insert.Added)
    }

    @Test
    fun twoMessagesWithTheSameWordsButTheirOwnIdsBothShow() {
        // "lol" said twice, replayed: each has its own msgid, so they're two messages.
        val log = BufferLog().add(line(now, "a", "lol", msgId = "m1"), MessageOrigin.REPLAY)
        assertTrue(log.offer(line(now + 2_000, "a", "lol", msgId = "m2"), MessageOrigin.REPLAY) is BufferLog.Insert.Added)
        // Within one page too.
        val m = BufferLog().merge(listOf(line(now, "a", "lol", msgId = "m1"), line(now + 2_000, "a", "lol", msgId = "m2")), baseCap = 10, maxExtra = 100, growCapacity = false)
        assertEquals(2, m.log.messages.size)
        // A copy with no msgid, as from a log, is still taken to be the same message.
        val logged = BufferLog().add(line(now, "a", "lol"), MessageOrigin.REPLAY)
        assertTrue(logged.offer(line(now + 1_000, "a", "lol", msgId = "m1"), MessageOrigin.REPLAY) is BufferLog.Insert.Duplicate)
    }
}
