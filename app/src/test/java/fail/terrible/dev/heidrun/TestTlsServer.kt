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

import org.bouncycastle.asn1.ASN1Encodable
import org.bouncycastle.asn1.ASN1Encoding
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERBitString
import org.bouncycastle.asn1.DEROctetString
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.Extensions
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x509.Time
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator
import org.bouncycastle.asn1.x9.X9ObjectIdentifiers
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
import javax.net.ssl.TrustManagerFactory

/**
 * A TLS server with a self-signed certificate of its own, for irc.test by its common name and,
 * given [ipName], for that address too, noting each line it's sent.
 */
internal class TlsServer(ipName: String? = null) {
    val cert: X509Certificate
    val socket: SSLServerSocket
    /** What the client sent, and ERROR lines for a connection that failed on the server's side. */
    val lines = CopyOnWriteArrayList<String>()
    /** Only what the client sent. */
    fun sent() = lines.filterNot { it.startsWith("ERROR ") }
    val fingerprint: String
    /** What it answers each line with; nothing, unless a test sets it. */
    @Volatile var answer: (String) -> List<String> = { emptyList() }
    /** The newest connection's output. */
    @Volatile private var out: java.io.Writer? = null

    /** Sends [line] on the newest connection. */
    fun say(line: String) {
        val w = out ?: return
        synchronized(w) { w.write(line + "\r\n"); w.flush() }
    }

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
            if (ipName != null) {
                val sans = GeneralNames(GeneralName(GeneralName.iPAddress, ipName))
                setExtensions(Extensions(Extension(Extension.subjectAlternativeName, false, DEROctetString(sans.getEncoded(ASN1Encoding.DER)))))
            }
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
                    runCatching {
                        // Opening either stream runs the handshake, so a refused one is noted.
                        out = s.getOutputStream().bufferedWriter()
                        s.getInputStream().bufferedReader().forEachLine { line ->
                            lines += line
                            answer(line).forEach(::say)
                        }
                    }.onFailure { lines += "ERROR $it" }
                }.apply { isDaemon = true; start() }
            }
        }.apply { isDaemon = true; start() }
    }

    /**
     * Makes its certificate the only one trusted, as one signed by a certificate authority is,
     * until the returned function is run.
     */
    fun trustedAsIfSigned(): () -> Unit {
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("t", cert) }
        checkedTrustForTest = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(ks) }.trustManagers
        return { checkedTrustForTest = null }
    }
}
