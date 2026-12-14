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

import fail.terrible.dev.heidrun.crypto.AgeCodec
import fail.terrible.dev.heidrun.crypto.AgeFingerprint
import fail.terrible.dev.heidrun.crypto.AgeHandshake
import fail.terrible.dev.heidrun.crypto.AgeIdent
import fail.terrible.dev.heidrun.crypto.AgeIdentity
import fail.terrible.dev.heidrun.crypto.AgeInvite
import fail.terrible.dev.heidrun.crypto.AgeStore
import fail.terrible.dev.heidrun.crypto.AgeWire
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

        /** [old] comes back under another nick, without anyone having seen the change. */
        fun returnsAs(old: String, new: String) {
            people[new] = people.remove(old)!!.also { it.nick = new }
        }

        /** Lines sent but not yet delivered are lost, as on a dropped connection. */
        fun lose() = queue.clear()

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

    private inner class Person(private val net: Net, var nick: String) {
        val id = AgeIdentity.generate(p)
        val store = AgeStore(p)
        /** The private conversation's states as said to them, as "peer STATE". */
        val states = mutableListOf<String>()
        /** What they were shown, as "where from: text". */
        val heard = mutableListOf<String>()
        val flushed = mutableListOf<String>()
        val interest = mutableListOf<String>()
        val conflicts = mutableListOf<String>()
        /** For each conflict, the nick the announced key is pinned for, or "" for a key not seen before. */
        val knownAs = mutableListOf<String>()
        var bridge = newBridge()
            private set

        private fun newBridge() = AgeScriptBridge(
            p, id, store,
            sendPrivmsg = { target, line -> net.send(nick, target, line) },
            raiseSignal = { _, _, _ -> },
            myNick = { nick },
            deliverChat = { where, from, text -> heard += "$where $from: $text" },
            onPmFlushed = { flushed += it },
            onPmState = { peer, state, _ -> states += "$peer $state" },
            onPmInterest = { interest += it },
            onIdentConflict = { _, who, _, _, pinnedFor -> conflicts += who; knownAs += pinnedFor },
        )

        /**
         * Heidrun restarted: a new bridge, with nothing it had in memory. Their identity and the
         * identities they pinned are kept, as the phone keeps them, and +AGE stays on for
         * [peers], as the app turns it on again.
         */
        fun restart(vararg peers: String) {
            bridge = newBridge()
            peers.forEach { bridge.enablePm(it) }
        }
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
        assertTrue(held(bob, "fragBufs") <= 32)
        val long = "word ".repeat(300).trim()
        alice.bridge.sendOrHoldPm("bob", long); net.pump()
        assertEquals(listOf("alice alice: $long"), bob.heard)
    }

    /** How many lines [who]'s bridge is holding pieces of in [field], waiting for the rest. */
    private fun held(who: Person, field: String): Int =
        AgeScriptBridge::class.java.getDeclaredField(field).apply { isAccessible = true }.get(who.bridge).let { (it as Map<*, *>).size }

    @Test
    fun aHandshakeThatLostItsLinesComesUpWhenRetried() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob")
        alice.bridge.enablePm("bob"); net.pump()
        bob.bridge.enablePm("alice"); net.lose()
        assertFalse(alice.bridge.pmReady("bob"))
        assertEquals(AgeScriptBridge.PmSend.HELD, alice.bridge.sendOrHoldPm("bob", "after the gap")); net.pump()
        assertTrue(bob.heard.isEmpty())
        // As the host's timer does, a few times at most.
        repeat(3) {
            if (!alice.bridge.pmReady("bob")) { alice.bridge.retryPmHandshake("bob"); net.pump() }
            if (!bob.bridge.pmReady("alice")) { bob.bridge.retryPmHandshake("alice"); net.pump() }
        }
        assertTrue(alice.bridge.pmReady("bob") && bob.bridge.pmReady("alice"))
        assertEquals(listOf("alice alice: after the gap"), bob.heard)
        assertEquals(listOf("bob"), alice.flushed)
        assertTrue(net.wire.none { "after the gap" in it })
    }

    @Test
    fun retryingStopsOnceTheSessionIsUpOrTurnedOff() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob")
        alice.bridge.enablePm("bob"); net.pump()
        // Waiting on bob: worth trying again, and it goes on until he answers.
        assertTrue(alice.bridge.retryPmHandshake("bob")); net.pump()
        assertTrue(alice.bridge.retryPmHandshake("bob")); net.pump()
        bob.bridge.enablePm("alice"); net.pump()
        assertFalse(alice.bridge.retryPmHandshake("bob"))
        alice.bridge.disablePm("bob")
        assertFalse(alice.bridge.retryPmHandshake("bob"))
        // Never turned on for carol.
        assertFalse(alice.bridge.retryPmHandshake("carol"))
    }

    // ---- after one side restarts ----

    /** alice and bob in a private conversation with +AGE on both sides and its session up. */
    private fun talking(): Triple<Net, Person, Person> {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob")
        alice.bridge.enablePm("bob"); bob.bridge.enablePm("alice"); net.pump()
        assertTrue(alice.bridge.pmReady("bob") && bob.bridge.pmReady("alice"))
        return Triple(net, alice, bob)
    }

    /**
     * Of alice and bob, the one who sends the first handshake line when both start fresh (the
     * lower fingerprint) and then the other when [starterFirst], or the other way round.
     */
    private fun roles(alice: Person, bob: Person, starterFirst: Boolean): Pair<Person, Person> {
        val aliceStarts = alice.bridge.myFp.lowercase() < bob.bridge.myFp.lowercase()
        return if (aliceStarts == starterFirst) alice to bob else bob to alice
    }

    /** Retries on both sides while either isn't ready, as the host's timer does, a few times at most. */
    private fun Net.retry(a: Person, b: Person) = repeat(3) {
        if (!a.bridge.pmReady(b.nick)) { a.bridge.retryPmHandshake(b.nick); pump() }
        if (!b.bridge.pmReady(a.nick)) { b.bridge.retryPmHandshake(a.nick); pump() }
    }

    /** Each writes to the other, and each reads it. */
    private fun Net.bothWays(a: Person, b: Person, tag: String) {
        a.bridge.sendOrHoldPm(b.nick, "$tag from ${a.nick}"); pump()
        b.bridge.sendOrHoldPm(a.nick, "$tag from ${b.nick}"); pump()
        assertTrue(b.heard.toString(), "${a.nick} ${a.nick}: $tag from ${a.nick}" in b.heard)
        assertTrue(a.heard.toString(), "${b.nick} ${b.nick}: $tag from ${b.nick}" in a.heard)
        assertTrue(wire.none { tag in it })
    }

    @Test
    fun aConversationComesBackWhenEitherSideRestarts() {
        for (starterRestarts in listOf(true, false)) {
            val (net, alice, bob) = talking()
            val (gone, stayed) = roles(alice, bob, starterRestarts)
            gone.restart(stayed.nick); net.pump()
            net.retry(gone, stayed)
            assertTrue("starter restarted: $starterRestarts", gone.bridge.pmReady(stayed.nick) && stayed.bridge.pmReady(gone.nick))
            net.bothWays(gone, stayed, "after the restart")
        }
    }

    @Test
    fun aMessageThatCameWhileTheSessionWasLostIsSaidToBeUnreadable() {
        for (starterRestarts in listOf(true, false)) {
            val (net, alice, bob) = talking()
            val (gone, stayed) = roles(alice, bob, starterRestarts)
            // Restarted, and its announce lost, so the other side doesn't know yet.
            gone.restart(stayed.nick); net.lose()
            stayed.bridge.sendOrHoldPm(gone.nick, "lost on the way"); net.pump()
            assertTrue(gone.heard.isEmpty())
            assertTrue(gone.states.toString(), "${stayed.nick} UNREADABLE" in gone.states)
            net.retry(gone, stayed)
            assertTrue(gone.bridge.pmReady(stayed.nick) && stayed.bridge.pmReady(gone.nick))
            // The other side is told the conversation was made again, as what it sent may not have arrived.
            assertTrue(stayed.states.toString(), "${gone.nick} RENEWED" in stayed.states)
            net.bothWays(gone, stayed, "once it's back")
        }
    }

    @Test
    fun anOldHandshakePlayedBackFromHistoryIsntTaken() {
        val (net, alice, bob) = talking()
        val (starter, other) = roles(alice, bob, starterFirst = true)
        val oldHello = net.wire.first { it.startsWith("AGE HELLO ") }
        // The one it was sent to restarts, and a bouncer plays the old handshake back to them.
        other.restart(starter.nick); net.lose()
        other.bridge.onAgeLine(starter.nick, starter.nick, oldHello, live = false); net.pump()
        assertFalse(other.bridge.pmReady(starter.nick))
        net.retry(other, starter)
        net.bothWays(other, starter, "after the replay")
    }

    @Test
    fun anOldHandshakeSentAgainDoesntUndoTheSession() {
        val (net, alice, bob) = talking()
        val (starter, other) = roles(alice, bob, starterFirst = true)
        val oldHello = net.wire.first { it.startsWith("AGE HELLO ") }
        net.bothWays(starter, other, "before")
        net.send(starter.nick, other.nick, oldHello); net.pump()
        net.bothWays(starter, other, "after")
    }

    @Test
    fun aSessionThatNoLongerMatchesIsMadeAgain() {
        val (net, alice, bob) = talking()
        val (starter, other) = roles(alice, bob, starterFirst = true)
        val oldHello = net.wire.first { it.startsWith("AGE HELLO ") }
        // The other side restarts and the session comes back; then the first session's handshake
        // comes again, live, as a server could send it, and the other side takes it.
        other.restart(starter.nick); net.pump(); net.retry(other, starter)
        net.bothWays(starter, other, "second session")
        net.send(starter.nick, other.nick, oldHello); net.pump()
        // What doesn't decrypt is said, and the session is made again.
        starter.bridge.sendOrHoldPm(other.nick, "unreadable"); net.pump()
        net.retry(starter, other)
        net.bothWays(starter, other, "made again")
        assertTrue(net.wire.none { "unreadable" in it })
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

    private fun ident(who: Person) = AgeIdent.announce(p, who.id, System.currentTimeMillis())

    @Test
    fun aKeyPinnedForSomeoneElseDoesntTakeOverAConversation() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob"); val mallory = net.person("mallory")
        alice.bridge.enablePm("bob"); bob.bridge.enablePm("alice"); net.pump()
        // bob has mallory's key, as mallory's.
        bob.bridge.onAgeLine("mallory", "mallory", ident(mallory))
        val pinned = bob.store.fingerprintForNick("alice")
        // mallory, with alice's nick, announces her own key in the conversation, then starts a session.
        assertTrue(bob.bridge.onAgeLine("alice", "alice", ident(mallory)))
        val hello = AgeHandshake.buildHello(p, mallory.id, AgeHandshake.newEphemeral(p), bob.id.dhPub)
        bob.bridge.onAgeLine("alice", "alice", "AGE HELLO ${AgeCodec.b64(hello)}")
        net.lose()
        assertEquals(listOf("alice"), bob.conflicts)
        assertEquals(listOf("mallory"), bob.knownAs)
        assertEquals(pinned, bob.store.fingerprintForNick("alice"))
        // What bob types next still goes to alice's key.
        assertEquals(AgeScriptBridge.PmSend.SENT, bob.bridge.sendOrHoldPm("alice", "for alice only")); net.pump()
        assertEquals(listOf("bob bob: for alice only"), alice.heard)
    }

    @Test
    fun aNickChangeOntoSomeoneElsesNickDoesntBringTheKey() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob"); val mallory = net.person("mallory")
        alice.bridge.enablePm("bob"); bob.bridge.enablePm("alice"); net.pump()
        bob.bridge.onAgeLine("mallory", "mallory", ident(mallory))
        // alice is away, and mallory changes nick to hers. bob's switch for alice is still on.
        bob.bridge.onNickChange("mallory", "alice")
        bob.bridge.enablePm("alice"); net.lose()
        assertEquals(AgeScriptBridge.PmSend.SENT, bob.bridge.sendOrHoldPm("alice", "for alice only")); net.pump()
        assertEquals(listOf("bob bob: for alice only"), alice.heard)
        // And her key, announced under that nick, is held.
        bob.bridge.onAgeLine("alice", "alice", ident(mallory))
        assertEquals(listOf("alice"), bob.conflicts)
    }

    @Test
    fun someoneSeenChangingNickKeepsTheirKey() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob")
        alice.bridge.enablePm("bob"); bob.bridge.enablePm("alice"); net.pump()
        val pinned = bob.store.fingerprintForNick("alice")
        bob.bridge.onNickChange("alice", "alicia")
        bob.bridge.onAgeLine("alicia", "alicia", ident(alice))
        assertEquals(emptyList<String>(), bob.conflicts)
        assertEquals(pinned, bob.store.fingerprintForNick("alicia"))
    }

    @Test
    fun aKeyHeldUnderAnotherNickIsTakenOnceTheyChangeBack() {
        val net = Net(); val alice = net.person("alice"); val bob = net.person("bob")
        alice.bridge.enablePm("bob"); bob.bridge.enablePm("alice"); net.pump()
        // alice came back as alice_, and is told apart from someone with her nick only by asking.
        bob.bridge.onAgeLine("alice_", "alice_", ident(alice))
        bob.bridge.onAgeLine("alice_", "alice_", ident(alice))
        assertEquals(listOf("alice_"), bob.conflicts)
        assertEquals(listOf("alice_"), bob.bridge.pendingIdentNicks())
        // She takes her nick again: the key is the one pinned for it, and there's nothing to decide.
        bob.bridge.onNickChange("alice_", "alice")
        assertEquals(emptyList<String>(), bob.bridge.pendingIdentNicks())
        assertEquals(listOf("alice_"), bob.conflicts)
    }

    @Test
    fun ourOwnAnnounceComingBackUnderANewNickIsntAConflict() {
        val net = Net(); val alice = net.person("alice")
        net.join("alice", "#c"); alice.bridge.enableChat("#c")
        // A server with echo-message sends our own lines back to us, before and after we change nick.
        alice.bridge.onAgeLine("#c", "alice", ident(alice))
        alice.nick = "alicia"
        alice.bridge.onAgeLine("#c", "alicia", ident(alice))
        assertEquals(emptyList<String>(), alice.conflicts)
        assertEquals(emptyList<String>(), alice.bridge.pendingIdentNicks())
    }

    @Test
    fun aKnownKeyUnderANewNickIsReadOnceTrusted() {
        val (net, people) = channel()
        // Someone who doesn't hand out the channel's key, so the key they come back to is the others'.
        val carol = people.maxBy { it.bridge.myFp.lowercase() }
        val (alice, bob) = people - carol
        net.part(carol.nick, "#c"); net.pump()
        // They come back as caz, with the same key.
        net.returnsAs(carol.nick, "caz")
        net.join("caz", "#c"); carol.bridge.announceIdent("#c"); net.pump()
        assertEquals(listOf("caz"), bob.conflicts)
        assertEquals(1, bob.knownAs.size)
        assertTrue(bob.knownAs.single().isNotEmpty())
        assertTrue(carol.bridge.sendChat("#c", "it's me")); net.pump()
        assertTrue(bob.heard.none { "it's me" in it })
        // Both accept them, so whichever of the two hands out the channel's key gives it to them.
        assertTrue(alice.bridge.trustPendingIdent("caz")); assertTrue(bob.bridge.trustPendingIdent("caz")); net.pump()
        assertTrue(carol.bridge.sendChat("#c", "me again")); net.pump()
        assertTrue(bob.heard.toString(), bob.heard.contains("#c caz: me again"))
        assertTrue(bob.bridge.sendChat("#c", "welcome back")); net.pump()
        assertTrue(carol.heard.toString(), carol.heard.contains("#c ${bob.nick}: welcome back"))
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
    fun invitesThatNeverFinishDontStopOneThatDoes() {
        val net = Net()
        val people = listOf("alice", "bob", "carol").map { net.person(it) }
        val (alice, bob, carol) = people
        for (who in listOf(alice, bob)) { net.join(who.nick, "#c"); who.bridge.enableChat("#c"); net.pump() }
        // Before carol joins, a stranger sends her the first piece of a hundred invites.
        repeat(100) { carol.bridge.onAgeLine("mallory", "mallory", "AGE INVITE i$it 1/2 AAAA") }
        assertTrue(held(carol, "inviteBufs") <= 32)
        net.join("carol", "#c"); carol.bridge.enableChat("#c"); net.pump()
        assertTrue(carol.bridge.chatReady("#c"))
        assertTrue(alice.bridge.sendChat("#c", "welcome carol")); net.pump()
        assertTrue(carol.heard.contains("#c alice: welcome carol"))
        assertTrue(bob.heard.contains("#c alice: welcome carol"))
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

    @Test
    fun whoLeftCantChangeTheKeyOfWhoTookOver() {
        val (net, people) = channel()
        // The lowest fingerprint hands out the channel's key; when they leave, the next lowest does.
        val (owner, next, third) = people.sortedBy { it.bridge.myFp.lowercase() }
        net.part(owner.nick, "#c"); net.pump()
        // Whoever left signs the new owner a key of their own choosing.
        val now = System.currentTimeMillis()
        val payload = AgeInvite.Payload(
            gameId = "#c", groupKey = p.randomBytes(32), params = "",
            members = listOf(AgeInvite.Member(next.nick, next.bridge.myFp)),
            hostSigPub = owner.id.sigPub, issuedAt = now, expiresAt = now + 60_000,
        )
        val blob = AgeInvite.build(p, owner.id, next.id.publicBundle(), next.nick, payload)
        AgeWire.inviteChunks("x1", blob).forEach { next.bridge.onAgeLine(owner.nick, owner.nick, it) }
        // The new owner is still on the key the others have.
        assertTrue(next.bridge.sendChat("#c", "still ours")); net.pump()
        assertTrue(third.heard.toString(), third.heard.contains("#c ${next.nick}: still ours"))
    }

    @Test
    fun anInviteForAChannelWhereAgeIsntInUseIsntTaken() {
        val net = Net()
        val mallory = net.person("mallory"); val bob = net.person("bob")
        // Both use +AGE in #games, so mallory has bob's identity.
        for (who in listOf(mallory, bob)) { net.join(who.nick, "#games"); who.bridge.enableChat("#games"); net.pump() }
        assertTrue(bob.bridge.chatReady("#games"))
        // mallory seals bob a key for #secret, where bob has never turned +AGE on.
        val now = System.currentTimeMillis()
        val payload = AgeInvite.Payload(
            gameId = "#secret", groupKey = p.randomBytes(32), params = "",
            members = listOf(AgeInvite.Member("bob", AgeFingerprint.hex(AgeFingerprint.of(p, bob.id.publicBundle())))),
            hostSigPub = mallory.id.sigPub, issuedAt = now, expiresAt = now + 60_000,
        )
        val blob = AgeInvite.build(p, mallory.id, bob.id.publicBundle(), "bob", payload)
        AgeWire.inviteChunks("x1", blob).forEach { bob.bridge.onAgeLine("mallory", "mallory", it) }
        assertFalse(bob.bridge.chatReady("#secret"))
        // Turning it on there later makes a key of bob's own, not mallory's.
        net.join("bob", "#secret"); bob.bridge.enableChat("#secret"); net.pump()
        assertTrue(bob.bridge.chatReady("#secret"))
        assertTrue(bob.bridge.sendChat("#secret", "for members only")); net.pump()
        val line = net.wire.last { it.startsWith("AGE CHAT") }
        net.join("mallory", "#secret")
        mallory.bridge.onAgeLine("#secret", "bob", line)
        assertTrue(mallory.heard.none { "for members only" in it })
    }
}
