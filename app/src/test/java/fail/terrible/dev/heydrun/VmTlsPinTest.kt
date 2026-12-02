/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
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

import org.bouncycastle.asn1.ASN1Encodable
import org.bouncycastle.asn1.ASN1Encoding
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERBitString
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x509.Time
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator
import org.bouncycastle.asn1.x9.X9ObjectIdentifiers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket

/**
 * A server whose certificate isn't checked (Allow invalid certificates): trusted on first use,
 * pinned after, and nothing sent to it, no password, until its fingerprint is trusted.
 */
class VmTlsPinTest : VmTest() {
    /** A TLS server with a self-signed certificate of its own, noting each line it's sent. */
    private class TlsServer {
        val cert: X509Certificate
        val socket: SSLServerSocket
        /** What the client sent, and ERROR lines for a connection that failed on the server's side. */
        val lines = CopyOnWriteArrayList<String>()
        /** Only what the client sent. */
        fun sent() = lines.filterNot { it.startsWith("ERROR ") }
        val fingerprint: String

        init {
            val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            val name = X500Name("CN=irc.test")
            val alg = AlgorithmIdentifier(X9ObjectIdentifiers.ecdsa_with_SHA256)
            val now = System.currentTimeMillis()
            val tbs = V3TBSCertificateGenerator().apply {
                setSerialNumber(ASN1Integer(BigInteger.valueOf(now)))
                setSignature(alg); setIssuer(name); setSubject(name)
                setStartDate(Time(Date(now - 86_400_000))); setEndDate(Time(Date(now + 86_400_000)))
                setSubjectPublicKeyInfo(SubjectPublicKeyInfo.getInstance(kp.public.encoded))
            }.generateTBSCertificate()
            val sig = Signature.getInstance("SHA256withECDSA").run { initSign(kp.private); update(tbs.getEncoded(ASN1Encoding.DER)); sign() }
            val der = DERSequence(arrayOf<ASN1Encodable>(tbs, alg, DERBitString(sig))).getEncoded(ASN1Encoding.DER)
            cert = CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate
            fingerprint = MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString(":") { "%02x".format(it) }
            val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, CharArray(0), arrayOf(cert)) }
            val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, CharArray(0)) }
            val ctx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
            socket = ctx.serverSocketFactory.createServerSocket(0) as SSLServerSocket
            Thread {
                while (!socket.isClosed) {
                    val s = runCatching { socket.accept() }.getOrNull() ?: break
                    Thread {
                        runCatching { s.getInputStream().bufferedReader().forEachLine { lines += it } }
                            .onFailure { lines += "ERROR $it" }
                    }.apply { isDaemon = true; start() }
                }
            }.apply { isDaemon = true; start() }
        }
    }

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
