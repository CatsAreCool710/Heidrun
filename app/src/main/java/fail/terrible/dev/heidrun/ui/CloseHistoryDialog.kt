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

package fail.terrible.dev.heidrun.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heidrun.ClosedHistory
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.CheckRow
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.KitDialog

/**
 * A launcher that saves one conversation's kept history as a text file, named after it, through
 * [onPicked] once a file is chosen.
 */
@Composable
internal fun rememberConversationExport(onPicked: (Uri) -> Unit): ActivityResultLauncher<String> =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) onPicked(uri)
    }

/** The file name a conversation's exported history is offered under, such as "Libera #rust.txt". */
internal fun conversationFileName(network: String, buffer: String): String =
    "$network $buffer".replace(Regex("[\\\\/:*?\"<>|]"), "_") + ".txt"

/**
 * Closing [name], whose history is kept: keep it, delete it, or export it first. "Don't ask
 * again" makes the choice the setting, When you close a conversation.
 */
@Composable
internal fun CloseHistoryDialog(
    name: String,
    fileName: String,
    onKeep: (remember: Boolean) -> Unit,
    onDelete: (remember: Boolean) -> Unit,
    onExport: (Uri) -> Unit,
    onCancel: () -> Unit,
) {
    val ctx = LocalContext.current
    var dontAsk by remember { mutableStateOf(false) }
    val export = rememberConversationExport(onExport)
    KitDialog(
        title = stringResource(R.string.close_history_title, name),
        onDismiss = onCancel,
        confirm = DialogAction(stringResource(R.string.close_history_keep)) { onKeep(dontAsk) },
        secondary = DialogAction(stringResource(R.string.close_history_delete), destructive = true) { onDelete(dontAsk) },
        actions = listOf(DialogAction(stringResource(R.string.close_history_export)) { export.launchPicker(ctx, fileName) }),
    ) {
        Text(stringResource(R.string.close_history_body))
        CheckRow(stringResource(R.string.close_history_dont_ask), dontAsk, { dontAsk = it })
    }
}

/** The setting a remembered choice makes. */
internal fun closedHistoryFor(delete: Boolean): ClosedHistory = if (delete) ClosedHistory.DELETE else ClosedHistory.KEEP
