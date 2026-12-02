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

package fail.terrible.dev.heydrun.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heydrun.ClosedConversation
import fail.terrible.dev.heydrun.ExportKind
import fail.terrible.dev.heydrun.ExportRange
import fail.terrible.dev.heydrun.ExportSplit
import fail.terrible.dev.heydrun.ExportTime
import fail.terrible.dev.heydrun.HistoryExport
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.ui.kit.CheckRow
import fail.terrible.dev.heydrun.ui.kit.ChoicePicker
import fail.terrible.dev.heydrun.ui.kit.DialogAction
import fail.terrible.dev.heydrun.ui.kit.FieldKind
import fail.terrible.dev.heydrun.ui.kit.Heading
import fail.terrible.dev.heydrun.ui.kit.KitDialog
import fail.terrible.dev.heydrun.ui.kit.KitField
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Exporting kept history: [only] that conversation, or those chosen among [choices], whole
 * networks or any of each; the time it covers, the files it's cut into, whether events go with
 * the messages, how times are written, and a zip, with a password if wanted. The file is chosen
 * once the options are, and [onExport] writes it.
 */
@Composable
internal fun HistoryExportDialog(
    title: String,
    only: ClosedConversation?,
    choices: List<ClosedConversation>,
    onExport: (Uri, HistoryExport) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    fun keyOf(c: ClosedConversation) = c.netId to c.buffer
    val all = if (only != null) listOf(only) else choices
    var chosen by remember { mutableStateOf(all.map(::keyOf).toSet()) }
    var range by remember { mutableStateOf(ExportRange.ALL) }
    var fromText by remember { mutableStateOf("") }
    var toText by remember { mutableStateOf("") }
    var split by remember { mutableStateOf(ExportSplit.CONVERSATION) }
    var kinds by remember { mutableStateOf(ExportKind.entries.toSet()) }
    var keepFormatting by remember { mutableStateOf(false) }
    var hideHosts by remember { mutableStateOf(false) }
    var hideNames by remember { mutableStateOf(false) }
    var header by remember { mutableStateOf(false) }
    // On, as Heydrun's own logs have it.
    var dayChanged by remember { mutableStateOf(true) }
    var utc by remember { mutableStateOf(false) }
    var time by remember { mutableStateOf(ExportTime.LOG) }
    var pattern by remember { mutableStateOf("") }
    var zip by remember { mutableStateOf(false) }
    var protect by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }

    // A time without its date says nothing without the day, so only with a file for each day.
    val shownTime = if (time.needsDay && split != ExportSplit.DAY) ExportTime.LOG else time
    fun parse(t: String): LocalDate? = t.trim().takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val fromBad = range == ExportRange.CUSTOM && fromText.isNotBlank() && parse(fromText) == null
    val toBad = range == ExportRange.CUSTOM && toText.isNotBlank() && parse(toText) == null
    val from = parse(fromText)
    val to = parse(toText)
    val outOfOrder = range == ExportRange.CUSTOM && from != null && to != null && from.isAfter(to)
    val request = HistoryExport(
        conversations = all.map(::keyOf).filter { it in chosen },
        range = range,
        from = if (range == ExportRange.CUSTOM) from else null,
        to = if (range == ExportRange.CUSTOM) to else null,
        split = split,
        kinds = kinds,
        time = shownTime,
        customTime = if (shownTime == ExportTime.CUSTOM) pattern.trim() else null,
        keepFormatting = keepFormatting,
        hideHosts = hideHosts || hideNames,
        hideNames = hideNames,
        header = header,
        // A file for each day never changes day.
        dayChanged = dayChanged && split != ExportSplit.DAY,
        utc = utc,
        zip = zip,
        password = if (protect) password else null,
    )
    val zipForced = request.copy(zip = false, password = null).zipped || protect
    // What the custom pattern writes now, or null when java.time can't use it.
    val patternSample = if (shownTime != ExportTime.CUSTOM) null
        else runCatching { fail.terrible.dev.heydrun.exportTimeWriter(request, if (utc) java.time.ZoneOffset.UTC else java.time.ZoneId.systemDefault())(System.currentTimeMillis()) }.getOrNull()
    val patternBad = shownTime == ExportTime.CUSTOM && patternSample == null

    val dateBad = stringResource(R.string.export_date_bad)
    val problem = when {
        request.conversations.isEmpty() -> stringResource(R.string.export_choose_one)
        kinds.isEmpty() -> stringResource(R.string.export_kind_none)
        fromBad || toBad -> dateBad
        outOfOrder -> stringResource(R.string.export_date_order)
        patternBad -> stringResource(R.string.export_time_pattern_bad)
        protect && password.isEmpty() -> stringResource(R.string.export_password_empty)
        protect && password != again -> stringResource(R.string.export_password_mismatch)
        else -> null
    }

    var pending by remember { mutableStateOf<HistoryExport?>(null) }
    fun picked(uri: Uri?) {
        val p = pending
        pending = null
        if (uri != null && p != null) { onExport(uri, p); onDismiss() }
    }
    val textPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { picked(it) }
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { picked(it) }

    KitDialog(
        title = title,
        onDismiss = onDismiss,
        confirm = DialogAction(stringResource(R.string.export_do), blockedBy = problem) {
            pending = request
            val one = all.singleOrNull { keyOf(it) in chosen }
            if (request.zipped) {
                val stamp = ZonedDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm", Locale.US))
                val name = if (one != null) conversationFileName(one.network ?: one.netId, one.buffer).removeSuffix(".txt") + ".zip"
                    else "heydrun_history_$stamp.zip"
                zipPicker.launchPicker(ctx, name)
            } else {
                val c = one ?: all.first()
                textPicker.launchPicker(ctx, conversationFileName(c.network ?: c.netId, c.buffer))
            }
        },
    ) {
        // Which conversations: whole networks, or any of each.
        if (only == null) {
            Heading(stringResource(R.string.export_conversations), style = MaterialTheme.typography.titleSmall, fontWeight = null)
            val allKeys = all.map(::keyOf).toSet()
            CheckRow(stringResource(R.string.export_all_conversations), chosen.containsAll(allKeys), { on -> chosen = if (on) allKeys else emptySet() })
            for ((network, convs) in all.groupBy { it.network ?: it.netId }) {
                val keys = convs.map(::keyOf).toSet()
                CheckRow(stringResource(R.string.export_all_of_network, network), chosen.containsAll(keys),
                    { on -> chosen = if (on) chosen + keys else chosen - keys })
                for (c in convs) {
                    CheckRow(c.buffer, keyOf(c) in chosen, { on -> chosen = if (on) chosen + keyOf(c) else chosen - keyOf(c) },
                        description = network)
                }
            }
            if (tried && request.conversations.isEmpty()) Text(stringResource(R.string.export_choose_one), color = MaterialTheme.colorScheme.error)
        }

        ChoicePicker(
            label = stringResource(R.string.export_range),
            choices = listOf(
                ExportRange.ALL to stringResource(R.string.export_range_all),
                ExportRange.TODAY to stringResource(R.string.export_range_today),
                ExportRange.LAST_7_DAYS to stringResource(R.string.export_range_7),
                ExportRange.LAST_30_DAYS to stringResource(R.string.export_range_30),
                ExportRange.THIS_YEAR to stringResource(R.string.export_range_year),
                ExportRange.CUSTOM to stringResource(R.string.export_range_custom),
            ),
            current = range,
        ) { range = it }
        if (range == ExportRange.CUSTOM) {
            val hint = stringResource(R.string.export_date_hint)
            KitField(fromText, { fromText = it }, stringResource(R.string.export_from), hint = hint,
                error = if (fromBad) dateBad else if (outOfOrder) stringResource(R.string.export_date_order) else null)
            KitField(toText, { toText = it }, stringResource(R.string.export_to), hint = hint,
                error = if (toBad) dateBad else null)
        }

        ChoicePicker(
            label = stringResource(R.string.export_split),
            choices = listOf(
                // With one conversation, its file is the whole export.
                ExportSplit.CONVERSATION to stringResource(
                    if (request.conversations.size == 1) R.string.export_split_one else R.string.export_split_conversation
                ),
                ExportSplit.DAY to stringResource(R.string.export_split_day),
                ExportSplit.MONTH to stringResource(R.string.export_split_month),
            ),
            current = split,
        ) { split = it }

        // Which kinds of line go in.
        Heading(stringResource(R.string.export_include), style = MaterialTheme.typography.titleSmall, fontWeight = null)
        for ((kind, label) in listOf(
            ExportKind.MESSAGES to R.string.export_kind_messages,
            ExportKind.ACTIONS to R.string.export_kind_actions,
            ExportKind.JOINS_PARTS to R.string.export_kind_joins,
            ExportKind.QUITS to R.string.export_kind_quits,
            ExportKind.OTHER to R.string.export_kind_other,
        )) {
            CheckRow(stringResource(label), kind in kinds, { on -> kinds = if (on) kinds + kind else kinds - kind })
        }
        if (tried && kinds.isEmpty()) Text(stringResource(R.string.export_kind_none), color = MaterialTheme.colorScheme.error)

        // How each line is written.
        Heading(stringResource(R.string.export_writing), style = MaterialTheme.typography.titleSmall, fontWeight = null)
        CheckRow(stringResource(R.string.export_keep_formatting), keepFormatting, { keepFormatting = it },
            description = stringResource(R.string.export_keep_formatting_desc))
        CheckRow(stringResource(R.string.export_hide_hosts), hideHosts || hideNames, { hideHosts = it },
            enabled = !hideNames, disabledReason = if (hideNames) stringResource(R.string.export_hide_hosts_with_names) else null)
        CheckRow(stringResource(R.string.export_hide_names), hideNames, { hideNames = it },
            description = stringResource(R.string.export_hide_names_desc))
        CheckRow(stringResource(R.string.export_header), header, { header = it },
            description = stringResource(R.string.export_header_desc))
        if (split != ExportSplit.DAY) CheckRow(stringResource(R.string.export_day_changed), dayChanged, { dayChanged = it },
            description = stringResource(R.string.export_day_changed_desc))
        CheckRow(stringResource(R.string.export_utc), utc, { utc = it },
            description = stringResource(R.string.export_utc_desc))

        // Each choice shown as it would write now.
        val now = if (utc) ZonedDateTime.now(java.time.ZoneOffset.UTC) else ZonedDateTime.now()
        fun sample(t: ExportTime) =
            if (t == ExportTime.UNIX) (now.toEpochSecond()).toString() else now.format(DateTimeFormatter.ofPattern(t.pattern, Locale.US))
        val daily = split == ExportSplit.DAY
        ChoicePicker(
            label = stringResource(R.string.export_time),
            choices = listOfNotNull(
                ExportTime.LOG to stringResource(R.string.export_time_log, sample(ExportTime.LOG)),
                if (daily) ExportTime.TIME_ONLY to stringResource(R.string.export_time_only, sample(ExportTime.TIME_ONLY)) else null,
                ExportTime.TWELVE_HOUR to stringResource(R.string.export_time_12, sample(ExportTime.TWELVE_HOUR)),
                ExportTime.ISO to stringResource(R.string.export_time_iso, sample(ExportTime.ISO)),
                if (daily) ExportTime.IRSSI to stringResource(R.string.export_time_irssi, sample(ExportTime.IRSSI)) else null,
                if (daily) ExportTime.MIRC to stringResource(R.string.export_time_mirc, sample(ExportTime.MIRC)) else null,
                if (daily) ExportTime.ZNC to stringResource(R.string.export_time_znc, sample(ExportTime.ZNC)) else null,
                ExportTime.HEXCHAT to stringResource(R.string.export_time_hexchat, sample(ExportTime.HEXCHAT)),
                ExportTime.UNIX to stringResource(R.string.export_time_unix, sample(ExportTime.UNIX)),
                ExportTime.CUSTOM to stringResource(R.string.export_time_custom),
            ),
            current = shownTime,
        ) { time = it }
        if (shownTime == ExportTime.CUSTOM) {
            KitField(pattern, { pattern = it }, stringResource(R.string.export_time_pattern),
                hint = stringResource(R.string.export_time_pattern_hint),
                error = if ((tried || pattern.isNotBlank()) && patternBad) stringResource(R.string.export_time_pattern_bad) else null)
            if (patternSample != null) Text(stringResource(R.string.export_time_pattern_sample, patternSample),
                style = MaterialTheme.typography.bodySmall)
        }

        CheckRow(stringResource(R.string.export_zip), zip || zipForced, { zip = it },
            enabled = !zipForced, disabledReason = if (zipForced) stringResource(R.string.export_zip_needed) else null)
        CheckRow(stringResource(R.string.export_password), protect, { protect = it })
        if (protect) {
            KitField(password, { password = it }, stringResource(R.string.export_password_field), kind = FieldKind.PASSWORD,
                error = if (tried && password.isEmpty()) stringResource(R.string.export_password_empty) else null)
            KitField(again, { again = it }, stringResource(R.string.export_password_again), kind = FieldKind.PASSWORD,
                error = if (tried && password.isNotEmpty() && password != again) stringResource(R.string.export_password_mismatch) else null)
            Text(stringResource(R.string.export_password_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}
