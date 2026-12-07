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
 * A server whose certificate is checked: signed by an authority, and for the name or address
 * connected to (RFC 9525), by its subject alternative names only, as browsers and rustls check
 * them; a name the user has trusted is accepted too.
 */
class VmTlsNameTest : VmTest() {
    private val undo = mutableListOf<() -> Unit>()
    private val servers = mutableListOf<TlsServer>()
    @After fun closeServers() {
        servers.forEach { runCatching { it.socket.close() } }
        undo.forEach { it() }
    }

    private fun checked(
        server: TlsServer = TlsServer(),
        profile: fail.terrible.dev.heidrun.data.NetworkProfile.() -> fail.terrible.dev.heidrun.data.NetworkProfile = { this },
    ): Pair<VmHarness, TlsServer> {
        servers += server
        undo += server.trustedAsIfSigned()
        val h = app(
            profile = { copy(useTls = true, port = server.socket.localPort, allowInvalidCerts = false).profile() },
            registers = false,
        )
        return h to server
    }

    private fun VmHarness.conn() = vm.state.value.connections[netId]
    private fun VmHarness.profile() = vm.state.value.networks.first { it.id == netId }

    @Test
    fun aCertificateForTheAddressConnectedToIsAccepted() {
        val (h, s) = checked(TlsServer(ipName = "127.0.0.1"))
        h.waitFor { s.lines.any { it.startsWith("NICK me") } }
        assertTrue(h.conn()?.tlsHostnameMismatchIdentities.isNullOrEmpty())
    }

    @Test
    fun aCertificateForAnotherNameIsRefusedSayingWhichItIsFor() {
        // Only a common name, irc.test: not the address connected to.
        val (h, s) = checked()
        h.waitFor { h.conn()?.tlsHostnameMismatchIdentities == listOf("irc.test") }
        h.waitFor { h.lines("*server*").any { "127.0.0.1" in it && "irc.test" in it } }
        assertTrue(h.netId in h.vm.authBlockedReconnect)
        // Nothing reaches it, not even a nick.
        assertEquals(emptyList<String>(), s.sent())
    }

    @Test
    fun namesTrustedEarlierAreAccepted() {
        val (h, s) = checked(profile = { copy(tlsAcceptedIdentities = setOf("IRC.test")) })
        h.waitFor { s.lines.any { it.startsWith("NICK me") } }
        assertTrue(h.conn()?.tlsHostnameMismatchIdentities.isNullOrEmpty())
    }

    @Test
    fun aProfileFromBeforeNamesWereCheckedTrustsThemOnceAndConnects() {
        val (h, s) = checked(profile = { copy(tlsHostnameGrace = true) })
        h.waitFor { h.profile().tlsAcceptedIdentities == setOf("irc.test") }
        assertFalse(h.profile().tlsHostnameGrace)
        h.waitFor { s.lines.any { it.startsWith("NICK me") } }
        assertTrue(h.lines("*server*").any { "127.0.0.1" in it && "irc.test" in it })
    }
}
