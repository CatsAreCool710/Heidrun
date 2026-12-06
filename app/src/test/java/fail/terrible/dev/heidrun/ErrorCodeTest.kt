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

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What a failed or dropped connection is taken for: what a retry won't fix stops reconnecting, so
 * a handshake cut short by the network mustn't be taken for a certificate refused. The messages
 * are Conscrypt's, as Android throws them, and the JDK's.
 */
class ErrorCodeTest {
    private fun handshake(msg: String, cause: Throwable? = null) = SSLHandshakeException(msg).apply { cause?.let { initCause(it) } }

    @Test
    fun aProxyNotRunningIsRetriedButARefusalPastItIsnt() {
        // Under it, the proxy hop was refused: not the server, so not a wrong address.
        val down = fail.terrible.dev.heidrun.connection.ProxyException("can't reach the proxy at 127.0.0.1:9050: Connection refused",
            fail.terrible.dev.heidrun.connection.ProxyFailure.PROXY_UNREACHABLE, java.net.ConnectException("Connection refused"))
        assertEquals(DisconnectCode.CONNECTION_ERROR, errorCode(down))
        assertEquals(DisconnectCode.CONNECT_FAILED, connectFailureCode(down))
        // The server refusing the proxy's connection is as a server refusing ours.
        val refused = fail.terrible.dev.heidrun.connection.ProxyException("SOCKS5: connection refused by destination",
            fail.terrible.dev.heidrun.connection.ProxyFailure.SERVER_REFUSED)
        assertEquals(DisconnectCode.HOST_UNREACHABLE, errorCode(refused))
    }

    @Test
    fun aHandshakeCutShortIsRetried() {
        val reset = handshake("SSL handshake aborted: ssl=0x7b1c2e: I/O error during system call, Connection reset by peer")
        assertEquals(DisconnectCode.CONNECTION_RESET, errorCode(reset))
        assertEquals(DisconnectCode.CONNECT_FAILED, connectFailureCode(reset))
        val timedOut = handshake("SSL handshake aborted: ssl=0x7b1c2e: I/O error during system call, Connection timed out")
        assertEquals(DisconnectCode.READ_TIMEOUT, errorCode(timedOut))
        for (msg in listOf("Connection closed by peer", "Remote host terminated the handshake",
            "Remote host closed connection during handshake",
            "SSL handshake aborted: ssl=0x7b1c2e: I/O error during system call, Software caused connection abort")) {
            assertEquals(msg, DisconnectCode.CONNECTION_ERROR, errorCode(handshake(msg)))
            assertEquals(msg, DisconnectCode.CONNECT_FAILED, connectFailureCode(handshake(msg)))
        }
        // Conscrypt's engine socket: the end of the stream, as the cause.
        val eof = handshake("connection closed", java.io.EOFException("connection closed"))
        assertEquals(DisconnectCode.CONNECT_FAILED, connectFailureCode(eof))
    }

    @Test
    fun aRefusedHandshakeIsntRetried() {
        for (e in listOf(
            handshake("java.security.cert.CertPathValidatorException: Trust anchor for certification path not found."),
            handshake("Handshake failed", IOException("error:10000410:SSL routines:OPENSSL_internal:SSLV3_ALERT_HANDSHAKE_FAILURE")),
            handshake("SSL handshake aborted: ssl=0x7b: Failure in SSL library, usually a protocol error\nerror:1000042e:SSL routines:OPENSSL_internal:TLSV1_ALERT_PROTOCOL_VERSION"),
            handshake("No subject alternative names present"),
            // A certificate refused, then the server hanging up, is still the certificate.
            handshake("Connection closed by peer", IOException("CERTIFICATE_VERIFY_FAILED")),
        )) {
            assertEquals(e.message, DisconnectCode.TLS_UNRECOVERABLE, errorCode(e))
            assertEquals(e.message, DisconnectCode.TLS_UNRECOVERABLE, connectFailureCode(e))
        }
    }

    @Test
    fun theRestAsBefore() {
        assertEquals(DisconnectCode.HOST_UNREACHABLE, errorCode(UnknownHostException("irc.example.net")))
        assertEquals(DisconnectCode.HOST_UNREACHABLE, errorCode(IOException("failed to connect: Connection refused")))
        assertEquals(DisconnectCode.READ_TIMEOUT, errorCode(IOException("wrapped", SocketTimeoutException("x"))))
        assertEquals(DisconnectCode.CONNECTION_RESET, errorCode(IOException("Broken pipe")))
        assertEquals(DisconnectCode.CONNECTION_ERROR, errorCode(IOException("something else")))
        assertEquals(DisconnectCode.CONNECT_FAILED, connectFailureCode(IOException("something else")))
        assertEquals(DisconnectCode.HOST_UNREACHABLE, connectFailureCode(UnknownHostException("irc.example.net")))
    }
}
