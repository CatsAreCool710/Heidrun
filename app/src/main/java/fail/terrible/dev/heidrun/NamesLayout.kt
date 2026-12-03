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
