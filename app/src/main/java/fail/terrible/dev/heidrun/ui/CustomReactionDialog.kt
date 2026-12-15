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

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

/** The most a typed reaction holds. */
private const val REACTION_MAX = 32

/**
 * Custom reaction: typed, since draft/react carries any text, not just emoji, or chosen with the
 * emoji picker, its search and [tone], from the button in the field. [onSend] gets what to react
 * with; the dialog then closes with [onDismiss]. [key] is the message, so another starts empty.
 */
@Composable
internal fun CustomReactionDialog(
    key: String,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
    tone: Int = 0,
    onTone: (Int) -> Unit = {},
) {
    var reactionText by remember(key) { mutableStateOf("") }
    var pickingEmoji by remember(key) { mutableStateOf(false) }
    // An emoji picked that wouldn't fit, said in the field until it changes.
    var noRoom by remember(key) { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    // In the field to start with, and back in it once the picker closes, to send or add to it.
    LaunchedEffect(key, pickingEmoji) { if (!pickingEmoji) runCatching { focusRequester.requestFocus() } }
    if (pickingEmoji) {
        EmojiPickerSheet(
            onPick = { e ->
                // Left out where it would go past the limit, rather than cut in two, and said.
                if (reactionText.length + e.length <= REACTION_MAX) reactionText += e else noRoom = true
                pickingEmoji = false
            },
            onDismiss = { pickingEmoji = false },
            tone = tone,
            onTone = onTone,
        )
    }

    val reactionLabel = stringResource(R.string.chat_react_custom_hint)
    fun send() {
        val t = reactionText.trim()
        if (t.isNotEmpty()) onSend(t)
        onDismiss()
    }
    KitDialog(
        title = stringResource(R.string.chat_react_custom),
        onDismiss = onDismiss,
        confirm = DialogAction(
            stringResource(R.string.chat_react_send),
            blockedBy = if (reactionText.isBlank()) stringResource(R.string.kit_needed, reactionLabel) else null,
        ) { send() },
    ) {
        KitField(
            value = reactionText,
            // A reaction is a label, not a reply.
            onValueChange = { reactionText = it.replace("\n", ""); noRoom = false },
            label = reactionLabel,
            modifier = Modifier.focusRequester(focusRequester),
            required = true,
            error = if (tried && reactionText.isBlank()) stringResource(R.string.kit_needed, reactionLabel)
                else if (noRoom) stringResource(R.string.chat_react_no_room) else null,
            announceError = noRoom,
            maxLength = REACTION_MAX,
            imeAction = ImeAction.Send,
            onImeAction = { send() },
            // The emoji picker, for an emoji not on the quick row.
            trailing = {
                IconButton(onClick = { pickingEmoji = true }, modifier = Modifier.focusHighlight(CircleShape)) {
                    Icon(Icons.Default.EmojiEmotions, contentDescription = stringResource(R.string.chat_cd_emoji))
                }
            },
        )
    }
}
