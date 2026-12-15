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

/**
 * What you send, as a server with echo-message sends it back: shown once, given the server's
 * msgid, however it was sent.
 */
class VmOwnMessagesTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.mine(where: String, text: String) =
        buffer(where)?.messages.orEmpty().filter { it.from == "me" && it.text == text }

    private fun echoing(): VmHarness {
        val h = app(caps = "echo-message message-tags server-time")
        h.join("#c", "me", "bob")
        return h
    }

    /** Waits for every line of yours with [text] in [where], [count] of them, to have its msgid. */
    private fun VmHarness.allEchoed(where: String, text: String, count: Int) =
        waitFor { mine(where, text).size == count && mine(where, text).all { it.msgId != null } }

    @Test
    fun aMessageIsShownOnceWithTheServersId() {
        val h = echoing()
        h.type("hello there")
        h.allEchoed("#c", "hello there", 1)
        h.hear(":srv NOTICE me :settled")
        assertEquals(1, h.mine("#c", "hello there").size)
    }

    @Test
    fun twoAlikeAreTwoEachWithItsOwnId() {
        val h = echoing()
        h.type("ok")
        h.type("ok")
        h.allEchoed("#c", "ok", 2)
        h.hear(":srv NOTICE me :settled")
        val ids = h.mine("#c", "ok").map { it.msgId }
        assertEquals(2, ids.size)
        assertEquals(2, ids.toSet().size)
    }

    @Test
    fun aLineTypedTwiceIsShownTwiceWithTheServersClockAhead() {
        // A server without msgids, its clock 20 seconds ahead of the phone's.
        val h = app()
        h.join("#c", "me", "bob")
        h.vm.runtimes[h.netId]!!.client.serverClockOffsetMs = 20_000L
        h.type("ok")
        h.waitFor { h.mine("#c", "ok").size == 1 }
        h.type("ok")
        h.waitFor { h.server.pending().count { it == "PRIVMSG #c :ok" } == 2 }
        h.hear(":srv NOTICE me :settled")
        assertEquals(2, h.mine("#c", "ok").size)
    }

    @Test
    fun anActionIsShownOnce() {
        val h = echoing()
        h.type("/me waves")
        h.waitFor { h.buffer("#c")?.messages.orEmpty().any { it.isAction && it.text == "waves" && it.msgId != null } }
        h.hear(":srv NOTICE me :settled")
        assertEquals(1, h.buffer("#c")!!.messages.count { it.isAction && it.text == "waves" })
    }

    @Test
    fun severalLinesAreEachShownOnce() {
        val h = echoing()
        h.vm.sendUserInput("one\ntwo\nthree", h.vm.bufKey(h.netId, "#c"))
        for (t in listOf("one", "two", "three")) h.allEchoed("#c", t, 1)
        h.hear(":srv NOTICE me :settled")
        for (t in listOf("one", "two", "three")) assertEquals(t, 1, h.mine("#c", t).size)
    }

    @Test
    fun aLongLineSplitIsEachPieceOnce() {
        val h = app(caps = "echo-message message-tags server-time", profile = { copy(sendPace = SendPace.OFF) })
        h.join("#c", "me", "bob")
        val text = (1..150).joinToString(" ") { "word$it" }
        h.type(text)
        h.waitFor { h.server.pending().count { it.startsWith("PRIVMSG #c :") } >= 2 }
        val pieces = h.server.pending().filter { it.startsWith("PRIVMSG #c :") }.map { it.removePrefix("PRIVMSG #c :") }
        for (p in pieces) h.allEchoed("#c", p, 1)
        h.hear(":srv NOTICE me :settled")
        for (p in pieces) assertEquals(1, h.mine("#c", p).size)
    }

    @Test
    fun aPrivateMessageIsShownOnceInTheirConversation() {
        val h = echoing()
        h.type("/query bob", "*server*")
        h.waitFor { h.buffer("bob") != null }
        h.type("just us", "bob")
        h.allEchoed("bob", "just us", 1)
        h.hear(":srv NOTICE me :settled")
        assertEquals(1, h.mine("bob", "just us").size)
    }

    @Test
    fun aNoticeIsShownOnce() {
        val h = echoing()
        h.type("/notice #c heads up")
        h.sent { it == "NOTICE #c :heads up" }
        h.hear(":srv NOTICE me :settled")
        val shown = h.vm.state.value.buffers.flatMap { (k, b) -> b.messages.filter { "heads up" in it.text }.map { "$k: from=${it.from} ${it.text}" } }
        assertEquals(shown.toString(), 1, shown.size)
    }

    @Test
    fun aLineFromYourOtherDeviceIsShownAsYours() {
        val h = echoing()
        h.hear("@msgid=other1 :me!u@h PRIVMSG #c :from my laptop")
        assertEquals(1, h.mine("#c", "from my laptop").size)
        assertTrue(h.mine("#c", "from my laptop").single().msgId == "other1")
    }

    @Test
    fun aPasswordTypedToNickServAsAMessageIsHiddenWhereItsShown() {
        val h = app()
        h.hear(":NickServ!NickServ@services. PRIVMSG me :This nickname is registered.")
        h.waitFor { h.buffer("NickServ") != null }
        h.vm.sendInput("IDENTIFY hunter2", h.vm.bufKey(h.netId, "NickServ"))
        // It goes as typed, and is shown, read and logged with the password hidden, as /msg's is.
        assertEquals("PRIVMSG NickServ :IDENTIFY hunter2", h.sent { it.startsWith("PRIVMSG NickServ :") })
        h.waitFor { h.lines("NickServ").any { it.startsWith("IDENTIFY") } }
        assertTrue(h.lines("NickServ").toString(), h.lines("NickServ").none { "hunter2" in it })
    }

    @Test
    fun aPasswordToNickServInSeveralLinesOrAsAReplyIsHiddenToo() {
        val h = app(caps = "echo-message batch draft/multiline=max-bytes=4096,max-lines=24", echoes = false)
        h.hear(":NickServ!NickServ@services. PRIVMSG me :This nickname is registered.")
        h.waitFor { h.buffer("NickServ") != null }
        // Two lines, which go as one multi-line message.
        h.vm.sendInput("IDENTIFY hunter2\nthanks", h.vm.bufKey(h.netId, "NickServ"))
        h.sent { it.endsWith("PRIVMSG NickServ :thanks") }
        assertTrue(h.server.pending().toString(), h.server.pending().any { it.endsWith("PRIVMSG NickServ :IDENTIFY hunter2") })
        // A reply, as Reply on NickServ's message sends it.
        h.vm.sendToBuffer(h.netId, "NickServ", "IDENTIFY swordfish")
        h.sent { it.endsWith("PRIVMSG NickServ :IDENTIFY swordfish") }
        h.waitFor { h.lines("NickServ").count { it.startsWith("IDENTIFY") } == 2 }
        assertTrue(h.lines("NickServ").toString(), h.lines("NickServ").none { "hunter2" in it || "swordfish" in it })
    }
}
