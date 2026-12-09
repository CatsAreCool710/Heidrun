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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the client takes from the server's numerics: ISUPPORT, join refusals, MONITOR and WHOX. */
class IrcClientNumericsTest {

    private val harnesses = mutableListOf<IrcTestHarness>()

    /** A client whose strings show their arguments, so a test can see what went into one. */
    private fun harness() = IrcTestHarness("echo-message").also {
        harnesses += it
        it.client.strings = { id, args -> "$id(" + args.joinToString("|") + ")" }
    }

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    private fun IrcTestHarness.isupport(vararg tokens: String) {
        server.send(":srv 005 me ${tokens.joinToString(" ")} :are supported by this server")
        sync("isupport ${tokens.first()}")
    }

    @Test
    fun aLengthLimitCountsBytesAndKeepsWholeCharacters() {
        val h = harness()
        val c = h.client
        h.isupport("TOPICLEN=5", "AWAYLEN=3")
        // As the servers count it: é is two bytes, so five bytes hold four letters of "héllo".
        assertEquals("h\u00e9ll", c.clampLen("h\u00e9llo!", "TOPICLEN"))
        // An emoji is four bytes, kept whole or left out, never cut in half.
        assertEquals("ab", c.clampLen("ab\ud83d\ude00c", "TOPICLEN"))
        assertEquals("ab", c.clampLen("ab\ud83d\ude00", "AWAYLEN"))
        assertEquals("plain", c.clampLen("plain", "TOPICLEN"))
    }

    @Test
    fun isupportIsReadAsTheServerSaysIt() {
        val h = harness()
        val c = h.client
        h.isupport(
            "TARGMAX=NOTICE:3,PRIVMSG:4", "CHANLIMIT=#&:20,+:5", "LINELEN=1024", "WHOX", "ELIST=cmntu",
            "MSGREFTYPES=timestamp,MsgID", "UTF8ONLY", "TOPICLEN=300", "MODES=6", "KNOCK", "BOT=B",
            "EXTBAN=~,abc", "ACCOUNTEXTBAN=account,a", "CHATHISTORY=100", "ICON=https://example.org/{size}.png",
            "MONITOR=50", "SILENCE=15", "WATCH",
        )
        assertEquals(4, c.privmsgTargetMax)
        assertEquals(20, c.channelLimitFor("#c"))
        assertEquals(20, c.channelLimitFor("&c"))
        assertEquals(5, c.channelLimitFor("+c"))
        assertEquals(0, c.channelLimitFor("!c"))
        assertEquals(1024, c.serverLinelen)
        assertTrue(c.whoxSupported)
        assertEquals("CMNTU", c.elistTokens)
        assertEquals(listOf("timestamp", "msgid"), c.msgRefTypes)
        assertTrue(c.utf8OnlyServer)
        assertEquals(300, c.lengthLimits["TOPICLEN"])
        assertEquals(6, c.modesPerLine)
        assertTrue(c.knockSupported)
        assertEquals('B', c.botModeChar)
        assertEquals("~", c.extbanPrefix)
        assertEquals("abc", c.extbanTypes)
        assertEquals("a", c.accountExtban)
        assertEquals(100, c.chatHistoryLimit)
        assertEquals("https://example.org/{size}.png", c.networkIconUrl)
        assertEquals(50, c.monitorLimit)
        assertEquals(15, c.silenceLimit)
        assertEquals(Int.MAX_VALUE, c.watchLimit)

        // Without a value: no limit, or as the spec has it.
        h.isupport("TARGMAX=PRIVMSG:,NOTICE:", "MODES", "MONITOR", "LINELEN=100")
        assertEquals(Int.MAX_VALUE, c.privmsgTargetMax)
        assertEquals(0, c.modesPerLine)
        assertEquals(Int.MAX_VALUE, c.monitorLimit)
        // A line shorter than the standard's is no line length at all.
        assertEquals(1024, c.serverLinelen)
        h.isupport("MAXTARGETS=5")
        assertEquals(5, c.privmsgTargetMax)
    }

    @Test
    fun aWithdrawnTokenGoesBackToItsDefault() {
        val h = harness()
        val c = h.client
        h.isupport("CHANLIMIT=#:20", "LINELEN=1024", "WHOX", "ELIST=U", "MODES=6", "KNOCK", "BOT=B", "EXTBAN=~,a",
            "ACCOUNTEXTBAN=a", "CHATHISTORY=50", "UTF8ONLY", "MSGREFTYPES=msgid", "TOPICLEN=300", "MONITOR=5", "WATCH=5",
            "SILENCE=5", "ICON=https://example.org/i.png", "FILEHOST=https://example.org/up", "CLIENTTAGDENY=*")
        h.isupport("-CHANLIMIT", "-LINELEN", "-WHOX", "-ELIST", "-MODES", "-KNOCK", "-BOT", "-EXTBAN", "-ACCOUNTEXTBAN",
            "-CHATHISTORY", "-UTF8ONLY", "-MSGREFTYPES", "-TOPICLEN", "-MONITOR", "-WATCH", "-SILENCE", "-ICON",
            "-FILEHOST", "-CLIENTTAGDENY")
        assertEquals(0, c.channelLimitFor("#c"))
        assertNull(c.serverLinelen)
        assertFalse(c.whoxSupported)
        assertNull(c.elistTokens)
        assertEquals(3, c.modesPerLine)
        assertFalse(c.knockSupported)
        assertNull(c.botModeChar)
        assertNull(c.extbanPrefix)
        assertNull(c.accountExtban)
        assertEquals(0, c.chatHistoryLimit)
        assertFalse(c.utf8OnlyServer)
        assertEquals(emptyList<String>(), c.msgRefTypes)
        assertNull(c.lengthLimits["TOPICLEN"])
        assertEquals(-1, c.monitorLimit)
        assertEquals(-1, c.watchLimit)
        assertEquals(-1, c.silenceLimit)
        assertNull(c.networkIconUrl)
        assertNull(c.filehostUrl)
        assertNull(c.clientTagDeny)
    }

    @Test
    fun tooManyChannelsNamesTheLimitWhenKnown() {
        val h = harness()
        h.server.send(":srv 405 me #a :You have joined too many channels")
        assertEquals("You have joined too many channels", h.await<IrcEvent.JoinError> { it.channel == "#a" }.message)
        h.isupport("CHANLIMIT=#:2")
        h.server.send(":srv 405 me #b :You have joined too many channels")
        assertEquals("${R.string.core_channel_limit_reached}(2)", h.await<IrcEvent.JoinError> { it.channel == "#b" }.message)
    }

    @Test
    fun eachJoinRefusalSaysWhyAndKeepsItsCode() {
        val h = harness()
        val defaults = mapOf(
            "471" to R.string.core_cannot_join_full, "472" to R.string.core_cannot_join,
            "473" to R.string.core_cannot_join_invite, "474" to R.string.core_cannot_join_banned,
            "475" to R.string.core_cannot_join_key, "476" to R.string.core_cannot_join, "477" to R.string.core_cannot_join,
        )
        for ((code, default) in defaults) {
            h.server.send(":srv $code me #c$code")
            val e = h.await<IrcEvent.JoinError> { it.channel == "#c$code" }
            assertEquals(code, e.code)
            assertEquals("$default()", e.message)
            // The server's own words, where it gives them.
            h.server.send(":srv $code me #d$code :In its words")
            assertEquals("In its words", h.await<IrcEvent.JoinError> { it.channel == "#d$code" }.message)
        }
    }

    @Test
    fun becomingAnOperIsSaid() {
        val h = harness()
        h.server.send(":srv 381 me :You are now an IRC operator")
        assertEquals("You are now an IRC operator", h.await<IrcEvent.YoureOper> { true }.message)
    }

    @Test
    fun yourOwnModesAreShownAndKept() {
        val h = harness()
        // As servers and ZNC send them after connecting: all at once, from you or the server.
        h.server.send(":me!u@h MODE me :+iw")
        h.await<IrcEvent.ServerText> { it.code == "MODE" && it.text == "${R.string.core_your_modes}(+iw)" }
        h.server.send(":me!u@h MODE me :-w+x")
        h.await<IrcEvent.ServerText> { it.text == "${R.string.core_your_mode_change}(-w+x|+ix)" }
        h.server.send(":NickServ!s@services MODE me :+r")
        h.await<IrcEvent.ServerText> { it.text == "${R.string.core_your_mode_change_by}(NickServ|+r|+irx)" }
        h.server.send(":srv MODE me :-ix")
        h.await<IrcEvent.ServerText> { it.text == "${R.string.core_your_mode_change}(-ix|+r)" }
        // A snomask with +s, as the server echoes it.
        h.server.send(":me!u@h MODE me +s :+cF")
        h.await<IrcEvent.ServerText> { it.text == "${R.string.core_your_mode_change}(+s +cF|+rs)" }
        assertEquals("+rs", h.client.clientVar("usermode"))
        h.server.send(":me!u@h MODE me :-rs")
        h.await<IrcEvent.ServerText> { it.text == "${R.string.core_your_mode_change}(-rs|${R.string.core_your_modes_none}())" }
        assertEquals("", h.client.clientVar("usermode"))
    }

    @Test
    fun theServersAnswersAboutYourModesAreWorded() {
        val h = harness()
        h.server.send(":srv 221 me +Bi")
        h.await<IrcEvent.ServerText> { it.code == "221" && it.text == "${R.string.core_your_modes}(+Bi)" }
        assertEquals("+Bi", h.client.clientVar("usermode"))
        // soju's, with none.
        h.server.send(":soju 221 me :+")
        h.await<IrcEvent.ServerText> { it.code == "221" && it.text == "${R.string.core_your_modes}(${R.string.core_your_modes_none}())" }
        assertEquals("", h.client.clientVar("usermode"))
        h.server.send(":srv 008 me +cF :Server notice mask")
        h.await<IrcEvent.ServerText> { it.code == "008" && it.text == "${R.string.core_your_snomask}(+cF)" }
    }

    @Test
    fun theMonitorListComesAsOneLine() {
        val h = harness()
        h.server.send(":srv 732 me :alice,bob!b@h")
        h.server.send(":srv 732 me :carol")
        h.server.send(":srv 733 me :End of MONITOR list")
        h.await<IrcEvent.ServerText> { it.text == "${R.string.core_monitor_list}(3|alice, bob, carol)" }
        h.server.send(":srv 733 me :End of MONITOR list")
        h.await<IrcEvent.ServerText> { it.text == "${R.string.core_monitor_empty}()" }
        h.server.send(":srv 734 me 2 dave,erin :Monitor list is full.")
        h.await<IrcEvent.ServerText> { it.text == "${R.string.core_monitor_list_full_rejected}(2|dave,erin)" }
        h.server.send(":srv 734 me 2")
        h.await<IrcEvent.ServerText> { it.text == "${R.string.core_monitor_list_full}(2)" }
    }

    /** Registered on a fallback, as when an old session of ours still has the nick. */
    private fun onAFallbackNick(retryMs: Long? = null) = IrcTestHarness(
        "echo-message",
        welcome = listOf(":srv 001 me_ :Welcome", ":srv 005 me_ CHANTYPES=# :are supported", ":srv 376 me_ :End of MOTD"),
        // Not a bouncer, which keeps the nick itself.
        configure = { it.copy(isBouncer = false) },
        echoes = false, simulate = false,
        setup = { c ->
            c.nickRegainEnabled = true
            retryMs?.let { c.nickRetryMs = it }
        },
    ).also {
        harnesses += it
        it.client.strings = { id, args -> "$id(" + args.joinToString("|") + ")" }
        // The NICK sent to register, so what's expected next is a try to regain it.
        it.server.expect { l -> l == "NICK me" }
    }

    @Test
    fun regainingIsOffUntilTurnedOn() {
        assertFalse(UiSettings().nickRegainEnabled)
        assertFalse(fail.terrible.dev.heidrun.data.SettingsJson.parseSettings("{}").nickRegainEnabled)
        assertFalse(IrcClient(IrcConfig(host = "h", port = 6667, useTls = false, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r")).nickRegainEnabled)
    }

    @Test
    fun whenItsHolderQuitsTheNickIsAskedForAtOnce() {
        val h = onAFallbackNick()
        h.await<IrcEvent.ServerText> { it.text == "*** ${R.string.core_regaining_nick}(me)" }
        h.server.expect { it == "NICK me" }
        // Long before the next try, 30 seconds on.
        h.server.send(":me!u@old.host QUIT :Ping timeout: 180 seconds")
        h.server.expect { it == "NICK me" }
        h.server.send(":me_!u@h NICK :me")
        h.await<IrcEvent.ServerText> { it.text == "*** ${R.string.core_regained_nick}(me)" }
    }

    @Test
    fun whenItsHolderChangesNickTheNickIsAskedForAtOnce() {
        val h = onAFallbackNick()
        h.server.expect { it == "NICK me" }
        h.server.send(":me!u@else.host NICK :someone")
        h.server.expect { it == "NICK me" }
    }

    @Test
    fun nickServIsntAskedEvenLoggedIn() {
        // As ZNC's keepnick: only NICK is sent. Freeing a nick from someone is yours to ask.
        val h = onAFallbackNick()
        h.server.send(":srv 900 me_ me_!u@h acct :You are now logged in as acct")
        assertEquals("NICK me", h.server.expect { "NickServ" in it || it == "NICK me" })
        // Past when GHOST once followed it.
        Thread.sleep(2_500)
        assertFalse(h.server.pending().any { "NickServ" in it })
    }

    @Test
    fun bannedFromChangingNickItStops() {
        val h = onAFallbackNick()
        h.server.expect { it == "NICK me" }
        h.server.send(":srv 435 me_ me #c :Cannot change nickname while banned on channel")
        h.sync("banned")
        h.server.send(":me!u@old.host QUIT :Ping timeout: 180 seconds")
        h.sync("quit")
        Thread.sleep(2_500)
        assertFalse(h.server.pending().any { it == "NICK me" })
    }

    @Test
    fun aNickTheServerWontAllowStopsIt() {
        // 432, reserved or not allowed, and 437, held, as by services or a nick delay: asked
        // about every two seconds here, so a try after either would show.
        for (code in listOf("432", "437")) {
            val h = onAFallbackNick(retryMs = 300)
            h.server.expect { it == "NICK me" }
            h.server.send(":srv $code me_ me :Nickname is unavailable")
            h.sync("refused $code")
            Thread.sleep(3_000)
            assertFalse(code, h.server.pending().any { it == "NICK me" })
        }
    }

    @Test
    fun aChannelThatsUnavailableDoesntStopIt() {
        val h = onAFallbackNick(retryMs = 300)
        h.server.expect { it == "NICK me" }
        h.server.send(":srv 437 me_ #c :Nick/channel is temporarily unavailable")
        h.server.expect { it == "NICK me" }
    }

    @Test
    fun withNoOneLeavingItAsksAgainLater() {
        // Every 30 seconds, as ZNC's keepnick; sooner here.
        val h = onAFallbackNick(retryMs = 300)
        h.server.expect { it == "NICK me" }
        h.server.expect { it == "NICK me" }
    }

    @Test
    fun refusedAnyNickChangeItStops() {
        // 447, as UnrealIRCd answers on a +N channel, and InspIRCd there, banned, or nick-flood
        // locked. ZNC's keepnick stops on it too.
        val h = onAFallbackNick(retryMs = 300)
        h.server.expect { it == "NICK me" }
        h.server.send(":srv 447 me_ :Can not change nickname while on #c (+N)")
        h.sync("refused")
        Thread.sleep(3_000)
        assertFalse(h.server.pending().any { it == "NICK me" })
    }

    @Test
    fun changingNickYourselfStopsIt() {
        val h = onAFallbackNick(retryMs = 300)
        h.server.expect { it == "NICK me" }
        h.server.send(":me_!u@h NICK :mine")
        h.sync("renamed")
        h.server.send(":me!u@old.host QUIT :Ping timeout: 180 seconds")
        Thread.sleep(3_000)
        assertFalse(h.server.pending().any { it == "NICK me" })
    }

    @Test
    fun turnedOffItStops() {
        val h = onAFallbackNick(retryMs = 300)
        h.server.expect { it == "NICK me" }
        h.client.nickRegainEnabled = false
        h.server.send(":me!u@old.host QUIT :Ping timeout: 180 seconds")
        Thread.sleep(3_000)
        assertFalse(h.server.pending().any { it == "NICK me" })
    }

    @Test
    fun aWhoxReplyToOurQuerySaysWhoIsAwayLoggedInOrABot() {
        val h = harness()
        h.isupport("BOT=B")
        h.server.send(":srv 354 me 42 ident host.example srv.example bob G*B acct")
        val bob = h.await<IrcEvent.WhoxReply> { it.nick == "bob" }
        assertEquals("ident", bob.ident)
        assertEquals("host.example", bob.host)
        assertEquals("acct", bob.account)
        assertEquals(true, bob.isAway)
        assertTrue(bob.isBot)
        h.server.send(":srv 354 me 42 i h s carol H 0")
        val carol = h.await<IrcEvent.WhoxReply> { it.nick == "carol" }
        assertNull(carol.account)
        assertEquals(false, carol.isAway)
        assertFalse(carol.isBot)
    }
}
