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

package fail.terrible.dev.heidrun.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** +AGE: sealed boxes, the PM handshake and ratchet, group channels, invites, the wire, and pins. */
class AgeProtocolTest {
    private val p = BouncyCastleAgePrimitives()
    private val alice = AgeIdentity.generate(p)
    private val bob = AgeIdentity.generate(p)
    private val eve = AgeIdentity.generate(p)
    private fun b(s: String) = s.encodeToByteArray()
    private fun fp(id: AgeIdentity) = AgeFingerprint.hex(AgeFingerprint.of(p, id.publicBundle()))

    private inline fun <reified T : Throwable> fails(block: () -> Unit) {
        try { block(); fail("expected ${T::class.simpleName}") } catch (e: Throwable) { if (e !is T) throw e }
    }

    // ---- sealed boxes ----

    @Test
    fun aSealOpensOnlyForItsRecipientWithItsAad() {
        val blob = AgeSeal.seal(p, bob.dhPub, b("hi bob"), b("aad"))
        assertArrayEquals(b("hi bob"), AgeSeal.open(p, bob.dhSeed, bob.dhPub, blob, b("aad")))
        fails<AgeException> { AgeSeal.open(p, eve.dhSeed, eve.dhPub, blob, b("aad")) }
        fails<AgeException> { AgeSeal.open(p, bob.dhSeed, bob.dhPub, blob, b("other")) }
        val tampered = blob.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        fails<AgeException> { AgeSeal.open(p, bob.dhSeed, bob.dhPub, tampered, b("aad")) }
        fails<AgeException> { AgeSeal.open(p, bob.dhSeed, bob.dhPub, ByteArray(10), b("aad")) }
    }

    @Test
    fun eachSealIsDifferent() {
        val one = AgeSeal.seal(p, bob.dhPub, b("same"), b(""))
        val two = AgeSeal.seal(p, bob.dhPub, b("same"), b(""))
        assertTrue(!one.contentEquals(two))
    }

    // ---- handshake and ratchet ----

    /** Alice and Bob after a full HELLO and ACK, as (alice's ratchet, bob's ratchet). */
    private fun session(): Pair<AgeRatchet, AgeRatchet> {
        val ekA = AgeHandshake.newEphemeral(p)
        val hello = AgeHandshake.buildHello(p, alice, ekA, bob.dhPub)
        val opened = AgeHandshake.openHello(p, bob, hello, expectedInitiatorSig = alice.sigPub)
        assertArrayEquals(alice.sigPub, opened.initiator.sigPub)
        val ekB = AgeHandshake.newEphemeral(p)
        val ack = AgeHandshake.buildAck(p, bob, ekB, opened.initiator, opened.ekAPub)
        val ekBPub = AgeHandshake.openAck(p, alice, ack, bob.sigPub, ekA.pub)
        val a = AgeHandshake.initiatorSession(p, alice, ekA, bob.dhPub, ekBPub)
        val bb = AgeHandshake.responderSession(p, bob, ekB, opened.initiator.dhPub, opened.ekAPub)
        return a to bb
    }

    private fun AgeRatchet.say(s: String) = encrypt(b(s), b("ad"))
    private fun AgeRatchet.hear(m: AgeRatchet.Message) = decrypt(m, b("ad")).decodeToString()

    @Test
    fun aConversationBothWays() {
        val (a, bb) = session()
        assertEquals("hello", bb.hear(a.say("hello")))
        assertEquals("hi back", a.hear(bb.say("hi back")))
        assertEquals("and again", bb.hear(a.say("and again")))
        assertEquals("twice", a.hear(bb.say("twice")))
    }

    @Test
    fun theResponderCanSpeakFirst() {
        val (a, bb) = session()
        assertEquals("me first", a.hear(bb.say("me first")))
        assertEquals("ok", bb.hear(a.say("ok")))
    }

    @Test
    fun messagesOutOfOrderStillOpen() {
        val (a, bb) = session()
        val m1 = a.say("one"); val m2 = a.say("two"); val m3 = a.say("three")
        assertEquals("three", bb.hear(m3))
        assertEquals("one", bb.hear(m1))
        assertEquals("two", bb.hear(m2))
    }

    @Test
    fun aMessageOpensOnlyOnce() {
        val (a, bb) = session()
        val m = a.say("once")
        bb.hear(m)
        fails<AgeException> { bb.hear(m) }
    }

    @Test
    fun aForgedMessageDoesntBreakTheSession() {
        val (a, bb) = session()
        val good = a.say("real")
        val forged = good.copy(ciphertext = good.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() })
        fails<AgeException> { bb.hear(forged) }
        assertEquals("real", bb.hear(good))
        assertEquals("after", bb.hear(a.say("after")))
    }

    @Test
    fun theAssociatedDataMustMatch() {
        val (a, bb) = session()
        val m = a.encrypt(b("x"), b("channel one"))
        fails<AgeException> { bb.decrypt(m, b("channel two")) }
    }

    @Test
    fun aSavedSessionCarriesOn() {
        val (a, bb) = session()
        bb.hear(a.say("before"))
        val a2 = AgeRatchet.deserialize(p, a.serialize())
        val b2 = AgeRatchet.deserialize(p, bb.serialize())
        assertEquals("after a restart", b2.hear(a2.say("after a restart")))
        assertEquals("still fine", a2.hear(b2.say("still fine")))
    }

    @Test
    fun aHelloFromSomeoneElseIsRefused() {
        val ekA = AgeHandshake.newEphemeral(p)
        val hello = AgeHandshake.buildHello(p, eve, ekA, bob.dhPub)
        // Bob has Alice pinned; Eve's key isn't hers.
        fails<AgeException> { AgeHandshake.openHello(p, bob, hello, expectedInitiatorSig = alice.sigPub) }
        // Sealed to Bob, it doesn't open for Eve.
        fails<AgeException> { AgeHandshake.openHello(p, eve, AgeHandshake.buildHello(p, alice, ekA, bob.dhPub), null) }
    }

    @Test
    fun anAckForAnotherHandshakeIsRefused() {
        val ekA = AgeHandshake.newEphemeral(p)
        val opened = AgeHandshake.openHello(p, bob, AgeHandshake.buildHello(p, alice, ekA, bob.dhPub), alice.sigPub)
        val ack = AgeHandshake.buildAck(p, bob, AgeHandshake.newEphemeral(p), opened.initiator, opened.ekAPub)
        // Alice expects her own ephemeral echoed; another one fails the transcript.
        fails<AgeException> { AgeHandshake.openAck(p, alice, ack, bob.sigPub, AgeHandshake.newEphemeral(p).pub) }
        // Signed by Bob, it doesn't verify as Eve's.
        fails<AgeException> { AgeHandshake.openAck(p, alice, ack, eve.sigPub, ekA.pub) }
    }

    // ---- group channels ----

    private val key = ByteArray(32) { it.toByte() }
    private fun channel(me: AgeIdentity, firstSeq: Int = 0, epoch: Int = 0) =
        AgeChannel(p, "game1", me, fp(me), key, epoch, firstSeq).apply {
            addMember(fp(alice), alice.sigPub); addMember(fp(bob), bob.sigPub)
        }

    @Test
    fun membersReadEachOthersMoves() {
        val a = channel(alice); val bb = channel(bob)
        val r = bb.decrypt(a.encrypt(b("raise 10")))
        assertEquals(AgeChannel.Decrypted.Ok::class, r::class)
        r as AgeChannel.Decrypted.Ok
        assertEquals("raise 10", r.move.decodeToString())
        assertEquals(fp(alice), r.senderFpHex)
    }

    private fun dropped(r: AgeChannel.Decrypted) = (r as? AgeChannel.Decrypted.Dropped)?.reason

    @Test
    fun aRestartedChannelSendsAboveWhatTheLastOneReserved() {
        // The first run sends fast, far past what the clock alone would allow for, then stops.
        var saved = 0
        val first = AgeChannel(p, "game1", alice, fp(alice), key, 0, firstSeq = 100, reserve = { saved = it })
        val sent = (1..1500).map { first.encrypt(b("m$it")).seq }
        // Each reservation is saved before anything under it is sent.
        assertTrue(saved > sent.last())
        // A restart starts above the saved mark, so no seq, and so no nonce, comes again.
        val second = AgeChannel(p, "game1", alice, fp(alice), key, 0, firstSeq = maxOf(100, saved))
        val next = second.encrypt(b("after")).seq
        assertTrue(next > sent.max())
        val bb = channel(bob)
        bb.decrypt(first.encrypt(b("last before")))
        assertEquals(AgeChannel.Decrypted.Ok::class, bb.decrypt(second.encrypt(b("first after")))::class)
    }

    @Test
    fun aRestartedChannelStillDropsWhatItAlreadyRead() {
        // Sealed the same key after a restart, bob is handed a message he read before it.
        val saved = HashMap<String, Int>()
        val a = channel(alice)
        val before = AgeChannel(p, "game1", bob, fp(bob), key, 0, 0, onSeen = { fp, seq -> saved[fp] = seq })
            .apply { addMember(fp(alice), alice.sigPub) }
        val m = a.encrypt(b("fold"))
        assertEquals(AgeChannel.Decrypted.Ok::class, before.decrypt(m)::class)
        val after = AgeChannel(p, "game1", bob, fp(bob), key, 0, 0, seen = saved)
            .apply { addMember(fp(alice), alice.sigPub) }
        assertTrue(dropped(after.decrypt(m))!!.startsWith("replay"))
        assertEquals(AgeChannel.Decrypted.Ok::class, after.decrypt(a.encrypt(b("call")))::class)
    }

    @Test
    fun replaysAndOldMovesAreDropped() {
        val a = channel(alice); val bb = channel(bob)
        val m1 = a.encrypt(b("one")); val m2 = a.encrypt(b("two"))
        bb.decrypt(m2)
        assertTrue(dropped(bb.decrypt(m2))!!.startsWith("replay"))
        assertTrue(dropped(bb.decrypt(m1))!!.startsWith("replay"))
    }

    @Test
    fun outsidersAndForgeriesAreDropped() {
        val bb = channel(bob)
        // Eve has the group key but isn't a member.
        val e = AgeChannel(p, "game1", eve, fp(eve), key, 0, 0)
        assertTrue(dropped(bb.decrypt(e.encrypt(b("cheat"))))!!.startsWith("unknown sender"))
        // Eve claiming to be Alice can't sign as her.
        val asAlice = AgeChannel(p, "game1", eve, fp(alice), key, 0, 0)
        assertEquals("bad signature", dropped(bb.decrypt(asAlice.encrypt(b("cheat")))))
        // A changed byte fails the tag.
        val m = channel(alice).encrypt(b("x"))
        val bad = m.copy(ciphertext = m.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() })
        assertEquals("decrypt failed (bad tag/aad)", dropped(bb.decrypt(bad)))
    }

    @Test
    fun aChangedHeaderIsDropped() {
        val bb = channel(bob)
        val m = channel(alice).encrypt(b("x"))
        assertEquals("wrong game", dropped(bb.decrypt(m.copy(gameId = "game2"))))
        assertTrue(dropped(bb.decrypt(m.copy(epoch = 1)))!!.startsWith("stale"))
        // The seq is in the AAD and the signed body, so changing it fails.
        assertTrue(dropped(bb.decrypt(m.copy(seq = m.seq + 1))) != null)
    }

    @Test
    fun aRekeyLeavesTheOldEpochBehind() {
        val a = channel(alice); val bb = channel(bob)
        val old = a.encrypt(b("old"))
        val newKey = ByteArray(32) { 7 }
        a.rekey(newKey, 1); bb.rekey(newKey, 1)
        assertTrue(dropped(bb.decrypt(old))!!.startsWith("stale"))
        assertEquals("new", (bb.decrypt(a.encrypt(b("new"))) as AgeChannel.Decrypted.Ok).move.decodeToString())
    }

    @Test
    fun aNewInstanceStartsAboveAnEarlierOne() {
        val t = 1_800_000_000_000L
        assertTrue(AgeChannel.initialSendSeq(t + 1_000) > AgeChannel.initialSendSeq(t))
        assertEquals(0, AgeChannel.initialSendSeq(0))
        assertTrue(AgeChannel.initialSendSeq(Long.MAX_VALUE) < Int.MAX_VALUE)
    }

    // ---- invites ----

    private fun payload(expires: Long = 2_000L, members: List<AgeInvite.Member> = listOf(AgeInvite.Member("bob", fp(bob)))) =
        AgeInvite.Payload("game1", key, "{}", members, alice.sigPub, 1_000L, expires)

    @Test
    fun anInviteOpensForItsInvitee() {
        val blob = AgeInvite.build(p, alice, bob.publicBundle(), "bob", payload())
        val r = AgeInvite.open(p, bob, "bob", fp(bob), blob, alice.sigPub, now = 1_500L)
        assertArrayEquals(key, (r as AgeInvite.Open.Ok).payload.groupKey)
    }

    private fun rejected(r: AgeInvite.Open) = (r as? AgeInvite.Open.Rejected)?.reason

    @Test
    fun anInviteIsRefusedWhenItShouldBe() {
        val blob = AgeInvite.build(p, alice, bob.publicBundle(), "bob", payload())
        assertTrue(rejected(AgeInvite.open(p, bob, "carol", fp(bob), blob, alice.sigPub, 1_500L))!!.startsWith("open failed"))
        assertEquals("invite expired", rejected(AgeInvite.open(p, bob, "bob", fp(bob), blob, alice.sigPub, 2_500L)))
        assertEquals("host key in invite != pinned host key", rejected(AgeInvite.open(p, bob, "bob", fp(bob), blob, eve.sigPub, 1_500L)))
        val notListed = AgeInvite.build(p, alice, bob.publicBundle(), "bob", payload(members = emptyList()))
        assertEquals("not a listed member", rejected(AgeInvite.open(p, bob, "bob", fp(bob), notListed, alice.sigPub, 1_500L)))
        // Signed by Eve but claiming Alice's key.
        val forged = AgeInvite.build(p, eve, bob.publicBundle(), "bob", payload())
        assertEquals("bad host signature", rejected(AgeInvite.open(p, bob, "bob", fp(bob), forged, alice.sigPub, 1_500L)))
    }

    // ---- the wire ----

    @Test
    fun movesAndChatRoundTripOnTheWire() {
        val m = channel(alice).encrypt(b("x"))
        val back = AgeWire.parseMsg(AgeWire.msg(m))!!
        assertEquals(listOf(m.gameId, m.senderFpHex, m.epoch, m.seq), listOf(back.gameId, back.senderFpHex, back.epoch, back.seq))
        assertArrayEquals(m.ciphertext, back.ciphertext)
        assertArrayEquals(m.ciphertext, AgeWire.parseChat(AgeWire.chat(m))!!.ciphertext)
        assertNull(AgeWire.parseMsg(AgeWire.chat(m)))
        assertNull(AgeWire.parseMsg("AGE MSG game1 fp x 1 abc"))
        assertNull(AgeWire.parseMsg("AGE MSG game1 fp 0 1 ***"))
        assertEquals("g" to 3, AgeWire.parseRekey(AgeWire.rekey("g", 3)))
        assertNull(AgeWire.parseRekey("AGE REKEY g x"))
    }

    @Test
    fun aLongInviteArrivesInChunksInAnyOrder() {
        val blob = ByteArray(2_000) { (it * 7).toByte() }
        val chunks = AgeWire.inviteChunks("id1", blob)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length < 400 })
        val r = AgeWire.Reassembler()
        val shuffled = chunks.reversed()
        shuffled.dropLast(1).forEach { assertNull(r.offer("alice", it)) }
        assertArrayEquals(blob, r.offer("alice", shuffled.last()))
    }

    @Test
    fun chunksFromAnotherSenderDontMix() {
        val chunks = AgeWire.inviteChunks("id1", ByteArray(400) { 1 })
        assertEquals(2, chunks.size)
        val r = AgeWire.Reassembler()
        assertNull(r.offer("alice", chunks[0]))
        assertNull(r.offer("eve", chunks[1]))
        assertNotNull(r.offer("alice", chunks[1]))
    }

    // ---- pins ----

    @Test
    fun pinsByKeyWarnOnANewKeyForANick() {
        var saved: ByteArray? = null
        val store = AgeStore(p, restore = { saved }, persist = { saved = it })
        assertEquals(AgeStore.Result.PINNED_NEW, store.observe("alice", alice.publicBundle()))
        assertEquals(AgeStore.Result.MATCH, store.observe("Alice", alice.publicBundle()))
        assertEquals(AgeStore.Result.CONFLICT_KEY_FOR_NICK, store.observe("alice", eve.publicBundle()))
        assertNull(store.fingerprintForNick("nobody"))
        // Her key under another nick isn't taken for that nick: it stays pinned for alice.
        assertEquals(AgeStore.Result.CONFLICT_NICK_FOR_KEY, store.observe("alice_", alice.publicBundle()))
        assertEquals(fp(alice), store.fingerprintForNick("alice"))
        assertNull(store.fingerprintForNick("alice_"))
        // Seen changing nick on the server, the pin goes with her.
        store.followNick("alice", "alice_")
        assertEquals(AgeStore.Result.MATCH, store.observe("alice_", alice.publicBundle()))
        assertNull(store.fingerprintForNick("alice"))
        assertEquals(AgeStore.Result.CONFLICT_KEY_FOR_NICK, store.observe("alice_", eve.publicBundle()))
        // Only someone accepting the new key replaces the pin.
        store.pinConfirmed("alice_", eve.publicBundle())
        assertEquals(fp(eve), store.fingerprintForNick("alice_"))
        // And the pins come back after a restart.
        val again = AgeStore(p, restore = { saved }, persist = {})
        assertEquals(fp(eve), again.fingerprintForNick("alice_"))
    }

    @Test
    fun aNickChangeOntoAPinnedNickDoesntMoveThePin() {
        val store = AgeStore(p)
        store.observe("alice", alice.publicBundle())
        store.observe("eve", eve.publicBundle())
        // eve takes the nick alice left free on the server. alice's key is still the one for it.
        store.followNick("eve", "alice")
        assertEquals(fp(alice), store.fingerprintForNick("alice"))
        assertEquals(fp(eve), store.fingerprintForNick("eve"))
        assertEquals(AgeStore.Result.CONFLICT_NICK_FOR_KEY, store.observe("alice", eve.publicBundle()))
    }

    // ---- encoding ----

    @Test
    fun identitiesAndFieldsRoundTrip() {
        val back = AgeIdentity.deserialize(alice.serialize())
        assertArrayEquals(alice.sigSeed, back.sigSeed)
        assertArrayEquals(alice.dhPub, back.dhPub)
        val r = AgeCodec.Reader(AgeCodec.Writer().str("hé").u32(7).u64(1L shl 40).bytes(byteArrayOf(1, 2)).build())
        assertEquals("hé", r.str()); assertEquals(7, r.u32()); assertEquals(1L shl 40, r.u64())
        assertArrayEquals(byteArrayOf(1, 2), r.bytes())
        assertTrue(r.atEnd())
    }

    @Test
    fun aHostileLengthIsCaughtNotRead() {
        // A length of 2^31 - 1 with nothing after it.
        fails<AgeException> { AgeCodec.Reader(byteArrayOf(0x7f, -1, -1, -1)).bytes() }
        fails<AgeException> { AgeCodec.Reader(byteArrayOf(0, 0)).u32() }
        fails<AgeException> { AgeCodec.unb64("not base64!") }
    }

    @Test
    fun theSafetyNumberIsSixteenCharactersInGroupsOfFour() {
        val shown = AgeFingerprint.display(AgeFingerprint.of(p, alice.publicBundle()))
        // Without 0, 1, I or O, so it reads aloud unambiguously.
        assertTrue(shown, Regex("""[2-9A-HJ-NP-Z]{4}(-[2-9A-HJ-NP-Z]{4}){3}""").matches(shown))
    }
}
