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
 * The app against the test server as a network: joining, kicking, changing nick, the topic and
 * quitting, with the server answering each as Ergo and Solanum do.
 */
class VmNetworkTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "*server*") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.nicks(ch: String) = vm.state.value.nicklists[vm.bufKey(netId, ch)].orEmpty()
    private fun VmHarness.said(where: String, text: String) = waitFor { lines(where).any { text in it } }

    @Test
    fun joiningAChannelShowsItsTopicAndWhosThere() {
        val h = app()
        h.server.state.channel("#c", "@alice", "bob", topic = "Welcome all")
        h.type("/join #c")
        h.waitFor { h.buffer("#c")?.topic == "Welcome all" }
        h.waitFor { h.nicks("#c").size == 3 }
        assertTrue(h.nicks("#c").toString(), "@alice" in h.nicks("#c") && "bob" in h.nicks("#c") && "me" in h.nicks("#c"))
    }

    @Test
    fun kickingWithoutOpsIsRefused() {
        val h = app()
        h.server.state.channel("#c", "@alice", "bob")
        h.type("/join #c")
        h.waitFor { h.nicks("#c").size == 3 }
        h.type("/kick bob", "#c")
        // Said where it was asked, as the server sent it.
        h.said("#c", "#c You're not channel operator")
        assertTrue("bob" in h.nicks("#c"))
    }

    /** In #c, where alice has ops and you don't, and #d, looking at #d. */
    private fun inTwo(settings: UiSettings.() -> UiSettings = { this }): VmHarness {
        val h = app(settings = settings)
        h.server.state.channel("#c", "@alice", "bob")
        h.type("/join #c")
        h.waitFor { h.nicks("#c").size == 3 }
        h.type("/join #d")
        h.waitFor { "@me" in h.nicks("#d") }
        h.look("#d")
        h.newSpeech()
        return h
    }

    private fun VmHarness.opBob() {
        type("/mode #c +o bob", "#d")
        said("*server*", "#c You're not channel operator")
        hear(":srv NOTICE me :settled")
    }

    private fun VmHarness.has(where: String, text: String) = lines(where).count { text in it }

    @Test
    fun aChannelErrorIsWhereYouAreAndInTheChannelByDefault() {
        val h = inTwo()
        h.opBob()
        assertEquals(1, h.has("#c", "You're not channel operator"))
        assertEquals(1, h.has("#d", "You're not channel operator"))
        // Read once, where you are.
        assertEquals(1, h.newSpeech().count { "You're not channel operator" in it })
    }

    @Test
    fun aChannelErrorCanBeInTheChannelOnly() {
        val h = inTwo { copy(channelErrorsShown = ShownWhere.CHANNEL) }
        h.opBob()
        assertEquals(1, h.has("#c", "You're not channel operator"))
        assertEquals(0, h.has("#d", "You're not channel operator"))
    }

    @Test
    fun aChannelErrorCanBeInTheServerBufferOnly() {
        val h = inTwo { copy(channelErrorsShown = ShownWhere.SERVER) }
        h.opBob()
        assertEquals(0, h.has("#c", "You're not channel operator"))
        assertEquals(0, h.has("#d", "You're not channel operator"))
    }

    @Test
    fun anErrorIsWhereYouAreByDefaultOrOnlyInTheServerBuffer() {
        val h = inTwo()
        h.hear(":srv 421 me FROB :Unknown command")
        assertEquals(1, h.has("#d", "FROB Unknown command"))
        assertEquals(1, h.has("*server*", "FROB Unknown command"))
        assertEquals(0, h.has("#c", "FROB Unknown command"))

        val s = inTwo { copy(errorsShown = ShownWhere.SERVER) }
        s.hear(":srv 421 me FROB :Unknown command")
        assertEquals(0, s.has("#d", "FROB Unknown command"))
    }

    @Test
    fun aRefusalAboutAChannelYouHaventOpenIsInTheServerBuffer() {
        val h = app()
        h.server.state.channel("#elsewhere", "@alice")
        h.type("/topic #elsewhere hello")
        h.said("*server*", "#elsewhere You're not channel operator")
        assertEquals(null, h.buffer("#elsewhere"))
    }

    @Test
    fun theFirstInHasOpsAndCanKick() {
        val h = app()
        h.type("/join #new")
        h.waitFor { "@me" in h.nicks("#new") }
        h.hear(":bob!b@h JOIN #new")
        h.waitFor { "bob" in h.nicks("#new") }
        h.type("/kick bob behave", "#new")
        h.sent { it.startsWith("KICK #new bob") }
        h.waitFor { "bob" !in h.nicks("#new") }
    }

    @Test
    fun changingNick() {
        val h = app()
        h.type("/nick other")
        h.waitFor { h.vm.state.value.connections[h.netId]?.myNick == "other" }
        // What's said from now on comes back from the new nick.
        h.join("#c", "bob")
        h.type("hello", "#c")
        h.waitFor { h.buffer("#c")?.messages.orEmpty().any { it.from == "other" && it.text == "hello" } }
    }

    @Test
    fun anOperatorSetsTheTopic() {
        val h = app()
        h.type("/join #t")
        h.waitFor { "@me" in h.nicks("#t") }
        h.type("/topic #t A new day", "#t")
        h.waitFor { h.buffer("#t")?.topic == "A new day" }
    }

    @Test
    fun quittingClosesTheConnectionForGood() {
        val h = app()
        h.type("/quit see you")
        h.sent { it == "QUIT :see you" }
        h.waitFor { h.vm.state.value.connections[h.netId]?.connected != true }
        val until = System.currentTimeMillis() + 1500
        h.waitFor(4000) { System.currentTimeMillis() > until }
        assertEquals(1, h.server.connections)
    }

    @Test
    fun aReasonTypedAfterQuitIsSentAsTyped() {
        val h = app(settings = { copy(quitMessage = "bye from \$N") })
        h.type("/quit off to bed, \$N")
        h.sent { it.startsWith("QUIT") }
        assertTrue(h.server.pending().toString(), "QUIT :off to bed, \$N" in h.server.pending())
    }

    @Test
    fun theDefaultQuitMessageHasItsVariablesFilledIn() {
        val h = app(settings = { copy(quitMessage = "bye from \$N") })
        h.type("/quit")
        h.sent { it.startsWith("QUIT") }
        assertTrue(h.server.pending().toString(), "QUIT :bye from me" in h.server.pending())
    }

    @Test
    fun whoSaysWhosAway() {
        val h = app()
        h.server.state.user("alice", away = "lunch")
        h.server.state.channel("#c", "@alice", "bob")
        h.type("/join #c")
        h.waitFor { h.nicks("#c").size == 3 }
        h.type("/who #c", "#c")
        h.sent { it.startsWith("WHO #c") }
        h.waitFor { "alice" in h.vm.state.value.connections[h.netId]?.awayNicks.orEmpty() }
        assertFalse("bob" in h.vm.state.value.connections[h.netId]?.awayNicks.orEmpty())
    }
}
