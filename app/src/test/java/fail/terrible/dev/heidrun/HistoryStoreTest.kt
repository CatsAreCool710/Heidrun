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

import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.crypto.E2eScheme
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
        store.add("n1", "#c", line(1, "alice", "hi", "a1").copy(isAction = true, replyToMsgId = "p", encryption = E2eScheme.entries.first(), fromBot = true, relayedBy = "bridge", channelContext = "#d"))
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
        assertEquals("#d", first.channelContext)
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
    fun anEchoGivesTheKeptLineItsIdAndTime() {
        val sent = line(10, "me", "sent")
        store.add("n1", "#c", sent, skewMs = HistoryStore.OWN_SKEW_MS)
        store.echoed("n1", "#C", sent, "s1", sent.timeMs - 6_000)
        // An id that's kept already isn't given to another line, but the time is.
        val again = line(20, "me", "again")
        store.add("n1", "#c", again, skewMs = HistoryStore.OWN_SKEW_MS)
        store.echoed("n1", "#c", again, "s1", again.timeMs - 6_000)
        assertEquals(listOf("s1" to sent.timeMs - 6_000, null to again.timeMs - 6_000),
            store.lines("n1", "#c", 10, { 0L }).map { it.msgId to it.timeMs })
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
        store.add("n1", "#c", line(2, "bob", "me: hi", "a2").copy(isMention = true))
        assertTrue(store.replaceText("n1", "#C", "a1", "alice deleted a message"))
        assertTrue(store.replaceText("n1", "#c", "a2", "bob deleted a message"))
        assertEquals(emptyList<String>(), store.mentions(5, next).map { it.line.text })
        val back = store.lines("n1", "#c", 50, next).first()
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
    fun eventsCanGoSoonerAndBeLeftOutOfScrollback() {
        val day = 24L * 60 * 60 * 1000
        store.add("n1", "#c", line(0, null, "bob has joined"), event = true)
        store.add("n1", "#c", line(1, "bob", "hi"))
        store.add("n1", "#c", UiMessage(id = 0, timeMs = t0 + 5 * day, from = null, text = "eve has joined"), event = true)
        assertEquals(listOf("hi", "eve has joined"), store.lines("n1", "#c", 50, next, messagesOnly = false).drop(1).map { it.text })
        assertEquals(listOf("hi"), store.lines("n1", "#c", 50, next, messagesOnly = true).map { it.text })
        assertEquals(1, store.forgetEventsOlderThan(3, nowMs = t0 + 6 * day))
        assertEquals(listOf("hi", "eve has joined"), texts())
    }

    @Test
    fun linesFromAMomentAndAroundOne() {
        for (i in 1..10) store.add("n1", "#c", line(i, "a", "m$i"))
        assertEquals(listOf("m4", "m5", "m6"), store.lines("n1", "#c", 3, next, fromMs = t0 + 4000).map { it.text })
        assertEquals(listOf("m3", "m4", "m5", "m6"), store.around("n1", "#c", t0 + 5000, 2, 2, next).map { it.text })
        assertEquals(t0 + 1000, store.oldest("n1", "#c"))
        assertEquals(null, store.oldest("n1", "#none"))
    }

    @Test
    fun mentionsCanBeTakenOffOneByOneOrAll() {
        store.add("n1", "#c", line(1, "bob", "me: one", "m1").copy(isMention = true))
        store.add("n1", "#c", line(2, "bob", "me: two").copy(isMention = true))
        store.add("n1", "#d", line(3, "eve", "me: three").copy(isMention = true))
        store.unmarkMentions("n1", "#c", msgId = "m1")
        store.unmarkMentions("n1", "#c", sender = "bob", timeMs = t0 + 2000, text = "me: two")
        assertEquals(listOf("me: three"), store.mentions(10, next).map { it.line.text })
        store.unmarkMentions()
        assertEquals(emptyList<String>(), store.mentions(10, next))
    }

    @Test
    fun mentionsAreFoundNewestFirst() {
        store.add("n1", "#c", line(1, "bob", "me: hi").copy(isMention = true))
        store.add("n1", "#c", line(2, "bob", "nothing"))
        store.add("n2", "#d", line(3, "eve", "hey me").copy(isMention = true))
        val found = store.mentions(10, next)
        assertEquals(listOf("hey me", "me: hi"), found.map { it.line.text })
        assertTrue(found.all { it.line.isMention })
        assertEquals("#d", found[0].buffer)
    }

    @Test
    fun reactionsAreKeptAndFollowChanges() {
        store.add("n1", "#c", line(1, "bob", "nice", "b1").copy(reactions = mapOf("👍" to setOf("eve"))))
        assertEquals(mapOf("👍" to setOf("eve")), store.lines("n1", "#c", 5, next).single().reactions)
        store.setReactions("n1", "#c", "b1", mapOf("👍" to setOf("eve", "me"), "lol" to setOf("dan")))
        assertEquals(mapOf("👍" to setOf("eve", "me"), "lol" to setOf("dan")), store.lines("n1", "#c", 5, next).single().reactions)
        store.setReactions("n1", "#c", "b1", emptyMap())
        assertEquals(emptyMap<String, Set<String>>(), store.lines("n1", "#c", 5, next).single().reactions)
    }

    @Test
    fun forgettingGivesTheSpaceBack() {
        val words = "x".repeat(400)
        for (i in 1..300) store.add("n1", "#c", line(i, "a", "$i $words"))
        for (i in 1..30) store.add("n2", "#c", line(i, "a", "$i $words"))
        val full = store.usedBytes()
        store.forget("n1")
        assertTrue("${store.usedBytes()} of $full", store.usedBytes() <= full / 2)
        // And lines past their days, as a tidy forgets them.
        val day = 24L * 60 * 60 * 1000
        for (i in 1..300) store.add("n1", "#c", line(i, "a", "$i $words"))
        val again = store.usedBytes()
        store.tidy(HistoryPolicy(days = 1, eventsSooner = false, eventDays = 0, maxMb = 0), nowMs = t0 + 2 * day)
        assertTrue("${store.usedBytes()} of $again", store.usedBytes() <= again / 2)
    }

    @Test
    fun aSizeLimitForgetsTheOldestEventsFirst() {
        val words = "x".repeat(400)
        for (i in 1..300) store.add("n1", "#c", line(i, if (i % 2 == 0) null else "a", "$i $words"), event = i % 2 == 0)
        val full = store.usedBytes()
        assertTrue(store.trimTo(full / 2, eventsFirst = true) > 0)
        assertTrue("${store.usedBytes()} of $full", store.usedBytes() <= full * 6 / 10)
        val left = store.lines("n1", "#c", 500, next)
        // The events went before any message did.
        assertTrue(left.count { it.from == null } < left.count { it.from != null })
        assertEquals(0, store.trimTo(0))
    }

    @Test
    fun everyConversationAndEveryLineInOrder() {
        for (i in 1..1200) store.add("n1", "#c", line(i, "a", "m$i"))
        store.add("n2", "#d", line(1, "a", "x"))
        assertEquals(listOf("n1" to "#c", "n2" to "#d"), store.conversations())
        val seen = ArrayList<String>()
        store.forEachLine("n1", "#c", next) { seen += it.text }
        assertEquals((1..1200).map { "m$it" }, seen)
    }

    @Test
    fun tidyAppliesEveryLimit() {
        val day = 24L * 60 * 60 * 1000
        store.add("n1", "#c", line(0, "a", "ancient"))
        store.add("n1", "#c", UiMessage(id = 0, timeMs = t0 + 50 * day, from = null, text = "old join"), event = true)
        store.add("n1", "#c", UiMessage(id = 0, timeMs = t0 + 50 * day, from = "a", text = "old words"))
        store.add("n1", "#c", UiMessage(id = 0, timeMs = t0 + 59 * day, from = "a", text = "new"))
        // Events sooner off: only the days apply.
        store.tidy(HistoryPolicy(days = 30, eventsSooner = false, eventDays = 7, maxMb = 0), nowMs = t0 + 60 * day)
        assertEquals(listOf("old join", "old words", "new"), texts())
        store.tidy(HistoryPolicy(days = 30, eventsSooner = true, eventDays = 7, maxMb = 0), nowMs = t0 + 60 * day)
        assertEquals(listOf("old words", "new"), texts())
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
        // Letters beyond English in another case too.
        store.add("n1", "#d", line(5, "b", "Привет всем"))
        assertEquals(listOf("Привет всем"), store.search("привет", 50, next).map { it.line.text })
        assertEquals(listOf("Ünïcode Straße"), store.search("ünïcode", 50, next).map { it.line.text })
    }

    @Test
    fun aLineTypedAgainIsKeptAgain() {
        val own = HistoryStore.OWN_SKEW_MS
        // Typed, then echoed by the server with its id; and the same words typed again.
        assertTrue(store.add("n1", "#c", line(10, "me", "lol"), skewMs = own, fresh = true))
        assertFalse(store.add("n1", "#c", line(11, "me", "lol", "a1"), skewMs = own))
        assertTrue(store.add("n1", "#c", line(20, "me", "lol"), skewMs = own, fresh = true))
        assertFalse(store.add("n1", "#c", line(21, "me", "lol", "a2"), skewMs = own))
        assertEquals(listOf("lol", "lol"), texts())
    }
}
