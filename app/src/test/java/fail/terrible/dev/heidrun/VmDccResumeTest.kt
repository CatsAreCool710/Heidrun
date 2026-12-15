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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.Socket
import kotlin.concurrent.thread

/**
 * A transfer carrying on from where it stopped, both ways: asking the sender to resume a file
 * kept in part, and resuming a file being sent when the other side asks.
 */
class VmDccResumeTest : VmTest() {
    private fun dcc(mode: DccSendMode = DccSendMode.AUTO) =
        app(settings = { copy(dccEnabled = true, dccSendMode = mode, dccIncomingPortMin = 42_000, dccIncomingPortMax = 42_100) })

    private val whole = ByteArray(10) { (it + 1).toByte() }

    private fun VmHarness.ctcp(text: String) = hear(":bob!b@host PRIVMSG me :\u0001$text\u0001")

    /** Bob's half of the file, kept from before, as [bytes] of it. */
    private fun VmHarness.keptPart(bytes: Int): File {
        val f = File(ctx.filesDir, "kept-notes.bin").apply { writeBytes(whole.copyOf(bytes)) }
        vm.dccPartials.put(PartialTransfer("bob", "notes.bin", whole.size.toLong(), f.path, bytes.toLong()))
        return f
    }

    private fun VmHarness.incoming() = vm.state.value.dccTransfers.filterIsInstance<DccTransferState.Incoming>().single()

    /** Bob connecting to the port the app answered with, sending [data], reading the ACKs. */
    private fun VmHarness.bobSends(data: ByteArray) {
        val reply = sent { it.startsWith("PRIVMSG bob :\u0001DCC SEND notes.bin ") }
        val f = reply.trimEnd('\u0001').split(' ')
        val port = f[f.size - 3].toInt()
        thread(isDaemon = true) {
            Socket("127.0.0.1", port).use { s ->
                s.getOutputStream().write(data)
                s.shutdownOutput()
                runCatching { while (s.getInputStream().read() >= 0) Unit }
            }
        }
        waitFor { incoming().let { it.done || it.error != null } }
    }

    @Test
    fun aKeptPartIsResumedWhereItStopped() {
        val h = dcc()
        val kept = h.keptPart(4)
        h.ctcp("DCC SEND notes.bin 2130706433 0 10 77")
        val offer = h.vm.state.value.dccOffers.single()
        assertEquals(4L, h.vm.getPartialFor(offer)?.receivedBytes)
        h.vm.acceptDccResume(offer)
        h.sent { it == "PRIVMSG bob :\u0001DCC RESUME notes.bin 0 4 77\u0001" }
        h.ctcp("DCC ACCEPT notes.bin 0 4 77")
        h.bobSends(whole.copyOfRange(4, 10))
        val t = h.incoming()
        assertEquals(null, t.error)
        assertEquals(4L, t.resumeOffset)
        assertEquals(10L, t.received)
        assertArrayEquals(whole, kept.readBytes())
    }

    @Test
    fun aSenderResumingEarlierIsFollowedAndThePartTrimmed() {
        val h = dcc()
        val kept = h.keptPart(6)
        h.ctcp("DCC SEND notes.bin 2130706433 0 10 77")
        h.vm.acceptDccResume(h.vm.state.value.dccOffers.single())
        h.sent { it.startsWith("PRIVMSG bob :\u0001DCC RESUME notes.bin 0 6 77") }
        // Bob goes back to a block boundary.
        h.ctcp("DCC ACCEPT notes.bin 0 2 77")
        h.bobSends(whole.copyOfRange(2, 10))
        assertEquals(null, h.incoming().error)
        assertArrayEquals(whole, kept.readBytes())
    }

    @Test
    fun aSenderAnsweringPastThePartIsHeldToIt() {
        val h = dcc()
        val kept = h.keptPart(4)
        h.ctcp("DCC SEND notes.bin 2130706433 0 10 77")
        h.vm.acceptDccResume(h.vm.state.value.dccOffers.single())
        h.sent { it.startsWith("PRIVMSG bob :\u0001DCC RESUME notes.bin 0 4 77") }
        // More than is kept can't be: it's taken as what is.
        h.ctcp("DCC ACCEPT notes.bin 0 8 77")
        h.bobSends(whole.copyOfRange(4, 10))
        assertEquals(4L, h.incoming().resumeOffset)
        assertArrayEquals(whole, kept.readBytes())
    }

    @Test
    fun anAcceptFromTheSameNickOnAnotherNetworkIsntTaken() {
        val h = dcc()
        val kept = h.keptPart(4)
        h.ctcp("DCC SEND notes.bin 2130706433 0 10 77")
        h.vm.acceptDccResume(h.vm.state.value.dccOffers.single())
        h.sent { it == "PRIVMSG bob :\u0001DCC RESUME notes.bin 0 4 77\u0001" }
        // Someone else called bob, on another network, answers first with an offset of his own.
        h.vm.handleMessageEvent("elsewhere", IrcEvent.DccAcceptResponse("bob", DccAccept("notes.bin", 0, 2, 77)))
        h.ctcp("DCC ACCEPT notes.bin 0 4 77")
        h.bobSends(whole.copyOfRange(4, 10))
        assertEquals(4L, h.incoming().resumeOffset)
        assertArrayEquals(whole, kept.readBytes())
    }

    @Test
    fun withNothingKeptItsAFreshTransfer() {
        val h = dcc()
        h.ctcp("DCC SEND notes.bin 2130706433 0 10 77")
        h.vm.acceptDccResume(h.vm.state.value.dccOffers.single())
        h.bobSends(whole)
        assertEquals(null, h.incoming().error)
        assertEquals(0L, h.incoming().resumeOffset)
        assertTrue(h.server.pending().none { "DCC RESUME" in it })
    }

    // ---- sending ----

    /** Offers [file] to bob actively; the port the app listens on. */
    private fun VmHarness.offerActively(file: File): Int {
        vm.sendDccFile(android.net.Uri.fromFile(file), "bob", netId)
        val offer = sent { it.startsWith("PRIVMSG bob :\u0001DCC SEND ${file.name} ") }
        val f = offer.trimEnd('\u0001').split(' ')
        return f[f.size - 2].toInt()
    }

    private fun VmHarness.outgoing() = vm.state.value.dccTransfers.filterIsInstance<DccTransferState.Outgoing>().single()

    /** Bob connecting to [port] and taking what's sent until it's [want] bytes, acking each. */
    private fun receive(port: Int, start: Long, want: Int): ByteArray {
        val got = ByteArrayOutputStream()
        Socket("127.0.0.1", port).use { s ->
            val inp = s.getInputStream(); val out = s.getOutputStream()
            val buf = ByteArray(64)
            while (got.size() < want) {
                val n = inp.read(buf); if (n < 0) break
                got.write(buf, 0, n)
                val ack = start + got.size()
                out.write(byteArrayOf((ack shr 24).toByte(), (ack shr 16).toByte(), (ack shr 8).toByte(), ack.toByte()))
            }
        }
        return got.toByteArray()
    }

    @Test
    fun aFileSentAgainIsANewTransferAndTheFirstStaysAsItEnded() {
        val h = dcc(DccSendMode.ACTIVE)
        val file = File(h.ctx.cacheDir, "notes.bin").apply { writeBytes(whole) }
        val outs = { h.vm.state.value.dccTransfers.filterIsInstance<DccTransferState.Outgoing>() }
        receive(h.offerActively(file), 0, 10)
        h.waitFor { outs().single().done }
        // Its copy for sending gone, the same file to bob again goes by the same name.
        h.waitFor { !File(h.ctx.cacheDir, "dcc_out/notes.bin").exists() }
        h.vm.sendDccFile(android.net.Uri.fromFile(file), "bob", h.netId)
        h.waitFor { outs().size == 2 }
        assertEquals(outs()[0].filename, outs()[1].filename)
        // Cancelling the second ends the second; the first, sent whole, is as it was.
        h.vm.cancelOutgoingDcc(outs()[1])
        h.waitFor { outs()[1].error != null }
        h.waitFor { h.lines("*server*").any { "DCC send cancelled" in it } }
        assertEquals(null, outs()[0].error)
        assertEquals(10L, outs()[0].bytesSent)
    }

    @Test
    fun whenBobAsksASendCarriesOnWhereHeStopped() {
        val h = dcc(DccSendMode.ACTIVE)
        val file = File(h.ctx.cacheDir, "notes.bin").apply { writeBytes(whole) }
        val port = h.offerActively(file)
        h.ctcp("DCC RESUME notes.bin $port 3")
        h.sent { it == "PRIVMSG bob :\u0001DCC ACCEPT notes.bin $port 3\u0001" }
        val got = receive(port, 3, 7)
        assertArrayEquals(whole.copyOfRange(3, 10), got)
        h.waitFor { h.outgoing().done }
        assertEquals(3L, h.outgoing().resumeOffset)
        assertEquals(null, h.outgoing().error)
    }

    @Test
    fun aResumeThatMatchesNothingOrIsOutOfRangeIsIgnored() {
        val h = dcc(DccSendMode.ACTIVE)
        val file = File(h.ctx.cacheDir, "notes.bin").apply { writeBytes(whole) }
        val port = h.offerActively(file)
        h.ctcp("DCC RESUME other.bin $port 3")
        h.ctcp("DCC RESUME notes.bin ${port + 1} 3")
        h.ctcp("DCC RESUME notes.bin $port 10")
        h.ctcp("DCC RESUME notes.bin $port -1")
        assertTrue(h.server.pending().none { "DCC ACCEPT" in it })
        assertTrue(h.lines("*server*").any { "other.bin" in it })
        assertTrue(h.lines("*server*").any { "10" in it && "bob" in it && "RESUME" in it })
        // And from someone else, for bob's file, nothing either.
        h.hear(":carol!c@host PRIVMSG me :\u0001DCC RESUME notes.bin $port 3\u0001")
        assertTrue(h.server.pending().none { "DCC ACCEPT" in it })
        // The send itself is untouched.
        assertArrayEquals(whole, receive(port, 0, 10))
    }
}
