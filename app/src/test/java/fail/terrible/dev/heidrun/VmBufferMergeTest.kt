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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Two conversations that turn out to be with one person are folded into one. */
class VmBufferMergeTest : VmTest() {
    @Test
    fun takingTheNickOfAnOpenConversationFoldsThemTogether() {
        val h = app()
        h.hear(":bob!b@h PRIVMSG me :hi from bob")
        h.hear(":robert!r@h PRIVMSG me :hi from robert")
        h.look("bob")
        h.hear(":bob!b@h NICK robert")
        h.waitFor { h.buffer("bob") == null }
        val lines = h.lines("robert")
        assertTrue(lines.toString(), "hi from bob" in lines && "hi from robert" in lines)
        // Where you were reading, and what you hadn't read there yet.
        assertEquals(h.vm.bufKey(h.netId, "robert"), h.vm.state.value.selectedBuffer)
        assertEquals(1, h.buffer("robert")!!.unread)
    }

    @Test
    fun aConversationFollowsANickChangeInAnotherCase() {
        val h = app()
        h.hear(":bob!b@h PRIVMSG me :hi")
        // The server's casemapping makes Bob and bob one nick.
        h.hear(":Bob!b@h NICK robert")
        h.waitFor { h.buffer("robert") != null }
        assertNull(h.buffer("bob"))
        assertTrue(h.lines("robert").toString(), h.lines("robert").any { "hi" in it })
        // A change of case alone renames it.
        h.hear(":robert!b@h NICK Robert")
        h.waitFor { h.buffer("Robert") != null }
        assertNull(h.buffer("robert"))
    }

    @Test
    fun aDraftIsKeptWhenTheyAreFolded() {
        val h = app()
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.hear(":robert!r@h PRIVMSG me :hi")
        h.hear(":carol!c@h PRIVMSG me :hi")
        h.hear(":dave!d@h PRIVMSG me :hi")
        h.vm.saveDraft(h.vm.bufKey(h.netId, "bob"), "for bob", 7)
        h.vm.saveDraft(h.vm.bufKey(h.netId, "robert"), "for robert", 10)
        h.vm.saveDraft(h.vm.bufKey(h.netId, "dave"), "for dave", 8)
        h.hear(":bob!b@h NICK robert")
        h.hear(":dave!d@h NICK carol")
        h.waitFor { h.buffer("bob") == null && h.buffer("dave") == null }
        // The one kept, if both have one.
        assertEquals("for robert", h.vm.draftFor(h.vm.bufKey(h.netId, "robert")).text)
        assertEquals("for dave", h.vm.draftFor(h.vm.bufKey(h.netId, "carol")).text)
        // Unread in both, unread in the one.
        assertEquals(2, h.buffer("robert")!!.unread)
    }

    @Test
    fun namesTheServersCaseRulesMakeOneAreFoldedTogether() {
        val h = app()
        h.hear(":srv 005 me CASEMAPPING=ascii :are supported by this server")
        h.hear(":a[b!u@h PRIVMSG me :one")
        h.hear(":a{b!u@h PRIVMSG me :two")
        h.hear(":a{b!u@h PRIVMSG me :three")
        // As when a bouncer reconnects to a server with other rules and sends its 005 on.
        h.hear(":srv 005 me CASEMAPPING=rfc1459 :are supported by this server")
        h.hear(":a[b!u@h PRIVMSG me :four")
        // Into the one with more lines, whichever spelling the line came under.
        assertNull(h.buffer("a[b"))
        assertEquals(listOf("one", "two", "three", "four"), h.lines("a{b").filter { it.length < 6 })
    }
}
