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

import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/**
 * A TLS connection whose server hangs up before the handshake is done, as one restarting does or
 * as a phone moving between networks sees: it's tried again, not stopped as a certificate refused.
 */
class VmTlsDropTest : VmTest() {
    /**
     * Takes each connection, reads the client's hello and hangs up without answering. It's read
     * first so the close is a clean one, not a reset for data left unread.
     */
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val accepted = AtomicInteger()

    init {
        kotlin.concurrent.thread(isDaemon = true) {
            while (!server.isClosed) runCatching {
                server.accept().use { s ->
                    accepted.incrementAndGet()
                    s.soTimeout = 2_000
                    runCatching { s.getInputStream().read(ByteArray(4096)) }
                    s.shutdownOutput()
                    runCatching { while (s.getInputStream().read(ByteArray(4096)) >= 0) Unit }
                }
            }
        }
    }

    @After fun closeServer() = server.close()

    @Test
    fun aHandshakeCutShortIsTriedAgain() {
        val h = app(profile = { copy(useTls = true, port = server.localPort, allowInvalidCerts = true) }, registers = false)
        h.waitFor { accepted.get() >= 1 && h.vm.state.value.connections[h.netId]?.connecting == false }
        val halted = h.ctx.getString(R.string.vm_status_tls_halted)
        // Through the backoff, a minute at most, on Android's clock.
        val deadline = System.currentTimeMillis() + TEST_TIMEOUT_MS
        var waited = 0L
        while (accepted.get() < 2 && System.currentTimeMillis() < deadline && waited < 120_000L) {
            assertFalse(h.lines("*server*").toString(), h.netId in h.vm.authBlockedReconnect)
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
            waited += 500
            Thread.sleep(10)
        }
        assertFalse(h.vm.state.value.connections[h.netId]?.status, h.vm.state.value.connections[h.netId]?.status == halted)
        assertFalse(h.netId in h.vm.authBlockedReconnect)
        h.waitFor { accepted.get() >= 2 }
    }
}
