/*
* HexDroidIRC - An IRC Client for Android
* Copyright (C) 2026 boxlabs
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


package com.boxlabs.hexdroid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
