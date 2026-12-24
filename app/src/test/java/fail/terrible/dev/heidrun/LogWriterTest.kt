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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Logs in app storage as they're written, named, read back, searched, exported, deleted and kept
 * for their days, including names a file system wouldn't take and names that look like a date.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogWriterTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val logs = LogWriter(ctx)
    private val day = 24L * 60 * 60 * 1000

    @Before fun clean() = assertTrue(logs.deleteInternalLogs())
    @After fun close() = logs.closeAll()

    private fun stamp(ms: Long) =
        java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().toString().replace('T', ' ').take(19)

    /** [text] logged to [buffer] on Libera at [ms], as the app writes a line: its time first. */
    private fun log(buffer: String, text: String, ms: Long = System.currentTimeMillis(), net: String = "Libera") =
        assertNull(logs.append(net, buffer, "${stamp(ms)} $text", null, ms))

    private fun files(net: String = "Libera") =
        File(ctx.filesDir, "logs/$net").listFiles()?.map { it.name }?.sorted().orEmpty()

    @Test
    fun aLineIsOnDiskSoonWithoutAnotherAfterIt() {
        log("#quiet", "first")
        // Within the interval of the first, so not written out with it.
        log("#quiet", "last word")
        Thread.sleep(6_500)
        val file = File(ctx.filesDir, "logs/Libera/" + files().single())
        assertTrue(file.readText(), "last word" in file.readText())
    }

    @Test
    fun namesAFileSystemWouldRefuseAreMadeSafe() {
        log("*server*", "a")
        log("server", "b")
        log("#a/b:c*d?", "c")
        log("..", "d")
        assertEquals(listOf("#a_b_c_d_.txt", "buffer.txt", "server.txt", "server_.txt"), files())
        assertEquals("network", logs.networkDirName("  "))
        assertEquals("Libera_Chat", logs.networkDirName("Libera/Chat"))
    }

    @Test
    fun readingBackGivesTheLastLinesInOrder() {
        for (i in 1..50) log("#c", "line $i")
        val tail = logs.readTail("Libera", "#c", 3, null)
        assertEquals(listOf("line 48", "line 49", "line 50"), tail.map { it.substringAfter(' ').substringAfter(' ') })
    }

    @Test
    fun readingBackAcrossDaysTakesTheNewestFirst() {
        logs.split = LogSplit.DAY
        val now = System.currentTimeMillis()
        log("#c", "two days ago", now - 2 * day)
        log("#c", "yesterday", now - day)
        log("#c", "today", now)
        assertEquals(3, files().size)
        val tail = logs.readTail("Libera", "#c", 2, null).map { it.substring(20) }
        assertEquals(listOf("yesterday", "today"), tail)
    }

    @Test
    fun aLongTailWithWideCharactersAcrossBlocksIsWhole() {
        // Well past one 64 KB block, each line with characters of several bytes.
        for (i in 1..3000) log("#big", "línea $i — 日本語 ✓")
        logs.closeAll()
        val tail = logs.readTail("Libera", "#big", 2000, null)
        assertEquals(2000, tail.size)
        assertTrue(tail.first(), tail.first().endsWith("línea 1001 — 日本語 ✓"))
        assertTrue(tail.all { it.endsWith("日本語 ✓") })
    }

    @Test
    fun searchFindsAcrossFilesAndNarrowsToABuffer() {
        log("#a", "<bob> the cake is a lie")
        log("#b", "<carol> cake for everyone")
        log("#b", "<carol> nothing here")
        val (all, more) = logs.search(LogSearch.parse("cake"), null, null, null)
        assertFalse(more)
        assertEquals(setOf("#a", "#b"), all.map { it.buffer }.toSet())
        val (inB, _) = logs.search(LogSearch.parse("cake"), "libera", "#B", null)
        assertEquals(listOf("#b"), inB.map { it.buffer })
    }

    @Test
    fun exportingZipsEveryLogWithItsNetwork() {
        log("#a", "one")
        log("bob", "two", net = "OFTC")
        val out = java.io.ByteArrayOutputStream()
        assertEquals(2, logs.exportInternalLogs(out))
        val names = java.util.zip.ZipInputStream(out.toByteArray().inputStream()).use { z ->
            generateSequence { z.nextEntry }.map { e -> e.name to z.readBytes().toString(Charsets.UTF_8) }.toList()
        }
        assertEquals(setOf("Libera/#a.txt", "OFTC/bob.txt"), names.map { it.first }.toSet())
        // Lines still buffered are in it.
        assertTrue(names.single { it.first == "Libera/#a.txt" }.second.trim().endsWith("one"))
    }

    @Test
    fun deletingEmptiesItAndLaterLinesStartAfresh() {
        log("#a", "before")
        assertTrue(logs.internalLogsSize() == 0L || files().isNotEmpty())
        assertTrue(logs.deleteInternalLogs())
        assertEquals(0L, logs.internalLogsSize())
        log("#a", "after")
        logs.flushAll()
        assertEquals(listOf("after"), File(ctx.filesDir, "logs/Libera/#a.txt").readLines().map { it.substring(20) })
    }

    @Test
    fun aLogDeletedWhileOpenIsStartedAgain() {
        log("#a", "first")
        logs.flushAll()
        File(ctx.filesDir, "logs/Libera/#a.txt").delete()
        log("#a", "second")
        logs.flushAll()
        assertEquals(listOf("second"), File(ctx.filesDir, "logs/Libera/#a.txt").readLines().map { it.substring(20) })
    }

    @Test
    fun keepingForSomeDaysTrimsOldLinesFromOneFile() {
        val now = System.currentTimeMillis()
        log("#a", "old", now - 40 * day)
        log("#a", "new", now)
        logs.purgeOlderThan(30, null)
        assertEquals(listOf("new"), File(ctx.filesDir, "logs/Libera/#a.txt").readLines().map { it.substring(20) })
    }

    @Test
    fun aChannelNamedLikeADateIsntTakenForADaysFile() {
        val now = System.currentTimeMillis()
        log("#release.2020-01-01", "still talking", now)
        log("#release", "the plain channel", now)
        // Kept for 30 days: the channel's own log is current, so nothing goes.
        logs.purgeOlderThan(30, null)
        assertEquals(listOf("still talking"), logs.readTail("Libera", "#release.2020-01-01", 10, null).map { it.substring(20) })
        // And its lines aren't read back as #release's.
        assertEquals(listOf("the plain channel"), logs.readTail("Libera", "#release", 10, null).map { it.substring(20) })
        // Search names the channel it came from.
        val (hits, _) = logs.search(LogSearch.parse("talking"), null, null, null)
        assertEquals(listOf("#release.2020-01-01"), hits.map { it.buffer })
    }
}
