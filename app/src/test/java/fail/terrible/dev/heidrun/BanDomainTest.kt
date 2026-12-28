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
import fail.terrible.dev.heidrun.IrcClient.BanMaskType
import okhttp3.OkHttp
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a ban by domain covers: the public suffix list is read from the app, as on a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BanDomainTest {
    @Before
    fun setUp() = OkHttp.initialize(ApplicationProvider.getApplicationContext())

    private fun covers(vararg cases: Pair<String, String>) {
        for ((host, mask) in cases) assertEquals(host, mask, banDomainHost(host, emptyList()))
    }

    @Test
    fun itKeepsTheDomainNotEveryoneUnderItsEnding() = covers(
        "a.b.isp.example" to "*.b.isp.example",
        "user.isp.co.uk" to "*.isp.co.uk",
        "dsl-1.pool.provider.com.au" to "*.pool.provider.com.au",
        "host.example.net.br" to "*.example.net.br",
        "isp.co.uk" to "isp.co.uk",
        "isp.example" to "isp.example",
        // Endings no short list has: anyone can register a name under these.
        "bob.me.uk" to "bob.me.uk",
        "home.bob.me.uk" to "*.bob.me.uk",
        "bob.id.au" to "bob.id.au",
        // Each name here is someone else's.
        "bob.duckdns.org" to "bob.duckdns.org",
        "home.bob.duckdns.org" to "*.bob.duckdns.org",
    )

    @Test
    fun aHiddenHostNamingTheAccountIsBannedAsItIs() {
        covers(
            "user/bob" to "user/bob",
            "gateway/web/irccloud.com/x-abcd" to "gateway/web/irccloud.com/x-abcd",
            "bob.users.undernet.org" to "bob.users.undernet.org",
            "bob.users.quakenet.org" to "bob.users.quakenet.org",
            "bob.Users.Nefarious" to "bob.Users.Nefarious",
        )
        // The network's own names, whatever their shape: everyone hidden there shares the rest.
        assertEquals("x7f3k.cloak.irc.example.org", banDomainHost("x7f3k.cloak.irc.example.org", listOf("bnc.home.example", "hub.example.org")))
        assertEquals("*.pool.isp.net", banDomainHost("a.pool.isp.net", listOf("irc.example.org", "192.0.2.1")))
    }

    @Test
    fun anAddressCoversItsNeighboursAndIpv6OneCustomersBlock() = covers(
        "192.0.2.7" to "192.0.2.*",
        "2001:db8:1:2:a:b:c:d" to "2001:db8:1:2:*",
        "2001:db8:1:2::5" to "2001:db8:1:2:*",
        "2001:db8::7" to "2001:db8::*",
        "2001::5:a:b:c:d" to "2001::5:*",
        "::ffff:192.0.2.7" to "::ffff:192.0.2.*",
        // Hidden addresses: UnrealIRCd's and InspIRCd's, whose later parts are wider blocks.
        "A1B2C3D4.E5F6A7B8.C9D0E1F2.IP" to "*.E5F6A7B8.C9D0E1F2.IP",
        "A1B2C3D4:E5F6A7B8:C9D0E1F2:IP" to "*:C9D0E1F2:IP",
        "net:a1b2:c3d4:e5f6:ip" to "*:e5f6:ip",
    )

    @Test
    fun onUndernetADomainBanOfAHiddenHostBansOnlyThem() {
        val h = IrcTestHarness("echo-message", echoes = false, simulate = false)
        try {
            h.server.send(":us.undernet.org 004 me us.undernet.org u2.10.12.19 dioswkgx biklmnopstvrDcCNuMT bklov")
            h.server.send(":bob!b@bob.hidden.undernet.org JOIN #c")
            h.server.send(":al!a@dsl-1.pool.provider.com.au JOIN #c")
            h.sync("joined")
            for ((nick, mask) in listOf("bob" to "*!*@bob.hidden.undernet.org", "al" to "*!*@*.pool.provider.com.au")) {
                h.run { h.client.applyBanOrQueue("#c", nick, BanMaskType.DOMAIN, quiet = false, alsoKick = false, kickReason = "") }
                assertEquals("MODE #c +b $mask", h.server.expect { it.startsWith("MODE ") })
            }
        } finally {
            h.close()
        }
    }
}
