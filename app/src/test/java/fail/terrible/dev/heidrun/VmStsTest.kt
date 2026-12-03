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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger

/**
 * IRCv3 STS (ircv3.net/specs/extensions/sts): a plaintext connection told of a TLS port moves
 * there at once, and a policy learned over TLS keeps later connections on TLS until it expires.
 */
class VmStsTest : VmTest() {
    @Test
    fun theCapValueIsReadAsTheSpecSays() {
        assertEquals(StsCapValue(6697, null, false), parseStsCapValue("port=6697"))
        assertEquals(StsCapValue(null, 2592000, true), parseStsCapValue("duration=2592000,preload"))
        assertEquals(StsCapValue(6697, 300, false), parseStsCapValue("duration=300,port=6697,future=x"))
        // The first of a repeated key counts; a bad one is as if absent.
        assertEquals(StsCapValue(6697, null, false), parseStsCapValue("port=6697,port=7000"))
        assertNull(parseStsCapValue("port=0"))
        assertNull(parseStsCapValue("port=70000"))
        assertNull(parseStsCapValue("duration=-1"))
        assertNull(parseStsCapValue(""))
        assertNull(parseStsCapValue(null))
        assertEquals(StsCapValue(null, 0, false), parseStsCapValue("duration=0"))
    }

    /** A port that notes the first byte sent to it: 0x16 opens a TLS handshake. */
    private class Listener {
        val socket = ServerSocket(0)
        val firstByte = AtomicInteger(-1)
        init {
            Thread {
                runCatching { socket.accept().use { firstByte.set(it.getInputStream().read()) } }
            }.apply { isDaemon = true; start() }
        }
    }

    private val listeners = mutableListOf<Listener>()
    private fun listener() = Listener().also { listeners += it }
    @After fun closeListeners() = listeners.forEach { runCatching { it.socket.close() } }

    @Test
    fun aPlaintextServerNamingATlsPortIsLeftForIt() {
        val tls = listener()
        val h = app(caps = "echo-message sts=port=${tls.socket.localPort}", registers = false)
        h.waitFor { tls.firstByte.get() == 0x16 }
        assertTrue(h.lines("*server*").any { tls.socket.localPort.toString() in it })
        // Only a secure connection's duration makes a policy.
        assertFalse(h.vm.hasActiveStsPolicy("127.0.0.1"))
    }

    @Test
    fun aPlaintextDurationAloneChangesNothing() {
        val h = app(caps = "echo-message sts=duration=86400")
        h.hear(":srv NOTICE me :settled")
        assertFalse(h.vm.hasActiveStsPolicy("127.0.0.1"))
        assertTrue(h.vm.state.value.connections[h.netId]?.connected == true)
    }

    /** Connected, then a policy for the host stored and connecting again. */
    private fun withPolicy(port: Int, expiresInMs: Long): VmHarness {
        val h = app()
        h.vm.stsPolicies["127.0.0.1"] = StsPolicyEntry(port, System.currentTimeMillis() + expiresInMs, 3600)

        h.vm.connectNetwork(h.netId, force = true)
        return h
    }

    @Test
    fun aStoredPolicyGoesStraightToTls() {
        val tls = listener()
        val h = withPolicy(tls.socket.localPort, 3_600_000)
        assertTrue(h.vm.hasActiveStsPolicy("127.0.0.1"))
        h.waitFor { tls.firstByte.get() == 0x16 }
    }

    @Test
    fun anExpiredPolicyIsntFollowed() {
        val tls = listener()
        val h = withPolicy(tls.socket.localPort, -1_000)
        assertFalse(h.vm.hasActiveStsPolicy("127.0.0.1"))
        h.waitFor { h.server.pending().count { it.startsWith("NICK me") } >= 2 }
        assertEquals(-1, tls.firstByte.get())
    }

    @Test
    fun aPolicyCanBeForgotten() {
        val h = app()
        h.vm.stsPolicies["127.0.0.1"] = StsPolicyEntry(6697, System.currentTimeMillis() + 60_000, 60)
        assertTrue(h.vm.hasActiveStsPolicy("127.0.0.1"))
        assertTrue(h.vm.hasActiveStsPolicy(" 127.0.0.1 "))
        h.vm.clearStsPolicy("127.0.0.1")
        assertFalse(h.vm.hasActiveStsPolicy("127.0.0.1"))
    }
}
