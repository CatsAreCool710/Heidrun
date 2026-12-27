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

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import java.text.FieldPosition
import java.util.Locale

// Sizes, speeds and times as Heidrun shows them, and in words for a screen reader, each written
// one way everywhere: the Transfers screen, /dcc list and anything else that shows them.

/** Format a byte count into a human-readable string: "1.4 MB", "823 KB", etc. */
internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "%.1f GB".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576L     -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1_024L         -> "%.1f KB".format(bytes / 1_024.0)
    else                    -> "$bytes B"
}

/** Format bytes-per-second into KB/s or MB/s. */
internal fun formatSpeed(bytesPerSec: Double): String = when {
    bytesPerSec >= 1_048_576.0 -> "%.1f MB/s".format(bytesPerSec / 1_048_576.0)
    bytesPerSec >= 1_024.0     -> "%.0f KB/s".format(bytesPerSec / 1_024.0)
    else                        -> "${bytesPerSec.toLong()} B/s"
}

/** Format remaining seconds as "1h 23m", "4m 30s", "<1s". */
internal fun formatEta(seconds: Long): String = when {
    seconds <= 0   -> "<1s"
    seconds < 60   -> "${seconds}s"
    seconds < 3600 -> "${seconds / 60}m ${seconds % 60}s"
    else           -> "${seconds / 3600}h ${(seconds % 3600) / 60}m"
}

/*
 * The sizes, speeds and times above in words, for a screen reader, which reads "KB/s" or
 * "4m 30s" out as letters. Android names the units in the device's language.
 */
internal fun spokenUnits(): MeasureFormat =
    MeasureFormat.getInstance(Locale.getDefault(), MeasureFormat.FormatWidth.WIDE)

internal fun oneDecimal(v: Double): Double = Math.round(v * 10) / 10.0

/** "1.4 megabytes", as [formatBytes] shows "1.4 MB". */
internal fun spokenBytes(bytes: Long): String = spokenUnits().format(when {
    bytes >= 1_073_741_824L -> Measure(oneDecimal(bytes / 1_073_741_824.0), MeasureUnit.GIGABYTE)
    bytes >= 1_048_576L     -> Measure(oneDecimal(bytes / 1_048_576.0), MeasureUnit.MEGABYTE)
    bytes >= 1_024L         -> Measure(oneDecimal(bytes / 1_024.0), MeasureUnit.KILOBYTE)
    else                    -> Measure(bytes, MeasureUnit.BYTE)
})

/** "823 kilobytes per second", as [formatSpeed] shows "823 KB/s". */
internal fun spokenSpeed(bytesPerSec: Double): String {
    val amount = when {
        bytesPerSec >= 1_048_576.0 -> Measure(oneDecimal(bytesPerSec / 1_048_576.0), MeasureUnit.MEGABYTE)
        bytesPerSec >= 1_024.0     -> Measure(Math.round(bytesPerSec / 1_024.0), MeasureUnit.KILOBYTE)
        else                       -> Measure(bytesPerSec.toLong(), MeasureUnit.BYTE)
    }
    return spokenUnits().formatMeasurePerUnit(amount, MeasureUnit.SECOND, StringBuilder(), FieldPosition(0)).toString()
}

/** "4 minutes, 30 seconds", as [formatEta] shows "4m 30s"; under a second is said as 1 second. */
internal fun spokenDuration(seconds: Long): String {
    val (big, small) = when {
        seconds < 60   -> null to Measure(seconds.coerceAtLeast(1), MeasureUnit.SECOND)
        seconds < 3600 -> Measure(seconds / 60, MeasureUnit.MINUTE) to (seconds % 60).takeIf { it > 0 }?.let { Measure(it, MeasureUnit.SECOND) }
        else           -> Measure(seconds / 3600, MeasureUnit.HOUR) to ((seconds % 3600) / 60).takeIf { it > 0 }?.let { Measure(it, MeasureUnit.MINUTE) }
    }
    return spokenUnits().formatMeasures(*listOfNotNull(big, small).toTypedArray())
}

/** "3 days, 1 hour", "2 hours, 5 minutes" or "25 minutes": how long someone's been away, where the seconds don't matter. */
internal fun spokenWhile(seconds: Long): String {
    val minutes = seconds / 60
    val parts = when {
        minutes < 1       -> return spokenDuration(seconds)
        minutes < 60      -> listOf(Measure(minutes, MeasureUnit.MINUTE))
        minutes < 24 * 60 -> listOf(Measure(minutes / 60, MeasureUnit.HOUR), Measure(minutes % 60, MeasureUnit.MINUTE))
        else              -> listOf(Measure(minutes / (24 * 60), MeasureUnit.DAY), Measure(minutes / 60 % 24, MeasureUnit.HOUR))
    }
    return spokenUnits().formatMeasures(*parts.filter { it.number.toLong() > 0 }.toTypedArray())
}

/**
 * When something set for a while ends, such as Do not disturb or a mute: the time if it's today,
 * else the date and time, in the phone's own way and its 12- or 24-hour clock.
 */
internal fun untilText(context: android.content.Context, untilMs: Long): String =
    android.text.format.DateUtils.formatDateTime(context, untilMs,
        if (android.text.format.DateUtils.isToday(untilMs)) android.text.format.DateUtils.FORMAT_SHOW_TIME
        else android.text.format.DateUtils.FORMAT_SHOW_TIME or android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_ABBREV_MONTH)
