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

/**
 * An avatar's or a network icon's address is someone else's choice, so it's fetched only from a
 * public address: one on your own phone or home network is never reached.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RemoteBitmapsTest {
    @Test
    fun aLocalAddressIsNeverReached() = localWebServer { port, reached ->
        // No server of yours here: a view model left by another test may have named its own.
        val before = RemoteBitmaps.ownHosts
        RemoteBitmaps.ownHosts = { emptySet() }
        try {
            for (host in listOf("127.0.0.1", "localhost")) {
                assertNull(runBlocking { RemoteBitmaps.fetch("http://$host:$port/me.png") })
            }
            assertEquals(0, reached.size)
        } finally {
            RemoteBitmaps.ownHosts = before
        }
    }

    @Test
    fun onlyAnUploadPlaceOnYourOwnServerIsYours() {
        // FILEHOST is the server's to say: one elsewhere, as on your home network, isn't yours.
        val net = { id: String -> fail.terrible.dev.heidrun.data.NetworkProfile(id = id, name = id, host = "Bnc.Example",
            port = 6697, useTls = true, allowInvalidCerts = false, nick = "me", altNick = null, username = "u", realname = "r",
            saslEnabled = false, saslMechanism = fail.terrible.dev.heidrun.SaslMechanism.PLAIN,
            caps = fail.terrible.dev.heidrun.CapPrefs(), autoJoin = emptyList()) }
        val state = UiState(
            networks = listOf(net("a"), net("b")),
            connections = mapOf(
                "a" to NetConnState(filehostUrl = "https://bnc.example/uploads"),
                "b" to NetConnState(filehostUrl = "http://192.168.1.5/upload"),
            ),
        )
        assertEquals(setOf("bnc.example"), state.ownServerHosts())
    }

    @Test
    fun yourOwnServerIsReachedAtHomeToo() = localWebServer { port, reached ->
        // A bouncer on your home network keeps the avatars uploaded to it; another address there
        // is still refused.
        RemoteBitmaps.ownHosts = { setOf("127.0.0.1") }
        try {
            runBlocking { RemoteBitmaps.fetch("http://127.0.0.1:$port/avatar.png") }
            assertEquals(1, reached.size)
            runBlocking { RemoteBitmaps.fetch("http://localhost:$port/other.png") }
            assertEquals(1, reached.size)
        } finally {
            RemoteBitmaps.ownHosts = { emptySet() }
        }
    }

    @Test
    fun aRedirectIsntFollowed() = localWebServer({ path, port ->
        if (path == "/avatar.png") redirectTo("http://localhost:$port/router.png") else OK_EMPTY
    }) { port, reached ->
        // Your own server is trusted, not where it sends you, so even its redirect isn't followed.
        RemoteBitmaps.ownHosts = { setOf("127.0.0.1") }
        try {
            assertNull(runBlocking { RemoteBitmaps.fetch("http://127.0.0.1:$port/avatar.png") })
            assertEquals(listOf("/avatar.png"), reached.toList())
        } finally {
            RemoteBitmaps.ownHosts = { emptySet() }
        }
    }
}
