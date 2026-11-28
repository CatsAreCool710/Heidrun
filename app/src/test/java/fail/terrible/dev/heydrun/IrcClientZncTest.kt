/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ZNC's playback module: what's played, from when, and when it isn't used. */
class IrcClientZncTest {

    private val harnesses = mutableListOf<IrcTestHarness>()

    private fun znc(mode: ZncPlayback = ZncPlayback.MISSED, seen: Map<String, Double> = emptyMap(), clear: Boolean = false) =
        IrcTestHarness(ZNC_CAPS, configure = {
            it.copy(bouncerKind = BouncerKind.ZNC, zncPlayback = mode, zncLastSeen = seen, zncClearAfterPlayback = clear)
        }).also { harnesses += it }

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    private fun IrcTestHarness.playback(text: String) =
        server.send(":*playback!znc@znc.in PRIVMSG me :$text")

    @Test
    fun privateBuffersArePlayedFromWhenTheyWereLastSeen() {
        val h = znc(seen = mapOf("bob" to 1000.0, "dave" to 600.0))
        h.server.expect { it == "PRIVMSG *playback :LIST" }
        h.playback("#chan 900 1200")
        h.playback("bob 900.5 1200.25")
        h.playback("carol 100 500")
        h.playback("dave 100 500")
        h.sync("listed")
        // Waited for, not read once: on a slow machine the client's lines can reach the server
        // after it has handled the marker.
        val play = { it: String -> it.startsWith("PRIVMSG *playback :PLAY") }
        // Channels wait for their JOIN; dave has nothing newer than when last seen.
        assertEquals("PRIVMSG *playback :PLAY bob 1000.001", h.server.expect(play))
        assertEquals("PRIVMSG *playback :PLAY carol 0", h.server.expect(play))
        // The answer to a later PING comes next, with no PLAY for dave before it.
        h.server.send("PING :done")
        assertEquals("PONG :done", h.server.expect { play(it) || it.startsWith("PONG") })
        // The LIST answers are used, not shown.
        assertFalse(h.events.any { it is IrcEvent.Notice && it.text.contains("900") })
    }

    @Test
    fun aChannelIsPlayedOnJoinFromWhenItWasLastSeen() {
        val h = znc(seen = mapOf("#chan" to 1700000000.5))
        h.server.send(":me!u@h JOIN #Chan")
        assertEquals("PRIVMSG *playback :PLAY #Chan 1700000000.501",
            h.server.expect { it.startsWith("PRIVMSG *playback :PLAY") })
    }

    @Test
    fun everythingPlaysFromTheStart() {
        val h = znc(mode = ZncPlayback.ALL, seen = mapOf("#chan" to 1000.0))
        h.server.send(":me!u@h JOIN #chan")
        assertEquals("PRIVMSG *playback :PLAY #chan 0", h.server.expect { it.startsWith("PRIVMSG *playback :PLAY") })
    }

    @Test
    fun clearingAfterPlaybackFollowsEachPlay() {
        val h = znc(clear = true)
        h.server.send(":me!u@h JOIN #chan")
        assertEquals("PRIVMSG *playback :PLAY #chan 0", h.server.expect { it.startsWith("PRIVMSG *playback :PLAY") })
        assertEquals("PRIVMSG *playback :CLEAR #chan", h.server.expect { it.startsWith("PRIVMSG *playback :") })
    }

    @Test
    fun offLeavesPlaybackToZnc() {
        val h = znc(mode = ZncPlayback.OFF)
        h.server.send(":me!u@h JOIN #chan")
        h.sync("joined")
        assertFalse(h.client.hasCap("znc.in/playback"))
        assertFalse(h.server.pending().any { it.contains("*playback") })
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
        h.await<IrcEvent.Topic> { it.topic == "Rust and things" && it.setter == "op" && it.isHistory }
        h.await<IrcEvent.ChannelModeLine> { it.channel == "#chan" && it.isHistory }
        // Another language's wording is shown as it came.
        h.await<IrcEvent.ChatMessage> { it.from == "*buffextras" && it.text == "zoe!z@host est entré" }
        assertFalse(h.events.any { it is IrcEvent.ChatMessage && it.text.endsWith("joined") })
    }

    companion object {
        const val ZNC_CAPS = "echo-message batch message-tags server-time znc.in/playback znc.in/self-message"
    }
}
