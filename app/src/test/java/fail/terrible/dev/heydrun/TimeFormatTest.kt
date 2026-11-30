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
import org.junit.Test

/** The chat's time format: as the phone does, 24- or 12-hour with or without seconds, or your own. */
class TimeFormatTest {
    private val s = UiSettings()

    @Test
    fun asThePhoneDoesFollowsItsClock() {
        assertEquals("HH:mm:ss", s.timePattern(phone24 = true))
        assertEquals("h:mm:ss a", s.timePattern(phone24 = false))
    }

    @Test
    fun aChosenClockIgnoresThePhones() {
        assertEquals("HH:mm", s.copy(timeFormat = TimeFormat.H24, timeSeconds = false).timePattern(phone24 = false))
        assertEquals("h:mm a", s.copy(timeFormat = TimeFormat.H12, timeSeconds = false).timePattern(phone24 = true))
    }

    @Test
    fun aCustomPatternIsUsedAsWritten() {
        assertEquals("yyyy HH", s.copy(timeFormat = TimeFormat.CUSTOM, timestampFormat = "yyyy HH").timePattern(phone24 = true))
    }

    @Test
    fun aBrokenPatternFallsBackToTwentyFourHours() {
        // 'b' is no letter SimpleDateFormat knows.
        assertEquals("HH:mm:ss", timeFormatter("bbb").toPattern())
    }
}
