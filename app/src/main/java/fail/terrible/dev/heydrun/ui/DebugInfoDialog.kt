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

package fail.terrible.dev.heydrun.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.ui.kit.DialogAction
import fail.terrible.dev.heydrun.ui.kit.KitDialog
import fail.terrible.dev.heydrun.DebugParts
import fail.terrible.dev.heydrun.LastCrash
import fail.terrible.dev.heydrun.ui.kit.ButtonStyle
import fail.terrible.dev.heydrun.ui.kit.CheckRow
import fail.terrible.dev.heydrun.ui.kit.KitButton
import fail.terrible.dev.heydrun.ui.kit.copyText

private const val DEBUG_RAW_LINES = 100

/**
 * The debug report, previewed before it is copied. The basics are always in it; each part that
 * can reveal more, about your conversations, your phone or your settings, has its own box, off
 * until ticked. Names are hidden unless that box is cleared.
 */
@Composable
fun DebugInfoDialog(build: (DebugParts) -> String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val copiedText = stringResource(R.string.debug_info_copied)
    var raw by remember { mutableStateOf(false) }
    var speech by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf(false) }
    var crash by remember { mutableStateOf(false) }
    var hideNames by remember { mutableStateOf(true) }
    var crashKept by remember { mutableStateOf(LastCrash.read(ctx) != null) }
    val feedback = fail.terrible.dev.heydrun.ui.kit.LocalFeedback.current
    val savedText = stringResource(R.string.debug_info_saved)
    val saveFailed = stringResource(R.string.debug_info_save_failed)
    val shareTitle = stringResource(R.string.share)
    val parts = DebugParts(if (raw) DEBUG_RAW_LINES else 0, speech, settings, phone, crash && crashKept, hideNames)
    val report = remember(parts) { runCatching { build(parts) }.getOrElse { it.toString() } }

    // Saved where you choose, as a text file: easier than copying a long report with a screen reader.
    val saver = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(report.toByteArray()) }
        }.isSuccess
        feedback(if (ok) savedText else saveFailed)
    }

    KitDialog(
        title = stringResource(R.string.debug_info_title),
        onDismiss = onDismiss,
        dismissLabel = stringResource(R.string.close),
        confirm = DialogAction(stringResource(R.string.debug_info_copy)) {
            copyText(ctx, report, "Heydrun debug info", confirmation = copiedText)
            onDismiss()
        },
    ) {
        CheckRow(stringResource(R.string.debug_info_hide_names), hideNames, { hideNames = it },
            description = stringResource(R.string.debug_info_hide_names_desc))
        CheckRow(stringResource(R.string.debug_info_raw), raw, { raw = it },
            description = stringResource(R.string.debug_info_raw_desc, DEBUG_RAW_LINES))
        CheckRow(stringResource(R.string.debug_info_speech), speech, { speech = it },
            description = stringResource(R.string.debug_info_speech_desc))
        CheckRow(stringResource(R.string.debug_info_settings), settings, { settings = it },
            description = stringResource(R.string.debug_info_settings_desc))
        CheckRow(stringResource(R.string.debug_info_phone), phone, { phone = it },
            description = stringResource(R.string.debug_info_phone_desc))
        CheckRow(stringResource(R.string.debug_info_crash), crash && crashKept, { crash = it },
            description = stringResource(R.string.debug_info_crash_desc),
            enabled = crashKept, disabledReason = stringResource(R.string.debug_info_no_crash))
        if (crashKept) {
            KitButton(label = stringResource(R.string.debug_info_forget_crash), style = ButtonStyle.TEXT,
                onClick = { LastCrash.forget(ctx); crashKept = false })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KitButton(label = stringResource(R.string.debug_info_save), onClick = { saver.launch(debugFileName()) })
            KitButton(label = shareTitle, onClick = {
                if (!shareDebugReport(ctx, report, shareTitle)) feedback(saveFailed)
            })
        }
        // The report scrolls in its own box, inside the dialog's.
        Surface(
            tonalElevation = 2.dp,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
        ) {
            // A line at a time: one block of text was read by a screen reader as a single item,
            // with no way through it but reading it all. Still selectable across lines.
            SelectionContainer {
                androidx.compose.foundation.layout.Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(8.dp),
                ) {
                    for (line in report.lines()) {
                        Text(
                            line,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                        )
                    }
                }
            }
        }
        Text(
            stringResource(R.string.debug_info_check),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "heydrun-debug-20261129-2140.txt", by the time it's made. */
private fun debugFileName(): String =
    "heydrun-debug-" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".txt"

/**
 * Hands [report] to another app, such as email or a messenger, as a text file: written to a
 * folder of its own in Heydrun's cache, which the share grants that one file of, and replacing
 * any report shared before. False when it couldn't be written.
 */
private fun shareDebugReport(ctx: Context, report: String, title: String): Boolean {
    val dir = java.io.File(ctx.cacheDir, "debug")
    val file = runCatching {
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        java.io.File(dir, debugFileName()).also { it.writeText(report) }
    }.getOrNull() ?: return false
    val uri = runCatching { androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file) }.getOrNull() ?: return false
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        putExtra(android.content.Intent.EXTRA_SUBJECT, "Heydrun debug info")
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return runCatching {
        ctx.startActivity(android.content.Intent.createChooser(send, title).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
