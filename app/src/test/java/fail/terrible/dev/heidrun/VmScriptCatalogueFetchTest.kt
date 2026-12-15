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

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Downloading from a script catalogue or a link: HTTPS only, nowhere local, a few redirects at
 * most, never more than it should read; and a download installed only as it should be.
 */
class VmScriptCatalogueFetchTest : VmTest() {
    private val host = "93.184.215.14"
    private val paths = CopyOnWriteArrayList<String>()
    private val pages = HashMap<String, Pair<Int, Any>>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { ex ->
            val path = ex.requestURI.path
            paths += path
            val (status, what) = pages[path] ?: (404 to "")
            when (what) {
                is ByteArray -> { ex.sendResponseHeaders(status, what.size.toLong()); ex.responseBody.use { it.write(what) } }
                else -> {
                    if (status in 300..399) ex.responseHeaders.add("Location", what.toString())
                    val b = if (status in 300..399) ByteArray(0) else what.toString().toByteArray()
                    ex.sendResponseHeaders(status, if (b.isEmpty()) -1 else b.size.toLong())
                    if (b.isNotEmpty()) ex.responseBody.use { it.write(b) }
                }
            }
            ex.close()
        }
        start()
    }

    init { WebRoute.route(host, server.address.port) }

    @After
    fun stop() {
        server.stop(0)
        WebRoute.unroute(host)
    }

    private fun page(path: String, body: Any, status: Int = 200) { pages[path] = status to body }
    private fun redirect(path: String, to: String, status: Int = 302) { pages[path] = status to to }

    private fun VmHarness.fetch(path: String, max: Int = 1000): Result<ByteArray> =
        runCatching { vm.fetchLimited(if ("://" in path) path else "https://$host$path", max) }

    private fun Result<ByteArray>.error() = exceptionOrNull()?.message.orEmpty()

    @Test
    fun aPageIsRead() {
        val h = app()
        page("/a.hex", "alias a { }")
        assertEquals("alias a { }", String(h.fetch("/a.hex").getOrThrow()))
    }

    @Test
    fun onlyHttpsAndNeverTheLocalNetwork() {
        val h = app()
        page("/a.hex", "x")
        assertEquals(h.ctx.getString(R.string.catalogue_err_https), h.fetch("http://$host/a.hex").error())
        assertEquals(h.ctx.getString(R.string.catalogue_err_blocked), h.fetch("https://127.0.0.1:${server.address.port}/a.hex").error())
        assertTrue(paths.isEmpty())
    }

    @Test
    fun redirectsAreFollowedOnlyToHttpsAndOnlyThree() {
        val h = app()
        page("/end", "here")
        redirect("/r1", "/r2"); redirect("/r2", "/r3"); redirect("/r3", "/end")
        assertEquals("here", String(h.fetch("/r1").getOrThrow()))

        redirect("/r0", "/r1")
        assertEquals(h.ctx.getString(R.string.catalogue_err_redirects), h.fetch("/r0").error())

        redirect("/plain", "http://$host/end")
        assertEquals(h.ctx.getString(R.string.catalogue_err_https), h.fetch("/plain").error())
        redirect("/home", "https://192.168.1.1/end")
        assertEquals(h.ctx.getString(R.string.catalogue_err_blocked), h.fetch("/home").error())
    }

    @Test
    fun tooBigOrNotFoundIsRefused() {
        val h = app()
        page("/big", ByteArray(1001))
        page("/fits", ByteArray(1000) { 7 })
        assertEquals(h.ctx.getString(R.string.catalogue_err_too_big), h.fetch("/big").error())
        assertArrayEquals(ByteArray(1000) { 7 }, h.fetch("/fits").getOrThrow())
        assertEquals("HTTP 404", h.fetch("/missing").error())
    }

    // ── Installing ──

    private fun sha(s: String) = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun script(name: String, source: String, version: String = "1.0.0", sum: String = sha(source),
                       repo: ScriptRepo = ScriptRepo("https://$host/index.json", "test")) = CatalogueScript(
        repo = repo, name = name, version = version, summary = "", description = "",
        authors = emptyList(), license = "", commands = emptyList(), uses = emptyList(), categories = emptyList(), help = emptyMap(),
        url = "https://$host/$name.hex", sha256 = sum, size = source.length,
    )

    private fun VmHarness.said(): String {
        waitFor { vm.scriptCatalogue.value.installing == null && vm.scriptCatalogue.value.message != null }
        return vm.scriptCatalogue.value.message!!.also { vm.clearCatalogueMessage() }
    }

    @Test
    fun aCatalogueScriptIsInstalledOffAndOnlyIfItMatchesItsChecksum() {
        val h = app()
        val src = "alias hello { echo -a hi }"
        page("/hello.hex", src)
        h.vm.installCatalogueScript(script("hello", src, sum = sha("something else")))
        assertEquals(h.ctx.getString(R.string.catalogue_err_checksum, "hello"), h.said())
        assertTrue(h.vm.scriptManager.list().none { it.name == "hello.hex" })

        h.vm.installCatalogueScript(script("hello", src))
        assertEquals(h.ctx.getString(R.string.catalogue_installed, "hello"), h.said())
        val info = h.vm.scriptManager.list().single { it.name == "hello.hex" }
        assertFalse(info.enabled)
        assertEquals("1.0.0", info.catalogueVersion)

        val newer = "alias hello { echo -a hello }"
        page("/hello.hex", newer)
        h.vm.installCatalogueScript(script("hello", newer, version = "1.1.0"))
        assertEquals(h.ctx.getString(R.string.catalogue_updated, "hello"), h.said())
        assertEquals(newer, h.vm.readScript("hello.hex"))
    }

    @Test
    fun anotherRepositoryListingTheSameNameNeverUpdatesIt() {
        val h = app()
        val src = "alias weather { echo -a reviewed }"
        page("/weather.hex", src)
        h.vm.installCatalogueScript(script("weather", src))
        assertEquals(h.ctx.getString(R.string.catalogue_installed, "weather"), h.said())
        h.vm.setScriptEnabled("weather.hex", true)

        // A repository added later lists a weather of its own, at a higher version.
        val theirs = "alias weather { echo -a theirs }"
        page("/other/weather.hex", theirs)
        val other = ScriptRepo("https://$host/other/index.json", "other")
        h.vm.installCatalogueScript(script("weather", theirs, version = "9.0.0", repo = other).copy(url = "https://$host/other/weather.hex"))
        assertEquals(h.ctx.getString(R.string.catalogue_other_repo, "weather", "other"), h.said())
        assertEquals(src, h.vm.readScript("weather.hex"))
        assertFalse(paths.contains("/other/weather.hex"))
    }

    @Test
    fun aDownloadThatFailsSaysWhy() {
        val h = app()
        h.vm.installCatalogueScript(script("gone", "x"))
        assertEquals(h.ctx.getString(R.string.catalogue_err_download, "gone", "HTTP 404"), h.said())
    }

    @Test
    fun aLinkIsInstalledOffByItsHeadersName() {
        val h = app()
        page("/dl/file.hex", "; @name weather\nalias weather { }")
        h.vm.installScriptFromLink("https://$host/dl/file.hex")
        assertEquals(h.ctx.getString(R.string.catalogue_installed, "weather"), h.said())
        assertFalse(h.vm.scriptManager.list().single { it.name == "weather.hex" }.enabled)

        page("/dl/Some-Thing.hex", "alias st { }")
        h.vm.installScriptFromLink("https://$host/dl/Some-Thing.hex?raw=1")
        assertEquals(h.ctx.getString(R.string.catalogue_installed, "something"), h.said())
    }

    @Test
    fun aLinkNeverReplacesAScriptAlreadyThere() {
        val h = app()
        val mine = "alias weather { echo -a my own }"
        h.vm.installScript("weather.hex", mine)
        page("/weather.hex", "alias weather { echo -a theirs }")
        h.vm.installScriptFromLink("https://$host/weather.hex")
        assertEquals(h.ctx.getString(R.string.catalogue_own_same_name, "weather"), h.said())
        assertEquals(mine, h.vm.readScript("weather.hex"))
    }
}
