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
import java.util.Collections
import kotlin.concurrent.thread

/** An empty picture's answer. */
internal const val OK_EMPTY = "HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n"

/** A redirect's answer, to [to]. */
internal fun redirectTo(to: String) = "HTTP/1.1 302 Found\r\nLocation: $to\r\nContent-Length: 0\r\n\r\n"

/**
 * A web server on this phone until [block] is done. It answers each request with [reply] for its
 * path, and lists the paths asked for in `reached`.
 */
internal fun localWebServer(
    reply: (path: String, port: Int) -> String = { _, _ -> OK_EMPTY },
    block: (port: Int, reached: List<String>) -> Unit,
) {
    val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val reached = Collections.synchronizedList(mutableListOf<String>())
    thread(isDaemon = true) {
        runCatching {
            while (true) server.accept().use { s ->
                val path = s.getInputStream().bufferedReader().readLine().orEmpty().split(' ').getOrElse(1) { "" }
                reached += path
                s.getOutputStream().write(reply(path, server.localPort).toByteArray())
            }
        }
    }
    try {
        block(server.localPort, reached)
    } finally {
        server.close()
    }
}
