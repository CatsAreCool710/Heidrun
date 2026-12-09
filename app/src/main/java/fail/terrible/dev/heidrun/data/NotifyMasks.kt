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

package fail.terrible.dev.heidrun.data

import fail.terrible.dev.heidrun.withoutNickPrefix

/**
 * Matching for NetworkProfile.highlightIgnoreMasks.
 *
 * Shared because the same list decides whether a message raises an alert on the live
 * connection and whether it raises one when the same message arrives as a Web Push
 */
object NotifyMasks {

    /** [nick] with any channel status prefix removed, or null when it is blank. */
    fun bareNick(nick: String?): String? =
        nick?.trim()?.withoutNickPrefix()?.takeIf { it.isNotBlank() }

    /** Match an IRC-style glob pattern (*, ?) against [input], case-insensitive. */
    fun matchIrcGlob(pattern: String, input: String): Boolean = globRegex(pattern).matcher(input).matches()

    /** Patterns made into regexes once, as the same few masks are matched against every line. */
    private val globs = java.util.concurrent.ConcurrentHashMap<String, com.google.re2j.Pattern>()

    /**
     * [pattern] as a regex: `*` any run, `?` any one character, the rest as written, ignoring case.
     * RE2/J, as a mask such as `*a*a*a*b`, from a script's filter or a list, would take a
     * backtracking matcher minutes over a long line that nearly matches.
     */
    fun globRegex(pattern: String): com.google.re2j.Pattern {
        globs[pattern]?.let { return it }
        if (globs.size > 512) globs.clear()
        val rx = buildString {
            append("(?is)")
            for (ch in pattern) when (ch) {
                '*' -> append(".*")
                '?' -> append(".")
                else -> append(com.google.re2j.Pattern.quote(ch.toString()))
            }
        }
        return com.google.re2j.Pattern.compile(rx).also { globs[pattern] = it }
    }

    /**
     * True when [nick] matches any of [masks], each read as a regex (`/.../`), an IRC
     * glob (`*` / `?`), or a plain case-insensitive nick.
     */
    fun mutesNick(masks: List<String>, nick: String?): Boolean {
        val base = bareNick(nick) ?: return false
        if (masks.isEmpty()) return false
        return masks.any { raw ->
            val m = raw.trim()
            when {
                m.isEmpty() -> false
                m.length >= 2 && m.startsWith("/") && m.endsWith("/") ->
                    // RE2/J, as for globs; it has no lookaround or backreferences.
                    runCatching {
                        com.google.re2j.Pattern.compile(m.substring(1, m.length - 1), com.google.re2j.Pattern.CASE_INSENSITIVE)
                            .matcher(base).find()
                    }.getOrDefault(false)
                m.contains('*') || m.contains('?') -> matchIrcGlob(m, base)
                else -> m.equals(base, ignoreCase = true)
            }
        }
    }
}
