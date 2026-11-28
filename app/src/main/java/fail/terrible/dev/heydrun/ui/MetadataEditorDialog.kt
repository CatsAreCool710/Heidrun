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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fail.terrible.dev.heydrun.IrcViewModel
import fail.terrible.dev.heydrun.R
import fail.terrible.dev.heydrun.requestOwnMetadata
import fail.terrible.dev.heydrun.setOwnMetadata
import fail.terrible.dev.heydrun.ui.kit.DialogAction
import fail.terrible.dev.heydrun.ui.kit.FieldKind
import fail.terrible.dev.heydrun.ui.kit.KitDialog
import fail.terrible.dev.heydrun.ui.kit.KitField
import fail.terrible.dev.heydrun.ui.kit.tvInitialFocus

/**
 * draft/metadata-2 editor for our own keys. Opening it lists our metadata; each field seeds from
 * the server and only re-seeds while unedited. Saving sends METADATA SET (or a clear) for changed
 * fields only.
 */
private data class MetaField(val key: String, val labelRes: Int, val singleLine: Boolean = true)

@Composable
fun MetadataEditorDialog(
    networkId: String,
    viewModel: IrcViewModel,
    onDismiss: () -> Unit,
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val ownMeta = ui.connections[networkId]?.ownMetadata ?: emptyMap()

    // Refresh our own metadata once when the dialog opens.
    LaunchedEffect(networkId) { viewModel.requestOwnMetadata(networkId) }

    val fields = remember {
        listOf(
            MetaField("display-name", R.string.metadata_display_name),
            MetaField("pronouns", R.string.metadata_pronouns),
            MetaField("status", R.string.metadata_status),
            MetaField("bio", R.string.metadata_bio, singleLine = false),
            MetaField("homepage", R.string.metadata_homepage),
            MetaField("color", R.string.metadata_color),
            MetaField("avatar", R.string.metadata_avatar),
        )
    }

    // edited = the current text in each field; serverSeen = the last value the server
    // reported for that key. When a field still matches serverSeen it is "untouched"
    // and may be re-seeded from a fresh server value; once it diverges we leave it.
    val edited = remember { mutableStateMapOf<String, String>() }
    val serverSeen = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(ownMeta) {
        for (f in fields) {
            val serverVal = ownMeta[f.key] ?: ""
            val prevSeen = serverSeen[f.key]
            val cur = edited[f.key]
            if (cur == null || cur == (prevSeen ?: "")) {
                edited[f.key] = serverVal
            }
            serverSeen[f.key] = serverVal
        }
    }

    val colorText = edited["color"]?.trim().orEmpty().removePrefix("#")
    val colorValid = colorText.isEmpty() ||
        (colorText.length == 6 && colorText.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' })
    val colorPreview: Color? = if (colorText.length == 6 && colorValid)
        runCatching { Color("ff$colorText".toLong(16)) }.getOrNull() else null

    val colorHint = stringResource(R.string.metadata_color_hint)
    KitDialog(
        title = stringResource(R.string.metadata_editor_title),
        onDismiss = onDismiss,
        contentTakesFocus = true,
        confirm = DialogAction(stringResource(R.string.save), blockedBy = if (!colorValid) colorHint else null) {
            for (f in fields) {
                val newVal = (edited[f.key] ?: "").trim()
                val oldVal = (serverSeen[f.key] ?: "").trim()
                if (newVal == oldVal) continue
                // Empty string clears the key; setOwnMetadata sends SET with no
                // value, which the server treats as a removal.
                viewModel.setOwnMetadata(networkId, f.key, newVal.ifBlank { null })
            }
            onDismiss()
        },
    ) {
        Text(
            stringResource(R.string.metadata_editor_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        for (f in fields) {
            val first = Modifier.then(if (f == fields.first()) Modifier.tvInitialFocus() else Modifier)
            if (f.key == "color") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    KitField(
                        value = edited[f.key] ?: "",
                        onValueChange = { edited[f.key] = it },
                        label = stringResource(f.labelRes),
                        modifier = first.weight(1f),
                        kind = FieldKind.IDENTIFIER,
                        error = if (!colorValid) colorHint else null,
                    )
                    if (colorPreview != null) {
                        Surface(
                            color = colorPreview,
                            shape = CircleShape,
                            modifier = Modifier.size(28.dp),
                        ) { Box(Modifier) }
                    }
                }
            } else {
                KitField(
                    value = edited[f.key] ?: "",
                    onValueChange = { edited[f.key] = it },
                    label = stringResource(f.labelRes),
                    modifier = first,
                    singleLine = f.singleLine,
                    maxLines = if (f.singleLine) 1 else 3,
                )
            }
        }
        Text(
            stringResource(R.string.metadata_editor_clear_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
