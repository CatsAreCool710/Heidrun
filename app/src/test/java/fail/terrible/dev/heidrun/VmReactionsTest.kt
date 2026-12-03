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

/** Emoji reactions: shown on their message, taken back, and sent with /react. */
class VmReactionsTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.reactionsOn(where: String, msgId: String) =
        buffer(where)?.messages?.lastOrNull { it.msgId == msgId }?.reactions.orEmpty()

    private fun withTags(): VmHarness {
        val h = app(caps = "echo-message message-tags")
        h.join("#c", "me", "bob", "carol")
        h.hear("@msgid=m1 :bob!b@h PRIVMSG #c :hello")
        return h
    }

    @Test
    fun aReactionIsShownOnItsMessageAndCanBeTakenBack() {
        val h = withTags()
        h.hear("@+draft/react=👍;+draft/reply=m1 :carol!c@h TAGMSG #c")
        h.hear("@+draft/react=👍;+draft/reply=m1 :me!u@h TAGMSG #c")
        assertEquals(mapOf("👍" to setOf("carol", "me")), h.reactionsOn("#c", "m1"))
        h.hear("@+draft/unreact=👍;+draft/reply=m1 :carol!c@h TAGMSG #c")
        assertEquals(mapOf("👍" to setOf("me")), h.reactionsOn("#c", "m1"))
        // The older way of taking one back.
        h.hear("@+draft/react-removed=👍;+draft/reply=m1 :me!u@h TAGMSG #c")
        assertEquals(emptyMap<String, Set<String>>(), h.reactionsOn("#c", "m1"))
        // Not a line of its own.
        assertTrue(h.lines("#c").none { "👍" in it })
    }

    @Test
    fun aReactionInAPrivateConversation() {
        val h = withTags()
        h.hear("@msgid=p1 :bob!b@h PRIVMSG me :just us")
        h.hear("@+draft/react=❤️;+draft/reply=p1 :bob!b@h TAGMSG me")
        assertEquals(mapOf("❤️" to setOf("bob")), h.reactionsOn("bob", "p1"))
    }

    @Test
    fun reactSendsItForTheLatestMessage() {
        val h = withTags()
        h.hear(":carol!c@h PRIVMSG #c :no id on this one")
        h.type("/react 👍")
        h.sent { it == "@+draft/react=👍;+draft/reply=m1;+reply=m1 TAGMSG #c" }
        h.type("/unreact 👍")
        h.sent { it.startsWith("@+draft/unreact=👍;") && it.endsWith(";+draft/reply=m1;+reply=m1 TAGMSG #c") }
    }

    @Test
    fun yourReactionIsOnTheMessageAtOnceAndSaidSo() {
        val h = withTags()
        h.look("#c")
        h.newSpeech()
        h.vm.sendReaction("m1", "👍")
        h.sent { it == "@+draft/react=👍;+draft/reply=m1;+reply=m1 TAGMSG #c" }
        h.waitFor { h.reactionsOn("#c", "m1") == mapOf("👍" to setOf("me")) }
        h.waitFor { h.newSpeech().any { "Reacted with 👍" in it } }
        // The server's echo of it changes nothing.
        h.hear(":srv NOTICE me :settled")
        assertEquals(mapOf("👍" to setOf("me")), h.reactionsOn("#c", "m1"))
        h.vm.sendReaction("m1", "👍", remove = true)
        h.waitFor { h.reactionsOn("#c", "m1").isEmpty() }
    }

    @Test
    fun withoutEchoesItsStillOnTheMessage() {
        val h = app(caps = "message-tags")
        h.join("#c", "me", "bob")
        h.hear("@msgid=m1 :bob!b@h PRIVMSG #c :hello")
        h.look("#c")
        h.vm.sendReaction("m1", "🎉")
        h.waitFor { h.reactionsOn("#c", "m1") == mapOf("🎉" to setOf("me")) }
    }

    @Test
    fun aReactionTheServerWouldDropIsntClaimed() {
        val h = app(
            caps = "echo-message message-tags",
            welcome = listOf(":srv 001 me :Welcome", ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ CLIENTTAGDENY=* :are supported", ":srv 376 me :End of MOTD"),
        )
        h.join("#c", "me", "bob")
        // Known ahead, so React isn't offered.
        assertEquals(false, h.vm.state.value.connections[h.netId]?.hasReactionSupport)
        h.hear("@msgid=m1 :bob!b@h PRIVMSG #c :hello")
        h.look("#c")
        h.newSpeech()
        h.vm.sendReaction("m1", "👍")
        h.waitFor { h.newSpeech().any { "doesn't pass reactions on" in it } }
        assertTrue(h.server.pending().none { "TAGMSG" in it })
        assertTrue(h.reactionsOn("#c", "m1").isEmpty())
    }

    @Test
    fun reactionsAreOfferedWhereTheServerLetsTheirTagsThrough() {
        fun offered(deny: String?): Boolean? {
            val isupport = listOfNotNull("CHANTYPES=#", deny?.let { "CLIENTTAGDENY=$it" }).joinToString(" ")
            val h = app(
                caps = "echo-message message-tags",
                welcome = listOf(":srv 001 me :Welcome", ":srv 005 me $isupport :are supported", ":srv 376 me :End of MOTD"),
            )
            h.hear(":srv NOTICE me :settled")
            return h.vm.state.value.connections[h.netId]?.hasReactionSupport.also { h.close() }
        }
        assertEquals(true, offered(null))
        assertEquals(true, offered("*,-draft/react,-reply"))
        assertEquals(false, offered("*,-typing"))
        assertEquals(false, offered("draft/react"))
        // With no tag to say which message, it's on nothing.
        assertEquals(false, offered("*,-draft/react"))
    }

    @Test
    fun aReactionToWhatYouSaidFindsItByTheEchoesId() {
        val h = withTags()
        h.type("I made soup")
        h.sent { it == "PRIVMSG #c :I made soup" }
        // The echo gives the line its msgid.
        h.waitFor { h.buffer("#c")?.messages?.any { it.text == "I made soup" && it.msgId != null } == true }
        val id = h.buffer("#c")!!.messages.last { it.text == "I made soup" }.msgId!!
        h.hear("@+draft/react=😋;+draft/reply=$id :bob!b@h TAGMSG #c")
        assertEquals(mapOf("😋" to setOf("bob")), h.reactionsOn("#c", id))
        assertEquals(1, h.buffer("#c")!!.messages.count { it.text == "I made soup" })
    }

    @Test
    fun withoutMessageTagsItSaysSo() {
        val h = app()
        h.join("#c", "me", "bob")
        h.hear("@msgid=m1 :bob!b@h PRIVMSG #c :hello")
        h.type("/react 👍")
        h.waitFor { h.lines("#c").size >= 2 && h.lines("#c").last().startsWith("***") }
        assertTrue(h.server.pending().none { it.contains("TAGMSG") })
    }
}
