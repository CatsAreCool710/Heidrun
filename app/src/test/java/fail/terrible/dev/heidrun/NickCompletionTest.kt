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

import fail.terrible.dev.heidrun.ui.NickCycle
import fail.terrible.dev.heidrun.ui.completeNickIn
import fail.terrible.dev.heidrun.ui.mentionQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Tab completing nicks in the message box, as a physical keyboard's Tab and Shift+Tab do, and @ mention hints. */
class NickCompletionTest {
    private val nicks = listOf("@Bob", "+bobby", "alice", "carol", "Bob")

    private fun tab(text: String, cursor: Int = text.length, previous: NickCycle? = null, backwards: Boolean = false) =
        completeNickIn(text, cursor, collapsed = true, nicks = nicks, previous = previous, backwards = backwards)

    @Test
    fun atTheStartItAddsAColon() {
        val c = tab("bo")!!
        assertEquals("Bob: ", c.text)
        assertEquals(5, c.cursor)
    }

    @Test
    fun elsewhereASpaceAndTheRestOfTheLineKept() {
        val c = tab("thanks al and more", cursor = 9)!!
        assertEquals("thanks alice  and more", c.text)
        assertEquals(13, c.cursor)
    }

    @Test
    fun tabAgainCyclesAndShiftTabGoesBack() {
        val first = tab("bo")!!
        assertEquals(listOf("Bob", "bobby"), first.matches)
        val second = tab(first.text, first.cursor, previous = first)!!
        assertEquals("bobby: ", second.text)
        val third = tab(second.text, second.cursor, previous = second)!!
        assertEquals("Bob: ", third.text)
        val back = tab(third.text, third.cursor, previous = third, backwards = true)!!
        assertEquals("bobby: ", back.text)
    }

    @Test
    fun anEditInBetweenStartsAfresh() {
        val first = tab("bo")!!
        // The field changed: completing "Bob: c" now is "carol", not the next Bob.
        val fresh = tab(first.text + "c", previous = first)!!
        assertEquals("Bob: carol ", fresh.text)
    }

    @Test
    fun anAtBeforeTheWordIsKept() {
        assertEquals("hi @carol ", tab("hi @ca")!!.text)
        assertEquals("@alice: ", tab("@al")!!.text)
    }

    @Test
    fun statusPrefixesAndCaseArentInTheWayAndEachNickIsOnce() {
        assertEquals(listOf("Bob", "bobby"), tab("BO")!!.matches)
    }

    @Test
    fun nothingToComplete() {
        assertNull(tab("zed"))
        assertNull(tab("hello "))
        assertNull(tab(""))
        assertNull(tab("@"))
        assertNull(completeNickIn("bo", 2, collapsed = false, nicks = nicks, previous = null, backwards = false))
        assertNull(completeNickIn("bo", 2, collapsed = true, nicks = emptyList(), previous = null, backwards = false))
    }

    @Test
    fun aMentionIsWhatFollowsAnAtStartingAWord() {
        assertEquals("ca", mentionQuery("hi @ca"))
        assertEquals("bob", mentionQuery("@bob"))
        assertEquals("x", mentionQuery("(@x"))
    }

    @Test
    fun anEmailAddressOrAFinishedMentionIsnt() {
        assertNull(mentionQuery("mail me@example.org"))
        assertNull(mentionQuery("a.b@c"))
        assertNull(mentionQuery("hi @carol and"))
        assertNull(mentionQuery("hi @"))
        assertNull(mentionQuery("no at here"))
    }
}
