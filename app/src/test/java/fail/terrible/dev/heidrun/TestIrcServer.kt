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

/**
 * How long a test waits for something to happen before failing. Longer on CI, whose shared runners
 * can be slow enough that a passing test times out, as VmBackupTest did; GitHub sets CI=true there.
 */
internal val TEST_TIMEOUT_MS = if (System.getenv("CI") == "true") 30_000L else 8_000L

/** What a test server sends once the client ends capability negotiation. */
internal val DEFAULT_WELCOME = listOf(
    ":srv 001 me :Welcome",
    ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ :are supported",
    ":srv 376 me :End of MOTD",
)

/**
 * A local IRC server that offers [caps], acknowledges only those, sends [welcome] after CAP END,
 * answers PING, echoes what the client says as echo-message has it, and records every other line.
 */
internal class FakeIrcServer(
    private val caps: String,
    private val welcome: List<String> = DEFAULT_WELCOME,
    /** Echo as echo-message has it; off for a test that sends each echo itself. */
    private val echoes: Boolean = true,
    /**
     * Answer what the client asks, as a network would: JOIN, WHOIS, MODE and the rest, from
     * [state]. Off for a test that sends every answer itself.
     */
    private val simulate: Boolean = true,
    /**
     * Capabilities per line of the CAP LS answer, as a large network sends them over several
     * lines, each but the last marked "*"; 0 for one line.
     */
    private val capsPerLine: Int = 0,
) {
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

    /**
     * Lines from the client longer than an IRC line may be, 512 bytes with CRLF, which a real
     * server would cut short or refuse. Tags don't count: they have a limit of their own.
     */
    val overlong = CopyOnWriteArrayList<String>()

    fun send(line: String) {
        check(ready.await(TEST_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)) { "no client connected" }
        synchronized(this) { out.write(line + "\r\n"); out.flush() }
        state.observe(line)
    }

    /** Sends what NickServ was holding back, as it answers at last. */
    fun releaseNickServ() = state.takeHeldNickServ().forEach { send(it) }

    /** Closes the client's connection, as a server that went away would; the next is accepted. */
    fun drop() {
        synchronized(this) { runCatching { client?.close() } }
    }

    /** Capabilities the client has, as acknowledged. One connection's; a reconnect asks again. */
    private val acked = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val offered: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet<String>().apply {
        addAll(caps.split(' ').filter { it.isNotBlank() }.map { it.substringBefore('=') })
    }
    /** Every CAP REQ the client has sent, in order. */
    val capRequests = CopyOnWriteArrayList<String>()

    /** Capabilities the client has now, as acknowledged and not since withdrawn. */
    fun acknowledged(): Set<String> = synchronized(acked) { acked.toSet() }

    /** Offers [cap] (a name, maybe with "=value") on the live connection, as CAP NEW does. */
    fun offer(cap: String) {
        offered += cap.substringBefore('=')
        send(":srv CAP ${state.nick} NEW :$cap")
    }

    /** Withdraws [cap] on the live connection, as CAP DEL does: it's no longer offered or had. */
    fun withdraw(cap: String) {
        offered -= cap
        acked -= cap
        send(":srv CAP ${state.nick} DEL :$cap")
    }
    /** The network: its people and channels, and the client's nick, as the welcome gives it. */
    val state = FakeIrcState(welcome.firstOrNull { " 001 " in it }?.split(' ')?.getOrNull(2) ?: "me")
    /** CLIENTTAGDENY from the welcome's ISUPPORT: client-only tags dropped, as a server drops them. */
    private val tagDeny: List<String> = welcome.firstNotNullOfOrNull { l ->
        l.split(' ').firstOrNull { it.startsWith("CLIENTTAGDENY=") }?.substringAfter('=')
    }?.split(',')?.filter { it.isNotBlank() }.orEmpty()
    private val msgIds = java.util.concurrent.atomic.AtomicInteger()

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
                state.newConnection()
                ready.countDown()
                runCatching {
                    while (true) {
                        val line = reader.readLine() ?: break
                        val untagged = if (line.startsWith("@")) line.substringAfter(' ') else line
                        if (untagged.toByteArray(Charsets.UTF_8).size + 2 > 512) overlong += line
                        handle(line)
                    }
                }
                runCatching { s.close() }
            }
        }
    }

    private fun tagDenied(name: String): Boolean =
        if ("*" in tagDeny) "-$name" !in tagDeny else name in tagDeny

    /** When set, the server answers nothing, as a link gone dead does. */
    @Volatile var mute = false

    private fun handle(line: String) {
        if (mute) return
        val cmd = line.split(' ').dropWhile { it.startsWith("@") }.firstOrNull()
        when {
            line.startsWith("CAP LS") -> {
                acked.clear()
                val all = caps.split(' ').filter { it.isNotBlank() }
                val lines = if (capsPerLine > 0 && all.isNotEmpty()) all.chunked(capsPerLine) else listOf(all)
                lines.forEachIndexed { i, chunk ->
                    val more = if (i < lines.lastIndex) "* " else ""
                    send(":srv CAP * LS $more:${chunk.joinToString(" ")}")
                }
            }
            line.startsWith("CAP REQ") -> {
                capRequests += line
                // All or none, as the spec has it: one not offered and the whole request is refused.
                val asked = line.substringAfter(':').split(' ').filter { it.isNotBlank() }
                if (asked.all { it.removePrefix("-") in offered }) {
                    for (c in asked) if (c.startsWith("-")) acked.remove(c.drop(1)) else acked.add(c)
                    send(":srv CAP * ACK :${asked.joinToString(" ")}")
                } else {
                    send(":srv CAP * NAK :${asked.joinToString(" ")}")
                }
            }
            line == "CAP END" -> {
                // Addressed to the nick the client registered with, which a 433 may have changed.
                for (w in welcome) send(state.toClient(w))
                state.registered = true
                state.afterWelcome().forEach { send(it) }
            }
            cmd == "PING" -> send(":srv PONG srv :${line.substringAfter(':')}")
            else -> {
                received.add(line)
                if (cmd == "PRIVMSG" || cmd == "NOTICE" || cmd == "TAGMSG") echo(line, cmd)
                if (simulate) state.answer(line, acked.toSet()) {
                    // As a server answers QUIT: an ERROR, and the connection closed.
                    send("ERROR :Closing Link: h (Quit: ${FakeIrcState.Line.parse(line)?.params?.getOrNull(0).orEmpty()})")
                    drop()
                }?.forEach { send(it) }
            }
        }
    }

    /**
     * With echo-message, what the client sent comes back to it as the server passes it on: from
     * its full nick!user@host, with its client-only tags as message-tags allows, less those
     * CLIENTTAGDENY drops, and with a msgid and the server's time. A TAGMSG needs message-tags,
     * and one left with no tags isn't sent at all, as Ergo does.
     */
    private fun echo(line: String, cmd: String) {
        if (!echoes || "echo-message" !in acked) return
        val tagged = "message-tags" in acked
        if (cmd == "TAGMSG" && !tagged) return
        val sentTags = if (line.startsWith("@")) line.substring(1).substringBefore(' ').split(';') else emptyList()
        val rest = if (line.startsWith("@")) line.substringAfter(' ') else line
        val tags = mutableListOf<String>()
        if (tagged) {
            tags += sentTags.filter { it.startsWith("+") && !tagDenied(it.drop(1).substringBefore('=')) }
            if (cmd == "TAGMSG" && tags.isEmpty()) return
            tags += "msgid=echo${msgIds.incrementAndGet()}"
            if ("labeled-response" in acked) sentTags.firstOrNull { it.startsWith("label=") }?.let { tags += it }
        }
        if ("server-time" in acked) {
            tags += "time=" + java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
                .withZone(java.time.ZoneOffset.UTC).format(java.time.Instant.now())
        }
        val prefix = if (tags.isEmpty()) "" else "@" + tags.joinToString(";") + " "
        send("$prefix:${state.nick}!u@h $rest")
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
    /** The server echoes as echo-message has it; off for a test that sends each echo itself. */
    echoes: Boolean = true,
    /** The server answers as a network would; off for a test that sends every answer itself. */
    simulate: Boolean = true,
    /** Settings of the client's own, made before it connects. */
    setup: (IrcClient) -> Unit = {},
    /** Capabilities per line of the server's CAP LS; 0 for one line. */
    capsPerLine: Int = 0,
) {
    val server = FakeIrcServer(caps, welcome, echoes, simulate, capsPerLine)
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
    /** Collects the connection's events, and ends when the connection's flow does. */
    val collector: kotlinx.coroutines.Job

    init {
        setup(client)
        client.strings = { id, _ -> "s$id" }
        client.plurals = { id, q, _ -> "p$id/$q" }
        collector = scope.launch { client.events().collect { events.add(it) } }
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

    /**
     * Every line the client has sent, once all it had queued has reached the server, for a test
     * that something wasn't sent. A marker goes last, in the lane that waits for every other.
     */
    fun allSent(): List<String> {
        val marker = "MARKER sent-${System.nanoTime()}"
        run { client.sendBackground(marker) }
        waitFor { server.pending().any { it == marker } }
        return server.pending().filter { !it.startsWith("MARKER sent-") }
    }

    fun close() {
        scope.cancel()
        client.forceClose()
        server.close()
    }
}
