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

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fail.terrible.dev.heidrun.ui

import fail.terrible.dev.heidrun.formatBytes
import fail.terrible.dev.heidrun.formatEta
import fail.terrible.dev.heidrun.formatSpeed
import fail.terrible.dev.heidrun.spokenBytes
import fail.terrible.dev.heidrun.spokenDuration
import fail.terrible.dev.heidrun.spokenSpeed
import fail.terrible.dev.heidrun.ui.kit.readsAs
import fail.terrible.dev.heidrun.ui.kit.announced

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.DccChatOffer
import fail.terrible.dev.heidrun.DccOffer
import fail.terrible.dev.heidrun.DccSendMode
import fail.terrible.dev.heidrun.DccTransferState
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.ChoiceMenuItem
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.SwitchRow
import fail.terrible.dev.heidrun.ui.kit.SymbolIcon
import fail.terrible.dev.heidrun.ui.kit.dropdownSemantics
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

/** Green used for the completed state, matching the connected dot elsewhere. */
private val DONE_GREEN = Color(0xFF4CAF50)
private val DONE_GREEN_ON_LIGHT = Color(0xFF2E7D32)

/** True while a transfer is neither finished nor failed. */
private fun DccTransferState.isRunning(): Boolean = when (this) {
    is DccTransferState.Incoming -> !done && error == null
    is DccTransferState.Outgoing -> !done && error == null
}

/** Stable identity for a transfer, so the list keeps its place as bytes tick up. */
private fun DccTransferState.listKey(): String = when (this) {
    is DccTransferState.Incoming -> "in:${offer.from}:${offer.filename}:$startTimeMs"
    is DccTransferState.Outgoing -> "out:$id"
}

/**
 * One page of the transfers screen. Ordered.
 */
enum class TransfersSection(val titleRes: Int, val icon: ImageVector) {
    ACTIVE(R.string.transfers_tab_active, Icons.Filled.SwapVert),
    OFFERS(R.string.transfers_tab_offers, Icons.Filled.Inbox),
    HISTORY(R.string.transfers_tab_history, Icons.Filled.History),
    SEND(R.string.transfers_tab_send, Icons.Filled.Upload),
    SETTINGS(R.string.transfers_tab_settings, Icons.Filled.Tune),
}

/** label used for size and protocol markers. */
@Composable
private fun InfoChip(
    text: String,
    container: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    spoken: String? = null,
) {
    Surface(shape = RoundedCornerShape(4.dp), color = container) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                .then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier),
        )
    }
}

/** Message shown when a section has nothing in it. */
@Composable
private fun EmptyNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

/**
 * One transfer, incoming or outgoing.
 */
@Composable
private fun TransferCard(
    filename: String,
    peerLine: String,
    incoming: Boolean,
    transferred: Long,
    total: Long,
    done: Boolean,
    error: String?,
    startTimeMs: Long,
    endTimeMs: Long?,
    resumeOffset: Long,
    onCancel: (() -> Unit)?,
    onClear: () -> Unit,
    onShare: (() -> Unit)?,
    /** Read sizes, speeds and times as words; otherwise as shown. */
    unitsInFull: Boolean,
) {
    val now = System.currentTimeMillis()
    val running = !done && error == null
    // The bright green is too faint as text on a light surface (about 2.8:1); a darker one there.
    val doneGreen = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) DONE_GREEN_ON_LIGHT else DONE_GREEN
    val clearLabel = stringResource(R.string.clear_named, filename)
    val cancelLabel = stringResource(R.string.cancel_named, filename)
    val pct = if (total > 0) (transferred.toDouble() / total * 100.0).coerceIn(0.0, 100.0) else 0.0
    val elapsedSec = ((now - startTimeMs) / 1000.0).coerceAtLeast(0.1)
    val speedBps = transferred / elapsedSec
    val etaSec = if (speedBps > 0 && total > 0) ((total - transferred) / speedBps).toLong() else -1L

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when {
                error != null -> MaterialTheme.colorScheme.errorContainer
                done -> MaterialTheme.colorScheme.surfaceVariant
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (running) 2.dp else 0.dp),
    ) {
        val directionSaid = stringResource(
            if (incoming) R.string.transfers_direction_in else R.string.transfers_direction_out
        )
        val sizeShown = if (total > 0) formatBytes(total) else stringResource(R.string.transfers_unknown_size)
        val progressShown = if (total > 0) {
            "${formatBytes(transferred)} / ${formatBytes(total)}  (${"%.1f".format(pct)}%)"
        } else if (incoming) {
            formatBytes(transferred)
        } else {
            stringResource(R.string.transfers_sent, formatBytes(transferred))
        }
        // "1.2 MB of 3.4 MB, 35%", never "slash"; the units are words only with the setting on.
        val sizeSpoken: (Long) -> String = { if (unitsInFull) spokenBytes(it) else formatBytes(it) }
        val progressSaid = when {
            total > 0 -> stringResource(R.string.transfers_progress_spoken,
                sizeSpoken(transferred), sizeSpoken(total), "${"%.1f".format(pct)}%")
            !unitsInFull -> progressShown
            incoming -> spokenBytes(transferred)
            else -> stringResource(R.string.transfers_sent, spokenBytes(transferred))
        }
        val speedShown = buildString {
            append(formatSpeed(speedBps))
            if (etaSec >= 0) append(stringResource(R.string.transfers_eta, formatEta(etaSec)))
        }
        val speedSaid = if (!unitsInFull) speedShown else spokenSpeed(speedBps) +
            if (etaSec >= 0) ", " + stringResource(R.string.transfers_left_spoken, spokenDuration(etaSec)) else ""
        val resumingShown = stringResource(R.string.transfers_resuming_from, formatBytes(resumeOffset))
        val resumingSaid = if (unitsInFull) stringResource(R.string.transfers_resuming_from, spokenBytes(resumeOffset)) else resumingShown
        // One item for a screen reader, as a list item reads: what, who, size and progress
        // together, as its own words, so it reads by character and word too. Its buttons stay
        // stops of their own.
        val said = listOfNotNull(
            directionSaid,
            filename,
            peerLine,
            if (unitsInFull && total > 0) spokenBytes(total) else sizeShown,
            progressSaid.takeIf { running },
            speedSaid.takeIf { running && speedBps > 0 },
            resumingSaid.takeIf { running && resumeOffset > 0L },
        ).joinToString(", ")
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.readsAs(said), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = when {
                            error != null -> Icons.Default.Error
                            done -> Icons.Default.CheckCircle
                            incoming -> Icons.Default.Download
                            else -> Icons.Default.Upload
                        },
                        contentDescription = directionSaid,
                        tint = when {
                            error != null -> MaterialTheme.colorScheme.error
                            done -> DONE_GREEN
                            else -> MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(20.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            filename,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            peerLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    InfoChip(sizeShown)
                }

                if (running) {
                    // The text under the bar says how far it's got, and the card's words say it.
                    if (total > 0) {
                        LinearProgressIndicator(
                            progress = { (pct / 100.0).toFloat() },
                            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                            strokeCap = StrokeCap.Round,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clearAndSetSemantics {})
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            progressShown,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (speedBps > 0) {
                            Text(
                                speedShown,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (resumeOffset > 0L) {
                        Text(
                            resumingShown,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (running && onCancel != null) {
                KitButton(
                    label = stringResource(R.string.cancel),
                    onClick = onCancel,
                    modifier = Modifier.align(Alignment.End),
                    description = cancelLabel,
                    style = ButtonStyle.TEXT,
                    destructive = true,
                    icon = Icons.Default.Close,
                )
            }

            if (done && error == null) {
                // endTimeMs freezes the elapsed time and average speed at completion,
                // rather than letting wall clock keep growing afterwards.
                val endMs = endTimeMs ?: now
                val elapsedDoneSec = ((endMs - startTimeMs) / 1000.0).coerceAtLeast(1.0)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val completeText = stringResource(
                        R.string.transfers_complete,
                        formatBytes(transferred),
                        formatEta(elapsedDoneSec.toLong()),
                        formatSpeed(transferred / elapsedDoneSec),
                    )
                    val completeSpoken = if (!unitsInFull) completeText else stringResource(
                        R.string.transfers_complete_spoken,
                        spokenBytes(transferred),
                        spokenDuration(elapsedDoneSec.toLong()),
                        spokenSpeed(transferred / elapsedDoneSec),
                    )
                    Text(
                        completeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = doneGreen,
                        // Read out as it finishes, not only when focus reaches it.
                        // A live region is only read reliably with its text as contentDescription too (issue 225780131).
                        modifier = Modifier.weight(1f).announced(completeSpoken),
                    )
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.focusHighlight(),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = clearLabel,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (onShare != null) {
                    KitButton(label = stringResource(R.string.transfers_share_open), onClick = onShare, modifier = Modifier.fillMaxWidth(), style = ButtonStyle.FILLED)
                }
            }

            if (error != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val errorText = stringResource(R.string.transfers_error, error)
                    Text(
                        errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f).announced(errorText),
                    )
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.focusHighlight(),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = clearLabel,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Renders one transfer from its state, mapping either direction onto [TransferCard]. */
@Composable
private fun TransferEntry(
    transfer: DccTransferState,
    onCancelIncoming: (DccOffer) -> Unit,
    onCancelOutgoing: (DccTransferState.Outgoing) -> Unit,
    onClearTransfer: (DccTransferState) -> Unit,
    onShareFile: (String) -> Unit,
    unitsInFull: Boolean,
) {
    when (transfer) {
        is DccTransferState.Incoming -> TransferCard(
            filename = transfer.offer.filename,
            peerLine = stringResource(R.string.transfers_from, transfer.offer.from),
            incoming = true,
            transferred = transfer.received,
            total = transfer.offer.size,
            done = transfer.done,
            error = transfer.error,
            startTimeMs = transfer.startTimeMs,
            endTimeMs = transfer.endTimeMs,
            resumeOffset = transfer.resumeOffset,
            onCancel = { onCancelIncoming(transfer.offer) },
            onClear = { onClearTransfer(transfer) },
            onShare = transfer.savedPath?.let { path -> { onShareFile(path) } },
            unitsInFull = unitsInFull,
        )

        is DccTransferState.Outgoing -> TransferCard(
            filename = transfer.filename,
            peerLine = stringResource(R.string.transfers_to, transfer.target),
            incoming = false,
            transferred = transfer.bytesSent,
            total = transfer.fileSize,
            done = transfer.done,
            error = transfer.error,
            startTimeMs = transfer.startTimeMs,
            endTimeMs = transfer.endTimeMs,
            resumeOffset = transfer.resumeOffset,
            onCancel = { onCancelOutgoing(transfer) },
            onClear = { onClearTransfer(transfer) },
            onShare = null,
            unitsInFull = unitsInFull,
        )
    }
}

/** An incoming file offer, with accept, resume and reject. */
@Composable
internal fun FileOfferCard(
    offer: DccOffer,
    dccEnabled: Boolean,
    partialBytes: Long?,
    onAccept: () -> Unit,
    onAcceptResume: () -> Unit,
    onReject: () -> Unit,
    unitsInFull: Boolean,
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        val sizeShown = if (offer.size > 0) formatBytes(offer.size) else stringResource(R.string.transfers_unknown_size)
        val addressShown = if (offer.port > 0) "${offer.ip}:${offer.port}" else stringResource(R.string.transfers_passive_port)
        val partialSaid = partialBytes?.let {
            stringResource(R.string.transfers_partial_available, if (unitsInFull) spokenBytes(it) else formatBytes(it))
        }
        val said = listOfNotNull(
            offer.filename,
            stringResource(R.string.transfers_from, offer.from),
            if (unitsInFull && offer.size > 0) spokenBytes(offer.size) else sizeShown,
            addressShown,
            stringResource(R.string.transfers_passive).takeIf { offer.isPassive },
            stringResource(R.string.transfers_turbo).takeIf { offer.turbo },
            stringResource(R.string.transfers_encrypted).takeIf { offer.secure },
            partialSaid,
        ).joinToString(", ")
        // One item for a screen reader, as a list item reads: what, who, size and progress
        // together, as its own words, so it reads by character and word too. Its buttons stay
        // stops of their own.
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.readsAs(said), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            offer.filename,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            stringResource(R.string.transfers_from, offer.from),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f),
                        )
                    }
                    InfoChip(
                        text = if (offer.size > 0) formatBytes(offer.size)
                               else stringResource(R.string.transfers_unknown_size),
                        container = MaterialTheme.colorScheme.secondary,
                        content = MaterialTheme.colorScheme.onSecondary,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        if (offer.port > 0) "${offer.ip}:${offer.port}"
                        else stringResource(R.string.transfers_passive_port),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.weight(1f),
                    )
                    if (offer.isPassive) {
                        InfoChip(
                            text = stringResource(R.string.transfers_passive),
                            container = MaterialTheme.colorScheme.tertiaryContainer,
                            content = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                    if (offer.turbo) {
                        InfoChip(
                            text = stringResource(R.string.transfers_turbo),
                            container = MaterialTheme.colorScheme.tertiaryContainer,
                            content = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                    if (offer.secure) {
                        InfoChip(
                            text = stringResource(R.string.transfers_encrypted),
                            container = MaterialTheme.colorScheme.tertiaryContainer,
                            content = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }

                if (partialBytes != null) {
                    Text(
                        stringResource(R.string.transfers_partial_available, formatBytes(partialBytes)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    )
                }

            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Each named with its file and who it's from: with two offers waiting the
                // buttons would read the same for both.
                val what = "${offer.filename}, ${offer.from}"
                val accept = stringResource(R.string.transfers_accept)
                val resume = stringResource(R.string.transfers_resume)
                val reject = stringResource(R.string.transfers_reject)
                KitButton(label = accept, description = "$accept, $what", onClick = onAccept, enabled = dccEnabled, style = ButtonStyle.FILLED)
                if (partialBytes != null) {
                    KitButton(label = resume, description = "$resume, $what", onClick = onAcceptResume, enabled = dccEnabled)
                }
                KitButton(label = reject, description = "$reject, $what", onClick = onReject)
            }
        }
    }
}

/** An incoming DCC chat offer. */
@Composable
internal fun ChatOfferCard(
    offer: DccChatOffer,
    dccEnabled: Boolean,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        val addressShown = if (offer.port > 0) "${offer.ip}:${offer.port}" else stringResource(R.string.transfers_passive_port)
        val said = listOfNotNull(
            stringResource(R.string.transfers_dcc_chat_from, offer.from),
            offer.protocol.takeIf { it != "chat" },
            addressShown,
            stringResource(R.string.transfers_encrypted).takeIf { offer.secure },
        ).joinToString(", ")
        // One item for a screen reader, as a list item reads: what, who, size and progress
        // together, as its own words, so it reads by character and word too. Its buttons stay
        // stops of their own.
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.readsAs(said), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.transfers_dcc_chat_from, offer.from),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (offer.protocol != "chat") InfoChip(offer.protocol)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        if (offer.port > 0) "${offer.ip}:${offer.port}"
                        else stringResource(R.string.transfers_passive_port),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.weight(1f),
                    )
                    if (offer.secure) {
                        InfoChip(
                            text = stringResource(R.string.transfers_encrypted),
                            container = MaterialTheme.colorScheme.tertiaryContainer,
                            content = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val accept = stringResource(R.string.transfers_accept)
                val reject = stringResource(R.string.transfers_reject)
                KitButton(label = accept, description = "$accept, ${offer.from}", onClick = onAccept, enabled = dccEnabled, style = ButtonStyle.FILLED)
                KitButton(label = reject, description = "$reject, ${offer.from}", onClick = onReject)
            }
        }
    }
}

/** Banner shown on the action pages while DCC is switched off. */
@Composable
private fun DccOffBanner(onEnable: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.transfers_dcc_disabled),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
            )
            KitButton(label = stringResource(R.string.transfers_enable), onClick = onEnable, style = ButtonStyle.FILLED)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransfersScreen(
    state: UiState,
    onBack: () -> Unit,
    onAccept: (DccOffer) -> Unit,
    onReject: (DccOffer) -> Unit,
    onAcceptChat: (DccChatOffer) -> Unit,
    onRejectChat: (DccChatOffer) -> Unit,
    /** Offer a DCC chat to the nick, on the network with the id given. */
    onStartChat: (nick: String, netId: String) -> Unit,
    /** Pick a file and offer it to the nick, on the network with the id given. */
    onSendFile: (nick: String, netId: String) -> Unit,
    onShareFile: (String) -> Unit,
    onSetDccEnabled: (Boolean) -> Unit,
    onSetDccSendMode: (DccSendMode) -> Unit,
    onCancelOutgoing: (DccTransferState.Outgoing) -> Unit = {},
    onCancelIncoming: (DccOffer) -> Unit = {},
    onClearTransfer: (DccTransferState) -> Unit = {},
    /** Accept an incoming offer with DCC RESUME, picking up from a stored partial. */
    onAcceptResume: (DccOffer) -> Unit = {},
    /** Look up the partial bytes available for an offer (null = none / not resumable). */
    partialFor: (DccOffer) -> fail.terrible.dev.heidrun.PartialTransfer? = { null },
    /** Navigate directly to a buffer (e.g. a DCC chat buffer) and close Transfers. */
    onOpenBuffer: ((String) -> Unit)? = null,
    /** Open the list of nicks whose file offers are auto-accepted. */
    onOpenTrusted: (() -> Unit)? = null,
) {
    var target by remember { mutableStateOf("") }
    var chatTarget by remember { mutableStateOf("") }
    // The network a file or chat goes on: one chosen on the Send page, else the one open, else the
    // first connected. Only a connected one can be used.
    var sendNetPicked by rememberSaveable { mutableStateOf<String?>(null) }
    val connectedNets = state.networks.filter { state.connections[it.id]?.connected == true }
    val sendNet = connectedNets.firstOrNull { it.id == sendNetPicked }
        ?: connectedNets.firstOrNull { it.id == state.activeNetworkId }
        ?: connectedNets.firstOrNull()

    val dccEnabled = state.settings.dccEnabled
    val running = state.dccTransfers.filter { it.isRunning() }
    val finished = state.dccTransfers.filterNot { it.isRunning() }
    val offerCount = state.dccOffers.size + state.dccChatOffers.size

    // One page at a time: a rail beside the content on TV and tablets, a tab strip on phones.
    val railLayout = useSideRailNav()
    var picked by rememberSaveable { mutableStateOf<TransfersSection?>(null) }
    val section = picked ?: if (offerCount > 0) TransfersSection.OFFERS else TransfersSection.ACTIVE
    val sections = TransfersSection.values().toList()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Heading(stringResource(R.string.transfers_title), style = androidx.compose.material3.LocalTextStyle.current, fontWeight = null) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.focusHighlight()) { SymbolIcon("←", stringResource(R.string.back)) }
                }
            )
        }
    ) { padding ->
        // Counts ride along in the label so a waiting offer is visible from any page.
        val label: @Composable (TransfersSection) -> String = {
            val base = stringResource(it.titleRes)
            when {
                it == TransfersSection.OFFERS && offerCount > 0 -> "$base ($offerCount)"
                it == TransfersSection.ACTIVE && running.isNotEmpty() -> "$base (${running.size})"
                else -> base
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                // Edge-to-edge: the keyboard doesn't shrink the window, so keep the content above it.
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            if (!railLayout) {
                SectionTabs(
                    entries = sections,
                    selected = section,
                    label = label,
                    onSelect = { picked = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (railLayout) {
                    SectionRail(
                        entries = sections,
                        selected = section,
                        label = label,
                        icon = { it.icon },
                        onSelect = { picked = it },
                        modifier = Modifier.width(RAIL_WIDTH).fillMaxHeight(),
                    )
                    VerticalDivider()
                }

                LazyColumn(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (section == TransfersSection.ACTIVE) {
                        if (running.isEmpty()) {
                            item { EmptyNote(stringResource(R.string.transfers_no_active)) }
                        } else {
                            items(running, key = { it.listKey() }) { t ->
                                TransferEntry(
                                    transfer = t,
                                    onCancelIncoming = onCancelIncoming,
                                    onCancelOutgoing = onCancelOutgoing,
                                    onClearTransfer = onClearTransfer,
                                    onShareFile = onShareFile,
                                    unitsInFull = state.settings.readUnitsInFull,
                                )
                            }
                        }
                    }

                    if (section == TransfersSection.OFFERS) {
                        if (!dccEnabled) {
                            item { DccOffBanner(onEnable = { onSetDccEnabled(true) }) }
                        }
                        if (offerCount == 0) {
                            item { EmptyNote(stringResource(R.string.transfers_no_offers)) }
                        }
                        // Keyed, so the focus stays on an offer when the one above it is taken or
                        // turned down, rather than the next taking its place under the same button.
                        val fileOffers = state.dccOffers
                        val fileKeys = occurrenceKeys(fileOffers.map { "file:${it.netId}:${it.from}:${it.filename}" })
                        items(count = fileOffers.size, key = { fileKeys[it] }) { i ->
                            val o = fileOffers[i]
                            FileOfferCard(
                                offer = o,
                                dccEnabled = dccEnabled,
                                partialBytes = partialFor(o)?.receivedBytes,
                                onAccept = { onAccept(o) },
                                onAcceptResume = { onAcceptResume(o) },
                                onReject = { onReject(o) },
                                unitsInFull = state.settings.readUnitsInFull,
                            )
                        }
                        if (state.dccChatOffers.isNotEmpty()) {
                            item {
                                Text(
                                    stringResource(R.string.transfers_chat_offers_section),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            }
                            val chatOffers = state.dccChatOffers
                            val chatKeys = occurrenceKeys(chatOffers.map { "chat:${it.netId}:${it.from}" })
                            items(count = chatOffers.size, key = { chatKeys[it] }) { i ->
                                val o = chatOffers[i]
                                ChatOfferCard(
                                    offer = o,
                                    dccEnabled = dccEnabled,
                                    onAccept = {
                                        onAcceptChat(o)
                                        onOpenBuffer?.invoke("${o.netId}::DCCCHAT:${o.from}")
                                    },
                                    onReject = { onRejectChat(o) },
                                )
                            }
                        }
                    }

                    if (section == TransfersSection.HISTORY) {
                        if (finished.isEmpty()) {
                            item { EmptyNote(stringResource(R.string.transfers_no_completed)) }
                        } else {
                            item {
                                KitButton(label = stringResource(R.string.transfers_clear_completed), onClick = { finished.forEach(onClearTransfer) }, modifier = Modifier .fillMaxWidth())
                            }
                            items(finished, key = { it.listKey() }) { t ->
                                TransferEntry(
                                    transfer = t,
                                    onCancelIncoming = onCancelIncoming,
                                    onCancelOutgoing = onCancelOutgoing,
                                    onClearTransfer = onClearTransfer,
                                    onShareFile = onShareFile,
                                    unitsInFull = state.settings.readUnitsInFull,
                                )
                            }
                        }
                    }

                    if (section == TransfersSection.SEND) {
                        if (!dccEnabled) {
                            item { DccOffBanner(onEnable = { onSetDccEnabled(true) }) }
                        }
                        item {
                            if (sendNet == null) {
                                Text(stringResource(R.string.transfers_no_network))
                            } else {
                                var netMenu by remember { mutableStateOf(false) }
                                val netLabel = stringResource(R.string.ignore_network_label)
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(netLabel)
                                    Box {
                                        // Read as a drop-down list named Network, showing the one used.
                                        KitButton(
                                            label = sendNet.name,
                                            onClick = { netMenu = true },
                                            modifier = Modifier.dropdownSemantics(netLabel, sendNet.name, netMenu) { netMenu = !netMenu },
                                        )
                                        DropdownMenu(expanded = netMenu, onDismissRequest = { netMenu = false }) {
                                            for (n in connectedNets) {
                                                ChoiceMenuItem(
                                                    text = { Text(n.name) },
                                                    selected = n.id == sendNet.id,
                                                    onClick = { netMenu = false; sendNetPicked = n.id },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Heading(stringResource(R.string.transfers_send_file_section), style = MaterialTheme.typography.titleMedium, fontWeight = null)
                        }
                        item {
                            KitField(
                                value = target,
                                onValueChange = { target = it },
                                label = stringResource(R.string.transfers_target_nick),
                            )
                        }
                        item {
                            KitButton(label = stringResource(R.string.transfers_pick_file), onClick = { sendNet?.let { onSendFile(target.trim(), it.id) } }, enabled = dccEnabled && sendNet != null && target.trim().isNotBlank(), style = ButtonStyle.FILLED)
                        }

                        item { HorizontalDivider(Modifier.padding(vertical = 4.dp)) }

                        item {
                            Heading(stringResource(R.string.transfers_dcc_chat_section), style = MaterialTheme.typography.titleMedium, fontWeight = null)
                        }
                        item {
                            KitField(
                                value = chatTarget,
                                onValueChange = { chatTarget = it },
                                label = stringResource(R.string.transfers_target_nick),
                            )
                        }
                        item {
                            KitButton(label = stringResource(R.string.transfers_start_dcc_chat), onClick = { sendNet?.let { onStartChat(chatTarget.trim(), it.id) } }, enabled = dccEnabled && sendNet != null && chatTarget.trim().isNotBlank(), style = ButtonStyle.FILLED)
                        }
                    }

                    if (section == TransfersSection.SETTINGS) {
                        item {
                            SwitchRow(
                                label = stringResource(R.string.transfers_enable_dcc),
                                checked = dccEnabled,
                                onCheckedChange = { onSetDccEnabled(it) },
                            )
                        }

                        if (dccEnabled) {
                            item {
                                var modeMenu by remember { mutableStateOf(false) }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        val modeLabel = stringResource(R.string.transfers_dcc_send_mode)
                                        // The mode's translated name, as in the menu.
                                        val modeText = stringResource(when (state.settings.dccSendMode) {
                                            DccSendMode.AUTO -> R.string.transfers_dcc_auto
                                            DccSendMode.ACTIVE -> R.string.transfers_dcc_active
                                            DccSendMode.PASSIVE -> R.string.transfers_dcc_passive
                                        })
                                        Text(modeLabel)
                                        Box {
                                            KitButton(
                                                label = modeText,
                                                onClick = { modeMenu = true },
                                                modifier = Modifier.dropdownSemantics(modeLabel, modeText, modeMenu) { modeMenu = !modeMenu },
                                            )
                                            DropdownMenu(
                                                expanded = modeMenu,
                                                onDismissRequest = { modeMenu = false },
                                            ) {
                                                ChoiceMenuItem(
                                                    text = { Text(stringResource(R.string.transfers_dcc_auto)) },
                                                    selected = state.settings.dccSendMode == DccSendMode.AUTO,
                                                    onClick = { modeMenu = false; onSetDccSendMode(DccSendMode.AUTO) },
                                                )
                                                ChoiceMenuItem(
                                                    text = { Text(stringResource(R.string.transfers_dcc_active)) },
                                                    selected = state.settings.dccSendMode == DccSendMode.ACTIVE,
                                                    onClick = { modeMenu = false; onSetDccSendMode(DccSendMode.ACTIVE) },
                                                )
                                                ChoiceMenuItem(
                                                    text = { Text(stringResource(R.string.transfers_dcc_passive)) },
                                                    selected = state.settings.dccSendMode == DccSendMode.PASSIVE,
                                                    onClick = { modeMenu = false; onSetDccSendMode(DccSendMode.PASSIVE) },
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        when (state.settings.dccSendMode) {
                                            DccSendMode.AUTO -> stringResource(R.string.transfers_dcc_auto_desc)
                                            DccSendMode.ACTIVE -> stringResource(R.string.transfers_dcc_active_desc)
                                            DccSendMode.PASSIVE -> stringResource(R.string.transfers_dcc_passive_desc)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        // The auto-accept list only has an effect while DCC is on, so it
                        // sits with the toggle. The count shows the state without opening it.
                        if (onOpenTrusted != null) {
                            item { HorizontalDivider(Modifier.padding(vertical = 4.dp)) }
                            item {
                                val trustedCount = state.networks.sumOf { it.dccAutoAcceptNicks.size }
                                val trustedTitle = stringResource(R.string.dcc_trusted_title)
                                val trustedEntry = if (trustedCount == 0) {
                                    stringResource(R.string.dcc_trusted_entry_none)
                                } else {
                                    pluralStringResource(R.plurals.dcc_trusted_entry_count, trustedCount, trustedCount)
                                }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .focusHighlight(RoundedCornerShape(12.dp))
                                        .clickable(role = Role.Button) { onOpenTrusted() }
                                        .readsAs("$trustedTitle, $trustedEntry")
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(trustedTitle)
                                        Text(
                                            trustedEntry,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    // Decoration: a screen reader would read the character's name.
                                    Text("›", style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics {})
                                }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}
