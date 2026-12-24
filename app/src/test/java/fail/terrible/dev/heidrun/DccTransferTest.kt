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

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Files sent and received over DCC, with a peer on this machine at the other end of a real socket:
 * the bytes arrive whole, ACKs count them, a resume picks up where it left off, a sender that
 * stops short or sends nothing is a failure, and a loopback address is never connected to.
 * Android 9, so a received file is a plain file in Downloads.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class DccTransferTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val dcc = DccManager(ctx)

    private val ports = 41_500 to 41_600
    private fun bytes(n: Int) = ByteArray(n) { (it * 7 + 3).toByte() }

    private fun tempFile(content: ByteArray) =
        File.createTempFile("dcc", ".bin").apply { writeBytes(content); deleteOnExit() }

    /** A peer that connects to us on [port], in its own thread, running [talk]. */
    private fun peer(port: Int, talk: (Socket) -> Unit): Thread = thread(isDaemon = true) {
        Socket("127.0.0.1", port).use { s -> s.soTimeout = 10_000; talk(s) }
    }

    /** Read [n] bytes as a receiver would, sending a 4-byte ACK in [order] after each chunk. */
    private fun receiveAndAck(s: Socket, n: Int, order: ByteOrder = ByteOrder.BIG_ENDIAN, from: Long = 0): ByteArray {
        val inp = s.getInputStream()
        val out = s.getOutputStream()
        val got = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (got.size() < n) {
            val r = inp.read(buf)
            if (r < 0) break
            got.write(buf, 0, r)
            out.write(ByteBuffer.allocate(4).order(order).putInt((from + got.size()).toInt()).array())
        }
        return got.toByteArray()
    }

    /** Read 4-byte big-endian ACKs until the receiver closes. */
    private fun acks(s: Socket): List<Long> {
        val inp = DataInputStream(s.getInputStream())
        val all = mutableListOf<Long>()
        while (true) {
            all += try { inp.readInt().toLong() and 0xFFFFFFFFL } catch (_: java.io.IOException) { break }
        }
        return all
    }

    private fun passiveOffer(size: Long, name: String = "notes.bin") =
        DccOffer(from = "bob", filename = name, ip = "0", port = 0, size = size, token = 77)

    /** Receive [offer] passively, with [send] playing the sender once we listen. */
    private fun receivePassive(
        offer: DccOffer,
        resumeOffset: Long = 0,
        resumePath: String? = null,
        send: (Socket) -> Unit,
    ): String = runBlocking {
        var sender: Thread? = null
        try {
            withTimeout(20_000) {
                dcc.receivePassive(
                    offer = offer, portMin = ports.first, portMax = ports.second, customFolderUri = null,
                    resumeOffset = resumeOffset, resumeSavedPath = resumePath,
                    onListening = { _, port, size, token ->
                        assertEquals(offer.size, size)
                        assertEquals(offer.token, token)
                        sender = peer(port, send)
                    },
                ) { _, _ -> }
            }
        } finally {
            sender?.join(5_000)
        }
    }

    @Test
    fun aSentFileArrivesWholeAndItsAcksEndIt() {
        val data = bytes(100_000)
        val got = CompletableDeferred<ByteArray>()
        val progress = mutableListOf<Long>()
        val started = System.currentTimeMillis()
        runBlocking {
            dcc.sendFile(
                file = tempFile(data), portMin = ports.first, portMax = ports.second,
                onClient = { _, port, size ->
                    assertEquals(100_000L, size)
                    peer(port) { s -> got.complete(receiveAndAck(s, data.size)) }
                },
            ) { sent, _ -> progress += sent }
        }
        assertArrayEquals(data, runBlocking { got.await() })
        assertEquals(100_000L, progress.last())
        // Ended by the last ACK, not the 10-second wait for one.
        assertTrue(System.currentTimeMillis() - started < 8_000)
    }

    @Test
    fun littleEndianAcksAreUnderstoodToo() {
        val data = bytes(50_000)
        val started = System.currentTimeMillis()
        runBlocking {
            dcc.sendFile(
                file = tempFile(data), portMin = ports.first, portMax = ports.second,
                onClient = { _, port, _ ->
                    peer(port) { s ->
                        receiveAndAck(s, data.size, ByteOrder.LITTLE_ENDIAN)
                        // Stay open: only the right final ACK ends the send early.
                        Thread.sleep(9_000)
                    }
                },
            ) { _, _ -> }
        }
        assertTrue(System.currentTimeMillis() - started < 8_000)
    }

    @Test
    fun aResumedSendStartsAtTheAgreedOffset() {
        val data = bytes(10_000)
        val got = CompletableDeferred<ByteArray>()
        runBlocking {
            dcc.sendFile(
                file = tempFile(data), portMin = ports.first, portMax = ports.second,
                onClient = { _, port, _ -> peer(port) { s -> got.complete(receiveAndAck(s, 6_000, from = 4_000)) } },
                awaitStartOffset = { 4_000L },
            ) { _, _ -> }
        }
        assertArrayEquals(data.copyOfRange(4_000, 10_000), runBlocking { got.await() })
    }

    @Test
    fun aPassiveReceiveSavesTheFileAndAcksEveryByte() {
        val data = bytes(70_000)
        val acked = CompletableDeferred<List<Long>>()
        val path = receivePassive(passiveOffer(70_000)) { s ->
            s.getOutputStream().write(data)
            s.shutdownOutput()
            acked.complete(acks(s))
        }
        assertArrayEquals(data, File(path).readBytes())
        val a = runBlocking { acked.await() }
        assertEquals(70_000L, a.last())
        assertEquals(a, a.sorted())
        File(path).delete()
    }

    @Test
    fun aSenderThatStopsShortIsAFailureAndThePieceIsDeleted() {
        var saved: String? = null
        try {
            runBlocking {
                withTimeout(20_000) {
                    dcc.receivePassive(
                        offer = passiveOffer(1_000, "short.bin"), portMin = ports.first, portMax = ports.second,
                        customFolderUri = null, onSavedPath = { saved = it },
                        // Closed cleanly, its ACKs read, rather than reset.
                        onListening = { _, port, _, _ -> peer(port) { s -> s.getOutputStream().write(bytes(400)); s.shutdownOutput(); acks(s) } },
                    ) { _, _ -> }
                }
            }
            fail("a short file was taken as whole")
        } catch (e: DccIncompleteException) {
            assertEquals(400L, e.received)
            assertEquals(1_000L, e.expected)
        }
        assertFalse(File(saved!!).exists())
    }

    @Test
    fun aSenderThatSendsNothingIsAFailureNotAnEmptySuccess() {
        var saved: String? = null
        try {
            runBlocking {
                withTimeout(20_000) {
                    dcc.receivePassive(
                        offer = passiveOffer(1_000, "nothing.bin"), portMin = ports.first, portMax = ports.second,
                        customFolderUri = null, onSavedPath = { saved = it },
                        onListening = { _, port, _, _ -> peer(port) { } },
                    ) { _, _ -> }
                }
            }
            fail("a file that never came was reported as received")
        } catch (e: DccIncompleteException) {
            assertEquals(0L, e.received)
        }
        assertFalse(File(saved!!).exists())
    }

    @Test
    fun aSenderThatGoesQuietIsAFailureNotForeverInProgress() {
        dcc.stallTimeoutMs = 1_000
        val started = System.currentTimeMillis()
        try {
            runBlocking {
                withTimeout(20_000) {
                    dcc.receivePassive(
                        offer = passiveOffer(1_000, "quiet.bin"), portMin = ports.first, portMax = ports.second,
                        customFolderUri = null,
                        // Some bytes, then nothing, with the connection left open, as when it died.
                        onListening = { _, port, _, _ -> peer(port) { s -> s.getOutputStream().write(bytes(400)); Thread.sleep(8_000) } },
                    ) { _, _ -> }
                }
            }
            fail("a transfer that stopped was never ended")
        } catch (e: java.io.IOException) {
            assertTrue(e.toString(), e.message.orEmpty().contains("nothing arrived"))
        }
        assertTrue(System.currentTimeMillis() - started < 6_000)
    }

    /** Storage that takes nothing until [letGo], however it's asked to stop, as a hung provider does. */
    private class StuckStorage : java.io.OutputStream() {
        @Volatile lateinit var to: java.io.OutputStream
        val reached = CountDownLatch(1)
        val letGo = CountDownLatch(1)
        val closed = CountDownLatch(1)
        /** The threads that wrote, flushed or closed it. */
        val usedBy: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

        private fun stuck() {
            usedBy += Thread.currentThread().name
            reached.countDown()
            var interrupted = false
            while (true) try { letGo.await(); break } catch (_: InterruptedException) { interrupted = true }
            if (interrupted) Thread.currentThread().interrupt()
        }

        override fun write(b: Int) { stuck(); to.write(b) }
        override fun write(b: ByteArray, off: Int, len: Int) { stuck(); to.write(b, off, len) }
        override fun flush() { stuck(); to.flush() }
        override fun close() { stuck(); to.close(); closed.countDown() }
    }

    /** A passive receive into [StuckStorage], from a sender with more to send than can wait for it. */
    private fun receiveIntoStuckStorage(test: suspend (kotlinx.coroutines.Deferred<Throwable?>, sent: java.util.concurrent.atomic.AtomicLong) -> Unit) {
        val storage = StuckStorage()
        val sent = java.util.concurrent.atomic.AtomicLong()
        var saved: String? = null
        dcc.toStorage = { storage.apply { to = it } }
        val scope = CoroutineScope(Dispatchers.IO)
        try {
            val transfer = scope.async {
                runCatching {
                    dcc.receivePassive(
                        offer = passiveOffer(64_000_000, "stuck.bin"), portMin = ports.first, portMax = ports.second,
                        customFolderUri = null, onSavedPath = { saved = it },
                        onListening = { _, port, _, _ ->
                            peer(port) { s -> runCatching { repeat(1_000) { s.getOutputStream().write(bytes(64_000)); sent.addAndGet(64_000) } } }
                        },
                    ) { _, _ -> }
                }.exceptionOrNull()
            }
            runBlocking {
                assertTrue(storage.reached.await(20, TimeUnit.SECONDS))
                test(transfer, sent)
            }
            // Let go, the writer closes the file itself, and nothing else ever touched it.
            storage.letGo.countDown()
            assertTrue(storage.closed.await(10, TimeUnit.SECONDS))
            assertEquals(setOf("dcc-writer"), storage.usedBy.toSet())
        } finally {
            storage.letGo.countDown()
            scope.cancel()
            saved?.let { File(it).delete() }
        }
    }

    @Test
    fun aTransferWhoseStorageIsStuckCanStillBeCancelled() = receiveIntoStuckStorage { transfer, sent ->
        // Until all that can wait for the storage does, and the sender waits too.
        var before = -1L
        while (sent.get() != before) { before = sent.get(); delay(500) }
        transfer.cancel()
        withTimeout(8_000) { transfer.join() }
    }

    @Test
    fun aTransferWhoseStorageStaysStuckFails() {
        dcc.stallTimeoutMs = 1_000
        receiveIntoStuckStorage { transfer, _ ->
            val failure = withTimeout(8_000) { transfer.await() }
            assertTrue(failure.toString(), failure!!.message.orEmpty().contains("saving the file stalled"))
        }
    }

    @Test
    fun noMoreThanTheOfferedSizeIsSaved() {
        val path = receivePassive(passiveOffer(500, "capped.bin")) { s ->
            runCatching { s.getOutputStream().write(bytes(5_000)) }
        }
        assertArrayEquals(bytes(500), File(path).readBytes())
        File(path).delete()
    }

    @Test
    fun aResumedReceiveAddsToThePieceAndAcksTheWholeFile() {
        val data = bytes(9_000)
        val piece = File(ctx.cacheDir, "resume.bin").apply { writeBytes(data.copyOf(3_000)) }
        val acked = CompletableDeferred<List<Long>>()
        val path = receivePassive(passiveOffer(9_000, "resume.bin"), resumeOffset = 3_000, resumePath = piece.path) { s ->
            s.getOutputStream().write(data, 3_000, 6_000)
            s.shutdownOutput()
            acked.complete(acks(s))
        }
        assertEquals(piece.path, path)
        assertArrayEquals(data, piece.readBytes())
        val a = runBlocking { acked.await() }
        assertTrue(a.first() > 3_000)
        assertEquals(9_000L, a.last())
        piece.delete()
    }

    @Test
    fun aFileOfUnknownSizeIsAckedIn32Bits() {
        // As irssi, HexChat and KVIrc ack it: their senders read 4 bytes.
        val data = bytes(1_234)
        val acked = CompletableDeferred<List<Long>>()
        val path = receivePassive(passiveOffer(0, "unknown.bin")) { s ->
            s.getOutputStream().write(data)
            s.shutdownOutput()
            val inp = DataInputStream(s.getInputStream())
            val all = mutableListOf<Long>()
            while (true) all += try { inp.readInt().toLong() and 0xFFFFFFFFL } catch (_: java.io.IOException) { break }
            acked.complete(all)
        }
        assertArrayEquals(data, File(path).readBytes())
        val all = runBlocking { acked.await() }
        assertEquals(all.toString(), 1_234L, all.last())
        assertTrue(all.toString(), all.all { it in 1..1_234 })
        File(path).delete()
    }

    @Test
    fun aPassiveOfferNeedsPortZeroAndAToken() {
        for (bad in listOf(passiveOffer(10).copy(port = 5000), passiveOffer(10).copy(token = null))) {
            try {
                runBlocking { dcc.receivePassive(offer = bad, portMin = ports.first, portMax = ports.second, customFolderUri = null, onListening = { _, _, _, _ -> }) { _, _ -> } }
                fail("accepted $bad")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test
    fun aLoopbackAddressIsNeverConnectedTo() {
        val listener = ServerSocket(0)
        var connected = false
        val t = thread(isDaemon = true) { runCatching { listener.accept(); connected = true } }
        val offer = DccOffer(from = "bob", filename = "x.bin", ip = "127.0.0.1", port = listener.localPort, size = 10)
        val attempts = listOf<suspend () -> Unit>(
            { dcc.receive(offer = offer, customFolderUri = null) { _, _ -> } },
            { dcc.sendFileConnect(file = tempFile(bytes(10)), host = "127.0.0.1", port = listener.localPort) { _, _ -> } },
            { dcc.connectChat(DccChatOffer(from = "bob", ip = "::1", port = listener.localPort)) },
        )
        for (a in attempts) {
            try {
                runBlocking { a() }
                fail("connected to loopback")
            } catch (e: IllegalArgumentException) {
                assertTrue(e.message, "loopback" in e.message!!)
            }
        }
        listener.close()
        t.join(1_000)
        assertFalse(connected)
    }

    @Test
    fun aPortBelow1024IsNeverConnectedTo() {
        // Not this machine, so only the port is wrong; refused before any connection is tried.
        val offer = DccOffer(from = "bob", filename = "x.bin", ip = "192.0.2.1", port = 80, size = 10)
        val attempts = listOf<suspend () -> Unit>(
            { dcc.receive(offer = offer, customFolderUri = null) { _, _ -> } },
            { dcc.sendFileConnect(file = tempFile(bytes(10)), host = "192.0.2.1", port = 23) { _, _ -> } },
            { dcc.connectChat(DccChatOffer(from = "bob", ip = "192.0.2.2", port = 443)) },
        )
        for (a in attempts) {
            val started = System.currentTimeMillis()
            try {
                runBlocking { a() }
                fail("connected to a port below 1024")
            } catch (e: IllegalArgumentException) {
                assertTrue(e.message, "below 1024" in e.message!!)
            }
            assertTrue(System.currentTimeMillis() - started < 2_000)
        }
    }

    @Test
    fun aChatListensAndHandsOverTheConnection() {
        runBlocking {
            val sock = withTimeout(20_000) {
                dcc.startChat(portMin = ports.first, portMax = ports.second) { _, port ->
                    peer(port) { s -> DataOutputStream(s.getOutputStream()).write("hi there\n".toByteArray()); Thread.sleep(500) }
                }
            }
            sock.use { assertEquals("hi there", it.getInputStream().bufferedReader().readLine()) }
        }
    }

    @Test
    fun withEveryPortTakenItSaysSo() {
        // Any free port, taken here: a fixed one may be in use by a test running at the same time.
        ServerSocket(0).use { taken ->
            try {
                runBlocking {
                    dcc.sendFile(file = tempFile(bytes(1)), portMin = taken.localPort, portMax = taken.localPort, onClient = { _, _, _ -> }) { _, _ -> }
                }
                fail("listened on a port already in use")
            } catch (e: IllegalStateException) {
                assertTrue(e.message, "No free port" in e.message!!)
            }
        }
    }
}
