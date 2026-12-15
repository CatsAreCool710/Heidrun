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

import fail.terrible.dev.heidrun.crypto.E2eScheme
import fail.terrible.dev.heidrun.crypto.OtrAnswer
import fail.terrible.dev.heidrun.crypto.OtrBridge
import fail.terrible.dev.heidrun.crypto.OtrKeyStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.util.concurrent.Executors

/** OTR through the IRC client: "me" on Heidrun, "bob" on another OTR client behind the server. */
class IrcClientOtrTest {

    private class MemoryKeys : OtrKeyStore {
        private val kp = KeyPairGenerator.getInstance("DSA").apply { initialize(1024) }.generateKeyPair()
        override fun keyPair() = kp
        override fun isTrusted(networkId: String, nick: String, fingerprint: String) = false
        override fun setTrusted(networkId: String, nick: String, fingerprint: String, trusted: Boolean) {}
        override fun knows(networkId: String, nick: String) = false
    }

    private val h = IrcTestHarness("echo-message message-tags server-time")
    private val sender = Executors.newSingleThreadExecutor()
    private val events = mutableListOf<OtrBridge.OtrEvent>()
    /** Whether we answer someone new: at once, as other OTR clients do, until a test says otherwise. */
    @Volatile private var answer = OtrAnswer.AUTO
    private val me = OtrBridge("net", MemoryKeys(), answer = { answer }, events = { synchronized(events) { events += it } }) { nick, line ->
        // As the ViewModel does: OTR's own lines go out in order through the client.
        CoroutineScope(sender.asCoroutineDispatcher()).launch { h.client.sendRaw("PRIVMSG $nick :$line") }
    }
    /** Lines bob's client sends, to be delivered to us. */
    private val toMe = ArrayDeque<String>()
    private val bob = OtrBridge("net", MemoryKeys(), answer = { OtrAnswer.AUTO }, events = {}) { _, line -> toMe += line }
    private val bobSaw = mutableListOf<OtrBridge.Received>()

    init { h.client.otr = me }

    @After
    fun tearDown() {
        h.close()
        sender.shutdownNow()
    }

    /** Delivers bob's lines to us and ours to bob, until both are quiet. */
    private fun exchange(rounds: Int = 12) {
        repeat(rounds) {
            while (toMe.isNotEmpty()) h.server.send(":bob!b@host PRIVMSG me :${toMe.removeFirst()}")
            h.sync("round$it")
            Thread.sleep(50)
            for (line in h.server.pending().filter { it.startsWith("PRIVMSG bob :") }) {
                h.server.expect { it == line }
                bob.receive("me", line.removePrefix("PRIVMSG bob :"))?.let { bobSaw += it }
            }
        }
    }

    /** Exchanges until [done], as a busy machine can take more rounds than a quiet one. */
    private fun exchangeUntil(timeoutMs: Long = 10_000, done: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!done()) {
            check(System.currentTimeMillis() < deadline) { "timed out exchanging OTR lines" }
            exchange(1)
        }
    }

    @Test
    fun aConversationBobStartsIsEncryptedBothWays() {
        bob.start("me")
        exchange()
        assertEquals(OtrBridge.State.ENCRYPTED, me.state("bob"))
        assertTrue(h.client.otrActive("bob"))
        assertFalse(h.client.multilineSendAvailable("bob"))

        // What we send goes out as OTR, and bob reads it.
        h.run { h.client.privmsg("bob", "hello from Heidrun") }
        exchangeUntil { bobSaw.isNotEmpty() }
        assertEquals(OtrBridge.Received("hello from Heidrun", encrypted = true), bobSaw.last())

        // What bob sends arrives as a chat message, decrypted and marked.
        bob.encrypt("me", "hi back", 350)!!.forEach { toMe += it }
        exchange(2)
        val msg = h.await<IrcEvent.ChatMessage> { it.text == "hi back" }
        assertEquals(E2eScheme.OTR, msg.encryption)
        assertTrue(msg.isPrivate)
        // None of OTR's own lines showed up as messages.
        assertFalse(h.events.any { it is IrcEvent.ChatMessage && it.text.contains("?OTR") })
    }

    @Test
    fun aLongMessageGoesInFragmentsThatFitALine() {
        bob.start("me")
        exchange()
        val long = "lorem ipsum ".repeat(120).trim()
        h.run { h.client.privmsg("bob", long) }
        exchangeUntil { bobSaw.isNotEmpty() }
        val sent = bobSaw.last()
        assertEquals(long, sent.text)
        assertTrue(sent.encrypted)
    }

    @Test
    fun aDccOfferGoesInTheClearForBobsClientToAnswer() {
        bob.start("me")
        exchange()
        assertEquals(OtrBridge.State.ENCRYPTED, me.state("bob"))
        // A CTCP other than ACTION is for bob's client, not for bob to read.
        val offer = "\u0001DCC SEND file.txt 2130706433 5000 12\u0001"
        h.run { h.client.privmsg("bob", offer) }
        h.server.expect { it == "PRIVMSG bob :$offer" }
    }

    @Test
    fun someoneIgnoredGetsNoKeyExchange() {
        h.client.otrIgnored = { nick, _ -> nick == "bob" }
        bob.start("me")
        exchange(4)
        // Nothing of ours went back: no key exchange, and so nothing that shows our key.
        assertEquals(OtrBridge.State.PLAINTEXT, me.state("bob"))
        assertEquals(OtrBridge.State.PLAINTEXT, bob.state("me"))
        // Their OTR lines aren't shown as messages either.
        assertFalse(h.events.any { it is IrcEvent.ChatMessage && it.text.contains("?OTR") })
    }

    @Test
    fun someoneNewIsAskedAboutAndGetsNoKeyExchange() {
        answer = OtrAnswer.ASK
        bob.start("me")
        exchange(4)
        // Nothing of ours went back, so bob has no key of ours; the request waits for us.
        assertEquals(OtrBridge.State.PLAINTEXT, me.state("bob"))
        assertEquals(OtrBridge.State.PLAINTEXT, bob.state("me"))
        assertEquals(listOf<OtrBridge.OtrEvent>(OtrBridge.OtrEvent.Requested("bob")), synchronized(events) { events.toList() })
        assertFalse(h.events.any { it is IrcEvent.ChatMessage && it.text.contains("?OTR") })

        // Accepting it starts the conversation.
        me.start("bob")
        exchangeUntil { me.state("bob") == OtrBridge.State.ENCRYPTED && bob.state("me") == OtrBridge.State.ENCRYPTED }
    }

    @Test
    fun someoneIgnoredIsntAskedAbout() {
        answer = OtrAnswer.ASK
        h.client.otrIgnored = { nick, _ -> nick == "bob" }
        bob.start("me")
        exchange(4)
        assertEquals(OtrBridge.State.PLAINTEXT, bob.state("me"))
        assertTrue(synchronized(events) { events.none { it is OtrBridge.OtrEvent.Requested } })
    }
}
