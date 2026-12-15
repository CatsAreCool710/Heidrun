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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        // Unbanning lifts the mask the ban would have set.
        assertEquals("MODE #c -b *!*@host.example", h.sends("unban bob"))
        assertEquals("MODE #c -b bob!*@*", h.sends("unban bob nick"))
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

    /** What `/[line]` from [buffer] says back as a notice, and that nothing went to the server. */
    private fun IrcTestHarness.notes(line: String, buffer: String = "#c"): String {
        sync("before $line")
        val before = events.size
        run { client.handleSlashCommand(line, buffer) }
        sync("after $line")
        assertTrue(line, server.pending().none { got -> REGISTERING.none { got.startsWith(it) } })
        // Commands' notes come on their own channel, not in order with the server's lines: waited for.
        var text: String? = null
        waitFor { text = events.drop(before).filterIsInstance<IrcEvent.Notice>().firstOrNull { it.from == "*" }?.text; text != null }
        return text!!
    }

    /** What `/[line]` says back as a server line, and that nothing went to the server. */
    private fun IrcTestHarness.says(line: String, buffer: String = "#c"): String {
        sync("before $line")
        val before = events.size
        run { client.handleSlashCommand(line, buffer) }
        sync("after $line")
        assertTrue(line, server.pending().none { got -> REGISTERING.none { got.startsWith(it) } })
        return events.drop(before).filterIsInstance<IrcEvent.ServerText>().first().text
    }

    /** Has the server say it supports [tokens], as its 005 does. */
    private fun IrcTestHarness.supports(tokens: String) {
        server.send(":srv 005 me $tokens :are supported")
        sync("005 $tokens")
    }

    @Test
    fun eachServiceShorthandReachesItsService() {
        val h = client()
        for ((cmd, nick) in listOf(
            "as" to "AuthServ", "x3" to "X3", "hs" to "HostServ", "ms" to "MemoServ", "bs" to "BotServ",
            "bitlbee" to "root", "playback" to "*playback", "cp" to "*controlpanel", "controlpanel" to "*controlpanel",
        )) {
            assertEquals("PRIVMSG $nick :help  me", h.sends("$cmd help  me"))
        }
    }

    @Test
    fun serverQueriesTakeTheirArgument() {
        val h = client()
        assertEquals("LIST", h.sends("list"))
        assertEquals("LIST >50", h.sends("list >50"))
        assertEquals("MOTD", h.sends("motd"))
        assertEquals("MOTD other.srv", h.sends("motd other.srv"))
        assertEquals("TIME", h.sends("time"))
        assertEquals("TIME other.srv", h.sends("time other.srv"))
        assertEquals("ADMIN", h.sends("admin"))
        assertEquals("INFO", h.sends("info"))
        assertEquals("VERSION", h.sends("version"))
        assertEquals("PRIVMSG bob :\u0001VERSION\u0001", h.sends("version bob"))
    }

    @Test
    fun ctcpQueriesAndReplies() {
        val h = client()
        assertEquals("PRIVMSG bob :\u0001FINGER\u0001", h.sends("finger bob"))
        assertEquals("PRIVMSG bob :\u0001USERINFO\u0001", h.sends("userinfo bob"))
        assertEquals("PRIVMSG bob :\u0001CLIENTINFO\u0001", h.sends("clientinfo bob"))
        assertTrue(Regex("PRIVMSG bob :\u0001PING \\d+\u0001").matches(h.sends("ping bob")))
        assertTrue(Regex("PRIVMSG bob :\u0001PING \\d+\u0001").matches(h.sends("ctcp bob ping")))
        assertEquals("NOTICE bob :\u0001VERSION Mine  1.0\u0001", h.sends("nctcp bob version Mine  1.0"))
    }

    @Test
    fun forcedJoinsAndPartsTakeEitherOrder() {
        val h = client()
        assertEquals("SAJOIN bob #x", h.sends("sajoin bob #x"))
        assertEquals("SAJOIN bob #x", h.sends("sajoin #x bob"))
        assertEquals("SAPART bob #x", h.sends("sapart bob #x"))
        assertEquals("SAPART bob #x :go  now", h.sends("sapart #x bob go  now"))
    }

    @Test
    fun cycleLeavesAndJoinsAgain() {
        val h = client()
        assertEquals("PART #c :Rejoining", h.sends("cycle"))
        assertEquals("JOIN #c", h.server.expect { true })
        assertEquals("PART #d :Rejoining", h.sends("cycle #d key"))
        assertEquals("JOIN #d key", h.server.expect { true })
    }

    @Test
    fun aServerLineWithoutAReason() {
        val h = client()
        assertEquals("GLINE *!*@bad.host", h.sends("gline *!*@bad.host"))
        assertEquals("ZLINE 203.0.113.0/24 2h", h.sends("zline 203.0.113.0/24 2h"))
        assertEquals("KILL bob", h.sends("kill bob"))
    }

    @Test
    fun unmuteTakesOffTheQuietWhereTheServerHasOne() {
        val h = client()
        // No way to mute here, so none to take off: no ban is lifted in its place.
        h.run { h.client.handleSlashCommand("unmute bob", "#c") }
        h.await<IrcEvent.Error> { it.message == "s${R.string.core_no_mute}" }
        assertTrue(h.server.pending().none { it.startsWith("MODE") })
        h.supports("CHANMODES=bIeq,k,l,imnpst")
        h.server.send(":bob!user@host.example JOIN #c")
        h.await<IrcEvent.Joined> { it.nick == "bob" }
        assertEquals("MODE #c -q *!*@host.example", h.sends("unquiet bob"))
        assertEquals("MODE #c -q bob!*@*", h.sends("unmute bob n"))
        assertEquals("MODE #d -q *!*@x.example", h.sends("unmute #d *!*@x.example"))
        // Where +q is the owner, the quiet extban is taken off.
        val unreal = client()
        unreal.supports("CHANMODES=beI,fkL,lFH,cdimnprstz PREFIX=(qaohv)~&@%+ EXTBAN=~,aqT")
        assertEquals("MODE #d -b ~q:*!*@x.example", unreal.sends("unmute #d *!*@x.example"))
    }

    @Test
    fun aMessageToEveryChannel() {
        val h = client()
        h.server.send(":me!u@h JOIN #a")
        h.server.send(":me!u@h JOIN #b")
        h.sync("joined")
        fun twoSent() = setOf(h.server.expect { it.startsWith("PRIVMSG") }, h.server.expect { it.startsWith("PRIVMSG") })
        h.run { h.client.handleSlashCommand("amsg hi  all", "#a") }
        assertEquals(setOf("PRIVMSG #a :hi  all", "PRIVMSG #b :hi  all"), twoSent())
        h.run { h.client.handleSlashCommand("ame waves  twice", "#a") }
        assertEquals(setOf("PRIVMSG #a :\u0001ACTION waves  twice\u0001", "PRIVMSG #b :\u0001ACTION waves  twice\u0001"), twoSent())
    }

    @Test
    fun aTopicTooLongForTheServerSaysItsEndWasCut() {
        val h = client()
        h.server.send(":srv 005 me TOPICLEN=10 :are supported by this server")
        h.sync("isupport")
        val before = h.events.size
        assertEquals("TOPIC #c :a topic fa", h.sends("topic a topic far too long"))
        h.waitFor { h.events.drop(before).filterIsInstance<IrcEvent.Notice>().any { it.from == "*" && it.text == "s${R.string.core_topic_shortened}" } }
    }

    @Test
    fun withoutWhatItNeedsACommandSaysHowToUseIt() {
        val h = client()
        assertEquals("s${R.string.core_usage_msg}", h.notes("msg bob"))
        assertEquals("s${R.string.core_usage_query}", h.notes("query"))
        assertEquals("s${R.string.core_usage_notice}", h.notes("notice"))
        assertEquals("s${R.string.core_usage_invite}", h.notes("invite"))
        assertEquals("s${R.string.core_invite_needs_channel}", h.notes("invite bob", buffer = "*server*"))
        assertEquals("s${R.string.core_usage_kill}", h.notes("kill"))
        assertEquals("s${R.string.core_no_text_to_send}", h.notes("amsg"))
        assertEquals("s${R.string.core_no_text_to_send}", h.notes("ame"))
        assertEquals("s${R.string.core_usage_knock}", h.says("knock"))
        assertEquals("s${R.string.core_usage_setname}", h.says("setname"))
    }

    @Test
    fun knockOnlyWhereTheServerHasIt() {
        val h = client()
        assertEquals("s${R.string.core_no_knock}", h.says("knock #x"))
        h.supports("KNOCK")
        assertEquals("KNOCK #x", h.sends("knock #x"))
        assertEquals("KNOCK #x :let  me in", h.sends("knock #x let  me in"))
    }

    @Test
    fun botModeUsesTheServersLetter() {
        val h = client()
        assertEquals("s${R.string.core_no_bot_mode}", h.says("bot on"))
        h.supports("BOT=B")
        assertEquals("MODE me +B", h.sends("bot on"))
        assertEquals("MODE me -B", h.sends("bot off"))
        assertEquals("s${R.string.core_usage_bot}", h.says("bot maybe"))
    }

    @Test
    fun monitorOnlyWhereTheServerHasIt() {
        val h = client()
        // The notify list still works without it, and it's said how.
        assertEquals("s${R.string.core_no_monitor_ison}", h.notesAnywhere("monitor + bob"))
        h.supports("WATCH=128")
        assertEquals("s${R.string.core_no_monitor_watch}", h.notesAnywhere("monitor + bob"))
        h.supports("MONITOR=100")
        assertEquals("MONITOR + bob,carol", h.sends("monitor + bob,carol"))
        assertEquals("MONITOR C", h.sends("monitor C"))
        assertEquals("s${R.string.core_usage_monitor}", h.notesAnywhere("monitor"))
    }

    /** As [notes], for a notice that isn't marked private. */
    private fun IrcTestHarness.notesAnywhere(line: String): String {
        sync("before $line")
        val before = events.size
        run { client.handleSlashCommand(line, "#c") }
        sync("after $line")
        // Commands' notes come on their own channel, not in order with the server's lines: waited for.
        var text: String? = null
        waitFor { text = events.drop(before).filterIsInstance<IrcEvent.Notice>().firstOrNull { it.from == "*" }?.text; text != null }
        return text!!
    }

    @Test
    fun anUnknownCommandGoesToTheServerAsTyped() {
        val h = client()
        assertEquals("FROB a  b", h.sends("frob a  b"))
        assertEquals("FROB", h.sends("frob"))
    }
}
