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

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZoneOffset

/** Log files: one for each conversation, or each day or month; read back, searched and kept for their days. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogFilesTest {
    private val utc = ZoneOffset.UTC
    private fun ms(s: String) = java.time.LocalDateTime.parse(s).toInstant(utc).toEpochMilli()

    @Test
    fun filesAreNamedWithTheirDayOrMonth() {
        val t = ms("2026-11-30T14:05:00")
        assertEquals("#rust.txt", datedLogFileName("#rust.txt", LogSplit.NONE, t, utc))
        assertEquals("#rust.2026-11-30.txt", datedLogFileName("#rust.txt", LogSplit.DAY, t, utc))
        assertEquals("#rust.2026-11.txt", datedLogFileName("#rust.txt", LogSplit.MONTH, t, utc))
        assertEquals("#rust.txt", undatedLogFileName("#rust.2026-11-30.txt"))
        assertEquals("#a.b.txt", undatedLogFileName("#a.b.txt"))
        assertEquals("#rust", LogSearch.bufferForFileName("#rust.2026-11.txt"))
    }

    @Test
    fun aDatedFileEndsWithItsDayOrMonth() {
        assertEquals(ms("2026-12-01T00:00:00"), datedLogFileEndMs("#r.2026-11-30.txt", utc))
        assertEquals(ms("2026-12-01T00:00:00"), datedLogFileEndMs("#r.2026-11.txt", utc))
        assertEquals(null, datedLogFileEndMs("#r.txt", utc))
        // The one without a date first: it can have lines from any time, today's too.
        assertEquals(listOf("#r.txt", "#r.2026-12.txt", "#r.2026-11-30.txt", "#r.2026-11-02.txt"),
            newestLogFilesFirst(listOf("#r.2026-12.txt", "#r.2026-11-02.txt", "#r.txt", "#r.2026-11-30.txt")) { it })
    }

    @Test
    fun theNewestLinesAreReadBackHoweverTheLogsWereSplitBefore() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        // Six lines within three days of a month, the way files are split changing before the
        // third, part way through a day, and back before the fifth.
        val at = listOf("10T10:00:00", "11T10:00:00", "11T11:00:00", "12T10:00:00", "12T11:00:00", "13T10:00:00")
            .map { java.time.LocalDateTime.parse("2026-11-$it") }
        val stamp = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        for (one in LogSplit.entries) for (other in LogSplit.entries) {
            val net = "$one $other"
            val logs = LogWriter(ctx)
            at.forEachIndexed { i, t ->
                logs.split = if (i / 2 == 1) other else one
                assertEquals(null, logs.append(net, "#c", "${t.format(stamp)}\t<a> $i", null,
                    t.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()))
            }
            logs.closeAll()
            // When a file was last changed says nothing, as after a copy or a restore.
            val dir = File(File(ctx.filesDir, "logs"), logs.networkDirName(net))
            dir.listFiles()!!.sortedBy { it.name }.forEachIndexed { i, f -> f.setLastModified(1_000_000L * (i + 1)) }
            for (n in 1..at.size) {
                assertEquals("$net, $n", at.indices.toList().takeLast(n).map { "$it" },
                    logs.readTail(net, "#c", n, null).map { it.substringAfter("> ") })
            }
        }
    }

    @Test
    fun aLineWithNoTimeStaysAfterTheLineBeforeIt() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val logs = LogWriter(ctx)
        val dir = File(File(ctx.filesDir, "logs"), logs.networkDirName("Net")).apply { mkdirs() }
        File(dir, "#s.txt").writeText("2026-11-10 10:00:00\t<a> one\n<a> stray\n2026-11-10 12:00:00\t<a> three\n")
        File(dir, "#s.2026-11-10.txt").writeText("2026-11-10 11:00:00\t<a> two\n")
        assertEquals(listOf("one", "stray", "two", "three"), logs.readTail("Net", "#s", 10, null).map { it.substringAfter("> ") })
    }

    /** [lines] as a log trimmed to [cutoff] keeps them. */
    private fun linesSince(lines: List<String>, cutoff: Long): List<String> {
        val out = java.io.StringWriter()
        val trimmed = copyLogLinesSince(java.io.StringReader(lines.joinToString("\n", postfix = "\n")), out, cutoff)
        return if (trimmed) out.toString().lines().dropLast(1) else lines
    }

    @Test
    fun oldLinesAreTrimmedNotTheWholeFile() {
        val lines = listOf("2026-11-01 10:00:00\t<a> old", "2026-11-20 10:00:00\t<a> new", "a stray line", "2026-11-21 10:00:00\t<a> newer")
        val cutoff = java.time.LocalDateTime.parse("2026-11-10T00:00:00").atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(lines.drop(1), linesSince(lines, cutoff))
        // All of it, when every line is older.
        assertEquals(emptyList<String>(), linesSince(lines.take(1), cutoff))
    }

    @Test
    fun aFileWithNothingDatedIsLeftAlone() {
        val lines = listOf("no date here", "nor here")
        assertEquals(lines, linesSince(lines, Long.MAX_VALUE))
    }

    @Test
    fun aLineGoesInTheFileOfItsOwnDay() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val logs = LogWriter(ctx).apply { split = LogSplit.DAY }
        val yesterday = java.time.LocalDate.now().minusDays(1)
        val at = yesterday.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        logs.append("Net", "#r", "$yesterday 12:00:00\t<a> replayed", null, at)
        logs.flushAll()
        assertTrue(File(File(File(ctx.filesDir, "logs"), logs.networkDirName("Net")), "#r.$yesterday.txt").exists())
    }

    @Test
    fun trimmingKeepsLinesStillBeingWritten() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val logs = LogWriter(ctx)
        val now = System.currentTimeMillis()
        val old = java.time.LocalDate.now().minusDays(40)
        val today = java.time.LocalDate.now()
        val dir = File(File(ctx.filesDir, "logs"), logs.networkDirName("Net")).apply { mkdirs() }
        File(dir, "#t.txt").writeText("$old 10:00:00\t<a> old\n")
        // Buffered in its writer, not yet in the file, when the trim starts.
        logs.append("Net", "#t", "$today 10:00:00\t<a> fresh", null, now)
        logs.purgeOlderThan(14, null)
        assertEquals(listOf("fresh"), logs.readTail("Net", "#t", 10, null).map { it.substringAfter("> ") })
    }

    @Test
    fun readingBackGoesThroughTheNewestFilesAndRetentionDeletesOldOnes() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val logs = LogWriter(ctx)
        val dir = File(File(ctx.filesDir, "logs"), logs.networkDirName("Net")).apply { mkdirs() }
        val today = java.time.LocalDate.now()
        fun day(d: java.time.LocalDate) = File(dir, "#c.$d.txt")
        day(today.minusDays(40)).writeText("${today.minusDays(40)} 10:00:00\t<a> long ago\n")
        day(today.minusDays(1)).writeText("${today.minusDays(1)} 10:00:00\t<a> yesterday\n")
        day(today).writeText("$today 09:00:00\t<a> today one\n$today 10:00:00\t<a> today two\n")
        assertEquals(listOf("yesterday", "today one", "today two"), logs.readTail("Net", "#c", 3, null).map { it.substringAfter("> ") })
        logs.purgeOlderThan(14, null)
        assertFalse(day(today.minusDays(40)).exists())
        assertTrue(day(today.minusDays(1)).exists())
        // Searching one conversation covers every day of it.
        val (hits, _) = logs.search(LogSearch.parse("today"), "Net", "#c", null)
        assertEquals(2, hits.size)
    }

    /** The names of the network folders in app storage, as written on disk. */
    private fun networkDirs(ctx: android.content.Context) =
        java.io.File(ctx.filesDir, "logs").listFiles().orEmpty().filter { it.isDirectory }.map { it.name }.toSet()

    @Test
    fun renamingANetworkTakesItsLogsAlong() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val logs = LogWriter(ctx)
        val now = System.currentTimeMillis()
        logs.append("Old Net", "#c", "2026-11-30 10:00:00	<a> kept", null, now)
        logs.renameNetwork("Old Net", "New Net", null)
        assertEquals(setOf(logs.networkDirName("New Net")), networkDirs(ctx))
        assertEquals(listOf("kept"), logs.readTail("New Net", "#c", 10, null).map { it.substringAfter("> ") })
    }

    @Test
    fun renamingIntoANetworkThatHasLogsKeepsBoth() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val logs = LogWriter(ctx)
        val now = System.currentTimeMillis()
        logs.append("A", "#one", "2026-11-30 10:00:00	<a> from a", null, now)
        logs.append("B", "#two", "2026-11-30 10:00:00	<b> from b", null, now)
        logs.renameNetwork("A", "B", null)
        assertEquals(listOf("from a"), logs.readTail("B", "#one", 10, null).map { it.substringAfter("> ") })
        assertEquals(listOf("from b"), logs.readTail("B", "#two", 10, null).map { it.substringAfter("> ") })
        assertEquals(setOf(logs.networkDirName("B")), networkDirs(ctx))
    }

    @Test
    fun renamingOnlyTheCapitalsStillMovesTheLogs() {
        // A phone's storage tells "Libera" and "libera" apart, so the folder must follow.
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val logs = LogWriter(ctx)
        logs.append("Libera", "#c", "2026-11-30 10:00:00	<a> kept", null, System.currentTimeMillis())
        logs.renameNetwork("Libera", "libera", null)
        assertEquals(setOf(logs.networkDirName("libera")), networkDirs(ctx))
        assertEquals(listOf("kept"), logs.readTail("libera", "#c", 10, null).map { it.substringAfter("> ") })
    }
}
