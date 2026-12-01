/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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


package fail.terrible.dev.heydrun

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

internal const val TEST_TIMEOUT_MS = 8_000L

/** What a test server sends once the client ends capability negotiation. */
internal val DEFAULT_WELCOME = listOf(
    ":srv 001 me :Welcome",
    ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ :are supported",
    ":srv 376 me :End of MOTD",
)

/**
 * A local IRC server that offers [caps], sends [welcome] after CAP END, answers PING, and
 * records every other line.
 */
internal class FakeIrcServer(private val caps: String, private val welcome: List<String> = DEFAULT_WELCOME) {
    private val socket = ServerSocket(0)
    val port: Int get() = socket.localPort
    @Volatile private lateinit var out: BufferedWriter
    @Volatile private var client: java.net.Socket? = null
    // Set once [out] is: the client can count itself connected before this thread has made it.
    private val ready = java.util.concurrent.CountDownLatch(1)
    private val received = LinkedBlockingQueue<String>()
    private val accepted = java.util.concurrent.atomic.AtomicInteger()

    /** How many times the client has connected, a reconnect counting again. */
    val connections: Int get() = accepted.get()

    init {
        // One client at a time; after it goes, the next connection is taken, as a reconnect.
        thread(isDaemon = true) {
            while (true) {
                val s = runCatching { socket.accept() }.getOrNull() ?: return@thread
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                synchronized(this) {
                    out = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
                    client = s
                }
                accepted.incrementAndGet()
                ready.countDown()
                runCatching { while (true) handle(reader.readLine() ?: break) }
                runCatching { s.close() }
            }
        }
    }

    fun send(line: String) {
        check(ready.await(TEST_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)) { "no client connected" }
        synchronized(this) { out.write(line + "\r\n"); out.flush() }
    }

    /** Closes the client's connection, as a server that went away would; the next is accepted. */
    fun drop() {
        synchronized(this) { runCatching { client?.close() } }
    }

    private fun handle(line: String) {
        val cmd = line.split(' ').dropWhile { it.startsWith("@") }.firstOrNull()
        when {
            line.startsWith("CAP LS") -> send(":srv CAP * LS :$caps")
            line.startsWith("CAP REQ") -> send(":srv CAP * ACK :${line.substringAfter(':')}")
            line == "CAP END" -> welcome.forEach { send(it) }
            cmd == "PING" -> send(":srv PONG srv :${line.substringAfter(':')}")
            else -> received.add(line)
        }
    }

    /** The next received line matching [pred]; lines before it are skipped. */
    fun expect(pred: (String) -> Boolean): String {
        val deadline = System.currentTimeMillis() + TEST_TIMEOUT_MS
        while (true) {
            val left = deadline - System.currentTimeMillis()
            check(left > 0) { "no matching line from the client" }
            val line = received.poll(left, TimeUnit.MILLISECONDS) ?: continue
            if (pred(line)) return line
        }
    }

    /** Every line received so far that was not yet taken by [expect]. */
    fun pending(): List<String> = received.toList()

    fun close() = runCatching { socket.close() }
}

/** An [IrcClient] connected to a [FakeIrcServer], with every event it emits collected. */
internal class IrcTestHarness(
    caps: String,
    welcome: List<String> = DEFAULT_WELCOME,
    /** Changes to the client's config, such as a bouncer's settings. */
    configure: (IrcConfig) -> IrcConfig = { it },
) {
    val server = FakeIrcServer(caps, welcome)
    val client = IrcClient(
        IrcConfig(
            host = "127.0.0.1", port = server.port, useTls = false, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r",
            // Skips flood pacing, so the test doesn't wait on it.
            isBouncer = true,
        ).let(configure)
    )
    val events = CopyOnWriteArrayList<IrcEvent>()
    private val scope = CoroutineScope(Dispatchers.IO)

    init {
        client.strings = { id, _ -> "s$id" }
        client.plurals = { id, q, _ -> "p$id/$q" }
        scope.launch { client.events().collect { events.add(it) } }
        waitFor { client.hasCap("echo-message") && events.any { it is IrcEvent.ISupport } }
    }

    fun waitFor(cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + TEST_TIMEOUT_MS
        while (!cond()) {
            check(System.currentTimeMillis() < deadline) { "timed out waiting for an event" }
            Thread.sleep(10)
        }
    }

    inline fun <reified T : IrcEvent> await(crossinline pred: (T) -> Boolean): T {
        var found: T? = null
        waitFor { found = events.filterIsInstance<T>().firstOrNull { pred(it) }; found != null }
        return found!!
    }

    /** Sends a notice through the server and waits for it, so everything before it was handled. */
    fun sync(marker: String) {
        server.send(":srv NOTICE me :$marker")
        await<IrcEvent.Notice> { it.text == marker }
    }

    fun <T> run(block: suspend () -> T): T = runBlocking { block() }

    fun close() {
        scope.cancel()
        client.forceClose()
        server.close()
    }
}
