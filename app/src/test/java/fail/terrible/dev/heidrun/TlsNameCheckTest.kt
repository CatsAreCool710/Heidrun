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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date

/** Whether a server's certificate is for the host connected to, as RFC 6125 has it, and what it names. */
class TlsNameCheckTest {

    private val key = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    /** A certificate with the subject [cn], naming [dns] and the IP addresses [ips]. */
    private fun cert(cn: String = "server", dns: List<String> = emptyList(), ips: List<String> = emptyList()): X509Certificate {
        val name = X500Name("CN=$cn")
        val alg = AlgorithmIdentifier(X9ObjectIdentifiers.ecdsa_with_SHA256)
        val now = System.currentTimeMillis()
        val names = dns.map { GeneralName(GeneralName.dNSName, it) } + ips.map { GeneralName(GeneralName.iPAddress, it) }
        val tbs = V3TBSCertificateGenerator().apply {
            setSerialNumber(ASN1Integer(BigInteger.valueOf(now)))
            setSignature(alg); setIssuer(name); setSubject(name)
            setStartDate(Time(Date(now - 86_400_000))); setEndDate(Time(Date(now + 86_400_000)))
            setSubjectPublicKeyInfo(SubjectPublicKeyInfo.getInstance(key.public.encoded))
            if (names.isNotEmpty()) setExtensions(Extensions(Extension(Extension.subjectAlternativeName, false,
                DEROctetString(GeneralNames(names.toTypedArray())))))
        }.generateTBSCertificate()
        val sig = Signature.getInstance("SHA256withECDSA").run { initSign(key.private); update(tbs.getEncoded(ASN1Encoding.DER)); sign() }
        val der = DERSequence(arrayOf<ASN1Encodable>(tbs, alg, DERBitString(sig))).getEncoded(ASN1Encoding.DER)
        return CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate
    }

    @Test
    fun aNameInTheCertificateMatchesWhateverItsCase() {
        val c = cert(dns = listOf("irc.example.net", "Other.Example.NET"))
        assertTrue(hostnameMatchesCert("irc.example.net", c))
        assertTrue(hostnameMatchesCert("IRC.Example.Net", c))
        assertTrue(hostnameMatchesCert("other.example.net", c))
        // A fully qualified name's last dot.
        assertTrue(hostnameMatchesCert("irc.example.net.", c))
        assertFalse(hostnameMatchesCert("example.net", c))
        assertFalse(hostnameMatchesCert("irc.example.net.evil.test", c))
    }

    @Test
    fun aWildcardIsOneWholeLabel() {
        val c = cert(dns = listOf("*.libera.chat"))
        assertTrue(hostnameMatchesCert("irc.libera.chat", c))
        assertFalse(hostnameMatchesCert("libera.chat", c))
        assertFalse(hostnameMatchesCert("a.irc.libera.chat", c))
        assertFalse(hostnameMatchesCert("irclibera.chat", c))
    }

    @Test
    fun theSubjectNameAloneIsNotEnough() {
        // RFC 6125: with no names in it, a certificate's CN isn't checked.
        val c = cert(cn = "irc.example.net")
        assertFalse(hostnameMatchesCert("irc.example.net", c))
        // But it's still said, to show what the certificate is for.
        assertEquals(listOf("irc.example.net"), certIdentities(c))
    }

    @Test
    fun anIpAddressMatchesItsOwnEntryInEitherForm() {
        val c = cert(ips = listOf("192.0.2.7", "2001:db8::1"))
        assertTrue(hostnameMatchesCert("192.0.2.7", c))
        assertFalse(hostnameMatchesCert("192.0.2.8", c))
        // IPv6 written short or in full is the same address.
        assertTrue(hostnameMatchesCert("2001:db8::1", c))
        assertTrue(hostnameMatchesCert("2001:DB8:0:0:0:0:0:1", c))
        assertFalse(hostnameMatchesCert("2001:db8::2", c))
    }

    @Test
    fun anIpAddressIsNeverMatchedByAName() {
        // A name that looks like the address, or a wildcard over its last parts, doesn't count.
        assertFalse(hostnameMatchesCert("1.2.3.4", cert(dns = listOf("*.2.3.4"))))
        assertFalse(hostnameMatchesCert("1.2.3.4", cert(dns = listOf("1.2.3.4"))))
        // And a name isn't matched by an IP entry.
        assertFalse(hostnameMatchesCert("irc.example.net", cert(ips = listOf("192.0.2.7"))))
    }

    @Test
    fun everyIdentityIsListedOnceInLowerCase() {
        val c = cert(cn = "Main.Example.NET", dns = listOf("main.example.net", "*.Example.net"), ips = listOf("192.0.2.7"))
        assertEquals(listOf("main.example.net", "*.example.net", "192.0.2.7"), certIdentities(c))
    }
}
