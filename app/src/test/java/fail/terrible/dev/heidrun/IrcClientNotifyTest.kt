/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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
import org.junit.Assert.assertTrue
import org.junit.Test

/** The notify list by MONITOR, WATCH or ISON, whichever the server offers. */
class IrcClientNotifyTest {

    private val harnesses = mutableListOf<IrcTestHarness>()

    private fun server(isupport: String) = IrcTestHarness(
        "echo-message",
        listOf(
            ":srv 001 me :Welcome",
            ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ $isupport :are supported",
            ":srv 376 me :End of MOTD",
        ),
    ).also { harnesses += it }

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    private fun IrcTestHarness.status(nick: String, online: Boolean) =
        await<IrcEvent.MonitorStatus> { it.nick == nick && it.online == online }

    @Test
    fun callerIdNumericsAreReadable() {
        val h = server("CALLERID=g")
        h.server.send(":srv 718 me spammer s@host.example :is messaging you, and you have umode +g.")
        val blocked = h.await<IrcEvent.ServerText> { it.code == "718" }
        // Strings are stubbed as "s<id>" in tests; the nick and host must still be passed in.
        assertFalse(blocked.text.startsWith("[718]"))
        h.server.send(":srv 457 me alice :is already on your accept list")
        h.await<IrcEvent.ServerText> { it.code == "457" && !it.text.startsWith("[457]") }
    }

    @Test
    fun silenceFollowsTheIgnoreListOnceTheMotdIsOver() {
        val h = server("SILENCE=2")
        h.run { h.client.silenceSync(listOf("troll!*@*", "*!*@spam.example", "third!*@*")) }
        // Only as many as the server allows.
        assertEquals("SILENCE +troll!*@*", h.server.expect { it.startsWith("SILENCE") })
        assertEquals("SILENCE +*!*@spam.example", h.server.expect { it.startsWith("SILENCE") })
        // Unignoring someone takes them off, and makes room for the next.
        h.run { h.client.silenceSync(listOf("*!*@spam.example", "third!*@*")) }
        assertEquals("SILENCE -troll!*@*", h.server.expect { it.startsWith("SILENCE") })
        assertEquals("SILENCE +third!*@*", h.server.expect { it.startsWith("SILENCE") })
        // The server's echo of the change isn't shown as anything.
        h.server.send(":me!u@h SILENCE +third!*@*")
        h.sync("synced")
        assertFalse(h.events.any { it is IrcEvent.ChatMessage || (it is IrcEvent.ServerText && it.text.contains("SILENCE +")) })
    }

    @Test
    fun silenceIsLeftAloneWithoutServerSupport() {
        val h = server("NICKLEN=30")
        h.run { h.client.silenceSync(listOf("troll!*@*")) }
        h.sync("synced")
        assertFalse(h.server.pending().any { it.startsWith("SILENCE") })
    }

    @Test
    fun onlyEntriesDroppingAllPrivateTrafficAreSilenced() {
        val p = fail.terrible.dev.heidrun.data.NetworkProfile(
            id = "n", name = "n", host = "h", port = 6697, useTls = true, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r",
            saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList(),
            ignoredNicks = listOf("troll", "*!*@spam.example", "chatty", "*", "*!*@*"),
            ignoreLevels = mapOf("chatty" to setOf(fail.terrible.dev.heidrun.data.IgnoreType.CHANNEL)),
        )
        assertEquals(listOf("troll!*@*", "*!*@spam.example"), silenceMasks(p))
    }

    @Test
    fun olderServersAreAskedForFullNamesByProtoctl() {
        // userhost-in-names is off by default, so only NAMESX is asked for.
        val h = server("NAMESX UHNAMES")
        assertEquals("PROTOCTL NAMESX", h.server.expect { it.startsWith("PROTOCTL") })
    }

    @Test
    fun protoctlIsntSentWhenTheCapabilitiesDoIt() {
        val h = IrcTestHarness(
            "echo-message multi-prefix userhost-in-names",
            listOf(":srv 001 me :Welcome", ":srv 005 me CHANTYPES=# NAMESX UHNAMES :are supported", ":srv 376 me :End"),
        ).also { harnesses += it }
        h.sync("registered")
        assertFalse(h.server.pending().any { it.startsWith("PROTOCTL") })
    }

    @Test
    fun monitorIsUsedWhenOffered() {
        val h = server("MONITOR=100")
        h.run { h.client.notifyStart(listOf("alice", "bob")) }
        assertEquals("MONITOR + alice,bob", h.server.expect { it.startsWith("MONITOR") })
        assertEquals(NotifyMethod.MONITOR, h.client.notifyMethod())
    }

    @Test
    fun changesMadeAsYouConnectOutlastTheSavedList() {
        val h = server("MONITOR=100")
        // Added and removed before the saved list, not yet updated, is handed over.
        h.run {
            h.client.notifyAdd("dave")
            h.client.notifyRemove("bob")
            h.client.notifyStart(listOf("alice", "bob"))
        }
        assertEquals("MONITOR + dave,alice", h.server.expect { it.startsWith("MONITOR") })
    }

    @Test
    fun watchIsUsedWithoutMonitor() {
        val h = server("WATCH=128")
        h.run { h.client.notifyStart(listOf("alice", "bob")) }
        assertEquals("WATCH +alice +bob", h.server.expect { it.startsWith("WATCH") })
        h.server.send(":srv 604 me alice a host.example 1700000000 :is online")
        h.server.send(":srv 605 me bob * * 0 :is offline")
        h.status("alice", true).let { assertEquals("host.example", it.host) }
        h.status("bob", false)
        h.server.send(":srv 600 me bob b host 1700000100 :logged online")
        h.status("bob", true)
        h.server.send(":srv 601 me alice a host 1700000200 :logged offline")
        h.status("alice", false)
        h.run { h.client.notifyRemove("bob") }
        assertEquals("WATCH -bob", h.server.expect { it.startsWith("WATCH") })
        h.server.send(":srv 602 me bob b host 0 :stopped watching")
        h.sync("done")
        assertFalse(h.events.any { it is IrcEvent.ServerText && it.code in setOf("600", "601", "602", "604", "605") })
    }

    @Test
    fun aFullWatchListAndWatchSAreSaidPlainly() {
        val h = server("WATCH=2")
        // Unreal and Bahamut: <client> <nick> :Maximum size for WATCH-list is <n> entries.
        h.server.send(":srv 512 me carol :Maximum size for WATCH-list is 2 entries")
        h.await<IrcEvent.ServerText> { it.text == "s${R.string.core_watch_list_full_rejected}" }
        // WATCH S typed by hand: a count, the list over one or more 606 lines, then 607.
        h.server.send(":srv 603 me :You have 2 and are on 0 WATCH entries")
        h.server.send(":srv 606 me : alice bob")
        h.server.send(":srv 607 me S :End of WATCH S")
        h.waitFor { h.events.count { it is IrcEvent.ServerText && it.text == "s${R.string.core_watch_list}" } == 1 }
        h.server.send(":srv 607 me S :End of WATCH S")
        h.await<IrcEvent.ServerText> { it.text == "s${R.string.core_watch_empty}" }
        // WATCH L's answer is its 604 and 605 lines, so its end adds nothing.
        h.server.send(":srv 607 me L :End of WATCH L")
        h.sync("done")
        assertEquals(1, h.events.count { it is IrcEvent.ServerText && it.text == "s${R.string.core_watch_empty}" })
        assertFalse(h.events.any { it is IrcEvent.ServerText && it.code in setOf("512", "606", "607") })
    }

    @Test
    fun isonIsPolledWithNeitherAndReportsChanges() {
        val h = server("NICKLEN=30")
        // Who's on is the server's to say, as it answers each ISON.
        h.server.state.user("Alice")
        h.run { h.client.notifyStart(listOf("alice", "bob", "carol")) }
        assertEquals("ISON alice bob carol", h.server.expect { it.startsWith("ISON") })
        h.status("alice", true)
        h.status("bob", false)
        h.status("carol", false)

        // The next poll reports only what changed.
        val before = h.events.count { it is IrcEvent.MonitorStatus }
        h.server.send(":Alice!u@h QUIT :bye")
        h.server.state.user("bob")
        h.run { h.client.notifyAdd("dave") }
        h.server.expect { it.startsWith("ISON") }
        h.status("bob", true)
        h.status("alice", false)
        h.status("dave", false)
        h.sync("polled")
        assertEquals(before + 3, h.events.count { it is IrcEvent.MonitorStatus })
        // The polls aren't shown; a /ison typed by hand is.
        assertFalse(h.events.any { it is IrcEvent.ServerText && it.code == "303" })
        h.server.send(":srv 303 me :someone")
        h.await<IrcEvent.ServerText> { it.code == "303" && it.text == "[303] someone" }
    }

    @Test
    fun aTypedIsonThatGoesFirstIsAnsweredAsTyped() {
        // Paced, as a network is, so the poll waits in the background lane.
        val h = IrcTestHarness(
            "echo-message",
            listOf(":srv 001 me :Welcome", ":srv 005 me CHANTYPES=# NICKLEN=30 :are supported", ":srv 376 me :End of MOTD"),
            configure = { it.copy(isBouncer = false, sendPace = SendPace.QUICK) },
        ).also { harnesses += it }
        h.server.state.user("zed")
        // Past the burst, so what's queued next waits its turn.
        h.run { repeat(7) { h.client.sendRaw("PRIVMSG #c :line $it") } }
        h.run { h.client.notifyStart(listOf("alice")) }
        // Typed after the poll was queued, but sent before it.
        h.run { h.client.sendRaw("ISON zed") }
        val order = listOf(h.server.expect { it.startsWith("ISON") }, h.server.expect { it.startsWith("ISON") })
        assertEquals(listOf("ISON zed", "ISON alice"), order)
        h.await<IrcEvent.ServerText> { it.code == "303" && "zed" in it.text }
        h.status("alice", false)
    }

    @Test
    fun isonIsPolledOnTheBeatThePingsKeep() {
        val beat = 1_000L
        val h = IrcTestHarness(
            "echo-message",
            listOf(":srv 001 me :Welcome", ":srv 005 me CHANTYPES=# NICKLEN=30 :are supported", ":srv 376 me :End of MOTD"),
            setup = { it.isonIntervalForTestMs = beat },
        ).also { harnesses += it }
        fun nowMs() = System.nanoTime() / 1_000_000
        // Handed over half a beat after a beat, so the first poll goes then; the next ones wait
        // for the beat rather than a whole interval from it.
        while (Math.floorMod(nowMs(), beat) !in 500L..510L) Thread.sleep(1)
        h.run { h.client.notifyStart(listOf("alice")) }
        h.server.expect { it.startsWith("ISON") }
        val polled = List(2) { h.server.expect { it.startsWith("ISON") }; nowMs() }
        for (t in polled) assertTrue("polled at $polled", Math.floorMod(t, beat) < 200)
    }
}
