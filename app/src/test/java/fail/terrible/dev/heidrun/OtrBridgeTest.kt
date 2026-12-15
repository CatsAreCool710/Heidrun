/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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

import fail.terrible.dev.heidrun.crypto.OtrAnswer
import fail.terrible.dev.heidrun.crypto.OtrBridge
import fail.terrible.dev.heidrun.crypto.OtrBridge.OtrEvent
import fail.terrible.dev.heidrun.crypto.OtrBridge.State
import fail.terrible.dev.heidrun.crypto.OtrKeyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPair
import java.security.KeyPairGenerator

/** Two Heidrun OTR bridges, alice and bob, talking to each other through a queue. */
class OtrBridgeTest {

    private class MemoryKeys : OtrKeyStore {
        private val kp: KeyPair = KeyPairGenerator.getInstance("DSA").apply { initialize(1024) }.generateKeyPair()
        val trusted = mutableSetOf<String>()
        override fun keyPair() = kp
        override fun isTrusted(networkId: String, nick: String, fingerprint: String) = "$nick $fingerprint" in trusted
        override fun setTrusted(networkId: String, nick: String, fingerprint: String, trusted: Boolean) {
            if (trusted) this.trusted += "$nick $fingerprint" else this.trusted -= "$nick $fingerprint"
        }
        override fun knows(networkId: String, nick: String) = trusted.any { it.startsWith("$nick ") }
    }

    /** A line on the wire: who sent it, to whom, and what. */
    private data class Wire(val from: String, val to: String, val line: String)

    private val wire = ArrayDeque<Wire>()
    private val aliceEvents = mutableListOf<OtrEvent>()
    private val bobEvents = mutableListOf<OtrEvent>()
    /** Whether each answers someone new: as most OTR clients do, until a test says otherwise. */
    private var aliceAnswers = OtrAnswer.AUTO
    private var bobAnswers = OtrAnswer.AUTO
    private val bobKeys = MemoryKeys()
    private val alice = OtrBridge("net", MemoryKeys(), answer = { aliceAnswers }, events = { aliceEvents += it }) { to, line -> wire += Wire("alice", to, line) }
    private val bob = OtrBridge("net", bobKeys, answer = { bobAnswers }, events = { bobEvents += it }) { to, line -> wire += Wire("bob", to, line) }
    /** What each side was shown, in order. */
    private val shownToBob = mutableListOf<OtrBridge.Received>()
    private val shownToAlice = mutableListOf<OtrBridge.Received>()

    private fun pump() {
        var guard = 0
        while (wire.isNotEmpty()) {
            check(guard++ < 200) { "OTR never settled" }
            val w = wire.removeFirst()
            if (w.to == "bob") bob.receive(w.from, w.line)?.let { shownToBob += it }
            else alice.receive(w.from, w.line)?.let { shownToAlice += it }
        }
    }

    private fun sendAliceToBob(text: String, max: Int = 380): Array<String>? {
        val parts = alice.encrypt("bob", text, max) ?: return null
        parts.forEach { wire += Wire("alice", "bob", it) }
        pump()
        return parts
    }

    private fun startEncrypted() {
        alice.start("bob")
        pump()
        assertEquals(State.ENCRYPTED, alice.state("bob"))
        assertEquals(State.ENCRYPTED, bob.state("alice"))
    }

    @Test
    fun plainMessagesFromStrangersPassThroughUntouched() {
        assertEquals(OtrBridge.Received("hi there", encrypted = false), bob.receive("carol", "hi there"))
        assertEquals(State.PLAINTEXT, bob.state("carol"))
        assertNull(alice.encrypt("carol", "hello", 380))
    }

    @Test
    fun aConversationStartsAndCarriesMessagesBothWays() {
        startEncrypted()
        assertTrue(aliceEvents.any { it is OtrEvent.Started && !it.verified && it.fingerprint == alice.theirFingerprint("bob") })
        assertTrue(bobEvents.any { it is OtrEvent.Started })
        assertEquals(bob.ourFingerprint(), alice.theirFingerprint("bob"))
        assertTrue(alice.theirFingerprint("bob")!!.matches(Regex("([0-9A-F]{8} ){4}[0-9A-F]{8}")))

        val parts = sendAliceToBob("hello bob")!!
        assertTrue(parts.all { it.startsWith("?OTR") })
        assertEquals(OtrBridge.Received("hello bob", encrypted = true), shownToBob.last())

        bob.encrypt("alice", "hi alice", 380)!!.forEach { wire += Wire("bob", "alice", it) }
        pump()
        assertEquals(OtrBridge.Received("hi alice", encrypted = true), shownToAlice.last())
    }

    @Test
    fun longMessagesAreFragmentedToFitALine() {
        startEncrypted()
        val long = "word ".repeat(300).trim()
        val parts = sendAliceToBob(long, max = 300)!!
        assertTrue(parts.size > 1)
        assertTrue(parts.all { it.length <= 300 })
        assertEquals(long, shownToBob.last().text)
        assertEquals(1, shownToBob.count { it.encrypted })
    }

    /** Alice's [text] for bob, encrypted in pieces of [max], not yet sent. */
    private fun piecesFor(text: String, max: Int = 300): List<String> = alice.encrypt("bob", text, max)!!.toList()

    /**
     * Pieces out of order, missing or malformed are dropped, as OTR says, with nothing shown and
     * nothing thrown; the conversation carries on, and the message sent again in order is read.
     */
    @Test
    fun fragmentsOutOfOrderOrMalformedAreDropped() {
        startEncrypted()
        val long = "word ".repeat(300).trim()
        val parts = piecesFor(long)
        assertTrue(parts.size > 2)
        val shown = shownToBob.size
        // The first missing, then all backwards.
        for (p in parts.drop(1)) assertNull(bob.receive("alice", p))
        for (p in parts.reversed()) assertNull(bob.receive("alice", p))
        // A piece number of 0 or past the count, no ending comma, not numbers, too many pieces,
        // a receiver tag that isn't a number, and nothing at all.
        for (bad in listOf("?OTR,0,2,x,", "?OTR,3,2,x,", "?OTR,1,2,x", "?OTR,a,b,x,", "?OTR,1,99999,x,", "?OTR|zz|qq,1,2,x,", "?OTR|", "?OTR,")) {
            assertNull(bad, bob.receive("alice", bad))
        }
        assertEquals(shown, shownToBob.size)
        assertEquals(State.ENCRYPTED, bob.state("alice"))
        // Whole and in order, it's read.
        for (p in piecesFor(long)) bob.receive("alice", p)?.let { shownToBob += it }
        assertEquals(OtrBridge.Received(long, encrypted = true), shownToBob.last())
    }

    /** An encrypted message cut short, or not one at all, shows nothing, says it couldn't be read, and throws nothing. */
    @Test
    fun aDamagedEncryptedMessageIsntShown() {
        startEncrypted()
        val whole = piecesFor("meet at noon", max = 10_000).single()
        val shown = shownToBob.size
        for (bad in listOf(whole.substring(0, whole.length / 2) + ".", "?OTR:AAMD.", "?OTR:!!!!.", "?OTR:")) {
            assertNull(bad, bob.receive("alice", bad))
        }
        assertEquals(shown, shownToBob.size)
        assertTrue(bobEvents.any { it is OtrEvent.Error })
        assertEquals(State.ENCRYPTED, bob.state("alice"))
        // The conversation carries on.
        sendAliceToBob("still here")
        assertEquals(OtrBridge.Received("still here", encrypted = true), shownToBob.last())
    }

    @Test
    fun actionsTravelAsSlashMe() {
        startEncrypted()
        sendAliceToBob("\u0001ACTION waves\u0001")
        assertEquals("\u0001ACTION waves\u0001", shownToBob.last().text)
    }

    @Test
    fun verifyingWithTheRightAnswerTrustsTheKey() {
        startEncrypted()
        alice.verify("bob", "Name of my cat?", "rex")
        pump()
        val asked = bobEvents.filterIsInstance<OtrEvent.SmpAsked>().single()
        assertEquals("Name of my cat?", asked.question)
        assertEquals(true to "Name of my cat?", bob.pendingQuestion("alice"))
        assertTrue(bob.answer("alice", "rex"))
        pump()
        assertTrue(aliceEvents.any { it is OtrEvent.SmpResult && it.success })
        assertTrue(alice.isVerified("bob"))
        assertFalse(bob.pendingQuestion("alice").first)
    }

    @Test
    fun answeringTheirQuestionDoesntTrustTheirKey() {
        startEncrypted()
        // A question alice chose, and knows the answer to.
        alice.verify("bob", "What is 2 and 2?", "4")
        pump()
        assertTrue(bob.answer("alice", "4"))
        pump()
        // It shows alice that bob knows the answer, and bob nothing about alice.
        assertTrue(alice.isVerified("bob"))
        assertFalse(bob.isVerified("alice"))
        assertTrue(bobEvents.any { it is OtrEvent.SmpAnswered })
        assertTrue(bobEvents.none { it is OtrEvent.SmpResult })
    }

    @Test
    fun aSecretBothKnowTrustsBothKeys() {
        startEncrypted()
        alice.verify("bob", null, "rex")
        pump()
        assertTrue(bob.answer("alice", "rex"))
        pump()
        assertTrue(alice.isVerified("bob"))
        assertTrue(bob.isVerified("alice"))
        assertTrue(bobEvents.any { it is OtrEvent.SmpResult && it.success })
    }

    @Test
    fun aWrongAnswerFailsWithoutTrusting() {
        startEncrypted()
        alice.verify("bob", null, "rex")
        pump()
        assertEquals(null, bobEvents.filterIsInstance<OtrEvent.SmpAsked>().single().question)
        bob.answer("alice", "felix")
        pump()
        assertTrue(aliceEvents.any { it is OtrEvent.SmpResult && !it.success })
        assertFalse(alice.isVerified("bob"))
    }

    @Test
    fun aMessageThatOnlyMentionsOtrIsShownAsSent() {
        // From someone OTR has never been used with: their words, whatever they hold.
        for (text in listOf("do you use ?OTR", "?OTR", "try ?OTRv23? in your client", "it said ?OTR Error: no key", "?OTRv3")) {
            assertEquals(text, OtrBridge.Received(text, encrypted = false), bob.receive("carol", text))
        }
        assertEquals(emptyList<OtrEvent>(), bobEvents)
        // Nothing was answered, as a real request would be.
        assertTrue(wire.toString(), wire.isEmpty())
        assertEquals(State.PLAINTEXT, bob.state("carol"))
    }

    @Test
    fun aPlainMessageInAnEncryptedConversationIsShownAsSentAndSaid() {
        startEncrypted()
        bobEvents.clear()
        assertEquals(OtrBridge.Received("do you use ?OTR", encrypted = false), bob.receive("alice", "do you use ?OTR"))
        assertEquals(listOf<OtrEvent>(OtrEvent.Unencrypted("alice")), bobEvents)
        // A plain line that starts as an action is typed isn't one: only OTR's own lines carry actions so.
        assertEquals(OtrBridge.Received("/me waves", encrypted = false), bob.receive("alice", "/me waves"))
        assertEquals(State.ENCRYPTED, bob.state("alice"))
    }

    @Test
    fun aRealRequestStillStartsAConversation() {
        // As other clients send it: the request first, then words for clients without OTR.
        assertNull(bob.receive("alice", "?OTRv23? alice is asking for an Off-the-Record conversation."))
        pump()
        assertEquals(State.ENCRYPTED, bob.state("alice"))
    }

    @Test
    fun checkingAFingerprintByHandTrustsIt() {
        startEncrypted()
        assertFalse(alice.isVerified("bob"))
        assertTrue(alice.setTrusted("bob", true))
        assertTrue(alice.isVerified("bob"))
        alice.setTrusted("bob", false)
        assertFalse(alice.isVerified("bob"))
    }

    @Test
    fun whenTheyEndItNothingIsSentUntilYouDoToo() {
        startEncrypted()
        alice.end("bob")
        pump()
        assertEquals(State.PLAINTEXT, alice.state("bob"))
        assertTrue(aliceEvents.any { it is OtrEvent.Ended })
        assertEquals(State.FINISHED, bob.state("alice"))
        assertTrue(bobEvents.any { it is OtrEvent.EndedByPeer })
        assertEquals(0, bob.encrypt("alice", "still there?", 380)!!.size)
        assertTrue(bobEvents.any { it is OtrEvent.NotSent })
        bob.end("alice")
        assertEquals(State.PLAINTEXT, bob.state("alice"))
        assertNull(bob.encrypt("alice", "plain again", 380))
    }

    // Someone new asking for Off-the-Record: nothing of ours goes back until the user says so,
    // as answering shows them we use OTR and gives them our key.

    /** OTR's whitespace tag, offering versions 2 and 3, as a client adds it to ordinary words. */
    private val tag = " \t  \t\t\t\t \t \t \t  " + "  \t\t  \t " + "  \t\t  \t\t"

    /** Alice asks bob, and what bob answers is left on the wire. */
    private fun aliceAsks() {
        alice.start("bob")
        val ask = wire.removeFirst()
        assertEquals("bob", ask.to)
        bob.receive("alice", ask.line)?.let { shownToBob += it }
    }

    @Test
    fun askingIsTheDefault() {
        val keys = MemoryKeys()
        val events = mutableListOf<OtrEvent>()
        val carol = OtrBridge("net", keys, events = { events += it }) { to, line -> wire += Wire("carol", to, line) }
        assertNull(carol.receive("alice", "?OTRv23? alice is asking for an Off-the-Record conversation."))
        assertTrue(wire.toString(), wire.isEmpty())
        assertEquals(listOf<OtrEvent>(OtrEvent.Requested("alice")), events)
    }

    @Test
    fun aRequestFromSomeoneNewIsAskedAboutAndNotAnswered() {
        bobAnswers = OtrAnswer.ASK
        aliceAsks()
        assertTrue(wire.toString(), wire.isEmpty())
        assertEquals(listOf<OtrEvent>(OtrEvent.Requested("alice")), bobEvents)
        assertEquals(State.PLAINTEXT, bob.state("alice"))
        assertTrue(shownToBob.isEmpty())
    }

    @Test
    fun askingAgainIsntSaidAgain() {
        bobAnswers = OtrAnswer.ASK
        aliceAsks()
        aliceAsks()
        assertTrue(wire.toString(), wire.isEmpty())
        assertEquals(1, bobEvents.count { it is OtrEvent.Requested })
    }

    @Test
    fun acceptingStartsTheConversation() {
        bobAnswers = OtrAnswer.ASK
        aliceAsks()
        // Accepting is starting it, as if bob had begun.
        bob.start("alice")
        pump()
        assertEquals(State.ENCRYPTED, bob.state("alice"))
        assertEquals(State.ENCRYPTED, alice.state("bob"))
        // And what they say then is read.
        sendAliceToBob("now private")
        assertEquals(OtrBridge.Received("now private", encrypted = true), shownToBob.last())
    }

    @Test
    fun askingBothWaysStillStarts() {
        // Both ask about someone new: the one who starts it is answered by the one who accepts.
        aliceAnswers = OtrAnswer.ASK
        bobAnswers = OtrAnswer.ASK
        aliceAsks()
        bob.start("alice")
        pump()
        assertEquals(State.ENCRYPTED, bob.state("alice"))
        assertEquals(State.ENCRYPTED, alice.state("bob"))
        assertTrue(aliceEvents.none { it is OtrEvent.Requested })
    }

    @Test
    fun answeringAutomaticallyAnswersSomeoneNew() {
        bobAnswers = OtrAnswer.AUTO
        alice.start("bob")
        pump()
        assertEquals(State.ENCRYPTED, bob.state("alice"))
        assertTrue(bobEvents.none { it is OtrEvent.Requested })
    }

    @Test
    fun notAnsweringShowsTheRequestAsSentAndSaysNothing() {
        bobAnswers = OtrAnswer.NEVER
        val ask = "?OTRv23? alice is asking for an Off-the-Record conversation."
        assertEquals(OtrBridge.Received(ask, encrypted = false), bob.receive("alice", ask))
        assertTrue(wire.toString(), wire.isEmpty())
        assertTrue(bobEvents.toString(), bobEvents.isEmpty())
        // Starting it yourself still works.
        bob.start("alice")
        pump()
        assertEquals(State.ENCRYPTED, bob.state("alice"))
    }

    @Test
    fun someoneWhoseKeyIsTrustedIsAnsweredWithoutAsking() {
        bobAnswers = OtrAnswer.ASK
        bobKeys.trusted += "alice ${alice.ourFingerprint()}"
        alice.start("bob")
        pump()
        assertEquals(State.ENCRYPTED, bob.state("alice"))
        assertTrue(bobEvents.none { it is OtrEvent.Requested })
    }

    @Test
    fun theWhitespaceTagFromSomeoneNewIsAskedAboutAndTheWordsShown() {
        bobAnswers = OtrAnswer.ASK
        assertEquals(OtrBridge.Received("hello there", encrypted = false), bob.receive("alice", "hello$tag there"))
        assertTrue(wire.toString(), wire.isEmpty())
        assertEquals(listOf<OtrEvent>(OtrEvent.Requested("alice")), bobEvents)

        bobEvents.clear()
        bobAnswers = OtrAnswer.NEVER
        assertEquals(OtrBridge.Received("  spaced  out ", encrypted = false), bob.receive("carol", "  spaced  out $tag"))
        assertTrue(wire.toString(), wire.isEmpty())
        assertTrue(bobEvents.toString(), bobEvents.isEmpty())
        // Spaces typed after the tag are kept: only the tag goes.
        assertEquals(OtrBridge.Received("a        b", encrypted = false), bob.receive("dave", "a$tag        b"))
    }

    @Test
    fun aKeyExchangeFromSomeoneNewIsAskedAboutAndAcceptingCompletesIt() {
        bobAnswers = OtrAnswer.ASK
        // Alice's client starts the key exchange itself, as it does when asked: here by a
        // request that looks like bob's, which bob never sent.
        alice.receive("bob", "?OTRv3?")
        val commit = wire.removeFirst()
        assertTrue(commit.line, commit.line.startsWith("?OTR:AAMC"))
        assertNull(bob.receive("alice", commit.line))
        assertTrue(wire.toString(), wire.isEmpty())
        assertEquals(listOf<OtrEvent>(OtrEvent.Requested("alice")), bobEvents)

        bob.start("alice")
        pump()
        assertEquals(State.ENCRYPTED, bob.state("alice"))
        assertEquals(State.ENCRYPTED, alice.state("bob"))
    }

    @Test
    fun anOtrErrorFromSomeoneNewIsShownAndNotAnswered() {
        bobAnswers = OtrAnswer.ASK
        val error = "?OTR Error: You sent an encrypted message, but I can't read it."
        assertEquals(OtrBridge.Received(error, encrypted = false), bob.receive("alice", error))
        assertTrue(wire.toString(), wire.isEmpty())
        assertTrue(bobEvents.toString(), bobEvents.isEmpty())
    }

    @Test
    fun anEncryptedMessageFromSomeoneNewIsUnreadableAndNotAnswered() {
        startEncrypted()
        // Bob as a new install would be: nobody accepted yet.
        val carolEvents = mutableListOf<OtrEvent>()
        val carol = OtrBridge("net", MemoryKeys(), answer = { OtrAnswer.ASK }, events = { carolEvents += it }) { to, line -> wire += Wire("carol", to, line) }
        val parts = alice.encrypt("bob", "for bob only", 380)!!
        assertNull(carol.receive("alice", parts.single()))
        assertTrue(wire.toString(), wire.isEmpty())
        assertEquals(listOf<OtrEvent>(OtrEvent.Unreadable("alice")), carolEvents)
    }

    @Test
    fun aRequestFollowsANickChange() {
        bobAnswers = OtrAnswer.ASK
        aliceAsks()
        bob.onNickChange("alice", "alicia")
        assertNull(bob.receive("alicia", "?OTRv23?"))
        assertEquals(1, bobEvents.count { it is OtrEvent.Requested })
        assertTrue(wire.toString(), wire.isEmpty())
    }

    @Test
    fun aRequestAfterReconnectingIsSaidAgain() {
        bobAnswers = OtrAnswer.ASK
        aliceAsks()
        bob.clearRequests()
        aliceAsks()
        assertEquals(2, bobEvents.count { it is OtrEvent.Requested })
        assertTrue(wire.toString(), wire.isEmpty())
    }
}
