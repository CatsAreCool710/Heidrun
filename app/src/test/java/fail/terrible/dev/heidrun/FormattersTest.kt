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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** Sizes, speeds and times as shown, and as said in words, in English. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FormattersTest {
    private lateinit var was: Locale

    @Before fun english() { was = Locale.getDefault(); Locale.setDefault(Locale.US) }
    @After fun restore() = Locale.setDefault(was)

    @Test
    fun bytesInEachUnit() {
        assertEquals("0 B", formatBytes(0))
        assertEquals("1023 B", formatBytes(1023))
        assertEquals("1.0 KB", formatBytes(1024))
        assertEquals("1.5 MB", formatBytes(1_572_864))
        assertEquals("2.0 GB", formatBytes(2_147_483_648))
    }

    @Test
    fun speedsInEachUnit() {
        assertEquals("512 B/s", formatSpeed(512.9))
        assertEquals("823 KB/s", formatSpeed(823.0 * 1024))
        assertEquals("1.4 MB/s", formatSpeed(1.4 * 1_048_576))
    }

    @Test
    fun timesLeft() {
        assertEquals("<1s", formatEta(0))
        assertEquals("<1s", formatEta(-5))
        assertEquals("59s", formatEta(59))
        assertEquals("4m 30s", formatEta(270))
        assertEquals("1h 0m", formatEta(3600))
        assertEquals("1h 23m", formatEta(3600 + 23 * 60 + 59))
    }

    @Test
    fun sizesAreSaidInWords() {
        assertEquals("1.5 megabytes", spokenBytes(1_572_864))
        assertEquals("1 byte", spokenBytes(1))
        assertEquals("2 gigabytes", spokenBytes(2_147_483_648))
    }

    @Test
    fun speedsAreSaidPerSecond() {
        assertEquals("823 kilobytes per second", spokenSpeed(823.0 * 1024))
    }

    @Test
    fun timesAreSaidWithoutAnEmptyPart() {
        assertEquals("4 minutes, 30 seconds", spokenDuration(270))
        assertEquals("4 minutes", spokenDuration(240))
        assertEquals("1 hour", spokenDuration(3600))
        assertEquals("1 hour, 23 minutes", spokenDuration(3600 + 23 * 60))
        // Under a second is said as one, never "0 seconds".
        assertEquals("1 second", spokenDuration(0))
    }

    @Test
    fun aWhileIsSaidWithoutItsSeconds() {
        assertEquals("45 seconds", spokenWhile(45))
        assertEquals("4 minutes", spokenWhile(270))
        assertEquals("1 hour, 23 minutes", spokenWhile(3600 + 23 * 60 + 59))
        assertEquals("2 hours", spokenWhile(2 * 3600))
        assertEquals("3 days, 1 hour", spokenWhile(3 * 86_400 + 3600 + 300))
        // The server's clock can be a little ahead.
        assertEquals("1 second", spokenWhile(-5))
    }
}
