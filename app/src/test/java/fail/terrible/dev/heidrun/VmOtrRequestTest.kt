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

import fail.terrible.dev.heidrun.crypto.OtrAnswer
import fail.terrible.dev.heidrun.crypto.OtrBridge
import fail.terrible.dev.heidrun.crypto.OtrBridge.State
import fail.terrible.dev.heidrun.crypto.OtrKeyStore
import fail.terrible.dev.heidrun.data.AutoJoinChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator

/**
 * Bob, whom we've never verified, asks for Off-the-Record. Nothing of ours goes back until we
 * accept, unless the setting says to answer; the conversation says he asked.
 */
class VmOtrRequestTest : VmTest() {
    private class Keys : OtrKeyStore {
        private val kp = KeyPairGenerator.getInstance("DSA").apply { initialize(1024) }.generateKeyPair()
        override fun keyPair() = kp
        override fun isTrusted(networkId: String, nick: String, fingerprint: String) = false
        override fun setTrusted(networkId: String, nick: String, fingerprint: String, trusted: Boolean) {}
        override fun knows(networkId: String, nick: String) = false
    }

    /** Bob's client, which answers at once; his lines go to the app as the server would, and the app's to him. */
    private class Bob(val h: VmHarness) {
        val toApp = ArrayDeque<String>()
        val otr = OtrBridge("theirs", Keys(), answer = { OtrAnswer.AUTO }, events = {}) { _, line -> toApp += line }
        private var relayed = 0

        fun pump(until: () -> Boolean) = h.waitFor {
            val fromApp = h.server.pending().filter { it.startsWith("PRIVMSG bob :") }
            fromApp.drop(relayed).forEach { otr.receive("me", it.substringAfter(" :")) }
            relayed = fromApp.size
            while (toApp.isNotEmpty()) h.server.send(":bob!b@h PRIVMSG me :${toApp.removeFirst()}")
            until()
        }

        /** Bob asks for OTR, and the app has had his request. */
        fun asks() {
            otr.start("me")
            while (toApp.isNotEmpty()) h.hear(":bob!b@h PRIVMSG me :${toApp.removeFirst()}")
        }
    }

    private fun withBob(answer: OtrAnswer? = null, ignored: Boolean = false): VmHarness = app(
        network = { channel("#c", "bob") },
        // Unpaced, as the key exchange's long lines would otherwise wait their turn for seconds.
        profile = {
            copy(autoJoin = listOf(AutoJoinChannel("#c")), sendPace = SendPace.OFF)
                .let { if (ignored) it.copy(ignoredNicks = listOf("bob")) else it }
        },
        settings = { if (answer != null) copy(encryption = encryption.copy(otrAnswer = answer)) else this },
    ).also { h -> h.waitFor { h.buffer("#c") != null } }

    private fun VmHarness.nothingSentToBob() {
        hear(":srv NOTICE me :settled")
        assertTrue(server.pending().toString(), server.pending().none { it.startsWith("PRIVMSG bob ") })
    }

    @Test
    fun aRequestIsSaidInTheConversationAndNotAnswered() {
        val h = withBob()
        val bob = Bob(h)
        bob.asks()
        val said = h.ctx.getString(R.string.vm_otr_requested, "bob")
        h.waitFor { h.lines("bob").any { said in it } }
        h.nothingSentToBob()
        val line = h.buffer("bob")!!.messages.single { said in it.text }
        assertTrue(line.otrRequest)
        // It counts as something new from bob.
        assertTrue(h.buffer("bob")!!.unread > 0)

        // Asking again adds no second line.
        bob.asks()
        h.nothingSentToBob()
        assertEquals(1, h.lines("bob").count { said in it })

        // Accepting from the line starts it with him.
        h.vm.otrAcceptRequest(h.vm.bufKey(h.netId, "bob"))
        bob.pump { h.vm.otrState(h.netId, "bob") == State.ENCRYPTED && bob.otr.state("me") == State.ENCRYPTED }
    }

    @Test
    fun answeringAutomaticallyStartsItAtOnce() {
        val h = withBob(OtrAnswer.AUTO)
        val bob = Bob(h)
        bob.otr.start("me")
        bob.pump { h.vm.otrState(h.netId, "bob") == State.ENCRYPTED && bob.otr.state("me") == State.ENCRYPTED }
        val said = h.ctx.getString(R.string.vm_otr_requested, "bob")
        assertTrue(h.lines("bob").none { said in it })
    }

    @Test
    fun notAnsweringShowsWhatTheySentAndSendsNothing() {
        val h = withBob(OtrAnswer.NEVER)
        val bob = Bob(h)
        bob.asks()
        h.waitFor { h.lines("bob").any { it.contains("?OTRv") } }
        h.nothingSentToBob()
        val said = h.ctx.getString(R.string.vm_otr_requested, "bob")
        assertTrue(h.lines("bob").none { said in it })
    }

    @Test
    fun someoneIgnoredGetsNoLineAndNoAnswer() {
        val h = withBob(ignored = true)
        Bob(h).asks()
        h.nothingSentToBob()
        val said = h.ctx.getString(R.string.vm_otr_requested, "bob")
        assertTrue(h.vm.state.value.buffers.values.none { b -> b.messages.any { said in it.text } })
    }

    @Test
    fun theRequestFollowsANickChange() {
        val h = withBob()
        val bob = Bob(h)
        bob.asks()
        val said = h.ctx.getString(R.string.vm_otr_requested, "bob")
        h.waitFor { h.lines("bob").any { said in it } }
        h.hear(":bob!b@h NICK robert")
        h.waitFor { h.buffer("robert") != null }
        // Asking again under the new nick isn't said again: the request waiting is his.
        bob.otr.start("me")
        while (bob.toApp.isNotEmpty()) h.hear(":robert!b@h PRIVMSG me :${bob.toApp.removeFirst()}")
        h.hear(":srv NOTICE me :settled")
        assertEquals(1, h.lines("robert").count { said in it })
        assertTrue(h.server.pending().none { it.startsWith("PRIVMSG robert ") })
    }
}
