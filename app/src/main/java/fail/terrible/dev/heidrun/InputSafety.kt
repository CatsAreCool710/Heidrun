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

// Checks for text that comes from outside: links, other apps, servers, scripts and files. None of
// it may become a second command, a second IRC parameter or a disguised name.

/** Unicode's invisible direction marks, which can make "exe.pdf" read as "fdp.exe". */
internal fun isBidiControl(c: Char): Boolean =
    c == '\u200E' || c == '\u200F' || c == '\u061C' || c in '\u202A'..'\u202E' || c in '\u2066'..'\u2069'

/** A character no IRC name or parameter word may hold: a space, a control or direction character. */
private fun isUnsafeInWord(c: Char): Boolean = c.isWhitespace() || c.isISOControl() || isBidiControl(c)

/**
 * Whether [s], from a link or another app, is one IRC name: a channel, nick or conversation.
 * One word with no comma, so it can't become a second channel, a key or a command.
 */
internal fun isIrcName(s: String): Boolean =
    s.isNotEmpty() && s.length <= 200 && s[0] != ':' && s.none { isUnsafeInWord(it) || it == ',' }

/** Whether [s], from a link, is a usable channel key: one word, with no comma. */
internal fun isLinkKey(s: String): Boolean =
    s.isNotEmpty() && s.length <= 100 && s[0] != ':' && s.none { isUnsafeInWord(it) || it == ',' }

/** A script's command as one line, so a value with a line break in it can't start another. */
internal fun scriptCommandLine(line: String): String =
    line.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').trim()

/**
 * [text] from a field that makes one line to the server, such as a topic, a kick reason or a
 * channel key: a line break at either end goes and one inside is a space, so what follows it,
 * typed or pasted, can't become a second line: a message, or a command.
 */
internal fun oneLine(text: String): String =
    text.replace("\r\n", "\n").replace('\r', '\n').trim('\n').replace('\n', ' ')

/** The link a paste service answered with, if it is one http(s) address, or null. */
internal fun pastedLink(url: String): String? {
    val t = url.trim()
    val web = t.startsWith("https://", ignoreCase = true) || t.startsWith("http://", ignoreCase = true)
    return t.takeIf { web && it.none { c -> isUnsafeInWord(c) } }
}

/**
 * When a server says a message was sent, from its IRCv3 `time` tag, or ZNC's older `t`, such as
 * "2026-12-22T10:00:00.000Z", in ms since 1970; null when it says nothing usable. Never throws,
 * and reads no more than a time can be long.
 */
internal fun serverTimeTagMs(tags: Map<String, String?>): Long? {
    val raw = (tags["time"] ?: tags["t"])?.takeIf { it.length <= 40 } ?: return null
    return runCatching { java.time.Instant.parse(raw).toEpochMilli() }.getOrNull()
}

/** An offered file's name without control or direction characters, which could disguise it. */
internal fun cleanOfferedFileName(name: String): String =
    name.filterNot { it.isISOControl() || isBidiControl(it) }.trim()

/**
 * The name a received file is saved as: its last part only, so no folder in it is followed,
 * without control or direction characters or those a file system refuses, and at most 120
 * characters, a long one shortened before its extension so it still opens as what it is.
 */
internal fun dccSaveName(offered: String): String {
    val base = cleanOfferedFileName(offered.substringAfterLast('/').substringAfterLast('\\'))
        .replace(Regex("[:*?\"<>|]"), "_")
    if (base.isBlank() || base.all { it == '.' }) return "dcc_download.bin"
    if (base.length <= 120) return base
    val ext = base.substringAfterLast('.', "").takeIf { it.isNotEmpty() && it.length <= 16 && it.none { c -> c == ' ' } }
    return if (ext == null) base.take(120) else base.take(120 - ext.length - 1).trimEnd() + "." + ext
}
