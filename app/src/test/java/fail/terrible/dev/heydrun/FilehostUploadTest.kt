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

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Uploads to a FILEHOST server, here a local one that keeps every request it's sent: what goes
 * in the request, the link that comes back, and what's refused before or after sending.
 */
class FilehostUploadTest {
    private class Request(val method: String, val path: String, val headers: Map<String, String>, val body: ByteArray)

    private val requests = CopyOnWriteArrayList<Request>()
    private var reply: (HttpExchange) -> Unit = { it.respond(201, "Location" to "/f/abc.txt") }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { ex ->
            val body = ex.requestBody.readBytes()
            requests += Request(ex.requestMethod, ex.requestURI.path,
                ex.requestHeaders.mapValues { it.value.joinToString(",") }.mapKeys { it.key.lowercase() }, body)
            if (ex.requestMethod == "OPTIONS") ex.respond(optionsCode, *optionsHeaders) else reply(ex)
        }
        start()
    }
    private var optionsCode = 404
    private var optionsHeaders = arrayOf<Pair<String, String>>()
    private val url = "http://127.0.0.1:${server.address.port}/upload"

    @After fun stop() = server.stop(0)

    private fun HttpExchange.respond(code: Int, vararg headers: Pair<String, String>, body: String = "") {
        for ((k, v) in headers) responseHeaders.add(k, v)
        val bytes = body.toByteArray()
        sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) responseBody.use { it.write(bytes) }
        close()
    }

    private fun upload(
        data: ByteArray = "hello".toByteArray(), length: Long = data.size.toLong(), name: String? = "notes.txt",
        type: String? = "text/plain", user: String? = "me", pass: String? = "pw", tls: Boolean = false,
        withheld: String? = null, at: String = url,
    ) = FilehostUpload.upload(at, user, pass, name, type, length, data.inputStream(), tls, withheld, 5_000, 5_000)

    private fun posts() = requests.filter { it.method == "POST" }

    @Test
    fun theFileGoesWithItsTypeNameAndLoginAndTheLinkComesBack() {
        val r = upload()
        assertEquals(url.replace("/upload", "/f/abc.txt"), r.url)
        val p = posts().single()
        assertEquals("/upload", p.path)
        assertEquals("hello", String(p.body))
        assertEquals("text/plain", p.headers["content-type"])
        assertEquals("attachment; filename=\"notes.txt\"", p.headers["content-disposition"])
        assertEquals("Basic " + Base64.getEncoder().encodeToString("me:pw".toByteArray()), p.headers["authorization"])
    }

    @Test
    fun withoutAPasswordNoLoginIsSent() {
        assertTrue(upload(pass = null).ok)
        assertNull(posts().single().headers["authorization"])
        // Nor asked about first.
        assertNull(requests.first { it.method == "OPTIONS" }.headers["authorization"])
    }

    @Test
    fun aFileOfUnknownSizeIsSentWhole() {
        val data = ByteArray(200_000) { (it % 251).toByte() }
        assertTrue(upload(data, length = -1).ok)
        assertTrue(posts().single().body.contentEquals(data))
    }

    @Test
    fun aNameIsMadeSafeForTheHeader() {
        upload(name = "../../etc/pass\"wd\r\nX-Evil: 1 é.txt")
        // A colon counts as a path's separator too, as in C:\, so only what's after the last is kept.
        assertEquals("attachment; filename=\"1 _.txt\"", posts().single().headers["content-disposition"])
        assertEquals("file", FilehostUpload.sanitizeFileName("C:\\"))
        assertEquals("file", FilehostUpload.sanitizeFileName(null))
    }

    @Test
    fun aTypeTheServerWontTakeIsRefusedBeforeSending() {
        optionsCode = 200
        optionsHeaders = arrayOf("Accept-Post" to "image/*, video/mp4")
        val r = upload()
        assertFalse(r.ok)
        assertTrue(r.error, "text/plain" in r.error!! && "image/*" in r.error!!)
        assertTrue(posts().isEmpty())
        // One it takes goes.
        assertTrue(upload(type = "image/png").ok)
    }

    @Test
    fun aFileShorterThanItsSizeIsntSentAsComplete() {
        val r = upload("abc".toByteArray(), length = 10)
        assertTrue(r.error, FilehostUpload.isLengthMismatch(r.error))
        // The server never saw a whole request to store.
        assertTrue(posts().none { it.body.size == 10 })
    }

    @Test
    fun aFileLongerThanItsSizeIsALengthMismatch() {
        val r = upload(ByteArray(300_000), length = 10)
        assertTrue(r.error, FilehostUpload.isLengthMismatch(r.error))
        assertTrue(posts().none { it.body.size == 300_000 })
    }

    @Test
    fun aRedirectIsNamedNotFollowed() {
        reply = { it.respond(301, "Location" to "https://elsewhere.example/upload/") }
        val r = upload()
        assertTrue(r.error, "https://elsewhere.example/upload/" in r.error!!)
        assertEquals(1, posts().size)
    }

    @Test
    fun refusalsSayWhy() {
        reply = { it.respond(401) }
        assertEquals("Upload rejected: authentication failed (401)", upload().error)
        val withheld = upload(pass = null, withheld = "the upload host x is not part of y").error!!
        assertTrue(withheld, "Credentials were not sent: the upload host x is not part of y" in withheld)
        reply = { it.respond(413) }
        assertEquals("Upload rejected: file too large for this server (413)", upload().error)
        // A body's control characters and spacing are collapsed, and it's cut short.
        reply = { it.respond(500, body = "disk\r\n\u0007  full" + "x".repeat(400)) }
        val e = upload().error!!
        assertTrue(e, e.startsWith("Upload failed: HTTP 500: disk full"))
        assertTrue(e, e.length < 240)
    }

    @Test
    fun aLinkThatIsntWebIsRefused() {
        reply = { it.respond(201) }
        assertTrue(upload().error!!.contains("no Location"))
        reply = { it.respond(201, "Location" to "javascript:alert(1)") }
        assertFalse(upload().ok)
        reply = { it.respond(201, "Location" to "ftp://files.example/a") }
        assertTrue(upload().error!!.contains("ftp"))
    }

    @Test
    fun anEncryptedConnectionNeverUploadsOrLinksInTheClear() {
        val r = upload(tls = true)
        assertTrue(r.error, r.error!!.startsWith("Refusing upload"))
        assertTrue(requests.isEmpty())
        assertTrue(upload(at = "ftp://127.0.0.1/x").error!!.startsWith("Unsupported filehost URL scheme"))
        assertTrue(upload(at = "not a url").error!!.startsWith("Invalid filehost URL"))
    }

    @Test
    fun theLoginGoesOnlyToTheIrcServersOwnSite() {
        assertTrue(FilehostUpload.sameSite("files.libera.chat", "irc.libera.chat"))
        assertTrue(FilehostUpload.sameSite("libera.chat", "irc.libera.chat"))
        assertTrue(FilehostUpload.sameSite("UPLOAD.Example.org.", "example.org"))
        assertFalse(FilehostUpload.sameSite("evil.co.uk", "irc.co.uk"))
        assertFalse(FilehostUpload.sameSite("evil.example", "irc.libera.chat"))
        assertFalse(FilehostUpload.sameSite("notlibera.chat", "libera.chat"))
        assertFalse(FilehostUpload.sameSite("127.0.0.2", "127.0.0.1"))
        assertFalse(FilehostUpload.sameSite("", "irc.libera.chat"))
    }
}
