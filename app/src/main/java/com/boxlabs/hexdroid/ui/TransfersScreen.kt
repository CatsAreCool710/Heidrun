/*
* HexDroidIRC - An IRC Client for Android
* Copyright (C) 2026 boxlabs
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

package com.boxlabs.hexdroid.ui

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import com.boxlabs.hexdroid.ui.tour.TourTarget
import com.boxlabs.hexdroid.ui.tour.tourTarget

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
import androidx.compose.runtime.LaunchedEffect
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
import com.boxlabs.hexdroid.DccChatOffer
import com.boxlabs.hexdroid.DccOffer
import com.boxlabs.hexdroid.DccSendMode
import com.boxlabs.hexdroid.DccTransferState
import com.boxlabs.hexdroid.R
import com.boxlabs.hexdroid.UiState
import java.text.FieldPosition
import java.util.Locale

/** Green used for the completed state, matching the connected dot elsewhere. */
private val DONE_GREEN = Color(0xFF4CAF50)
private val DONE_GREEN_ON_LIGHT = Color(0xFF2E7D32)

/** Format a byte count into a human-readable string: "1.4 MB", "823 KB", etc. */
private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "%.1f GB".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576L     -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1_024L         -> "%.1f KB".format(bytes / 1_024.0)
    else                    -> "$bytes B"
}

/** Format bytes-per-second into KB/s or MB/s. */
private fun formatSpeed(bytesPerSec: Double): String = when {
    bytesPerSec >= 1_048_576.0 -> "%.1f MB/s".format(bytesPerSec / 1_048_576.0)
    bytesPerSec >= 1_024.0     -> "%.0f KB/s".format(bytesPerSec / 1_024.0)
    else                        -> "${bytesPerSec.toLong()} B/s"
}

/** Format remaining seconds as "1h 23m", "4m 30s", "<1s". */
private fun formatEta(seconds: Long): String = when {
    seconds <= 0   -> "<1s"
    seconds < 60   -> "${seconds}s"
    seconds < 3600 -> "${seconds / 60}m ${seconds % 60}s"
    else           -> "${seconds / 3600}h ${(seconds % 3600) / 60}m"
}

/*
 * The sizes, speeds and times above in words, for a screen reader, which reads "KB/s" or
 * "4m 30s" out as letters. Android names the units in the device's language.
 */
private fun spokenUnits(): MeasureFormat =
    MeasureFormat.getInstance(Locale.getDefault(), MeasureFormat.FormatWidth.WIDE)

private fun oneDecimal(v: Double): Double = Math.round(v * 10) / 10.0

/** Reads as [spoken] in place of the text shown, when there is one. */
private fun Modifier.spokenAs(spoken: String?): Modifier =
    if (spoken == null) this else semantics { contentDescription = spoken }

/** "1.4 megabytes", as [formatBytes] shows "1.4 MB". */
private fun spokenBytes(bytes: Long): String = spokenUnits().format(when {
    bytes >= 1_073_741_824L -> Measure(oneDecimal(bytes / 1_073_741_824.0), MeasureUnit.GIGABYTE)
    bytes >= 1_048_576L     -> Measure(oneDecimal(bytes / 1_048_576.0), MeasureUnit.MEGABYTE)
    bytes >= 1_024L         -> Measure(oneDecimal(bytes / 1_024.0), MeasureUnit.KILOBYTE)
    else                    -> Measure(bytes, MeasureUnit.BYTE)
})

/** "823 kilobytes per second", as [formatSpeed] shows "823 KB/s". */
private fun spokenSpeed(bytesPerSec: Double): String {
    val amount = when {
        bytesPerSec >= 1_048_576.0 -> Measure(oneDecimal(bytesPerSec / 1_048_576.0), MeasureUnit.MEGABYTE)
        bytesPerSec >= 1_024.0     -> Measure(Math.round(bytesPerSec / 1_024.0), MeasureUnit.KILOBYTE)
        else                       -> Measure(bytesPerSec.toLong(), MeasureUnit.BYTE)
    }
    return spokenUnits().formatMeasurePerUnit(amount, MeasureUnit.SECOND, StringBuilder(), FieldPosition(0)).toString()
}

/** "4 minutes, 30 seconds", as [formatEta] shows "4m 30s"; under a second is said as 1 second. */
private fun spokenDuration(seconds: Long): String {
    val (big, small) = when {
        seconds < 60   -> null to Measure(seconds.coerceAtLeast(1), MeasureUnit.SECOND)
        seconds < 3600 -> Measure(seconds / 60, MeasureUnit.MINUTE) to (seconds % 60).takeIf { it > 0 }?.let { Measure(it, MeasureUnit.SECOND) }
        else           -> Measure(seconds / 3600, MeasureUnit.HOUR) to ((seconds % 3600) / 60).takeIf { it > 0 }?.let { Measure(it, MeasureUnit.MINUTE) }
    }
    return spokenUnits().formatMeasures(*listOfNotNull(big, small).toTypedArray())
}

/** True while a transfer is neither finished nor failed. */
private fun DccTransferState.isRunning(): Boolean = when (this) {
    is DccTransferState.Incoming -> !done && error == null
    is DccTransferState.Outgoing -> !done && error == null
}

/** Stable identity for a transfer, so the list keeps its place as bytes tick up. */
private fun DccTransferState.listKey(): String = when (this) {
    is DccTransferState.Incoming -> "in:${offer.from}:${offer.filename}:$startTimeMs"
    is DccTransferState.Outgoing -> "out:$target:$filename:$startTimeMs"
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
        // One item for a screen reader, as a list item reads: what, who, size and progress
        // together. Its buttons stay stops of their own.
        Column(
            Modifier.padding(12.dp).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
                    contentDescription = stringResource(
                        if (incoming) R.string.transfers_direction_in else R.string.transfers_direction_out
                    ),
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
                InfoChip(
                    if (total > 0) formatBytes(total) else stringResource(R.string.transfers_unknown_size),
                    spoken = if (unitsInFull && total > 0) spokenBytes(total) else null,
                )
            }

            if (running) {
                // The text under the bar says how far it's got, so the bar itself is left out of
                // the card's reading (merged in, it would make the card read as a progress bar).
                if (total > 0) {
                    LinearProgressIndicator(
                        progress = { (pct / 100.0).toFloat() },
                        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                        strokeCap = StrokeCap.Round,
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clearAndSetSemantics {})
                }

                // "1.2 MB of 3.4 MB, 35%", never "slash"; the units are words only with the setting on.
                val sizeSpoken: (Long) -> String = { if (unitsInFull) spokenBytes(it) else formatBytes(it) }
                val progressSpoken = when {
                    total > 0 -> stringResource(R.string.transfers_progress_spoken,
                        sizeSpoken(transferred), sizeSpoken(total), "${"%.1f".format(pct)}%")
                    !unitsInFull -> null
                    incoming -> spokenBytes(transferred)
                    else -> stringResource(R.string.transfers_sent, spokenBytes(transferred))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        if (total > 0) {
                            "${formatBytes(transferred)} / ${formatBytes(total)}  (${"%.1f".format(pct)}%)"
                        } else if (incoming) {
                            formatBytes(transferred)
                        } else {
                            stringResource(R.string.transfers_sent, formatBytes(transferred))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.spokenAs(progressSpoken),
                    )
                    if (speedBps > 0) {
                        val speedSpoken = if (!unitsInFull) null else spokenSpeed(speedBps) +
                            if (etaSec >= 0) ", " + stringResource(R.string.transfers_left_spoken, spokenDuration(etaSec)) else ""
                        Text(
                            buildString {
                                append(formatSpeed(speedBps))
                                if (etaSec >= 0) append(stringResource(R.string.transfers_eta, formatEta(etaSec)))
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.spokenAs(speedSpoken),
                        )
                    }
                }

                if (resumeOffset > 0L) {
                    val resumingSpoken = if (unitsInFull) stringResource(R.string.transfers_resuming_from, spokenBytes(resumeOffset)) else null
                    Text(
                        stringResource(R.string.transfers_resuming_from, formatBytes(resumeOffset)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.spokenAs(resumingSpoken),
                    )
                }

                if (onCancel != null) {
                    TextButton(
                        onClick = onCancel,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .align(Alignment.End)
                            .focusHighlight(RoundedCornerShape(50))
                            .semantics { contentDescription = cancelLabel },
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.cancel))
                    }
                }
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
                        modifier = Modifier.weight(1f).semantics {
                            contentDescription = completeSpoken
                            liveRegion = LiveRegionMode.Polite
                        },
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
                    Button(
                        onClick = onShare,
                        modifier = Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(50)),
                    ) { Text(stringResource(R.string.transfers_share_open)) }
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
                        modifier = Modifier.weight(1f).semantics {
                            contentDescription = errorText
                            liveRegion = LiveRegionMode.Polite
                        },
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
    onCancelOutgoing: (target: String, filename: String) -> Unit,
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
            onCancel = { onCancelOutgoing(transfer.target, transfer.filename) },
            onClear = { onClearTransfer(transfer) },
            onShare = null,
            unitsInFull = unitsInFull,
        )
    }
}

/** An incoming file offer, with accept, resume and reject. */
@Composable
private fun FileOfferCard(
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
        // One item for a screen reader, as a list item reads: what, who, size and progress
        // together. Its buttons stay stops of their own.
        Column(
            Modifier.padding(12.dp).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
                    spoken = if (unitsInFull && offer.size > 0) spokenBytes(offer.size) else null,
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
                        text = "passive",
                        container = MaterialTheme.colorScheme.tertiaryContainer,
                        content = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
                if (offer.turbo) {
                    InfoChip(
                        text = "turbo",
                        container = MaterialTheme.colorScheme.tertiaryContainer,
                        content = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
                if (offer.secure) {
                    InfoChip(
                        text = "tls",
                        container = MaterialTheme.colorScheme.tertiaryContainer,
                        content = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }

            if (partialBytes != null) {
                val partialSpoken = if (unitsInFull) stringResource(R.string.transfers_partial_available, spokenBytes(partialBytes)) else null
                Text(
                    stringResource(R.string.transfers_partial_available, formatBytes(partialBytes)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    modifier = Modifier.spokenAs(partialSpoken),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAccept,
                    enabled = dccEnabled,
                    modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                ) { Text(stringResource(R.string.transfers_accept)) }
                if (partialBytes != null) {
                    OutlinedButton(
                        onClick = onAcceptResume,
                        enabled = dccEnabled,
                        modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                    ) { Text(stringResource(R.string.transfers_resume)) }
                }
                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                ) { Text(stringResource(R.string.transfers_reject)) }
            }
        }
    }
}

/** An incoming DCC chat offer. */
@Composable
private fun ChatOfferCard(
    offer: DccChatOffer,
    dccEnabled: Boolean,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        // One item for a screen reader, as a list item reads: what, who, size and progress
        // together. Its buttons stay stops of their own.
        Column(
            Modifier.padding(12.dp).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
                        text = "tls",
                        container = MaterialTheme.colorScheme.tertiaryContainer,
                        content = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAccept,
                    enabled = dccEnabled,
                    modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                ) { Text(stringResource(R.string.transfers_accept)) }
                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                ) { Text(stringResource(R.string.transfers_reject)) }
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
            Button(
                onClick = onEnable,
                modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
            ) { Text(stringResource(R.string.transfers_enable)) }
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
    onStartChat: (String) -> Unit,
    /** Pick a file and offer it to the given nick. */
    onSendFile: (String) -> Unit,
    onShareFile: (String) -> Unit,
    onSetDccEnabled: (Boolean) -> Unit,
    onSetDccSendMode: (DccSendMode) -> Unit,
    onCancelOutgoing: (target: String, filename: String) -> Unit = { _, _ -> },
    onCancelIncoming: (DccOffer) -> Unit = {},
    onClearTransfer: (DccTransferState) -> Unit = {},
    /** Accept an incoming offer with DCC RESUME, picking up from a stored partial. */
    onAcceptResume: (DccOffer) -> Unit = {},
    /** Look up the partial bytes available for an offer (null = none / not resumable). */
    partialFor: (DccOffer) -> com.boxlabs.hexdroid.PartialTransfer? = { null },
    /** Navigate directly to a buffer (e.g. a DCC chat buffer) and close Transfers. */
    onOpenBuffer: ((String) -> Unit)? = null,
    /** Open the list of nicks whose file offers are auto-accepted. */
    onOpenTrusted: (() -> Unit)? = null,
    tourActive: Boolean = false,
    tourTarget: TourTarget? = null,
) {
    var target by remember { mutableStateOf("") }
    var chatTarget by remember { mutableStateOf("") }

    val dccEnabled = state.settings.dccEnabled
    val running = state.dccTransfers.filter { it.isRunning() }
    val finished = state.dccTransfers.filterNot { it.isRunning() }
    val offerCount = state.dccOffers.size + state.dccChatOffers.size

    // One page at a time: a rail beside the content on TV and tablets, a tab strip on phones.
    val railLayout = useSideRailNav()
    var picked by rememberSaveable { mutableStateOf<TransfersSection?>(null) }
    val section = picked ?: if (offerCount > 0) TransfersSection.OFFERS else TransfersSection.ACTIVE
    val sections = TransfersSection.values().toList()

    // The tour points at controls on two different pages, so open the page holding the
    // step's target before the overlay measures it.
    LaunchedEffect(tourActive, tourTarget) {
        if (!tourActive) return@LaunchedEffect
        when (tourTarget) {
            TourTarget.TRANSFERS_ENABLE_DCC -> picked = TransfersSection.SETTINGS
            TourTarget.TRANSFERS_PICK_FILE -> picked = TransfersSection.SEND
            else -> Unit
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.transfers_title), modifier = Modifier.semantics { heading() }) },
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
                        items(state.dccOffers) { o ->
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
                            items(state.dccChatOffers) { o ->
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
                                OutlinedButton(
                                    onClick = { finished.forEach(onClearTransfer) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusHighlight(RoundedCornerShape(50)),
                                ) { Text(stringResource(R.string.transfers_clear_completed)) }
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
                            Text(
                                stringResource(R.string.transfers_send_file_section),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        item {
                            OutlinedTextField(
                                value = target,
                                onValueChange = { target = it },
                                label = { Text(stringResource(R.string.transfers_target_nick)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        item {
                            Button(
                                onClick = { onSendFile(target.trim()) },
                                enabled = dccEnabled && target.trim().isNotBlank(),
                                modifier = Modifier
                                    .tourTarget(TourTarget.TRANSFERS_PICK_FILE)
                                    .focusHighlight(RoundedCornerShape(50)),
                            ) { Text(stringResource(R.string.transfers_pick_file)) }
                        }

                        item { HorizontalDivider(Modifier.padding(vertical = 4.dp)) }

                        item {
                            Text(
                                stringResource(R.string.transfers_dcc_chat_section),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        item {
                            OutlinedTextField(
                                value = chatTarget,
                                onValueChange = { chatTarget = it },
                                label = { Text(stringResource(R.string.transfers_target_nick)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        item {
                            Button(
                                onClick = { onStartChat(chatTarget.trim()) },
                                enabled = dccEnabled && chatTarget.trim().isNotBlank(),
                                modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                            ) { Text(stringResource(R.string.transfers_start_dcc_chat)) }
                        }
                    }

                    if (section == TransfersSection.SETTINGS) {
                        item {
                            Row(
                                Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = dccEnabled, role = Role.Switch, onValueChange = { onSetDccEnabled(it) }),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(stringResource(R.string.transfers_enable_dcc))
                                Switch(
                                    checked = dccEnabled,
                                    onCheckedChange = null,
                                    modifier = Modifier
                                        .tourTarget(TourTarget.TRANSFERS_ENABLE_DCC).minimumInteractiveComponentSize(),
                                )
                            }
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
                                            OutlinedButton(
                                                onClick = { modeMenu = true },
                                                // Read as a drop-down list named by its label, showing the mode.
                                                modifier = Modifier.focusHighlight(RoundedCornerShape(50))
                                                    .dropdownSemantics(modeLabel, modeText, modeMenu) { modeMenu = !modeMenu },
                                            ) {
                                                Text(modeText)
                                            }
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
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .focusHighlight(RoundedCornerShape(12.dp))
                                        .clickable(role = Role.Button) { onOpenTrusted() }
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(R.string.dcc_trusted_title))
                                        Text(
                                            if (trustedCount == 0) {
                                                stringResource(R.string.dcc_trusted_entry_none)
                                            } else {
                                                pluralStringResource(
                                                    R.plurals.dcc_trusted_entry_count,
                                                    trustedCount,
                                                    trustedCount,
                                                )
                                            },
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
