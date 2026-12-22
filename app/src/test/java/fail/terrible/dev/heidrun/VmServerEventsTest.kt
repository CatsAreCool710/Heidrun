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

/** What the server's events do in the app: refusals, oper, lists, the MOTD, raw log, nick changes. */
class VmServerEventsTest : VmTest() {
    private fun VmHarness.conn() = vm.state.value.connections[netId]!!

    @Test
    fun aJoinRefusalShowsWhereYouAreWithItsSound() {
        val h = app(settings = { copy(appSoundsEnabled = true) })
        h.join("#a", "me")
        h.look("#a")
        h.clearSounds()
        // Not a channel you have open: said where you are.
        h.hear(":srv 474 me #b :Cannot join channel (+b)")
        h.waitFor { h.lines("#a").any { it == "*** Cannot join channel (+b)" } }
        assertTrue(h.played(AppSound.BANNED))
        // One you have: said there.
        h.look("*server*")
        h.pastTheSoundGap()
        h.hear(":srv 475 me #a :Cannot join channel (+k)")
        h.waitFor { h.lines("#a").any { it == "*** Cannot join channel (+k)" } }
        assertTrue(h.played(AppSound.LOCKED))
        assertFalse(h.lines("*server*").any { "Cannot join" in it })
    }

    @Test
    fun becomingAnOperAndLosingIt() {
        val h = app()
        h.hear(":srv 381 me :You are now an IRC operator")
        h.waitFor { h.conn().isIrcOper }
        assertTrue(h.lines("*server*").any { it == "*** You are now an IRC operator" })
        h.hear(":me!u@h MODE me :-o")
        h.waitFor { !h.conn().isIrcOper }
    }

    @Test
    fun exceptionAndInviteListsAreKept() {
        val h = app()
        h.join("#c", "me")
        val key = h.vm.bufKey(h.netId, "#c")
        h.hear(":srv 348 me #c *!*@ok.example op 1700000000")
        h.hear(":srv 348 me #c *!*@ok.example op 1700000000")
        h.waitFor { h.vm.state.value.exceptlists[key]?.size == 1 }
        val e = h.vm.state.value.exceptlists[key]!!.single()
        assertEquals("*!*@ok.example", e.mask)
        assertEquals("op", e.setBy)
        assertEquals(1_700_000_000_000L, e.setAtMs)
        assertEquals(true, h.vm.state.value.exceptlistLoading[key])
        h.hear(":srv 349 me #c :End of Channel Exception List")
        h.waitFor { h.vm.state.value.exceptlistLoading[key] == false }

        h.hear(":srv 346 me #c *!*@friend.example op 1700000000")
        h.waitFor { h.vm.state.value.invexlists[key]?.map { it.mask } == listOf("*!*@friend.example") }
        h.hear(":srv 347 me #c :End of Channel Invite List")
        h.waitFor { h.vm.state.value.invexlistLoading[key] == false }
    }

    @Test
    fun commandsOnConnectRunInOrderWithTheirWaits() {
        val h = app(profile = {
            copy(autoCommandDelaySeconds = 1, autoCommandsText = "  /msg bob first ;wait 1  \n\nPRIVMSG carol :second\n")
        })
        h.waitFor { h.lines("*server*").any { it == "*** " + h.ctx.getString(R.string.vm_waiting_autojoin, "1") } }
        h.sent { it == "PRIVMSG bob :first" }
        h.waitFor { h.lines("*server*").any { it == "*** " + h.ctx.getString(R.string.vm_waiting, "1") } }
        h.sent { it == "PRIVMSG carol :second" }
        val sent = h.server.pending()
        assertTrue(sent.indexOf("PRIVMSG bob :first") < sent.indexOf("PRIVMSG carol :second"))
        // The wait is taken off, not sent.
        assertFalse(sent.any { ";wait" in it })
    }

    @Test
    fun userModesOnConnectAreSetBeforeTheCommands() {
        val h = app(profile = { copy(connectModes = " x-w ", autoCommandsText = "/msg bob first") })
        h.sent { it == "MODE me +x-w" }
        h.sent { it == "PRIVMSG bob :first" }
        val sent = h.server.pending()
        assertTrue(sent.indexOf("MODE me +x-w") < sent.indexOf("PRIVMSG bob :first"))
    }

    @Test
    fun userModesOnConnectAreOnlyModes() {
        val h = app(profile = { copy(connectModes = "+x\r\nQUIT :bye") })
        h.sent { it == "MODE me +xQUITbye" }
        assertFalse(h.server.pending().any { it.startsWith("QUIT") })
    }

    @Test
    fun theMotdIsHiddenOnConnectButShownWhenAskedFor() {
        val h = app(
            welcome = listOf(":srv 001 me :Welcome", ":srv 375 me :- srv Message of the day -", ":srv 372 me :- Be nice",
                ":srv 376 me :End of MOTD"),
            settings = { copy(hideMotdOnConnect = true) },
        )
        h.hear(":srv NOTICE me :settled")
        h.waitFor { h.lines("*server*").any { "settled" in it } }
        assertFalse(h.lines("*server*").any { "Be nice" in it })
        // Sent again unasked, it's still left out.
        h.hear(":srv 372 me :- Unasked")
        h.hear(":srv 376 me :End of MOTD")
        h.hear(":srv NOTICE me :settled again")
        h.waitFor { h.lines("*server*").any { "settled again" in it } }
        assertFalse(h.lines("*server*").any { "Unasked" in it })

        h.vm.sendInput("/motd", h.vm.bufKey(h.netId, "*server*"))
        h.sent { it == "MOTD" }
        h.hear(":srv 375 me :- srv Message of the day -")
        h.hear(":srv 372 me :- Be nice")
        h.hear(":srv 376 me :End of MOTD")
        h.waitFor { h.lines("*server*").any { "Be nice" in it } }
    }

    @Test
    fun theRawLogHasBothDirections() {
        val h = app(settings = { copy(rawLog = true) })
        h.join("#c", "me")
        val raw = h.lines(h.vm.RAW_BUFFER)
        assertTrue(raw.any { it == "<< :srv 001 me :Welcome" })
        assertTrue(raw.any { it == ">> NICK me" })
    }

    @Test
    fun aLagReadingIsShown() {
        val h = app()
        h.vm.handleEvent(h.netId, IrcEvent.LagUpdated(250))
        assertEquals(250L, h.conn().lagMs)
        h.vm.handleEvent(h.netId, IrcEvent.LagUpdated(null))
        assertEquals(null, h.conn().lagMs)
    }

    @Test
    fun aNickChangeCarriesAwayButNotTyping() {
        val h = app(caps = "echo-message away-notify message-tags")
        h.join("#c", "bob")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        val key = h.vm.bufKey(h.netId, "#c")
        h.waitFor { h.vm.state.value.nicklists[key].orEmpty().any { it.endsWith("bob") } }
        h.hear("@+typing=active :bob!b@h TAGMSG #c")
        h.waitFor { "bob" in h.vm.state.value.buffers[key]!!.typingNicks }
        h.hear(":bob!b@h AWAY :lunch")
        h.waitFor { "bob" in h.conn().awayNicks }

        h.hear(":bob!b@h NICK Bobby")
        h.waitFor { h.vm.state.value.nicklists[key].orEmpty().any { it.endsWith("Bobby") } }
        assertFalse(h.vm.state.value.nicklists[key]!!.any { it.endsWith("bob") })
        assertFalse("bob" in h.vm.state.value.buffers[key]!!.typingNicks)
        assertTrue("bobby" in h.conn().awayNicks)
        assertFalse("bob" in h.conn().awayNicks)
        assertTrue(h.lines("#c").any { "bob is now known as Bobby" in it })
    }
}
