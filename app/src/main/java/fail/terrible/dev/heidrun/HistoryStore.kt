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

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import fail.terrible.dev.heidrun.crypto.E2eScheme
import org.json.JSONObject

/** How long and how much history is kept: see [HistoryStore.tidy]. */
data class HistoryPolicy(val days: Int, val eventsSooner: Boolean, val eventDays: Int, val maxMb: Int)

/** The history's limits as Settings say. */
val UiSettings.historyPolicy: HistoryPolicy get() = HistoryPolicy(historyDays, historyEventsSooner, historyEventDays, historyMaxMb)

/**
 * The history kept on the phone to scroll back through: every line of a conversation as it was
 * shown, with its time, sender, kind and message id, in Android's own SQLite, in app storage
 * where no other app can read it.
 *
 * Lines are kept by network id, which a rename doesn't change, and buffer name. A line with a
 * message id is kept once whichever way it arrives, live or replayed by the server; one without
 * is kept once per sender, text and moment. Not thread-safe by itself: callers keep to one lane.
 */
class HistoryStore(context: Context?, name: String? = FILE_NAME) {
    private val helper = object : SQLiteOpenHelper(context, name, null, VERSION) {
        // Reading scrollback never waits on a line being kept.
        override fun onConfigure(db: SQLiteDatabase) {
            db.enableWriteAheadLogging()
            // What's deleted, as a deleted message's words, is overwritten rather than left in the file.
            db.rawQuery("PRAGMA secure_delete = ON", null).use { it.moveToFirst() }
        }

        override fun onCreate(db: SQLiteDatabase) {
            // event: a join, part, quit, nick or mode change and the like, which can go sooner
            // than what people said; mention: a line that mentions you, for the Mentions list.
            db.execSQL(
                "CREATE TABLE lines (id INTEGER PRIMARY KEY, net TEXT NOT NULL, buffer TEXT NOT NULL, " +
                    "time INTEGER NOT NULL, msgid TEXT, sender TEXT, text TEXT NOT NULL, folded TEXT NOT NULL DEFAULT '', " +
                    "action INTEGER NOT NULL DEFAULT 0, event INTEGER NOT NULL DEFAULT 0, " +
                    "mention INTEGER NOT NULL DEFAULT 0, extra TEXT)"
            )
            db.execSQL("CREATE INDEX lines_place ON lines (net, buffer, time, id)")
            db.execSQL("CREATE UNIQUE INDEX lines_msgid ON lines (net, buffer, msgid) WHERE msgid IS NOT NULL")
            db.execSQL("CREATE INDEX lines_time ON lines (time)")
            db.execSQL("CREATE INDEX lines_mention ON lines (time) WHERE mention = 1")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    }

    private val db: SQLiteDatabase get() = helper.writableDatabase

    /**
     * Keeps [m] as a line of [buffer] on [netId], unless it's already kept. A copy without a
     * message id that arrives again with one, as our own line does when the server replays it,
     * takes the id. A [fresh] line, said just now and not replayed, is never a copy, however like
     * the one before it. Returns true when a line was added.
     */
    fun add(netId: String, buffer: String, m: UiMessage, skewMs: Long = SKEW_MS, event: Boolean = false, fresh: Boolean = false): Boolean {
        val key = buffer.lowercase()
        if (fresh) {
            // Typed just now: kept, and its echo or replay then gives it its id.
        } else if (m.msgId != null) {
            if (exists("msgid = ?", netId, key, m.msgId)) return false
            val copy = findCopy(netId, key, m, skewMs, withoutIdOnly = true)
            if (copy != null) {
                db.update("lines", ContentValues().apply { put("msgid", m.msgId) }, "id = ?", arrayOf(copy.toString()))
                return false
            }
        } else if (findCopy(netId, key, m, skewMs, withoutIdOnly = false) != null) {
            return false
        }
        val values = ContentValues().apply {
            put("net", netId)
            put("buffer", key)
            put("time", m.timeMs)
            put("msgid", m.msgId)
            put("sender", m.from)
            put("text", m.text)
            put("folded", m.text.lowercase())
            put("action", if (m.isAction) 1 else 0)
            put("event", if (event) 1 else 0)
            put("mention", if (m.isMention) 1 else 0)
            put("extra", extraOf(m))
        }
        return db.insert("lines", null, values) != -1L
    }

    /** Gives the kept copy of [sent], a line of ours, the [msgId] and server's time ([serverMs]) of its echo. */
    fun echoed(netId: String, buffer: String, sent: UiMessage, msgId: String?, serverMs: Long?) {
        val key = buffer.lowercase()
        val copy = findCopy(netId, key, sent, 0, withoutIdOnly = true) ?: return
        val values = ContentValues()
        if (msgId != null && !exists("msgid = ?", netId, key, msgId)) values.put("msgid", msgId)
        if (serverMs != null) values.put("time", serverMs)
        if (values.size() > 0) db.update("lines", values, "id = ?", arrayOf(copy.toString()))
    }

    /**
     * Up to [limit] lines of [buffer] on [netId], oldest first: the newest ones, or with [beforeMs]
     * the newest before that moment, or with [fromMs] the first from that moment on. Without
     * events, with [messagesOnly].
     */
    fun lines(
        netId: String, buffer: String, limit: Int, nextId: () -> Long,
        beforeMs: Long? = null, fromMs: Long? = null, messagesOnly: Boolean = false,
    ): List<UiMessage> {
        val where = StringBuilder("net = ? AND buffer = ?")
        val args = mutableListOf(netId, buffer.lowercase())
        if (beforeMs != null) { where.append(" AND time < ?"); args.add(beforeMs.toString()) }
        if (fromMs != null) { where.append(" AND time >= ?"); args.add(fromMs.toString()) }
        if (messagesOnly) where.append(" AND event = 0")
        val forward = fromMs != null
        val found = db.query("lines", COLUMNS, where.toString(), args.toTypedArray(), null, null,
            if (forward) "time ASC, id ASC" else "time DESC, id DESC", limit.toString())
            .use { c -> buildList { while (c.moveToNext()) add(read(c, nextId)) } }
        return if (forward) found else found.asReversed()
    }

    /** The lines around [timeMs] in [buffer] on [netId]: [before] before it and [after] from it on, oldest first. */
    fun around(netId: String, buffer: String, timeMs: Long, before: Int, after: Int, nextId: () -> Long, messagesOnly: Boolean = false): List<UiMessage> =
        lines(netId, buffer, before, nextId, beforeMs = timeMs, messagesOnly = messagesOnly) +
            lines(netId, buffer, after, nextId, fromMs = timeMs, messagesOnly = messagesOnly)

    /** The oldest kept moment in [buffer] on [netId], or null with nothing kept. */
    fun oldest(netId: String, buffer: String): Long? =
        db.rawQuery("SELECT MIN(time) FROM lines WHERE net = ? AND buffer = ?", arrayOf(netId, buffer.lowercase()))
            .use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }

    /** Lines that mention you, newest first. */
    fun mentions(limit: Int, nextId: () -> Long): List<Found> =
        db.query("lines", arrayOf("net", "buffer") + COLUMNS, "mention = 1", null, null, null, "time DESC, id DESC", limit.toString())
            .use { c -> buildList { while (c.moveToNext()) add(Found(c.getString(0), c.getString(1), read(c, nextId, offset = 2))) } }

    /** Takes [msgId], or the line from [sender] at [timeMs] saying [text], off the mentions; every one without either. */
    fun unmarkMentions(netId: String? = null, buffer: String? = null, msgId: String? = null, sender: String? = null, timeMs: Long? = null, text: String? = null) {
        val values = ContentValues().apply { put("mention", 0) }
        when {
            netId == null -> db.update("lines", values, "mention = 1", null)
            msgId != null -> db.update("lines", values, "net = ? AND buffer = ? AND msgid = ?", arrayOf(netId, buffer.orEmpty().lowercase(), msgId))
            timeMs != null && text != null -> db.update("lines", values,
                "net = ? AND buffer = ? AND time BETWEEN ? AND ? AND text = ? AND mention = 1",
                arrayOf(netId, buffer.orEmpty().lowercase(), (timeMs - SKEW_MS).toString(), (timeMs + SKEW_MS).toString(), text))
        }
    }

    /** Every conversation with lines kept, as (network id, buffer). */
    fun conversations(): List<Pair<String, String>> =
        db.rawQuery("SELECT DISTINCT net, buffer FROM lines ORDER BY net, buffer", null)
            .use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) } }

    /**
     * Each kept line of [buffer] on [netId], oldest first, a page at a time, to [each]: from
     * [fromMs] on and before [beforeMs] where given, and without events with [messagesOnly].
     */
    fun forEachLine(
        netId: String, buffer: String, nextId: () -> Long,
        fromMs: Long? = null, beforeMs: Long? = null, messagesOnly: Boolean = false,
        each: (UiMessage) -> Unit,
    ) {
        var afterTime = Long.MIN_VALUE
        var afterId = -1L
        val bounds = buildString {
            if (fromMs != null) append(" AND time >= $fromMs")
            if (beforeMs != null) append(" AND time < $beforeMs")
            if (messagesOnly) append(" AND event = 0")
        }
        while (true) {
            val page = db.query("lines", arrayOf("id") + COLUMNS,
                "net = ? AND buffer = ? AND (time > ? OR (time = ? AND id > ?))$bounds",
                arrayOf(netId, buffer.lowercase(), afterTime.toString(), afterTime.toString(), afterId.toString()),
                null, null, "time ASC, id ASC", "500")
                .use { c -> buildList { while (c.moveToNext()) add(c.getLong(0) to read(c, nextId, offset = 1)) } }
            if (page.isEmpty()) return
            page.forEach { each(it.second) }
            afterTime = page.last().second.timeMs
            afterId = page.last().first
        }
    }

    /** Keeps [reactions] with the kept line [msgId], as they are now. */
    fun setReactions(netId: String, buffer: String, msgId: String, reactions: Map<String, Set<String>>) {
        val key = buffer.lowercase()
        val extra = db.query("lines", arrayOf("extra"), "net = ? AND buffer = ? AND msgid = ?", arrayOf(netId, key, msgId), null, null, null, "1")
            .use { if (it.moveToFirst()) (it.getString(0) ?: "") else null } ?: return
        val o = runCatching { JSONObject(extra.ifEmpty { "{}" }) }.getOrElse { JSONObject() }
        if (reactions.isEmpty()) o.remove("react") else o.put("react", reactionsJson(reactions))
        db.update("lines", ContentValues().apply { put("extra", if (o.length() == 0) null else o.toString()) },
            "net = ? AND buffer = ? AND msgid = ?", arrayOf(netId, key, msgId))
    }

    /** Lines of every buffer whose text contains [query], ignoring case, newest first; from [sender] only, with one. */
    fun search(query: String, limit: Int, nextId: () -> Long, netId: String? = null, buffer: String? = null, sender: String? = null, beforeMs: Long? = null, mentionsOnly: Boolean = false): List<Found> {
        // Against the text in lower case, as Kotlin folds it, since SQLite's own LIKE folds only English letters.
        val where = StringBuilder("folded LIKE ? ESCAPE '\\'")
        val args = mutableListOf("%" + query.lowercase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%")
        // The lines that mentioned you, as they were shown: their own mark, kept when one is taken
        // off the Mentions list. Quotes in values are escaped in the JSON, so only the key matches.
        if (mentionsOnly) where.append(" AND extra LIKE '%\"mention\":true%'")
        if (sender != null) { where.append(" AND sender = ? COLLATE NOCASE"); args.add(sender) }
        if (netId != null) { where.append(" AND net = ?"); args.add(netId) }
        if (buffer != null) { where.append(" AND buffer = ?"); args.add(buffer.lowercase()) }
        if (beforeMs != null) { where.append(" AND time < ?"); args.add(beforeMs.toString()) }
        return db.query("lines", arrayOf("net", "buffer") + COLUMNS, where.toString(), args.toTypedArray(), null, null, "time DESC, id DESC", limit.toString())
            .use { c -> buildList { while (c.moveToNext()) add(Found(c.getString(0), c.getString(1), read(c, nextId, offset = 2))) } }
    }

    /** A line [search] found, with where it was. */
    data class Found(val netId: String, val buffer: String, val line: UiMessage)

    /**
     * Puts [text] in place of the kept line [msgId] and drops the rest of what it showed, as for a
     * message its sender deleted. Returns true when there was one.
     */
    fun replaceText(netId: String, buffer: String, msgId: String, text: String): Boolean {
        val values = ContentValues().apply {
            put("text", text); put("folded", text.lowercase()); put("sender", null as String?)
            put("action", 0); put("mention", 0); put("extra", null as String?)
        }
        return db.update("lines", values, "net = ? AND buffer = ? AND msgid = ?", arrayOf(netId, buffer.lowercase(), msgId)) > 0
    }

    /** Forgets events, such as joins and parts, older than [days] days; 0 keeps them all. */
    fun forgetEventsOlderThan(days: Int, nowMs: Long = System.currentTimeMillis()): Int =
        if (days <= 0) 0 else db.delete("lines", "event = 1 AND time < ?", arrayOf((nowMs - days * DAY_MS).toString()))

    /** Bytes the database takes. */
    fun usedBytes(): Long {
        fun pragma(name: String) = db.rawQuery("PRAGMA $name", null).use { if (it.moveToFirst()) it.getLong(0) else 0L }
        return pragma("page_count") * pragma("page_size")
    }

    /**
     * About what the kept lines take, their text and the rest, with their share of the indexes.
     * Unlike [usedBytes], it falls as soon as lines go, before the file is compacted.
     */
    private fun linesBytes(): Long =
        db.rawQuery("SELECT IFNULL(SUM(LENGTH(text) + LENGTH(folded) + LENGTH(IFNULL(extra, '')) + LENGTH(IFNULL(sender, '')) + " +
            "2 * LENGTH(IFNULL(msgid, '')) + 2 * LENGTH(buffer) + 2 * LENGTH(net) + $ROW_BYTES), 0) FROM lines", null)
            .use { if (it.moveToFirst()) it.getLong(0) else 0L }

    /**
     * Forgets the oldest lines, a batch at a time, until the rest take at most [maxBytes], events
     * first with [eventsFirst], then compacts the file so it's that size. 0 is no limit. Returns
     * how many went.
     */
    fun trimTo(maxBytes: Long, eventsFirst: Boolean = false): Int {
        if (maxBytes <= 0 || usedBytes() <= maxBytes) return 0
        var gone = 0
        for (which in if (eventsFirst) listOf("event = 1", "1") else listOf("1")) {
            while (linesBytes() > maxBytes) {
                val n = db.delete("lines", "id IN (SELECT id FROM lines WHERE $which ORDER BY time ASC LIMIT 500)", null)
                if (n == 0) break
                gone += n
            }
        }
        if (gone > 0) db.execSQL("VACUUM")
        return gone
    }

    /** Applies [policy]: lines past their days go, events sooner if chosen, then the oldest past the size limit. */
    fun tidy(policy: HistoryPolicy, nowMs: Long = System.currentTimeMillis()) {
        forgetOlderThan(policy.days, nowMs)
        if (policy.eventsSooner) forgetEventsOlderThan(policy.eventDays, nowMs)
        trimTo(policy.maxMb * 1024L * 1024L, eventsFirst = policy.eventsSooner)
        compactIfMuchIsFree()
    }

    /**
     * Gives the space of forgotten lines back once a quarter of the file is free: compacting
     * rewrites the whole file, too much to do for every few lines that go.
     */
    private fun compactIfMuchIsFree() {
        fun pragma(name: String) = db.rawQuery("PRAGMA $name", null).use { if (it.moveToFirst()) it.getLong(0) else 0L }
        val pages = pragma("page_count")
        if (pages > 0 && pragma("freelist_count") * 4 >= pages) db.execSQL("VACUUM")
    }

    /** Forgets lines older than [days] days; 0 keeps them all. Returns how many went. */
    fun forgetOlderThan(days: Int, nowMs: Long = System.currentTimeMillis()): Int =
        if (days <= 0) 0 else db.delete("lines", "time < ?", arrayOf((nowMs - days * DAY_MS).toString()))

    /** Forgets [netId]'s lines, or only [buffer]'s with one given. */
    fun forget(netId: String, buffer: String? = null): Int =
        (if (buffer == null) db.delete("lines", "net = ?", arrayOf(netId))
        else db.delete("lines", "net = ? AND buffer = ?", arrayOf(netId, buffer.lowercase())))
            .also { if (it > 0) compactIfMuchIsFree() }

    /** Forgets every line, and gives the space back. */
    fun forgetAll() {
        db.delete("lines", null, null)
        db.execSQL("VACUUM")
    }

    /** How many lines are kept. */
    fun count(): Long = android.database.DatabaseUtils.queryNumEntries(db, "lines")

    fun close() = helper.close()

    private fun exists(clause: String, netId: String, buffer: String, value: String): Boolean =
        db.query("lines", arrayOf("id"), "net = ? AND buffer = ? AND $clause", arrayOf(netId, buffer, value), null, null, null, "1")
            .use { it.moveToFirst() }

    /** The id of a kept copy of [m]: same sender, text and kind, within [skewMs] of its time. */
    private fun findCopy(netId: String, buffer: String, m: UiMessage, skewMs: Long, withoutIdOnly: Boolean): Long? {
        val where = StringBuilder("net = ? AND buffer = ? AND time BETWEEN ? AND ? AND text = ? AND action = ?")
        val args = mutableListOf(netId, buffer, (m.timeMs - skewMs).toString(), (m.timeMs + skewMs).toString(), m.text, if (m.isAction) "1" else "0")
        if (m.from == null) where.append(" AND sender IS NULL") else { where.append(" AND sender = ?"); args.add(m.from) }
        if (withoutIdOnly) where.append(" AND msgid IS NULL")
        return db.query("lines", arrayOf("id"), where.toString(), args.toTypedArray(), null, null, null, "1")
            .use { if (it.moveToFirst()) it.getLong(0) else null }
    }

    private fun read(c: Cursor, nextId: () -> Long, offset: Int = 0): UiMessage {
        val extra = c.getString(offset + 5)?.let { runCatching { JSONObject(it) }.getOrNull() }
        fun flag(k: String) = extra?.optBoolean(k, false) == true
        fun text(k: String) = extra?.optString(k, "")?.takeIf { it.isNotEmpty() }
        return UiMessage(
            id = nextId(),
            timeMs = c.getLong(offset),
            msgId = c.getString(offset + 1),
            from = c.getString(offset + 2),
            text = c.getString(offset + 3),
            isAction = c.getInt(offset + 4) != 0,
            isMotd = flag("motd"),
            replyToMsgId = text("reply"),
            encryption = text("enc")?.let { n -> E2eScheme.entries.firstOrNull { it.name == n } },
            unencrypted = flag("unenc"),
            multiline = flag("multi"),
            fromOper = flag("oper"),
            fromBot = flag("bot"),
            relayedBy = text("via"),
            channelContext = text("ctx"),
            presence = text("presence")?.let { n -> Presence.entries.firstOrNull { it.name == n } },
            isMention = flag("mention"),
            reactions = extra?.optJSONObject("react")?.let { r ->
                r.keys().asSequence().associateWith { k -> r.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty() }
            }.orEmpty(),
            fromLog = true,
        )
    }

    private fun reactionsJson(reactions: Map<String, Set<String>>) = JSONObject().apply {
        for ((k, nicks) in reactions) put(k, org.json.JSONArray(nicks.toList()))
    }

    /** The rest of what's shown for [m], as JSON, or null when there's none. */
    private fun extraOf(m: UiMessage): String? {
        val o = JSONObject()
        if (m.isMotd) o.put("motd", true)
        m.replyToMsgId?.let { o.put("reply", it) }
        m.encryption?.let { o.put("enc", it.name) }
        if (m.unencrypted) o.put("unenc", true)
        if (m.multiline) o.put("multi", true)
        if (m.fromOper) o.put("oper", true)
        if (m.fromBot) o.put("bot", true)
        m.relayedBy?.let { o.put("via", it) }
        m.channelContext?.let { o.put("ctx", it) }
        m.presence?.let { o.put("presence", it.name) }
        if (m.isMention) o.put("mention", true)
        if (m.reactions.isNotEmpty()) o.put("react", reactionsJson(m.reactions))
        return if (o.length() == 0) null else o.toString()
    }

    companion object {
        const val FILE_NAME = "history.db"
        private const val VERSION = 1
        private const val DAY_MS = 24L * 60 * 60 * 1000
        /** How far apart two copies of a line without a message id can be: as for lines on screen. */
        const val SKEW_MS = BufferLog.SIGNATURE_SKEW_SECONDS * 1000
        /** The same for our own lines, kept at the phone's time and replayed at the server's. */
        const val OWN_SKEW_MS = BufferLog.OWN_SIGNATURE_SKEW_SECONDS * 1000
        private val COLUMNS = arrayOf("time", "msgid", "sender", "text", "action", "extra")
        /** What a line takes besides its text: its numbers, its row and its place in each index. */
        private const val ROW_BYTES = 64
    }
}
