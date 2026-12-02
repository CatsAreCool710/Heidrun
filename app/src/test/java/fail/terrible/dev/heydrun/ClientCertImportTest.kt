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

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heydrun.data.SecretStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.X509KeyManager

/**
 * Client certificates as they're picked on the network screen, in each form openssl writes them:
 * one PEM file (Ed25519 too, as Libera's guide makes it), a certificate and key apart (PKCS#8,
 * encrypted, or RSA's and EC's older forms), or a .p12.
 * What's stored is opened as a connection opens it, and its key has to sign for its certificate.
 * The files are under test resources, made with openssl 3 at its defaults.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClientCertImportTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val store = SecretStore(ctx)
    private val net = "certnet"

    @Before fun keystore() = FakeAndroidKeyStore.install()

    /** A resource file copied where the content resolver can open it. */
    private fun uri(vararg names: String): Uri {
        val out = File(ctx.cacheDir, names.joinToString("+")).apply { delete() }
        for (n in names) out.appendBytes(javaClass.getResourceAsStream("/client_certs/$n")!!.readBytes())
        return Uri.fromFile(out)
    }

    /** Import, then open what was stored as a connection does and check the key is the certificate's. */
    private fun importAndOpen(draft: ClientCertDraft, cn: String): SecretStore.StoredClientCert {
        val stored = store.importClientCert(net, draft)
        val cert = store.loadTlsClientCert(net, stored.certId)!!
        val pwd = cert.password?.toCharArray()
        val ks = KeyStore.getInstance("PKCS12").apply { cert.pkcs12.inputStream().use { load(it, pwd) } }
        val km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            .apply { init(ks, pwd) }.keyManagers.single() as X509KeyManager
        val alias = ks.aliases().toList().single()
        val chain = km.getCertificateChain(alias)
        val key = km.getPrivateKey(alias)
        assertTrue(chain[0].subjectX500Principal.name, chain[0].subjectX500Principal.name == "CN=$cn")
        assertTrue("the key signs for its certificate", signsFor(key, chain[0]))
        return stored
    }

    private fun signsFor(key: PrivateKey, cert: X509Certificate): Boolean {
        val alg = when (key.algorithm) {
            "EC" -> "SHA256withECDSA"
            "EdDSA", "Ed25519", "1.3.101.112" -> "Ed25519"
            else -> "SHA256withRSA"
        }
        val data = "heydrun".toByteArray()
        val sig = Signature.getInstance(alg).apply { initSign(key); update(data) }.sign()
        return Signature.getInstance(alg).apply { initVerify(cert.publicKey); update(data) }.verify(sig)
    }

    private fun draft(format: ClientCertFormat, uri: Uri, key: Uri? = null, password: String? = null) =
        ClientCertDraft(format = format, uri = uri, keyUri = key, password = password)

    @Test
    fun aPemBundleWithItsKey() {
        val s = importAndOpen(draft(ClientCertFormat.PEM_BUNDLE, uri("rsa.crt", "rsa.key")), "heydrun-test-rsa")
        assertEquals("Client certificate", s.label)
    }

    @Test
    fun aPemBundleWithTheKeyFirst() {
        importAndOpen(draft(ClientCertFormat.PEM_BUNDLE, uri("ec.key", "ec.crt")), "heydrun-test-ec")
    }

    @Test
    fun aCertificateAndAnRsaKeyApart() {
        importAndOpen(draft(ClientCertFormat.CERT_AND_KEY, uri("rsa.crt"), uri("rsa.key")), "heydrun-test-rsa")
    }

    @Test
    fun anRsaKeyInItsOlderForm() {
        importAndOpen(draft(ClientCertFormat.CERT_AND_KEY, uri("rsa.crt"), uri("rsa-pkcs1.key")), "heydrun-test-rsa")
    }

    @Test
    fun anEcKey() {
        importAndOpen(draft(ClientCertFormat.CERT_AND_KEY, uri("ec.crt"), uri("ec.key")), "heydrun-test-ec")
    }

    @Test
    fun anEcKeyInItsOlderForm() {
        importAndOpen(draft(ClientCertFormat.CERT_AND_KEY, uri("ec.crt"), uri("ec-sec1.key")), "heydrun-test-ec")
    }

    @Test
    fun anEncryptedKeyAsOpensslWritesItNow() {
        importAndOpen(draft(ClientCertFormat.CERT_AND_KEY, uri("rsa.crt"), uri("rsa-enc.key"), "hunter2"), "heydrun-test-rsa")
    }

    @Test
    fun anEncryptedKeyInTheOlderForm() {
        importAndOpen(draft(ClientCertFormat.CERT_AND_KEY, uri("rsa.crt"), uri("rsa-enc-legacy.key"), "hunter2"), "heydrun-test-rsa")
    }

    @Test
    fun anEncryptedKeyWithoutItsPasswordSaysSo() {
        try {
            store.importClientCert(net, draft(ClientCertFormat.CERT_AND_KEY, uri("rsa.crt"), uri("rsa-enc.key")))
            fail("imported")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message, "password" in e.message!!)
        }
    }

    @Test
    fun aP12AsOpensslWritesItNow() {
        val s = importAndOpen(ClientCertDraft(ClientCertFormat.PKCS12, uri("rsa.p12"), password = "pw", displayName = "mine"), "heydrun-test-rsa")
        assertEquals("mine", s.label)
    }

    @Test
    fun aP12InTheOlderForm() {
        importAndOpen(draft(ClientCertFormat.PKCS12, uri("rsa-legacy.p12"), password = "pw"), "heydrun-test-rsa")
    }

    @Test
    fun aKeyThatIsntTheCertificatesIsRefused() {
        val stored = { File(ctx.filesDir, "client_certs").listFiles().orEmpty().size }
        val before = stored()
        try {
            store.importClientCert(net, draft(ClientCertFormat.CERT_AND_KEY, uri("rsa.crt"), uri("ec.key")))
            fail("imported a key that can't sign for the certificate")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message, "match" in e.message!!)
        }
        // Nothing kept of it.
        assertEquals(before, stored())
    }

    @Test
    fun anEd25519KeyAsLiberasGuideMakesIt() {
        // openssl req -x509 -new -newkey ed25519 -sha256 -nodes -out libera.pem -keyout libera.pem
        importAndOpen(draft(ClientCertFormat.PEM_BUNDLE, uri("libera-ed25519.pem")), "heydrun-test-ed")
    }

    /** Android asks a key manager for EC or RSA keys only, whatever the server takes. */
    @Test
    fun anEd25519KeyIsOfferedWhenOnlyEcOrRsaIsAskedFor() {
        val cert = store.loadTlsClientCert(net, store.importClientCert(net, draft(ClientCertFormat.PEM_BUNDLE, uri("libera-ed25519.pem"))).certId)!!
        val pwd = cert.password?.toCharArray()
        val ks = KeyStore.getInstance("PKCS12").apply { cert.pkcs12.inputStream().use { load(it, pwd) } }
        val inner = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            .apply { init(ks, pwd) }.keyManagers.single() as X509KeyManager
        assertNull(inner.chooseClientAlias(arrayOf("EC", "RSA"), null, null))
        val km = StoredCertKeyManager(inner, ks, pwd)
        val alias = km.chooseClientAlias(arrayOf("EC", "RSA"), null, null)
        assertTrue(signsFor(km.getPrivateKey(alias)!!, km.getCertificateChain(alias)!![0]))
        assertEquals("CN=heydrun-test-ed", km.getCertificateChain(alias)!![0].subjectX500Principal.name)
    }

    @Test
    fun anRsaKeyIsStillChosenAsBefore() {
        val cert = store.loadTlsClientCert(net, store.importClientCert(net, draft(ClientCertFormat.PEM_BUNDLE, uri("rsa.crt", "rsa.key"))).certId)!!
        val pwd = cert.password?.toCharArray()
        val ks = KeyStore.getInstance("PKCS12").apply { cert.pkcs12.inputStream().use { load(it, pwd) } }
        val inner = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            .apply { init(ks, pwd) }.keyManagers.single() as X509KeyManager
        val km = StoredCertKeyManager(inner, ks, pwd)
        assertEquals(inner.chooseClientAlias(arrayOf("RSA"), null, null), km.chooseClientAlias(arrayOf("RSA"), null, null))
        val alias = km.chooseClientAlias(arrayOf("RSA"), null, null)
        assertTrue(signsFor(km.getPrivateKey(alias)!!, km.getCertificateChain(alias)!![0]))
    }

    @Test
    fun removingItLeavesNothingToLoad() {
        val s = importAndOpen(draft(ClientCertFormat.PEM_BUNDLE, uri("rsa.crt", "rsa.key")), "heydrun-test-rsa")
        store.removeClientCert(net, s.certId)
        assertNull(store.loadTlsClientCert(net, s.certId))
        assertFalse(File(ctx.filesDir, "client_certs/${s.certId}.bin").exists())
    }
}
