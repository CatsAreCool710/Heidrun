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

import fail.terrible.dev.heidrun.connection.ProxyConfig
import fail.terrible.dev.heidrun.connection.ProxyType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * When a connection is given up: a server that never finishes registering after 60 seconds, as
 * WeeChat's connection_timeout, or one silent for 180, between HexChat's 60 and irssi's 5 minutes.
 * Shorter here.
 */
class IrcClientTimeoutsTest {
    private val harnesses = mutableListOf<IrcTestHarness>()

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    @Test
    fun aServerThatAnswersIsKeptAndOneGoneSilentIsLeft() {
        val h = IrcTestHarness("echo-message", setup = {
            it.pingIntervalForTestMs = 200
            it.pingTimeoutMs = 1_000
        }).also { harnesses += it }
        // While it answers the pings, however long, the connection stays: the answer is the lag.
        h.await<IrcEvent.LagUpdated> { true }
        Thread.sleep(1_500)
        assertTrue(h.events.none { it is IrcEvent.Disconnected })
        h.server.mute = true
        h.await<IrcEvent.Disconnected> { it.code == DisconnectCode.PING_TIMEOUT }
    }

    @Test
    fun aServerThatNeverWelcomesIsLeft() {
        val server = FakeIrcServer("", welcome = emptyList())
        val client = IrcClient(IrcConfig(
            host = "127.0.0.1", port = server.port, useTls = false, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r", isBouncer = true,
        ))
        client.registrationTimeoutMs = 1_000
        client.strings = { id, _ -> "s$id" }
        client.plurals = { id, q, _ -> "p$id/$q" }
        val events = CopyOnWriteArrayList<IrcEvent>()
        val scope = CoroutineScope(Dispatchers.IO)
        scope.launch { client.events().collect { events.add(it) } }
        try {
            val deadline = System.currentTimeMillis() + TEST_TIMEOUT_MS
            while (events.none { it is IrcEvent.Disconnected } && System.currentTimeMillis() < deadline) Thread.sleep(20)
            val gone = events.filterIsInstance<IrcEvent.Disconnected>().firstOrNull()
            assertEquals(events.toString(), DisconnectCode.REGISTRATION_TIMEOUT, gone?.code)
            // Said, and tried again later.
            assertTrue(events.any { it is IrcEvent.Error && it.transient == true })
        } finally {
            scope.cancel()
            server.close()
        }
    }

    @Test
    fun aSocketStillOpeningWhenTheConnectionIsClosedIsClosedOnceOpen() {
        // A SOCKS proxy that holds its answer until the connection has been closed and its job
        // cancelled, as a change of network does, then lets the socket open.
        val proxy = ServerSocket(0)
        val asked = CountDownLatch(1)
        val answer = CountDownLatch(1)
        val afterOpen = LinkedBlockingQueue<Int>()
        thread(isDaemon = true) {
            runCatching {
                proxy.accept().use { s ->
                    val input = DataInputStream(s.getInputStream())
                    val out = s.getOutputStream()
                    repeat(3) { input.readUnsignedByte() }
                    asked.countDown()
                    answer.await()
                    out.write(byteArrayOf(5, 0)); out.flush()
                    repeat(5 + "irc.test".length + 2) { input.readUnsignedByte() }
                    out.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0)); out.flush()
                    // End of stream once the client closes it; a timeout while it's left open.
                    s.soTimeout = 3_000
                    afterOpen.add(runCatching { input.read() }.getOrDefault(-2))
                }
            }
        }
        val client = IrcClient(IrcConfig(
            host = "irc.test", port = 6667, useTls = false, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r", isBouncer = true,
            proxy = ProxyConfig(ProxyType.SOCKS5, "127.0.0.1", proxy.localPort),
        ))
        client.strings = { id, _ -> "s$id" }
        client.plurals = { id, q, _ -> "p$id/$q" }
        val scope = CoroutineScope(Dispatchers.IO)
        scope.launch { client.events().collect { } }
        try {
            assertTrue(asked.await(TEST_TIMEOUT_MS, TimeUnit.MILLISECONDS))
            client.forceClose()
            scope.cancel()
            answer.countDown()
            assertEquals(-1, afterOpen.poll(TEST_TIMEOUT_MS, TimeUnit.MILLISECONDS))
        } finally {
            scope.cancel()
            proxy.close()
        }
    }

    @Test
    fun lagMeasuredNowLeavesOutTheWaitForItsTurn() {
        // Paced, as a network is, with lines already waiting their turn ahead of the check.
        val h = IrcTestHarness("echo-message", configure = { it.copy(isBouncer = false, sendPace = SendPace.QUICK) }, setup = {
            it.pingIntervalForTestMs = 600_000
        }).also { harnesses += it }
        h.run { repeat(7) { h.client.sendRaw("PRIVMSG #c :line $it") } }
        h.run { h.client.checkLagNow() }
        // The server answers at once: the lag is that, not the seconds the PING waited to go.
        val lag = h.await<IrcEvent.LagUpdated> { true }.lagMs!!
        assertTrue("lag $lag", lag < 1_000)
    }

    @Test
    fun lagMeasuredNowIsntLostToTheRegularPing() {
        val h = IrcTestHarness("echo-message", setup = { it.pingIntervalForTestMs = 300 }).also { harnesses += it }
        h.client.rawLogEnabled = true
        fun pingsSent() = h.events.filterIsInstance<IrcEvent.RawLine>().filter { it.outgoing && it.line.startsWith("PING :") }
        // The server holds its answers while a lag check and then a regular ping go out.
        h.server.mute = true
        h.run { h.client.checkLagNow() }
        h.waitFor { pingsSent().any { "heidrunlag-" in it.line } }
        val checked = pingsSent().first { "heidrunlag-" in it.line }
        h.waitFor { pingsSent().dropWhile { it !== checked }.any { "hexlag-" in it.line } }
        val before = h.events.count { it is IrcEvent.LagUpdated }
        // The check's answer comes last, and still gives the lag.
        h.server.send(":srv PONG srv :${checked.line.substringAfter(':')}")
        h.waitFor { h.events.count { it is IrcEvent.LagUpdated } > before }
    }

    @Test
    fun sendingAfterTheConnectionEndsDoesntWait() {
        val h = IrcTestHarness("echo-message").also { harnesses += it }
        // The server goes, without the client being closed.
        h.server.drop()
        h.await<IrcEvent.Disconnected> { true }
        // More than the queue holds, with nothing left to write them out.
        val done = kotlinx.coroutines.runBlocking {
            kotlinx.coroutines.withTimeoutOrNull(5_000) { repeat(400) { h.client.sendRaw("PRIVMSG #c :$it") }; true }
        }
        assertEquals(true, done)
    }

    @Test
    fun whatWasStartedForAConnectionEndsWithIt() {
        val h = IrcTestHarness("echo-message").also { harnesses += it }
        h.server.drop()
        h.await<IrcEvent.Disconnected> { true }
        // The notify list's poll and the rest end too, so the connection's flow does: left
        // running they kept it open, and went on writing to a socket that had gone.
        h.waitFor { h.collector.isCompleted }
    }
}
