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

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import fail.terrible.dev.heidrun.loadMessageContext
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SpeechExtra
import fail.terrible.dev.heidrun.UiMessage
import fail.terrible.dev.heidrun.shownTimeMs
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.stripIrcFormatting
import fail.terrible.dev.heidrun.timePattern
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.runtime.snapshots.SnapshotStateList
import fail.terrible.dev.heidrun.UiBuffer
import androidx.compose.animation.core.AnimationVector1D
import fail.terrible.dev.heidrun.FindOverlay
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.announcedWhenSettled
import fail.terrible.dev.heidrun.ui.kit.copyText
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

/** The conversation's messages: topic bar, message list, jump buttons and copy bar. Moved from ChatScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatMessagesPane(
    modifier: Modifier = Modifier,
    /** Where the list is, in the window, as it's laid out. */
    onListPlaced: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    a11yFocusKey: Any?,
    onA11yFocusKeyChange: (Any?) -> Unit,
    announceCopied: () -> Unit,
    artFontFamily: FontFamily,
    artShownAsText: SnapshotStateList<Long>,
    baseNick: (String) -> String,
    buf: UiBuffer?,
    canTopic: Boolean,
    chatItemGap: androidx.compose.ui.unit.Dp,
    chatTextStyle: androidx.compose.ui.text.TextStyle,
    clipboard: androidx.compose.ui.platform.Clipboard,
    copyRangeMode: Boolean,
    onCopyRangeModeChange: (Boolean) -> Unit,
    onCustomReactionForChange: (String?) -> Unit,
    onDisplayIdxToMsgIdHoistedChange: (Map<Int, Long>) -> Unit,
    displayNick: (String) -> String,
    findOverlay: fail.terrible.dev.heidrun.FindOverlay?,
    firstUnreadIndex: Int,
    flickerAlpha: Animatable<Float, AnimationVector1D>,
    flickerMsgId: Long?,
    focusManager: androidx.compose.ui.focus.FocusManager,
    hasReachedUnread: Boolean,
    hasReactionSupport: Boolean,
    /** Ask to delete the message with this msgid, or null where the server can't. */
    onDeleteMessage: ((String) -> Unit)?,
    historyBackfillAvailable: Boolean,
    isAtBottom: Boolean,
    isChannel: Boolean,
    jumpToFirstUnread: () -> Boolean,
    keyboardController: androidx.compose.ui.platform.SoftwareKeyboardController?,
    linkStyle: SpanStyle,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onLongPressedMessageChange: (UiMessage?) -> Unit,
    messageSpeech: Function1<UiMessage, String>?,
    messages: List<UiMessage>,
    metadataDisplayNames: Map<String, String>,
    msgIdToDisplayIdxHoisted: Map<Long, Int>,
    onMsgIdToDisplayIdxHoistedChange: (Map<Long, Int>) -> Unit,
    msgIdToTextHoisted: Map<String, Pair<String?, String>>,
    onMsgIdToTextHoistedChange: (Map<String, Pair<String?, String>>) -> Unit,
    msgStrToDisplayIdxHoisted: Map<String, Int>,
    onMsgStrToDisplayIdxHoistedChange: (Map<String, Int>) -> Unit,
    myNick: String,
    nickColor: (String) -> Color,
    onAnnotationClick: (String, String) -> Unit,
    onCloseFindOverlay: () -> Unit,
    onFindNavigate: (Int) -> Unit,
    onLoadOlderHistory: (String) -> Unit,
    onMarkRead: (String) -> Unit,
    peerReadAtMs: Long?,
    onPendingReplyChange: (UiMessage?) -> Unit,
    presenceShown: SnapshotStateList<Long>,
    onReactionDetailsChange: (ReactionDetailsTarget?) -> Unit,
    reversedMessages: List<UiMessage>,
    showUnreadSeparator: Boolean,
    scope: kotlinx.coroutines.CoroutineScope,
    selBufName: String,
    selNetUnproxied: Boolean,
    selected: String,
    selectedBufferHistoryLoading: Boolean,
    onShowTopicQuickEditChange: (Boolean) -> Unit,
    state: UiState,
    timeFmt: SimpleDateFormat,
    topic: String?,
    topicExpanded: Boolean,
    onTopicExpandedChange: (Boolean) -> Unit,
    topicHasOverflow: Boolean,
    onTopicHasOverflowChange: (Boolean) -> Unit,
    unreadScrollTarget: Int,
    onUnreadScrollTargetChange: (Int) -> Unit,
    onUserScrolledUpChange: (Boolean) -> Unit,
    viewModel: fail.terrible.dev.heidrun.IrcViewModel?,
    ui: ChatScreenState,
) {
    val copyCtx = androidx.compose.ui.platform.LocalContext.current
    var expandedMsgIds by ui::expandedMsgIds
    var selectedMsgIds by ui::selectedMsgIds
    Box(modifier.clipToBounds()) {
    Column(Modifier.fillMaxSize()) {
        if (state.settings.showTopicBar && isChannel && !topic.isNullOrBlank()) {
            Surface(
                tonalElevation = 1.dp,
                modifier = if (canTopic) Modifier.focusHighlight().combinedClickable(
                    // Named like the More/Less button it repeats, so the two read alike.
                    onClickLabel = stringResource(if (topicExpanded) R.string.chat_topic_less else R.string.chat_topic_more),
                    onClick = { onTopicExpandedChange(!topicExpanded) },
                    onLongClickLabel = stringResource(R.string.chat_cd_edit_topic),
                    onLongClick = { onShowTopicQuickEditChange(true) },
                ) else Modifier
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 30.dp)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IrcLinkifiedText(
                        text = topic,
                        mircColorsEnabled = state.settings.mircColorsEnabled,
                        ansiColorsEnabled = state.settings.ansiColorsEnabled,
                        linkStyle = linkStyle,
                        onAnnotationClick = onAnnotationClick,
                        maxLines = if (topicExpanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                        onTextLayout = { onTopicHasOverflowChange(it.hasVisualOverflow) },
                    )
                    val showToggle = topicExpanded || topicHasOverflow
                    if (showToggle) {
                        Spacer(Modifier.width(8.dp))
                        KitButton(
                            label = stringResource(if (topicExpanded) R.string.chat_topic_less else R.string.chat_topic_more),
                            onClick = { onTopicExpandedChange(!topicExpanded) },
                            modifier = Modifier.semantics { if (topicExpanded) collapse { onTopicExpandedChange(false); true } else expand { onTopicExpandedChange(true); true } },
                            style = ButtonStyle.TEXT,
                            compact = true,
                        )
                    }
                    if (canTopic) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier
                                .size(16.dp)
                                .alpha(0.5f),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            HorizontalDivider()
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                // Tap anywhere in the chat to close the soft keyboard.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        var dragged = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!dragged &&
                                change.positionChange().getDistance() > viewConfiguration.touchSlop
                            ) dragged = true
                            if (!change.pressed) break
                        }
                        if (!dragged) {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        }
                    }
                }
        ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // Compute a single shared font size for all MOTD lines so that every line
            // renders at the same size. ASCII art depends on all columns being equal-width —
            // if each line were sized independently, short lines would be large and long
            // lines small, breaking the grid alignment.
            val motdAvailableWidthPx = constraints.maxWidth.toFloat() - with(LocalDensity.current) { 16.dp.toPx() } // subtract 8.dp padding each side
            val motdStyle = chatTextStyle.copy(
                lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
                fontFamily = artFontFamily,
                letterSpacing = 0.sp,
            )
            val motdLines = remember(messages, selBufName) {
                if (selBufName == "*server*") messages.filter { it.isMotd }.map { it.text }
                else emptyList()
            }
            val motdFontSizeSp = rememberMotdFontSizeSp(
                motdLines = motdLines,
                style = motdStyle,
                availableWidthPx = motdAvailableWidthPx,
            )

            // Build display items: each art block becomes a single LazyColumn item
            // (all its lines in one Column) so there are zero inter-line gaps. Each block
            // gets the largest size at which its widest line fits, cached per block.
            val rawDisplayItems = rememberDisplayItems(
                reversedMessages = reversedMessages,
                availableWidthPx = motdAvailableWidthPx,
                style = motdStyle,
                artDetectionEnabled = state.settings.artDetectionEnabled,
                shownAsText = remember(artShownAsText) { artShownAsText.toSet() },
            )
            // Final guard: drop any item whose key duplicates an earlier one. This
            // should already be impossible (UiMessage ids are AtomicLong-generated and
            // keys are type-tagged) but Compose throws an unrecoverable
            // IllegalArgumentException from inside its measure pass if a duplicate
            // ever slips through, so a one-line .distinctBy in front of it is much
            // cheaper than a crash. List traversal here is O(n) and runs only when
            // displayItems changes (i.e. once per buffer mutation), not per frame.
            val groupPresence = state.settings.groupPresence
            val presenceShownSet = remember(presenceShown) { presenceShown.toSet() }
            val displayItems = remember(rawDisplayItems, groupPresence, presenceShownSet) {
                (if (groupPresence) foldPresence(rawDisplayItems, presenceShownSet) else rawDisplayItems)
                    .distinctBy { it.key }
            }
            // Map message ID → display item index for unread separator placement
            // and highlight scrolling. Also synced to msgIdToDisplayIdxHoisted so
            // resolveAnchor() (which lives outside BoxWithConstraints) can use it.
            val msgIdToDisplayIdx = remember(displayItems) {
                val map = HashMap<Long, Int>(displayItems.size * 2)
                for ((i, item) in displayItems.withIndex()) {
                    for (m in item.messages()) map[m.id] = i
                }
                map
            }
            // IRCv3 msgid (String) → display index for O(1) reply-quote scroll.
            // Built alongside the Long-keyed map so both stay in sync.
            val msgStrToDisplayIdx = remember(displayItems) {
                val map = HashMap<String, Int>(displayItems.size * 2)
                for ((i, item) in displayItems.withIndex()) {
                    for (m in item.messages()) m.msgId?.let { map[it] = i }
                }
                map
            }
            // IRCv3 msgid String → (from, text) for O(1) reply-quote label rendering.
            val msgIdToText = remember(displayItems) {
                val map = HashMap<String, Pair<String?, String>>(displayItems.size * 2)
                for (item in displayItems) {
                    for (m in item.messages()) m.msgId?.let { map[it] = m.from to m.text }
                }
                map
            }
            // Keep both maps in sync whenever displayItems changes so the
            // highlight LaunchedEffect always resolves anchors to the correct index.
            LaunchedEffect(msgIdToDisplayIdx) {
                onMsgIdToDisplayIdxHoistedChange(msgIdToDisplayIdx)
                onDisplayIdxToMsgIdHoistedChange(msgIdToDisplayIdx.entries
                    .associateTo(HashMap(msgIdToDisplayIdx.size)) { (id, idx) -> idx to id })
                onMsgStrToDisplayIdxHoistedChange(msgStrToDisplayIdx)
                onMsgIdToTextHoistedChange(msgIdToText)
            }
            val (unreadDisplayIdx, unreadTarget) = unreadPlaces(firstUnreadIndex, showUnreadSeparator, reversedMessages, msgIdToDisplayIdx)

            // Keep the hoisted state in sync so the FAB outside BoxWithConstraints
            // always knows the current display-item index of the first unread message.
            // firstUnreadIndex >= 0 means there are unread messages; show button even
            // when the user hasn't scrolled up yet (that's exactly when they need it).
            // Written after composition, not during it: a state written while composing is a
            // backwards write that recomposes again.
            LaunchedEffect(unreadTarget) { onUnreadScrollTargetChange(unreadTarget) }

        // SelectionContainer is deliberately not used: around a LazyColumn it throws when items
        // are recycled mid-drag. Copying goes through the long-press sheet (one message) and
        // copy-range mode (several).
        LazyColumn(
            state = listState,
            reverseLayout = true,
            modifier = Modifier
                // How many items, so the screen reader can say where in the backlog it is.
                .semantics { collectionInfo = CollectionInfo(rowCount = displayItems.size, columnCount = 1) }
                .onGloballyPositioned { onListPlaced(it.boundsInWindow()) }
                .padding(8.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp)
        ) {
                itemsIndexed(items = displayItems, key = { _, item -> item.key }) { displayIdx, item ->
                CompositionLocalProvider(
                    // "37 of 400", unless Also read with each message leaves it out.
                    LocalListPosition provides (if (SpeechExtra.POSITION !in state.settings.speechExtras) null else ListPosition(displayItems.size - 1 - displayIdx, displayItems.size)),
                    LocalMessageSpeech provides messageSpeech,
                    LocalSpeechExtras provides state.settings.speechExtras,
                ) {
                    // One Column, so the heading and unread line stay above the message: a
                    // reverseLayout list reverses the order of an item's separate children.
                    Column {
                    // A day heading where the day changes from the message before (older).
                    val itemTime = item.firstTimeMs()
                    val olderTime = displayItems.getOrNull(displayIdx + 1)?.firstTimeMs()
                    if (itemTime != null && (olderTime == null || !sameDay(itemTime, olderTime)) &&
                        state.settings.dayChange != fail.terrible.dev.heidrun.DayChange.OFF) {
                        // irssi's line has the time in front as the chat shows it, as irssi prints it.
                        val irssi = state.settings.dayChange == fail.terrible.dev.heidrun.DayChange.IRSSI
                        val stamp = if (irssi && state.settings.showTimestamps) {
                            val style = state.settings.timestampStyle
                            val midnight = java.time.Instant.ofEpochMilli(itemTime).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                                .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                            "${style.open}${timeFmt.format(Date(midnight))}${style.close} "
                        } else ""
                        DayHeader(itemTime, irssi = irssi, stamp = stamp)
                    }
                    if (displayIdx == unreadDisplayIdx) {
                        UnreadSeparator(buf?.unread ?: 0)
                    }

                    when (item) {

                    // ── Art block ─────────────────────────────────────────────────────────
                    // All lines of the block are rendered in one Column, so there are
                    // zero inter-line gaps — no LazyColumn item boundaries, no font-metric
                    // padding between rows.  Nick badges overlay each sender's first line.
                    is DisplayItem.Art -> {
                        // Strip IRC colour/style codes so the clipboard receives clean text.
                        // Art blocks render without a per-line nick prefix (the attribution
                        // row at the top handles that), so the copy should match what the
                        // user sees — plain art text only, no embedded "<nick>" labels.
                        val blockText = item.msgs.joinToString("\n") { stripIrcFormatting(it.text) }
                        // Collect the unique senders for the attribution line.
                        // Preserve encounter order so the list reads chronologically.
                        val senders = item.msgs.mapNotNull { it.from }
                            .distinct()
                        val copyLabel = stringResource(R.string.copy)
                        val copyBlock = {
                            copyText(copyCtx, blockText, confirmation = null)
                            announceCopied()
                        }
                        androidx.compose.foundation.layout.Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds()
                                .focusHighlight()
                                // A screen reader's double-tap copies too, where a sighted
                                // tap does nothing. Being outer, this wins over the click below.
                                .semantics { onClick(label = copyLabel) { copyBlock(); true } }
                                .combinedClickable(
                                    onClick = {},
                                    onLongClickLabel = copyLabel,
                                    onLongClick = { copyBlock() }
                                )
                        ) {
                            // Single attribution row above the block: "▸ bort  brot  boat  snot"
                            // One line, zero height impact on the art itself.
                            // Attribution row: who posted the block, and a way to read it as
                            // ordinary lines when it isn't really art.
                            var artZoom by remember(item.key) { mutableFloatStateOf(1f) }
                            val zoomInLabel = stringResource(R.string.art_zoom_in)
                            val zoomOutLabel = stringResource(R.string.art_zoom_out)
                            val zoomResetLabel = stringResource(R.string.art_zoom_reset)
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "▸",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        // Only marks the row; read aloud it's "right-pointing triangle".
                                        modifier = Modifier.clearAndSetSemantics {},
                                    )
                                    for (sender in senders) {
                                        Text(
                                            text = sender,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (state.settings.colorizeNicks)
                                                nickColor(sender)
                                            else
                                                MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                // Zoom without a pinch, for one finger or a stylus; the same as the actions.
                                for ((symbol, label, zoomIn) in listOf(Triple("−", zoomOutLabel, false), Triple("+", zoomInLabel, true))) {
                                    val can = if (zoomIn) artZoom < 4f else artZoom > 1f
                                    Text(
                                        text = symbol,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (can) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(4.dp))
                                            .focusHighlight(RoundedCornerShape(4.dp))
                                            .clickable(role = Role.Button) {
                                                artZoom = if (zoomIn) (artZoom * 1.5f).coerceAtMost(4f) else (artZoom / 1.5f).coerceAtLeast(1f)
                                            }
                                            .semantics { contentDescription = label }
                                            .padding(horizontal = 6.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.chat_art_show_as_text),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .focusHighlight(RoundedCornerShape(4.dp))
                                        .clickable(role = Role.Button) { artShownAsText.add(item.msgs.first().id) }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            // Art lines: tightly packed, no gaps between rows. A block too wide
                            // for the pane at the minimum size scrolls sideways as one piece,
                            // with a fade on whichever edge has more to see.
                            val artScroll = rememberScrollState()
                            // Pinch with two fingers to zoom, up to 4x; one finger still scrolls
                            // the chat. Zoom in and out are also actions, for switch users.
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .pointerInput(item.key) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false)
                                            do {
                                                val event = awaitPointerEvent()
                                                if (event.changes.count { it.pressed } >= 2) {
                                                    artZoom = (artZoom * event.calculateZoom()).coerceIn(1f, 4f)
                                                    event.changes.forEach { it.consume() }
                                                }
                                            } while (event.changes.any { it.pressed })
                                        }
                                    }
                                    .semantics {
                                        customActions = listOfNotNull(
                                            if (artZoom < 4f) CustomAccessibilityAction(zoomInLabel) { artZoom = (artZoom * 1.5f).coerceAtMost(4f); true } else null,
                                            if (artZoom > 1f) CustomAccessibilityAction(zoomOutLabel) { artZoom = (artZoom / 1.5f).coerceAtLeast(1f); true } else null,
                                            if (artZoom > 1f) CustomAccessibilityAction(zoomResetLabel) { artZoom = 1f; true } else null,
                                        )
                                    }
                            ) {
                                androidx.compose.foundation.layout.Column(
                                    modifier = if (item.overflows || artZoom > 1f) Modifier.horizontalScroll(artScroll) else Modifier
                                ) {
                                    for (msg in item.msgs) {
                                        MotdLine(
                                            text = msg.text,
                                            fontSizeSp = item.fontSizeSp * artZoom,
                                            style = motdStyle,
                                            mircColorsEnabled = state.settings.mircColorsEnabled,
                                            ansiColorsEnabled = state.settings.ansiColorsEnabled,
                                            linkStyle = linkStyle,
                                            onAnnotationClick = onAnnotationClick,
                                        )
                                    }
                                }
                                if (item.overflows || artZoom > 1f) {
                                    val edge = MaterialTheme.colorScheme.background
                                    if (artScroll.canScrollForward) {
                                        Box(
                                            Modifier
                                                .matchParentSize()
                                                .wrapContentWidth(Alignment.End)
                                                .width(28.dp)
                                                .background(Brush.horizontalGradient(listOf(Color.Transparent, edge)))
                                        )
                                    }
                                    if (artScroll.canScrollBackward) {
                                        Box(
                                            Modifier
                                                .matchParentSize()
                                                .wrapContentWidth(Alignment.Start)
                                                .width(28.dp)
                                                .background(Brush.horizontalGradient(listOf(edge, Color.Transparent)))
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }

                    // ── Joins, parts and quits, folded ───────────────────────────────────
                    is DisplayItem.Presence -> {
                        PresenceSummary(item.msgs) { presenceShown.add(item.msgs.first().id) }
                    }

                    // ── Normal / single message ───────────────────────────────────────────
                    is DisplayItem.Single -> {
                    val m = item.msg
                    val ts =
                        if (state.settings.showTimestamps) {
                            val style = state.settings.timestampStyle
                            "${style.open}${timeFmt.format(Date(m.shownTimeMs(state.settings.showServerTime)))}${style.close} "
                        } else ""
                    // The per-scheme encryption badge is now rendered inside
                    // SingleMessageItem as a Material icon (InlineTextContent) from
                    // m.encryption, so nothing scheme-specific is baked into `ts` here.
                    // The same time as the line before, as shown: kept in place but not drawn, so the
                    // lines stay lined up. What's read is the line's own speech, so it's unchanged.
                    val sameTimeAsBefore = ts.isNotEmpty() && state.settings.timeOnlyWhenChanged &&
                        (displayItems.getOrNull(displayIdx + 1) as? DisplayItem.Single)?.msg?.let { older ->
                            sameDay(older.shownTimeMs(state.settings.showServerTime), m.shownTimeMs(state.settings.showServerTime)) &&
                                timeFmt.format(Date(older.shownTimeMs(state.settings.showServerTime))) ==
                                timeFmt.format(Date(m.shownTimeMs(state.settings.showServerTime)))
                        } == true
                    val isFindMatch = findOverlay != null &&
                        (findOverlay.bufferKey == selected || findOverlay.bufferKey.startsWith("GLOBAL:")) &&
                        findOverlay.matchIds.contains(m.id)
                    val readByPeer = peerReadAtMs != null && !isChannel && m.timeMs <= peerReadAtMs &&
                        !m.failed && !m.pending && m.from != null && m.from.equals(myNick, ignoreCase = true)
                    SingleMessageItem(
                        m = m,
                        a11yFocus = a11yFocusKey != null &&
                            (a11yFocusKey == m.id || (m.msgId != null && a11yFocusKey == m.msgId)),
                        onJumpedToReply = { onA11yFocusKeyChange(it) },
                        readByPeer = readByPeer,
                        ts = ts,
                        nickStyle = state.settings.nickStyle,
                        timestampColor = if (sameTimeAsBefore) Color.Transparent else state.settings.timestampColorInt?.let { Color(it) },
                        isFlickering = flickerMsgId == m.id,
                        flickerAlpha = { flickerAlpha.value },
                        isFindMatch = isFindMatch,
                        isFindCurrent = isFindMatch &&
                            findOverlay.run { matchIds.getOrNull(currentIndex) } == m.id,
                        findHighlight = if (isFindMatch) findOverlay.query else null,
                        isSelectedForCopy = m.id in selectedMsgIds,
                        isExpanded = m.id in expandedMsgIds,
                        onToggleExpanded = {
                            expandedMsgIds = if (m.id in expandedMsgIds) {
                                expandedMsgIds - m.id
                            } else {
                                expandedMsgIds + m.id
                            }
                        },
                        copyRangeMode = copyRangeMode,
                        selBufName = selBufName,
                        inChannel = isChannel,
                        messages = messages,
                        reversedMessages = reversedMessages,
                        listState = listState,
                        msgIdToDisplayIdx = msgIdToDisplayIdxHoisted,
                        msgStrToDisplayIdx = msgStrToDisplayIdxHoisted,
                        onFetchReplyContext = viewModel?.let { vm ->
                            { parentId: String -> vm.loadMessageContext(selected, parentId) }
                        },
                        myNick = myNick,
                        // Without server support a chip only shows who reacted.
                        onToggleReaction = if (!hasReactionSupport) null else viewModel?.let { vm ->
                            { id: String, text: String, mine: Boolean ->
                                vm.sendReaction(id, text, remove = mine)
                            }
                        },
                        onAddReaction = if (hasReactionSupport) {
                            { id: String -> onCustomReactionForChange(id) }
                        } else null,
                        onShowReactions = { reaction -> onReactionDetailsChange(ReactionDetailsTarget(m.id, reaction)) },
                        msgIdToText = msgIdToTextHoisted,
                        scope = scope,
                        chatTextStyle = chatTextStyle,
                        itemGap = chatItemGap,
                        motdStyle = motdStyle,
                        motdFontSizeSp = motdFontSizeSp,
                        linkStyle = linkStyle,
                        // A nick's actions opened from this message give focus back to it.
                        onAnnotationClick = { tag, value ->
                            if (tag == ANN_NICK) ui.nickActionsFromMsg = m.id
                            onAnnotationClick(tag, value)
                        },
                        colorizeNicks = state.settings.colorizeNicks,
                        mircColorsEnabled = state.settings.mircColorsEnabled,
                        ansiColorsEnabled = state.settings.ansiColorsEnabled,
                        imagePreviewsEnabled = state.settings.imagePreviewsEnabled && selNetUnproxied,
                        foldLongMessages = state.settings.foldLongMessages,
                        imagePreviewsWifiOnly = state.settings.imagePreviewsWifiOnly,
                        linkPreviewsEnabled = state.settings.linkPreviewsEnabled && selNetUnproxied,
                        nickColor = nickColor,
                        displayNick = displayNick,
                        onToggleSelected = {
                            selectedMsgIds = if (m.id in selectedMsgIds)
                                selectedMsgIds - m.id else selectedMsgIds + m.id
                        },
                        onLongPress = { onLongPressedMessageChange(m) },
                        onSwipeReply = { onPendingReplyChange(m) },
                        onCopy = {
                            // As the message actions' Copy: "<nick> text", without formatting codes.
                            val plain = buildString {
                                if (m.from != null) append("<${m.from}> ")
                                append(stripIrcFormatting(m.text))
                            }
                            copyText(copyCtx, plain, confirmation = null)
                            announceCopied()
                        },
                        onDelete = m.msgId?.let { id -> onDeleteMessage?.let { delete -> { delete(id) } } },
                        // draft/metadata-2: shown after the nick, never instead of it.
                        // Suppressed when it merely repeats the nick.
                        displayName = m.from
                            ?.let { metadataDisplayNames[baseNick(it).lowercase()] }
                            ?.takeIf { !it.equals(baseNick(m.from), ignoreCase = true) },
                    )
                    } // end DisplayItem.Single

                    } // end when
                    } // end Column
                                    }
                }

                // Older-history control.
                if (historyBackfillAvailable) {
                    item(key = "history-load-older") {
                        LoadOlderHistoryRow(
                            loading = selectedBufferHistoryLoading,
                            onLoad = { onLoadOlderHistory(selected) },
                        )
                    }
                }
            }
        } // end BoxWithConstraints

        // Copy-range action bar
        if (copyRangeMode) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .zIndex(2f)
                    // Drawn over the top of the list but placed after it: read it first, so
                    // choosing messages starts here rather than after the whole backlog.
                    .semantics { isTraversalGroup = true; traversalIndex = -1f },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val selectionText = if (selectedMsgIds.isEmpty()) stringResource(R.string.chat_select_hint)
                               else stringResource(R.string.chat_selected_count, selectedMsgIds.size)
                    Text(
                        text = selectionText,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f).announcedWhenSettled(selectionText),
                    )
                    KitButton(
                        label = stringResource(R.string.copy),
                        onClick = {
                            // Buffer order, not timestamp order. Logs are placed as a
                            // block above the session whatever their dates, so sorting
                            // by time here handed back a different arrangement from the
                            // one on screen, with the two dividers swapped.
                            val toCopy = messages
                                .filter { it.id in selectedMsgIds }
                                .joinToString("\n") { msg ->
                                    buildString {
                                        if (msg.from != null) append("<${msg.from}> ")
                                        append(stripIrcFormatting(msg.text))
                                    }
                                }
                            if (toCopy.isNotBlank()) {
                                copyText(copyCtx, toCopy, confirmation = null)
                                announceCopied()
                            }
                            onCopyRangeModeChange(false)
                            selectedMsgIds = emptySet()
                        },
                        enabled = selectedMsgIds.isNotEmpty(),
                        style = ButtonStyle.TEXT,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    KitButton(
                        label = stringResource(R.string.cancel),
                        onClick = {
                            onCopyRangeModeChange(false)
                            selectedMsgIds = emptySet()
                        },
                        style = ButtonStyle.TEXT,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        // Jump-to-unread button: shown when there are unread messages and the user
        // hasn't already scrolled up to them. Stacked above the scroll-to-bottom FAB.
        if (unreadScrollTarget >= 0 && !hasReachedUnread) {
            val unreadCount = buf?.unread ?: 0
            // Find the timestamp of the oldest unread message for the "since HH:mm" label.
            val firstUnreadMsg = firstUnreadMessage(firstUnreadIndex, reversedMessages, unreadScrollTarget)
            val phone24 = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
            val sinceTime = firstUnreadMsg?.let { msg ->
                runCatching {
                    // In the chat's own time format.
                    fail.terrible.dev.heidrun.timeFormatter(state.settings.timePattern(phone24))
                        .format(java.util.Date(msg.shownTimeMs(state.settings.showServerTime)))
                }.getOrNull()
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = if (!isAtBottom) 56.dp else 8.dp)
                    .zIndex(1f)
                    .focusHighlight(CircleShape)
                    .clickable(
                        role = Role.Button,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true)
                    ) { jumpToFirstUnread() }
            ) {
                Row(
                    modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                    val countText = pluralStringResource(R.plurals.chat_unread_count, unreadCount, unreadCount)
                    Text(
                        text = when {
                            unreadCount <= 0 -> stringResource(R.string.chat_cd_jump_unread)
                            sinceTime != null -> stringResource(R.string.chat_unread_since, countText, sinceTime)
                            else -> countText
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        }

        // Scroll-to-bottom button: shown when user has scrolled up (not at tail).
        // Must be a direct child of the outer Box to use .align(Alignment.BottomEnd).
        if (!isAtBottom) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 8.dp)
                    .zIndex(1f)
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
                    .focusHighlight(CircleShape)
                    .clickable(
                        role = Role.Button,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false)
                    ) {
                        onMarkRead(selected)
                        onUserScrolledUpChange(false)
                        val landOn = messages.lastOrNull()?.id
                        scope.launch {
                            listState.scrollToItem(0)
                            onA11yFocusKeyChange(landOn)
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        // How far there is to go: the list is newest-first, so the items
                        // above the first one on screen are the newer ones.
                        contentDescription = remember(listState) { derivedStateOf { listState.firstVisibleItemIndex } }.value.let { newer ->
                            if (newer > 0) pluralStringResource(R.plurals.chat_cd_scroll_bottom_count, newer, newer)
                            else stringResource(R.string.chat_cd_scroll_bottom)
                        },
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
        } // end Box
    } // end inner Column

    // /find overlay pill floats over messages at bottom of MessagesPane Box
    val showFindPill = findOverlay != null &&
        (findOverlay.bufferKey == selected || findOverlay.bufferKey.startsWith("GLOBAL:"))
    if (showFindPill) {
        val matchCount = findOverlay.matchIds.size
        val cur = findOverlay.currentIndex
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp, start = 12.dp, end = 12.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceColorAtElevation(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (findOverlay.query.isBlank()) stringResource(R.string.find_your_mentions) else "\"${findOverlay.query}\"",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).widthIn(max = 180.dp),
                )
                Spacer(Modifier.width(6.dp))
                // Read as "Match 3 of 10", and announced as Next and Previous move it.
                val positionText = stringResource(R.string.find_position, cur + 1, matchCount)
                Text(
                    text = "${cur + 1} / $matchCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = positionText
                        liveRegion = LiveRegionMode.Polite
                    },
                )
                // Standard IconButton size: a 48dp touch target around the small arrow. Both
                // stay enabled while there are matches, so focus isn't lost from under the
                // keyboard or screen reader: past the first, older ones are looked for in the
                // kept history; past the last, it says so.
                IconButton(onClick = { onFindNavigate(-1) }, enabled = matchCount > 0,
                    modifier = Modifier.focusHighlight(CircleShape)) {
                    Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.find_previous_match),
                        modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onFindNavigate(1) }, enabled = matchCount > 0,
                    modifier = Modifier.focusHighlight(CircleShape)) {
                    Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.find_next_match),
                        modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onCloseFindOverlay, modifier = Modifier.focusHighlight(CircleShape)) {
                    Icon(Icons.Default.Close, stringResource(R.string.find_close), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
} // end outer Box
}

/**
 * Where the unread separator goes and where Jump to unread lands, as display indices, -1 for
 * none: [firstUnreadIndex] is the first unread message, oldest first, or -1. The separator is
 * drawn only with [showSeparator].
 */
/**
 * The first unread message, which Jump to unread lands on. Found from [firstUnreadIndex], not
 * [target]: that's a row on screen, and lines drawn together, such as grouped joins, share one.
 */
internal fun firstUnreadMessage(firstUnreadIndex: Int, reversedMessages: List<UiMessage>, target: Int): UiMessage? =
    if (target < 0 || firstUnreadIndex < 0) null else reversedMessages.getOrNull(reversedMessages.size - 1 - firstUnreadIndex)

/**
 * Whether the first unread message, at display row [target], is on screen or below it, so Jump
 * to unread has nowhere to go: the list is newest first, so it is once the top row shown,
 * [topVisible], reaches it.
 */
internal fun unreadOnScreen(target: Int, topVisible: Int): Boolean = target >= 0 && topVisible >= target

internal fun unreadPlaces(
    firstUnreadIndex: Int,
    showSeparator: Boolean,
    reversedMessages: List<UiMessage>,
    msgIdToDisplayIdx: Map<Long, Int>,
): Pair<Int, Int> {
    if (firstUnreadIndex < 0) return -1 to -1
    val r = reversedMessages.size - 1 - firstUnreadIndex
    val m = reversedMessages.getOrNull(r) ?: return -1 to -1
    // The jump goes there whether or not the separator shows: at the bottom, as a
    // conversation opens, is when it's needed.
    val target = msgIdToDisplayIdx[m.id] ?: r
    return (if (showSeparator) msgIdToDisplayIdx[m.id] ?: -1 else -1) to target
}
