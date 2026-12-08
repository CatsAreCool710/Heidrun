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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitNumberField

/**
 * Kept history, opened from History and logs: whether conversations are kept on the phone, for
 * how long and how much, whether events go sooner, what scrolling back loads, and its size with
 * a way to delete it.
 */
internal fun LazyListScope.keptHistorySettings(
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    historyBytesState: androidx.compose.runtime.MutableState<Long?>,
    confirmDeleteHistoryState: androidx.compose.runtime.MutableState<Boolean>,
    onExportAll: () -> Unit,
    closed: List<fail.terrible.dev.heidrun.ClosedConversation>?,
    onOpenClosed: (fail.terrible.dev.heidrun.ClosedConversation) -> Unit,
    onExportClosed: (fail.terrible.dev.heidrun.ClosedConversation) -> Unit,
    onDeleteClosed: (fail.terrible.dev.heidrun.ClosedConversation) -> Unit,
) {
    val historyBytes by historyBytesState
    var confirmDeleteHistory by confirmDeleteHistoryState
    if (onePage) item(key = "hdr_KEPT_HISTORY") { OnePageHeader(SettingsCategory.KEPT_HISTORY) }
    // Its settings show below it once it's on.
    item(key = "keep_history") {
        SettingToggle(stringResource(R.string.setting_keep_history), s.keepHistory, description = stringResource(R.string.setting_keep_history_desc),
            modifier = Modifier.settingTarget("keep_history"), reveals = true) {
            onUpdate { copy(keepHistory = !keepHistory) }
        }
    }
    if (s.keepHistory) {
        item(key = "history_days") {
            KitNumberField(
                value = s.historyDays,
                range = 0..3650,
                onCommit = { n -> onUpdate { copy(historyDays = n) } },
                label = stringResource(R.string.setting_history_days),
                hint = stringResource(R.string.setting_retention_days_hint),
            )
        }
        item(key = "history_events_sooner") {
            SettingToggle(stringResource(R.string.setting_history_events_sooner), s.historyEventsSooner,
                description = stringResource(R.string.setting_history_events_sooner_desc)) {
                onUpdate { copy(historyEventsSooner = !historyEventsSooner) }
            }
        }
        item(key = "history_event_days") {
            KitNumberField(
                value = s.historyEventDays,
                range = 1..3650,
                onCommit = { n -> onUpdate { copy(historyEventDays = n) } },
                label = stringResource(R.string.setting_history_event_days),
                enabled = s.historyEventsSooner,
                disabledReason = turnOnFirst(s.historyEventsSooner, R.string.setting_history_events_sooner),
            )
        }
        item(key = "history_max_mb") {
            KitNumberField(
                value = s.historyMaxMb,
                range = 0..100_000,
                onCommit = { n -> onUpdate { copy(historyMaxMb = n) } },
                label = stringResource(R.string.setting_history_max_mb),
                hint = stringResource(R.string.setting_history_max_mb_hint),
            )
        }
        item(key = "history_messages_only") {
            SettingToggle(stringResource(R.string.setting_history_messages_only), s.historyMessagesOnly,
                description = stringResource(R.string.setting_history_messages_only_desc)) {
                onUpdate { copy(historyMessagesOnly = !historyMessagesOnly) }
            }
        }
    }
    // A conversation closed: its history kept, deleted, or asked about. Kept to start with.
    item(key = "closed_history") {
        ChoicePicker(
            label = stringResource(R.string.setting_closed_history),
            choices = listOf(
                fail.terrible.dev.heidrun.ClosedHistory.KEEP to stringResource(R.string.closed_history_keep),
                fail.terrible.dev.heidrun.ClosedHistory.DELETE to stringResource(R.string.closed_history_delete),
                fail.terrible.dev.heidrun.ClosedHistory.ASK to stringResource(R.string.closed_history_ask),
            ),
            current = s.closedHistory,
        ) { v -> onUpdate { copy(closedHistory = v) } }
    }
    // Conversations closed with their history kept, as Quassel keeps parted buffers: open one
    // again, save it as text, or delete it. A deleted network's can be saved or deleted, not opened.
    if (!closed.isNullOrEmpty()) {
        item(key = "closed_hdr") { SettingsSubheading(stringResource(R.string.closed_conversations), Modifier.settingTarget("closed_hdr")) }
        for (c in closed) item(key = "closed_${c.netId}_${c.buffer}") {
            val name = stringResource(R.string.closed_conversation_on, c.buffer, c.network ?: stringResource(R.string.closed_network_gone))
            val open = stringResource(R.string.closed_open)
            val export = stringResource(R.string.setting_history_export)
            val delete = stringResource(R.string.setting_history_delete)
            // One stop for a screen reader: opened with a tap, saved or deleted as actions. A
            // deleted network's can't be opened, which its name says.
            val canOpen = c.network != null
            Column(Modifier.fillMaxWidth().clearAndSetSemantics {
                contentDescription = name
                if (canOpen) onClick(open) { onOpenClosed(c); true }
                customActions = listOf(
                    CustomAccessibilityAction(export) { onExportClosed(c); true },
                    CustomAccessibilityAction(delete) { onDeleteClosed(c); true },
                )
            }) {
                Text(name)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    if (canOpen) KitButton(label = open, onClick = { onOpenClosed(c) })
                    KitButton(label = export, onClick = { onExportClosed(c) })
                    KitButton(label = delete, onClick = { onDeleteClosed(c) }, destructive = true)
                }
            }
        }
    }
    // What it all takes and a way to save or delete it, with history on or off: turning it off keeps what's kept.
    item(key = "history_all_hdr") { SettingsSubheading(stringResource(R.string.history_all_heading), Modifier.settingTarget("history_all_hdr")) }
    item(key = "history_size") {
        val bytes = historyBytes
        if (bytes != null) Column(Modifier.fillMaxWidth()) {
            Text(
                if (bytes == 0L) stringResource(R.string.setting_history_none)
                else stringResource(R.string.setting_history_size, android.text.format.Formatter.formatShortFileSize(ctx, bytes)),
                style = MaterialTheme.typography.bodySmall,
            )
            // As text, a file for each conversation, to read elsewhere or keep.
            if (bytes > 0L) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                KitButton(label = stringResource(R.string.setting_history_export_all), onClick = onExportAll)
                KitButton(label = stringResource(R.string.setting_history_delete_all), onClick = { confirmDeleteHistory = true }, destructive = true)
            }
        }
    }
}
