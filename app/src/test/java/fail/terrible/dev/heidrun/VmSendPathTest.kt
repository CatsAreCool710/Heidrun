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

import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sending what you type: lines over IRCv3 multiline as one message, and the Caps Lock check. */
class VmSendPathTest : VmTest() {
    @Test
    fun severalLinesGoAsOneBatchAndShowAsOneMessage() {
        val h = app(caps = "echo-message batch draft/multiline=max-bytes=4096,max-lines=24", echoes = false)
        h.join("#c", "bob")
        h.vm.sendInput("first\nsecond", h.vm.bufKey(h.netId, "#c"))
        val open = h.sent { it.startsWith("BATCH +") }
        val ref = open.substringAfter("BATCH +").substringBefore(' ')
        assertEquals("BATCH +$ref draft/multiline #c", open)
        h.sent { it == "BATCH -$ref" }
        assertEquals(
            listOf("@batch=$ref PRIVMSG #c :first", "@batch=$ref PRIVMSG #c :second"),
            h.server.pending().filter { "PRIVMSG #c" in it },
        )
        val mine = h.buffer("#c")!!.messages.filter { it.from == "me" }
        assertEquals(listOf("first\nsecond"), mine.map { it.text })
    }

    @Test
    fun withoutMultilineEachLineGoesOnItsOwn() {
        val h = app(echoes = false)
        h.join("#c", "bob")
        h.vm.sendInput("first\nsecond", h.vm.bufKey(h.netId, "#c"))
        h.sent { it == "PRIVMSG #c :second" }
        assertEquals(listOf("PRIVMSG #c :first", "PRIVMSG #c :second"), h.server.pending().filter { "PRIVMSG #c" in it })
        assertTrue(h.server.pending().none { it.startsWith("BATCH") })
    }

    @Test
    fun aConversationNoLongerOpenGetsNothingAndNeitherDoesTheOneOnScreen() {
        // A bubble still open for bob after he became robert, and a /mylag answer due in bob's
        // conversation: neither goes to #c, the conversation on screen. What you typed says why.
        val h = app()
        h.join("#c", "bob")
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.waitFor { h.buffer("bob") != null }
        val bobKey = h.vm.bufKey(h.netId, "bob")
        h.look("#c")
        h.hear(":bob!b@h NICK robert")
        h.waitFor { h.buffer("robert") != null && h.buffer("bob") == null }
        val said = java.util.concurrent.CopyOnWriteArrayList<String>()
        val listening = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            h.vm.feedbackMessages.collect { said += it }
        }
        h.vm.sendUserInput("private words", bobKey, pasteGuard = false)
        h.vm.sendInput("/say Lag to net: 5 ms", bobKey)
        h.hear(":srv NOTICE me :settled")
        val pending = h.server.pending()
        assertTrue(pending.toString(), pending.none { "private words" in it || "Lag to" in it })
        h.waitFor { h.ctx.getString(R.string.vm_conversation_gone_not_sent) in said }
        assertEquals(1, said.count { it == h.ctx.getString(R.string.vm_conversation_gone_not_sent) })
        listening.cancel()
    }

    @Test
    fun capitalsTypedInTheBoxAreQueried() {
        val h = app()
        h.join("#c", "bob")
        h.newSpeech()
        h.vm.sendUserInput("WHERE IS EVERYONE", h.vm.bufKey(h.netId, "#c"))
        h.sent { it == "PRIVMSG #c :WHERE IS EVERYONE" }
        h.waitFor { h.newSpeech().any { "Caps Lock" in it } }

        // Not for a short word in capitals, nor for what a script or button sends.
        h.vm.sendUserInput("OK", h.vm.bufKey(h.netId, "#c"))
        h.vm.sendInput("ALL CAPS FROM A SCRIPT", h.vm.bufKey(h.netId, "#c"))
        h.sent { it == "PRIVMSG #c :ALL CAPS FROM A SCRIPT" }
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.newSpeech().none { "Caps Lock" in it })
    }

    @Test
    fun theCapsLockCheckCanBeSwitchedOff() {
        val h = app { copy(capsLockCheck = false) }
        h.join("#c", "bob")
        h.newSpeech()
        h.vm.sendUserInput("WHERE IS EVERYONE", h.vm.bufKey(h.netId, "#c"))
        h.sent { it == "PRIVMSG #c :WHERE IS EVERYONE" }
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.newSpeech().none { "Caps Lock" in it })
    }

    @Test
    fun aMessageTypedAfterTheConnectionDropsGoesBackInTheBox() {
        val h = app { copy(autoReconnectEnabled = false) }
        h.join("#c", "bob")
        h.server.drop()
        h.waitFor { h.vm.state.value.connections[h.netId]?.connected != true }
        h.vm.openBuffer(h.vm.bufKey(h.netId, "#c"))
        h.vm.sendUserInput("a long thought, typed once", h.vm.bufKey(h.netId, "#c"))
        h.waitFor { h.lines("#c").contains("*** " + h.ctx.getString(R.string.vm_not_connected)) }
        // Not lost: it's back in the message box, to send once connected.
        assertEquals("a long thought, typed once", h.vm.draftStore.get(h.vm.bufKey(h.netId, "#c")).text)
        assertEquals("a long thought, typed once", h.vm.state.value.pendingShareText)
    }
}
