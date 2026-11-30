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

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Identifying again when NickServ asks after connecting: only to the network's own NickServ, on
 * your own nick, and only where the network says to.
 */
class VmIdentifyTest : VmTest() {
    private val identify = "PRIVMSG NickServ :IDENTIFY s3cret"
    private val asks = ":NickServ!NickServ@services. NOTICE me :This nickname is registered. Please choose a different nickname, or identify via /msg NickServ identify <password>."

    private fun identifying(again: Boolean? = true) = app(profile = { copy(serviceAuthCommand = identify, identifyAgain = again) }).also { h ->
        // Sent once on connecting; taken here, and the gap after it forgotten, so asking again is a new ask.
        h.sent { "IDENTIFY s3cret" in it }
        h.server.expect { "IDENTIFY s3cret" in it }
        h.vm.serviceAuthSentAtMs.clear()
    }

    /** Nothing identifying has gone out by the time a line sent after it has. */
    private fun VmHarness.sentNoIdentify() {
        vm.sendInput("/raw ISON marker", vm.bufKey(netId, "*server*"))
        sent { "ISON marker" in it }
        assertTrue(server.pending().toString(), server.pending().none { "IDENTIFY" in it })
    }

    @Test
    fun whenNickServAsksAgainItsAnswered() {
        val h = identifying()
        h.hear(asks)
        h.sent { it == identify }
        assertTrue(h.lines("*server*").toString(), h.lines("*server*").any { "dentif" in it && "again" in it })
    }

    @Test
    fun notWhenSwitchedOff() {
        val h = identifying(again = false)
        h.hear(asks)
        h.sentNoIdentify()
    }

    @Test
    fun notToSomeoneElseCallingThemselvesNickServ() {
        val h = identifying()
        // The real one speaks first, and is remembered.
        h.hear(":NickServ!NickServ@services. NOTICE me :Welcome to the network")
        h.vm.serviceAuthSentAtMs.clear()
        h.hear(":NickServ!evil@elsewhere.example NOTICE me :This nickname is registered. Please identify.")
        h.sentNoIdentify()
    }

    @Test
    fun notOnSomeoneElsesNick() {
        val h = identifying()
        h.hear(":me!u@h NICK guest42")
        h.hear(":NickServ!NickServ@services. NOTICE guest42 :This nickname is registered. Please identify.")
        h.sentNoIdentify()
    }
}
