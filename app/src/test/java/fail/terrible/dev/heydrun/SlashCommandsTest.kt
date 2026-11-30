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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** What each slash command the client runs sends to the server. */
class SlashCommandsTest {
    private val harnesses = mutableListOf<IrcTestHarness>()

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    private fun client() = IrcTestHarness("echo-message").also { harnesses += it }

    /** Runs `/[line]` from [buffer] and gives the next line the server receives, past registration's. */
    private fun IrcTestHarness.sends(line: String, buffer: String = "#c"): String {
        run { client.handleSlashCommand(line, buffer) }
        return server.expect { got -> REGISTERING.none { got.startsWith(it) } }
    }

    private companion object {
        val REGISTERING = listOf("NICK ", "USER ", "CAP ", "PONG ")
    }

    @Test
    fun joiningAndLeaving() {
        val h = client()
        assertEquals("JOIN #a", h.sends("join #a"))
        assertEquals("JOIN #a key", h.sends("join #a key"))
        assertEquals("PART #c :bye now", h.sends("part bye now"))
        assertEquals("PART #b :later", h.sends("part #b later"))
    }

    @Test
    fun messagesAndServiceShorthands() {
        val h = client()
        assertEquals("PRIVMSG bob :hello there", h.sends("msg bob hello there"))
        assertEquals("NOTICE bob :heads up", h.sends("notice bob heads up"))
        assertEquals("PRIVMSG NickServ :IDENTIFY pw", h.sends("ns IDENTIFY pw"))
        assertEquals("PRIVMSG ChanServ :OP #c", h.sends("cs OP #c"))
        assertEquals("PRIVMSG *status :ListNetworks", h.sends("znc ListNetworks"))
        assertEquals("PRIVMSG BouncerServ :network status", h.sends("bnc network status"))
    }

    @Test
    fun topicsKicksAndModes() {
        val h = client()
        assertEquals("TOPIC #c", h.sends("topic"))
        assertEquals("TOPIC #c :new topic", h.sends("topic new topic"))
        assertEquals("TOPIC #other :theirs", h.sends("topic #other theirs"))
        assertEquals("KICK #c bob", h.sends("kick bob"))
        assertEquals("KICK #c bob :be nice", h.sends("kick bob be nice"))
        assertEquals("KICK #d bob :elsewhere", h.sends("kick #d bob elsewhere"))
        assertEquals("MODE #c +o bob", h.sends("op bob"))
        assertEquals("MODE #c -v bob", h.sends("devoice bob"))
        assertEquals("INVITE bob #c", h.sends("invite bob"))
    }

    @Test
    fun aBanUsesTheHostWeKnow() {
        val h = client()
        h.server.send(":bob!user@host.example JOIN #c")
        h.await<IrcEvent.Joined> { it.nick == "bob" }
        assertEquals("MODE #c +b *!*@host.example", h.sends("ban bob"))
        assertEquals("MODE #c +b bob!*@*", h.sends("ban bob nick"))
        assertEquals("MODE #c +b *!*@raw.mask", h.sends("ban *!*@raw.mask"))
        assertEquals("MODE #c -b bob!*@*", h.sends("unban bob"))
    }

    @Test
    fun awayAndBack() {
        val h = client()
        assertEquals("AWAY :lunch", h.sends("away lunch"))
        assertEquals("AWAY", h.sends("back"))
    }

    @Test
    fun serverLinesTakeTheirReasonWithSpaces() {
        val h = client()
        assertEquals("GLINE *!*@bad.host 1d :no spam please", h.sends("gline *!*@bad.host 1d no spam please"))
        assertEquals("KILL bob :go away", h.sends("kill bob go away"))
        assertEquals("WALLOPS :hello opers", h.sends("wallops hello opers"))
    }

    @Test
    fun ctcpUppercasesOnlyTheCommand() {
        val h = client()
        assertEquals("PRIVMSG bob :\u0001TIME\u0001", h.sends("ctcp bob time"))
        assertEquals("PRIVMSG bob :\u0001CUSTOM Some Args\u0001", h.sends("ctcp bob custom Some Args"))
    }

    // ---- what's typed is sent as typed ----

    @Test
    fun spacesInAMessageAreKept() {
        val h = client()
        assertEquals("PRIVMSG bob :a   b", h.sends("msg bob a   b"))
        assertEquals("NOTICE bob :x   y", h.sends("notice bob x   y"))
    }

    @Test
    fun aRawLineIsSentAsTyped() {
        val h = client()
        assertEquals("PRIVMSG #c :two  spaces", h.sends("raw PRIVMSG #c :two  spaces"))
    }

    @Test
    fun aPasswordWithSpacesIsSentAsTyped() {
        val h = client()
        assertEquals("OPER admin pass  word", h.sends("oper admin pass  word"))
    }

    @Test
    fun aTopicOrAwayMessageKeepsItsSpacing() {
        val h = client()
        assertEquals("TOPIC #c :rules:  be  kind", h.sends("topic rules:  be  kind"))
        assertEquals("AWAY :back  in  5", h.sends("away back  in  5"))
        assertEquals("KICK #c bob :too   loud", h.sends("kick bob too   loud"))
    }
}
