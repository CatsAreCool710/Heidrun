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

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.util.concurrent.ConcurrentHashMap

private const val MAX_OPEN_WRITERS = 32

/**
 * Access-ordered cache of open handles, holding at most [max] of them.
 *
 * A handle is marked in use for the length of a write and is not evicted while it is, so a
 * write cannot have its handle closed underneath it. [onEvict] runs for each key dropped.
 */
private class HandleCache<T : java.io.Closeable>(
    private val max: Int,
    private val onEvict: (String) -> Unit = {},
) {
    private val open = LinkedHashMap<String, T>(64, 0.75f, true)
    private val inUse = HashSet<String>()
    private val lock = Any()

    /** The handle for [key], created by [create] if absent, marked in use. */
    fun acquire(key: String, create: () -> T): T = synchronized(lock) {
        val handle = open.getOrPut(key, create)
        inUse.add(key)
        evictIdle()
        handle
    }

    /** The handle for [key] if one is open, marked in use. */
    fun acquireExisting(key: String): T? = synchronized(lock) {
        val handle = open[key] ?: return@synchronized null
        inUse.add(key)
        handle
    }

    /** Mark the handle for [key] no longer in use. */
    fun release(key: String) {
        synchronized(lock) { inUse.remove(key) }
    }

    /** The handle for [key] if one is open, without marking it. */
    fun peek(key: String): T? = synchronized(lock) { open[key] }

    /** Remove the handle for [key] and return it. The caller closes it. */
    fun take(key: String): T? = synchronized(lock) {
        inUse.remove(key)
        open.remove(key)
    }

    /** A snapshot of every open handle. */
    fun snapshot(): List<Pair<String, T>> = synchronized(lock) { open.map { it.key to it.value } }

    /** A snapshot of the open keys. */
    fun keys(): List<String> = synchronized(lock) { open.keys.toList() }

    /** Remove every handle and return them. The caller closes them. */
    fun drain(): List<Pair<String, T>> = synchronized(lock) {
        val all = open.map { it.key to it.value }
        open.clear()
        inUse.clear()
        all
    }

    private fun evictIdle() {
        if (open.size <= max) return
        val entries = open.entries.iterator()
        while (open.size > max && entries.hasNext()) {
            val entry = entries.next()
            val key = entry.key
            if (key in inUse) continue
            runCatching { entry.value.close() }
            entries.remove()
            onEvict(key)
        }
    }
}

/** A log file named with the day or month its lines are from: "#rust.2026-11-30.txt". */
private val DATED_LOG = Regex("""^(.*)\.(\d{4}-\d{2}(?:-\d{2})?)\.txt$""")

/** [plain], a conversation's log file name, with the day or month of [timeMs] in it as [split] says. */
internal fun datedLogFileName(plain: String, split: LogSplit, timeMs: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
    if (split == LogSplit.NONE) return plain
    val d = java.time.Instant.ofEpochMilli(timeMs).atZone(zone).toLocalDate()
    val stamp = if (split == LogSplit.DAY) d.toString() else String.format(java.util.Locale.ROOT, "%04d-%02d", d.year, d.monthValue)
    return plain.removeSuffix(".txt") + ".$stamp.txt"
}

/** The conversation's log file name [name] is one of, without a date. */
internal fun undatedLogFileName(name: String): String = DATED_LOG.find(name)?.let { it.groupValues[1] + ".txt" } ?: name

/** The moment after the day or month a dated log file [name] covers ends, or null for an undated one. */
internal fun datedLogFileEndMs(name: String, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long? {
    val stamp = DATED_LOG.find(name)?.groupValues?.get(2) ?: return null
    val end = if (stamp.length == 10) java.time.LocalDate.parse(stamp).plusDays(1)
        else java.time.LocalDate.parse("$stamp-01").plusMonths(1)
    return end.atStartOfDay(zone).toInstant().toEpochMilli()
}

/**
 * [files] of one conversation by how new their lines can be, newest first: the undated one, whose
 * lines are from whenever there was one file for all, today perhaps, then dated ones by when
 * their day or month ends.
 */
internal fun <T> newestLogFilesFirst(files: List<T>, name: (T) -> String): List<T> =
    files.sortedByDescending { datedLogFileEndMs(name(it)) ?: Long.MAX_VALUE }

/**
 * The newest [maxLines] lines of a conversation kept in [files], oldest first. With the setting
 * for how logs are split changed over time, a day can have lines in its own file, its month's and
 * the one for all, so lines go by their own times, those in one file staying in its order. [read]
 * gives a file's last lines, as many as asked, and isn't asked for one with nothing new enough.
 */
internal fun <T> newestLogLines(files: List<T>, maxLines: Int, name: (T) -> String, read: (T, Int) -> List<String>): List<String> {
    var newest = emptyList<Pair<Long, String>>()
    for (file in newestLogFilesFirst(files, name)) {
        // What's as new as this file ends comes after all of it.
        val end = datedLogFileEndMs(name(file)) ?: Long.MAX_VALUE
        val want = maxLines - newest.count { it.first >= end }
        if (want <= 0) break
        val lines = read(file, want)
        // A line without a time of its own goes with the one before it.
        var time = lines.firstNotNullOfOrNull { logLineTimeMs(it) } ?: Long.MIN_VALUE
        val timed = lines.map { line -> logLineTimeMs(line)?.let { time = maxOf(time, it) }; time to line }
        newest = mergedByTime(timed, newest).takeLast(maxLines)
    }
    return newest.map { it.second }
}

/** [a] and [b], each by time already, as one; [a]'s first where they're from the same second. */
private fun mergedByTime(a: List<Pair<Long, String>>, b: List<Pair<Long, String>>): List<Pair<Long, String>> {
    if (a.isEmpty() || b.isEmpty()) return a + b
    val out = ArrayList<Pair<Long, String>>(a.size + b.size)
    var i = 0
    for (line in b) {
        while (i < a.size && a[i].first <= line.first) out += a[i++]
        out += line
    }
    while (i < a.size) out += a[i++]
    return out
}

/** When a log [line] was written, from the date and time it starts with, or null. */
internal fun logLineTimeMs(line: String, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long? =
    if (line.length < 19) null else runCatching {
        java.time.LocalDateTime.parse(line.substring(0, 19).replace(' ', 'T')).atZone(zone).toInstant().toEpochMilli()
    }.getOrNull()

/**
 * Writes to [out] the lines of [input] from the first at or after [cutoffMs], dropping those
 * older; lines without a time of their own go with the line before them. A line at a time, so a
 * log of any size is trimmed without holding it in memory. False when nothing would go, [out]
 * then left unfinished: the first line is recent enough, or nothing is dated to go by, which
 * leaves the file as it is rather than emptied.
 */
internal fun copyLogLinesSince(input: java.io.Reader, out: java.io.Writer, cutoffMs: Long): Boolean {
    val lines = java.io.BufferedReader(input)
    var dated = false
    var first = true
    while (true) {
        val line = lines.readLine() ?: break
        val t = logLineTimeMs(line)
        if (t != null) dated = true
        if (t != null && t >= cutoffMs) {
            if (first) return false
            out.write(line)
            out.write("\n")
            while (true) {
                val rest = lines.readLine() ?: break
                out.write(rest)
                out.write("\n")
            }
            return true
        }
        first = false
    }
    // Every dated line is older: all of it goes.
    return dated
}

/**
 * Line-based log writer, a file per buffer, or per buffer and day or month,, under <filesDir>/logs/<network>/ or
 * <treeUri>/<network>/. Keeps a bounded set of handles open; [closeAll] flushes and releases them.
 */
/** Writes out log lines left waiting for their flush, for every [LogWriter]. */
private val logFlusher = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r ->
    Thread(r, "log-flush").apply { isDaemon = true }
}

class LogWriter(private val ctx: Context) {
    /** How lines are split into files, as Settings say: one file for each conversation, or one each day or month. */
    @Volatile var split: LogSplit = LogSplit.NONE

    /** The file [buffer]'s line from [timeMs] goes in: its day's or month's, as [split] says. */
    private fun fileNameAt(buffer: String, timeMs: Long): String = datedLogFileName(safeBufferFileName(buffer), split, timeMs)


    // Last time each log file was flushed to disk. Flushing periodically rather than per line
    // costs one fewer write call per message; flushAll() covers the process being killed.
    private val lastFlushMs = ConcurrentHashMap<String, Long>()
    private val FLUSH_INTERVAL_MS = 5_000L
    // Files with a line waiting for its flush, so a quiet conversation's last lines are written
    // out when the interval is up rather than at its next line, however long that is.
    private val flushDue = ConcurrentHashMap.newKeySet<String>()

    // Open handles for internal log files, so a line does not reopen the file.
    private val openWriters = HandleCache<BufferedWriter>(MAX_OPEN_WRITERS) { lastFlushMs.remove(it) }

    private fun closeWriter(cacheKey: String) {
        openWriters.take(cacheKey)?.runCatching { close() }
        lastFlushMs.remove(cacheKey)
    }

    /** Close and forget the writer for [key]'s log file, if one is open. */
    fun releaseBuffer(networkName: String, buffer: String) {
        val plain = logFileInternal(networkName, buffer)
        // Its files of every day or month that are open.
        for (key in openWriters.keys()) {
            val f = File(key)
            if (f.parentFile == plain.parentFile && undatedLogFileName(f.name) == plain.name) {
                synchronized(writeLockFor(key)) { closeWriter(key) }
            }
        }
    }

    // One lock per log file, so two coroutines writing the same buffer cannot interleave
    // lines. computeIfAbsent, not getOrPut, because only the former is atomic here.
    private val writeLocks = ConcurrentHashMap<String, Any>()
    private fun writeLockFor(key: String): Any = writeLocks.computeIfAbsent(key) { Any() }

    // Resolved SAF file URIs, keyed "$treeUri|$netDir|$fileName", so a message does not
    // rescan the directory tree. Dropped when a write to that URI fails.
    private val safFileCache = ConcurrentHashMap<String, Uri>()

    // Open handles for SAF log documents, keyed as safFileCache is.
    private val safWriters = HandleCache<java.io.BufferedOutputStream>(MAX_OPEN_WRITERS)

    private fun internalRoot(): File = File(ctx.filesDir, "logs").apply { mkdirs() }

    fun append(networkName: String, buffer: String, line: String, logFolderUri: String?, timeMs: Long = System.currentTimeMillis()): String? {
        return runCatching {
            if (logFolderUri.isNullOrBlank()) {
                appendInternal(networkName, buffer, line, timeMs)
            } else {
                appendSaf(Uri.parse(logFolderUri), networkName, buffer, line, timeMs)
            }
            null
        }.getOrElse { it.message ?: it.javaClass.simpleName }
    }

    // Keep a BufferedWriter open per log file
    private fun appendInternal(networkName: String, buffer: String, line: String, timeMs: Long) {
        val dir = File(internalRoot(), safeNetworkDirName(networkName))
        dir.mkdirs()
        val f = File(dir, fileNameAt(buffer, timeMs))
        val cacheKey = f.absolutePath
        synchronized(writeLockFor(cacheKey)) {
            // A file deleted while the app runs is only unlinked, so the old writer keeps
            // succeeding into an orphaned inode. Drop it and let the path be recreated.
            if (!f.exists()) {
                closeWriter(cacheKey)
                dir.mkdirs()
            }
            val writer = openWriters.acquire(cacheKey) { BufferedWriter(FileWriter(f, /* append = */ true), 8192) }
            try {
                writer.write(line)
                writer.newLine()
                val now = System.currentTimeMillis()
                if (now - (lastFlushMs[cacheKey] ?: 0L) >= FLUSH_INTERVAL_MS) {
                    writer.flush()
                    lastFlushMs[cacheKey] = now
                } else if (flushDue.add(cacheKey)) {
                    logFlusher.schedule({ flushLater(cacheKey) }, FLUSH_INTERVAL_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
                }
            } finally {
                openWriters.release(cacheKey)
            }
        }
    }

    /**
     * Flush all open log file handles without closing them.
     * Call when the app goes to background so buffered lines reach disk before
     * the process might be killed by the OS.
     */
    /** Writes out what's waiting for [cacheKey]'s file, if it's still open. */
    private fun flushLater(cacheKey: String) {
        flushDue.remove(cacheKey)
        synchronized(writeLockFor(cacheKey)) {
            val writer = openWriters.peek(cacheKey) ?: return
            runCatching { writer.flush() }
            lastFlushMs[cacheKey] = System.currentTimeMillis()
        }
    }

    fun flushAll() {
        val now = System.currentTimeMillis()
        for ((key, writer) in openWriters.snapshot()) {
            synchronized(writeLockFor(key)) {
                runCatching { writer.flush() }
                lastFlushMs[key] = now
            }
        }
        // Locked as appendSaf is, so a flush cannot race a write on the same stream.
        for ((key, stream) in safWriters.snapshot()) {
            synchronized(writeLockFor(key)) {
                runCatching { stream.flush() }
            }
        }
    }

    /** Deletes a folder and all in it, returning whether all of it went; a test has it fail. */
    @androidx.annotation.VisibleForTesting
    internal var deleteTree: (File) -> Boolean = { it.deleteRecursively() }

    /** Bytes used by logs in app storage (not a chosen folder). */
    fun internalLogsSize(): Long =
        File(ctx.filesDir, "logs").walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /**
     * Delete every log in app storage. Open files are closed before and again after, so a line
     * written meanwhile can't leave a handle to a deleted file; later lines start fresh files.
     * False when something couldn't be deleted.
     */
    fun deleteInternalLogs(): Boolean {
        closeAll()
        val all = deleteTree(File(ctx.filesDir, "logs"))
        closeAll()
        return all
    }

    /**
     * Zip every log in app storage into [out], with paths relative to the logs folder
     * (`<network>/<buffer>.txt`). Open files are closed first so buffered lines are included.
     * Returns the number of files written.
     */
    fun exportInternalLogs(out: java.io.OutputStream): Int {
        closeAll()
        val root = File(ctx.filesDir, "logs")
        var count = 0
        java.util.zip.ZipOutputStream(out.buffered()).use { zip ->
            root.walkTopDown().filter { it.isFile }.forEach { f ->
                zip.putNextEntry(java.util.zip.ZipEntry(f.relativeTo(root).invariantSeparatorsPath))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                count++
            }
        }
        return count
    }

    /**
     * Flush and close all open log file handles (internal and SAF). Each is closed under its
     * file's write lock, so a line being written finishes first. Call when logging is disabled or
     * the app exits.
     */
    fun closeAll() {
        // Handles leave the caches first, so a later write opens a fresh, tracked one.
        val internalSnapshot = openWriters.drain()
        lastFlushMs.clear()
        for ((key, writer) in internalSnapshot) {
            synchronized(writeLockFor(key)) { runCatching { writer.close() } }
        }

        val safSnapshot = safWriters.drain()
        safFileCache.clear()
        for ((key, stream) in safSnapshot) {
            synchronized(writeLockFor(key)) { runCatching { stream.close() } }
        }
    }

    /**
     * Moves [oldName]'s logs to where [newName]'s are kept, in app storage and in the chosen
     * folder, so renaming a network keeps its history and its log search. Logs are kept by
     * network name, so without this a rename would start an empty folder. Where both already
     * exist, files [newName] lacks are moved and the rest are left as they are.
     */
    fun renameNetwork(oldName: String, newName: String, logFolderUri: String?) {
        val from = safeNetworkDirName(oldName)
        val to = safeNetworkDirName(newName)
        if (from == to) return
        // Only the capitals changed: the phone's storage tells them apart, so the folder must
        // follow, by way of another name where a file system doesn't.
        val caseOnly = from.equals(to, ignoreCase = true)
        closeAll()
        runCatching {
            val src = File(internalRoot(), from)
            val dst = File(internalRoot(), to)
            if (src.isDirectory) {
                if (caseOnly) {
                    val step = File(internalRoot(), "$to.renaming")
                    if (src.renameTo(step)) step.renameTo(dst)
                } else if (!dst.exists()) src.renameTo(dst)
                else {
                    src.listFiles()?.forEach { f -> val t = File(dst, f.name); if (!t.exists()) f.renameTo(t) }
                    if (src.listFiles().isNullOrEmpty()) src.delete()
                }
            }
        }
        if (!logFolderUri.isNullOrBlank()) runCatching {
            val treeUri = Uri.parse(logFolderUri)
            if (isTreeUriUnreadable(treeUri)) return@runCatching
            val resolver = ctx.contentResolver
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val old = findChild(resolver, treeUri, rootDocId, from) ?: return@runCatching
            val oldUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, old.first)
            if (caseOnly) {
                // Shared storage doesn't tell capitals apart, so a provider takes the new name
                // as taken by the folder itself and adds " (1)": by way of another name instead.
                val step = DocumentsContract.renameDocument(resolver, oldUri, "$to.renaming") ?: oldUri
                DocumentsContract.renameDocument(resolver, step, to)
            } else if (findChild(resolver, treeUri, rootDocId, to) == null) {
                DocumentsContract.renameDocument(resolver, oldUri, to)
            }
        }
    }

    /** The folder name a network's logs are kept under. */
    fun networkDirName(networkName: String): String = safeNetworkDirName(networkName)

    /** The file name a buffer's log is kept under. */
    fun bufferFileName(buffer: String): String = safeBufferFileName(buffer)

    /**
     * Search the logs for [query], newest hits first: those in app storage and, with
     * [logFolderUri], those in the chosen folder. [networkName] and [buffer] narrow the search to
     * one network or one buffer's log. Files are read in full; [cancelled] stops early. Returns
     * the hits and whether more were found than [limit].
     */
    fun search(
        query: LogSearch.Query,
        networkName: String?,
        buffer: String?,
        logFolderUri: String?,
        limit: Int = 300,
        context: Int = 2,
        cancelled: () -> Boolean = { false },
    ): Pair<List<LogSearchHit>, Boolean> {
        flushAll()
        val netDir = networkName?.let { safeNetworkDirName(it) }
        val fileName = buffer?.let { safeBufferFileName(it) }
        val all = ArrayList<LogSearchHit>()
        searchInternal(query, netDir, fileName, limit + 1, context, cancelled, all)
        if (!logFolderUri.isNullOrBlank()) {
            searchSaf(Uri.parse(logFolderUri), query, netDir, fileName, limit + 1, context, cancelled, all)
        }
        return LogSearch.newestFirst(all, limit) to (all.size > limit)
    }

    private fun searchInternal(
        query: LogSearch.Query,
        netDir: String?,
        fileName: String?,
        perFile: Int,
        context: Int,
        cancelled: () -> Boolean,
        out: MutableList<LogSearchHit>,
    ) {
        val root = File(ctx.filesDir, "logs")
        val nets = root.listFiles()?.filter { it.isDirectory && (netDir == null || it.name.equals(netDir, ignoreCase = true)) }.orEmpty()
        for (dir in nets) {
            val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".txt") && (fileName == null || undatedLogFileName(it.name).equals(fileName, ignoreCase = true)) }.orEmpty()
            for (f in files) {
                if (cancelled()) return
                runCatching {
                    f.bufferedReader().useLines { lines ->
                        out += LogSearch.searchLines(lines, query, dir.name, LogSearch.bufferForFileName(f.name), context, perFile, cancelled)
                    }
                }
            }
        }
    }

    private fun searchSaf(
        treeUri: Uri,
        query: LogSearch.Query,
        netDir: String?,
        fileName: String?,
        perFile: Int,
        context: Int,
        cancelled: () -> Boolean,
        out: MutableList<LogSearchHit>,
    ) {
        if (isTreeUriUnreadable(treeUri)) return
        val resolver = ctx.contentResolver
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return
        val nets = queryChildren(resolver, treeUri, rootDocId)
            .filter { it.mime == Document.MIME_TYPE_DIR && (netDir == null || it.name.trim().equals(netDir, ignoreCase = true)) }
        for (net in nets) {
            val files = queryChildren(resolver, treeUri, net.docId)
                .filter { it.mime != Document.MIME_TYPE_DIR && it.name.endsWith(".txt") && (fileName == null || undatedLogFileName(it.name.trim()).equals(fileName, ignoreCase = true)) }
            for (f in files) {
                if (cancelled()) return
                val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, f.docId)
                runCatching {
                    resolver.openInputStream(uri)?.bufferedReader()?.useLines { lines ->
                        out += LogSearch.searchLines(lines, query, net.name.trim(), LogSearch.bufferForFileName(f.name.trim()), context, perFile, cancelled)
                    }
                }
            }
        }
    }

    fun readTail(networkName: String, buffer: String, maxLines: Int, logFolderUri: String?): List<String> {
        val n = maxLines.coerceIn(1, 5000)
        return if (logFolderUri.isNullOrBlank()) {
            readTailInternal(networkName, buffer, n)
        } else {
            val tree = Uri.parse(logFolderUri)
            val lines = readTailSaf(tree, networkName, buffer, n)
            // While the folder can't be reached, lines are kept in app storage: read from there.
            if (isTreeUriUnreadable(tree)) readTailInternal(networkName, buffer, n) else lines
        }
    }

    private fun readTailInternal(networkName: String, buffer: String, maxLines: Int): List<String> {
        val dir = File(internalRoot(), safeNetworkDirName(networkName))
        val plain = safeBufferFileName(buffer)
        val files = dir.listFiles()?.filter { it.isFile && undatedLogFileName(it.name) == plain }.orEmpty()
        return newestLogLines(files, maxLines, { it.name }) { f, want ->
            // Flush this file's writer first, under the write lock, so the tail is current.
            val absPath = f.absolutePath
            openWriters.peek(absPath)?.let { w ->
                synchronized(writeLockFor(absPath)) { runCatching { w.flush() } }
            }
            java.io.RandomAccessFile(f, "r").use { raf -> readTailFromChannel(raf.channel, want) }
        }
    }

    private fun readTailSaf(treeUri: Uri, networkName: String, buffer: String, maxLines: Int): List<String> {
        // Flush any buffered SAF writer for this file so the tail includes the latest lines.
        val netDirName = safeNetworkDirName(networkName)
        val fileName = safBufferFileName(buffer)
        val cacheKey = "$treeUri|$netDirName|$fileName"
        safWriters.peek(cacheKey)?.let { s ->
            synchronized(writeLockFor(cacheKey)) { runCatching { s.flush() } }
        }

        val resolver = ctx.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val net = findChild(resolver, treeUri, rootDocId, safeNetworkDirName(networkName)) ?: return emptyList()
        if (net.second != Document.MIME_TYPE_DIR) return emptyList()
        val plain = safBufferFileName(buffer)
        val files = queryChildren(resolver, treeUri, net.first).filter { it.mime != Document.MIME_TYPE_DIR && undatedLogFileName(it.name.trim()) == plain }
        return newestLogLines(files, maxLines, { it.name.trim() }) { file, want ->
            val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, file.docId)
            // Seek from the end where the provider allows it; a provider that only streams
            // is read from the start.
            runCatching {
                resolver.openFileDescriptor(fileUri, "r")?.use { pfd ->
                    java.io.FileInputStream(pfd.fileDescriptor).use { readTailFromChannel(it.channel, want) }
                }
            }.getOrNull() ?: runCatching {
                resolver.openInputStream(fileUri)?.use { readTailFromStream(it, want) } ?: emptyList()
            }.getOrDefault(emptyList())
        }
    }

    private companion object {
        /** Size of each block [readTailFromChannel] reads. */
        const val TAIL_BLOCK_BYTES = 64 * 1024
        /** Added to a log's name for its trimmed copy in a chosen folder while it's written (see trimSafFile). */
        const val TRIMMING = ".trimming"
        /** Added to a log's name for its trimmed copy once it's whole. */
        const val TRIMMED = ".trimmed"
    }

    /**
     * The last [maxLines] lines of a file, read backwards from its end in blocks, so a large
     * log costs what the tail costs rather than the whole file.
     */
    internal fun readTailFromChannel(channel: java.nio.channels.FileChannel, maxLines: Int): List<String> {
        val size = channel.size()
        if (size <= 0L) return emptyList()
        val blocks = java.util.ArrayDeque<ByteArray>()
        var pos = size
        var newlines = 0
        // One newline more than the lines wanted, so the first line kept is whole.
        while (pos > 0 && newlines <= maxLines) {
            val len = minOf(TAIL_BLOCK_BYTES.toLong(), pos).toInt()
            pos -= len
            val buf = java.nio.ByteBuffer.allocate(len)
            while (buf.hasRemaining()) {
                if (channel.read(buf, pos + buf.position()) < 0) break
            }
            val bytes = buf.array()
            for (i in 0 until buf.position()) if (bytes[i] == '\n'.code.toByte()) newlines++
            blocks.addFirst(if (buf.position() == len) bytes else bytes.copyOf(buf.position()))
        }
        val total = blocks.sumOf { it.size }
        val all = ByteArray(total)
        var off = 0
        for (b in blocks) { System.arraycopy(b, 0, all, off, b.size); off += b.size }
        var lines = String(all, Charsets.UTF_8).split('\n')
        // A read that stopped part way into the file starts mid-line.
        if (pos > 0 && lines.isNotEmpty()) lines = lines.drop(1)
        if (lines.isNotEmpty() && lines.last().isEmpty()) lines = lines.dropLast(1)
        return lines.takeLast(maxLines).map { it.removeSuffix("\r") }
    }

    private fun readTailFromStream(input: java.io.InputStream, maxLines: Int): List<String> {
        val dq = java.util.ArrayDeque<String>(maxLines)
        input.bufferedReader(Charsets.UTF_8).useLines { seq ->
            seq.forEach { line ->
                if (dq.size >= maxLines) dq.removeFirst()
                    dq.addLast(line)
            }
        }
        return dq.toList()
    }

    // Purge logs according to the retention policy
    fun purgeOlderThan(days: Int, logFolderUri: String?) {
        // 0 means "keep logs forever"
        if (days <= 0) return
        val cutoff = System.currentTimeMillis() - days.coerceIn(1, 365) * 24L * 60L * 60L * 1000L
        // Internal storage, with a folder chosen too: logs written before it was, or while it
        // couldn't be reached, are kept there. A day's or month's file goes once all of it is
        // older than the cutoff; a conversation's one file loses the lines older than it.
        run {
            internalRoot().walkTopDown().filter { it.isFile }.toList().forEach { f ->
                val end = datedLogFileEndMs(f.name)
                val absPath = f.absolutePath
                // Close the cached writer for this file first, under the file's lock so a line
                // being written finishes first.
                synchronized(writeLockFor(absPath)) {
                    when {
                        end != null -> if (end <= cutoff) { closeWriter(absPath); runCatching { f.delete() } }
                        f.lastModified() < cutoff -> { closeWriter(absPath); runCatching { f.delete() } }
                        else -> runCatching {
                            closeWriter(absPath)
                            val tmp = File(f.parentFile, f.name + ".tmp")
                            val trimmed = f.bufferedReader().use { r -> tmp.bufferedWriter().use { w -> copyLogLinesSince(r, w, cutoff) } }
                            if (!trimmed || !tmp.renameTo(f)) tmp.delete()
                        }
                    }
                }
            }
        }
        if (!logFolderUri.isNullOrBlank()) {
            // SAF storage: query children and delete documents older than the cutoff.
            runCatching { purgeOlderThanSaf(Uri.parse(logFolderUri), cutoff) }
        }
    }

    private fun purgeOlderThanSaf(treeUri: Uri, cutoffMs: Long) {
        val resolver = ctx.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        // Walk one level of network-name subdirectories.
        val netDirs = queryChildren(resolver, treeUri, rootDocId)
        for ((netDocId, netName, netMime) in netDirs) {
            if (netMime != Document.MIME_TYPE_DIR) continue
            runCatching { finishSafTrims(resolver, treeUri, netDocId, netName.trim()) }
            // Only what Heidrun writes there: .txt files, as the search reads. The folder is one
            // someone picked, and may hold their own files and folders beside the logs.
            val files = queryChildren(resolver, treeUri, netDocId)
                .filter { it.mime != Document.MIME_TYPE_DIR && it.name.trim().endsWith(".txt") }
            for ((fileDocId, _, _) in files) {
                // Per file, so one document the provider objects to does not end the sweep.
                runCatching {
                    val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, fileDocId)
                    val modMs = runCatching {
                        resolver.query(
                            fileUri,
                            arrayOf(Document.COLUMN_LAST_MODIFIED),
                            null, null, null
                        )?.use { c ->
                            if (c.moveToFirst()) c.getLong(0) else null
                        }
                    }.getOrNull()
                    val name = files.firstOrNull { it.docId == fileDocId }?.name?.trim().orEmpty()
                    val end = datedLogFileEndMs(name)
                    // A conversation's one file, still written to: only its old lines go.
                    if (end == null && modMs != null && modMs >= cutoffMs) {
                        trimSafFile(resolver, treeUri, netDocId, fileUri, name, cutoffMs, "$treeUri|${netName.trim()}|$name")
                        return@runCatching
                    }
                    if ((end != null && end <= cutoffMs) || (end == null && modMs != null && modMs < cutoffMs)) {
                        // Resolve the writer key before dropping the URI from safFileCache,
                        // which is what the lookup matches on. Most expired files have no
                        // open handle, so no key is the normal case.
                        val writerKey = safWriters.keys().firstOrNull { safFileCache[it] == fileUri }
                        if (writerKey != null) {
                            synchronized(writeLockFor(writerKey)) {
                                safWriters.take(writerKey)?.runCatching { close() }
                            }
                        }
                        safFileCache.entries.removeIf { it.value == fileUri }
                        runCatching { DocumentsContract.deleteDocument(resolver, fileUri) }
                    }
                }
            }
        }
    }

    /**
     * Rewrites a SAF log [fileUri], [name] in [parentDocId], without its lines older than
     * [cutoffMs], when it has any. Never in place, where Heidrun ended part way, or a write that
     * failed, would leave it cut short: see [replaceSafFile]. A provider that can't do that keeps
     * the log whole, to be tried again at the next sweep.
     */
    private fun trimSafFile(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        fileUri: Uri,
        name: String,
        cutoffMs: Long,
        cacheKey: String,
    ) {
        // The lock its lines are written under, and its open stream closed first, so none is lost.
        synchronized(writeLockFor(cacheKey)) {
            safWriters.take(cacheKey)?.runCatching { close() }
            // What's kept goes through a file in the cache, so the log isn't held in memory.
            val tmp = File.createTempFile("trim", ".txt", ctx.cacheDir)
            try {
                val trimmed = resolver.openInputStream(fileUri)?.bufferedReader()?.use { r ->
                    tmp.bufferedWriter().use { w -> copyLogLinesSince(r, w, cutoffMs) }
                } ?: return
                if (!trimmed) return
                // The log's address may change, so the next line looks it up again.
                safFileCache.remove(cacheKey)
                safFileCache.entries.removeIf { it.value == fileUri }
                replaceSafFile(resolver, treeUri, parentDocId, fileUri, name, tmp)
            } finally {
                tmp.delete()
            }
        }
    }

    /**
     * Puts [copy] in place of the log [fileUri], [name] in [parentDocId], by way of a document
     * beside it: written and closed as [name] with [TRIMMING] added, renamed with [TRIMMED] once
     * it's whole, and only then the log removed and the copy given its name. Wherever Heidrun is
     * ended, the log is whole, or its whole copy is waiting for the name, which it's given before
     * the next line is written there or at the next sweep (see [finishSafTrims]). False, with the
     * log as it was, when the provider can't make, write, rename or remove a document.
     */
    private fun replaceSafFile(resolver: ContentResolver, treeUri: Uri, parentDocId: String, fileUri: Uri, name: String, copy: File): Boolean {
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        var copyUri: Uri? = null
        var removing = false
        val ready = runCatching {
            // Not text, so no provider adds .txt to its name, and neither the sweep nor search
            // takes it for a log.
            val made = DocumentsContract.createDocument(resolver, parentUri, "application/octet-stream", name + TRIMMING)
                ?: return@runCatching false
            copyUri = made
            val written = resolver.openOutputStream(made, "w")?.use { out -> copy.inputStream().use { it.copyTo(out) } }
            if (written != copy.length()) return@runCatching false
            val whole = DocumentsContract.renameDocument(resolver, made, name + TRIMMED) ?: return@runCatching false
            copyUri = whole
            // A name the provider made unique wouldn't be found again if Heidrun were ended now.
            if (displayNameOf(resolver, whole) != name + TRIMMED) return@runCatching false
            // The copy is whole and closed: only now does the log go.
            removing = true
            DocumentsContract.deleteDocument(resolver, fileUri)
        }.getOrDefault(false)
        val made = copyUri
        if (!ready) {
            // The copy goes while the log is still there, whole; one that went anyway is replaced.
            if (made != null) runCatching {
                if (removing && !safDocumentExists(resolver, fileUri)) DocumentsContract.renameDocument(resolver, made, name)
                else DocumentsContract.deleteDocument(resolver, made)
            }
            return false
        }
        // Should this fail, the copy takes the name before the next line is written, or at the
        // next sweep.
        runCatching { DocumentsContract.renameDocument(resolver, made!!, name) }
        return true
    }

    private fun displayNameOf(resolver: ContentResolver, uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    /**
     * Finishes the trims of logs in [parentDocId], the folder [netDirName], that Heidrun was ended
     * part way through (see [replaceSafFile]): a copy still being written goes, as its log is
     * whole; a whole copy goes where its log is still there, and takes the log's name where it isn't.
     */
    private fun finishSafTrims(resolver: ContentResolver, treeUri: Uri, parentDocId: String, netDirName: String) {
        for ((_, childName, mime) in queryChildren(resolver, treeUri, parentDocId)) {
            if (mime == Document.MIME_TYPE_DIR) continue
            val n = childName.trim()
            // Only a copy of one of Heidrun's logs: the folder may hold someone's own files.
            val log = when {
                n.endsWith(".txt$TRIMMING") -> n.removeSuffix(TRIMMING)
                n.endsWith(".txt$TRIMMED") -> n.removeSuffix(TRIMMED)
                else -> continue
            }
            // Under the log's lock, and looked at again, so a trim under way isn't taken for one
            // that was ended.
            synchronized(writeLockFor("$treeUri|$netDirName|$log")) {
                runCatching {
                    val copy = findChild(resolver, treeUri, parentDocId, n) ?: return@runCatching
                    val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, copy.first)
                    if (n.endsWith(TRIMMING) || findChild(resolver, treeUri, parentDocId, log) != null) {
                        DocumentsContract.deleteDocument(resolver, uri)
                    } else {
                        DocumentsContract.renameDocument(resolver, uri, log)
                    }
                }
            }
        }
    }

    // SAF helpers
    private fun appendSaf(treeUri: Uri, networkName: String, buffer: String, line: String, timeMs: Long) {
        val resolver = ctx.contentResolver
        val netDirName = safeNetworkDirName(networkName)
        val fileName = fileNameAt(buffer, timeMs)
        val cacheKey = "$treeUri|$netDirName|$fileName"

        // Per-file lock, shared with the internal path. The two key namespaces are distinct
        // (absolute paths against "$treeUri|…" composites) so they cannot collide.
        synchronized(writeLockFor(cacheKey)) {
            // A document deleted while open is only unlinked, so writes to the old stream still
            // succeed into a file no one can see. Drop it once the provider no longer finds it.
            val openUri = safFileCache[cacheKey]
            if (openUri != null && safWriters.peek(cacheKey) != null && !safDocumentExists(resolver, openUri)) {
                safWriters.take(cacheKey)?.runCatching { close() }
                safFileCache.remove(cacheKey)
            }

            // Fast path: write through the open stream.
            val cached = safWriters.acquireExisting(cacheKey)
            if (cached != null) {
                val writeOk = try {
                    runCatching {
                        cached.write((line + "\n").toByteArray(Charsets.UTF_8))
                        cached.flush()
                    }.isSuccess
                } finally {
                    safWriters.release(cacheKey)
                }
                if (writeOk) return
                // The document was probably deleted externally. Drop it and re-resolve, which
                // recreates the file.
                safWriters.take(cacheKey)?.runCatching { close() }
                safFileCache.remove(cacheKey)
            }

            // Slow path: resolve (or create) the document URI, open and cache a new stream.
            // A folder that can't be used, as when its permission is lost, keeps the line in app
            // storage instead, where Settings, Logging counts it, rather than dropping it.
            val fileUri = resolveOrCreateSafFile(resolver, treeUri, netDirName, fileName, cacheKey)
            ?: return appendInternal(networkName, buffer, line, timeMs)

            val stream = runCatching {
                resolver.openOutputStream(fileUri, "wa")
                ?.let { java.io.BufferedOutputStream(it, 8192) }
            }.getOrNull() ?: return appendInternal(networkName, buffer, line, timeMs)

            safWriters.acquire(cacheKey) { stream }
            val writeOk = try {
                runCatching {
                    stream.write((line + "\n").toByteArray(Charsets.UTF_8))
                    stream.flush()
                }.isSuccess
            } finally {
                safWriters.release(cacheKey)
            }
            if (!writeOk) {
                // Opened but the first write failed, so drop it and let the next call retry.
                safWriters.take(cacheKey)?.runCatching { close() }
                safFileCache.remove(cacheKey)
                appendInternal(networkName, buffer, line, timeMs)
            }
        }
    }

    /** False only when the provider finds no [uri]; a query it refuses counts as still there. */
    private fun safDocumentExists(resolver: ContentResolver, uri: Uri): Boolean = runCatching {
        resolver.query(uri, arrayOf(Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { it.moveToFirst() } ?: false
    }.getOrDefault(true)

    /**
     * Resolve the SAF document URI for [fileName] inside the [netDirName] subdirectory of
     * [treeUri], creating the directory and/or file if they do not yet exist.
     * Updates [safFileCache] on success. Returns null if the provider rejects creation,
     * or if the tree URI has been flagged unreadable for this install (e.g. after a
     * backup-restore that brought over the URI string without its persisted permission).
     */
    private fun resolveOrCreateSafFile(
        resolver: ContentResolver,
        treeUri: Uri,
        netDirName: String,
        fileName: String,
        cacheKey: String,
    ): Uri? {
        if (isTreeUriUnreadable(treeUri)) return null
        val rootDocId  = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)

        val netDirUri  = findOrCreateChildDir(resolver, treeUri, rootDocUri, rootDocId, netDirName)
        ?: return null
        val netDirDocId = DocumentsContract.getDocumentId(netDirUri)

        val fileUri = findChild(resolver, treeUri, netDirDocId, fileName)
        ?.let { (docId, _) -> DocumentsContract.buildDocumentUriUsingTree(treeUri, docId) }
        ?: findOrCreateChildFile(resolver, treeUri, netDirUri, netDirDocId, fileName)
        ?: return null

        // netDirUri == fileUri only when createDocument returned null (provider error).
        if (fileUri == netDirUri) return null

        safFileCache[cacheKey] = fileUri
        return fileUri
    }

    private fun findOrCreateChildDir(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocUri: Uri,
        parentDocId: String,
        displayName: String,
    ): Uri? {
        if (isTreeUriUnreadable(treeUri)) return null
        findChild(resolver, treeUri, parentDocId, displayName)?.let { (docId, _) ->
            return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        }
        // createDocument throws SecurityException for the same reason findChild does
        // (the persisted SAF grant isn't valid for this process). Treat the URI as
        // unreadable from now on so we don't keep hammering the provider.
        return try {
            DocumentsContract.createDocument(resolver, parentDocUri, Document.MIME_TYPE_DIR, displayName)
            ?: parentDocUri
        } catch (_: SecurityException) {
            markTreeUriUnreadable(treeUri)
            null
        } catch (_: IllegalArgumentException) {
            markTreeUriUnreadable(treeUri)
            null
        }
    }

    private fun findOrCreateChildFile(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocUri: Uri,
        parentDocId: String,
        displayName: String,
    ): Uri? {
        if (isTreeUriUnreadable(treeUri)) return null
        findChild(resolver, treeUri, parentDocId, displayName)?.let { (docId, _) ->
            return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        }
        // A trimmed copy whose log went as Heidrun was ended (see replaceSafFile) is the log.
        findChild(resolver, treeUri, parentDocId, displayName + TRIMMED)?.let { (docId, _) ->
            val copy = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            runCatching { DocumentsContract.renameDocument(resolver, copy, displayName) }.getOrNull()?.let { return it }
        }
        return try {
            DocumentsContract.createDocument(resolver, parentDocUri, "text/plain", displayName)
            ?: parentDocUri
        } catch (_: SecurityException) {
            markTreeUriUnreadable(treeUri)
            null
        } catch (_: IllegalArgumentException) {
            markTreeUriUnreadable(treeUri)
            null
        }
    }

    /**
     * SAF tree URIs found unreadable in this process (usually a backup restored on a fresh install,
     * whose SAF grant didn't carry over), so later reads skip them. Exposed as
     * [unreadableTreeUrisFlow] for the Settings warning.
     */
    private val unreadableTreeUris = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val _unreadableTreeUrisFlow = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())

    /** Observe the set of SAF tree URIs that the current install can't read. Updated
     *  whenever [findChild] / [queryChildren] / [findOrCreateChildDir] / [findOrCreateChildFile]
     *  hit SecurityException (or IllegalArgumentException on a malformed URI). */
    val unreadableTreeUrisFlow: kotlinx.coroutines.flow.StateFlow<Set<String>>
    get() = _unreadableTreeUrisFlow

    /**
     * Try the folder at [treeUri] again, as when it was just chosen, which gives access to it: the
     * same folder keeps its address, so it may be flagged from before. Flagged again if it still
     * can't be reached.
     */
    fun retryFolder(treeUri: String) {
        clearUnreadable(treeUri)
        runCatching {
            val tree = Uri.parse(treeUri)
            queryChildren(ctx.contentResolver, tree, DocumentsContract.getTreeDocumentId(tree))
        }
    }

    /** Clear the unreadable flag for [treeUri], so it's tried again; see [retryFolder]. */
    fun clearUnreadable(treeUri: String) {
        if (unreadableTreeUris.remove(treeUri)) {
            _unreadableTreeUrisFlow.value = unreadableTreeUris.toSet()
        }
    }

    private fun isTreeUriUnreadable(treeUri: Uri): Boolean =
        unreadableTreeUris.contains(treeUri.toString())

        private fun markTreeUriUnreadable(treeUri: Uri) {
            if (unreadableTreeUris.add(treeUri.toString())) {
                android.util.Log.w(
                    "LogWriter",
                    "SAF tree URI is not readable by this install (probably a stale logFolderUri " +
                    "after backup-restore - SAF permissions don't transfer across reinstalls). " +
                    "Will silently skip log reads/writes for this URI: $treeUri"
                )
                _unreadableTreeUrisFlow.value = unreadableTreeUris.toSet()
            }
        }

        private fun findChild(
            resolver: ContentResolver,
            treeUri: Uri,
            parentDocId: String,
            displayName: String,
        ): Pair<String, String>? {
            if (isTreeUriUnreadable(treeUri)) return null
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
            // ContentResolver.query throws SecurityException when the tree URI's persisted
            // grant isn't valid for this process, typically after a backup restore on a fresh
            // install, since SAF grants don't travel with the data.
            try {
                resolver.query(childrenUri, projection, null, null, null)?.use { c ->
                    val idCol   = c.getColumnIndex(Document.COLUMN_DOCUMENT_ID)
                    val nameCol = c.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = c.getColumnIndex(Document.COLUMN_MIME_TYPE)
                    while (c.moveToNext()) {
                        val name = c.getString(nameCol) ?: continue
                        if (name.trim().equals(displayName, ignoreCase = true))
                            return c.getString(idCol) to c.getString(mimeCol)
                    }
                }
            } catch (_: SecurityException) {
                markTreeUriUnreadable(treeUri)
                return null
            } catch (_: IllegalArgumentException) {
                // Provider rejected the URI shape (very rarely seen with malformed tree URIs
                // after a corrupt restore). Treat the same as a missing folder.
                markTreeUriUnreadable(treeUri)
                return null
            }
            return null
        }

        /** Returns list of (docId, displayName, mimeType) triples for the direct children of [parentDocId]. */
        private data class DocEntry(val docId: String, val name: String, val mime: String)
            private fun queryChildren(resolver: ContentResolver, treeUri: Uri, parentDocId: String): List<DocEntry> {
                if (isTreeUriUnreadable(treeUri)) return emptyList()
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
                val result = mutableListOf<DocEntry>()
                // Same SecurityException-catch rationale as findChild above.
                try {
                    resolver.query(childrenUri, projection, null, null, null)?.use { c ->
                        val idCol   = c.getColumnIndex(Document.COLUMN_DOCUMENT_ID)
                        val nameCol = c.getColumnIndex(Document.COLUMN_DISPLAY_NAME)
                        val mimeCol = c.getColumnIndex(Document.COLUMN_MIME_TYPE)
                        while (c.moveToNext()) {
                            result += DocEntry(
                                c.getString(idCol) ?: continue,
                                               c.getString(nameCol) ?: "",
                                               c.getString(mimeCol) ?: ""
                            )
                        }
                    }
                } catch (_: SecurityException) {
                    markTreeUriUnreadable(treeUri)
                    return emptyList()
                } catch (_: IllegalArgumentException) {
                    markTreeUriUnreadable(treeUri)
                    return emptyList()
                }
                return result
            }

            // Filename helpers
            private fun safeNetworkDirName(networkName: String): String {
                // Network names usually come from the user's profile-name field which is hand-typed
                // and rarely contains FAT/NTFS-illegal characters, but a paranoid pass costs nothing.
                // See safeBufferFileName below for the rationale on the wider character set.
                val cleaned = networkName.trim()
                .replace("\\", "_")
                .replace("/", "_")
                .replace(":", "_")
                .replace("*", "_")
                .replace("?", "_")
                .replace("\"", "_")
                .replace("<", "_")
                .replace(">", "_")
                .replace("|", "_")
                .replace("\u0000", "")
                .trim()
                .take(80)
                return if (cleaned.isBlank() || cleaned == "." || cleaned == "..") "network" else cleaned
            }

            /** Canonical filename for internal storage. '#' is valid on EXT4/F2FS. */
            private fun safeBufferFileName(buffer: String): String {
                // "server.txt" belongs to the server buffer; a query with a nick of that name gets its own file.
                val name = when {
                    buffer == "*server*" -> "server"
                    buffer.trim().equals("server", ignoreCase = true) -> "${buffer.trim()}_"
                    else -> buffer
                }
                // Strip characters that FAT/NTFS-backed storage rejects (SD cards, cloud-synced SAF
                // providers), so the same names work on every storage backend.
                val cleaned = name.trim()
                .replace("\\", "_")
                .replace("/", "_")
                .replace(":", "_")
                .replace("*", "_")
                .replace("?", "_")
                .replace("\"", "_")
                .replace("<", "_")
                .replace(">", "_")
                .replace("|", "_")
                .replace("\u0000", "")
                .trim()
                .take(120)
                val base = if (cleaned.isBlank() || cleaned == "." || cleaned == "..") "buffer" else cleaned
                // A name ending in a date, such as #release.2020-01-01, gets a _ so its log isn't
                // taken for one day's file of another conversation, and deleted with that day.
                return if (DATED_LOG.matches("$base.txt")) "${base}_.txt" else "$base.txt"
            }

            /** Filename for SAF providers. */
            private fun safBufferFileName(buffer: String): String = safeBufferFileName(buffer)

                /** Expose internal log file path for display/sharing purposes. */
                fun logFileInternal(networkName: String, buffer: String): File =
                File(File(internalRoot(), safeNetworkDirName(networkName)), safeBufferFileName(buffer))
}
