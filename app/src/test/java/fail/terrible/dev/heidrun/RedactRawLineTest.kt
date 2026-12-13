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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class RedactRawLineTest {

    @Test
    fun servicesLoginsAreHidden() {
        assertEquals("PRIVMSG NickServ :IDENTIFY <hidden>", redactRawLine("PRIVMSG NickServ :IDENTIFY hunter2"))
        assertEquals("PRIVMSG NickServ :ID <hidden>", redactRawLine("PRIVMSG NickServ :ID hunter2"))
        // Undernet's X, and X3's own nick for what other services call ChanServ.
        assertEquals("PRIVMSG x@channels.undernet.org :LOGIN <hidden>", redactRawLine("PRIVMSG x@channels.undernet.org :LOGIN alice hunter2"))
        assertEquals("PRIVMSG X3 :AUTH <hidden>", redactRawLine("PRIVMSG X3 :AUTH alice hunter2"))
        assertEquals("NS ID <hidden>", redactRawLine("NS ID hunter2"))
        assertEquals("PRIVMSG #chan :ID card", redactRawLine("PRIVMSG #chan :ID card"))
    }

    @Test
    fun channelKeysAreHidden() {
        assertEquals("JOIN #a,#b <hidden>", redactRawLine("JOIN #a,#b k1,k2"))
        assertEquals("JOIN #a", redactRawLine("JOIN #a"))
        // A received extended-join carries an account, not a key.
        assertEquals(":n!u@h JOIN #a acct :Real Name", redactRawLine(":n!u@h JOIN #a acct :Real Name"))
        assertEquals("MODE #a +k <hidden>", redactRawLine("MODE #a +k secret"))
        assertEquals(":op!u@h MODE #a +lk <hidden>", redactRawLine(":op!u@h MODE #a +lk 10 secret"))
        assertEquals("MODE #a +l 10", redactRawLine("MODE #a +l 10"))
        assertEquals("MODE #a", redactRawLine("MODE #a"))
        assertEquals(":srv 324 me #a +knt <hidden>", redactRawLine(":srv 324 me #a +knt secret"))
        assertEquals(":srv 324 me #a +nt", redactRawLine(":srv 324 me #a +nt"))
    }

    @Test
    fun aServicesPasswordIsHiddenInTheSentLine() {
        assertEquals("IDENTIFY <hidden>", redactServiceText("NickServ", "IDENTIFY hunter2"))
        assertEquals("SET <hidden>", redactServiceText("nickserv", "SET PASSWORD hunter2"))
        assertEquals("hello there", redactServiceText("NickServ", "hello there"))
        assertEquals("IDENTIFY me", redactServiceText("alice", "IDENTIFY me"))
    }

    @Test
    fun theServerBuffersLogHidesPasswordsAndLeavesOutWhatPeopleSay() {
        // The server's own lines are kept as they came.
        assertEquals(":srv 001 me :Welcome", serverLogLine(":srv 001 me :Welcome"))
        assertEquals(":srv NOTICE me :*** Looking up your hostname", serverLogLine(":srv NOTICE me :*** Looking up your hostname"))
        assertEquals(":NickServ!NickServ@services. NOTICE me :You are now identified", serverLogLine(":NickServ!NickServ@services. NOTICE me :You are now identified"))
        // What people say is their conversation's, which has its own logging switches.
        assertEquals(null, serverLogLine("@time=2026-01-01T00:00:00.000Z :bob!b@h PRIVMSG me :a private word"))
        assertEquals(null, serverLogLine(":bob!b@h PRIVMSG #c :hello"))
        assertEquals(null, serverLogLine(":bob!b@h NOTICE me :psst"))
        assertEquals(null, serverLogLine("@+typing=active :bob!b@h TAGMSG me"))
        // Our own message to a service, echoed back, has its password in it.
        assertEquals(null, serverLogLine(":me!u@h PRIVMSG NickServ :IDENTIFY hunter2"))
        // A password in a line that is kept is hidden, as in the raw view.
        assertEquals(redactRawLine(":bob!b@h MODE #c +k sekrit"), serverLogLine(":bob!b@h MODE #c +k sekrit"))
        assertFalse(serverLogLine(":bob!b@h MODE #c +k sekrit")!!.contains("sekrit"))
    }

    @Test
    fun anActionIsOneWhateverItsCaseAndWithNoWords() {
        assertEquals("waves", ctcpActionBody("\u0001ACTION waves\u0001"))
        // Cut off by the server before its closing mark.
        assertEquals("waves", ctcpActionBody("\u0001ACTION waves"))
        assertEquals("waves", ctcpActionBody("\u0001action waves\u0001"))
        assertEquals("", ctcpActionBody("\u0001ACTION\u0001"))
        // Not actions: another CTCP, and ordinary words.
        assertNull(ctcpActionBody("\u0001ACTIONS speak\u0001"))
        assertNull(ctcpActionBody("\u0001VERSION\u0001"))
        assertNull(ctcpActionBody("ACTION waves"))
    }
}
