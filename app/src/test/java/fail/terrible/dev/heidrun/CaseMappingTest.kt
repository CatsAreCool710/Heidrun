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

import fail.terrible.dev.heidrun.data.IgnoreRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Names are compared as the server compares them: under rfc1459, `[` is `{`'s capital. */
class CaseMappingTest {

    private val rfc = { s: String -> ircCasefold(s, "rfc1459") }

    @Test
    fun ignoreMatchesByTheServersCaseRules() {
        assertTrue(IgnoreRules.matches("foo[m]", "Foo{m}", null, rfc))
        assertTrue(IgnoreRules.matches("foo[*", "FOO{x}", null, rfc))
    }

    @Test
    fun watchStatusFoldsTheNick() {
        val conn = NetConnState(watchOnline = setOf(ircCasefold("bob[away]", "rfc1459")), watchOffline = setOf("carol"))
        assertEquals(true, conn.watchStatus("Bob{AWAY}"))
        assertEquals(false, conn.watchStatus("Carol"))
        assertEquals(null, conn.watchStatus("dave"))
    }

    @Test
    fun aUnicodeCaseMappingFoldsLettersOnly() {
        // PRECIS (rfc7613, rfc8265) folds letters, Unicode ones too, but leaves [ and { apart:
        // a[b and a{b are two people there.
        for (cm in listOf("rfc7613", "rfc8265")) {
            assertEquals("äbc[d]", ircCasefold("ÄBC[D]", cm))
            assertTrue(ircCasefold("a[b", cm) != ircCasefold("a{b", cm))
            assertTrue(ircCasefold("a^b", cm) != ircCasefold("a~b", cm))
        }
        // rfc1459 still folds them together.
        assertEquals(ircCasefold("a{b", "rfc1459"), ircCasefold("A[B", "rfc1459"))
        // rfc1459-strict, however it's spelt, folds the brackets but not ^ and ~.
        for (cm in listOf("rfc1459-strict", "strict-rfc1459")) {
            assertEquals(ircCasefold("a{b", cm), ircCasefold("A[B", cm))
            assertTrue(ircCasefold("a^b", cm) != ircCasefold("a~b", cm))
        }
    }
}
