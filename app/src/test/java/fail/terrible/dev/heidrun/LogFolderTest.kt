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
import org.junit.Assume.assumeFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Logs saved to a folder someone picked: written into a folder for each network, read back,
 * searched, renamed with the network, kept for their days, and a folder that can't be reached
 * noticed rather than written to blindly.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogFolderTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val folder = File(ctx.cacheDir, "picked-${System.nanoTime()}")
    private val tree = FolderProvider.install(folder).toString()
    private val logs = LogWriter(ctx)
    private val day = 24L * 60 * 60 * 1000

    @After fun close() = logs.closeAll()

    private fun stamp(ms: Long) =
        java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().toString().replace('T', ' ').take(19)

    private fun log(buffer: String, text: String, ms: Long = System.currentTimeMillis(), net: String = "Libera") =
        assertNull(logs.append(net, buffer, "${stamp(ms)} $text", tree, ms))

    private fun text(path: String) = File(folder, path).readText()
    private fun names(net: String = "Libera") = File(folder, net).list()?.sorted().orEmpty()

    @Test
    fun linesGoInTheNetworksFolderAndReadBack() {
        log("#heidrun", "one")
        log("#heidrun", "two")
        log("*server*", "motd")
        logs.flushAll()
        assertEquals(listOf("#heidrun.txt", "server.txt"), names())
        assertEquals(2, text("Libera/#heidrun.txt").lines().count { it.isNotEmpty() })
        assertEquals(listOf("one", "two"), logs.readTail("Libera", "#heidrun", 10, tree).map { it.substringAfterLast(' ') })
        assertEquals(listOf("two"), logs.readTail("Libera", "#heidrun", 1, tree).map { it.substringAfterLast(' ') })
    }

    @Test
    fun aNameAFolderWouldRefuseIsMadeSafe() {
        log("a/b:c", "x", net = "Net:Work")
        assertEquals(listOf("a_b_c.txt"), names("Net_Work"))
    }

    @Test
    fun eachDayHasItsFileAndTheTailReadsAcrossThem() {
        logs.split = LogSplit.DAY
        val now = System.currentTimeMillis()
        log("#c", "old", now - 2 * day)
        log("#c", "new", now)
        assertEquals(2, names().size)
        assertEquals(listOf("old", "new"), logs.readTail("Libera", "#c", 10, tree).map { it.substringAfterLast(' ') })
    }

    @Test
    fun theTailIsTheNewestLinesOnceDailyFilesAreTurnedOff() {
        logs.split = LogSplit.DAY
        val now = System.currentTimeMillis()
        log("#c", "old", now - 2 * day)
        logs.split = LogSplit.NONE
        log("#c", "new", now)
        assertEquals(listOf("new"), logs.readTail("Libera", "#c", 1, tree).map { it.substringAfterLast(' ') })
        assertEquals(listOf("old", "new"), logs.readTail("Libera", "#c", 10, tree).map { it.substringAfterLast(' ') })
    }

    @Test
    fun searchFindsLinesInTheFolder() {
        log("#c", "needle here")
        log("#c", "hay")
        log("#d", "another needle", net = "OFTC")
        val (hits, more) = logs.search(LogSearch.parse("needle"), null, null, tree)
        assertFalse(more)
        assertEquals(setOf("Libera", "OFTC"), hits.map { it.networkDir }.toSet())
        assertEquals(1, logs.search(LogSearch.parse("needle"), "OFTC", null, tree).first.size)
    }

    @Test
    fun theFolderFollowsARenamedNetwork() {
        log("#c", "before")
        logs.renameNetwork("Libera", "LiberaChat", tree)
        assertTrue(File(folder, "LiberaChat/#c.txt").exists())
        log("#c", "after", net = "LiberaChat")
        assertEquals(listOf("before", "after"), logs.readTail("LiberaChat", "#c", 10, tree).map { it.substringAfterLast(' ') })

        // Only the capitals: the folder follows, rather than ending up as another folder
        // beside a new one, as shared storage doesn't tell capitals apart.
        logs.renameNetwork("LiberaChat", "liberachat", tree)
        assertEquals(listOf("liberachat"), folder.list()!!.toList())
        log("#c", "lower", net = "liberachat")
        assertEquals(listOf("before", "after", "lower"), logs.readTail("liberachat", "#c", 10, tree).map { it.substringAfterLast(' ') })
    }

    @Test
    fun oldLogsGoAndAConversationsFileLosesOnlyItsOldLines() {
        logs.split = LogSplit.DAY
        val now = System.currentTimeMillis()
        log("#c", "ancient", now - 40 * day)
        log("#c", "recent", now)
        logs.split = LogSplit.NONE
        log("#q", "ancient", now - 40 * day)
        log("#q", "recent", now)
        logs.flushAll()
        logs.purgeOlderThan(30, tree)
        assertEquals(listOf("recent"), logs.readTail("Libera", "#c", 10, tree).map { it.substringAfterLast(' ') })
        assertEquals(listOf("recent"), logs.readTail("Libera", "#q", 10, tree).map { it.substringAfterLast(' ') })
        // A line written after the trim still lands.
        log("#q", "later")
        assertEquals(listOf("recent", "later"), logs.readTail("Libera", "#q", 10, tree).map { it.substringAfterLast(' ') })
        assertTrue("nothing is left of the trim", names().none { it.endsWith(".trimming") || it.endsWith(".trimmed") })
    }

    @Test
    fun aTrimThatFailsPartWayLeavesTheLogWhole() {
        val now = System.currentTimeMillis()
        log("#q", "ancient", now - 40 * day)
        log("#q", "recent", now)
        logs.flushAll()
        FolderProvider.failWrites = true
        logs.purgeOlderThan(30, tree)
        FolderProvider.failWrites = false
        assertEquals(listOf("ancient", "recent"), logs.readTail("Libera", "#q", 10, tree).map { it.substringAfterLast(' ') })
        assertEquals(listOf("#q.txt"), names())
    }

    /** As Heidrun leaves the folder when it's ended part way through trimming a log. */
    private fun endedWhileTrimming(log: String, copy: String, logGone: Boolean) {
        logs.closeAll()
        val file = File(folder, "Libera/$log")
        File(folder, "Libera/$log.$copy").writeText(file.readText())
        if (logGone) assertTrue(file.delete())
    }

    @Test
    fun aTrimEndedOnceTheLogWentIsFinishedByTheNextLine() {
        val now = System.currentTimeMillis()
        log("#q", "recent", now)
        // The copy was whole, and the log removed, but the copy wasn't yet given its name.
        endedWhileTrimming("#q.txt", "trimmed", logGone = true)
        val next = LogWriter(ctx)
        try {
            assertNull(next.append("Libera", "#q", "${stamp(now)} later", tree, now))
            next.flushAll()
            assertEquals(listOf("recent", "later"), next.readTail("Libera", "#q", 10, tree).map { it.substringAfterLast(' ') })
            assertEquals(listOf("#q.txt"), names())
        } finally {
            next.closeAll()
        }
    }

    @Test
    fun aTrimEndedPartWayIsTidiedByTheSweep() {
        val now = System.currentTimeMillis()
        log("#q", "whole", now)
        log("#c", "copied", now)
        // A copy still being written beside a log that's whole, and a whole copy whose log went.
        endedWhileTrimming("#q.txt", "trimming", logGone = false)
        endedWhileTrimming("#c.txt", "trimmed", logGone = true)
        logs.purgeOlderThan(30, tree)
        assertEquals(listOf("#c.txt", "#q.txt"), names())
        assertEquals(listOf("whole"), logs.readTail("Libera", "#q", 10, tree).map { it.substringAfterLast(' ') })
        assertEquals(listOf("copied"), logs.readTail("Libera", "#c", 10, tree).map { it.substringAfterLast(' ') })
    }

    @Test
    fun aFileDeletedMeanwhileIsMadeAgain() {
        // Windows won't delete a file that's open, as Android and Linux do; CI runs this.
        assumeFalse(System.getProperty("os.name").orEmpty().startsWith("Windows"))
        log("#c", "first")
        assertTrue(File(folder, "Libera/#c.txt").delete())
        log("#c", "second")
        logs.flushAll()
        assertEquals(listOf("second"), logs.readTail("Libera", "#c", 10, tree).map { it.substringAfterLast(' ') })
    }

    @Test
    fun aFolderThatCantBeReachedIsNoticedAndTriedAgainOnceRepicked() {
        FolderProvider.refuse = true
        log("#c", "kept")
        assertEquals(setOf(tree), logs.unreadableTreeUrisFlow.value)

        FolderProvider.refuse = false
        log("#c", "kept too")
        assertFalse(File(folder, "Libera").exists())
        // Kept in app storage meanwhile, and read back from there.
        logs.flushAll()
        assertEquals(listOf("kept", "kept too"), logs.readTail("Libera", "#c", 10, null).map { it.substringAfter(' ').substringAfter(' ') })
        assertEquals(listOf("kept", "kept too"), logs.readTail("Libera", "#c", 10, tree).map { it.substringAfter(' ').substringAfter(' ') })
        logs.clearUnreadable(tree)
        assertEquals(emptySet<String>(), logs.unreadableTreeUrisFlow.value)
        log("#c", "written")
        assertEquals(listOf("written"), logs.readTail("Libera", "#c", 10, tree).map { it.substringAfterLast(' ') })
    }

    @Test
    fun logsLeftInAppStorageGoForTheirDaysToo() {
        val now = System.currentTimeMillis()
        // Written before the folder was chosen.
        assertNull(logs.append("Libera", "#c", "${stamp(now - 40 * day)} long ago", null, now - 40 * day))
        assertNull(logs.append("Libera", "#c", "${stamp(now)} today", null, now))
        logs.flushAll()
        logs.purgeOlderThan(30, tree)
        assertEquals(listOf("today"), logs.readTail("Libera", "#c", 10, null).map { it.substringAfterLast(' ') })
    }

    @Test
    fun onlyLogFilesAreSweptFromThePickedFolder() {
        val old = System.currentTimeMillis() - 40 * day
        log("#c", "recent")
        logs.flushAll()
        // Old files of someone's own, in the network's folder and in a folder beside it.
        val photo = File(folder, "Libera/holiday.jpg").apply { writeText("x"); setLastModified(old) }
        val inAlbum = File(folder, "Libera/album/one.jpg").apply { parentFile!!.mkdirs(); writeText("x") }
        inAlbum.parentFile!!.setLastModified(old)
        val letter = File(folder, "Documents/letter.pdf").apply { parentFile!!.mkdirs(); writeText("x"); setLastModified(old) }
        logs.purgeOlderThan(30, tree)
        assertTrue(photo.exists())
        assertTrue(inAlbum.exists())
        assertTrue(letter.exists())
        assertEquals(listOf("recent"), logs.readTail("Libera", "#c", 10, tree).map { it.substringAfterLast(' ') })
    }
}
