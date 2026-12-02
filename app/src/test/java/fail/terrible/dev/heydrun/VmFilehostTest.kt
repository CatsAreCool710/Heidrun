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

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Uploads from a network that offers a file host: the login that goes with the file, kept from
 * a host that isn't the network's own, and no upload where the network or you don't offer one.
 */
class VmFilehostTest : VmTest() {
    /** The Authorization each upload came with, or "" for none. */
    private val logins = CopyOnWriteArrayList<String>()
    private var code = 201
    private val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { ex ->
            ex.requestBody.readBytes()
            if (ex.requestMethod == "POST") logins += ex.requestHeaders.getFirst("Authorization").orEmpty()
            if (ex.requestMethod == "POST" && code == 201) ex.responseHeaders.add("Location", "/f/1.txt")
            ex.sendResponseHeaders(if (ex.requestMethod == "POST") code else 404, -1)
            ex.close()
        }
        start()
    }

    @After fun stopHttp() = http.stop(0)

    private fun offering(host: String) = listOf(
        ":srv 001 me :Welcome",
        ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ SOJU.IM/FILEHOST=http://$host:${http.address.port}/upload :are supported",
        ":srv 376 me :End of MOTD",
    )

    /** Upload a small file and wait for what the app says came of it. */
    private fun VmHarness.upload(): Pair<String?, String?> {
        var done: Pair<String?, String?>? = null
        vm.uploadBytesToFilehost(netId, "hello".toByteArray(), "a.txt", "text/plain") { url, err -> done = url to err }
        waitFor { done != null }
        return done!!
    }

    @Test
    fun theServerPasswordGoesToTheNetworksOwnHost() {
        val h = app(welcome = offering("127.0.0.1"), profile = { copy(serverPassword = "srv-pw") })
        h.waitFor { h.vm.state.value.connections[h.netId]?.filehostUrl != null }
        val (url, err) = h.upload()
        assertNull(err)
        assertEquals("http://127.0.0.1:${http.address.port}/f/1.txt", url)
        assertEquals("Basic " + Base64.getEncoder().encodeToString("me:srv-pw".toByteArray()), logins.single())
    }

    @Test
    fun anotherHostGetsNoPasswordAndARefusalSaysWhy() {
        code = 401
        // localhost isn't the 127.0.0.1 the network connects to.
        val h = app(welcome = offering("localhost"), profile = { copy(serverPassword = "srv-pw") })
        h.waitFor { h.vm.state.value.connections[h.netId]?.filehostUrl != null }
        val (url, err) = h.upload()
        assertNull(url)
        assertEquals("", logins.single())
        assertTrue(err, "Credentials were not sent: the upload host localhost is not part of 127.0.0.1" in err!!)
    }

    @Test
    fun aNetworkWithoutAFileHostOffersNone() {
        val h = app()
        val (url, err) = h.upload()
        assertNull(url)
        assertEquals(h.ctx.getString(R.string.vm_upload_unsupported), err)
        assertTrue(logins.isEmpty())
    }

    @Test
    fun uploadsTurnedOffForTheNetworkOfferNone() {
        val h = app(welcome = offering("127.0.0.1"), profile = { copy(caps = caps.copy(filehostUploads = false)) })
        h.waitFor { h.vm.state.value.connections[h.netId]?.connected == true }
        assertNull(h.vm.state.value.connections[h.netId]?.filehostUrl)
        assertTrue(h.upload().second != null)
        assertTrue(logins.isEmpty())
    }
}
