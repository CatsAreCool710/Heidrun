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

import fail.terrible.dev.heidrun.IrcClient.BanMaskType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * /ban, /kickban and /mute: the mask each kind makes, made at once when the person is known and
 * after asking the server who they are when not.
 */
class IrcClientBansTest {
    private val harnesses = mutableListOf<IrcTestHarness>()

    /** Connected to a server that answers nothing by itself; [isupport] adds to what it supports. */
    private fun harness(isupport: String? = null) =
        IrcTestHarness("echo-message", echoes = false, simulate = false).also { h ->
            harnesses += h
            isupport?.let { h.server.send(":srv 005 me $it :are supported"); h.sync("isupport") }
        }

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    private fun IrcTestHarness.ban(
        nick: String,
        type: BanMaskType = BanMaskType.HOST,
        quiet: Boolean = false,
        kick: Boolean = false,
        reason: String = "",
    ) = run { client.applyBanOrQueue("#c", nick, type, quiet, kick, reason) }

    /** WHOISes answered, so each one's sync waits for its own marker. */
    private var whoises = 0

    /** Answers the WHOIS for [nick] as the server would: who they are, their account, the end. */
    private fun IrcTestHarness.whois(nick: String, user: String = "bobby", host: String = "a.b.isp.example", account: String? = null) {
        server.expect { it == "WHOIS $nick $nick" }
        server.send(":srv 311 me $nick $user $host * :Bob")
        account?.let { server.send(":srv 330 me $nick $it :is logged in as") }
        server.send(":srv 318 me $nick :End of /WHOIS list.")
        // Handled before the next ban, which would otherwise be waiting when this end arrives.
        sync("whois $nick ${++whoises}")
    }

    private fun IrcTestHarness.mode() = server.expect { it.startsWith("MODE ") }

    @Test
    fun aHostBanAsksWhoTheyAreThenBansTheirHost() {
        val h = harness()
        h.ban("bob")
        h.whois("bob")
        assertEquals("MODE #c +b *!*@a.b.isp.example", h.mode())
    }

    @Test
    fun aKickbanKicksAfterTheBanWithTheReason() {
        val h = harness()
        h.ban("bob", kick = true, reason = "go away")
        h.whois("bob")
        assertEquals("MODE #c +b *!*@a.b.isp.example", h.mode())
        assertEquals("KICK #c bob :go away", h.server.expect { it.startsWith("KICK") })
    }

    @Test
    fun eachKindMakesItsMask() {
        val h = harness()
        h.ban("bob", BanMaskType.USER); h.whois("bob")
        assertEquals("MODE #c +b *!bobby@*", h.mode())
        h.ban("bob", BanMaskType.NICK)
        assertEquals("MODE #c +b bob!*@*", h.mode())
        h.ban("*!*@raw.example", BanMaskType.HOST)
        assertEquals("MODE #c +b *!*@raw.example", h.mode())
    }

    @Test
    fun aDomainBanKeepsTheDomainNotTheWholeCountry() {
        val h = harness()
        for ((host, mask) in listOf(
            "a.b.isp.example" to "*!*@*.isp.example",
            "user.isp.co.uk" to "*!*@*.isp.co.uk",
            "dsl-1.pool.provider.com.au" to "*!*@*.provider.com.au",
            "host.example.net.br" to "*!*@*.example.net.br",
            "isp.co.uk" to "*!*@isp.co.uk",
            "isp.example" to "*!*@isp.example",
            "192.0.2.7" to "*!*@192.0.2.7",
            "2001:db8::7" to "*!*@2001:db8::7",
            "user/bob" to "*!*@user/bob",
        )) {
            h.ban("bob", BanMaskType.DOMAIN)
            h.whois("bob", host = host)
            assertEquals(host, "MODE #c +b $mask", h.mode())
        }
    }

    @Test
    fun anAccountBanUsesTheServersExtban() {
        val h = harness("EXTBAN=~,a ACCOUNTEXTBAN=account")
        h.ban("bob", BanMaskType.ACCOUNT)
        h.whois("bob", account = "Bob")
        assertEquals("MODE #c +b ~account:Bob", h.mode())
    }

    @Test
    fun anAccountBanWithoutAnAccountFallsBackToTheNickAndSaysWhy() {
        val h = harness()
        h.ban("bob", BanMaskType.ACCOUNT)
        h.whois("bob")
        assertEquals("MODE #c +b bob!*@*", h.mode())
        h.await<IrcEvent.Error> { true }
    }

    @Test
    fun aMuteIsAQuietWhereTheServerHasOneAndABanWhereNot() {
        val withQuiet = harness("CHANMODES=bIeq,k,l,imnpst")
        withQuiet.ban("bob", quiet = true); withQuiet.whois("bob")
        assertEquals("MODE #c +q *!*@a.b.isp.example", withQuiet.mode())
        val without = harness("CHANMODES=bIe,k,l,imnpst")
        without.ban("bob", quiet = true); without.whois("bob")
        assertEquals("MODE #c +b *!*@a.b.isp.example", without.mode())
    }

    @Test
    fun severalWaitingForOnePersonAreAllApplied() {
        val h = harness("EXTBAN=$,a")
        h.ban("bob", BanMaskType.HOST)
        h.ban("Bob", BanMaskType.ACCOUNT)
        h.server.expect { it == "WHOIS bob bob" }
        h.whois("Bob", account = "bobacct")
        val modes = listOf(h.mode(), h.mode()).sorted()
        assertEquals(listOf("MODE #c +b \$a:bobacct", "MODE #c +b *!*@a.b.isp.example"), modes)
    }

    @Test
    fun someoneElsesAnswerBansNobody() {
        val h = harness()
        h.ban("bob")
        h.server.expect { it == "WHOIS bob bob" }
        h.server.send(":srv 311 me carol c carol.example * :Carol")
        h.server.send(":srv 318 me carol :End of /WHOIS list.")
        h.sync("after carol")
        assertTrue(h.server.pending().none { it.startsWith("MODE") })
    }

    @Test
    fun noAnswerInTimeSaysTheBanWasntMade() {
        val h = harness()
        h.client.pendingBanTimeoutMs = 2_000
        h.ban("bob", kick = true)
        h.server.expect { it == "WHOIS bob bob" }
        h.await<IrcEvent.Error> { it.message == "s${R.string.core_ban_timed_out}" }

        // An answer after that bans and kicks nobody.
        h.server.send(":srv 311 me bob bobby a.b.isp.example * :Bob")
        h.server.send(":srv 318 me bob :End of /WHOIS list.")
        h.sync("late answer")
        assertTrue(h.server.pending().none { it.startsWith("MODE") || it.startsWith("KICK") })
    }

    @Test
    fun someoneAlreadySeenIsBannedWithoutAsking() {
        val h = harness()
        h.server.send(":bob!bobby@seen.example JOIN #c")
        h.sync("joined")
        h.ban("bob")
        assertEquals("MODE #c +b *!*@seen.example", h.mode())
        assertTrue(h.server.pending().none { it.startsWith("WHOIS") })
    }
}
