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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

/**
 * Secure DCC over real connections on this machine: each person's certificate is kept the first
 * time, and a different one, or none where there was one, is refused, as it may be someone else.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DccTlsTest {
    private val pool = Executors.newCachedThreadPool()

    /** Certificates kept, as the app keeps them per network and nick. */
    private class Pins : DccTls.PeerPins {
        val kept = HashMap<String, String>()
        override fun get(peer: String) = kept[peer]
        override fun set(peer: String, fingerprint: String) { kept[peer] = fingerprint }
    }
    private val pins = Pins()

    @Before fun setUp() { DccTls.pins = pins; newServerCertificate() }
    @After fun tearDown() { DccTls.pins = null; pool.shutdownNow() }

    /** Two ends of a connection on this machine: the one that accepted, and the one that dialled. */
    private fun connection(): Pair<Socket, Socket> = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { ss ->
        val dialled = Socket(ss.inetAddress, ss.localPort)
        ss.accept() to dialled
    }

    /** Heidrun's own TLS server certificate made again, as on another phone. */
    private fun newServerCertificate() {
        for (f in listOf("identity", "serverCtx", "clientCtx")) {
            DccTls::class.java.getDeclaredField(f).apply { isAccessible = true }.set(null, null)
        }
    }

    /** A certificate of its own, as another client has. */
    private fun certificate(): Pair<PrivateKey, X509Certificate> {
        val id = DccTls::class.java.getDeclaredMethod("ephemeralIdentity").apply { isAccessible = true }.invoke(DccTls)!!
        fun <T> field(name: String) = id.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(id) as T
        return field<PrivateKey>("key") to field("cert")
    }

    /** Another client's TLS: it accepts any server, and presents [cert] if it has one. */
    private fun otherClient(sock: Socket, cert: Pair<PrivateKey, X509Certificate>?): SSLSocket {
        val keys = cert?.let { (key, c) ->
            val ks = KeyStore.getInstance("PKCS12").apply { load(null); setKeyEntry("me", key, CharArray(0), arrayOf(c)) }
            KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, CharArray(0)) }.keyManagers
        }
        val any = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val ctx = SSLContext.getInstance("TLS").apply { init(keys, arrayOf(any), SecureRandom()) }
        return (ctx.socketFactory.createSocket(sock, "localhost", sock.port, true) as SSLSocket).apply {
            useClientMode = true
            startHandshake()
        }
    }

    /** Heidrun accepting a secure transfer from [peer], who connects with [cert]; Heidrun's result. */
    private fun acceptFrom(peer: String, cert: Pair<PrivateKey, X509Certificate>?): Result<SSLSocket> {
        val (accepted, dialled) = connection()
        val ours = pool.submit(Callable { runCatching { DccTls.wrap(accepted, server = true, peer = peer) } })
        pool.submit { runCatching { otherClient(dialled, cert).inputStream.read() } }
        return ours.get(30, TimeUnit.SECONDS).also { r -> r.getOrNull()?.close(); dialled.close() }
    }

    /**
     * Heidrun dialling [peer], who answers with Heidrun's own server certificate; Heidrun's result,
     * the server certificate's fingerprint as Heidrun shows it.
     */
    private fun dial(peer: String): Result<String?> {
        val (accepted, dialled) = connection()
        pool.submit { runCatching { DccTls.wrap(accepted, server = true).inputStream.read() } }
        return runCatching { DccTls.wrap(dialled, server = false, peer = peer).use { DccTls.describe(it, server = false).serverFingerprint } }
            .also { accepted.close() }
    }

    /** Heidrun accepting a secure transfer from [peer], whose Heidrun dials; Heidrun's result. */
    private fun acceptFromHeidrun(peer: String): Result<SSLSocket> {
        val (accepted, dialled) = connection()
        val ours = pool.submit(Callable { runCatching { DccTls.wrap(accepted, server = true, peer = peer) } })
        pool.submit { runCatching { DccTls.wrap(dialled, server = false).inputStream.read() } }
        return ours.get(30, TimeUnit.SECONDS).also { r -> r.getOrNull()?.close(); dialled.close() }
    }

    private fun assertRefused(r: Result<*>, peer: String) {
        val e = r.exceptionOrNull()
        assertTrue("expected $peer refused, got $e", e is DccTls.PeerChanged && e.peer == peer)
    }

    @Test
    fun dialledTheServersCertificateIsKeptAndADifferentOneRefused() {
        val shown = dial("net/bob").getOrThrow()
        assertNotNull(shown)
        assertEquals(shown, pins.kept["net/bob"])
        assertTrue(dial("net/bob").isSuccess)
        newServerCertificate()
        assertRefused(dial("net/bob"), "net/bob")
        // Someone else is someone else.
        assertTrue(dial("net/carol").isSuccess)
    }

    @Test
    fun acceptedAClientsCertificateIsKeptAndADifferentOneRefused() {
        val bob = certificate()
        assertTrue(acceptFrom("net/bob", bob).isSuccess)
        assertNotNull(pins.kept["net/bob"])
        assertTrue(acceptFrom("net/bob", bob).isSuccess)
        assertRefused(acceptFrom("net/bob", certificate()), "net/bob")
    }

    @Test
    fun heidrunDiallingShowsTheCertificateKeptWhenItWasDialled() {
        // We dialled Bob's Heidrun: its certificate is kept. Now it dials us, with the same one.
        dial("net/bob").getOrThrow()
        assertTrue(acceptFromHeidrun("net/bob").isSuccess)
        // And the other way round: kept as it dialled us, matched when we dial it.
        assertTrue(acceptFromHeidrun("net/carol").isSuccess)
        assertNotNull(pins.kept["net/carol"])
        assertTrue(dial("net/carol").isSuccess)
    }

    @Test
    fun aClientWithoutACertificateIsTakenWhenNoneWasKept() {
        assertTrue(acceptFrom("net/bob", null).isSuccess)
        assertNull(pins.kept["net/bob"])
    }

    @Test
    fun aClientWithoutACertificateIsRefusedWhereOneWasKept() {
        assertTrue(acceptFrom("net/bob", certificate()).isSuccess)
        // Someone connecting first, as bob, without one.
        assertRefused(acceptFrom("net/bob", null), "net/bob")
    }

    @Test
    fun withNowhereToKeepThemNothingIsChecked() {
        DccTls.pins = null
        assertTrue(dial("net/bob").isSuccess)
        newServerCertificate()
        assertTrue(dial("net/bob").isSuccess)
    }

    @Test
    fun somethingThatIsntTlsFailsAndClosesTheConnection() {
        val (accepted, dialled) = connection()
        pool.submit { runCatching { dialled.getOutputStream().write("not tls at all\r\n\r\n".toByteArray()); dialled.close() } }
        try {
            DccTls.wrap(accepted, server = true, peer = "net/bob")
            fail("expected the handshake to fail")
        } catch (e: IOException) {
            assertTrue(e.message!!.startsWith("TLS"))
        }
        assertTrue(accepted.isClosed)
    }
}
