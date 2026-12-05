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

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import fail.terrible.dev.heidrun.script.HeidrunScriptHost
import fail.terrible.dev.heidrun.script.ScriptHttpRequest
import fail.terrible.dev.heidrun.script.ScriptHttpResponse
import fail.terrible.dev.heidrun.script.ScriptMediaRef
import fail.terrible.dev.heidrun.script.ScriptUploadRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/**
 * A script's web requests and uploads as they go out: redirects followed only where a script may
 * go, headers kept to the site they were for, bodies sent as what they are, and an upload only of
 * a file the script was given.
 */
class VmScriptWebTest : VmTest() {
    /** What a server got: method, path, headers (lower case) and body. */
    data class Got(val server: String, val method: String, val path: String, val headers: Map<String, String>, val body: ByteArray)

    private val got = CopyOnWriteArrayList<Got>()
    private val servers = mutableListOf<HttpServer>()
    private val routed = mutableListOf<String>()

    /** A server answering at [host], a public address, with what [answer] says. */
    private fun site(host: String, answer: (HttpExchange, Got) -> Unit): Int {
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        s.createContext("/") { ex ->
            val g = Got(
                host, ex.requestMethod, ex.requestURI.toString(),
                ex.requestHeaders.entries.associate { it.key.lowercase() to it.value.joinToString(",") },
                ex.requestBody.readBytes(),
            )
            got += g
            answer(ex, g)
            ex.close()
        }
        s.start()
        servers += s
        WebRoute.route(host, s.address.port)
        routed += host
        return s.address.port
    }

    @After
    fun stopSites() {
        servers.forEach { it.stop(0) }
        routed.forEach { WebRoute.unroute(it) }
    }

    private fun HttpExchange.reply(status: Int, body: String = "", vararg headers: Pair<String, String>) {
        headers.forEach { (k, v) -> responseHeaders.add(k, v) }
        val bytes = body.toByteArray()
        sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) responseBody.use { it.write(bytes) }
    }

    private val a = "93.184.215.14"
    private val b = "8.8.4.4"

    private fun VmHarness.fetch(req: ScriptHttpRequest): ScriptHttpResponse {
        val host = HeidrunScriptHost(vm)
        val f = CompletableFuture<ScriptHttpResponse>()
        host.httpRequest(req) { f.complete(it) }
        return f.get(20, TimeUnit.SECONDS).also { host.shutdown() }
    }

    private fun VmHarness.get(url: String, headers: Map<String, String> = emptyMap()) =
        fetch(ScriptHttpRequest(url, "GET", headers = headers))

    @Test
    fun anAnswerComesBackWithItsStatusAndWhereItPoints() {
        val h = app()
        site(a) { ex, _ -> ex.reply(201, "made", "Location" to "/thing/1") }
        val r = h.get("https://$a/make")
        assertTrue(r.ok)
        assertEquals(201, r.status)
        assertEquals("made", r.body)
        assertEquals("/thing/1", r.location)
    }

    @Test
    fun anErrorStillBringsItsBody() {
        val h = app()
        site(a) { ex, _ -> ex.reply(404, "no such thing") }
        val r = h.get("https://$a/x")
        assertFalse(r.ok)
        assertEquals(404, r.status)
        assertEquals("no such thing", r.body)
    }

    @Test
    fun aRedirectIsFollowedWithTheTokenOnlyOnItsOwnSite() {
        val h = app()
        site(a) { ex, g ->
            when (g.path) {
                "/one" -> ex.reply(302, "", "Location" to "/two")
                "/two" -> ex.reply(302, "", "Location" to "https://$b/three")
                else -> ex.reply(500)
            }
        }
        site(b) { ex, _ -> ex.reply(200, "there") }
        val r = h.get("https://$a/one", mapOf("Authorization" to "Bearer t0ken"))
        assertEquals("there", r.body)
        assertEquals(listOf("/one", "/two", "/three"), got.map { it.path })
        assertEquals("Bearer t0ken", got[1].headers["authorization"])
        assertNull(got[2].headers["authorization"])
    }

    @Test
    fun aRedirectToThePhoneOrTheLocalNetworkIsRefused() {
        val h = app()
        val local = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { ex -> got += Got("local", ex.requestMethod, ex.requestURI.toString(), emptyMap(), ByteArray(0)); ex.sendResponseHeaders(200, -1); ex.close() }
            start()
        }
        servers += local
        site(a) { ex, _ -> ex.reply(302, "", "Location" to "http://127.0.0.1:${local.address.port}/admin") }
        val r = h.get("https://$a/go")
        assertFalse(r.ok)
        assertEquals("blocked by policy", r.error)
        assertTrue(got.none { it.server == "local" })
    }

    @Test
    fun redirectsStopAfterFive() {
        val h = app()
        site(a) { ex, g -> ex.reply(302, "", "Location" to g.path + "x") }
        val r = h.get("https://$a/r")
        assertEquals("too many redirects", r.error)
        assertEquals(6, got.size)
    }

    @Test
    fun aPostBecomesAGetOnlyWhereTheStatusSaysSo() {
        val h = app()
        site(a) { ex, g ->
            when (g.path) {
                "/see" -> ex.reply(303, "", "Location" to "/done")
                "/keep" -> ex.reply(307, "", "Location" to "/done")
                else -> ex.reply(200, "ok")
            }
        }
        h.fetch(ScriptHttpRequest("https://$a/see", "POST", body = "q=1"))
        assertEquals(listOf("POST /see", "GET /done"), got.map { "${it.method} ${it.path}" })
        assertEquals("", String(got[1].body))
        got.clear()
        h.fetch(ScriptHttpRequest("https://$a/keep", "POST", body = "q=1"))
        assertEquals(listOf("POST /keep", "POST /done"), got.map { "${it.method} ${it.path}" })
        assertEquals("q=1", String(got[1].body))
    }

    @Test
    fun aPostIsSentAsWhatItsBodyIs() {
        val h = app()
        site(a) { ex, _ -> ex.reply(200, "ok") }
        for ((body, type) in listOf(
            """{"q":1}""" to "application/json; charset=utf-8",
            "[1,2]" to "application/json; charset=utf-8",
            "q=hello&target=fr" to "application/x-www-form-urlencoded; charset=utf-8",
            "just some words" to "text/plain; charset=utf-8",
        )) {
            got.clear()
            h.fetch(ScriptHttpRequest("https://$a/p", "POST", body = body))
            assertEquals(body, type, got.single().headers["content-type"])
            assertEquals(body, String(got.single().body))
        }
        got.clear()
        h.fetch(ScriptHttpRequest("https://$a/p", "POST", body = "q=1", contentType = "text/csv"))
        assertEquals("text/csv", got.single().headers["content-type"])
    }

    @Test
    fun aLongAnswerIsCutAtAMillionCharacters() {
        val h = app()
        site(a) { ex, _ -> ex.reply(200, "x".repeat(1024 * 1024 + 5000)) }
        assertEquals(1024 * 1024, h.get("https://$a/big").body.length)
    }

    @Test
    fun nothingGoesOutWhileANetworkUsesAProxy() {
        val h = app()
        site(a) { ex, _ -> ex.reply(200, "ok") }
        assertTrue(h.get("https://$a/").ok)
        got.clear()
        h.suspending {
            h.repo.updateNetworkProfile(h.netId) { it.copy(proxyType = fail.terrible.dev.heidrun.connection.ProxyType.SOCKS5, proxyHost = "198.51.100.1", proxyPort = 1080) }
        }
        h.waitFor { h.vm.state.value.networks.any { it.proxyType != fail.terrible.dev.heidrun.connection.ProxyType.NONE } }
        assertEquals("blocked by policy", h.get("https://$a/").error)
        assertTrue(got.isEmpty())
    }

    // ── Uploads ──

    /** A file picked for [owner], as the user would pick one when the script asks. */
    private fun VmHarness.picked(owner: String, bytes: ByteArray): ScriptMediaRef {
        val file = java.io.File(ctx.cacheDir, "pick-${System.nanoTime()}.png").apply { writeBytes(bytes) }
        val ref = CompletableFuture<ScriptMediaRef?>()
        vm.scriptMediaPick(netId, "#c", "image/*", owner, userInitiated = true) { ref.complete(it) }
        waitFor { vm.scriptFilePick.value != null }
        vm.scriptFilePickResult(android.net.Uri.fromFile(file))
        waitFor { ref.isDone }
        return ref.get()!!
    }

    private fun VmHarness.upload(req: ScriptUploadRequest): ScriptHttpResponse {
        val host = HeidrunScriptHost(vm)
        val f = CompletableFuture<ScriptHttpResponse>()
        host.mediaUpload(req) { f.complete(it) }
        return f.get(20, TimeUnit.SECONDS).also { host.shutdown() }
    }

    @Test
    fun anUploadSendsTheFileWithItsFieldsAndAKnownLength() {
        val h = app()
        site(a) { ex, _ -> ex.reply(201, "", "Location" to "https://$a/f/1.png") }
        val bytes = ByteArray(3000) { (it % 251).toByte() }
        val ref = h.picked("img.hex", bytes)
        val r = h.upload(ScriptUploadRequest("https://$a/up", ref.token, field = "fi\"le", formFields = mapOf("expires" to "1h"), owner = "img.hex", headers = mapOf("X-Key" to "k")))
        assertTrue(r.error, r.ok)
        assertEquals("https://$a/f/1.png", r.location)
        val g = got.single()
        assertEquals("k", g.headers["x-key"])
        assertEquals(g.body.size.toString(), g.headers["content-length"])
        assertNull(g.headers["transfer-encoding"])
        val boundary = g.headers["content-type"]!!.substringAfter("multipart/form-data; boundary=")
        val text = String(g.body, Charsets.ISO_8859_1)
        assertTrue(text, text.startsWith("--$boundary\r\nContent-Disposition: form-data; name=\"expires\"\r\n\r\n1h\r\n"))
        // A quote from the script can't end the field's name early.
        assertTrue(text, "name=\"file\"; filename=" in text)
        val start = text.indexOf("\r\n\r\n", text.indexOf("filename=")) + 4
        assertEquals(String(bytes, Charsets.ISO_8859_1), text.substring(start, start + bytes.size))
        assertTrue(text.endsWith("\r\n--$boundary--\r\n"))
    }

    @Test
    fun aRawUploadIsJustTheFile() {
        val h = app()
        site(a) { ex, _ -> ex.reply(200, "stored") }
        val bytes = "picture".toByteArray()
        val ref = h.picked("img.hex", bytes)
        val r = h.upload(ScriptUploadRequest("https://$a/put", ref.token, field = null, owner = "img.hex"))
        assertEquals("stored", r.body)
        assertEquals("picture", String(got.single().body))
    }

    @Test
    fun onlyTheScriptGivenTheFileCanSendIt() {
        val h = app()
        site(a) { ex, _ -> ex.reply(200) }
        val ref = h.picked("img.hex", "secret".toByteArray())
        assertEquals("unknown file token", h.upload(ScriptUploadRequest("https://$a/up", ref.token, owner = "other.hex")).error)
        assertEquals("unknown file token", h.upload(ScriptUploadRequest("https://$a/up", "made-up", owner = "img.hex")).error)
        assertTrue(got.isEmpty())
    }

    @Test
    fun anUploadGoesNowhereLocalAndFollowsNoRedirect() {
        val h = app()
        val ref = h.picked("img.hex", "data".toByteArray())
        assertEquals("blocked by policy", h.upload(ScriptUploadRequest("http://192.168.1.5/up", ref.token, owner = "img.hex")).error)
        site(a) { ex, _ -> ex.reply(307, "", "Location" to "https://$b/up") }
        site(b) { ex, _ -> ex.reply(200) }
        val r = h.upload(ScriptUploadRequest("https://$a/up", ref.token, owner = "img.hex"))
        assertFalse(r.ok)
        assertEquals(307, r.status)
        assertEquals(listOf(a), got.map { it.server })
    }
}
