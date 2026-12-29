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

import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * With the phone's clock and the server's apart: what you send, and Heidrun's own lines, go by the
 * server's once it's known, as everyone else's lines do, so they stay in order, are recognised
 * when they're replayed, and say where to catch up from.
 */
class VmClockTest : VmTest() {
    /** A ZNC, whose playback has no message ids. */
    private val znc = "batch server-time message-tags znc.in/playback"
    private val iso = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC)

    private fun at(ms: Long) = iso.format(java.time.Instant.ofEpochMilli(ms))

    /** The server's clock, [ahead] ms ahead of the phone's, said on a PING. */
    private fun VmHarness.serverClock(ahead: Long) = hear("@time=${at(System.currentTimeMillis() + ahead)} PING :clock")

    /** A playback of #c: each line as who, text and the server's time. */
    private fun VmHarness.playback(vararg lines: Triple<String, String, Long>) {
        server.send(":irc.znc.in BATCH +p1 znc.in/playback #c")
        for ((who, text, ms) in lines) server.send("@batch=p1;time=${at(ms)} :$who!u@h PRIVMSG #c :$text")
        hear(":irc.znc.in BATCH -p1")
        waitFor { lines.last().second in lines("#c") }
    }

    private fun VmHarness.type(text: String) {
        vm.sendInput(text, vm.bufKey(netId, "#c"))
        sent { it.startsWith("PRIVMSG #c :$text") }
        waitFor { text in lines("#c") }
    }

    private fun VmHarness.kept(): List<UiMessage> =
        suspending { withContext(vm.historyLane) { vm.history.lines(netId, "#c", 100, { 0L }).filter { it.from != null } } }

    @Test
    fun aMissedReplyComesAfterYourLineItAnswers() {
        val h = app(caps = znc)
        h.join("#c", "bob")
        h.serverClock(ahead = -6_000)
        val sentAt = System.currentTimeMillis()
        h.type("a question")
        h.playback(Triple("bob", "the answer", sentAt - 6_000 + 3_000))
        assertEquals(listOf("a question", "the answer"), h.lines("#c").filter { it == "a question" || it == "the answer" })
    }

    /** Your line, replayed without an id once Heidrun has forgotten sending it: shown and kept once. */
    private fun replayedOnce(ahead: Long, echoed: Boolean, clockSaid: Boolean) {
        val h = app(caps = if (echoed) "echo-message $znc" else znc, echoes = false) { copy(keepHistory = true) }
        h.join("#c", "bob")
        if (clockSaid) h.serverClock(ahead)
        val sentAt = System.currentTimeMillis()
        h.type("hello there")
        if (echoed) h.hear("@time=${at(System.currentTimeMillis() + ahead)} :me!u@h PRIVMSG #c :hello there")
        h.vm.recentSelfSends.clear()
        h.playback(Triple("me", "hello there", sentAt + ahead), Triple("bob", "hi", sentAt + ahead + 1_000))
        assertEquals(1, h.lines("#c").count { it == "hello there" })
        assertEquals(1, h.kept().count { it.text == "hello there" })
    }

    @Test
    fun yourLineReplayedByAServerAheadIsShownOnce() = replayedOnce(ahead = 90_000, echoed = false, clockSaid = true)

    @Test
    fun yourLineReplayedByAServerBehindIsShownOnce() = replayedOnce(ahead = -90_000, echoed = false, clockSaid = true)

    @Test
    fun yourEchoedLineReplayedIsShownOnceWithTheClockNeverSaid() = replayedOnce(ahead = -90_000, echoed = true, clockSaid = false)

    @Test
    fun yourEchoedLineIsKeptWithTheServersTimeAndId() {
        // What Heidrun catches up from after it's started again.
        val h = app(caps = "echo-message message-tags server-time", echoes = false) { copy(keepHistory = true) }
        h.join("#c", "bob")
        h.type("brb")
        val echoedAt = System.currentTimeMillis() - 6_000
        h.hear("@time=${at(echoedAt)};msgid=own1 :me!u@h PRIVMSG #c :brb")
        val line = h.kept().single()
        assertEquals(echoedAt, line.timeMs)
        assertEquals("own1", line.msgId)
    }

    @Test
    fun yourLineWithNoEchoIsKeptByTheServersClock() {
        val h = app(caps = znc) { copy(keepHistory = true) }
        h.join("#c", "bob")
        h.serverClock(ahead = -90_000)
        h.type("brb")
        val behind = System.currentTimeMillis() - h.kept().single().timeMs
        assertTrue("$behind ms behind", behind >= 85_000)
    }

    @Test
    fun whatYouSendToEveryChannelGoesByTheServersClock() {
        val h = app(caps = znc)
        h.join("#c", "bob")
        h.serverClock(ahead = -90_000)
        h.type("a line first")
        h.vm.sendInput("/amsg hello all", h.vm.bufKey(h.netId, "#c"))
        h.vm.sendInput("/ame waves", h.vm.bufKey(h.netId, "#c"))
        h.waitFor { "hello all" in h.lines("#c") && "waves" in h.lines("#c") }
        for (text in listOf("hello all", "waves")) {
            val behind = System.currentTimeMillis() - h.buffer("#c")!!.messages.single { it.text == text }.timeMs
            assertTrue("$text $behind ms behind", behind >= 85_000)
        }
    }

    @Test
    fun yourLineStillShowsThePhonesTime() {
        val h = app(caps = znc)
        h.join("#c", "bob")
        h.serverClock(ahead = -90_000)
        val before = System.currentTimeMillis()
        h.type("brb")
        val line = h.buffer("#c")!!.messages.single { it.text == "brb" }
        assertTrue(line.shownTimeMs(serverTime = false) in before..System.currentTimeMillis())
        assertTrue(line.shownTimeMs(serverTime = true) < before - 80_000)
    }

    @Test
    fun theSameWordSentTwiceIsShownTwiceWithTheServerBehind() {
        val h = app(caps = znc)
        h.join("#c", "bob")
        h.serverClock(ahead = -90_000)
        h.type("ok")
        h.vm.sendInput("ok", h.vm.bufKey(h.netId, "#c"))
        h.waitFor { h.server.pending().count { it == "PRIVMSG #c :ok" } == 2 }
        h.hear(":srv NOTICE me :settled")
        assertEquals(2, h.lines("#c").count { it == "ok" })
    }

    @Test
    fun aLineMadeHereIsNeverBeforeTheServersNewest() {
        // The clock said on a PING that was slow to come, so it seems 3 seconds behind.
        val h = app(caps = znc)
        h.join("#c", "bob")
        h.serverClock(ahead = -3_000)
        val bobAt = System.currentTimeMillis()
        h.hear("@time=${at(bobAt)} :bob!u@h PRIVMSG #c :hello")
        h.type("hi bob")
        assertTrue(h.buffer("#c")!!.messages.single { it.text == "hi bob" }.timeMs >= bobAt)
    }

    @Test
    fun theNewestKeptLinesAreShownWithTheServersClockAhead() {
        val h = app(caps = znc) { copy(keepHistory = true) }
        h.serverClock(ahead = 90_000)
        // Said 10 seconds before Heidrun was opened, by the server's clock.
        h.suspending {
            withContext(h.vm.historyLane) {
                h.vm.history.add(h.netId, "#c", UiMessage(id = 0, timeMs = System.currentTimeMillis() + 80_000, from = "bob", text = "just before"))
            }
        }
        h.join("#c", "bob")
        h.waitFor { "just before" in h.lines("#c") }
    }
}
