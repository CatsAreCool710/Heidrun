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

package fail.terrible.dev.heidrun.script.cap

import fail.terrible.dev.heidrun.crypto.AgeIdent
import fail.terrible.dev.heidrun.crypto.AgeIdentity
import fail.terrible.dev.heidrun.crypto.AgeStore
import fail.terrible.dev.heidrun.crypto.BouncyCastleAgePrimitives
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * +AGE between people, through their bridges, over an in-memory IRC network: a line to a nick
 * reaches that person, a line to a channel its other members. Every line is kept, so the tests can
 * check nothing readable goes out.
 */
class AgeScriptBridgeTest {
    private val p = BouncyCastleAgePrimitives()

    private inner class Net {
        val people = LinkedHashMap<String, Person>()
        val members = HashMap<String, LinkedHashSet<String>>()
        private val queue = ArrayDeque<Triple<String, String, String>>()
        val wire = mutableListOf<String>()

        fun person(nick: String) = Person(this, nick).also { people[nick] = it }

        fun send(from: String, target: String, line: String) { wire += line; queue.addLast(Triple(from, target, line)) }

        fun join(nick: String, channel: String) {
            val here = members.getOrPut(channel) { LinkedHashSet() }
            for (m in here) people.getValue(m).bridge.onMemberJoined(channel, nick)
            here += nick
        }

        fun part(nick: String, channel: String) {
            members[channel]?.remove(nick)
            for (m in members[channel].orEmpty()) people.getValue(m).bridge.onMemberLeft(channel, nick)
        }

        /** Delivers lines until none are left. */
        fun pump() {
            var n = 0
            while (queue.isNotEmpty()) {
                check(++n < 10_000) { "the bridges never went quiet" }
                val (from, target, line) = queue.removeFirst()
                if (target.startsWith("#")) {
                    for (m in members[target].orEmpty()) if (m != from) people.getValue(m).bridge.onAgeLine(target, from, line)
                } else {
                    people[target]?.bridge?.onAgeLine(from, from, line)
                }
            }
        }
    }

    private inner class Person(net: Net, val nick: String) {
        val id = AgeIdentity.generate(p)
        val store = AgeStore(p)
        /** What they were shown, as "where from: text". */
        val heard = mutableListOf<String>()
        val flushed = mutableListOf<String>()
        val interest = mutableListOf<String>()
        val conflicts = mutableListOf<String>()
        val bridge = AgeScriptBridge(
            p, id, store,
            sendPrivmsg = { target, line -> net.send(nick, target, line) },
            raiseSignal = { _, _, _ -> },
            myNick = { nick },
            deliverChat = { where, from, text -> heard += "$where $from: $text" },
            onPmFlushed = { flushed += it },
            onPmInterest = { interest += it },
            onIdentConflict = { _, who, _, _ -> conflicts += who },
        )
    }

    // ---- private messages ----

    @Test
    fun aPrivateConversationIsEncryptedBothWays() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob")
        alice.bridge.enablePm("bob"); net.pump()
        bob.bridge.enablePm("alice"); net.pump()
        assertTrue(alice.bridge.pmReady("bob") && bob.bridge.pmReady("alice"))
        assertEquals(AgeScriptBridge.PmSend.SENT, alice.bridge.sendOrHoldPm("bob", "the secret word is pineapple")); net.pump()
        assertEquals(AgeScriptBridge.PmSend.SENT, bob.bridge.sendOrHoldPm("alice", "got it")); net.pump()
        assertEquals(listOf("alice alice: the secret word is pineapple"), bob.heard)
        assertEquals(listOf("bob bob: got it"), alice.heard)
        assertTrue(net.wire.none { "pineapple" in it || "got it" in it })
    }

    @Test
    fun thePeerIsAskedWhenOnlyOneSideTurnedItOn() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob")
        alice.bridge.enablePm("bob"); net.pump()
        assertEquals(listOf("alice"), bob.interest)
        assertFalse(alice.bridge.pmReady("bob"))
    }

    @Test
    fun messagesWaitForTheSessionThenGo() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob")
        alice.bridge.enablePm("bob"); net.pump()
        assertEquals(AgeScriptBridge.PmSend.HELD, alice.bridge.sendOrHoldPm("bob", "waiting")); net.pump()
        assertTrue(bob.heard.isEmpty())
        bob.bridge.enablePm("alice"); net.pump()
        assertEquals(listOf("alice alice: waiting"), bob.heard)
        assertEquals(listOf("bob"), alice.flushed)
    }

    @Test
    fun withoutAPeerSessionHeldMessagesGoUnreadableToThem() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob")
        alice.bridge.enablePm("bob"); net.pump()
        alice.bridge.sendOrHoldPm("bob", "only I can read this")
        alice.bridge.flushPmOutboxSelfKey("bob"); net.pump()
        assertTrue(net.wire.any { it.startsWith("AGE CHAT") })
        assertTrue(net.wire.none { "only I can read this" in it })
        assertTrue(bob.heard.isEmpty())
        assertEquals(listOf("bob"), alice.flushed)
    }

    @Test
    fun aLongMessageIsSplitAndJoinedAgain() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob")
        alice.bridge.enablePm("bob"); bob.bridge.enablePm("alice"); net.pump()
        val long = "word ".repeat(300).trim()
        alice.bridge.sendOrHoldPm("bob", long); net.pump()
        assertTrue(net.wire.any { it.startsWith("AGE FRAG") })
        assertEquals(listOf("alice alice: $long"), bob.heard)
    }

    @Test
    fun piecesThatCouldFloodMemoryAreRefused() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob")
        alice.bridge.enablePm("bob"); bob.bridge.enablePm("alice"); net.pump()
        // A chunk count no invite needs is refused before anything is set aside for it.
        bob.bridge.onAgeLine("mallory", "mallory", "AGE INVITE x 1/2000000000 AAAA")
        // Lines that never complete don't stop one that does.
        repeat(100) { bob.bridge.onAgeLine("mallory", "mallory", "AGE FRAG f$it 1/2 AAAA") }
        val long = "word ".repeat(300).trim()
        alice.bridge.sendOrHoldPm("bob", long); net.pump()
        assertEquals(listOf("alice alice: $long"), bob.heard)
    }

    @Test
    fun aDifferentKeyForAKnownNickIsHeldForTheUser() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob")
        alice.bridge.enablePm("bob"); bob.bridge.enablePm("alice"); net.pump()
        val pinned = bob.store.fingerprintForNick("alice")
        // Someone else, as alice, announces another key.
        val impostor = AgeIdentity.generate(p)
        assertTrue(bob.bridge.onAgeLine("alice", "alice", AgeIdent.announce(p, impostor, System.currentTimeMillis())))
        assertEquals(listOf("alice"), bob.conflicts)
        assertEquals(pinned, bob.store.fingerprintForNick("alice"))
    }

    @Test
    fun otherAgeLinesArentTaken() {
        val net = Net(); val bob = net.person("bob")
        assertFalse(bob.bridge.onAgeLine("#c", "alice", "AGE SOMETHING else"))
    }

    // ---- channels ----

    /** alice, bob and carol on #c, each joining and turning +AGE on in turn. */
    private fun channel(): Pair<Net, List<Person>> {
        val net = Net()
        val people = listOf("alice", "bob", "carol").map { net.person(it) }
        for (who in people) {
            net.join(who.nick, "#c")
            who.bridge.enableChat("#c")
            net.pump()
        }
        return net to people
    }

    @Test
    fun everyoneInTheChannelReadsEachOther() {
        val (net, people) = channel()
        val (alice, bob, carol) = people
        assertTrue(people.all { it.bridge.chatReady("#c") })
        assertTrue(alice.bridge.sendChat("#c", "hello all")); net.pump()
        assertTrue(carol.bridge.sendChat("#c", "hi alice")); net.pump()
        assertEquals(listOf("#c alice: hello all", "#c carol: hi alice"), bob.heard)
        assertEquals(listOf("#c alice: hello all"), carol.heard)
        assertTrue(net.wire.none { "hello all" in it || "hi alice" in it })
    }

    @Test
    fun someoneWhoLeavesCantReadWhatFollows() {
        val (net, people) = channel()
        val (alice, bob, carol) = people
        net.part("carol", "#c"); net.pump()
        val before = net.wire.size
        assertTrue(bob.bridge.sendChat("#c", "after carol left")); net.pump()
        assertTrue(alice.heard.contains("#c bob: after carol left"))
        // Carol still has the old key; the new line doesn't open for her.
        val line = net.wire.drop(before).first { it.startsWith("AGE CHAT") }
        carol.bridge.onAgeLine("#c", "bob", line)
        assertTrue(carol.heard.none { "after carol left" in it })
    }
}
