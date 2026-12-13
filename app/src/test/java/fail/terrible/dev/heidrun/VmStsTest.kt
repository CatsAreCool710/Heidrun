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
    fun aVeryLongDurationLastsRatherThanEndingAtOnce() {
        // The spec sets no limit; in milliseconds this one is past what a number holds.
        val now = System.currentTimeMillis()
        assertTrue(stsExpiresAt(now, 100_000_000_000_000_000L) > now)
        assertEquals(Long.MAX_VALUE, stsExpiresAt(now, Long.MAX_VALUE))
        assertEquals(now + 86_400_000L, stsExpiresAt(now, 86_400))
    }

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

    private val tlsServers = mutableListOf<TlsServer>()
    private val untrust = mutableListOf<() -> Unit>()
    @After fun closeTlsServers() {
        tlsServers.forEach { runCatching { it.socket.close() } }
        untrust.forEach { it() }
    }

    /**
     * Connected over TLS, its certificate checked as the spec asks, to a server offering [sts] in
     * CAP LS, as UnrealIRCd and Ergo offer it: port and duration both, the port to be ignored
     * over TLS.
     */
    private fun secure(sts: String? = null): Pair<VmHarness, TlsServer> {
        val s = TlsServer(ipName = "127.0.0.1").also { tlsServers += it }
        untrust += s.trustedAsIfSigned()
        s.offer(sts)
        val h = app(
            profile = { copy(useTls = true, port = s.socket.localPort) },
            registers = false,
        )
        h.waitFor { h.vm.state.value.connections[h.netId]?.connected == true }
        return h to s
    }

    private fun TlsServer.offer(sts: String?) {
        answer = { line ->
            when {
                line.startsWith("CAP LS") -> listOf(":srv CAP * LS :cap-notify" + (sts?.let { " sts=$it" } ?: ""))
                line.startsWith("USER ") -> listOf(":srv 001 me :Welcome")
                else -> emptyList()
            }
        }
    }

    private fun VmHarness.policy() = vm.stsPolicies["127.0.0.1"]
    private fun VmHarness.saved() = suspending { repo.readStsPolicies() }["127.0.0.1"]
    private fun VmHarness.said(id: Int) = lines("*server*").any { ctx.getString(id, "127.0.0.1") in it }

    @Test
    fun aPolicyLearnedOverTlsIsKeptForItsOwnPortAndSaved() {
        val (h, s) = secure("port=6697,duration=300")
        h.waitFor { h.vm.hasActiveStsPolicy("127.0.0.1") }
        // The port key is for plaintext connections; this one's own port is kept.
        assertEquals(s.socket.localPort, h.policy()?.port)
        assertEquals(300L, h.policy()?.durationSec)
        assertTrue(h.policy()!!.expiresAtMs > System.currentTimeMillis() + 290_000)
        h.waitFor { h.saved()?.durationSec == 300L }
        h.waitFor { h.lines("*server*").any { it.contains(h.ctx.getString(R.string.vm_sts_stored, "127.0.0.1", "300")) } }
    }

    @Test
    fun aPolicyGivenAgainHasItsExpiryReset() {
        val (h, s) = secure()
        h.vm.stsPolicies["127.0.0.1"] = StsPolicyEntry(s.socket.localPort, System.currentTimeMillis() + 5_000, 5)
        s.say(":srv CAP me NEW :sts=duration=300")
        h.waitFor { h.policy()?.durationSec == 300L }
        assertTrue(h.policy()!!.expiresAtMs > System.currentTimeMillis() + 290_000)
        h.waitFor { h.saved()?.durationSec == 300L }
    }

    @Test
    fun aDurationOfNoneRemovesIt() {
        val (h, s) = secure()
        h.vm.stsPolicies["127.0.0.1"] = StsPolicyEntry(s.socket.localPort, System.currentTimeMillis() + 300_000, 300)
        s.offer("port=6697,duration=0")
        h.vm.connectNetwork(h.netId, force = true)
        h.waitFor { h.policy() == null }
        h.waitFor { h.said(R.string.vm_sts_cleared) }
    }

    @Test
    fun ergosCapNewWithADurationOfNoneRemovesIt() {
        val (h, s) = secure("duration=300")
        h.waitFor { h.saved() != null }
        s.say(":srv CAP me NEW :sts=duration=0")
        h.waitFor { h.policy() == null }
        h.waitFor { h.saved() == null }
    }

    @Test
    fun capDelDoesntRemoveIt() {
        val (h, s) = secure("duration=300")
        h.waitFor { h.vm.hasActiveStsPolicy("127.0.0.1") }
        s.say(":srv CAP me DEL :sts")
        s.say(":srv NOTICE me :settled")
        h.waitFor { h.lines("*server*").any { "settled" in it } }
        assertTrue(h.vm.hasActiveStsPolicy("127.0.0.1"))
    }

    @Test
    fun withAPolicyACertificateMustBeChecked() {
        // Its own certificate, not trusted as if signed: only allowed unchecked, and pinned.
        val s = TlsServer(ipName = "127.0.0.1").also { tlsServers += it }
        s.offer(null)
        val h = app(
            profile = { copy(useTls = true, port = s.socket.localPort, allowInvalidCerts = true, tlsTofuFingerprint = s.fingerprint) },
            registers = false,
        )
        // Registered, so its NICK has been read; connected comes with the socket, before that.
        h.waitFor { h.vm.runtimes[h.netId]?.client?.registered == true }
        h.vm.stsPolicies["127.0.0.1"] = StsPolicyEntry(s.socket.localPort, System.currentTimeMillis() + 300_000, 300)
        val before = s.lines.count { it.startsWith("NICK ") }
        h.vm.connectNetwork(h.netId, force = true)
        // The handshake refused, not the old connection closing.
        h.waitFor { s.lines.any { it.startsWith("ERROR javax.net.ssl.") } }
        assertEquals(s.lines.toString(), before, s.lines.count { it.startsWith("NICK ") })
    }

    @Test
    fun closingTheConnectionReschedulesItsExpiry() {
        val (h, s) = secure()
        h.vm.stsPolicies["127.0.0.1"] = StsPolicyEntry(s.socket.localPort, System.currentTimeMillis() + 5_000, 300)
        h.vm.disconnectNetwork(h.netId)
        h.waitFor { h.policy()!!.expiresAtMs > System.currentTimeMillis() + 290_000 }
        h.waitFor { h.saved()?.expiresAtMs?.let { it > System.currentTimeMillis() + 290_000 } == true }
    }

    @Test
    fun aPolicyFromAConnectionWhoseCertificateWasntCheckedIsntKept() {
        // Its own certificate, allowed unchecked and pinned: kept, the policy would have the
        // next connection refuse this same certificate.
        val s = TlsServer(ipName = "127.0.0.1").also { tlsServers += it }
        s.offer("duration=300")
        val h = app(
            profile = { copy(useTls = true, port = s.socket.localPort, allowInvalidCerts = true, tlsTofuFingerprint = s.fingerprint) },
            registers = false,
        )
        h.waitFor { h.vm.runtimes[h.netId]?.client?.registered == true }
        repeat(5) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(100) }
        assertNull(h.policy())
        // And it connects again, as it did before.
        val before = s.lines.count { it.startsWith("NICK ") }
        h.vm.connectNetwork(h.netId, force = true)
        h.waitFor { s.lines.count { it.startsWith("NICK ") } > before }
    }
}
