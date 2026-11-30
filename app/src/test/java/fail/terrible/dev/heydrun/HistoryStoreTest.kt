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

import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heydrun.crypto.E2eScheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The history kept on the phone: what's kept, kept once, read back as shown, paged and forgotten. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HistoryStoreTest {
    private val store = HistoryStore(ApplicationProvider.getApplicationContext(), name = null)
    private var ids = 0L
    private val next = { ++ids }
    private val t0 = 1_700_000_000_000L

    @After fun close() = store.close()

    private fun line(sec: Int, from: String?, text: String, msgId: String? = null) =
        UiMessage(id = 0, timeMs = t0 + sec * 1000L, from = from, text = text, msgId = msgId)

    private fun texts(buffer: String = "#c", net: String = "n1", limit: Int = 50, before: Long? = null) =
        store.lines(net, buffer, limit, next, before).map { it.text }

    @Test
    fun linesComeBackOldestFirstAsShown() {
        store.add("n1", "#c", line(1, "alice", "hi", "a1").copy(isAction = true, replyToMsgId = "p", encryption = E2eScheme.entries.first(), fromBot = true, relayedBy = "bridge"))
        store.add("n1", "#c", line(2, null, "bob has joined").copy(presence = Presence.JOIN))
        val back = store.lines("n1", "#c", 50, next)
        assertEquals(listOf("hi", "bob has joined"), back.map { it.text })
        val first = back[0]
        assertEquals("alice", first.from)
        assertEquals("a1", first.msgId)
        assertEquals(t0 + 1000, first.timeMs)
        assertTrue(first.isAction && first.fromBot && first.fromLog)
        assertEquals("p", first.replyToMsgId)
        assertEquals(E2eScheme.entries.first(), first.encryption)
        assertEquals("bridge", first.relayedBy)
        assertEquals(Presence.JOIN, back[1].presence)
        assertEquals(null, back[1].from)
    }

    @Test
    fun aLineIsKeptOnceWhicheverWayItArrives() {
        assertTrue(store.add("n1", "#c", line(1, "alice", "hi", "a1")))
        assertFalse(store.add("n1", "#c", line(1, "alice", "hi", "a1")))
        assertTrue(store.add("n1", "#c", line(5, "bob", "yo")))
        assertFalse(store.add("n1", "#c", line(6, "bob", "yo")))
        assertEquals(listOf("hi", "yo"), texts())
    }

    @Test
    fun aCopyWithoutAnIdTakesItsIdWhenReplayed() {
        store.add("n1", "#c", line(10, "me", "sent"), skewMs = HistoryStore.OWN_SKEW_MS)
        assertFalse(store.add("n1", "#c", line(40, "me", "sent", "s1"), skewMs = HistoryStore.OWN_SKEW_MS))
        assertFalse(store.add("n1", "#c", line(40, "me", "sent", "s1")))
        assertEquals(listOf("s1"), store.lines("n1", "#c", 50, next).map { it.msgId })
    }

    @Test
    fun aDeletedMessageKeepsOnlyItsNotice() {
        store.add("n1", "#c", line(1, "alice", "oops", "a1").copy(replyToMsgId = "p"))
        assertTrue(store.replaceText("n1", "#C", "a1", "alice deleted a message"))
        val back = store.lines("n1", "#c", 50, next).single()
        assertEquals("alice deleted a message", back.text)
        assertEquals(null, back.from)
        assertEquals(null, back.replyToMsgId)
        assertFalse(store.replaceText("n1", "#c", "nope", "x"))
    }

    @Test
    fun theSameWordsAgainLaterAreANewLine() {
        store.add("n1", "#c", line(1, "bob", "lol"))
        store.add("n1", "#c", line(60, "bob", "lol"))
        assertEquals(listOf("lol", "lol"), texts())
    }

    @Test
    fun buffersAndNetworksAreKeptApartAndNamesIgnoreCase() {
        store.add("n1", "#Chan", line(1, "a", "one"))
        store.add("n1", "#other", line(2, "a", "two"))
        store.add("n2", "#chan", line(3, "a", "three"))
        assertEquals(listOf("one"), texts("#chan"))
        assertEquals(listOf("three"), texts("#CHAN", net = "n2"))
    }

    @Test
    fun pagesGoBackFromTheNewest() {
        for (i in 1..10) store.add("n1", "#c", line(i, "a", "m$i"))
        assertEquals(listOf("m8", "m9", "m10"), texts(limit = 3))
        assertEquals(listOf("m5", "m6", "m7"), texts(limit = 3, before = t0 + 8000))
        assertEquals(listOf("m1"), texts(limit = 3, before = t0 + 2000))
        assertEquals(emptyList<String>(), texts(limit = 3, before = t0 + 1000))
    }

    @Test
    fun oldLinesAndWholeNetworksCanBeForgotten() {
        val day = 24L * 60 * 60 * 1000
        store.add("n1", "#c", line(0, "a", "old"))
        store.add("n1", "#c", UiMessage(id = 0, timeMs = t0 + 20 * day, from = "a", text = "new"))
        store.add("n2", "#c", line(0, "a", "elsewhere"))
        assertEquals(0, store.forgetOlderThan(0, nowMs = t0 + 21 * day))
        assertEquals(2, store.forgetOlderThan(14, nowMs = t0 + 21 * day))
        assertEquals(listOf("new"), texts())
        store.forget("n1")
        assertEquals(0L, store.count())
    }

    @Test
    fun searchFindsWordsInAnyCaseNewestFirst() {
        store.add("n1", "#c", line(1, "a", "Hello there"))
        store.add("n1", "#d", line(2, "b", "well HELLO"))
        store.add("n1", "#d", line(3, "b", "100% sure_thing"))
        store.add("n1", "#d", line(4, "b", "Ünïcode Straße"))
        assertEquals(listOf("well HELLO", "Hello there"), store.search("hello", 50, next).map { it.line.text })
        assertEquals(listOf("#d"), store.search("hello", 50, next, buffer = "#D").map { it.buffer })
        assertEquals(listOf("100% sure_thing"), store.search("0% s", 50, next).map { it.line.text })
        assertEquals(emptyList<String>(), store.search("x_t", 50, next).map { it.line.text })
        assertEquals(listOf("Ünïcode Straße"), store.search("straße", 50, next).map { it.line.text })
    }
}
