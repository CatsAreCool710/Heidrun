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

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

// Finding things in a conversation's scrollback, the lines loaded and the history kept, and going
// to a moment in it, as irssi's /lastlog and /scrollback do.

/** The loaded lines of [key] that [query] is in, by their text or sender, oldest first. */
internal fun IrcViewModel.findMatches(key: String, query: String): List<UiMessage> =
    _state.value.buffers[key]?.messages.orEmpty().filter {
        !it.isSessionDivider && if (query.isBlank()) it.isMention
        else it.text.contains(query, ignoreCase = true) || it.from?.contains(query, ignoreCase = true) == true
    }

/**
 * Finds [query] in [key]: among the lines loaded, the newest match first, or with none there, in
 * the kept history, whose lines around the newest match are loaded to show it. A blank [query]
 * finds the lines that mentioned you.
 */
internal fun IrcViewModel.startFind(key: String, query: String) {
    val matches = findMatches(key, query)
    if (matches.isNotEmpty()) {
        _state.update { it.copy(findOverlay = FindOverlay(query, matches.map { m -> m.id }, matches.lastIndex, key)) }
        return
    }
    findOlderKept(key, query, beforeMs = null) {
        val none = if (query.isBlank()) appContext.getString(R.string.vm_no_mentions_here) else appContext.getString(R.string.vm_no_matches, query)
        append(key, from = null, text = "*** $none", isLocal = true, doNotify = false)
        feedback(none, Feedback.RESULT)
    }
}

/**
 * Loads the kept lines around the newest match for [query] in [key] older than [beforeMs], and
 * shows it as the current match; [onNone] when the kept history has none.
 */
internal fun IrcViewModel.findOlderKept(key: String, query: String, beforeMs: Long?, onNone: () -> Unit) {
    if (!keepsHistory(key)) return onNone()
    val (netId, bufferName) = splitKey(key)
    feedback(appContext.getString(R.string.find_searching_older), Feedback.PROGRESS)
    viewModelScope.launch {
        val hit = runCatching {
            withContext(historyLane) { history.search(query, 1, { 0L }, netId, bufferName, beforeMs = beforeMs, mentionsOnly = query.isBlank()) }
        }.getOrDefault(emptyList()).firstOrNull()?.line ?: return@launch onNone()
        loadKeptAround(key, hit.timeMs) {
            val matches = findMatches(key, query)
            val at = matches.indexOfFirst { it.timeMs == hit.timeMs && it.text == hit.text }.coerceAtLeast(0)
            if (matches.isEmpty()) onNone()
            else _state.update { it.copy(findOverlay = FindOverlay(query, matches.map { m -> m.id }, at, key)) }
        }
    }
}

/** The line [m] in [key], for the chat to scroll to and give the screen reader's focus. */
internal fun IrcViewModel.goToLine(key: String, m: UiMessage) {
    val anchor = m.msgId?.let { "msgid:$it" } ?: "ts:${m.timeMs / 1000}|${m.from}|${stripIrcFormatting(m.text).take(80)}"
    _state.update {
        it.copy(pendingHighlightAnchor = anchor, pendingHighlightSetAtMs = System.currentTimeMillis(), pendingHighlightBufferKey = key)
    }
}

/**
 * /lastlog [-before N] [-after N] [-count] [-case] <text> [count], as irssi's: the lines of
 * [key] that have [text] in them, from the lines loaded and the history kept, listed here oldest
 * first with [N] lines either side, the newest [count] of them; -count says only how many.
 */
internal fun IrcViewModel.lastlogCommand(key: String, args: String) {
    // Its own lines are noted, so a later /lastlog doesn't find them.
    val say = { t: String ->
        append(key, from = null, text = t, isLocal = true, doNotify = false)
        _state.value.buffers[key]?.messages?.lastOrNull()?.let { lastlogLines += it.id }
        Unit
    }
    val words = args.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.toMutableList()
    var before = 0
    var after = 0
    var countOnly = false
    var caseSensitive = false
    val rest = ArrayList<String>()
    var i = 0
    while (i < words.size) {
        when (words[i].lowercase()) {
            "-before" -> { before = words.getOrNull(i + 1)?.toIntOrNull()?.coerceIn(0, 50) ?: 0; i++ }
            "-after" -> { after = words.getOrNull(i + 1)?.toIntOrNull()?.coerceIn(0, 50) ?: 0; i++ }
            "-count" -> countOnly = true
            "-case" -> caseSensitive = true
            else -> rest += words[i]
        }
        i++
    }
    // A number after the text is how many to show, as irssi takes it.
    val limit = if (rest.size > 1) rest.last().toIntOrNull() else null
    val query = (if (limit != null) rest.dropLast(1) else rest).joinToString(" ")
    if (query.isBlank()) return say("*** " + appContext.getString(R.string.vm_lastlog_usage))
    val (netId, bufferName) = splitKey(key)
    val loaded = _state.value.buffers[key]?.messages.orEmpty().filter { !it.isSessionDivider && it.id !in lastlogLines }
    viewModelScope.launch {
        val kept = if (!keepsHistory(key)) emptyList() else runCatching {
            withContext(historyLane) { history.lines(netId, bufferName, LASTLOG_KEPT_LINES, { 0L }) }
        }.getOrDefault(emptyList())
        // One list in time order, each line once whether loaded, kept or both.
        val seen = HashSet<String>()
        val all = (kept + loaded).sortedBy { it.timeMs }.filter { seen.add("${it.timeMs / 1000}|${it.from}|${it.text}") }
        fun has(m: UiMessage) = m.text.contains(query, ignoreCase = !caseSensitive) || (m.from?.contains(query, ignoreCase = !caseSensitive) == true)
        val hits = all.indices.filter { has(all[it]) }
        if (countOnly) return@launch say("*** " + appContext.getString(R.string.vm_lastlog_count, hits.size))
        if (hits.isEmpty()) return@launch say("*** " + appContext.getString(R.string.vm_no_matches, query))
        val shown = hits.takeLast((limit ?: LASTLOG_MAX).coerceIn(1, LASTLOG_MAX))
        if (shown.size < hits.size) say("*** " + appContext.getString(R.string.vm_lastlog_newest, shown.size, hits.size))
        val lines = sortedSetOf<Int>()
        for (h in shown) for (j in (h - before)..(h + after)) if (j in all.indices) lines += j
        say("*** " + appContext.getString(R.string.vm_lastlog_start, query))
        for (j in lines) say(logLineOf(all[j]).replace('\t', ' '))
        say("*** " + appContext.getString(R.string.vm_lastlog_end))
    }
}

/** How many kept lines /lastlog looks through, newest first. */
private const val LASTLOG_KEPT_LINES = 20_000
/** The most matches /lastlog lists. */
private const val LASTLOG_MAX = 500

/**
 * /scrollback goto <time or date> | home | end | older | clear, as irssi's: goes to that moment in
 * [key], loading the history kept from there; home, to the oldest kept; end, to the newest;
 * older loads the page before what's loaded, as the button at the top does.
 */
internal fun IrcViewModel.scrollbackCommand(key: String, args: String) {
    val say = { t: String -> append(key, from = null, text = "*** $t", isLocal = true, doNotify = false) }
    val sub = args.trim().substringBefore(' ').lowercase()
    val rest = args.trim().substringAfter(' ', "").trim()
    val (netId, bufferName) = splitKey(key)
    fun goFrom(timeMs: Long) {
        loadKeptAround(key, timeMs) {
            val line = _state.value.buffers[key]?.messages.orEmpty().firstOrNull { !it.isSessionDivider && it.timeMs >= timeMs }
            if (line != null) goToLine(key, line) else say(appContext.getString(R.string.vm_scrollback_nothing))
        }
    }
    when (sub) {
        "goto", "g" -> {
            val at = parseScrollbackTime(rest) ?: return say(appContext.getString(R.string.vm_scrollback_usage))
            goFrom(at)
        }
        "home" -> viewModelScope.launch {
            val oldest = runCatching { withContext(historyLane) { history.oldest(netId, bufferName) } }.getOrNull()
                ?: _state.value.buffers[key]?.messages?.firstOrNull { !it.isSessionDivider }?.timeMs
                ?: return@launch say(appContext.getString(R.string.vm_scrollback_nothing))
            goFrom(oldest)
        }
        "end" -> _state.value.buffers[key]?.messages?.lastOrNull { !it.isSessionDivider }?.let { goToLine(key, it) }
        "older" -> loadOlderAndSay(key)
        "clear" -> sendInput("/clear", key)
        else -> say(appContext.getString(R.string.vm_scrollback_usage))
    }
}

/** Goes to the oldest line kept of [key], as /scrollback home does. */
fun IrcViewModel.goToOldest(key: String) = scrollbackCommand(key, "home")

/**
 * A moment as /scrollback goto takes it, as irssi does: "14:05" today, "2026-11-30", "11-30" this
 * year, or a date and a time; null when it isn't one.
 */
internal fun parseScrollbackTime(text: String, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): Long? {
    val parts = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.isEmpty() || parts.size > 2) return null
    fun time(s: String): LocalTime? = runCatching { LocalTime.parse(if (s.count { it == ':' } == 1) "$s:00" else s) }.getOrNull()
    fun date(s: String): LocalDate? = runCatching { LocalDate.parse(s) }.getOrNull()
        ?: runCatching { LocalDate.parse("${today.year}-$s") }.getOrNull()
    val dt = when {
        parts.size == 1 -> time(parts[0])?.let { LocalDateTime.of(today, it) } ?: date(parts[0])?.atStartOfDay()
        else -> {
            val d = date(parts[0]) ?: return null
            val t = time(parts[1]) ?: return null
            LocalDateTime.of(d, t)
        }
    } ?: return null
    return dt.atZone(zone).toInstant().toEpochMilli()
}
