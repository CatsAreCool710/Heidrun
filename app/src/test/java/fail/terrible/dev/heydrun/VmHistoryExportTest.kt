/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun

import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Exporting kept history: what's chosen, the time it covers, its files, its times, and a password. */
class VmHistoryExportTest : VmTest() {

    private val utc = ZoneOffset.UTC
    private fun at(day: String, time: String) = java.time.LocalDateTime.parse("${day}T$time").toInstant(utc).toEpochMilli()

    /** #c has a line on each of three days, a join on the second, and #d one line. */
    private fun seeded(): VmHarness {
        val h = app { copy(keepHistory = true) }
        h.suspending {
            withContext(h.vm.historyLane) {
                h.vm.history.add(h.netId, "#c", UiMessage(id = 0, timeMs = at("2026-01-01", "10:00:00"), from = "bob", text = "first day"))
                h.vm.history.add(h.netId, "#c", UiMessage(id = 0, timeMs = at("2026-01-02", "09:00:00"), from = null,
                    text = "* carol (c@host.example) has joined #c", presence = Presence.JOIN), event = true)
                h.vm.history.add(h.netId, "#c", UiMessage(id = 0, timeMs = at("2026-01-02", "11:30:05"), from = "bob", text = "second day"))
                h.vm.history.add(h.netId, "#c", UiMessage(id = 0, timeMs = at("2026-01-02", "11:31:00"), from = "bob", text = "\u0002hi\u0002 carol"))
                h.vm.history.add(h.netId, "#c", UiMessage(id = 0, timeMs = at("2026-02-03", "23:59:59"), from = "bob", text = "next month"))
                h.vm.history.add(h.netId, "#d", UiMessage(id = 0, timeMs = at("2026-01-01", "12:00:00"), from = "dan", text = "elsewhere"))
            }
        }
        return h
    }

    private fun export(h: VmHarness, e: HistoryExport): ByteArray {
        val bytes = java.io.ByteArrayOutputStream()
        h.suspending { withContext(h.vm.historyLane) { h.vm.writeHistoryExport(e, bytes, utc) } }
        return bytes.toByteArray()
    }

    private fun unzip(b: ByteArray): Map<String, String> = buildMap {
        java.util.zip.ZipInputStream(b.inputStream()).use { zip ->
            while (true) { val e = zip.nextEntry ?: break; put(e.name, zip.readBytes().decodeToString()) }
        }
    }

    @Test
    fun oneConversationIsPlainTextAsItsLog() {
        val h = seeded()
        val text = export(h, HistoryExport(listOf(h.netId to "#d"))).decodeToString()
        assertEquals("2026-01-01 12:00:00\t<dan> elsewhere\n", text)
    }

    @Test
    fun aFileForEachDayInAFolderForTheConversation() {
        val h = seeded()
        val files = unzip(export(h, HistoryExport(listOf(h.netId to "#c"), split = ExportSplit.DAY)))
        val folder = h.vm.logs.networkDirName("Test") + "/" + h.vm.logs.bufferFileName("#c").removeSuffix(".txt")
        assertEquals(setOf("$folder/2026-01-01.txt", "$folder/2026-01-02.txt", "$folder/2026-02-03.txt"), files.keys)
        assertTrue(files["$folder/2026-01-02.txt"]!!, "second day" in files["$folder/2026-01-02.txt"]!!)
    }

    @Test
    fun aFileForEachMonth() {
        val h = seeded()
        val files = unzip(export(h, HistoryExport(listOf(h.netId to "#c"), split = ExportSplit.MONTH)))
        assertEquals(setOf("2026-01.txt", "2026-02.txt"), files.keys.map { it.substringAfterLast('/') }.toSet())
    }

    @Test
    fun onlyTheDaysAskedForBothIncluded() {
        val h = seeded()
        val text = export(h, HistoryExport(listOf(h.netId to "#c"), range = ExportRange.CUSTOM,
            from = LocalDate.parse("2026-01-02"), to = LocalDate.parse("2026-01-02"))).decodeToString()
        assertTrue(text, "second day" in text && "first day" !in text && "next month" !in text)
    }

    @Test
    fun onlyTheKindsOfLineAskedFor() {
        val h = seeded()
        val messages = export(h, HistoryExport(listOf(h.netId to "#c"), kinds = setOf(ExportKind.MESSAGES))).decodeToString()
        assertTrue(messages, "has joined" !in messages && "second day" in messages)
        val joins = export(h, HistoryExport(listOf(h.netId to "#c"), kinds = setOf(ExportKind.JOINS_PARTS))).decodeToString()
        assertEquals(1, joins.lines().count { it.isNotEmpty() })
        assertTrue(joins, "has joined" in joins)
    }

    @Test
    fun coloursAndBoldStrippedOrKept() {
        val h = seeded()
        val day = LocalDate.parse("2026-01-02")
        fun of(keep: Boolean) = export(h, HistoryExport(listOf(h.netId to "#c"), range = ExportRange.CUSTOM, from = day, to = day,
            kinds = setOf(ExportKind.MESSAGES), keepFormatting = keep)).decodeToString()
        assertTrue(of(false), "<bob> hi carol" in of(false))
        assertTrue(of(true), "<bob> \u0002hi\u0002 carol" in of(true))
    }

    @Test
    fun hostsHiddenFromJoins() {
        val h = seeded()
        val text = export(h, HistoryExport(listOf(h.netId to "#c"), hideHosts = true)).decodeToString()
        assertTrue(text, "* carol has joined #c" in text && "host.example" !in text)
    }

    @Test
    fun namesBecomeTheSameStandInEverywhere() {
        val h = seeded()
        val files = unzip(export(h, HistoryExport(listOf(h.netId to "#c", h.netId to "#d"), hideNames = true)))
        val all = files.values.joinToString("")
        // bob speaks first, then carol joins and dan speaks: each keeps one stand-in, in each file.
        assertTrue(all, listOf("bob", "carol", "dan", "host.example").none { it in all })
        assertTrue(all, "<nick1> second day" in all && "* nick2 has joined #c" in all && "<nick1> hi nick2" in all && "<nick3> elsewhere" in all)
    }

    @Test
    fun aHeaderSaysWhatEachFileIs() {
        val h = seeded()
        val text = export(h, HistoryExport(listOf(h.netId to "#d"), header = true)).decodeToString()
        assertTrue(text, text.startsWith("--- #d on Test, from 2026-01-01, exported "))
        assertTrue(text, text.lines()[1] == "2026-01-01 12:00:00\t<dan> elsewhere")
    }

    @Test
    fun aNewDayIsMarkedAsIrssiDoes() {
        val h = seeded()
        val lines = export(h, HistoryExport(listOf(h.netId to "#c"), dayChanged = true)).decodeToString().lines()
        assertEquals(listOf("--- Day changed Fri Jan 02 2026", "--- Day changed Tue Feb 03 2026"), lines.filter { it.startsWith("---") })
        assertTrue(lines.toString(), lines[1] == "--- Day changed Fri Jan 02 2026")
    }

    @Test
    fun timesInUtcRatherThanThePhones() {
        val h = seeded()
        val bytes = java.io.ByteArrayOutputStream()
        val alaska = java.time.ZoneId.of("America/Anchorage")
        h.suspending { withContext(h.vm.historyLane) { h.vm.writeHistoryExport(HistoryExport(listOf(h.netId to "#d")), bytes, alaska) } }
        assertEquals("2026-01-01 03:00:00\t<dan> elsewhere\n", bytes.toByteArray().decodeToString())
        bytes.reset()
        h.suspending { withContext(h.vm.historyLane) { h.vm.writeHistoryExport(HistoryExport(listOf(h.netId to "#d"), utc = true), bytes, alaska) } }
        assertEquals("2026-01-01 12:00:00\t<dan> elsewhere\n", bytes.toByteArray().decodeToString())
    }

    @Test
    fun timesAreWrittenAsAsked() {
        val h = seeded()
        val iso = export(h, HistoryExport(listOf(h.netId to "#d"), time = ExportTime.ISO)).decodeToString()
        assertEquals("2026-01-01T12:00:00Z\t<dan> elsewhere\n", iso)
        val twelve = export(h, HistoryExport(listOf(h.netId to "#d"), time = ExportTime.TWELVE_HOUR)).decodeToString()
        assertEquals("2026-01-01 12:00:00 PM\t<dan> elsewhere\n", twelve)
        val day = unzip(export(h, HistoryExport(listOf(h.netId to "#d"), split = ExportSplit.DAY, time = ExportTime.TIME_ONLY)))
        assertEquals("12:00:00\t<dan> elsewhere\n", day.values.single())
    }

    @Test
    fun otherClientsFormatsAreWrittenAsTheyWriteThem() {
        val h = seeded()
        fun daily(t: ExportTime) = unzip(export(h, HistoryExport(listOf(h.netId to "#d"), split = ExportSplit.DAY, time = t))).values.single()
        fun whole(t: ExportTime, custom: String? = null) =
            export(h, HistoryExport(listOf(h.netId to "#d"), time = t, customTime = custom)).decodeToString()
        assertEquals("12:00 <dan> elsewhere\n", daily(ExportTime.IRSSI))
        assertEquals("[12:00] <dan> elsewhere\n", daily(ExportTime.MIRC))
        assertEquals("[12:00:00] <dan> elsewhere\n", daily(ExportTime.ZNC))
        assertEquals("Jan 01 12:00:00 <dan> elsewhere\n", whole(ExportTime.HEXCHAT))
        assertEquals("1767268800\t<dan> elsewhere\n", whole(ExportTime.UNIX))
        assertEquals("01/01/2026 12:00\t<dan> elsewhere\n", whole(ExportTime.CUSTOM, "dd/MM/yyyy HH:mm"))
    }

    @Test
    fun onlyTheConversationsChosen() {
        val h = seeded()
        val files = unzip(export(h, HistoryExport(listOf(h.netId to "#c", h.netId to "#d"))))
        assertEquals(2, files.size)
        val one = unzip(export(h, HistoryExport(listOf(h.netId to "#d"), zip = true)))
        assertEquals(listOf("elsewhere"), one.values.map { it.substringAfter("> ").trim() })
    }

    @Test
    fun aPasswordEncryptsEachFileWithAes256() {
        val h = seeded()
        val bytes = export(h, HistoryExport(listOf(h.netId to "#d"), password = "hunter2"))
        // Read as any archiver would: with the password, each entry AES-256 and the text intact.
        val texts = buildList {
            net.lingala.zip4j.io.inputstream.ZipInputStream(bytes.inputStream(), "hunter2".toCharArray()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    assertTrue(e.isEncrypted)
                    assertEquals(net.lingala.zip4j.model.enums.EncryptionMethod.AES, e.encryptionMethod)
                    assertEquals(net.lingala.zip4j.model.enums.AesKeyStrength.KEY_STRENGTH_256, e.aesExtraDataRecord.aesKeyStrength)
                    add(zip.readBytes().decodeToString())
                }
            }
        }
        assertEquals(listOf("2026-01-01 12:00:00\t<dan> elsewhere\n"), texts)
        // And nothing of it reads without.
        assertTrue("elsewhere" !in bytes.decodeToString())
    }
}
