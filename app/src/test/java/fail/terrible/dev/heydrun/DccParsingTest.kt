/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DccParsingTest {
    private fun send(body: String) = parseDccSend("\u0001DCC SEND $body\u0001")

    @Test
    fun unquotedNameWithoutSpaces() {
        val o = send("notes.txt 3232235777 5000 1234")!!
        assertEquals("notes.txt", o.filename)
        assertEquals(5000, o.port)
        assertEquals(1234L, o.size)
    }

    @Test
    fun unquotedNameWithSpaces() {
        val o = send("my holiday notes.txt 3232235777 5000 1234")!!
        assertEquals("my holiday notes.txt", o.filename)
        assertEquals(5000, o.port)
        assertEquals(1234L, o.size)
    }

    @Test
    fun unquotedNameWithSpacesAndPassiveToken() {
        val o = send("my file.txt 3232235777 0 1234 77")!!
        assertEquals("my file.txt", o.filename)
        assertEquals(0, o.port)
        assertEquals(77L, o.token)
    }

    @Test
    fun quotedNameStillWorks() {
        val o = send("\"my file.txt\" 3232235777 5000 1234")!!
        assertEquals("my file.txt", o.filename)
    }

    @Test
    fun missingFieldsAreRejected() {
        assertNull(send("notes.txt 3232235777"))
    }

    private fun chat(body: String) = parseDccChat("\u0001DCC $body\u0001")

    @Test
    fun activeChatOffer() {
        val o = chat("CHAT chat 3232235777 5000")!!
        assertEquals("192.168.1.1", o.ip)
        assertEquals(5000, o.port)
        assertNull(o.token)
        assertEquals(false, o.isPassive)
    }

    @Test
    fun passiveChatOfferNeedsAToken() {
        val o = chat("CHAT chat 0 0 1234")!!
        assertEquals(true, o.isPassive)
        assertEquals(1234L, o.token)
        assertNull(chat("CHAT chat 3232235777 0"))
    }

    @Test
    fun passiveChatReplyKeepsItsToken() {
        val o = chat("SCHAT chat 3232235777 5001 1234")!!
        assertEquals(5001, o.port)
        assertEquals(1234L, o.token)
        assertEquals(true, o.secure)
        assertEquals(false, o.isPassive)
    }

    @Test
    fun offersAreCappedPerSenderAndInAll() {
        val three = List(3) { "net" to "Eve" }
        assertTrue(tooManyDccOffers(three, "net", "eve"))
        assertFalse(tooManyDccOffers(three, "net", "alice"))
        assertFalse(tooManyDccOffers(three, "other", "eve"))
        assertTrue(tooManyDccOffers(List(20) { "net" to "n$it" }, "net", "alice"))
    }
}
