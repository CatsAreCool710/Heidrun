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
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A server whose certificate isn't checked (Allow invalid certificates): trusted on first use,
 * pinned after, and nothing sent to it, no password, until its fingerprint is trusted.
 */
class VmTlsPinTest : VmTest() {
    private val servers = mutableListOf<TlsServer>()
    @After fun closeServers() = servers.forEach { runCatching { it.socket.close() } }

    private fun tls(pin: String? = null, extra: Set<String> = emptySet(), invalidOk: Boolean = true): Pair<VmHarness, TlsServer> {
        val s = TlsServer().also { servers += it }
        val h = app(
            profile = {
                copy(useTls = true, port = s.socket.localPort, allowInvalidCerts = invalidOk,
                    tlsTofuFingerprint = pin, tlsTofuFingerprints = extra, serverPassword = "secretpass")
            },
            registers = false,
        )
        return h to s
    }

    private fun VmHarness.conn() = vm.state.value.connections[netId]

    @Test
    fun aFirstSightSendsNothingAndShowsTheFingerprint() {
        val (h, s) = tls()
        h.waitFor { h.conn()?.tlsPinFirstSeenFp != null }
        assertEquals(s.fingerprint, h.conn()?.tlsPinFirstSeenFp)
        // Not the password, not even a nick, before the user has trusted it.
        assertEquals(emptyList<String>(), s.sent())
    }

    @Test
    fun trustingItPinsItAndConnects() {
        val (h, s) = tls()
        h.waitFor { h.conn()?.tlsPinFirstSeenFp != null }
        h.vm.trustFirstCertificate(h.netId)
        h.waitFor { h.vm.state.value.networks.first { it.id == h.netId }.tlsTofuFingerprint == s.fingerprint }
        h.waitFor { s.lines.any { it.startsWith("NICK me") } }
    }

    @Test
    fun theMatchingPinConnectsHoweverItsWritten() {
        val s = TlsServer().also { servers += it }
        // In capitals and without colons, it's the same pin.
        val written = s.fingerprint.uppercase().replace(":", "")
        val h = app(
            profile = { copy(useTls = true, port = s.socket.localPort, allowInvalidCerts = true, tlsTofuFingerprint = written) },
            registers = false,
        )
        h.waitFor { s.lines.any { it.startsWith("NICK me") } }
        // Said as the connection goes on, which may be just after NICK is sent.
        h.waitFor { h.lines("*server*").any { "(pinned)" in it } }
    }

    @Test
    fun aChangedCertificateIsRefusedAndReconnectingStops() {
        val wrong = "00".repeat(32).chunked(2).joinToString(":")
        val (h, s) = tls(pin = wrong)
        h.waitFor { h.conn()?.tlsPinMismatch == true }
        assertEquals(s.fingerprint, h.conn()?.tlsPinMismatchActualFp)
        assertTrue(h.netId in h.vm.authBlockedReconnect)
        assertEquals(emptyList<String>(), s.sent())
    }

    @Test
    fun anotherServersPinAlsoTrustedIsAccepted() {
        val other = "11".repeat(32).chunked(2).joinToString(":")
        val s = TlsServer().also { servers += it }
        val h = app(
            profile = { copy(useTls = true, port = s.socket.localPort, allowInvalidCerts = true, tlsTofuFingerprint = other, tlsTofuFingerprints = setOf(s.fingerprint)) },
            registers = false,
        )
        h.waitFor { s.lines.any { it.startsWith("NICK me") } }
        assertFalse(h.conn()?.tlsPinMismatch == true)
    }

    @Test
    fun withCertificatesCheckedASelfSignedOneIsRefused() {
        val (h, s) = tls(invalidOk = false)
        // The certificate is refused: an error is said, and nothing reaches the server.
        h.waitFor { h.lines("*server*").any { it.contains("error", ignoreCase = true) || it.contains("certificate", ignoreCase = true) } }
        assertEquals(emptyList<String>(), s.sent())
    }
}
