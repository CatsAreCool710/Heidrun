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

/**
 * What the connection does differently for a bouncer or for one server's ways: pinging and
 * pacing, a fallback nick, old ZNC's time tag, no implicit NAMES, InspIRCd 4's topic time,
 * UnrealIRCd's JSON log, a nick held at registration and Ergo's queued 433s.
 */
class IrcServerBranchesTest {

    private val harnesses = mutableListOf<IrcTestHarness>()

    /** A client whose strings show their arguments; a bouncer unless [configure] says not. */
    private fun harness(
        caps: String = "echo-message",
        welcome: List<String> = DEFAULT_WELCOME,
        configure: (IrcConfig) -> IrcConfig = { it },
    ) = IrcTestHarness(caps, welcome, configure, echoes = false, simulate = false).also {
        harnesses += it
        it.client.strings = { id, args -> "$id(" + args.joinToString("|") + ")" }
    }

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    // Through a bouncer.

    @Test
    fun aBouncerIsPingedLessOftenAndNotPaced() {
        AppVisibility.isForeground = true
        val bouncer = harness()
        val direct = harness(configure = { it.copy(isBouncer = false) })
        assertEquals(90_000L, bouncer.client.pingIntervalMs())
        assertEquals(60_000L, direct.client.pingIntervalMs())
        // The bouncer paces what it sends on; a server is sent to at its own pace.
        val lines = List(20) { 200 }
        assertEquals(0L, bouncer.client.pacedSendEstimateMs(lines))
        assertTrue(direct.client.pacedSendEstimateMs(lines) > 0)
    }

    @Test
    fun throughABouncerAFallbackNickIsLeftAlone() {
        val h = harness(welcome = listOf(":srv 001 me_ :Welcome", ":srv 005 me_ CHANTYPES=# :are supported", ":srv 376 me_ :End of MOTD"))
        val nicksBefore = h.server.pending().count { it.startsWith("NICK ") }
        // Logged in, which is when a direct connection would take its nick back.
        h.server.send(":srv 900 me_ me_!u@h acct :You are now logged in as acct")
        h.sync("after")
        assertEquals(nicksBefore, h.server.pending().count { it.startsWith("NICK ") })
        assertFalse(h.server.pending().any { "GHOST" in it || "RECOVER" in it })
    }

    @Test
    fun oldZncsServerTimeIsAskedForAndRead() {
        val h = harness(caps = "echo-message znc.in/server-time-iso")
        assertTrue(h.client.hasCap("znc.in/server-time-iso"))
        h.server.send("@t=2026-01-02T03:04:05.000Z :bob!b@h PRIVMSG me :hi")
        h.await<IrcEvent.ChatMessage> { it.text == "hi" && it.timeMs == 1767323045000L }
    }

    @Test
    fun withNoImplicitNamesTheNamesAreAskedFor() {
        val h = harness(caps = "echo-message soju.im/no-implicit-names")
        h.server.send(":me!u@h JOIN #c")
        assertEquals("NAMES #c", h.server.expect { it.startsWith("NAMES") })
    }

    // One server's ways.

    @Test
    fun inspircd4sTopicTimeComesAsTheLastParameter() {
        val h = harness()
        h.server.send(":srv 333 me #c alice :1700000000")
        h.await<IrcEvent.TopicWhoTime> { it.channel == "#c" && it.setter == "alice" && it.setAtMs == 1_700_000_000_000L }
    }

    @Test
    fun unrealircdsJsonLogIsAskedForUnlessTurnedOff() {
        val on = harness(caps = "echo-message unrealircd.org/json-log")
        assertTrue(on.client.hasCap("unrealircd.org/json-log"))
        val off = harness(caps = "echo-message unrealircd.org/json-log", configure = { it.copy(capPrefs = it.capPrefs.copy(unrealJsonLog = false)) })
        assertFalse(off.client.hasCap("unrealircd.org/json-log"))
    }

    @Test
    fun aNickHeldForNowAtRegistrationTriesTheAltNick() {
        val h = harness(
            welcome = listOf(":srv 437 * me :Nick/channel is temporarily unavailable") + DEFAULT_WELCOME,
            configure = { it.copy(altNick = "alt") },
        )
        h.server.expect { it == "NICK alt" }
    }

    @Test
    fun ergosQueuedNickInUseAfterTheWelcomeIsIgnored() {
        val h = harness()
        // For a nick tried before SASL finished, sent after the welcome.
        h.server.send(":srv 433 me other :Nickname is already in use")
        h.sync("after")
        assertFalse(h.server.pending().any { it == "NICK other" || (it.startsWith("NICK ") && "_" in it) })
        assertFalse(h.events.any { it is IrcEvent.Error && it.message.startsWith("${R.string.core_nick_taken}(") })
        // One answering a /nick of ours is said.
        h.run { h.client.handleSlashCommand("nick other", "*server*") }
        h.server.expect { it == "NICK other" }
        h.server.send(":srv 433 me other :Nickname is already in use")
        h.await<IrcEvent.Error> { it.message == "${R.string.core_nick_taken}(other)" }
    }

    @Test
    fun aQuietEntryWithoutTheModeLetter() {
        val h = harness()
        h.server.send(":srv 728 me #c *!*@x.example op 1700000000")
        h.await<IrcEvent.QuietListItem> { it.channel == "#c" && it.mask == "*!*@x.example" && it.setBy == "op" }
    }
}
