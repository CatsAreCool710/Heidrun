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
import org.junit.Assert.assertNull
import org.junit.Test

/** /chanset mute's lengths. */
class MuteLengthTest {

    @Test
    fun lengthsInEachUnit() {
        assertEquals(30 * 60_000L, parseMuteLength("30m"))
        assertEquals(8 * 3_600_000L, parseMuteLength("8h"))
        assertEquals(86_400_000L, parseMuteLength(" 1D "))
        assertEquals(7 * 86_400_000L, parseMuteLength("1w"))
    }

    @Test
    fun notLengths() {
        for (v in listOf("", "on", "off", "8", "h", "0h", "-1h", "1.5h", "1y", "1000h")) assertNull(v, parseMuteLength(v))
    }

    @Test
    fun atMostAYear() {
        assertEquals(52 * 7 * 86_400_000L, parseMuteLength("52w"))
        assertNull(parseMuteLength("53w"))
        assertNull(parseMuteLength("999d"))
    }
}
