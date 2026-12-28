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
import org.junit.Assert.assertNull
import org.junit.Test

/** /kline and /dline with a time: where each server reads it, and in what unit. */
class ServerBanTimeTest {
    private val harnesses = mutableListOf<IrcTestHarness>()

    /** What [command] sends on a server whose 004 says [version] and that supports [isupport]. */
    private fun sent(command: String, version: String, isupport: String = "NICKLEN=30"): String {
        val h = IrcTestHarness("echo-message", echoes = false, simulate = false).also { harnesses += it }
        h.server.send(":srv 004 me srv $version ab cd")
        h.server.send(":srv 005 me $isupport :are supported")
        h.sync("welcome")
        h.run { h.client.handleSlashCommand(command, "#c") }
        return h.server.expect { it.contains("LINE ") }
    }

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    @Test
    fun whereTheTimeComesFirstItIsPutFirstInMinutes() {
        assertEquals("KLINE 1440 *@bad.example :no spam  pls", sent("kline *@bad.example 1d no spam  pls", "solanum-1.0-dev"))
        assertEquals("DLINE 120 192.0.2.7 :scans", sent("dline 192.0.2.7 2h scans", "charybdis-4.1.2"))
        assertEquals("KLINE 30 *@bad.example :spam", sent("kline *@bad.example 30 spam", "ircd-ratbox-3.0.10"))
        assertEquals("KLINE 0 *@bad.example :for good", sent("kline *@bad.example 0 for good", "hybrid-1:8.2.43"))
        assertEquals("KLINE 90 *@bad.example :spam", sent("kline *@bad.example 1h30m spam", "bahamut-2.2.4"))
        assertEquals("KLINE 1440 *@bad.example", sent("kline *@bad.example 1d", "solanum-1.0-dev"))
        // Typed first already: only its unit changes, as most of these read minutes alone.
        assertEquals("KLINE 1440 *@bad.example :spam", sent("kline 1d *@bad.example spam", "charybdis-4.1.2"))
    }

    @Test
    fun ergoWantsTheUnitToo() {
        assertEquals("KLINE 30m *!*@bad.example :spam", sent("kline *!*@bad.example 30 spam", "ergo-2.14.0"))
        assertEquals("DLINE 1440m 192.0.2.0/24 :spam", sent("dline 192.0.2.0/24 1d spam", "ergo-2.14.0"))
        // Its own words before the time are left as typed.
        assertEquals("KLINE myself 1d :*!*@bad.example spam", sent("kline myself 1d *!*@bad.example spam", "ergo-2.14.0"))
    }

    @Test
    fun aBouncerThatHidesTheServersVersionStillGetsTheRightOrder() {
        assertEquals("KLINE 1440 *@bad.example :spam", sent("kline *@bad.example 1d spam", "soju", "EXTBAN=$,ajrxz"))
        assertEquals("KLINE 1440m *@bad.example :spam", sent("kline *@bad.example 1d spam", "soju", "EXTBAN=,m"))
    }

    @Test
    fun elsewhereItGoesAsTyped() {
        assertEquals("KLINE *@bad.example 1d :spam", sent("kline *@bad.example 1d spam", "UnrealIRCd-6.1.9", "EXTBAN=~,aqT"))
        assertEquals("KLINE *@bad.example 1d :spam", sent("kline *@bad.example 1d spam", "InspIRCd-4", "EXTBAN=,ARUam"))
        assertEquals("GLINE *@bad.example 1d :spam", sent("gline *@bad.example 1d spam", "solanum-1.0-dev"))
        // No time given: nothing to move.
        assertEquals("KLINE *@bad.example bad :spam", sent("kline *@bad.example bad spam", "solanum-1.0-dev"))
    }

    @Test
    fun aTimeIsReadInMinutes() {
        assertEquals(0L, banMinutes("0"))
        assertEquals(45L, banMinutes("45"))
        assertEquals(1L, banMinutes("20s"))
        assertEquals(1_530L, banMinutes("1D1h30m"))
        assertEquals(43_200L, banMinutes("1mo"))
        for (s in listOf("", "*@host", "192.0.2.7", "d", "1x", "bad", "1d!")) assertNull(s, banMinutes(s))
    }
}
