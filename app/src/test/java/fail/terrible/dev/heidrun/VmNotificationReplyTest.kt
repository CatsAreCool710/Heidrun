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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A reply typed into a notification: sent to its conversation without opening it, as a reply
 * where the server has them and otherwise naming or quoting what it answers.
 */
class VmNotificationReplyTest : VmTest() {
    private fun VmHarness.reply(buffer: String, text: String, from: String = "bob", original: String = "what's up?", msgId: String? = null) =
        vm.sendToBuffer(netId, buffer, text, from = from, originalText = original, msgId = msgId)

    /** What the app sent to [target], once [n] lines have gone. */
    private fun VmHarness.sentTo(target: String, n: Int = 1): List<String> {
        waitFor { server.pending().count { " PRIVMSG $target :" in " $it" } >= n }
        return server.pending().filter { " PRIVMSG $target :" in " $it" }
    }

    @Test
    fun inAChannelItNamesWhoItAnswers() {
        val h = app()
        h.join("#c", "bob")
        h.reply("#c", "fine, you?")
        assertEquals(listOf("PRIVMSG #c :bob: fine, you?"), h.sentTo("#c"))
        h.waitFor { h.lines("#c").contains("bob: fine, you?") }
    }

    @Test
    fun aReplyStartingWithAWordLikeTheirNickStillNamesThem() {
        val h = app()
        h.join("#c", "bob")
        h.reply("#c", "Bobby said hi")
        assertEquals(listOf("PRIVMSG #c :bob: Bobby said hi"), h.sentTo("#c"))
        val q = app(settings = { copy(replyQuoteUntagged = true) })
        q.join("#c", "bob")
        q.reply("#c", "Bobby said hi", original = "")
        assertEquals(listOf("PRIVMSG #c :bob: Bobby said hi"), q.sentTo("#c"))
    }

    @Test
    fun aReplyStartedWithTheirNickIsntNamedTwice() {
        val h = app()
        h.join("#c", "bob")
        h.reply("#c", "Bob: fine, you?")
        assertEquals(listOf("PRIVMSG #c :Bob: fine, you?"), h.sentTo("#c"))
        // Nor with the quote setting on and no quote to give.
        val q = app(settings = { copy(replyQuoteUntagged = true) })
        q.join("#c", "bob")
        q.reply("#c", "bob: sure", original = "")
        assertEquals(listOf("PRIVMSG #c :bob: sure"), q.sentTo("#c"))
    }

    @Test
    fun withRepliesItsTaggedAsOne() {
        val h = app(caps = "echo-message message-tags")
        h.join("#c", "bob")
        h.reply("#c", "fine, you?", msgId = "m1")
        val line = h.sentTo("#c").single()
        assertTrue(line, line.startsWith("@") && "+draft/reply=m1" in line && line.endsWith("PRIVMSG #c :bob: fine, you?"))
        h.waitFor { h.buffer("#c")!!.messages.any { it.text == "bob: fine, you?" && it.replyToMsgId == "m1" } }
    }

    @Test
    fun quotedWhereTheSettingSaysAndThereAreNoReplies() {
        val h = app(settings = { copy(replyQuoteUntagged = true) })
        h.join("#c", "bob")
        h.reply("#c", "yes", original = "x".repeat(70))
        assertEquals(listOf("PRIVMSG #c :bob: (${"x".repeat(60)}…) - yes"), h.sentTo("#c"))
        h.reply("bob", "sure", original = "coming?")
        assertEquals(listOf("PRIVMSG bob :(coming?) - sure"), h.sentTo("bob"))
    }

    @Test
    fun aPrivateReplyIsJustTheText() {
        val h = app()
        h.hear(":bob!b@host PRIVMSG me :hi")
        h.reply("bob", "hello")
        assertEquals(listOf("PRIVMSG bob :hello"), h.sentTo("bob"))
    }

    @Test
    fun aReplyOnTwoLinesIsSentAndShownOnceAsOne() {
        val h = app()
        h.hear(":bob!b@host PRIVMSG me :hi")
        h.reply("bob", "one\ntwo")
        assertEquals(listOf("PRIVMSG bob :one two"), h.sentTo("bob"))
        // The server's echo is taken as this line, not shown again.
        h.hear(":srv NOTICE me :after the echo")
        val mine = h.buffer("bob")!!.messages.filter { it.from == "me" }.map { it.text }
        assertEquals(listOf("one two"), mine)
    }

    @Test
    fun itDoesntChangeTheConversationOnScreen() {
        val h = app()
        h.join("#c", "bob")
        h.join("#other")
        h.look("#other")
        h.reply("#c", "fine")
        h.sentTo("#c")
        assertEquals(h.vm.bufKey(h.netId, "#other"), h.vm.state.value.selectedBuffer)
    }

    @Test
    fun aReplyBeforeSettingsAreReadIsntHeldForTheTerms() {
        // Heidrun just started for the reply: whether the terms were agreed to isn't known yet,
        // so that isn't the reason given; not being connected is.
        assertFalse(NotificationReplyReceiver.termsBlockReply(settingsLoaded = false, termsAccepted = false))
        assertTrue(NotificationReplyReceiver.termsBlockReply(settingsLoaded = true, termsAccepted = false))
        assertFalse(NotificationReplyReceiver.termsBlockReply(settingsLoaded = true, termsAccepted = true))
    }

    @Test
    fun aReplyAfterTheConnectionDropsIsntShownAsSentAndGoesBackInTheBox() {
        val h = app { copy(autoReconnectEnabled = false) }
        h.join("#c", "bob")
        h.server.drop()
        h.waitFor { h.vm.state.value.connections[h.netId]?.connected != true }
        h.reply("#c", "are you there?")
        val notConnected = "*** " + h.ctx.getString(R.string.vm_not_connected)
        h.waitFor { h.lines("#c").contains(notConnected) || h.lines("#c").any { "are you there?" in it } }
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "are you there?" in it })
        h.waitFor { h.lines("#c").contains(notConnected) }
        assertEquals("are you there?", h.vm.draftStore.get(h.vm.bufKey(h.netId, "#c")).text)
    }
}
