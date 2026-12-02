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

import fail.terrible.dev.heydrun.script.headersForRedirect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Where a script's web requests may go: the web, not the phone itself or the local network,
 * however the address is written; and a script's headers, such as its API token, only to the
 * site it sent them to.
 */
class VmScriptHttpPolicyTest : VmTest() {
    @Test
    fun theWebIsAllowed() {
        val h = app()
        for (u in listOf("https://93.184.215.14/x", "http://8.8.8.8/", "https://[2001:4860:4860::8888]/"))
            assertTrue(u, h.vm.scriptNetworkAllowedResolved(u))
    }

    @Test
    fun thePhoneAndTheLocalNetworkArent() {
        val h = app()
        val local = listOf(
            "http://127.0.0.1:8080/", "http://localhost/", "http://printer.local/", "http://a.localhost/",
            "http://10.0.0.1/", "http://192.168.1.1/", "http://172.16.0.1/", "http://172.31.255.255/",
            "http://169.254.169.254/latest/meta-data/", "http://100.64.0.1/", "http://0.0.0.0/",
            "http://[::1]/", "http://[fd00::1]/", "http://[fe80::1]/", "http://[::]/",
            "http://user@127.0.0.1/",
        )
        for (u in local) {
            assertFalse(u, h.vm.scriptNetworkAllowed(u))
            assertFalse(u, h.vm.scriptNetworkAllowedResolved(u))
        }
    }

    @Test
    fun theLocalNetworkWrittenOtherwiseIsCaughtOnceResolved() {
        val h = app()
        // The text alone doesn't show these are the phone, but the address they come to does,
        // and every request is checked that way.
        for (u in listOf("http://2130706433/", "http://[::ffff:127.0.0.1]/", "http://[::ffff:c0a8:101]/"))
            assertFalse(u, h.vm.scriptNetworkAllowedResolved(u))
    }

    @Test
    fun onlyWebAddressesAre() {
        val h = app()
        for (u in listOf("file:///sdcard/x", "content://media/1", "ftp://8.8.8.8/", "javascript:alert(1)", "not a url", "http:///nohost"))
            assertFalse(u, h.vm.scriptNetworkAllowedResolved(u))
    }

    @Test
    fun aScriptsHeadersGoOnlyToTheSiteItSentThemTo() {
        val auth = mapOf("Authorization" to "Bearer t0ken", "X-Api-Key" to "k")
        assertEquals(auth, headersForRedirect("https://api.example/v1", "https://api.example/v2?x=1", auth))
        assertEquals(auth, headersForRedirect("https://API.example/v1", "https://api.example:443/v2", auth))
        // Another host, another port, or the same host in the clear: none of them.
        assertEquals(emptyMap<String, String>(), headersForRedirect("https://api.example/", "https://cdn.example/", auth))
        assertEquals(emptyMap<String, String>(), headersForRedirect("https://api.example/", "https://api.example:8443/", auth))
        assertEquals(emptyMap<String, String>(), headersForRedirect("https://api.example/", "http://api.example/", auth))
        assertEquals(emptyMap<String, String>(), headersForRedirect("https://api.example/", "not a url", auth))
    }
}
