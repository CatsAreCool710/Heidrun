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

import fail.terrible.dev.heidrun.connection.ProxyConfig
import fail.terrible.dev.heidrun.connection.ProxyException
import fail.terrible.dev.heidrun.connection.ProxyFailure
import fail.terrible.dev.heidrun.connection.ProxyType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

/**
 * What a failed connection says, in the user's language: each error as Android throws it, with
 * its own wording, is said as what happened rather than passed on in English.
 */
class FriendlyErrorTest {
    private val client = IrcClient(IrcConfig(
        host = "irc.example.org", port = 6697, useTls = true, allowInvalidCerts = false,
        nick = "me", altNick = null, username = "u", realname = "r",
        proxy = ProxyConfig(ProxyType.SOCKS5, "127.0.0.1", 9050),
    )).apply { strings = { id, args -> "s$id" + args.joinToString("") { "|$it" } } }

    private fun said(t: Throwable) = client.friendlyErrorMessage(t)
    private fun s(id: Int, vararg args: Any) = "s$id" + args.joinToString("") { "|$it" }

    @Test
    fun connectingFailures() {
        assertEquals(s(R.string.core_err_connection_refused), said(ConnectException(
            "failed to connect to irc.example.org/192.0.2.1 (port 6697) from /:: (port 0) after 30000ms: isConnected failed: ECONNREFUSED (Connection refused)")))
        // Android's connect timeout names the wait, never "timed out".
        assertEquals(s(R.string.core_err_connection_timed_out), said(SocketTimeoutException(
            "failed to connect to irc.example.org/192.0.2.1 (port 6697) from /192.168.1.5 (port 40512) after 30000ms")))
        assertEquals(s(R.string.core_err_connection_timed_out), said(SocketTimeoutException("Read timed out")))
        assertEquals(s(R.string.core_err_network_unreachable), said(ConnectException(
            "failed to connect to irc.example.org/192.0.2.1 (port 6697) from /:: (port 0) after 30000ms: connect failed: ENETUNREACH (Network is unreachable)")))
        assertEquals(s(R.string.core_err_network_unreachable), said(NoRouteToHostException(
            "failed to connect to irc.example.org/192.0.2.1 (port 6697) from /:: (port 0) after 30000ms: connect failed: EHOSTUNREACH (No route to host)")))
        assertEquals(s(R.string.core_err_dns_failed), said(UnknownHostException(
            "Unable to resolve host \"irc.example.org\": No address associated with hostname")))
    }

    @Test
    fun droppedConnections() {
        assertEquals(s(R.string.core_err_connection_reset), said(SocketException("Connection reset")))
        assertEquals(s(R.string.core_err_broken_pipe), said(SocketException("sendto failed: EPIPE (Broken pipe)")))
        // A switch between Wi-Fi and mobile data, as Android says it.
        assertEquals(s(R.string.core_err_connection_closed), said(SocketException("Software caused connection abort")))
        assertEquals(s(R.string.core_err_connection_closed), said(SocketException("Socket closed")))
        assertEquals(s(R.string.core_err_connection_closed), said(SocketException("Socket is closed")))
        assertEquals(s(R.string.core_err_connection_closed), said(EOFException()))
    }

    @Test
    fun tlsFailures() {
        assertEquals(s(R.string.core_err_tls_cert_verify), said(SSLHandshakeException(
            "java.security.cert.CertPathValidatorException: Trust anchor for certification path not found.")))
        assertEquals(s(R.string.core_err_connection_reset), said(SSLException(
            "Read error: ssl=0x7b1c2e: I/O error during system call, Connection reset by peer")))
    }

    @Test
    fun aProxysFailureIsTheProxys() {
        val down = ProxyException("can't reach the proxy at 127.0.0.1:9050: Connection refused", ProxyFailure.PROXY_UNREACHABLE,
            ConnectException("Connection refused"))
        assertEquals(s(R.string.core_err_proxy_unreachable, "127.0.0.1:9050"), said(down))
        assertEquals(s(R.string.core_err_proxy_needs_login), said(ProxyException("x", ProxyFailure.NEEDS_LOGIN)))
        assertEquals(s(R.string.core_err_proxy_server_refused), said(ProxyException("SOCKS5: connection refused by destination", ProxyFailure.SERVER_REFUSED)))
        // Wrapped, as the connect wraps it.
        assertEquals(s(R.string.core_err_proxy_cant_reach), said(IOException("connect", ProxyException("x", ProxyFailure.CANT_REACH))))
    }
}
