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

/** Messages through the whole app: from the server to the buffer they belong in, and what's unread. */
class VmMessagesTest : VmTest() {
    @Test
    fun aChannelMessageLandsInItsChannel() {
        val h = app()
        h.join("#c", "alice")
        h.hear(":alice!a@h PRIVMSG #c :hello everyone")
        assertTrue(h.lines("#c").toString(), h.lines("#c").any { "hello everyone" in it })
    }

    @Test
    fun aPrivateMessageOpensAConversationWithItsSender() {
        val h = app()
        h.hear(":alice!a@h PRIVMSG me :psst")
        assertTrue(h.lines("alice").toString(), h.lines("alice").any { "psst" in it })
    }

    @Test
    fun aChannelNotInViewCountsUnreadAndMentions() {
        val h = app()
        h.join("#c", "alice")
        h.join("#d", "alice")
        h.look("#d")
        // "Now talking on #c" is unread already, as #c was never opened.
        val before = h.buffer("#c")!!
        h.hear(":alice!a@h PRIVMSG #c :one")
        h.hear(":alice!a@h PRIVMSG #c :me: two")
        assertEquals(h.lines("#c").toString(), before.unread + 2, h.buffer("#c")!!.unread)
        assertEquals(before.highlights + 1, h.buffer("#c")!!.highlights)
    }

    @Test
    fun theChannelInViewStaysRead() {
        val h = app()
        h.join("#c", "alice")
        h.look("#c")
        h.hear(":alice!a@h PRIVMSG #c :seen")
        assertEquals(0, h.buffer("#c")!!.unread)
    }

    @Test
    fun aKickSaysWhoKickedWhom() {
        val h = app()
        h.join("#c", "alice", "bob")
        h.hear(":alice!a@h KICK #c bob :bye")
        assertTrue(h.lines("#c").toString(), h.lines("#c").any { "bob" in it && "alice" in it && "bye" in it })
    }

    @Test
    fun aPersonsNoticeToYouSoundsInTheBufferOnScreen() {
        val h = app { copy(appSoundsEnabled = true) }
        // Not a channel just joined: a notice then is taken for its entry notice, which is quiet.
        h.hear(":carol!c@h PRIVMSG me :hello")
        h.look("carol")
        // The same sound plays at most every quarter of a second, and carol's message played it.
        h.pastTheSoundGap()
        h.clearSounds()
        h.hear(":bob!b@h NOTICE me :ping")
        assertTrue(h.lines("carol").toString(), h.lines("carol").any { "ping" in it })
        assertTrue(h.played(AppSound.PRIVATE))
    }

    @Test
    fun textThatOnlyStartsLikeAgeProtocolIsShown() {
        val h = app()
        h.join("#c", "alice")
        h.hear(":alice!a@h PRIVMSG #c :AGE PM me when you are back")
        h.hear(":alice!a@h PRIVMSG #c :AGE HELLO everyone")
        assertTrue(h.lines("#c").toString(), h.lines("#c").containsAll(listOf("AGE PM me when you are back", "AGE HELLO everyone")))
    }

    @Test
    fun aLineInAgesFormIsShownAsSent() {
        // +AGE was removed: a line from someone still using it is ordinary text.
        val h = app()
        h.join("#c", "alice")
        val sealed = java.util.Base64.getEncoder().encodeToString(ByteArray(48) { it.toByte() })
        val inChannel = listOf("AGE HELLO $sealed", "AGE CHAT #c 0a1b2c3d 0 7 $sealed")
        for (line in inChannel) h.hear(":alice!a@h PRIVMSG #c :$line")
        h.hear(":alice!a@h PRIVMSG me :AGE PM $sealed")
        h.waitFor { h.lines("#c").containsAll(inChannel) }
        h.waitFor { h.lines("alice").contains("AGE PM $sealed") }
    }

    @Test
    fun aLineInAgmsFormIsShownAsSent() {
        // +AGM was removed: a line from someone still using it is ordinary text, unbadged.
        val h = app()
        h.join("#c", "alice")
        val sealed = "+AGM " + java.util.Base64.getEncoder().encodeToString(ByteArray(48) { it.toByte() })
        h.hear(":alice!a@h PRIVMSG #c :$sealed")
        h.hear(":alice!a@h PRIVMSG me :$sealed")
        h.waitFor { h.lines("#c").contains(sealed) && h.lines("alice").contains(sealed) }
        assertTrue(h.buffer("#c")!!.messages.none { it.encryption != null })
    }

    @Test
    fun yourNoticeFromAnotherOfYourClientsSaysWhoItWasTo() {
        val h = app()
        h.join("#c", "alice")
        h.hear(":alice!a@h PRIVMSG me :hi")
        h.waitFor { h.buffer("alice") != null }
        h.look("#c")
        h.hear(":me!u@h NOTICE alice :on my way")
        h.waitFor { h.lines("alice").any { it == "* >alice< on my way" } }
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "on my way" in it })
        // With no conversation open with them, the server buffer, still saying who it was to.
        h.hear(":me!u@h NOTICE carol :hello")
        h.waitFor { h.lines("*server*").any { it == "* >carol< hello" } }
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "hello" in it })
    }

    @Test
    fun aMessageDeletedInAPrivateConversationGoesFromIt() {
        // The server relays the deletion as it was sent: to us, by our own nick.
        val h = app(caps = "message-tags draft/message-redaction")
        h.hear("@msgid=p1 :bob!b@h PRIVMSG me :sent to the wrong person")
        h.waitFor { h.lines("bob").contains("sent to the wrong person") }
        h.hear(":bob!b@h REDACT me p1")
        h.waitFor { h.lines("bob").contains("(message deleted by bob)") }
        assertTrue(h.lines("bob").toString(), h.lines("bob").none { "wrong person" in it })
        assertEquals(null, h.buffer("me"))
    }
}
