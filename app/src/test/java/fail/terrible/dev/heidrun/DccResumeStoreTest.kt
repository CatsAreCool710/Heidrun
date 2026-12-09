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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Transfers that stopped part way, kept so the same file from the same sender can carry on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DccResumeStoreTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val storeFile = File(ctx.filesDir, "dcc_partials.json")
    private val day = 24L * 60 * 60 * 1000

    private fun partial(name: String = "film.mkv", bytes: String = "part") =
        File(ctx.filesDir, name).apply { writeText(bytes) }

    @Test
    fun aPartialIsKeptAcrossARestart() {
        val f = partial()
        DccResumeStore(ctx).put(PartialTransfer("Bob", "film.mkv", 1000, f.path, 4, secure = true, turbo = true))
        val p = DccResumeStore(ctx).get("bob", "film.mkv", 1000)!!
        assertEquals(f.path, p.savedPath)
        assertEquals(4L, p.receivedBytes)
        assertTrue(p.secure && p.turbo)
    }

    @Test
    fun itMatchesTheSenderInAnyCaseAndTheNameWithoutItsFolder() {
        val store = DccResumeStore(ctx)
        store.put(PartialTransfer("bob", "film.mkv", 1000, partial().path, 4))
        assertEquals(4L, store.get("BOB", "dir/film.mkv", 1000)?.receivedBytes)
        assertEquals(4L, store.get("bob", "c:\\dir\\film.mkv", 1000)?.receivedBytes)
        // Another size, name or sender is another file.
        assertNull(store.get("bob", "film.mkv", 1001))
        assertNull(store.get("bob", "other.mkv", 1000))
        assertNull(store.get("carol", "film.mkv", 1000))
    }

    @Test
    fun theSameNickOnAnotherNetworkIsSomeoneElse() {
        val store = DccResumeStore(ctx)
        store.put(PartialTransfer("bob", "film.mkv", 1000, partial().path, 4, netId = "libera"))
        assertEquals(4L, store.get("bob", "film.mkv", 1000, netId = "libera")?.receivedBytes)
        assertNull(store.get("bob", "film.mkv", 1000, netId = "oftc"))
        // Kept after a restart.
        assertNull(DccResumeStore(ctx).get("bob", "film.mkv", 1000, netId = "oftc"))
        store.remove("bob", "film.mkv", 1000, netId = "oftc")
        assertEquals(4L, store.get("bob", "film.mkv", 1000, netId = "libera")?.receivedBytes)
    }

    @Test
    fun oneKeptBeforeNetworksWereNotedStillMatches() {
        storeFile.writeText("""[{"from":"bob","filename":"film.mkv","size":1000,"savedPath":"${partial().path.replace("\\", "\\\\")}","receivedBytes":4}]""")
        assertEquals(4L, DccResumeStore(ctx).get("bob", "film.mkv", 1000, netId = "libera")?.receivedBytes)
    }

    @Test
    fun nothingReceivedIsNothingToResume() {
        val store = DccResumeStore(ctx)
        store.put(PartialTransfer("bob", "film.mkv", 1000, partial().path, 0))
        assertNull(store.get("bob", "film.mkv", 1000))
    }

    @Test
    fun removingKeepsTheFile() {
        val store = DccResumeStore(ctx)
        val kept = partial("kept.bin")
        store.put(PartialTransfer("bob", "kept.bin", 10, kept.path, 4))
        store.remove("bob", "kept.bin", 10)
        assertTrue(kept.exists())
        assertTrue(DccResumeStore(ctx).all().isEmpty())
    }

    @Test
    fun aMonthOldPartialIsDroppedButItsFileKept() {
        val old = partial("old.bin"); val recent = partial("recent.bin")
        val now = System.currentTimeMillis()
        storeFile.writeText("""[
            {"from":"bob","filename":"old.bin","size":10,"savedPath":"${old.path}","receivedBytes":4,"lastUpdatedMs":${now - 31 * day}},
            {"from":"bob","filename":"recent.bin","size":10,"savedPath":"${recent.path}","receivedBytes":4,"lastUpdatedMs":${now - 29 * day}}
        ]""".replace("\\", "\\\\"))
        val store = DccResumeStore(ctx)
        assertEquals(listOf("recent.bin"), store.all().map { it.filename })
        assertTrue(old.exists())
        assertTrue(recent.exists())
        // And it stays dropped.
        assertEquals(listOf("recent.bin"), DccResumeStore(ctx).all().map { it.filename })
    }

    @Test
    fun aDamagedFileReadsAsEmptyAndIsReplaced() {
        storeFile.writeText("{ not json")
        val store = DccResumeStore(ctx)
        assertTrue(store.all().isEmpty())
        store.put(PartialTransfer("bob", "film.mkv", 1000, partial().path, 4))
        assertEquals(4L, DccResumeStore(ctx).get("bob", "film.mkv", 1000)?.receivedBytes)
    }

    @Test
    fun entriesMissingWhatTheyNeedAreSkipped() {
        val f = partial()
        storeFile.writeText("""[
            {"filename":"a","size":10,"savedPath":"p","receivedBytes":4},
            {"from":"bob","size":10,"savedPath":"p","receivedBytes":4},
            {"from":"bob","filename":"a","size":-1,"savedPath":"p","receivedBytes":4},
            {"from":"bob","filename":"a","size":10,"receivedBytes":4},
            {"from":"bob","filename":"a","size":10,"savedPath":"p","receivedBytes":-5},
            "not an object",
            {"from":"bob","filename":"film.mkv","size":1000,"savedPath":"${f.path.replace("\\", "\\\\")}","receivedBytes":4}
        ]""")
        assertEquals(listOf("film.mkv"), DccResumeStore(ctx).all().map { it.filename })
    }
}
