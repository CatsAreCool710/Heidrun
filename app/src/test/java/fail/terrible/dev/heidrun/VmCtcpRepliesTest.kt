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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Answering others' CTCP requests: what's said, what isn't, and how often. */
class VmCtcpRepliesTest : VmTest() {
    /** Answer CTCP requests on, as it's off to start with. */
    private val answering: UiSettings.() -> UiSettings = { copy(ctcpRepliesEnabled = true) }

    private fun VmHarness.ask(request: String, from: String = "bob", tags: String = "") =
        hear("$tags:$from!b@h PRIVMSG me :\u0001$request\u0001")

    private fun VmHarness.replies(to: String = "bob") = server.pending().filter { it.startsWith("NOTICE $to :\u0001") }

    @Test
    fun versionSaysHeidrunOrYourOwnWords() {
        val h = app(settings = answering)
        h.ask("VERSION")
        h.sent { it.startsWith("NOTICE bob :\u0001VERSION Heidrun v") && it.endsWith("\u0001") }
        val own = app(settings = { copy(ctcpRepliesEnabled = true, ctcpVersionReply = "my client") })
        own.ask("VERSION")
        own.sent { it == "NOTICE bob :\u0001VERSION my client\u0001" }
    }

    @Test
    fun pingEchoesWhatWasSent() {
        val h = app(settings = answering)
        h.ask("PING 1234567890")
        h.sent { it == "NOTICE bob :\u0001PING 1234567890\u0001" }
    }

    @Test
    fun fingerAndUserinfoGiveTheRealNameOrYourOwn() {
        val h = app(settings = answering, profile = { copy(realname = "Real Name") })
        h.ask("USERINFO")
        h.sent { it == "NOTICE bob :\u0001USERINFO Real Name\u0001" }
        val own = app(settings = { copy(ctcpRepliesEnabled = true, ctcpUserinfoReply = "ask me") })
        own.ask("FINGER")
        own.sent { it == "NOTICE bob :\u0001FINGER ask me\u0001" }
    }

    @Test
    fun timeClientinfoSourceAndErrmsg() {
        val h = app(settings = answering)
        h.ask("TIME")
        h.sent { it.startsWith("NOTICE bob :\u0001TIME ") }
        h.ask("CLIENTINFO", from = "carol")
        h.sent { it.startsWith("NOTICE carol :\u0001CLIENTINFO ") && "PING" in it && "VERSION" in it }
        h.ask("SOURCE", from = "dave")
        h.sent { it == "NOTICE dave :\u0001SOURCE https://dev.terrible.fail/heidrun\u0001" }
        h.ask("ERRMSG oops", from = "erin")
        h.sent { it == "NOTICE erin :\u0001ERRMSG oops :No error\u0001" }
    }

    @Test
    fun oneReplyPerPersonEveryFewSeconds() {
        val h = app(settings = answering)
        h.ask("VERSION")
        h.ask("PING 1")
        h.ask("TIME")
        h.hear(":srv NOTICE me :settled")
        assertEquals(h.replies().toString(), 1, h.replies().size)
    }

    @Test
    fun aFloodFromManyNicksIsCappedForEveryone() {
        val h = app(settings = answering)
        for (i in 1..8) h.ask("VERSION", from = "n$i")
        fun answered() = h.server.pending().count { it.startsWith("NOTICE n") && "VERSION" in it }
        // Replies go out at the sending pace, so they're waited for.
        h.waitFor { answered() >= 4 }
        val until = System.currentTimeMillis() + 3_000
        h.waitFor { System.currentTimeMillis() > until }
        assertEquals(4, answered())
    }

    @Test
    fun anUnknownRequestIsntAnsweredNorUsesUpTheLimit() {
        val h = app(settings = answering)
        for (i in 1..6) h.ask("WHATEVER", from = "n$i")
        h.ask("VERSION")
        h.sent { it.startsWith("NOTICE bob :\u0001VERSION") }
        assertTrue(h.server.pending().none { it.startsWith("NOTICE n") })
    }

    @Test
    fun withRepliesOffNothingIsSent() {
        val h = app(settings = { copy(ctcpRepliesEnabled = false) })
        h.ask("VERSION")
        h.hear(":srv NOTICE me :settled")
        assertEquals(emptyList<String>(), h.replies())
    }

    @Test
    fun aReplayedRequestIsntAnswered() {
        val h = app(caps = "echo-message server-time batch", settings = answering)
        h.hear(":srv BATCH +h1 chathistory bob")
        h.ask("VERSION", tags = "@batch=h1;time=2020-01-01T00:00:00.000Z ")
        h.hear(":srv BATCH -h1")
        assertEquals(emptyList<String>(), h.replies())
    }

    @Test
    fun anIgnoredSenderGetsNoReply() {
        val h = app(settings = answering, profile = { copy(ignoredNicks = listOf("bob")) })
        h.ask("VERSION")
        h.hear(":srv NOTICE me :settled")
        assertEquals(emptyList<String>(), h.replies())
    }

    @Test
    fun aChannelRequestIsAnsweredToThePersonNotTheChannel() {
        val h = app(settings = answering, network = { channel("#c", "bob") }, profile = { copy(autoJoin = listOf(fail.terrible.dev.heidrun.data.AutoJoinChannel("#c"))) })
        h.waitFor { h.buffer("#c") != null }
        h.hear(":bob!b@h PRIVMSG #c :\u0001VERSION\u0001")
        h.sent { it.startsWith("NOTICE bob :\u0001VERSION") }
        assertTrue(h.server.pending().none { it.startsWith("NOTICE #c") })
    }
}
