/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ZNC's playback module: what's played, from when, and when it isn't used. */
class IrcClientZncTest {

    private val harnesses = mutableListOf<IrcTestHarness>()

    private fun znc(
        mode: ZncPlayback = ZncPlayback.MISSED, seen: Map<String, Double> = emptyMap(), clear: Boolean = false,
        caughtUp: Map<String, Double> = emptyMap(), setup: (IrcClient) -> Unit = {},
    ) =
        IrcTestHarness(ZNC_CAPS, configure = {
            it.copy(bouncerKind = BouncerKind.ZNC, zncPlayback = mode, zncLastSeen = seen, zncClearAfterPlayback = clear, caughtUpTo = caughtUp)
        }, setup = setup).also { harnesses += it }

    @Test
    fun playbackStartsAfterWhatItHadCaughtUpTo() {
        // A nick change seen after the last message, once caught up, isn't played again.
        val h = znc(seen = mapOf("#chan" to 1200.25), caughtUp = mapOf("#chan" to 1300.5))
        assertEquals("ZNC *playback PLAY * 1300.501", h.server.expect { it.startsWith("ZNC *playback") })
        h.run { h.client.sendRaw("JOIN #chan") }
        h.server.expect { it == "JOIN #chan" }
        h.server.send(":me!u@h JOIN #chan")
        assertEquals("ZNC *playback PLAY #chan 1300.501", h.server.expect { it.startsWith("ZNC *playback") })
    }

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    @Test
    fun everythingIsPlayedOnceFromWhereItHadCaughtUpTo() {
        val h = znc(seen = mapOf("bob" to 1000.0, "#chan" to 1200.25), caughtUp = mapOf("bob" to 1100.0, "#chan" to 1150.5))
        // One request for every channel and query, and as ZNC's own command,
        // which ZNC doesn't copy to the network's other clients as it does a PRIVMSG.
        // Not from the newest line seen: one played back before a drop says nothing of the rest.
        val playback = { it: String -> it.contains("playback", ignoreCase = true) }
        assertEquals("ZNC *playback PLAY * 1150.501", h.server.expect(playback))
        // Joining a channel asks for nothing more: the answer to a later PING comes next.
        h.server.send(":me!u@h JOIN #chan")
        h.server.send("PING :done")
        assertEquals("PONG :done", h.server.expect { playback(it) || it.startsWith("PONG") })
    }

    @Test
    fun someoneNickedBouncerServIsntTakenForTheBouncer() {
        // BouncerServ is soju's: on ZNC it's a nick anyone on the network can have.
        val h = znc()
        h.sync("connected")
        h.server.send(":BouncerServ!u@example.org PRIVMSG me :hello from a person")
        val msg = h.await<IrcEvent.ChatMessage> { it.text == "hello from a person" }
        assertEquals("BouncerServ", msg.from)
        assertFalse(h.events.any { it is IrcEvent.Notice && it.text == "hello from a person" })
    }

    @Test
    fun withNothingCaughtUpYetAllOfItIsPlayed() {
        val h = znc(seen = mapOf("#chan" to 1200.25))
        assertEquals("ZNC *playback PLAY * 0", h.server.expect { it.startsWith("ZNC *playback") })
    }

    @Test
    fun thePlaybackIsKnownToBeInOnceZncAnswersThePingAfterIt() {
        var done = false
        val h = znc(setup = { it.onPlaybackDone = { done = true } })
        // The PING goes after the playback is asked for, so ZNC sends the playback first; the
        // test server answers it, as ZNC does.
        h.server.expect { it.startsWith("ZNC *playback PLAY *") }
        h.waitFor { done }
    }

    @Test
    fun rejoiningAChannelKeptWhileDetachedPlaysWhatItMissed() {
        // ZNC holds a detached channel's buffer back on the rejoin, for a client with playback.
        val h = znc(seen = mapOf("#chan" to 1200.25, "#other" to 1500.0))
        h.server.expect { it.startsWith("ZNC *playback PLAY *") }
        h.run { h.client.sendRaw("JOIN #chan") }
        h.server.expect { it == "JOIN #chan" }
        h.server.send(":me!u@h JOIN #chan")
        assertEquals("ZNC *playback PLAY #chan 1200.251", h.server.expect { it.startsWith("ZNC *playback") })
    }

    @Test
    fun aRejoinedChannelWithBracketsInItsNameUsesItsOwnTime() {
        // Under rfc1459 [ folds to {, but the saved times are filed under the name lower-cased.
        val h = znc(seen = mapOf("#dev[ops]" to 1200.25, "#other" to 1500.0))
        h.server.expect { it.startsWith("ZNC *playback PLAY *") }
        h.run { h.client.sendRaw("JOIN #dev[ops]") }
        h.server.expect { it == "JOIN #dev[ops]" }
        h.server.send(":me!u@h JOIN #dev[ops]")
        assertEquals("ZNC *playback PLAY #dev[ops] 1200.251", h.server.expect { it.startsWith("ZNC *playback") })
    }

    @Test
    fun withoutThePlaybackModuleARejoinAsksForNothing() {
        // Without it, ZNC plays a detached channel's buffer on the rejoin by itself.
        val h = IrcTestHarness(ZNC_CAPS.split(' ').filterNot { it == "znc.in/playback" }.joinToString(" "), configure = {
            it.copy(bouncerKind = BouncerKind.ZNC, zncLastSeen = mapOf("#chan" to 1200.25))
        }).also { harnesses += it }
        h.run { h.client.sendRaw("JOIN #chan") }
        h.server.expect { it == "JOIN #chan" }
        h.server.send(":me!u@h JOIN #chan")
        h.server.send("PING :done")
        assertEquals("PONG :done", h.server.expect { it.startsWith("ZNC *playback") || it.startsWith("PONG") })
    }

    @Test
    fun aFirstConnectionPlaysEverything() {
        val h = znc()
        assertEquals("ZNC *playback PLAY * 0", h.server.expect { it.startsWith("ZNC *playback") })
    }

    @Test
    fun everythingPlaysFromTheStart() {
        val h = znc(mode = ZncPlayback.ALL, seen = mapOf("#chan" to 1000.0))
        assertEquals("ZNC *playback PLAY * 0", h.server.expect { it.startsWith("ZNC *playback") })
    }

    @Test
    fun clearingAfterPlaybackFollowsThePlay() {
        val h = znc(clear = true)
        assertEquals("ZNC *playback PLAY * 0", h.server.expect { it.startsWith("ZNC *playback") })
        assertEquals("ZNC *playback CLEAR *", h.server.expect { it.startsWith("ZNC *playback") })
    }

    @Test
    fun zncCommandsKeepTheirWords() {
        assertEquals("ZNC *push set message_uri https://example.org/up?a=b",
            zncCommandLine("*push", "set message_uri https://example.org/up?a=b"))
        assertEquals("ZNC *status ListNetworks", zncCommandLine("status", " ListNetworks\n"))
        assertNull(zncCommandLine("*status", "  "))
    }

    @Test
    fun offLeavesPlaybackToZnc() {
        val h = znc(mode = ZncPlayback.OFF)
        h.server.send(":me!u@h JOIN #chan")
        h.sync("joined")
        assertFalse(h.client.hasCap("znc.in/playback"))
        assertFalse(h.server.pending().any { it.contains("playback", ignoreCase = true) })
    }

    @Test
    fun yourMessagesFromOtherClientsGoToTheirConversation() {
        val h = znc()
        assertTrue(h.client.hasCap("znc.in/self-message"))
        h.server.send(":me!u@h PRIVMSG bob :sent from my laptop")
        val msg = h.await<IrcEvent.ChatMessage> { it.text == "sent from my laptop" }
        assertEquals("me", msg.from)
        assertEquals("bob", msg.target)
        assertTrue(msg.isPrivate)
    }

    @Test
    fun buffextrasLinesBecomeTheEventsTheyWere() {
        val h = znc()
        fun extra(text: String) = h.server.send("@time=2026-01-02T03:04:05.000Z :*buffextras!buffextras@znc.in PRIVMSG #chan :$text")
        extra("alice!a@host joined")
        extra("bob!b@host parted: bye")
        extra("carol!c@host quit: Ping timeout")
        extra("op!o@host kicked dave with reason: spam")
        extra("erin!e@host is now known as erin_")
        extra("op!o@host changed the topic to: Rust and things")
        extra("op!o@host set mode: +o alice ")
        extra("zoe!z@host est entré")
        h.sync("replayed")
        val t = 1767323045000L
        h.await<IrcEvent.Joined> { it.channel == "#chan" && it.nick == "alice" && it.userHost == "a@host" && it.isHistory && it.timeMs == t }
        h.await<IrcEvent.Parted> { it.nick == "bob" && it.reason == "bye" && it.isHistory }
        h.await<IrcEvent.Quit> { it.nick == "carol" && it.reason == "Ping timeout" && it.historyChannel == "#chan" && it.isHistory }
        h.await<IrcEvent.Kicked> { it.victim == "dave" && it.byNick == "op" && it.reason == "spam" && it.isHistory }
        h.await<IrcEvent.NickChanged> { it.oldNick == "erin" && it.newNick == "erin_" && it.isHistory }
        h.await<IrcEvent.Topic> { it.topic == "Rust and things" && it.setter == "op" && it.isHistory && it.replayed }
        h.await<IrcEvent.ChannelModeLine> { it.channel == "#chan" && it.isHistory }
        // Another language's wording is shown as it came.
        h.await<IrcEvent.ChatMessage> { it.from == "*buffextras" && it.text == "zoe!z@host est entré" }
        assertFalse(h.events.any { it is IrcEvent.ChatMessage && it.text.endsWith("joined") })
    }

    @Test
    fun aSecondWelcomeIsTheBouncerReconnectingNotANewConnection() {
        val h = znc()
        assertEquals("ZNC *playback PLAY * 0", h.server.expect { it.startsWith("ZNC *playback") })
        h.server.send(":srv 005 me WHOX KNOCK EXTBAN=~,q :are supported")
        h.sync("first")
        assertTrue(h.client.whoxSupported)
        // ZNC's own connection to the network came back, under another nick, to a server offering less.
        h.server.send(":irc.example 001 me_ :Welcome")
        h.server.send(":irc.example 005 me_ CHANTYPES=# PREFIX=(ov)@+ EXTBAN=,m :are supported")
        h.server.send(":irc.example 376 me_ :End of MOTD")
        h.sync("second")
        assertEquals(1, h.events.count { it is IrcEvent.Registered })
        h.await<IrcEvent.NickChanged> { it.oldNick == "me" && it.newNick == "me_" }
        h.await<IrcEvent.ServerText> { it.text == "*** s${R.string.core_bouncer_reconnected}" }
        assertEquals("me_", h.client.currentNick)
        assertFalse(h.client.whoxSupported)
        assertFalse(h.client.knockSupported)
        assertEquals("m:", h.client.quietExtban())
        // Playback was asked for once, for the connection.
        assertFalse(h.server.pending().any { it.startsWith("ZNC *playback") })
    }

    @Test
    fun theNotifyListAndSilenceGoToTheNetworkAgainWhenTheBouncerReconnects() {
        val welcome = listOf(":srv 001 me :Welcome", ":srv 005 me MONITOR=100 SILENCE=10 :are supported", ":srv 376 me :End of MOTD")
        val h = IrcTestHarness(ZNC_CAPS, welcome, configure = { it.copy(bouncerKind = BouncerKind.ZNC) }).also { harnesses += it }
        h.run {
            h.client.notifyStart(listOf("alice"))
            h.client.silenceSync(listOf("*!*@spam.example"))
        }
        assertEquals("MONITOR + alice", h.server.expect { it.startsWith("MONITOR") })
        assertEquals("SILENCE +*!*@spam.example", h.server.expect { it.startsWith("SILENCE") })
        // The network forgot both when ZNC's connection to it dropped.
        welcome.forEach { h.server.send(it) }
        assertEquals("MONITOR + alice", h.server.expect { it.startsWith("MONITOR") })
        assertEquals("SILENCE +*!*@spam.example", h.server.expect { it.startsWith("SILENCE") })
    }

    companion object {
        const val ZNC_CAPS = "echo-message batch message-tags server-time znc.in/playback znc.in/self-message"
    }
}
