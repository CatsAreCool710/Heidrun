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

/** Talking to people: what mentions you, CTCP replies, private conversations, going away, and a nick in use at login. */
class VmConversationTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "*server*") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.message(where: String, text: String): UiMessage? =
        buffer(where)?.messages?.lastOrNull { text in it.text }

    @Test
    fun yourNickMentionsYouAsAWordOnly() {
        val h = app()
        h.join("#c", "me", "bob")
        for (t in listOf("me: hello", "hey me, look", "ask ME", "<me> quoted")) {
            h.hear(":bob!b@h PRIVMSG #c :$t")
            assertTrue(t, h.message("#c", t)?.isMention == true)
        }
        for (t in listOf("meow", "awesome", "time for memes", "some.mess")) {
            h.hear(":bob!b@h PRIVMSG #c :$t")
            assertFalse(t, h.message("#c", t)?.isMention == true)
        }
    }

    @Test
    fun highlightWordsMentionYouToo() {
        val h = app { copy(extraHighlightWords = listOf("pizza")) }
        h.join("#c", "me", "bob")
        h.hear(":bob!b@h PRIVMSG #c :who wants Pizza?")
        assertTrue(h.message("#c", "Pizza")?.isMention == true)
        h.hear(":bob!b@h PRIVMSG #c :pizzas everywhere")
        assertFalse(h.message("#c", "pizzas")?.isMention == true)
    }

    @Test
    fun yourOwnMessagesDontMentionYou() {
        val h = app()
        h.join("#c", "me", "bob")
        h.type("/me says me", "#c")
        h.sent { it.startsWith("PRIVMSG #c") }
        h.hear(":me!u@h PRIVMSG #c :\u0001ACTION says me\u0001")
        h.waitFor { h.message("#c", "says me") != null }
        assertFalse(h.message("#c", "says me")!!.isMention)
    }

    @Test
    fun ctcpVersionAndPingAreAnswered() {
        val h = app(settings = { copy(ctcpRepliesEnabled = true) })
        h.hear(":bob!b@h PRIVMSG me :\u0001VERSION\u0001")
        h.sent { it.startsWith("NOTICE bob :\u0001VERSION ") && it.endsWith("\u0001") }
        // Someone else: one person's queries are rate limited.
        h.hear(":carol!c@h PRIVMSG me :\u0001PING 12345 678\u0001")
        h.sent { it == "NOTICE carol :\u0001PING 12345 678\u0001" }
        // A CTCP query is no private conversation.
        assertEquals(null, h.buffer("bob"))
    }

    @Test
    fun theChannelAPrivateMessageIsAboutIsKeptApartFromItsText() {
        val h = app(caps = "message-tags")
        h.hear("@+draft/channel-context=#c :bob!b@h PRIVMSG me :about that")
        h.waitFor { h.buffer("bob")?.messages?.isNotEmpty() == true }
        val m = h.buffer("bob")!!.messages.single()
        assertEquals("about that", m.text)
        assertEquals("#c", m.channelContext)
        // A context that is no channel name, with a space in it, is none.
        h.hear("@+draft/channel-context=#c\\s<alice>\\sfake :bob!b@h PRIVMSG me :more")
        h.waitFor { h.buffer("bob")?.messages?.size == 2 }
        val m2 = h.buffer("bob")!!.messages.last()
        assertEquals("more", m2.text)
        assertEquals(null, m2.channelContext)
    }

    @Test
    fun yourOwnCtcpRequestComingBackIsNoMessage() {
        // With echo-message, /ctcp's request comes back from the server.
        val h = app(caps = "echo-message")
        h.join("#c", "me", "bob")
        h.type("/ctcp bob version", "#c")
        h.sent { it == "PRIVMSG bob :\u0001VERSION\u0001" }
        h.type("/ctcp #c version", "#c")
        h.sent { it == "PRIVMSG #c :\u0001VERSION\u0001" }
        h.hear(":srv NOTICE me :echoes back")
        // One sent from another of your clients, through a bouncer, says what it was.
        h.hear(":me!u@h PRIVMSG alice :\u0001VERSION\u0001")
        h.waitFor { h.lines("*server*").any { "CTCP VERSION" in it && "alice" in it } }
        assertEquals(null, h.buffer("bob"))
        assertEquals(null, h.buffer("alice"))
        assertTrue(h.vm.state.value.buffers.values.none { b -> b.messages.any { "\u0001" in it.text } })
    }

    @Test
    fun aCtcpReplyIsShown() {
        val h = app()
        h.type("/ctcp bob version")
        h.sent { it == "PRIVMSG bob :\u0001VERSION\u0001" }
        h.hear(":bob!b@h NOTICE me :\u0001VERSION SomeClient 1.0\u0001")
        h.waitFor { h.vm.state.value.buffers.values.any { b -> b.messages.any { "SomeClient 1.0" in it.text } } }
    }

    @Test
    fun aPrivateMessageOpensAConversationNamedAsTheySpellIt() {
        val h = app()
        h.hear(":Bob!b@h PRIVMSG me :hi there")
        h.waitFor { h.vm.state.value.buffers.keys.any { it.endsWith("::Bob") || it.endsWith("::bob") } }
        h.hear(":bob!b@h PRIVMSG me :again")
        // Both in one conversation, whatever the case.
        val convs = h.vm.state.value.buffers.keys.filter { it.substringAfter("::").equals("bob", ignoreCase = true) }
        assertEquals(convs.toString(), 1, convs.size)
        assertTrue(h.vm.state.value.buffers[convs[0]]!!.messages.any { "again" in it.text })
    }

    @Test
    fun goingAwayAndBack() {
        val h = app()
        h.type("/away out to lunch")
        h.sent { it == "AWAY :out to lunch" }
        h.hear(":srv 306 me :You have been marked as being away")
        h.type("/back")
        h.sent { it == "AWAY" }
        h.hear(":srv 305 me :You are no longer marked as being away")
    }

    private fun VmHarness.awayShownTimes(text: String) =
        vm.state.value.buffers.values.sumOf { b -> b.messages.count { text in it.text } }

    @Test
    fun theirAwayMessageIsShownOnceUntilItChanges() {
        val h = app(caps = "echo-message away-notify")
        h.type("/msg bob hello")
        h.sent { it == "PRIVMSG bob :hello" }
        h.hear(":srv 301 me bob :gone fishing")
        h.hear(":srv 301 me bob :gone fishing")
        assertEquals(1, h.awayShownTimes("gone fishing"))
        // Someone else's is their own.
        h.hear(":srv 301 me carol :gone fishing")
        assertEquals(2, h.awayShownTimes("gone fishing"))
        // A new message shows.
        h.hear(":srv 301 me bob :at the lake")
        assertEquals(1, h.awayShownTimes("at the lake"))
        // Back, then away again with the same message: shown again.
        h.hear(":bob!b@h AWAY")
        h.hear(":srv 301 me bob :at the lake")
        assertEquals(2, h.awayShownTimes("at the lake"))
    }

    @Test
    fun aWhoisAlwaysShowsTheirAwayMessage() {
        val h = app()
        h.server.state.user("bob", away = "gone fishing")
        // As sent once with a message to them, then the WHOIS's own.
        h.hear(":srv 301 me bob :gone fishing")
        h.type("/whois bob")
        h.sent { it.startsWith("WHOIS") && "bob" in it }
        h.waitFor { h.awayShownTimes("gone fishing") == 2 }
        h.hear(":srv NOTICE me :settled")
        assertEquals(2, h.awayShownTimes("gone fishing"))
    }

    @Test
    fun withTheSettingOffItsShownEachTime() {
        val h = app { copy(awayMessagesOnce = false) }
        h.hear(":srv 301 me bob :gone fishing")
        h.hear(":srv 301 me bob :gone fishing")
        assertEquals(2, h.awayShownTimes("gone fishing"))
    }

    @Test
    fun aNickInUseAtLoginTriesTheAlternative() {
        val h = app(
            profile = { copy(altNick = "me2") },
            welcome = listOf(":srv 433 * me :Nickname is already in use") + DEFAULT_WELCOME,
        )
        h.sent { it == "NICK me2" }
    }

    @Test
    fun withNoAlternativeANumberIsAdded() {
        val h = app(welcome = listOf(":srv 433 * me :Nickname is already in use") + DEFAULT_WELCOME)
        h.sent { Regex("NICK me_\\d{4}").matches(it) }
    }

    @Test
    fun aNickInUseLaterSaysSoAndKeepsYourNick() {
        val h = app()
        // Someone has it, so the server says it's in use.
        h.server.state.user("taken")
        h.type("/nick taken")
        h.sent { it == "NICK taken" }
        h.waitFor { h.vm.state.value.buffers.values.any { b -> b.messages.any { "taken" in it.text && "NICK" !in it.text } } }
        assertEquals("me", h.vm.state.value.connections[h.netId]?.myNick)
        // No new nick tried behind your back.
        assertTrue(h.server.pending().none { it.startsWith("NICK taken_") || it.startsWith("NICK me_") })
    }
}
