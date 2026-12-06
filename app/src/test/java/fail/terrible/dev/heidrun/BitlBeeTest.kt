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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** BitlBee's typing, its own CTCP TYPING, and /bitlbee, to its root. */
class BitlBeeTest {

    private val harnesses = mutableListOf<IrcTestHarness>()

    @After
    fun closeAll() = harnesses.forEach { it.close() }

    /** A harness on a network that says it's BitlBee, as BitlBee's 005 does, directly or through ZNC. */
    private fun bitlbee(): IrcTestHarness = IrcTestHarness("echo-message").also { h ->
        harnesses += h
        h.server.send(":srv 005 me NETWORK=BitlBee SAFELIST :are supported by this server")
        h.waitFor { h.client.isBitlBee }
    }

    @Test
    fun aContactsTypingIsShown() {
        val h = bitlbee()
        h.server.send(":bob!u@h PRIVMSG me :\u0001TYPING 1\u0001")
        h.await<IrcEvent.TypingStatus> { it.nick == "bob" && it.target == "bob" && it.state == "active" }
        h.server.send(":bob!u@h PRIVMSG me :\u0001TYPING 2\u0001")
        h.await<IrcEvent.TypingStatus> { it.nick == "bob" && it.state == "paused" }
        h.server.send(":bob!u@h PRIVMSG me :\u0001TYPING 0\u0001")
        h.await<IrcEvent.TypingStatus> { it.nick == "bob" && it.state == "done" }
        // Never shown as a CTCP request.
        assertFalse(h.events.any { it is IrcEvent.CtcpRequest && it.command == "TYPING" })
    }

    @Test
    fun yourTypingGoesToContactsAsItsCtcp() {
        val h = bitlbee()
        h.run {
            h.client.sendTypingStatus("#chat", "active")
            h.client.sendTypingStatus("root", "active")
            h.client.sendTypingStatus("bob", "active")
            h.client.sendTypingStatus("bob", "done")
        }
        assertEquals("PRIVMSG bob :\u0001TYPING 1\u0001", h.server.expect { it.startsWith("PRIVMSG bob") })
        assertEquals("PRIVMSG bob :\u0001TYPING 0\u0001", h.server.expect { it.startsWith("PRIVMSG bob") && it != "PRIVMSG bob :\u0001TYPING 1\u0001" })
        assertFalse(h.server.pending().any { it.contains("#chat") || it.startsWith("PRIVMSG root") })
    }

    @Test
    fun anOrdinaryNetworkGetsNoTypingCtcp() {
        val h = IrcTestHarness("echo-message").also { harnesses += it }
        h.run { h.client.sendTypingStatus("bob", "active") }
        h.sync("after")
        assertFalse(h.server.pending().any { it.contains("TYPING") })
    }

    @Test
    fun bitlbeeCommandsGoToRoot() {
        val h = bitlbee()
        h.run { h.client.handleSlashCommand("bitlbee set typing_notice true", "*server*") }
        assertEquals("PRIVMSG root :set typing_notice true", h.server.expect { it.startsWith("PRIVMSG root") })
    }

    /** BitlBee's own welcome, as irc_send.c sends it; it has no MOTD. */
    private val bitlbeeWelcome = listOf(
        ":localhost 001 me :Welcome to the BitlBee gateway, me",
        ":localhost 005 me PREFIX=(ohv)@%+ CHANTYPES=&# CHANMODES=,,,ntC NICKLEN=24 CHANNELLEN=16 NETWORK=BitlBee SAFELIST CASEMAPPING=rfc1459 MAXTARGETS=1 WATCH=128 FLOOD=0/9999 :are supported by this server",
        ":localhost 422 me :We don't need MOTDs.",
    )

    // The harness needs echo-message, which BitlBee itself doesn't offer; nothing here uses it.

    @Test
    fun connectedDirectlyItsContactsAreWatchedAndMessagedOneAtATime() {
        val h = IrcTestHarness("echo-message server-time", bitlbeeWelcome, configure = { it.copy(isBouncer = false) }).also { harnesses += it }
        h.waitFor { h.client.isBitlBee }
        assertTrue(h.client.isChannelName("&bitlbee"))
        assertEquals(1, h.client.privmsgTargetMax)
        h.run { h.client.notifyStart(listOf("alice")) }
        assertEquals("WATCH +alice", h.server.expect { it.startsWith("WATCH") })
        h.run { h.client.sendTypingStatus("alice", "active") }
        assertEquals("PRIVMSG alice :\u0001TYPING 1\u0001", h.server.expect { it.startsWith("PRIVMSG alice") })
    }

    @Test
    fun throughSojuItsStillBitlBeeAndTheNotifyListIsPolled() {
        // soju passes NETWORK and MAXTARGETS on, drops WATCH, and denies client tags BitlBee can't carry.
        val welcome = listOf(
            ":soju 001 me :Welcome to soju, me",
            ":soju 005 me CASEMAPPING=rfc1459 CHANMODES=,,,ntC CHANTYPES=&# MAXTARGETS=1 NETWORK=BitlBee PREFIX=(ohv)@%+ SAFELIST BOUNCER_NETID=1 CLIENTTAGDENY=* :are supported",
            ":soju 422 me :No MOTD",
        )
        val h = IrcTestHarness("echo-message message-tags server-time soju.im/bouncer-networks", welcome,
            configure = { it.copy(bouncerKind = BouncerKind.SOJU) }).also { harnesses += it }
        h.waitFor { h.client.isBitlBee }
        assertEquals(NotifyMethod.ISON, h.client.notifyMethod())
        h.run { h.client.notifyStart(listOf("alice")) }
        assertEquals("ISON alice", h.server.expect { it.startsWith("ISON") })
        // Typing goes as BitlBee's CTCP, which soju passes on, not as a tag it would refuse.
        h.run { h.client.sendTypingStatus("alice", "active") }
        assertEquals("PRIVMSG alice :\u0001TYPING 1\u0001", h.server.expect { it.startsWith("PRIVMSG alice") || it.contains("TAGMSG") })
    }
}
