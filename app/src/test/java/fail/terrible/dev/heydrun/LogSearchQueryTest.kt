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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** What a search is read as: words, a phrase, from:nick and in:#channel. */
class LogSearchQueryTest {
    @Test
    fun fromAndInAreTakenOutOfTheWords() {
        val q = LogSearch.parse("rust \"build fails\" from:<Alice> in:#rust")
        assertEquals(listOf("rust", "build fails"), q.terms)
        assertEquals("alice", q.from)
        assertEquals("#rust", q.inBuffer)
    }

    @Test
    fun inAloneIsASearch() {
        assertFalse(LogSearch.parse("in:#rust").isEmpty)
    }
}
