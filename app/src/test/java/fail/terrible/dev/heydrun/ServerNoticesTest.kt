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

import fail.terrible.dev.heydrun.ServerNoteKind.BAN
import fail.terrible.dev.heydrun.ServerNoteKind.CONNECT
import fail.terrible.dev.heydrun.ServerNoteKind.EXIT
import fail.terrible.dev.heydrun.ServerNoteKind.FLOOD
import fail.terrible.dev.heydrun.ServerNoteKind.KILL
import fail.terrible.dev.heydrun.ServerNoteKind.LINK
import fail.terrible.dev.heydrun.ServerNoteKind.NETSPLIT
import fail.terrible.dev.heydrun.ServerNoteKind.NICK
import fail.terrible.dev.heydrun.ServerNoteKind.OPER
import fail.terrible.dev.heydrun.ServerNoteKind.OPER_FAILED
import fail.terrible.dev.heydrun.ServerNoteKind.OTHER
import fail.terrible.dev.heydrun.ServerNoteKind.UNBAN
import fail.terrible.dev.heydrun.ServerNoteKind.WHOIS
import org.junit.Assert.assertEquals
import org.junit.Test

/** Server notices from each server as their source writes them, recognised. */
class ServerNoticesTest {

    private fun check(line: String, kind: ServerNoteKind, vararg fields: Pair<String, String?>, json: String? = null) {
        val n = recogniseServerNotice(line, json)
        assertEquals(line, kind, n.kind)
        val got = mapOf("nick" to n.nick, "user" to n.user, "host" to n.host, "ip" to n.ip, "reason" to n.reason,
            "by" to n.by, "target" to n.target, "banType" to n.banType, "mask" to n.mask)
        for ((k, v) in fields) assertEquals("$k in $line", v, got[k])
    }

    @Test
    fun unrealircd6() {
        check("connect.LOCAL_CLIENT_CONNECT [info] Client connecting: alice (al@host.example) [192.0.2.4] secure",
            CONNECT, "nick" to "alice", "user" to "al", "host" to "host.example", "ip" to "192.0.2.4")
        check("connect.LOCAL_CLIENT_DISCONNECT [info] Client exiting: alice (al@host.example) [192.0.2.4] (Quit: bye)",
            EXIT, "nick" to "alice", "ip" to "192.0.2.4", "reason" to "Quit: bye")
        check("nick.LOCAL_NICK_CHANGE [info] Client alice!al@host.example has changed their nickname to alicia",
            NICK, "nick" to "alice", "target" to "alicia")
        check("oper.OPER_SUCCESS [info] alice!al@host.example is now an IRC Operator [oper-block: alice] [operclass: netadmin]",
            OPER, "nick" to "alice")
        check("kill.KILL_COMMAND [info] Client killed: bob!b@bad.example [by: alice] (spam)",
            KILL, "nick" to "bob", "by" to "alice", "reason" to "spam")
        check("tkl.TKL_ADD [info] G-Line added: '*@bad.example' [reason: spam] [by: alice!al@host.example] [duration: 1d]",
            BAN, "banType" to "G-Line", "mask" to "*@bad.example", "reason" to "spam", "by" to "alice!al@host.example")
        check("link.SQUIT [info] SQUIT leaf.example from alice (maintenance)", NETSPLIT)
        // The event's name decides, even where the words alone wouldn't.
        check("flood.FLOOD_BLOCKED [warn] Flood blocked (nick-flood) from bob!b@bad.example", FLOOD)
        check("oper.OPER_FAILED [warn] Failed OPER attempt by bob!b@bad.example [reason: wrong password]", OPER_FAILED)
    }

    @Test
    fun theJsonTagNamesItToo() {
        check("Client connecting: alice (al@host.example) [192.0.2.4]", CONNECT,
            json = """{"subsystem":"connect","event_id":"LOCAL_CLIENT_CONNECT"}""")
        check("Something new the words don't cover", KILL, json = """{"event_id":"KILL_COMMAND"}""")
    }

    @Test
    fun solanum() {
        check("*** Notice -- Client connecting: alice (al@host.example) [192.0.2.4] {users} <alice> [Alice]",
            CONNECT, "nick" to "alice", "ip" to "192.0.2.4")
        check("*** Notice -- Client exiting: alice (al@host.example) [Quit: bye] [192.0.2.4]",
            EXIT, "nick" to "alice", "reason" to "Quit: bye", "ip" to "192.0.2.4")
        check("*** Notice -- Nick change: From alice to alicia [al@host.example]", NICK, "nick" to "alice", "target" to "alicia")
        check("*** Notice -- alice is opering alice with privilege set admin", OPER, "nick" to "alice")
        check("*** Notice -- Netsplit hub.example <-> leaf.example (1S 120C) (Remote host closed the connection)",
            NETSPLIT, "target" to "hub.example <-> leaf.example")
        check("*** Notice -- Netjoin hub.example <-> leaf.example (1S 120C)", LINK)
    }

    @Test
    fun inspircd() {
        check("*** CONNECT: Client connecting on port 6697 (class main): alice!al@host.example (192.0.2.4) [Alice]",
            CONNECT, "nick" to "alice", "ip" to "192.0.2.4")
        check("*** QUIT: Client exiting: alice!al@host.example (192.0.2.4) [Quit: bye]",
            EXIT, "nick" to "alice", "reason" to "Quit: bye")
        check("*** Local kill by alice: bob!b@bad.example (spam)", KILL, "by" to "alice", "nick" to "bob", "reason" to "spam")
        check("*** alice failed to log into the admin oper account because they specified the wrong password.", OPER_FAILED, "nick" to "alice")
        check("*** Connect flooding from IP range 192.0.2.0/24 (10)", FLOOD)
    }

    @Test
    fun olderUnrealircdAsMircWithSpeechRead() {
        check("*** Notice -- Client connecting on port 6697: alice (al@host.example) [clients] [secure TLS_AES]",
            CONNECT, "nick" to "alice", "host" to "host.example")
        check("*** Notice -- Client exiting: alice (al@host.example) [Quit: bye]", EXIT, "nick" to "alice", "reason" to "Quit: bye")
        check("*** Notice -- bob (b@bad.example) did a /whois on you.", WHOIS, "nick" to "bob")
    }

    @Test
    fun ergo() {
        check("Client connected [alice] [u:al] [h:host.example] [ip:192.0.2.4] [r:Alice]",
            CONNECT, "nick" to "alice", "user" to "al", "ip" to "192.0.2.4")
        check("alice exited the network", EXIT, "nick" to "alice")
        check("alice changed nickname to alicia", NICK, "nick" to "alice", "target" to "alicia")
        check("alice removed K-Line for *@bad.example", UNBAN, "banType" to "K-Line", "mask" to "*@bad.example")
    }

    @Test
    fun anythingElseIsAPlainServerNotice() {
        check("*** Notice -- You are now an oper of nothing in particular here", OTHER)
    }
}
