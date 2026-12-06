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
import fail.terrible.dev.heidrun.connection.ProxyException
import fail.terrible.dev.heidrun.connection.ProxyFailure
import fail.terrible.dev.heidrun.connection.ProxyType
import fail.terrible.dev.heidrun.connection.SocksProxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.DataInputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

/** Tunnelling through a SOCKS proxy, as for Tor: what's said to the proxy, byte for byte, and its refusals. */
class SocksProxyTest {
    /** A proxy that runs [script] on the one connection it takes, and keeps what it read. */
    private class FakeProxy(script: (DataInputStream, OutputStream, MutableList<Int>) -> Unit) {
        private val server = ServerSocket(0)
        val port get() = server.localPort
        val read = mutableListOf<Int>()
        val done = LinkedBlockingQueue<Unit>()

        init {
            thread(isDaemon = true) {
                runCatching {
                    server.accept().use { s ->
                        script(DataInputStream(s.getInputStream()), s.getOutputStream(), read)
                        s.getOutputStream().flush()
                        // Echo whatever comes through the tunnel next.
                        val b = s.getInputStream().read()
                        if (b >= 0) s.getOutputStream().write(b)
                    }
                }
                done.add(Unit)
            }
        }

        fun close() = runCatching { server.close() }
    }

    private fun DataInputStream.take(n: Int, into: MutableList<Int>) = repeat(n) { into += readUnsignedByte() }

    private fun connect(proxy: FakeProxy, type: ProxyType, host: String, user: String? = null, pass: String? = null) =
        SocksProxy.connect(ProxyConfig(type, "127.0.0.1", proxy.port, user, pass), host, 6697, 2_000, 2_000, tcpNoDelay = true, keepAlive = false)

    private fun bytes(vararg v: Int) = v.toList()
    private fun ascii(s: String) = s.map { it.code }

    /** A SOCKS5 CONNECT reply with an IPv4 bound address. */
    private fun OutputStream.socks5Granted() = write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))

    @Test
    fun socks5SendsTheHostForTheProxyToResolve() {
        val proxy = FakeProxy { input, out, read ->
            input.take(3, read); out.write(byteArrayOf(5, 0))
            input.take(5 + "irc.example.onion".length + 2, read); out.socks5Granted()
        }
        connect(proxy, ProxyType.SOCKS5, "irc.example.onion").use { tunnel ->
            tunnel.getOutputStream().write('x'.code)
            assertEquals('x'.code, tunnel.getInputStream().read())
        }
        assertEquals(bytes(5, 1, 0) + bytes(5, 1, 0, 3, 17) + ascii("irc.example.onion") + bytes(0x1a, 0x29), proxy.read)
        proxy.close()
    }

    @Test
    fun socks5SendsAddressesAsAddresses() {
        val v4 = FakeProxy { input, out, read -> input.take(3, read); out.write(byteArrayOf(5, 0)); input.take(10, read); out.socks5Granted() }
        connect(v4, ProxyType.SOCKS5, "192.0.2.7").close()
        assertEquals(bytes(5, 1, 0, 1, 192, 0, 2, 7, 0x1a, 0x29), v4.read.drop(3))
        val v6 = FakeProxy { input, out, read -> input.take(3, read); out.write(byteArrayOf(5, 0)); input.take(22, read); out.socks5Granted() }
        connect(v6, ProxyType.SOCKS5, "[2001:db8::1]").close()
        assertEquals(bytes(5, 1, 0, 4, 0x20, 0x01, 0x0d, 0xb8) + List(11) { 0 } + bytes(1, 0x1a, 0x29), v6.read.drop(3))
        v4.close(); v6.close()
    }

    @Test
    fun socks5WithAUsernameAndPassword() {
        val proxy = FakeProxy { input, out, read ->
            input.take(4, read); out.write(byteArrayOf(5, 2))
            input.take(3 + 5 + 6, read); out.write(byteArrayOf(1, 0))
            input.take(4 + 1 + 7 + 2, read); out.socks5Granted()
        }
        connect(proxy, ProxyType.SOCKS5, "irc.net", user = "alice", pass = "s3cret").close()
        assertEquals(bytes(5, 2, 0, 2) + bytes(1, 5) + ascii("alice") + bytes(6) + ascii("s3cret"), proxy.read.take(4 + 14))
        proxy.close()
    }

    private fun refused(type: ProxyType, user: String? = null, script: (DataInputStream, OutputStream, MutableList<Int>) -> Unit): String =
        refusal(type, user, script).message.orEmpty()

    private fun refusal(type: ProxyType, user: String? = null, script: (DataInputStream, OutputStream, MutableList<Int>) -> Unit): ProxyException {
        val proxy = FakeProxy(script)
        try {
            connect(proxy, type, "irc.net", user, "pw").close()
            fail("connected through a proxy that refused")
        } catch (e: ProxyException) {
            return e
        } finally {
            proxy.close()
        }
        error("unreachable")
    }

    /** A SOCKS5 proxy that takes no login and answers CONNECT with [rep]. */
    private fun socks5Reply(rep: Int) = refusal(ProxyType.SOCKS5) { input, out, read ->
        input.take(3, read); out.write(byteArrayOf(5, 0)); input.take(5 + 7 + 2, read); out.write(byteArrayOf(5, rep.toByte(), 0, 1, 0, 0, 0, 0, 0, 0))
    }.failure

    /** A SOCKS4a proxy answering with [cd]. */
    private fun socks4Reply(cd: Int) = refusal(ProxyType.SOCKS4A) { input, out, read ->
        input.take(8 + 1 + 7 + 1, read); out.write(byteArrayOf(0, cd.toByte(), 0, 0, 0, 0, 0, 0))
    }.failure

    @Test
    fun eachRefusalIsKnownForWhatItIs() {
        assertEquals(ProxyFailure.NEEDS_LOGIN, refusal(ProxyType.SOCKS5) { input, out, read -> input.take(3, read); out.write(byteArrayOf(5, 2)) }.failure)
        assertEquals(ProxyFailure.NEEDS_LOGIN, refusal(ProxyType.SOCKS5) { input, out, read -> input.take(3, read); out.write(byteArrayOf(5, 0xFF.toByte())) }.failure)
        assertEquals(ProxyFailure.LOGIN_REFUSED, refusal(ProxyType.SOCKS5, user = "bob") { input, out, read ->
            input.take(4, read); out.write(byteArrayOf(5, 2)); input.take(3 + 3 + 2, read); out.write(byteArrayOf(1, 1))
        }.failure)
        // An HTTP proxy, or SOCKS4, on the port set for SOCKS5.
        assertEquals(ProxyFailure.WRONG_TYPE, refusal(ProxyType.SOCKS5) { input, out, read -> input.take(3, read); out.write(byteArrayOf(4, 0)) }.failure)
        assertEquals(ProxyFailure.FAILED, socks5Reply(1))
        assertEquals(ProxyFailure.NOT_ALLOWED, socks5Reply(2))
        assertEquals(ProxyFailure.CANT_REACH, socks5Reply(3))
        assertEquals(ProxyFailure.CANT_REACH, socks5Reply(4))
        assertEquals(ProxyFailure.SERVER_REFUSED, socks5Reply(5))
        assertEquals(ProxyFailure.CANT_REACH, socks5Reply(6))
        assertEquals(ProxyFailure.FAILED, socks5Reply(8))
        assertEquals(ProxyFailure.FAILED, socks4Reply(0x5B))
        assertEquals(ProxyFailure.IDENTD, socks4Reply(0x5C))
        assertEquals(ProxyFailure.IDENTD, socks4Reply(0x5D))
    }

    @Test
    fun aProxyThatIsntRunningIsSaidToBeUnreachable() {
        val port = ServerSocket(0).use { it.localPort }
        try {
            SocksProxy.connect(ProxyConfig(ProxyType.SOCKS5, "127.0.0.1", port), "irc.net", 6697, 2_000, 2_000, true, false)
            fail("connected through no proxy")
        } catch (e: ProxyException) {
            assertEquals(ProxyFailure.PROXY_UNREACHABLE, e.failure)
            assertTrue(e.message!!, e.message!!.contains("127.0.0.1:$port"))
        }
    }

    @Test
    fun tooLongAndIpv6OverSocks4aAreKnown() {
        val proxy = FakeProxy { input, out, read -> input.take(4, read); out.write(byteArrayOf(5, 2)) }
        try {
            SocksProxy.connect(ProxyConfig(ProxyType.SOCKS5, "127.0.0.1", proxy.port, "u".repeat(256), "pw"), "irc.net", 6697, 2_000, 2_000, true, false)
            fail("sent a username SOCKS5 can't carry")
        } catch (e: ProxyException) {
            assertEquals(ProxyFailure.TOO_LONG, e.failure)
        }
        proxy.close()
        val four = FakeProxy { _, _, _ -> }
        try {
            SocksProxy.connect(ProxyConfig(ProxyType.SOCKS4A, "127.0.0.1", four.port), "2001:db8::1", 6697, 2_000, 2_000, true, false)
            fail("sent IPv6 over SOCKS4a")
        } catch (e: ProxyException) {
            assertEquals(ProxyFailure.IPV6_SOCKS4, e.failure)
        }
        four.close()
    }

    @Test
    fun socks5RefusalsSayWhy() {
        assertTrue(refused(ProxyType.SOCKS5) { input, out, read -> input.take(3, read); out.write(byteArrayOf(5, 2)) }
            .contains("requires username/password"))
        assertTrue(refused(ProxyType.SOCKS5, user = "bob") { input, out, read ->
            input.take(4, read); out.write(byteArrayOf(5, 2)); input.take(3 + 3 + 2, read); out.write(byteArrayOf(1, 1))
        }.contains("rejected the username/password"))
        assertTrue(refused(ProxyType.SOCKS5) { input, out, read -> input.take(3, read); out.write(byteArrayOf(5, 0xFF.toByte())) }
            .contains("rejected all offered auth methods"))
        assertTrue(refused(ProxyType.SOCKS5) { input, out, read ->
            input.take(3, read); out.write(byteArrayOf(5, 0)); input.take(5 + 7 + 2, read); out.write(byteArrayOf(5, 5, 0, 1, 0, 0, 0, 0, 0, 0))
        }.contains("connection refused by destination"))
        assertTrue(refused(ProxyType.SOCKS5) { input, out, read -> input.take(3, read); out.write(byteArrayOf(4, 0)) }
            .contains("is the proxy really SOCKS5"))
    }

    @Test
    fun socks4aSendsTheHostAfterItsMarker() {
        val proxy = FakeProxy { input, out, read ->
            input.take(8 + 2 + 1 + 7 + 1, read)
            out.write(byteArrayOf(0, 0x5A, 0, 0, 0, 0, 0, 0))
        }
        connect(proxy, ProxyType.SOCKS4A, "irc.net", user = "id").close()
        assertEquals(bytes(4, 1, 0x1a, 0x29, 0, 0, 0, 1) + ascii("id") + bytes(0) + ascii("irc.net") + bytes(0), proxy.read)
        proxy.close()
    }

    @Test
    fun socks4aRefusalsAndIpv6() {
        assertTrue(refused(ProxyType.SOCKS4A) { input, out, read ->
            input.take(8 + 1 + 7 + 1, read); out.write(byteArrayOf(0, 0x5B, 0, 0, 0, 0, 0, 0))
        }.contains("request rejected or failed"))
        val proxy = FakeProxy { _, _, _ -> }
        try {
            SocksProxy.connect(ProxyConfig(ProxyType.SOCKS4A, "127.0.0.1", proxy.port), "2001:db8::1", 6697, 2_000, 2_000, true, false)
            fail("sent IPv6 over SOCKS4a")
        } catch (e: ProxyException) {
            assertTrue(e.message!!.contains("use a SOCKS5 proxy for IPv6"))
        }
        proxy.close()
    }

    @Test
    fun aProxyIsOnlyOnWithATypeHostAndPort() {
        assertTrue(ProxyConfig.tor().enabled)
        assertTrue(!ProxyConfig(ProxyType.NONE, "h", 1).enabled)
        assertTrue(!ProxyConfig(ProxyType.SOCKS5, "", 1).enabled)
        assertTrue(!ProxyConfig(ProxyType.SOCKS5, "h", 0).enabled)
    }
}
