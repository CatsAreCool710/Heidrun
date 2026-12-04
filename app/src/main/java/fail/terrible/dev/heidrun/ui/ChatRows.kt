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

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.stripIrcFormatting
import fail.terrible.dev.heidrun.withoutNickPrefix
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.dpadReorder
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

/** A network's server buffer and its other conversations, for the conversation list. */
internal data class NetBuffers(val serverKey: String, val others: List<String>)

internal sealed class SidebarItem(val stableKey: String) {
    data class Header(val netId: String, val title: String, val expanded: Boolean = true) : SidebarItem("h:$netId")
    data class Buffer(
        val key: String,
        val label: String,
        val indent: Dp,
        val isNetworkHeader: Boolean = false,
        val netId: String? = null,
        val expanded: Boolean = true,
    ) : SidebarItem("b:$key")
    data class DividerItem(val netId: String) : SidebarItem("d:$netId")
}

/**
 * A tab-completion in progress, so a second Tab cycles to the next match rather than
 * completing the word the first one produced.
 *
 * [text] and [cursor] are what the last completion left in the field: the cycle is only
 * continued when the field still holds exactly that, so any edit in between starts over.
 */
internal data class NickCycle(
    val start: Int,
    val hadAt: Boolean,
    val matches: List<String>,
    val index: Int,
    val text: String,
    val cursor: Int,
)

/**
 * What's being typed after an @ that starts a mention at the end of [text], for the nick hints:
 * null when there's none, as for an @ inside a word, such as an email address's, or once a space
 * follows it.
 */
internal fun mentionQuery(text: String): String? {
    val atIdx = text.lastIndexOf('@')
    if (atIdx < 0) return null
    if (atIdx > 0 && text[atIdx - 1].let { it.isLetterOrDigit() || it in "._+-" }) return null
    val token = text.substring(atIdx + 1)
    return if (token.isNotEmpty() && !token.contains(' ')) token else null
}

/**
 * The word being typed after a : at the end of [text], for the emoji hints, as in ":thumbs": null
 * unless the : starts the text or follows a space, so a time (12:30), a link (https://) or a
 * nick: isn't taken for one, and unless two letters or more follow it, so :D and :P stay smileys.
 */
internal fun emojiQuery(text: String): String? {
    val colon = text.lastIndexOf(':')
    if (colon < 0 || (colon > 0 && !text[colon - 1].isWhitespace())) return null
    val token = text.substring(colon + 1)
    return token.takeIf { t -> t.length >= 2 && t.all { it.isLetterOrDigit() || it == '_' || it == '-' } }
}

/** The name in a ":name:" just closed at the end of [text], as "thumbs_up" in "nice :thumbs_up:", else null. */
internal fun closedEmojiName(text: String): String? =
    text.takeIf { it.endsWith(':') }?.let { emojiQuery(it.dropLast(1)) }

/**
 * Tab completion of the word before [cursor] in [text] against [nicks], for anyone with a
 * physical keyboard: the first match, alphabetically, or while [previous] is still what the field
 * holds, the next one ([backwards], the one before). A nick at the start of the line gets ": "
 * after it, elsewhere a space; an @ before the word is kept. Null when there's nothing to complete.
 */
internal fun completeNickIn(
    text: String,
    cursor: Int,
    collapsed: Boolean,
    nicks: List<String>,
    previous: NickCycle?,
    backwards: Boolean,
): NickCycle? {
    if (nicks.isEmpty()) return null
    // Only while the field still holds exactly what the last completion left, so an edit in
    // between starts a fresh completion rather than cycling matches for a word no longer there.
    val cycle = previous?.takeIf { text == it.text && cursor == it.cursor && collapsed }
    val start: Int
    val hadAt: Boolean
    val matches: List<String>
    val index: Int
    if (cycle != null) {
        start = cycle.start
        hadAt = cycle.hadAt
        matches = cycle.matches
        index = if (backwards) (cycle.index - 1 + matches.size) % matches.size else (cycle.index + 1) % matches.size
    } else {
        if (!collapsed) return null
        var wordStart = cursor
        while (wordStart > 0 && !text[wordStart - 1].isWhitespace()) wordStart--
        val word = text.substring(wordStart, cursor)
        if (word.isEmpty()) return null
        hadAt = word.startsWith("@")
        val prefix = if (hadAt) word.substring(1) else word
        if (prefix.isEmpty()) return null
        matches = nicks
            .map { it.withoutNickPrefix() }
            .filter { it.startsWith(prefix, ignoreCase = true) }
            .distinct()
            .sortedBy { it.lowercase() }
        if (matches.isEmpty()) return null
        start = wordStart
        index = 0
    }
    val nick = matches[index]
    val suffix = if (start == 0) ": " else " "
    val replacement = (if (hadAt) "@" else "") + nick + suffix
    val newText = text.substring(0, start) + replacement + text.substring(cursor)
    return NickCycle(start, hadAt, matches, index, newText, start + replacement.length)
}

/** Drag handle for sidebar network rows. Long-press to start drag.
 *  onDrag receives the CUMULATIVE y offset from the drag start position. */
@Composable
internal fun SidebarDragHandle(
    onStart: () -> Unit,
    onDrag: (totalOffsetY: Float) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit = onEnd,
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {},
    /** To the first or last place in its group, offered when that's more than one step away. */
    onMoveToTop: (() -> Unit)? = null,
    onMoveToBottom: (() -> Unit)? = null,
    /** The network it moves, so each handle is named for it rather than all "Drag to reorder". */
    name: String = "",
) {
    // The gesture block is set up once and then outlives every recomposition, so it
    // reads the callbacks through state rather than capturing the first ones it saw,
    // which would leave a drag acting on the network order as it was at first draw.
    val start by rememberUpdatedState(onStart)
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    val cancel by rememberUpdatedState(onCancel)
    val moveUpLabel = stringResource(R.string.networks_move_up)
    val moveDownLabel = stringResource(R.string.networks_move_down)
    val moveTopLabel = stringResource(R.string.networks_move_top)
    val moveBottomLabel = stringResource(R.string.networks_move_bottom)
    val handleLabel = if (name.isBlank()) stringResource(R.string.chat_drag_reorder) else stringResource(R.string.reorder_named, name)
    Box(
        modifier = Modifier
            .size(24.dp)
            .dpadReorder(onMoveUp = onMoveUp, onMoveDown = onMoveDown)
            // Screen readers can't drag, so the same moves are offered as actions.
            .semantics {
                contentDescription = handleLabel
                customActions = listOfNotNull(
                    onMoveToTop?.let { top -> CustomAccessibilityAction(moveTopLabel) { top(); true } },
                    CustomAccessibilityAction(moveUpLabel) { onMoveUp(); true },
                    CustomAccessibilityAction(moveDownLabel) { onMoveDown(); true },
                    onMoveToBottom?.let { bottom -> CustomAccessibilityAction(moveBottomLabel) { bottom(); true } },
                )
            }
            .pointerInput(Unit) {
                var accumulated = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = { accumulated = 0f; start() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumulated += dragAmount.y
                        drag(accumulated)
                    },
                    onDragEnd = { end() },
                    onDragCancel = { cancel() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.DragHandle,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            // Full strength: at half, it's about 2.3:1 on the light theme, too faint to find.
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Quoted preview above a message with a reply tag. The parent is found through [msgStrToDisplayIdx]
 * and [msgIdToText]. [canScroll] is true when the parent is loaded, making the quote tappable;
 * otherwise it is shown as a non-tappable placeholder.
 */
@Composable
internal fun ReplyQuote(
    replyToMsgId: String,
    msgIdToText: Map<String, Pair<String?, String>>,
    canScroll: Boolean,
    onTap: () -> Unit,
    onFetch: (() -> Unit)? = null,
) {
    val entry = msgIdToText[replyToMsgId]  // O(1)
    // Shown cut to a line's worth, with "…" where it's cut; read in full.
    val quoted = entry?.let { stripIrcFormatting(it.second) }.orEmpty()
    val shortQuote = shortened(quoted, REPLY_QUOTE_CHARS)
    val label = when {
        entry == null          -> "↩ " + stringResource(R.string.chat_reply_not_loaded)
        entry.first != null    -> "↩ ${entry.first}: $shortQuote"
        else                   -> "↩ $shortQuote"
    }
    // Read without the arrow, as "In reply to alice: hi", and its tap named.
    val spoken = when {
        entry == null          -> stringResource(R.string.chat_in_reply_to, stringResource(R.string.chat_reply_not_loaded))
        entry.first != null    -> stringResource(R.string.chat_in_reply_to_from, entry.first!!, quoted)
        else                   -> stringResource(R.string.chat_in_reply_to, quoted)
    }
    val goLabel = stringResource(R.string.chat_go_to_original)
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            // Full width already; 32dp tall makes it a fair target too.
            .heightIn(min = smallRowHeight())
            .focusHighlight(RoundedCornerShape(4.dp))
            // Jumps to the original, or fetches it when outside the loaded window.
            .clickable(
                enabled = canScroll || (entry == null && onFetch != null),
                onClickLabel = goLabel,
                onClick = if (canScroll) onTap else (onFetch ?: {}),
            )
            .semantics { contentDescription = spoken }
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                RoundedCornerShape(4.dp)
            )
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
/**
 * Top-of-scrollback row offering the next page of stored history.
 *
 * Shown only for buffers whose server has chathistory and hasn't reported itself out of
 * older messages.
 */
@Composable
internal fun LoadOlderHistoryRow(
    loading: Boolean,
    onLoad: () -> Unit,
) {
    // One button throughout, rather than a button swapped for a spinner, so the screen
    // reader's focus stays put; it says "Loading" and then that the messages arrived.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Focus stays put while it loads; it says "Loading" and then that the messages arrived.
        KitButton(
            label = stringResource(R.string.chat_history_load_older),
            onClick = onLoad,
            style = ButtonStyle.TEXT,
            textStyle = MaterialTheme.typography.labelSmall,
            loading = loading,
            loadingLabel = stringResource(R.string.chat_history_loading),
            doneLabel = stringResource(R.string.chat_history_loaded),
        )
    }
}

/**
 * Horizontal divider shown above the first unread message in a buffer.
 * Driven by the server's draft/read-marker or soju.im/read timestamp.
 * Also integrated into the app.
 */
@Composable
internal fun UnreadSeparator(count: Int = 0) {
    // A heading saying how many, so heading navigation jumps straight to the unread messages.
    val spoken = if (count > 0) pluralStringResource(R.plurals.chat_unread_count, count, count)
        else stringResource(R.string.chat_unread_divider).trim()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { heading(); contentDescription = spoken }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
            thickness = 1.dp
        )
        Text(
            text = stringResource(R.string.chat_unread_divider),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
            thickness = 1.dp
        )
    }
}

/**
 * A heading for the day the messages below were sent: Today, Yesterday, or the date. Heading
 * navigation then moves through the backlog a day at a time.
 */
@Composable
internal fun DayHeader(timeMs: Long, irssi: Boolean = false, stamp: String = "") {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val label = when {
        // As irssi writes it, "Day changed to 30 Nov 2026", in this language's words.
        irssi -> stamp + stringResource(R.string.chat_day_changed, java.time.Instant.ofEpochMilli(timeMs).atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.getDefault())))
        android.text.format.DateUtils.isToday(timeMs) -> stringResource(R.string.chat_day_today)
        android.text.format.DateUtils.isToday(timeMs + android.text.format.DateUtils.DAY_IN_MILLIS) -> stringResource(R.string.chat_day_yesterday)
        else -> android.text.format.DateUtils.formatDateTime(
            ctx, timeMs,
            android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY or android.text.format.DateUtils.FORMAT_SHOW_DATE,
        )
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .semantics { heading() },
    )
}

/**
 * Joins, parts and quits in a row, as one line such as "3 joined, 1 left". Activating it shows
 * each line.
 */
@Composable
internal fun PresenceSummary(msgs: List<fail.terrible.dev.heidrun.UiMessage>, onShow: () -> Unit) {
    val joined = msgs.count { it.presence == fail.terrible.dev.heidrun.Presence.JOIN }
    val left = msgs.count { it.presence == fail.terrible.dev.heidrun.Presence.PART }
    val quit = msgs.count { it.presence == fail.terrible.dev.heidrun.Presence.QUIT }
    val summary = listOfNotNull(
        joined.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.presence_joined, it, it) },
        left.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.presence_left, it, it) },
        quit.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.presence_quit, it, it) },
    ).joinToString(", ")
    Text(
        text = summary,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = smallRowHeight())
            .focusHighlight(RoundedCornerShape(4.dp))
            .clickable(onClickLabel = stringResource(R.string.presence_show), onClick = onShow)
            .padding(vertical = 4.dp),
    )
}

/** What an unread badge counts, in words, since only its colour marks mentions. */
@Composable
internal fun unreadDescription(unread: Int, mentions: Int): String = listOfNotNull(
    if (unread > 0) pluralStringResource(R.plurals.chat_unread_count, unread, unread) else null,
    if (mentions > 0) pluralStringResource(R.plurals.chat_mention_count, mentions, mentions) else null,
).joinToString(", ")

/** A network's connection state, in words, for the dot that shows it by colour. */
@Composable
internal fun connectionDescription(connected: Boolean, connecting: Boolean): String = stringResource(
    when {
        connected -> R.string.vm_status_connected
        connecting -> R.string.vm_status_connecting
        else -> R.string.vm_status_disconnected
    }
)

/** The word for a nick's channel mode prefix (~ & @ % +), or null for none. */
@Composable
internal fun nickModeName(prefix: Char?): String? = when (prefix) {
    '~' -> stringResource(R.string.nick_mode_owner)
    '&' -> stringResource(R.string.nick_mode_admin)
    '@' -> stringResource(R.string.nick_mode_op)
    '%' -> stringResource(R.string.nick_mode_halfop)
    '+' -> stringResource(R.string.nick_mode_voice)
    else -> null
}

/**
 * A network's connection as a dot that differs in shape as well as [color], so it can be told
 * without colour: filled when connected, a ring while connecting, a small square when not.
 * Read as [spoken].
 */
@Composable
internal fun ConnectionDot(connected: Boolean, connecting: Boolean, color: androidx.compose.ui.graphics.Color, spoken: String) {
    val m = Modifier.semantics { contentDescription = spoken }
    when {
        connected -> Box(m.size(8.dp).clip(CircleShape).background(color))
        connecting -> Box(m.size(8.dp).border(2.dp, color, CircleShape))
        else -> Box(m.size(7.dp).clip(RoundedCornerShape(1.dp)).background(color))
    }
}

/** How much of a replied-to message a reply shows before "…"; the whole of it is read. */
internal const val REPLY_QUOTE_CHARS = 80

/** [text] cut to [max] characters with "…" where it's cut, so a cut never looks like the end. */
internal fun shortened(text: String, max: Int): String =
    if (text.length <= max) text else text.take(max).trimEnd() + "…"
