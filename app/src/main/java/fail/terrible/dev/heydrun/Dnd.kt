/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/*
 * Heydrun's own Do not disturb: its sounds, reading aloud, vibration and flashes held back, and
 * notifications posted without sound, until a time or until turned off. Android's Do not disturb
 * is separate and still applies. Connection alerts and errors always get through, and so can
 * private messages and chosen nicks.
 */

/** [UiSettings.dndUntilMs] for Do not disturb that lasts until it's turned off. */
internal const val DND_UNTIL_OFF = Long.MAX_VALUE

/** The longest a number of minutes may ask for: a week. */
private const val DND_MAX_MINUTES = 7 * 24 * 60L

/** Whether Do not disturb is on at [nowMs], for a [untilMs] as stored. */
internal fun dndOn(untilMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean = untilMs > nowMs

/**
 * Whether something from [from] (a nick, or null for a line with no sender) gets through Do not
 * disturb: a private message when [allowPrivate], or anything from a nick in [allowNicks].
 */
internal fun dndLetsThrough(allowPrivate: Boolean, allowNicks: Collection<String>, from: String?, isPrivate: Boolean): Boolean =
    (isPrivate && allowPrivate) || (from != null && allowNicks.any { it.equals(from, ignoreCase = true) })

/** What a /dnd command asks for. */
internal sealed interface DndRequest {
    /** On until [untilMs] ([DND_UNTIL_OFF] for until turned off), setting away when [away]. */
    data class On(val untilMs: Long, val away: Boolean) : DndRequest
    /** /dnd alone: on until turned off if it's off, off if it's on. */
    data class Toggle(val away: Boolean) : DndRequest
    object Off : DndRequest
    data class Allow(val nick: String) : DndRequest
    data class Deny(val nick: String) : DndRequest
    object ListAllowed : DndRequest
    /** Not understood; the usage is shown. */
    object Bad : DndRequest
}

/**
 * Reads /dnd's [args]: nothing (toggle), "off", a number of minutes, a length such as "2h" or
 * "1d", "until 14:30", "allow <nick>", "deny <nick>" or "list". "-a" anywhere also sets away.
 */
internal fun parseDnd(args: String, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): DndRequest {
    val words = args.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val away = words.any { it.equals("-a", ignoreCase = true) }
    val rest = words.filterNot { it.equals("-a", ignoreCase = true) }
    if (rest.isEmpty()) return DndRequest.Toggle(away)
    val first = rest[0].lowercase(Locale.ROOT)
    return when {
        first == "off" && rest.size == 1 -> DndRequest.Off
        first == "list" && rest.size == 1 -> DndRequest.ListAllowed
        first == "allow" && rest.size == 2 && isIrcName(rest[1]) -> DndRequest.Allow(rest[1])
        first == "deny" && rest.size == 2 && isIrcName(rest[1]) -> DndRequest.Deny(rest[1])
        first == "until" && rest.size == 2 -> nextTime(rest[1], nowMs, zone)?.let { DndRequest.On(it, away) } ?: DndRequest.Bad
        rest.size == 1 && first.length in 1..5 && first.all { it.isDigit() } -> {
            val minutes = first.toLong()
            if (minutes in 1..DND_MAX_MINUTES) DndRequest.On(nowMs + minutes * 60_000L, away) else DndRequest.Bad
        }
        rest.size == 1 -> parseMuteLength(first)?.let { DndRequest.On(nowMs + it, away) } ?: DndRequest.Bad
        else -> DndRequest.Bad
    }
}

/** The next time the clock reads [text] ("14:30" or "9:05"), today or else tomorrow. */
private fun nextTime(text: String, nowMs: Long, zone: ZoneId): Long? {
    val m = Regex("^(\\d{1,2}):(\\d{2})$").find(text) ?: return null
    val h = m.groupValues[1].toInt()
    val min = m.groupValues[2].toInt()
    if (h > 23 || min > 59) return null
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    var at = now.with(LocalTime.of(h, min))
    if (!at.isAfter(now)) at = at.plusDays(1)
    return at.toInstant().toEpochMilli()
}
