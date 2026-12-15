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

package fail.terrible.dev.heidrun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.ConfirmDialog
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback

/** The IRC operator tools for [netName]. Commands go out through [onSend]; [onDismiss] closes the sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IrcOpToolsSheet(netName: String, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    // Insets are handled by the content, not the sheet: see the note on the channel
    // tools sheet in ChatScreen.
    // Named as a pane, so the screen reader says which sheet opened.
    val sheetTitle = stringResource(R.string.chat_ircop_tools)
    ModalBottomSheet(
        modifier = Modifier.semantics { paneTitle = sheetTitle },
        onDismissRequest = onDismiss,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        val scrollState = rememberScrollState()
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(16.dp)
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AdminPanelSettings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary)
                Heading(stringResource(R.string.chat_ircop_tools), style = MaterialTheme.typography.titleLarge, fontWeight = null)
            }
            Text(netName, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()

            var opTarget by remember { mutableStateOf("") }
            var opReason by remember { mutableStateOf("") }
            var opDuration by remember { mutableStateOf("") }
            var opServer by remember { mutableStateOf("") }
            var opMessage by remember { mutableStateOf("") }
            // Each send says what went, and closes the sheet: the server's answer is in the chat,
            // and a second tap can't send it twice. What's hard to undo is asked first.
            val feedback = LocalFeedback.current
            val res = androidx.compose.ui.platform.LocalContext.current.resources
            fun send(command: String) {
                onSend(command)
                feedback(res.getString(R.string.ircop_sent, command))
                onDismiss()
            }
            var asking by remember { mutableStateOf<Pair<String, String>?>(null) }
            asking?.let { (label, command) ->
                ConfirmDialog(
                    title = label,
                    body = stringResource(R.string.ircop_sends, command),
                    confirmLabel = label,
                    onConfirm = { asking = null; send(command) },
                    onDismiss = { asking = null },
                )
            }

            // Target / Reason fields
            Heading(stringResource(R.string.chat_target_label), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = FontWeight.Bold)
            KitField(
                value = opTarget,
                onValueChange = { opTarget = it },
                label = stringResource(R.string.chat_nick_mask_label),
                kind = FieldKind.PLAIN,
            )
            KitField(
                value = opReason,
                onValueChange = { opReason = it },
                label = stringResource(R.string.chat_reason),
            )
            // Duration for the timed *-line / shun commands. Format is server-specific
            // (e.g. "1d", "2h", "30" minutes); "0" usually means permanent.
            KitField(
                value = opDuration,
                onValueChange = { opDuration = it },
                label = stringResource(R.string.chat_duration_label),
                hint = stringResource(R.string.chat_duration_hint),
            )

            // Kill / K-line / Z-line
            Heading(stringResource(R.string.chat_punishments), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = FontWeight.Bold)
            val noReasonStr = stringResource(R.string.chat_no_reason)
            // The timed line/shun commands take <mask> <duration> [reason]; require both a
            // target and a duration so we never send a bare "<mask> <reason>" that the
            // server would misparse.
            val canLine = opTarget.isNotBlank() && opDuration.isNotBlank()
            // FlowRow so the buttons wrap onto extra lines on narrow screens instead of
            // overflowing off the right edge. Both rows of punishments are merged into one
            // wrapping group.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val killLabel = stringResource(R.string.ircop_kill)
                KitButton(label = killLabel, onClick = {
                        val t = opTarget.trim()
                        if (t.isNotBlank()) {
                            val r = opReason.trim().ifBlank { noReasonStr }
                            asking = killLabel to "/kill $t $r"
                        }
                    }, enabled = opTarget.isNotBlank(), style = ButtonStyle.FILLED)
                val klineLabel = stringResource(R.string.ircop_kline)
                KitButton(label = klineLabel, onClick = {
                        val t = opTarget.trim(); val d = opDuration.trim()
                        if (t.isNotBlank() && d.isNotBlank()) {
                            val r = opReason.trim().ifBlank { noReasonStr }
                            asking = klineLabel to "/kline $t $d $r"
                        }
                    }, enabled = canLine)
                val zlineLabel = stringResource(R.string.ircop_zline)
                KitButton(label = zlineLabel, onClick = {
                        val t = opTarget.trim(); val d = opDuration.trim()
                        if (t.isNotBlank() && d.isNotBlank()) {
                            val r = opReason.trim().ifBlank { noReasonStr }
                            asking = zlineLabel to "/zline $t $d $r"
                        }
                    }, enabled = canLine)
                val glineLabel = stringResource(R.string.ircop_gline)
                KitButton(label = glineLabel, onClick = {
                        val t = opTarget.trim(); val d = opDuration.trim()
                        if (t.isNotBlank() && d.isNotBlank()) {
                            val r = opReason.trim().ifBlank { noReasonStr }
                            asking = glineLabel to "/gline $t $d $r"
                        }
                    }, enabled = canLine)
                val shunLabel = stringResource(R.string.ircop_shun)
                KitButton(label = shunLabel, onClick = {
                        val t = opTarget.trim(); val d = opDuration.trim()
                        if (t.isNotBlank() && d.isNotBlank()) {
                            val r = opReason.trim().ifBlank { noReasonStr }
                            asking = shunLabel to "/shun $t $d $r"
                        }
                    }, enabled = canLine)
                val dlineLabel = stringResource(R.string.ircop_dline)
                KitButton(label = dlineLabel, onClick = {
                        val t = opTarget.trim(); val d = opDuration.trim()
                        if (t.isNotBlank() && d.isNotBlank()) {
                            val r = opReason.trim().ifBlank { noReasonStr }
                            asking = dlineLabel to "/dline $t $d $r"
                        }
                    }, enabled = canLine)
            }

            HorizontalDivider()

            // Force join/part
            Heading(stringResource(R.string.chat_force_joinpart), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = FontWeight.Bold)
            KitField(
                value = opServer,
                onValueChange = { opServer = it },
                label = stringResource(R.string.chat_channel_label),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KitButton(label = stringResource(R.string.ircop_sajoin), onClick = {
                        val t = opTarget.trim(); val ch = opServer.trim()
                        if (t.isNotBlank() && ch.isNotBlank()) send("/sajoin $t $ch")
                    }, enabled = opTarget.isNotBlank() && opServer.isNotBlank(), style = ButtonStyle.FILLED)
                KitButton(label = stringResource(R.string.ircop_sapart), onClick = {
                        val t = opTarget.trim(); val ch = opServer.trim()
                        if (t.isNotBlank() && ch.isNotBlank()) send("/sapart $t $ch")
                    }, enabled = opTarget.isNotBlank() && opServer.isNotBlank())
            }

            HorizontalDivider()

            // Broadcast messages
            Heading(stringResource(R.string.chat_broadcast), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = FontWeight.Bold)
            KitField(
                value = opMessage,
                onValueChange = { opMessage = it },
                label = stringResource(R.string.chat_message_label),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KitButton(label = stringResource(R.string.ircop_wallops), onClick = { if (opMessage.isNotBlank()) send("/wallops ${opMessage.trim()}") }, enabled = opMessage.isNotBlank(), style = ButtonStyle.FILLED)
                KitButton(label = stringResource(R.string.ircop_globops), onClick = { if (opMessage.isNotBlank()) send("/globops ${opMessage.trim()}") }, enabled = opMessage.isNotBlank())
                KitButton(label = stringResource(R.string.ircop_locops), onClick = { if (opMessage.isNotBlank()) send("/locops ${opMessage.trim()}") }, enabled = opMessage.isNotBlank())
            }

            HorizontalDivider()

            // Server queries
            Heading(stringResource(R.string.chat_server_queries), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = FontWeight.Bold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KitButton(label = stringResource(R.string.ircop_motd), onClick = { onSend("/motd"); onDismiss() })
                KitButton(label = stringResource(R.string.ircop_admin), onClick = { onSend("/admin"); onDismiss() })
                KitButton(label = stringResource(R.string.ircop_uptime), onClick = { onSend("/stats u"); onDismiss() })
                KitButton(
                    label = stringResource(R.string.ircop_links),
                    onClick = { onSend("/stats l"); onDismiss() },
                )
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}
