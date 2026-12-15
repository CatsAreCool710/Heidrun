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

package fail.terrible.dev.heidrun.script

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** A script's unsaved text, kept in Heidrun's own storage apart from the scripts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScriptDraftsTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val manager = ScriptManager(
        ctx,
        ScriptEngine(FakeHost(), HexScriptBackend()),
        ctx.getSharedPreferences("drafts_test_${System.nanoTime()}", Context.MODE_PRIVATE),
    )

    @Test
    fun aDraftIsKeptApartAndNeverLoadedAsAScript() {
        manager.install("greet", "on LOAD { }")
        manager.writeDraft("greet.hex", "on LOAD { broken")
        assertEquals("on LOAD { broken", manager.readDraft("greet.hex"))
        // The script is as saved, and no second one appears.
        assertEquals("on LOAD { }", manager.read("greet.hex"))
        assertEquals(listOf("greet.hex"), manager.list().map { it.name }.filter { it.startsWith("greet") })
        manager.deleteDraft("greet.hex")
        assertNull(manager.readDraft("greet.hex"))
    }

    @Test
    fun removingAScriptRemovesItsDraft() {
        manager.install("gone", "on LOAD { }")
        manager.writeDraft("gone.hex", "changed")
        manager.remove("gone.hex")
        assertNull(manager.readDraft("gone.hex"))
    }

    @Test
    fun aDraftsNameCantLeaveItsFolder() {
        manager.writeDraft("../../escape", "x")
        assertTrue(File(ctx.filesDir, "script_drafts").listFiles().orEmpty().any { it.name == "escape.hex" })
        assertNull(File(ctx.filesDir.parentFile, "escape.hex").takeIf { it.exists() })
        manager.deleteDraft("../../escape")
    }
}
