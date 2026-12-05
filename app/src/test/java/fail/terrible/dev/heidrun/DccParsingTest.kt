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

    @Test
    fun addressesAreTakenOnlyAsNumbersOrLiterals() {
        // The 32-bit form, a dotted quad, and an IPv6 literal, bracketed or not.
        assertEquals("192.168.1.1", send("a.txt 3232235777 5000 1")!!.ip)
        assertEquals("10.0.0.2", send("a.txt 10.0.0.2 5000 1")!!.ip)
        assertEquals("2001:db8::1", send("a.txt [2001:db8::1] 5000 1")!!.ip)
        assertEquals("2001:db8::1", send("a.txt 2001:db8::1 5000 1")!!.ip)
        // A host name would be looked up, outside a proxy; too large a number, or octet, isn't one.
        assertNull(send("a.txt example.com 5000 1"))
        assertNull(send("a.txt 4294967296 5000 1"))
        assertNull(send("a.txt 10.0.0.256 5000 1"))
        assertNull(send("a.txt fe80::1%wlan0 5000 1"))
        // A leading zero is read as octal by some systems and decimal by others: 010 is 8 or 10.
        assertNull(send("a.txt 010.0.0.1 5000 1"))
        assertNull(send("a.txt 192.168.001.1 5000 1"))
        assertNull(send("a.txt ::ffff:010.0.0.1 5000 1"))
        assertEquals("10.0.0.0", send("a.txt 10.0.0.0 5000 1")!!.ip)
    }

    @Test
    fun portsAndSizesOutOfRange() {
        assertNull(send("a.txt 3232235777 70000 1"))
        // Port 0 is a passive offer, which needs a token to answer.
        assertNull(send("a.txt 3232235777 0 1"))
        assertEquals(0L, send("a.txt 3232235777 5000 -5")!!.size)
    }

    @Test
    fun turboAndSecureOffers() {
        assertTrue(parseDccSend("\u0001DCC TSEND a.txt 3232235777 5000 1\u0001")!!.turbo)
        assertTrue(send("a.txt 3232235777 0 1 42T")!!.turbo)
        assertTrue(parseDccSend("\u0001DCC SSEND a.txt 3232235777 5000 1\u0001")!!.secure)
        assertNull(parseDccSend("\u0001DCC GET a.txt 3232235777 5000 1\u0001"))
    }

    @Test
    fun anOfferedNameLosesControlAndDirectionCharacters() {
        // A right-to-left override would show "invoice\u202Efdp.exe" as ending in .pdf.
        assertEquals("invoicefdp.exe", send("\"invoice\u202Efdp.exe\" 3232235777 5000 1")!!.filename)
        assertNull(send("\"\u202E\" 3232235777 5000 1"))
    }

    private fun resume(body: String) = parseDccResume("\u0001DCC RESUME $body\u0001")

    @Test
    fun resumeOfANameWithoutSpaces() {
        val r = resume("notes.txt 5000 1024")!!
        assertEquals("notes.txt", r.filename)
        assertEquals(5000, r.port)
        assertEquals(1024L, r.position)
        // Some clients echo the token on an active resume too.
        assertEquals(77L, resume("notes.txt 5000 1024 77")!!.token)
    }

    @Test
    fun resumeOfANameWithSpacesUnquoted() {
        val r = resume("my holiday notes.txt 5000 1024")!!
        assertEquals("my holiday notes.txt", r.filename)
        assertEquals(5000, r.port)
        assertEquals(1024L, r.position)
        val passive = resume("my file.txt 0 1024 77")!!
        assertEquals("my file.txt", passive.filename)
        assertEquals(0, passive.port)
        assertEquals(77L, passive.token)
        assertEquals("my file.txt", parseDccAccept("\u0001DCC ACCEPT my file.txt 5000 1024\u0001")!!.filename)
    }

    @Test
    fun resumeNeedsItsNumbers() {
        assertNull(resume("notes.txt 5000"))
        // A passive resume without its token can't be matched.
        assertNull(resume("notes.txt 0 1024"))
        assertNull(resume("notes.txt 5000 -1"))
        assertEquals("my file.txt", resume("\"my file.txt\" 5000 1024")!!.filename)
    }

    @Test
    fun aSavedNameStaysInTheDownloadsFolder() {
        assertEquals("passwd", dccSaveName("../../etc/passwd"))
        assertEquals("evil.bat", dccSaveName("C:\\Windows\\evil.bat"))
        assertEquals("dcc_download.bin", dccSaveName(".."))
        assertEquals("dcc_download.bin", dccSaveName("dir/"))
        assertEquals("a_b_c_.txt", dccSaveName("a:b*c?.txt"))
        assertEquals("ab.txt", dccSaveName("a\nb.txt"))
    }

    @Test
    fun aLongSavedNameKeepsItsExtension() {
        val saved = dccSaveName("x".repeat(300) + ".mkv")
        assertEquals(120, saved.length)
        assertTrue(saved, saved.endsWith(".mkv"))
        // A name without an extension is just shortened.
        assertEquals(120, dccSaveName("y".repeat(300)).length)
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
