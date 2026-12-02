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

import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How much of the kept history an export takes. */
enum class ExportRange { ALL, TODAY, LAST_7_DAYS, LAST_30_DAYS, THIS_YEAR, CUSTOM }

/** How an export is cut into files: one for each conversation, or for each day or month of each. */
enum class ExportSplit { CONVERSATION, DAY, MONTH }

/**
 * How an export writes each line's time: with [pattern], then [separator] before the line, as
 * the client it's named for writes its logs. One that [needsDay] has no date, so it's offered
 * only with a file for each day, whose name says which. [UNIX] writes seconds since 1970, and
 * [CUSTOM] the export's own pattern.
 */
enum class ExportTime(val pattern: String, val separator: String = "\t", val needsDay: Boolean = false) {
    /** As the logs write it, and WeeChat's, so Heydrun reads an export back as a log. */
    LOG("yyyy-MM-dd HH:mm:ss"),
    TIME_ONLY("HH:mm:ss", needsDay = true),
    TWELVE_HOUR("yyyy-MM-dd h:mm:ss a"),
    ISO("yyyy-MM-dd'T'HH:mm:ssXXX"),
    IRSSI("HH:mm", " ", needsDay = true),
    MIRC("'['HH:mm']'", " ", needsDay = true),
    /** ZNC's log module, KVIrc and Textual. */
    ZNC("'['HH:mm:ss']'", " ", needsDay = true),
    HEXCHAT("MMM dd HH:mm:ss", " "),
    UNIX(""),
    CUSTOM(""),
}

/**
 * What to export: [conversations] as (network id, buffer), the lines from [range] ([from] to
 * [to], both days included, with [ExportRange.CUSTOM]), cut into files by [split], with events
 * or [messagesOnly], times written as [time], and zipped with [zip], or encrypted with AES-256
 * under [password]. More than one file is always zipped.
 */
data class HistoryExport(
    val conversations: List<Pair<String, String>>,
    val range: ExportRange = ExportRange.ALL,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val split: ExportSplit = ExportSplit.CONVERSATION,
    val messagesOnly: Boolean = false,
    val time: ExportTime = ExportTime.LOG,
    /** The pattern for [ExportTime.CUSTOM], as java.time writes dates. */
    val customTime: String? = null,
    val zip: Boolean = false,
    val password: String? = null,
) {
    /** True when it's written as a zip: asked for, protected, or more than one file. */
    val zipped: Boolean
        get() = zip || password != null || conversations.size != 1 || split != ExportSplit.CONVERSATION

    /** The moments it covers in [zone] on [today]: from, inclusive, and before, exclusive; null for no bound. */
    fun bounds(zone: ZoneId, today: LocalDate = LocalDate.now(zone)): Pair<Long?, Long?> {
        fun start(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val tomorrow = start(today.plusDays(1))
        return when (range) {
            ExportRange.ALL -> null to null
            ExportRange.TODAY -> start(today) to tomorrow
            ExportRange.LAST_7_DAYS -> start(today.minusDays(6)) to tomorrow
            ExportRange.LAST_30_DAYS -> start(today.minusDays(29)) to tomorrow
            ExportRange.THIS_YEAR -> start(today.withDayOfYear(1)) to tomorrow
            ExportRange.CUSTOM -> from?.let { start(it) } to to?.let { start(it.plusDays(1)) }
        }
    }
}

/** Where an export's files go: one text file, or entries of a zip, plain or encrypted. */
private interface ExportSink : AutoCloseable {
    /** Starts the file [name], and returns where its text goes until the next. */
    fun begin(name: String): OutputStream
    fun end()
}

private class PlainSink(private val out: OutputStream) : ExportSink {
    override fun begin(name: String) = out
    override fun end() = out.flush()
    override fun close() = out.flush()
}

private class ZipSink(out: OutputStream) : ExportSink {
    private val zip = java.util.zip.ZipOutputStream(out)
    override fun begin(name: String): OutputStream { zip.putNextEntry(java.util.zip.ZipEntry(name)); return zip }
    override fun end() = zip.closeEntry()
    override fun close() = zip.close()
}

/** Entries encrypted with AES-256, as 7-Zip, WinRAR and most archivers read them. */
private class EncryptedZipSink(out: OutputStream, password: CharArray) : ExportSink {
    private val zip = net.lingala.zip4j.io.outputstream.ZipOutputStream(out, password)
    override fun begin(name: String): OutputStream {
        zip.putNextEntry(net.lingala.zip4j.model.ZipParameters().apply {
            fileNameInZip = name
            isEncryptFiles = true
            encryptionMethod = net.lingala.zip4j.model.enums.EncryptionMethod.AES
            aesKeyStrength = net.lingala.zip4j.model.enums.AesKeyStrength.KEY_STRENGTH_256
        })
        return zip
    }
    override fun end() { zip.closeEntry() }
    override fun close() = zip.close()
}

/**
 * How [e] writes a moment in [zone]: its pattern, seconds since 1970 for [ExportTime.UNIX], or
 * its own pattern for [ExportTime.CUSTOM]. Throws for a custom pattern java.time can't use.
 */
fun exportTimeWriter(e: HistoryExport, zone: ZoneId): (Long) -> String {
    if (e.time == ExportTime.UNIX) return { ms -> (ms / 1000).toString() }
    val pattern = if (e.time == ExportTime.CUSTOM) e.customTime.orEmpty() else e.time.pattern
    require(pattern.isNotBlank()) { "no pattern" }
    val formatter = DateTimeFormatter.ofPattern(pattern, Locale.US)
    return { ms -> Instant.ofEpochMilli(ms).atZone(zone).format(formatter) }
}

/** [m] as its log writes it, with its time written by [time] and then [separator], as the export asks. */
internal fun IrcViewModel.exportLineOf(m: UiMessage, time: (Long) -> String, separator: String): String =
    time(m.timeMs) + separator + logLineOf(m).substringAfter('\t')

/**
 * Writes what [e] asks for to [out]: one text file, or a zip of a folder for each network with a
 * file for each conversation, or a folder of its days or months, named as the logs are. A file
 * with nothing in its time is left out. On [historyLane].
 */
internal fun IrcViewModel.writeHistoryExport(e: HistoryExport, out: OutputStream, zone: ZoneId = ZoneId.systemDefault()) {
    val networks = _state.value.networks
    val (fromMs, beforeMs) = e.bounds(zone)
    val time = exportTimeWriter(e, zone)
    val dayName = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    val monthName = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)
    val used = HashSet<String>()
    fun unique(plain: String): String {
        var name = plain
        var n = 2
        while (!used.add(name.lowercase())) name = plain.removeSuffix(".txt") + " ($n).txt".also { n++ }
        return name
    }
    val sink: ExportSink = when {
        !e.zipped -> PlainSink(out)
        e.password != null -> EncryptedZipSink(out, e.password.toCharArray())
        else -> ZipSink(out)
    }
    sink.use {
        for ((netId, buffer) in e.conversations) {
            val netName = networks.firstOrNull { it.id == netId }?.name ?: netId
            val folder = logs.networkDirName(netName)
            val file = logs.bufferFileName(buffer)
            var open: String? = null
            var writer: java.io.Writer? = null
            fun finish() {
                writer?.flush()
                if (open != null) sink.end()
                open = null
                writer = null
            }
            history.forEachLine(netId, buffer, { 0L }, fromMs = fromMs, beforeMs = beforeMs, messagesOnly = e.messagesOnly) { m ->
                val day = Instant.ofEpochMilli(m.timeMs).atZone(zone)
                val key = when (e.split) {
                    ExportSplit.CONVERSATION -> ""
                    ExportSplit.DAY -> day.format(dayName)
                    ExportSplit.MONTH -> day.format(monthName)
                }
                if (writer == null || key != open) {
                    finish()
                    val name = when (e.split) {
                        ExportSplit.CONVERSATION -> "$folder/$file"
                        else -> "$folder/${file.removeSuffix(".txt")}/$key.txt"
                    }
                    // Not closed: the zip goes on to its next entry.
                    writer = sink.begin(unique(name)).bufferedWriter()
                    open = key
                }
                writer!!.write(exportLineOf(m, time, e.time.separator))
                writer!!.write("\n")
            }
            finish()
        }
    }
}
