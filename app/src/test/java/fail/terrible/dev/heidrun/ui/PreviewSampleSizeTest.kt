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

package fail.terrible.dev.heidrun.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pictures in previews are shrunk to about the screen's size as they're decoded. */
class PreviewSampleSizeTest {
    @Test
    fun aStillPictureIsShrunkByHalves() {
        assertEquals(1, previewSampleSize(1200, 800))
        assertEquals(2, previewSampleSize(3000, 2000))
    }

    @Test
    fun anAnimatedGifIsShrunkLikewise() {
        // A few hundred kilobytes may say it's 10,000 pixels across, each frame 400 MB at full size.
        assertEquals(8, gifSampleSize(10_000, 10_000))
        assertEquals(1, gifSampleSize(480, 270))
    }
}
