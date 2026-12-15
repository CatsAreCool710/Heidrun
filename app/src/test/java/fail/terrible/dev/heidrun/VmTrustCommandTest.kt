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
import org.junit.Assert.assertNull
import org.junit.Test

/** /trust: a network's trusted certificates, for a server whose certificate isn't checked. */
class VmTrustCommandTest : VmTest() {
    private val servers = mutableListOf<TlsServer>()
    @After fun closeServers() = servers.forEach { runCatching { it.socket.close() } }

    private fun tls(pin: String? = null): Pair<VmHarness, TlsServer> {
        val s = TlsServer().also { servers += it }
        val h = app(
            profile = { copy(useTls = true, port = s.socket.localPort, allowInvalidCerts = true, tlsTofuFingerprint = pin) },
            registers = false,
        )
        return h to s
    }

    private fun VmHarness.type(line: String) = vm.sendInput(line, vm.bufKey(netId, "*server*"))
    private fun VmHarness.said(text: String) = lines("*server*").any { text in it }
    private fun VmHarness.profile() = vm.state.value.networks.first { it.id == netId }
    private fun VmHarness.conn() = vm.state.value.connections[netId]
    private fun VmHarness.string(id: Int, vararg args: Any) = ctx.getString(id, *args)

    private val one = "ab".repeat(32).chunked(2).joinToString(":")
    private val two = "cd".repeat(32).chunked(2).joinToString(":")

    @Test
    fun aFirstCertificateIsTrustedAndConnects() {
        val (h, s) = tls()
        h.waitFor { h.conn()?.tlsPinFirstSeenFp != null }
        h.type("/trust")
        h.waitFor { h.profile().tlsTofuFingerprint == s.fingerprint }
        h.waitFor { s.lines.any { it.startsWith("NICK me") } }
    }

    @Test
    fun aChangedCertificateIsTrustedBesideTheOthersAndConnects() {
        val (h, s) = tls(pin = one)
        h.waitFor { h.conn()?.tlsPinMismatch == true }
        h.type("/trust")
        h.waitFor { s.fingerprint in h.profile().tlsTofuFingerprints }
        assertEquals(one, h.profile().tlsTofuFingerprint)
        h.waitFor { s.lines.any { it.startsWith("NICK me") } }
    }

    @Test
    fun trustingFromTheNetworksSettingsLeavesThemOpenWithTheirCopyChanged() {
        val (h, s) = tls(pin = one)
        h.waitFor { h.conn()?.tlsPinMismatch == true }
        h.vm.startEditNetwork(h.netId)
        h.waitFor { h.vm.state.value.editingNetwork?.id == h.netId }
        h.vm.changeTrust(h.netId, TrustChange.TRUST_SERVER_TOO)
        h.waitFor { s.fingerprint in h.profile().tlsTofuFingerprints }
        h.waitFor { s.fingerprint in h.vm.state.value.editingNetwork!!.tlsTofuFingerprints }
        assertEquals(AppScreen.NETWORK_EDIT, h.vm.state.value.screen)
        h.waitFor { h.conn()?.tlsPinMismatch == false }
    }

    @Test
    fun withNothingWaitingThereIsNothingToTrust() {
        val h = app()
        h.type("/trust")
        h.waitFor { h.said(h.string(R.string.vm_trust_nothing, h.profile().name)) }
        assertNull(h.profile().tlsTofuFingerprint)
    }

    @Test
    fun aFingerprintIsTrustedHoweverItsWrittenAndOnce() {
        val h = app(profile = { copy(allowInvalidCerts = true) })
        // In capitals and without colons, as some tools print it.
        h.type("/trust " + one.uppercase().replace(":", ""))
        h.waitFor { h.profile().tlsTofuFingerprint == one }
        h.waitFor { h.said(h.string(R.string.vm_trust_added, one, h.profile().name)) }
        h.type("/trust $one")
        h.waitFor { h.said(h.string(R.string.vm_trust_already, one, h.profile().name)) }
        h.type("/trust $two")
        h.waitFor { h.profile().tlsTofuFingerprints == setOf(two) }
        assertEquals(one, h.profile().tlsTofuFingerprint)
    }

    @Test
    fun whatIsntAFingerprintIsRefused() {
        val h = app(profile = { copy(allowInvalidCerts = true) })
        val usage = h.string(R.string.vm_trust_usage)
        h.type("/trust abcd")
        h.waitFor { h.said(usage) }
        // As long as one, but not hex.
        h.type("/trust " + "zz".repeat(32))
        h.waitFor { h.lines("*server*").count { usage in it } == 2 }
        assertNull(h.profile().tlsTofuFingerprint)
    }

    @Test
    fun withCertificatesCheckedItSaysTrustedOnesArentUsed() {
        val h = app()
        h.type("/trust $one")
        h.waitFor { h.said(h.string(R.string.vm_trust_unused)) }
        assertEquals(one, h.profile().tlsTofuFingerprint)
    }

    @Test
    fun theTrustedOnesAreListedAndForgotten() {
        val h = app(profile = { copy(allowInvalidCerts = true, tlsTofuFingerprint = one, tlsTofuFingerprints = setOf(two)) })
        h.type("/trust list")
        h.waitFor { h.said(h.string(R.string.vm_trust_list, h.profile().name, "$one, $two")) }
        h.type("/trust reset")
        h.waitFor { h.profile().tlsTofuFingerprint == null && h.profile().tlsTofuFingerprints.isEmpty() }
        h.waitFor { h.said(h.string(R.string.vm_trust_reset, h.profile().name)) }
        h.type("/trust list")
        h.waitFor { h.said(h.string(R.string.vm_trust_none, h.profile().name)) }
    }
}
