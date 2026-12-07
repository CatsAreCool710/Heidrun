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

import fail.terrible.dev.heidrun.connection.ProxyType
import fail.terrible.dev.heidrun.data.NetworkProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A network's icon is fetched only with Show network icons on, over https and without a proxy. */
class NetworkIconTest {
    private fun state(icons: Boolean?, url: String = "https://example.org/icon.png?size={size}", proxy: ProxyType = ProxyType.NONE): UiState {
        val net = NetworkProfile(id = "net", name = "Net", host = "h", port = 6697, useTls = true, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "me", realname = "me",
            saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList(), proxyType = proxy)
        val settings = if (icons == null) UiSettings() else UiSettings(networkIconsEnabled = icons)
        return UiState(networks = listOf(net), connections = mapOf("net" to NetConnState(networkIconUrl = url)), settings = settings)
    }

    @Test
    fun offByDefault() = assertNull(state(icons = null).networkIconFor("net"))

    @Test
    fun onItsFetchedAtASize() =
        assertEquals("https://example.org/icon.png?size=64", state(icons = true).networkIconFor("net"))

    @Test
    fun neverWithoutHttpsOrThroughAProxy() {
        assertNull(state(icons = true, url = "http://example.org/icon.png").networkIconFor("net"))
        assertNull(state(icons = true, proxy = ProxyType.SOCKS5).networkIconFor("net"))
    }
}
