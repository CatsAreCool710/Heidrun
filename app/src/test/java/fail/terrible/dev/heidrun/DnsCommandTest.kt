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
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** /dns, which looks a name or address up on the phone itself. */
class DnsCommandTest {
    private fun client(proxy: ProxyConfig = ProxyConfig()) = IrcClient(IrcConfig(
        host = "irc.example.org", port = 6697, useTls = true, allowInvalidCerts = false,
        nick = "me", altNick = null, username = "u", realname = "r", proxy = proxy,
    )).apply {
        strings = { id, args -> "s$id" + args.joinToString("") { "|$it" } }
    }

    /** What [c] said, in order. */
    private fun said(c: IrcClient): List<String> =
        generateSequence { c.commandEvents.tryReceive().getOrNull() }
            .filterIsInstance<IrcEvent.ServerText>().map { it.text }.toList()

    @Test
    fun anAddressIsLookedUp() {
        val c = client()
        runBlocking { c.runSlashCommand("dns 127.0.0.1", "*server*") }
        val lines = said(c)
        assertEquals(
            listOf("s${R.string.core_looking_up}|127.0.0.1", "s${R.string.core_resolved_to}", "    IPv4: 127.0.0.1"),
            lines.take(3),
        )
    }

    @Test
    fun notWhileAProxyIsUsed() {
        // The phone's own resolver would see the name, outside the proxy.
        val c = client(ProxyConfig.tor())
        runBlocking { c.runSlashCommand("dns irc.example.org", "*server*") }
        assertEquals(listOf("s${R.string.core_dns_proxy_disabled}"), said(c))
    }
}
