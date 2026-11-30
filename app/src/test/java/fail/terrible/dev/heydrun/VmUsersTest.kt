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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who's in each channel, as people join, leave, are kicked, change nick and gain or lose modes; and ignoring them. */
class VmUsersTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "*server*") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.nicks(channel: String): List<String> = vm.state.value.nicklists[vm.bufKey(netId, channel)].orEmpty()
    private fun VmHarness.ignored(): List<String> = vm.state.value.networks.first { it.id == netId }.ignoredNicks
    private fun VmHarness.names(channel: String, vararg people: String) {
        join(channel, *people)
        hear(":srv 366 me $channel :End of /NAMES list.")
        waitFor { nicks(channel).size == people.size }
    }

    @Test
    fun theNamesReplyFillsTheListWithPrefixes() {
        val h = app()
        h.names("#c", "me", "@carol", "+dave", "bob")
        assertEquals(setOf("me", "@carol", "+dave", "bob"), h.nicks("#c").toSet())
    }

    @Test
    fun joiningAndLeavingChangesTheList() {
        val h = app()
        h.names("#c", "me", "bob")
        h.hear(":alice!a@h JOIN #c")
        h.waitFor { "alice" in h.nicks("#c") }
        h.hear(":bob!b@h PART #c :bye")
        h.waitFor { "bob" !in h.nicks("#c") }
        h.hear(":alice!a@h QUIT :gone")
        h.waitFor { "alice" !in h.nicks("#c") }
        assertEquals(listOf("me"), h.nicks("#c"))
    }

    @Test
    fun aQuitLeavesEveryChannelTheyWereIn() {
        val h = app()
        h.names("#a", "me", "bob")
        h.names("#b", "me", "bob", "carol")
        h.hear(":bob!b@h QUIT :gone")
        h.waitFor { "bob" !in h.nicks("#a") && "bob" !in h.nicks("#b") }
        assertTrue(h.nicks("#b").contains("carol"))
        // Said in each channel they were in, and nowhere else.
        assertTrue(h.lines("#a").toString(), h.lines("#a").any { "bob" in it && "gone" in it })
        assertTrue(h.lines("#b").toString(), h.lines("#b").any { "bob" in it && "gone" in it })
    }

    @Test
    fun aNickChangeKeepsTheirPrefixAndMovesTheirQuery() {
        val h = app()
        h.names("#c", "me", "@bob", "carol")
        h.hear(":bob!b@h PRIVMSG me :hi there")
        h.waitFor { h.buffer("bob") != null }
        h.hear(":bob!b@h NICK :robert")
        h.waitFor { "@robert" in h.nicks("#c") }
        assertFalse(h.nicks("#c").toString(), h.nicks("#c").any { it.trimStart('@', '+') == "bob" })
        assertTrue(h.lines("#c").toString(), h.lines("#c").any { "bob" in it && "robert" in it })
        // Their private conversation follows them.
        h.waitFor { h.buffer("robert") != null }
        assertTrue(h.lines("robert").toString(), h.lines("robert").any { "hi there" in it })
        assertNull(h.buffer("bob"))
    }

    @Test
    fun aCaseOnlyNickChangeIsKept() {
        val h = app()
        h.names("#c", "me", "bob")
        h.hear(":bob!b@h NICK :Bob")
        h.waitFor { "Bob" in h.nicks("#c") }
        assertEquals(listOf("Bob", "me").sorted(), h.nicks("#c").sorted())
    }

    @Test
    fun ourOwnNickChangeIsFollowed() {
        val h = app()
        h.names("#c", "me", "bob")
        h.hear(":me!u@h NICK :newme")
        h.waitFor { "newme" in h.nicks("#c") }
        h.waitFor { h.vm.state.value.connections[h.netId]?.myNick == "newme" }
        assertFalse("me" in h.nicks("#c"))
    }

    @Test
    fun modesGiveAndTakePrefixes() {
        val h = app()
        h.names("#c", "me", "bob", "carol")
        h.hear(":op!o@h MODE #c +o bob")
        h.waitFor { "@bob" in h.nicks("#c") }
        h.hear(":op!o@h MODE #c +v-o carol bob")
        h.waitFor { "+carol" in h.nicks("#c") && "bob" in h.nicks("#c") }
        h.hear(":op!o@h MODE #c +ov bob bob")
        h.waitFor { h.nicks("#c").any { it.trimStart('@', '+') == "bob" && it.startsWith("@") } }
        // With voice kept behind op: taking op leaves voice showing.
        h.hear(":op!o@h MODE #c -o bob")
        h.waitFor { "+bob" in h.nicks("#c") }
    }

    @Test
    fun aKickRemovesThemAndSaysWhy() {
        val h = app()
        h.names("#c", "me", "bob")
        h.hear(":op!o@h KICK #c bob :be nice")
        h.waitFor { "bob" !in h.nicks("#c") }
        assertTrue(h.lines("#c").toString(), h.lines("#c").any { "bob" in it && "be nice" in it })
    }

    @Test
    fun beingKickedLeavesTheChannelOut() {
        val h = app()
        h.names("#c", "me", "bob")
        h.hear(":op!o@h KICK #c me :out")
        h.waitFor { h.lines("#c").any { "out" in it } }
        h.waitFor { h.nicks("#c").isEmpty() }
    }

    @Test
    fun partingClearsTheList() {
        val h = app()
        h.names("#c", "me", "bob")
        h.hear(":me!u@h PART #c")
        h.waitFor { h.nicks("#c").isEmpty() }
        // Someone who was in it leaving IRC isn't said there: you weren't.
        h.hear(":bob!b@h QUIT :gone")
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "gone" in it })
    }

    @Test
    fun ignoringSomeoneHidesTheirMessagesUntilUnignored() {
        val h = app()
        h.names("#c", "me", "bob", "carol")
        h.type("/ignore bob")
        h.waitFor { h.ignored() == listOf("bob") }
        h.hear(":bob!b@h PRIVMSG #c :spam spam")
        h.hear(":carol!c@h PRIVMSG #c :hello")
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "spam spam" in it })
        assertTrue(h.lines("#c").any { "hello" in it })
        h.hear(":bob!b@h PRIVMSG me :let me in")
        assertNull(h.buffer("bob"))
        h.type("/unignore bob")
        h.waitFor { h.ignored().isEmpty() }
        h.hear(":bob!b@h PRIVMSG #c :back again")
        assertTrue(h.lines("#c").any { "back again" in it })
    }

    @Test
    fun ignoreIsntFooledByCase() {
        val h = app()
        h.names("#c", "me", "bob")
        h.type("/ignore BOB")
        h.waitFor { h.ignored().size == 1 }
        h.hear(":bob!b@h PRIVMSG #c :sneaky")
        h.hear(":Bob!b@h PRIVMSG #c :sneakier")
        assertTrue(h.lines("#c").toString(), h.lines("#c").none { "sneak" in it })
    }
}
