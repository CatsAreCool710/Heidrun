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

import org.junit.Assert.assertEquals
import org.junit.Test

/** Reading aloud when lines come from more than one buffer, or faster than they can be read. */
class VmSpeechFlowTest : VmTest() {
    @Test
    fun aBufferThatStaysBusyIsStillSummedUp() {
        // The count is read after four seconds of quiet.
        assertEquals(4_000L, busySummaryDelayMs(0))
        assertEquals(4_000L, busySummaryDelayMs(10_000))
        // And no later than twenty seconds after counting began, however busy it stays.
        assertEquals(1_000L, busySummaryDelayMs(19_000))
        assertEquals(0L, busySummaryDelayMs(30_000))
    }
}
