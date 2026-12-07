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

import android.content.Intent
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.io.File

/** Opening a received file or log in another app, and only those. */
class VmShareFileTest : VmTest() {
    private fun VmHarness.started(): Intent? = shadowOf(ctx).nextStartedActivity

    private fun VmHarness.file(path: String) = File(ctx.filesDir, path).apply { parentFile!!.mkdirs(); writeText("hi") }

    @Test
    fun aReceivedFileOpensInAnotherAppThatMayReadIt() {
        val h = app()
        // As a DCC download saved through MediaStore is kept.
        val uri = "content://media/external/downloads/5"
        h.vm.shareFile(uri)
        val opened = h.started()!!
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals(uri, opened.data.toString())
        assertTrue(opened.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun aFileOutsideThoseIsntHandedOut() {
        val h = app()
        // Scripts sit beside received files, and aren't for other apps.
        val f = h.file("scripts/mine.txt")
        val said = java.util.concurrent.CopyOnWriteArrayList<String>()
        val listening = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            h.vm.feedbackMessages.collect { said += it }
        }
        h.vm.shareFile(f.path)
        assertNull(h.started())
        h.waitFor { h.ctx.getString(R.string.vm_file_cannot_open) in said }
        listening.cancel()
    }

    @Test
    fun aFileNoLongerThereIsLeftAlone() {
        val h = app()
        h.vm.shareFile(File(h.ctx.filesDir, "dcc/gone.txt").path)
        assertNull(h.started())
    }
}
