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

import androidx.test.core.app.ApplicationProvider
import okhttp3.OkHttp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Which upload hosts get the connection's login: the public suffix list is read from the app, as on a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FilehostSiteTest {
    @Before
    fun setUp() = OkHttp.initialize(ApplicationProvider.getApplicationContext())

    @Test
    fun theLoginGoesOnlyToTheIrcServersOwnSite() {
        assertTrue(FilehostUpload.sameSite("files.libera.chat", "irc.libera.chat"))
        assertTrue(FilehostUpload.sameSite("libera.chat", "irc.libera.chat"))
        assertTrue(FilehostUpload.sameSite("UPLOAD.Example.org.", "example.org"))
        assertFalse(FilehostUpload.sameSite("evil.co.uk", "irc.co.uk"))
        // Dynamic DNS names under one suffix are different people's.
        assertFalse(FilehostUpload.sameSite("evil.duckdns.org", "me.duckdns.org"))
        assertFalse(FilehostUpload.sameSite("evil.duckdns.org", "duckdns.org"))
        assertTrue(FilehostUpload.sameSite("files.me.duckdns.org", "me.duckdns.org"))
        assertFalse(FilehostUpload.sameSite("evil.example", "irc.libera.chat"))
        assertFalse(FilehostUpload.sameSite("notlibera.chat", "libera.chat"))
        assertFalse(FilehostUpload.sameSite("127.0.0.2", "127.0.0.1"))
        assertFalse(FilehostUpload.sameSite("", "irc.libera.chat"))
    }
}
