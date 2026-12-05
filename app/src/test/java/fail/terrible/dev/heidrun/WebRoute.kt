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

import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler

/**
 * Sends requests for a public address to a server on this machine, so a request that must not
 * reach the phone or the local network can still be tested: the app checks the public address
 * as it would on the web, and the test's server answers. Addresses not routed go where they say.
 *
 * Java lets this be set once per test process, so it's kept in system properties, which every
 * test class sees whichever class loader Robolectric gave it.
 */
object WebRoute {
    private const val INSTALLED = "heidrun.test.webroute"
    private fun key(host: String) = "heidrun.test.webroute.$host"

    /** Requests for [host], http or https, go to http://127.0.0.1:[port] with the same path. */
    fun route(host: String, port: Int) {
        install()
        System.setProperty(key(host), port.toString())
    }

    fun unroute(host: String) {
        System.clearProperty(key(host))
    }

    @Synchronized
    private fun install() {
        if (System.getProperty(INSTALLED) != null) return
        val field = URL::class.java.getDeclaredField("handler").apply { isAccessible = true }
        val http = field.get(URL("http://example.invalid/")) as URLStreamHandler
        val https = field.get(URL("https://example.invalid/")) as URLStreamHandler
        URL.setURLStreamHandlerFactory { protocol ->
            when (protocol) {
                "http" -> Routing(http, http, 80)
                "https" -> Routing(https, http, 443)
                else -> null
            }
        }
        System.setProperty(INSTALLED, "1")
    }

    private class Routing(
        private val own: URLStreamHandler,
        private val http: URLStreamHandler,
        private val port: Int,
    ) : URLStreamHandler() {
        override fun openConnection(u: URL): URLConnection {
            val to = System.getProperty(key(u.host.trim('[', ']')))?.toIntOrNull()
            val target = if (to != null) URL(null, "http://127.0.0.1:$to${u.file}", http) else URL(null, u.toString(), own)
            return target.openConnection()
        }

        override fun getDefaultPort() = port
    }
}
