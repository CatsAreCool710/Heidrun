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

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * An avatar's or a network icon's address is someone else's choice, so it's fetched only from a
 * public address: one on your own phone or home network is never reached.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RemoteBitmapsTest {
    /** A web server on this phone, counting the requests it gets, until [block] is done. */
    private fun localServer(block: (port: Int, reached: AtomicInteger) -> Unit) {
        val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val reached = AtomicInteger()
        thread(isDaemon = true) {
            runCatching {
                while (true) server.accept().use { s ->
                    reached.incrementAndGet()
                    s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n".toByteArray())
                }
            }
        }
        try {
            block(server.localPort, reached)
        } finally {
            server.close()
        }
    }

    @Test
    fun aLocalAddressIsNeverReached() = localServer { port, reached ->
        for (host in listOf("127.0.0.1", "localhost")) {
            assertNull(runBlocking { RemoteBitmaps.fetch("http://$host:$port/me.png") })
        }
        assertEquals(0, reached.get())
    }

    @Test
    fun yourOwnServerIsReachedAtHomeToo() = localServer { port, reached ->
        // A bouncer on your home network keeps the avatars uploaded to it; another address there
        // is still refused.
        RemoteBitmaps.ownHosts = { setOf("127.0.0.1") }
        try {
            runBlocking { RemoteBitmaps.fetch("http://127.0.0.1:$port/avatar.png") }
            assertEquals(1, reached.get())
            runBlocking { RemoteBitmaps.fetch("http://localhost:$port/other.png") }
            assertEquals(1, reached.get())
        } finally {
            RemoteBitmaps.ownHosts = { emptySet() }
        }
    }
}
