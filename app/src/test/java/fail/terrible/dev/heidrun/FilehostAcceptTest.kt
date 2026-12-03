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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilehostAcceptTest {
    @Test
    fun exactAndWildcardTypesMatch() {
        assertTrue(FilehostUpload.acceptsType("image/png, text/plain", "image/png"))
        assertTrue(FilehostUpload.acceptsType("image/*", "image/jpeg"))
        assertTrue(FilehostUpload.acceptsType("*/*", "application/pdf"))
        assertTrue(FilehostUpload.acceptsType("Image/PNG;q=0.9", "image/png; charset=binary"))
    }

    @Test
    fun otherTypesAreRefused() {
        assertFalse(FilehostUpload.acceptsType("image/*", "video/mp4"))
        assertFalse(FilehostUpload.acceptsType("text/plain", "text/html"))
    }

    @Test
    fun emptyHeaderAllowsAnything() {
        assertTrue(FilehostUpload.acceptsType("  ", "video/mp4"))
    }
}
