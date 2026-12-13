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

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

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
