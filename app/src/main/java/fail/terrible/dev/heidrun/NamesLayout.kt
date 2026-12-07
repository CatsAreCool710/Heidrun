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

/** How much smaller /names's text is drawn when Columns, smaller to fit, fits more columns. */
internal const val NAMES_SHRUNK = 0.75f

/**
 * A channel's people laid out as irssi's /names lays them out (fe-channels.c, display_sorted_nicks):
 * each as "[@nick   ] ", padded to its column's widest, the columns filled top to bottom, as many
 * as fit in [maxWidth] characters, up to [maxColumns]. [nicks] are (mode, nick) in the order
 * shown, the mode a prefix symbol or ' '.
 */
internal fun namesColumns(nicks: List<Pair<Char, String>>, maxWidth: Int, maxColumns: Int = 6): List<String> {
    if (nicks.isEmpty()) return emptyList()
    // "[ ] ", the part of each item that isn't the nick.
    val extra = 4
    val n = nicks.size
    var cols = minOf(maxColumns, n).coerceAtLeast(1)
    var widths: IntArray
    var rows: Int
    while (true) {
        rows = (n + cols - 1) / cols
        // As many columns as the rows need: fewer than asked when the last ones would be empty.
        cols = (n + rows - 1) / rows
        widths = IntArray(cols) { c ->
            (c * rows until minOf(n, (c + 1) * rows)).maxOf { nicks[it].second.length.coerceAtLeast(3) } + extra
        }
        if (cols == 1 || widths.sum() <= maxWidth) break
        cols--
    }
    return (0 until rows).map { r ->
        buildString {
            for (c in 0 until cols) {
                val i = c * rows + r
                if (i >= n) break
                val (mode, nick) = nicks[i]
                append('[').append(mode).append(nick.padEnd(widths[c] - extra)).append("] ")
            }
        }.trimEnd()
    }
}

/** A rank the nick menu gives or takes: the channel mode [mode], and whether the nick [has] it. */
internal data class RankAction(val mode: Char, val has: Boolean)

/**
 * The ranks the nick menu offers for a nick holding the rank modes [held], on a server whose
 * PREFIX modes are [prefixModes]: op and halfop when [canGiveOp], voice when [canVoice], each
 * only where the server has it.
 */
internal fun rankActions(prefixModes: String, held: Set<Char>, canGiveOp: Boolean, canVoice: Boolean): List<RankAction> =
    listOfNotNull(
        RankAction('o', 'o' in held).takeIf { canGiveOp && 'o' in prefixModes },
        RankAction('h', 'h' in held).takeIf { canGiveOp && 'h' in prefixModes },
        RankAction('v', 'v' in held).takeIf { canVoice && 'v' in prefixModes },
    )

/**
 * The channel modes a halfop may set: bans and their exceptions, invite-only, the key and limit,
 * moderated, no outside messages, the topic lock, no CTCP, registered users only, and voice, as on
 * UnrealIRCd, Hybrid and InspIRCd. Private, secret and no colour are left to ops.
 */
internal const val HALFOP_MODES = "beIiklmntCMRv"

/** Whether channel mode [mode] may be set by you: any by an op, [HALFOP_MODES] by a halfop. */
internal fun maySetMode(mode: Char, isOp: Boolean, isHalfOp: Boolean): Boolean =
    isOp || (isHalfOp && mode in HALFOP_MODES)

/** The channel modes other than lists in CHANMODES [chanModes]: those with a value and the switches. Null without it. */
internal fun channelModeLetters(chanModes: String?): String? =
    chanModes?.split(',')?.drop(1)?.joinToString("")

/** How many of [modes] are ops (the op symbol or above in [prefixes]), halfops, voices and the rest, as irssi counts them. */
internal fun namesCounts(modes: List<Char>, prefixes: String): IntArray {
    val opAt = prefixes.indexOf('@').let { if (it < 0) 0 else it }
    val out = IntArray(4)
    for (m in modes) {
        val at = prefixes.indexOf(m)
        when {
            at < 0 -> out[3]++
            m == '%' -> out[1]++
            m == '+' -> out[2]++
            at <= opAt -> out[0]++
            else -> out[3]++
        }
    }
    return out
}
