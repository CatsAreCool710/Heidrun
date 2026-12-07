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

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Where a received file is saved: Downloads on Android 9, with a name of its own. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class DccSaveTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val dcc = DccManager(ctx)

    /** The name a file offered as [name] is saved under. */
    private fun saved(name: String): String {
        val (out, path) = dcc.createDccOutputStream(name, null)
        out.use { it.write(1) }
        return File(path).name
    }

    @Test
    fun aNameAlreadyTakenIsNumbered() {
        assertEquals("notes.txt", saved("notes.txt"))
        assertEquals("notes (1).txt", saved("notes.txt"))
        assertEquals("notes (2).txt", saved("notes.txt"))
        assertEquals("readme", saved("readme"))
        assertEquals("readme (1)", saved("readme"))
    }

    @Test
    fun aChosenFolderThatCantBeWrittenToSaysSo() {
        // Gone, or its permission taken back.
        val gone = "content://com.android.externalstorage.documents/tree/primary%3AGone"
        val e = runCatching { dcc.createDccOutputStream("notes.txt", gone) }.exceptionOrNull()
        assertTrue(e.toString(), e is DccManager.DccFolderUnusable)
    }
}
