/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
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
}
