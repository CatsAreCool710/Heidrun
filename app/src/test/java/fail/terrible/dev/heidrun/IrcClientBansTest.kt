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
    fun anAccountBanUsesTheServersExtban() {
        val h = harness("EXTBAN=~,a ACCOUNTEXTBAN=account")
        h.ban("bob", BanMaskType.ACCOUNT)
        h.whois("bob", account = "Bob")
        assertEquals("MODE #c +b ~account:Bob", h.mode())
    }

    @Test
    fun onInspIrcd3AnAccountBanIsItsOwnLetterNotTheRealNamesOne() {
        // InspIRCd 3 has no ACCOUNTEXTBAN, and its a is a mask and real name.
        val h = harness("EXTBAN=,ACNOQRSTUacjmnprsuwz")
        h.ban("bob", BanMaskType.ACCOUNT)
        h.whois("bob", account = "Bob")
        assertEquals("MODE #c +b R:Bob", h.mode())
        // Plexus, with no prefix either, has a for the account.
        val plexus = harness("EXTBAN=,afmrz")
        plexus.ban("bob", BanMaskType.ACCOUNT)
        plexus.whois("bob", account = "Bob")
        assertEquals("MODE #c +b a:Bob", plexus.mode())
    }

    @Test
    fun aMaskTypedAsTheServerHasItGoesAsTyped() {
        val h = harness("EXTBAN=~,aqT")
        for (mask in listOf("~account:bob", "m:*!*@bad.example", "R:bob", "bob*", "b?b")) {
            h.ban(mask)
            assertEquals("MODE #c +b $mask", h.mode())
        }
        h.sync("after")
        assertTrue(h.server.pending().none { it.startsWith("WHOIS") })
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
    fun aMuteIsAQuietWhereTheServerHasAQuietList() {
        // Solanum, as Libera has it.
        val h = harness("CHANMODES=eIbq,k,flj,CFLMPQRSTcgimnprstuz PREFIX=(ov)@+")
        h.ban("bob", quiet = true); h.whois("bob")
        assertEquals("MODE #c +q *!*@a.b.isp.example", h.mode())
    }

    /** What a mute of bob sends on a server supporting [isupport]. */
    private fun mutedOn(isupport: String): String {
        val h = harness(isupport)
        h.ban("bob", quiet = true); h.whois("bob")
        return h.mode()
    }

    @Test
    fun whereQIsTheOwnerAMuteIsTheServersQuietExtban() {
        // UnrealIRCd 6.
        assertEquals("MODE #c +b ~q:*!*@a.b.isp.example",
            mutedOn("CHANMODES=beI,fkL,lFH,cdimnprstzCDGKMNOPQRSTVZ PREFIX=(qaohv)~&@%+ EXTBAN=~,GOTaceflmnoqrtT"))
        // InspIRCd 4, whose extbans have no prefix.
        assertEquals("MODE #c +b m:*!*@a.b.isp.example",
            mutedOn("CHANMODES=IXbeg,k,FHJLfjl,ACKMNOPQRSTUcimnprstuz PREFIX=(qaohv)~&@%+ EXTBAN=,ABCDGMNOQRSTUabcjmnprswz"))
        // Ergo.
        assertEquals("MODE #c +b m:*!*@a.b.isp.example", mutedOn("CHANMODES=Ibe,k,fl,CEMRUimnstu PREFIX=(qaohv)~&@%+ EXTBAN=,m"))
    }

    @Test
    fun hybridAndNefariousMuteByTheirOwnExtbans() {
        assertEquals("MODE #c +b \$m:*!*@a.b.isp.example", mutedOn("CHANMODES=beI,k,l,cimnprstuCLMNORST PREFIX=(ohv)@%+ EXTBAN=$,acjmnoOrsuz"))
        // Nefarious 2 calls its token EXTBANS.
        assertEquals("MODE #c +b ~q:*!*@a.b.isp.example", mutedOn("CHANMODES=b,AkU,l,imnpstrDdRcCNMT PREFIX=(ov)@+ EXTBANS=~,acjnqr"))
    }

    @Test
    fun whereTheServerCantMuteNothingIsSentAndItSaysSo() {
        // Bahamut: no quiet list and no extbans. A ban would keep them out, not quiet them.
        val h = harness("CHANMODES=beI,k,jl,ciLmMnOprRst PREFIX=(ov)@+")
        h.ban("bob", quiet = true)
        h.await<IrcEvent.Error> { it.message == "s${R.string.core_no_mute}" }
        h.sync("after")
        assertTrue(h.server.pending().none { it.startsWith("MODE") || it.startsWith("WHOIS") })
        // Nor where q is listed but is the owner, and no quiet extban is offered.
        val owner = harness("CHANMODES=beIq,k,l,imnpst PREFIX=(qov)~@+ EXTBAN=~,a")
        owner.ban("bob", quiet = true)
        owner.await<IrcEvent.Error> { it.message == "s${R.string.core_no_mute}" }
    }

    @Test
    fun anUnbanOfSomeoneUnseenAsksWhoTheyAreThenLiftsTheirHost() {
        val h = harness()
        h.run { h.client.applyBanOrQueue("#c", "bob", BanMaskType.HOST, quiet = false, alsoKick = true, kickReason = "", remove = true) }
        h.whois("bob")
        assertEquals("MODE #c -b *!*@a.b.isp.example", h.mode())
        // Lifting a ban kicks nobody.
        h.sync("after")
        assertTrue(h.server.pending().none { it.startsWith("KICK") })
    }

    @Test
    fun anUnmuteLiftsTheMuteAsTheServerSetsIt() {
        val h = harness("CHANMODES=beI,fkL,lFH,cdimnprstz PREFIX=(qaohv)~&@%+ EXTBAN=~,aqT")
        h.run { h.client.applyBanOrQueue("#c", "bob", BanMaskType.ACCOUNT, quiet = true, alsoKick = false, kickReason = "", remove = true) }
        h.whois("bob", account = "bobacct")
        assertEquals("MODE #c -b ~q:~a:bobacct", h.mode())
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

    @Test
    fun anAddressFromReplayedHistoryIsntBanned() {
        val h = IrcTestHarness("echo-message batch draft/chathistory server-time extended-join account-tag", echoes = false, simulate = false).also { harnesses += it }
        // bob is here now, from one address and logged in.
        h.server.send(":bob!bobby@new.isp.example JOIN #c bobacct :Bob")
        // An old line and join of bob's, replayed from before: another address, not logged in.
        h.server.send(":srv BATCH +hist chathistory #c")
        h.server.send("@batch=hist;time=2026-11-01T10:00:00.000Z :bob!old@old.host.example JOIN #c * :Bob")
        h.server.send("@batch=hist;time=2026-11-01T10:00:01.000Z :bob!old@old.host.example PRIVMSG #c :hello")
        h.server.send(":srv BATCH -hist")
        h.sync("replayed")
        h.ban("bob")
        assertEquals("MODE #c +b *!*@new.isp.example", h.mode())
        h.ban("bob", BanMaskType.ACCOUNT)
        assertTrue(h.mode().endsWith("bobacct"))
    }
}
