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

import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The connection's own handling: nicks the server won't take, a refused password, batches,
 * and the requests for history, push and metadata as they go on the wire.
 */
class IrcCoreMoreTest {

    private val harnesses = mutableListOf<IrcTestHarness>()

    /** A client whose strings show their arguments, so a test can see what went into one. */
    private fun harness(
        caps: String = "echo-message",
        welcome: List<String> = DEFAULT_WELCOME,
        configure: (IrcConfig) -> IrcConfig = { it },
    ) = IrcTestHarness(caps, welcome, configure, echoes = false, simulate = false).also {
        harnesses += it
        it.client.strings = { id, args -> "$id(" + args.joinToString("|") + ")" }
    }

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    // Nicks.

    /** Registering, the server refuses [times] nicks as erroneous before welcoming. */
    private fun refusedNicks(times: Int, altNick: String? = "alt") = harness(
        // Each names the nick it refused, as servers do: the one asked for, the alt, then the plain one.
        welcome = listOf("me", altNick ?: "Guest", "Guest").take(times).map { ":srv 432 * $it :Erroneous Nickname" } + DEFAULT_WELCOME,
        configure = { it.copy(altNick = altNick) },
    )

    @Test
    fun anErroneousNickTriesTheAltNick() {
        val h = refusedNicks(1)
        h.server.expect { it == "NICK alt" }
        // Said while registering, before the test's own strings are in place.
        h.await<IrcEvent.Status> { it.text == "s${R.string.core_nick_erroneous_next}" }
    }

    @Test
    fun thenAPlainNickAnyServerTakes() {
        val h = refusedNicks(2)
        h.server.expect { it == "NICK alt" }
        val guest = h.server.expect { it.startsWith("NICK Guest") }.removePrefix("NICK ")
        assertTrue(guest, guest.matches(Regex("Guest\\d{4}")))
        h.waitFor { h.events.count { it is IrcEvent.Status && it.text == "s${R.string.core_nick_erroneous_next}" } == 2 }
    }

    @Test
    fun withNoNickLeftItStopsAndSaysSo() {
        val h = refusedNicks(3)
        h.server.expect { it.startsWith("NICK Guest") }
        h.await<IrcEvent.AuthFailed> { it.source == "NICK" && it.reason == "Erroneous Nickname" }
        h.server.expect { it == "QUIT" }
    }

    @Test
    fun withNoAltNickItGoesStraightToAPlainOne() {
        val h = refusedNicks(1, altNick = null)
        h.server.expect { it.startsWith("NICK Guest") }
        assertFalse(h.server.pending().any { it == "NICK alt" })
    }

    @Test
    fun sojusLoginMismatchIsALoginProblem() {
        val h = harness(welcome = listOf(":srv 432 * me :Network name mismatch in usernames") + DEFAULT_WELCOME)
        h.await<IrcEvent.AuthFailed> { it.source == "SOJU_MISMATCH" }
        assertFalse(h.server.pending().any { it.startsWith("NICK ") && it != "NICK me" })
    }

    @Test
    fun aRefusedNickChangeIsSaidOnce() {
        val h = harness()
        h.server.send(":srv 447 me :Cannot change nickname while banned on channel")
        h.server.send(":srv 400 me NICK :You must use your account name as your nickname")
        h.sync("after")
        val said = h.events.filterIsInstance<IrcEvent.Error>().filter { it.message.startsWith("${R.string.core_nick_change_refused}(") }
        assertEquals(listOf("${R.string.core_nick_change_refused}(Cannot change nickname while banned on channel)"), said.map { it.message })
    }

    @Test
    fun aRefusedPasswordStopsReconnecting() {
        val h = harness()
        h.server.send(":srv 464 me :Password incorrect, try again")
        h.await<IrcEvent.AuthFailed> { it.source == "PASS" && it.reason == "Password incorrect, try again" }
    }

    // Numerics that mean different things on different servers.

    /** The text shown for [line], waited for after it. */
    private fun IrcTestHarness.shown(line: String, marker: String): List<String> {
        server.send(line)
        sync(marker)
        return events.filterIsInstance<IrcEvent.ServerText>().map { it.text }
    }

    @Test
    fun aSecureConnectionOnBahamutAndNgircdIsAWhoisLine() {
        val h = harness()
        assertTrue(h.shown(":srv 275 me alice :is using a secure connection (SSL)", "a").contains("alice is using a secure connection (SSL)"))
    }

    @Test
    fun ircnetsReopListIsntTakenForACountry() {
        val h = harness()
        // IRCnet: <client> <channel> <nick!user@host>, then 345.
        val shown = h.shown(":srv 344 me #c bob!b@host.example", "a") + h.shown(":srv 345 me #c :End of Channel Reop List", "b")
        assertTrue(shown.toString(), shown.contains("${R.string.core_reop_entry}(#c|bob!b@host.example)"))
        assertTrue(shown.toString(), shown.contains("#c End of Channel Reop List"))
        // UnrealIRCd's country, the other meaning, is still a WHOIS line.
        assertTrue(h.shown(":srv 344 me alice GB :is connecting from United Kingdom", "c").contains("alice GB is connecting from United Kingdom"))
    }

    @Test
    fun plexusUncapturedIsntAQuietEntry() {
        val h = harness()
        assertTrue(h.shown(":srv 728 me alice :is uncaptured", "a").contains("alice is uncaptured"))
        assertFalse(h.events.any { it is IrcEvent.QuietListItem })
        // Solanum's quiet entry still is one.
        h.server.send(":srv 728 me #c q *!*@spam.example op 1700000000")
        h.await<IrcEvent.QuietListItem> { it.channel == "#c" && it.mask == "*!*@spam.example" }
    }

    // ircu's login: a quit and rejoin standing for a new address.

    /** ircu and the servers from it say WALLCHOPS. */
    private val IRCU_WELCOME = listOf(
        ":srv 001 me :Welcome",
        ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ WALLCHOPS :are supported",
        ":srv 376 me :End of MOTD",
    )

    @Test
    fun ircusRegisteredQuitAndRejoinAreOneAddressChange() {
        val h = harness(welcome = IRCU_WELCOME)
        // As hide_hostmask sends it without CHGHOST: the quit, a join to each channel, ops back.
        h.server.send(":alice!a@198.51.100.7 QUIT :Registered")
        h.server.send(":alice!a@alice.users.undernet.org JOIN #a")
        h.server.send(":alice!a@alice.users.undernet.org JOIN #b")
        h.server.send(":*.undernet.org MODE #a +o alice")
        h.sync("after")
        h.await<IrcEvent.Chghost> { it.nick == "alice" && it.newUser == "a" && it.newHost == "alice.users.undernet.org" }
        assertEquals(1, h.events.count { it is IrcEvent.Chghost })
        assertFalse(h.events.any { it is IrcEvent.Joined || it is IrcEvent.ChannelModeLine || it is IrcEvent.ChannelUserMode })
        // Nor does the quit turn up once the wait is over.
        Thread.sleep(REGISTERED_REJOIN_MS + 500)
        assertFalse(h.events.any { it is IrcEvent.Quit })
    }

    @Test
    fun aRegisteredQuitWithNoRejoinIsShownAfterAll() {
        val h = harness(welcome = IRCU_WELCOME)
        h.server.send(":alice!a@198.51.100.7 QUIT :Registered")
        h.await<IrcEvent.Quit> { it.nick == "alice" && it.reason == "Registered" }
        // A user's own quit says "Quit: " first on ircu, and goes straight through.
        h.server.send(":bob!b@host QUIT :Quit: Registered")
        h.await<IrcEvent.Quit> { it.nick == "bob" }
    }

    @Test
    fun aStandardReplyWithAOneWordDescriptionKeepsItsContext() {
        // FAIL, WARN and NOTE end with the description, colon or not; what's between is context.
        val h = harness()
        h.server.send(":srv WARN REHASH CERTS_EXPIRED cert.pem Expired")
        h.await<IrcEvent.ServerText> { it.text == "WARN REHASH CERTS_EXPIRED [cert.pem]: Expired" }
        h.server.send(":srv NOTE REHASH CERTS_EXPIRED cert.pem :Has expired")
        h.await<IrcEvent.ServerText> { it.text == "NOTE REHASH CERTS_EXPIRED [cert.pem]: Has expired" }
        // A refused history request names no target when it has none, not its description.
        h.server.send(":srv FAIL CHATHISTORY MESSAGE_ERROR LATEST Failed")
        h.await<IrcEvent.HistoryRequestFailed> { it.code == "MESSAGE_ERROR" && it.target == null && it.description == "Failed" }
        h.server.send(":srv FAIL CHATHISTORY INVALID_TARGET LATEST #c Invalid")
        h.await<IrcEvent.HistoryRequestFailed> { it.code == "INVALID_TARGET" && it.target == "#c" }
    }

    @Test
    fun aOneWordRealNameOnAJoinWithoutItsColonIsKept() {
        // extended-join, as soju passes it on: no colon before a real name of one word.
        val h = harness(caps = "echo-message extended-join")
        h.server.send(":alice!a@h JOIN #c alice Alice")
        h.server.send(":bob!b@h JOIN #c * :Bob Smith")
        h.await<IrcEvent.Joined> { it.nick == "bob" && it.realname == "Bob Smith" }
        h.await<IrcEvent.Joined> { it.nick == "alice" && it.account == "alice" && it.realname == "Alice" }
    }

    @Test
    fun aQuitSayingRegisteredIsAQuitOnServersOtherThanIrcu() {
        // Where a user's own quit message has no "Quit: " before it, anyone can say Registered.
        val h = harness()
        h.server.send(":alice!a@198.51.100.7 QUIT :Registered")
        h.server.send(":alice!a@198.51.100.7 JOIN #a")
        h.await<IrcEvent.Quit> { it.nick == "alice" && it.reason == "Registered" }
        h.await<IrcEvent.Joined> { it.nick == "alice" && it.channel == "#a" }
        assertFalse(h.events.any { it is IrcEvent.Chghost })
    }

    // Bridges.

    @Test
    fun aLineRelayedOnErgoSaysWhoRelayedIt() {
        // Ergo's RELAYMSG: from the relayed nick, tagged with the relaying client's nick.
        val h = harness(caps = "echo-message message-tags draft/relaymsg")
        h.server.send("@draft/relaymsg=bridge :alice/discord!~u@bridge.example PRIVMSG #c :hello from Discord")
        h.await<IrcEvent.ChatMessage> { it.from == "alice/discord" && it.text == "hello from Discord" && it.relayedBy == "bridge" }
        h.server.send(":bob!u@h PRIVMSG #c :hi")
        h.await<IrcEvent.ChatMessage> { it.from == "bob" && it.relayedBy == null }
    }

    // Batches.

    @Test
    fun aNetsplitIsOneLineNamingTheServersAndEveryone() {
        val h = harness("echo-message batch")
        h.server.send(":srv BATCH +split netsplit irc.hub other.host")
        h.server.send("@batch=split :alice!a@h QUIT :irc.hub other.host")
        h.server.send("@batch=split :bob!b@h QUIT :irc.hub other.host")
        h.server.send(":srv BATCH -split")
        val line = h.await<IrcEvent.ServerText> { it.code == "NETSPLIT" }
        assertEquals("*** ${R.string.core_netsplit}(${R.string.core_netsplit_word}()| (irc.hub, other.host)|alice, bob)", line.text)
        assertTrue(h.events.filterIsInstance<IrcEvent.Quit>().all { it.netsplit })
    }

    @Test
    fun aNetworkHidingItsLinksNamesNoServers() {
        val h = harness("echo-message batch")
        h.server.send(":srv BATCH +split netsplit *.net *.split")
        h.server.send("@batch=split :alice!a@h QUIT :*.net *.split")
        h.server.send(":srv BATCH -split")
        val line = h.await<IrcEvent.ServerText> { it.code == "NETSPLIT" }
        assertEquals("*** ${R.string.core_netsplit}(${R.string.core_netsplit_word}()||alice)", line.text)
    }

    @Test
    fun aNetjoinIsOneLineToo() {
        val h = harness("echo-message batch")
        h.server.send(":srv BATCH +join netjoin irc.hub other.host")
        h.server.send("@batch=join :alice!a@h JOIN #c")
        h.server.send(":srv BATCH -join")
        val line = h.await<IrcEvent.ServerText> { it.code == "NETJOIN" }
        assertEquals("*** ${R.string.core_netsplit}(${R.string.core_netjoin_word}()| (irc.hub, other.host)|alice)", line.text)
    }

    @Test
    fun aMultilineNoticeArrivesWhole() {
        val h = harness("echo-message batch draft/multiline message-tags")
        h.server.send(":alice!a@h BATCH +ml draft/multiline #c")
        h.server.send("@batch=ml :alice!a@h NOTICE #c :first")
        h.server.send("@batch=ml;draft/multiline-concat :alice!a@h NOTICE #c : and on")
        h.server.send("@batch=ml :alice!a@h NOTICE #c :second")
        h.server.send(":srv BATCH -ml")
        val n = h.await<IrcEvent.Notice> { it.from == "alice" }
        assertEquals("#c", n.target)
        assertEquals("first and on\nsecond", n.text)
        assertFalse(n.isPrivate)
    }

    @Test
    fun aBatchInsideReplayedHistoryIsReplayToo() {
        val h = harness("echo-message batch draft/multiline message-tags draft/chathistory server-time")
        h.server.send(":srv BATCH +hist chathistory #c")
        h.server.send("@batch=hist :alice!a@h BATCH +ml draft/multiline #c")
        h.server.send("@batch=ml;time=2026-12-01T10:00:00.000Z :alice!a@h PRIVMSG #c :old")
        h.server.send("@batch=ml :alice!a@h PRIVMSG #c :news")
        h.server.send("@batch=hist :alice!a@h BATCH -ml")
        h.server.send(":srv BATCH -hist")
        val m = h.await<IrcEvent.ChatMessage> { it.from == "alice" }
        assertEquals("old\nnews", m.text)
        assertTrue(m.isHistory)
    }

    // Requests as they go on the wire.

    @Test
    fun historyAroundAndBetweenUseTheServersPreferredReference() {
        val h = harness("echo-message draft/chathistory")
        val c = h.client
        assertEquals(50, h.run { c.requestChatHistoryAround("#c", msgId = "m1") }!!.limit)
        h.server.expect { it == "CHATHISTORY AROUND #c msgid=m1 50" }
        h.run { c.requestChatHistoryBetween("#c", fromMsgId = "m1", toMsgId = "m9", limit = 20) }
        h.server.expect { it == "CHATHISTORY BETWEEN #c msgid=m1 msgid=m9 20" }
        // A server preferring timestamps gets them.
        h.server.send(":srv 005 me MSGREFTYPES=timestamp,msgid :are supported")
        h.sync("isupport")
        h.run { c.requestChatHistoryBefore("#c", "2026-12-01T10:00:00.000Z", beforeMsgId = "m1") }
        h.server.expect { it == "CHATHISTORY BEFORE #c timestamp=2026-12-01T10:00:00.000Z 50" }
        h.run { c.requestChatHistoryAfter("#c", "2026-12-01T10:00:00.000Z", limit = 10) }
        h.server.expect { it == "CHATHISTORY AFTER #c timestamp=2026-12-01T10:00:00.000Z 10" }
        // Either end without a reference the server takes: nothing goes.
        assertNull(h.run { c.requestChatHistoryBetween("#c", fromTimestamp = "2026-12-01T10:00:00.000Z") })
        assertNull(h.run { c.requestChatHistoryAround("#c") })
    }

    @Test
    fun withoutChathistoryNoHistoryIsAskedFor() {
        val h = harness()
        val c = h.client
        assertNull(h.run { c.requestChatHistoryAround("#c", msgId = "m1") })
        assertNull(h.run { c.requestChatHistoryBetween("#c", fromMsgId = "m1", toMsgId = "m2") })
        assertNull(h.run { c.requestChatHistoryBefore("#c", null, "m1") })
        assertNull(h.run { c.requestChatHistoryAfter("#c", null, "m1") })
        assertNull(h.run { c.requestChatHistoryLatest("#c") })
    }

    @Test
    fun webPushRegistersAndUnregistersOnlyWithEverythingItNeeds() {
        val h = harness("echo-message draft/webpush")
        val c = h.client
        h.run { c.webPushRegister("https://push.example/1", "", "key") }
        h.run { c.webPushUnregister(" ") }
        h.run { c.webPushRegister("https://push.example/1", "auth", "key") }
        h.server.expect { it == "WEBPUSH REGISTER https://push.example/1 auth=auth;p256dh=key" }
        h.run { c.webPushUnregister("https://push.example/1") }
        h.server.expect { it == "WEBPUSH UNREGISTER https://push.example/1" }
        assertFalse(h.server.pending().any { it.startsWith("WEBPUSH") })
        // Not offered: nothing goes.
        val plain = harness()
        h.run { plain.client.webPushRegister("https://push.example/1", "auth", "key") }
        plain.sync("after")
        assertFalse(plain.server.pending().any { it.startsWith("WEBPUSH") })
    }

    @Test
    fun yourOwnMetadataIsSetOrCleared() {
        val h = harness("echo-message draft/metadata-2")
        h.run { h.client.setOwnMetadata("display-name", "  Me Myself ") }
        h.server.expect { it == "METADATA * SET display-name :Me Myself" }
        h.run { h.client.setOwnMetadata("display-name", " ") }
        h.server.expect { it == "METADATA * SET display-name" }
        val plain = harness()
        h.run { plain.client.setOwnMetadata("display-name", "Me") }
        plain.sync("after")
        assertFalse(plain.server.pending().any { it.startsWith("METADATA") })
    }

    @Test
    fun aReadReceiptNeedsMessageTags() {
        val h = harness()
        h.run { h.client.sendReadReceipt("bob", "m1") }
        h.sync("after")
        assertFalse(h.server.pending().any { "TAGMSG" in it })
    }

    @Test
    fun aChannelCommandWithoutWhatItNeedsSaysHowToUseIt() {
        val h = harness()
        val c = h.client
        assertNull(h.run { c.parseChanTargetCommand(listOf("/kick"), "kick", "[#channel] <nick>", true, "#c") })
        assertNull(h.run { c.parseChanTargetCommand(listOf("/kick", "#c"), "kick", "[#channel] <nick>", true, "#c") })
        val usage = "${R.string.core_usage_generic}(kick|[#channel] <nick>)"
        h.waitFor { h.events.filterIsInstance<IrcEvent.Notice>().count { it.text == usage } == 2 }
        // Typed outside a channel, with none named.
        assertNull(h.run { c.parseChanTargetCommand(listOf("/kick", "bob"), "kick", "[#channel] <nick>", true, "bob") })
        h.await<IrcEvent.Notice> { it.text == "${R.string.core_needs_channel_first_arg}(kick)" }
    }

    @Test
    fun banMaskTypesByTheirNames() {
        val c = harness().client
        assertEquals(IrcClient.BanMaskType.USER, c.parseMaskType("ident"))
        assertEquals(IrcClient.BanMaskType.HOST, c.parseMaskType("Host"))
        assertEquals(IrcClient.BanMaskType.DOMAIN, c.parseMaskType("d"))
        assertEquals(IrcClient.BanMaskType.ACCOUNT, c.parseMaskType("acct"))
        assertNull(c.parseMaskType("everything"))
        assertNull(c.parseMaskType(null))
    }

    @Test
    fun aCatchUpFromTheSavedSecondDropsWhatCameLiveInItEvenHidden() {
        // Asked from that second's start, as soju's log files keep only whole seconds: what came
        // live in it comes again, a nick change too, which nothing shown could be matched with.
        val sec = 1_800_000_000L
        val at = java.time.format.DateTimeFormatter.ISO_INSTANT.format(java.time.Instant.ofEpochSecond(sec))
        val nick = ":carol!c@h NICK carol2"
        val h = harness(caps = "echo-message batch server-time message-tags draft/chathistory", configure = {
            it.copy(lastLiveSecond = sec, lastLiveSecondKeys = setOfNotNull(IrcParser().parse(nick)?.let(::liveLineKey)))
        })
        h.run { h.client.requestChatHistoryAfter("#c", "2027-01-15T07:59:59.999Z", null, 50, overlapsLastSecond = true) }
        h.server.send(":srv BATCH +s chathistory #c")
        h.server.send("@batch=s;time=$at $nick")
        h.server.send("@batch=s;time=$at :bob!b@h PRIVMSG #c :missed in that second")
        h.server.send(":srv BATCH -s")
        h.sync("done")
        assertTrue(h.events.any { it is IrcEvent.ChatMessage && it.text == "missed in that second" })
        assertFalse(h.events.any { it is IrcEvent.NickChanged })
    }

    @Test
    fun aMultilineMessageToAChannelsOpsIsTheChannels() {
        val h = harness(
            "echo-message batch draft/multiline message-tags",
            welcome = listOf(":srv 001 me :Welcome", ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ STATUSMSG=@+ :are supported", ":srv 376 me :End of MOTD"),
        )
        h.server.send(":alice!a@h BATCH +ml draft/multiline @#c")
        h.server.send("@batch=ml :alice!a@h PRIVMSG @#c :first")
        h.server.send("@batch=ml :alice!a@h PRIVMSG @#c :second")
        h.server.send(":srv BATCH -ml")
        val m = h.await<IrcEvent.ChatMessage> { it.from == "alice" }
        assertEquals("#c", m.target)
        assertFalse(m.isPrivate)
        assertEquals("first\nsecond", m.text)
    }

    // The writer's lanes.

    @Test
    fun aBackgroundLineHeldForTypedOnesIsntLostWhenAScriptLineIsHeldToo() {
        // Paced, as a network is, so the background and script lines wait their turn.
        val h = harness(configure = { it.copy(isBouncer = false, sendPace = SendPace.QUICK) })
        // Past the burst, so what's queued next waits.
        h.run { repeat(6) { h.client.sendRaw("PRIVMSG #c :line $it") } }
        h.run { h.client.sendBackground("NAMES #bg") }
        h.server.expect { it == "PRIVMSG #c :line 5" }
        // The background line is waiting: a script's line, then a typed one that goes ahead of it.
        h.run {
            withContext(IrcClient.AutomaticSend()) { h.client.sendRaw("PRIVMSG #c :from a script") }
            h.client.sendRaw("PRIVMSG #c :typed 1")
        }
        h.server.expect { it == "PRIVMSG #c :typed 1" }
        // The script's line is waiting now; another typed line goes ahead of it too.
        h.run { h.client.sendRaw("PRIVMSG #c :typed 2") }
        val order = List(3) { h.server.expect { it.startsWith("PRIVMSG") || it.startsWith("NAMES") } }
        assertEquals(listOf("PRIVMSG #c :typed 2", "PRIVMSG #c :from a script", "NAMES #bg"), order)
    }

    @Test
    fun capabilitiesChangingWhileOtherThreadsReadThemThrowNothing() {
        // Not set as a bouncer, so whether it is one is read from the capabilities each time.
        val h = harness(configure = { it.copy(isBouncer = false, sendPace = SendPace.OFF) })
        // The read loop takes capabilities offered and withdrawn, as a server's CAP NEW and DEL,
        // while this thread reads them as the writer and senders do.
        val lines = (0 until 3_000).flatMap { listOf(":srv CAP me NEW :x$it=v", ":srv CAP me DEL :x$it") }
        Thread { lines.forEach { h.server.send(it) } }.start()
        var thrown: Throwable? = null
        val deadline = System.currentTimeMillis() + 3_000
        while (thrown == null && System.currentTimeMillis() < deadline) {
            try {
                h.client.isBouncer
                h.client.hasCap("echo-message")
                h.client.capValue("x1")
                h.client.offeredCaps()
            } catch (t: Throwable) {
                thrown = t
            }
        }
        assertNull(thrown)
    }
}
