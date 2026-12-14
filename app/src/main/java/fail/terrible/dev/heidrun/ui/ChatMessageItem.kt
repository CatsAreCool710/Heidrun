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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified
import fail.terrible.dev.heidrun.NickStyle
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SpeechExtra
import fail.terrible.dev.heidrun.UiMessage
import fail.terrible.dev.heidrun.encryptionPrefixRes
import fail.terrible.dev.heidrun.reactionsInWords
import fail.terrible.dev.heidrun.saidAround
import fail.terrible.dev.heidrun.withoutNickPrefix
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.isTvDevice
import fail.terrible.dev.heidrun.ui.kit.tvInitialFocus

/**
 * Renders one [UiMessage] in the chat list. A separate composable so Compose can skip it when its
 * parameters are unchanged; they are all primitives, stable data classes or lambdas. State changes
 * surface as callbacks, so it holds no state beyond the per-item [swipeOffsetX] animation.
 */
@Composable
internal fun SingleMessageItem(
    m: UiMessage,
    /** Our message has been read by the other person (read receipts). */
    readByPeer: Boolean = false,
    ts: String,
    /** Brackets drawn around the sender's nick. */
    nickStyle: NickStyle,
    /** Colour for the timestamp span, or null to use the message colour. */
    timestampColor: Color?,
    // Pre-computed booleans so the item doesn't capture find/flicker state objects.
    isFlickering: Boolean,
    /** The flash's strength, read while drawing, so only this row redraws as it fades. */
    flickerAlpha: () -> Float,
    isFindMatch: Boolean,
    isFindCurrent: Boolean,
    findHighlight: String?,
    isSelectedForCopy: Boolean,
    /** True when the user has tapped "show more" on this message. */
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    copyRangeMode: Boolean,
    selBufName: String,
    /** Whether the buffer is a channel, where +AGE isn't forward secret. */
    inChannel: Boolean = false,
    messages: List<UiMessage>,
    reversedMessages: List<UiMessage>,
    listState: LazyListState,
    msgIdToDisplayIdx: Map<Long, Int>,
    /** IRCv3 msgid (String) → display index — used for O(1) reply-quote scroll. */
    msgStrToDisplayIdx: Map<String, Int>,
    /** Fetch the messages around a reply's parent when it is older than the loaded window. */
    onFetchReplyContext: ((String) -> Unit)? = null,
    /** Our nick, so a reaction we are part of is drawn as ours. */
    myNick: String? = null,
    /** Add or remove our own reaction: msgid, reaction text, whether it is currently ours. */
    onToggleReaction: ((String, String, Boolean) -> Unit)? = null,
    /** Open the typed-reaction prompt for a message that already has reactions. */
    onAddReaction: ((String) -> Unit)? = null,
    /** Show who reacted, starting on the given reaction. */
    onShowReactions: ((String) -> Unit)? = null,
    /** IRCv3 msgid (String) → (from, text) — used for O(1) reply label rendering. */
    msgIdToText: Map<String, Pair<String?, String>>,
    scope: CoroutineScope,
    chatTextStyle: androidx.compose.ui.text.TextStyle,
    /** Space above this message, from the chat line spacing setting. 0.dp on Tight. */
    itemGap: androidx.compose.ui.unit.Dp = 0.dp,
    motdStyle: androidx.compose.ui.text.TextStyle,
    motdFontSizeSp: Float,
    linkStyle: SpanStyle,
    onAnnotationClick: (String, String) -> Unit,
    colorizeNicks: Boolean,
    mircColorsEnabled: Boolean,
    ansiColorsEnabled: Boolean,
    imagePreviewsEnabled: Boolean,
    /** Long messages show their first lines with Show more; the whole of each is always read. */
    foldLongMessages: Boolean = true,
    imagePreviewsWifiOnly: Boolean,
    /** Show the linked page's title under the message. */
    linkPreviewsEnabled: Boolean = false,
    nickColor: (String) -> Color,
    displayNick: (String) -> String,
    // Callbacks for state mutations that live in the parent.
    onToggleSelected: () -> Unit,
    onLongPress: () -> Unit,
    onSwipeReply: () -> Unit,
    /** Copy this message, offered to screen readers as an action. */
    onCopy: (() -> Unit)? = null,
    /** Ask to delete this message (message-redaction), or null where the server can't. */
    onDelete: (() -> Unit)? = null,
    /** Accept the Off-the-Record request this line says came, or null on any other line. */
    onAcceptOtr: (() -> Unit)? = null,
    /** True briefly after a jump lands here, to move the screen reader's focus to this message. */
    a11yFocus: Boolean = false,
    /** A reply quote's jump finished at the message with this msgid. */
    onJumpedToReply: (String) -> Unit = {},
    /**
     * draft/metadata-2 display-name for this message's sender, already sanitised,
     * or null when unset / identical to the nick. Rendered AFTER the real nick
     * rather than replacing it: a display name is attacker-chosen free text, so
     * substituting it for the nick would let anyone impersonate another user.
     */
    displayName: String? = null,
) {
    val fromNick = m.from
    // Local copy of ChatScreen's baseNick — strips IRC mode prefixes from a display nick.
    fun baseNick(display: String) = display.withoutNickPrefix()
    val swipeOffsetX = remember { Animatable(0f) }
    val canSwipeReply = fromNick != null && !m.isMotd
    val actionsLabel = stringResource(R.string.chat_message_actions)
    val replyLabel = fromNick?.let { stringResource(R.string.chat_reply_to, baseNick(it)) }
    val copyLabel = stringResource(R.string.copy)
    val reactLabel = stringResource(R.string.chat_react_custom)
    val deleteLabel = stringResource(R.string.chat_delete_message)
    val acceptOtrLabel = stringResource(R.string.chat_otr_accept)
    // React and delete name the message by its server msgid, so only messages with one offer them.
    val reactId = m.msgId?.takeIf { fromNick != null && !m.isMotd && onAddReaction != null }
    val canDelete = onDelete != null && m.msgId != null && fromNick != null && !m.isMotd
    val sendingLabel = stringResource(R.string.chat_sending)
    val notDeliveredLabel = stringResource(R.string.chat_not_delivered)
    val mentionLabel = stringResource(R.string.chat_mentions_you)
    val mentionColor = MaterialTheme.colorScheme.tertiary
    // Visual only: what a screen reader says comes from spokenText, without the shape.
    val markers = LocalNickMarkers.current
    // Every link and #channel in it, each an action, as each can be tapped in the line.
    val linkUrls = remember(m.text) { messageUrls(m.text).distinct().toList() }
    val linkLabels = linkUrls.map { stringResource(R.string.chat_open_link, it) }
    // A sighted user taps the nick or a #channel in the line; these are the same as actions.
    val nickActionsLabel = fromNick?.takeIf { !m.isMotd }?.let { stringResource(R.string.chat_user_options, baseNick(it)) }
    val channels = remember(m.text) { messageChannels(m.text).distinct().toList() }
    val channelLabels = channels.map { stringResource(R.string.chat_join_channel, it) }
    val findCurrentLabel = stringResource(R.string.chat_find_current)
    val listPosition = LocalListPosition.current
    val reduceMotion = LocalReduceMotion.current
    // The same words read-aloud uses, so swiping and listening agree (order, time, brackets).
    val spokenText = LocalMessageSpeech.current?.invoke(m)
    // What Also read with each message has said with it besides its line.
    val extras = LocalSpeechExtras.current
    // Its reactions, said with it, as Google Messages does: "Reactions: ❤, reacted by you, Cait".
    val reactionsSaid = if (SpeechExtra.REACTIONS in extras) reactionsInWords(androidx.compose.ui.platform.LocalResources.current, m.reactions, myNick) else null
    // After a jump lands here, focus comes here too: a FocusRequester for keyboards and remotes,
    // with the focused property below for screen readers on a touch screen, where a row can't
    // take input focus.
    val jumpFocus = remember { FocusRequester() }
    LaunchedEffect(a11yFocus) { if (a11yFocus) runCatching { jumpFocus.requestFocus() } }
    // For readable mIRC colours. A theme change rebuilds the whole tree, so it needn't be a key.
    val chatBackground = MaterialTheme.colorScheme.background

    // Encryption badge: a Material icon at the start of the line, as an InlineTextContent
    // placeholder so the line stays one Text node and selection, copy and link offsets are
    // unaffected.
    //   AGM  -> filled Lock    (AES-256-GCM, PSK)                primary tint
    //   AGE  -> filled Shield  (double ratchet in a query, group key in a channel) primary tint
    //   +OK  -> outlined Lock  (Blowfish/FiSH, legacy)           amber tint
    val encScheme = m.encryption
    // The badge's alternate text is what the screen reader says for it, in words, telling
    // the strong schemes from weak FiSH. Copying uses the plain message, not this.
    val encAlt = when (encScheme) {
        null -> ""
        else -> stringResource(encryptionPrefixRes(encScheme, inChannel))
    }
    // An open padlock marks a line someone sent unencrypted into an encrypted conversation.
    val plainAlt = if (m.unencrypted) stringResource(R.string.chat_not_encrypted_prefix) else ""
    val botInline: Map<String, InlineTextContent> = if (!m.fromBot) emptyMap() else mapOf(
        BOT_INLINE_ID to InlineTextContent(
            Placeholder(
                width = 1.3.em,
                height = 1.0.em,
                placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
            )
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_robot_2),
                contentDescription = null,
                tint = botLabelColour(),
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
            )
        }
    )

    val operInline: Map<String, InlineTextContent> = if (!m.fromOper) emptyMap() else mapOf(
        OPER_INLINE_ID to InlineTextContent(
            Placeholder(
                width = 1.0.em,
                height = 1.0.em,
                placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
            )
        ) {
            Text("\u2605", color = markerColour())
        }
    )

    val encInline: Map<String, InlineTextContent> = encScheme?.let { scheme ->
        mapOf(
            ENC_INLINE_ID to InlineTextContent(
                Placeholder(
                    width = 1.3.em,
                    height = 1.0.em,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                )
            ) {
                val (icon, tint) = when (scheme) {
                    fail.terrible.dev.heidrun.crypto.E2eScheme.AGM      ->
                        Icons.Filled.Lock to MaterialTheme.colorScheme.primary
                    fail.terrible.dev.heidrun.crypto.E2eScheme.AGE      ->
                        Icons.Filled.Shield to MaterialTheme.colorScheme.primary
                    fail.terrible.dev.heidrun.crypto.E2eScheme.BLOWFISH ->
                        Icons.Outlined.Lock to markerColour()
                    fail.terrible.dev.heidrun.crypto.E2eScheme.OTR      ->
                        Icons.Filled.Lock to MaterialTheme.colorScheme.primary
                }
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.fillMaxHeight().aspectRatio(1f),
                )
            }
        )
    } ?: emptyMap()

    // Read receipt: a double tick after our message. Its alternate text is what screen readers announce.
    val readLabel = stringResource(R.string.chat_status_read)
    val statusInline: Map<String, InlineTextContent> = if (!readByPeer) emptyMap() else mapOf(
        STATUS_INLINE_ID to InlineTextContent(
            Placeholder(
                width = 1.2.em,
                height = 1.0.em,
                placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
            )
        ) {
            Icon(
                imageVector = Icons.Filled.DoneAll,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
            )
        }
    )

    val plainInline: Map<String, InlineTextContent> = if (!m.unencrypted) emptyMap() else mapOf(
        PLAIN_INLINE_ID to InlineTextContent(
            Placeholder(
                width = 1.3.em,
                height = 1.0.em,
                placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
            )
        ) {
            Icon(
                imageVector = Icons.Outlined.LockOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
            )
        }
    )
    val inlineBadges = encInline + plainInline + operInline + botInline + statusInline

    // Collapse multiline messages to the first COLLAPSE_LINES and offer to expand.
    val bodyLineCount = remember(m.text) { m.text.count { it == '\n' } + 1 }
    val isTv = isTvDevice()
    val collapsible = foldLongMessages && m.multiline && bodyLineCount > COLLAPSE_LINES
    val hiddenLines = bodyLineCount - COLLAPSE_LINES
    val bodyText = remember(m.text, collapsible, isExpanded) {
        if (collapsible && !isExpanded) {
            m.text.lineSequence().take(COLLAPSE_LINES).joinToString("\n")
        } else {
            m.text
        }
    }

    androidx.compose.foundation.layout.Column(
        // Held +AGE echoes are dimmed until the bridge flushes them to the wire (m.pending), so an
        // optimistic echo reads clearly as "not yet delivered" rather than as a sent message.
        // m.failed is the same idea after the fact: the server rejected the send.
        modifier = Modifier
            .fillMaxWidth()
            // Chat line spacing. MOTD lines opt out: the server banner is a character
            // grid, and spacing its rows apart shears the art.
            .padding(top = if (m.isMotd) 0.dp else itemGap)
            .alpha(if ((m.pending || m.failed) && !LocalFullStrengthText.current) 0.5f else 1f)
    ) {
        if (m.failed) {
            // Read as the message's state instead, so it isn't a stop of its own.
            Text(
                notDeliveredLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.clearAndSetSemantics { },
            )
        }
        if (m.replyToMsgId != null) {
            val replyDisplayIdx = msgStrToDisplayIdx[m.replyToMsgId] ?: -1
            ReplyQuote(
                replyToMsgId = m.replyToMsgId,
                msgIdToText = msgIdToText,
                canScroll = replyDisplayIdx >= 0,
                onFetch = onFetchReplyContext?.let { fetch -> { fetch(m.replyToMsgId) } },
                onTap = {
                    // O(1): index already resolved above via msgStrToDisplayIdx.
                    if (replyDisplayIdx >= 0) {
                        scope.launch {
                            listState.scrollToItemMotion(reduceMotion, replyDisplayIdx)
                            onJumpedToReply(m.replyToMsgId)
                        }
                    }
                },
            )
        }

        // With a spoken version set on the row, the line as drawn is hidden from screen readers,
        // or they read both. Its links, channels and nick are the row's actions.
        val shownText = if (spokenText != null && !copyRangeMode) Modifier.clearAndSetSemantics { } else Modifier
        // What the drawn line marks, said with the spoken version that replaces it: an operator's
        // star and a bot's icon first, then the display name, who relayed it (so a bridged nick
        // can't pass as a person), and whether it was read.
        // Each as Also read with each message chooses; who relayed it is always said.
        val saidBefore = listOfNotNull(
            stringResource(R.string.chat_oper_prefix).takeIf { m.fromOper && SpeechExtra.OPER in extras },
            stringResource(R.string.chat_bot_prefix).takeIf { m.fromBot && SpeechExtra.BOT in extras },
        )
        val saidAfter = listOfNotNull(
            displayName?.takeIf { SpeechExtra.DISPLAY_NAME in extras }?.let { "($it)" },
            m.relayedBy?.let { stringResource(R.string.chat_relayed_via, it) },
            readLabel.takeIf { readByPeer && SpeechExtra.READ in extras },
        )
        // Whether the message itself, not a link inside it, has keyboard focus.
        var messageFocused by remember { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .focusHighlight()
                .then(
                    when {
                        isFlickering  -> MaterialTheme.colorScheme.primary.let { flash ->
                            Modifier.drawBehind { drawRect(flash.copy(alpha = flickerAlpha())) }
                        }
                        isFindCurrent -> Modifier.background(
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)
                        )
                        isFindMatch   -> Modifier.background(
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.10f)
                        )
                        // A mention: a bar down the left edge and a light tint, with the
                        // sender in bold, so it stands out by shape as well as colour.
                        m.isMention   -> Modifier
                            .background(mentionColor.copy(alpha = 0.08f))
                            .drawBehind {
                                drawRect(mentionColor, size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height))
                            }
                            .padding(start = 8.dp)
                        else          -> Modifier
                    }
                )
                .then(
                    if (canSwipeReply && LocalSwipeToReply.current) Modifier.pointerInput(m.id) {
                        val deadZonePx = 64.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (down.position.x < deadZonePx) return@awaitEachGesture
                            var dx = 0f
                            var dy = 0f
                            var started = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val pos = change.positionChange()
                                dx += pos.x; dy += pos.y
                                val absDx = kotlin.math.abs(dx); val absDy = kotlin.math.abs(dy)
                                if (!started) {
                                    if (absDx < viewConfiguration.touchSlop && absDy < viewConfiguration.touchSlop) continue
                                    if (absDy > absDx || dx < 0f) break
                                    started = true
                                }
                                if (started) {
                                    change.consume()
                                    val newVal = (swipeOffsetX.value + pos.x).coerceIn(0f, 200.dp.toPx())
                                    scope.launch { swipeOffsetX.snapTo(newVal) }
                                }
                            }
                            // In dp, as the dead zone is, so it's the same distance on every screen.
                            val triggered = swipeOffsetX.value >= 72.dp.toPx()
                            scope.launch {
                                swipeOffsetX.animateTo(0f,
                                    animationSpec = androidx.compose.animation.core.spring())
                            }
                            if (triggered) onSwipeReply()
                        }
                    } else Modifier
                )
                // A remote has no dependable long press, so select opens the message
                // actions there. Touch keeps long press, where a select-to-open row
                // would fight with tapping links inside the message. (The focus ring is
                // the one set above.)
                // A hardware keyboard (phone, tablet, Chromebook) opens the actions with
                // Enter, the Menu key or Shift+F10 while the message itself has focus; on
                // a link inside it, Enter is left to open the link.
                .focusRequester(jumpFocus)
                .onFocusChanged { messageFocused = it.isFocused }
                .onPreviewKeyEvent { e ->
                    val opens = messageFocused && !copyRangeMode && (e.key == Key.Enter || e.key == Key.NumPadEnter ||
                        e.key == Key.Menu || (e.key == Key.F10 && e.isShiftPressed))
                    if (opens && e.type == KeyEventType.KeyUp) onLongPress()
                    opens
                }
                // Screen readers: double-tap opens the message actions (a sighted tap on a
                // phone does nothing, so links inside stay easy to hit), and swipe-to-reply
                // is offered as a named action. Being outer, this onClick wins over the
                // one combinedClickable sets.
                .semantics {
                    if (copyRangeMode) {
                        // A checkbox while choosing messages to copy, so each says checked or not.
                        role = Role.Checkbox
                        toggleableState = ToggleableState(isSelectedForCopy)
                    } else {
                        onClick(label = actionsLabel) { onLongPress(); true }
                    }
                    if (!copyRangeMode) {
                        // Reply, copy, react and delete, the sheet's usual actions, then each link
                        // in the message, as actions alongside the screen reader's own Links menu.
                        val ownActions = listOfNotNull(
                            // First, as it's what the line is about; the actions sheet has it too.
                            onAcceptOtr?.let { accept -> CustomAccessibilityAction(acceptOtrLabel) { accept(); true } },
                            if (canSwipeReply && replyLabel != null)
                                CustomAccessibilityAction(replyLabel) { onSwipeReply(); true }
                            else null,
                            onCopy?.let { copy -> CustomAccessibilityAction(copyLabel) { copy(); true } },
                            reactId?.let { id -> CustomAccessibilityAction(reactLabel) { onAddReaction?.invoke(id); true } },
                            if (canDelete) CustomAccessibilityAction(deleteLabel) { onDelete?.invoke(); true } else null,
                        )
                        val nickAction = listOfNotNull(
                            nickActionsLabel?.let { label ->
                                CustomAccessibilityAction(label) { onAnnotationClick(ANN_NICK, baseNick(fromNick)); true }
                            }
                        )
                        // Only as many links and channels as there's room for: Compose stops the
                        // app when a row with 32 actions is read. The actions sheet lists the rest.
                        val (linkRoom, channelRoom) = rowActionShare(ownActions.size + nickAction.size, linkUrls.size, channels.size)
                        customActions = ownActions + linkUrls.zip(linkLabels).take(linkRoom).map { (url, label) ->
                            CustomAccessibilityAction(label) { onAnnotationClick(ANN_URL, url); true }
                        } + channels.zip(channelLabels).take(channelRoom).map { (chan, label) ->
                            CustomAccessibilityAction(label) { onAnnotationClick(ANN_CHAN, chan); true }
                        } + nickAction
                    }
                    // A held message is only dimmed on screen; say it is still sending.
                    // "37 of 400": where this message is in the backlog.
                    listPosition?.let { collectionItemInfo = CollectionItemInfo(it.row, 1, 0, 1) }
                    if (spokenText != null && !copyRangeMode) contentDescription = saidAround(saidBefore, spokenText, saidAfter) + (reactionsSaid?.let { ". $it" } ?: "")
                    if (m.pending) stateDescription = sendingLabel
                    else if (m.failed) stateDescription = notDeliveredLabel
                    else if (isFindCurrent) stateDescription = findCurrentLabel
                    else if (m.isMention) stateDescription = mentionLabel
                    // After a jump lands here, move the screen reader's focus to this message
                    // (FocusRequester only moves keyboard focus). Set only while wanted.
                    if (a11yFocus) focused = true
                }
                // With a spoken version, nothing inside is read, and the row has no parts: Compose
                // moves a merged row's description to a part of its own when it has any, and a
                // screen reader reading by character or word then finds no text on the row.
                // Set here, between, it keeps what's above and replaces what the click below sets.
                .then(
                    if (spokenText != null && !copyRangeMode) Modifier.clearAndSetSemantics {
                        onLongClick(label = actionsLabel) { onLongPress(); true }
                        focused = messageFocused
                    } else Modifier
                )
                .combinedClickable(
                    onLongClickLabel = if (copyRangeMode) null else actionsLabel,
                    onClick = {
                        when {
                            copyRangeMode -> onToggleSelected()
                            isTv -> onLongPress()
                        }
                    },
                    onLongClick = { if (copyRangeMode) onToggleSelected() else onLongPress() }
                )
        ) {
            if (copyRangeMode && isSelectedForCopy) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                )
            }
            if (canSwipeReply && swipeOffsetX.value > 8f) {
                val iconAlpha = (swipeOffsetX.value / 72f).coerceIn(0f, 1f)
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Reply,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = iconAlpha),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 4.dp)
                        .size(20.dp)
                        .offset { IntOffset((swipeOffsetX.value * 0.3f).dp.roundToPx(), 0) }
                )
            }

            if (fromNick == null) {
                if (m.isMotd && selBufName == "*server*") {
                    MotdLine(
                        text = bodyText,
                        fontSizeSp = motdFontSizeSp,
                        style = motdStyle,
                        mircColorsEnabled = mircColorsEnabled,
                        ansiColorsEnabled = ansiColorsEnabled,
                        linkStyle = linkStyle,
                        onAnnotationClick = onAnnotationClick,
                        modifier = shownText,
                    )
                } else {
                    val hlBg = if (isSystemInDarkTheme())
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
                    else
                        androidx.compose.ui.graphics.Color(0xFFFFD54F)
                    val hlFg = if (isSystemInDarkTheme())
                        MaterialTheme.colorScheme.onTertiary
                    else
                        androidx.compose.ui.graphics.Color.Black
                    // /names's columns, drawn smaller so more fit across.
                    val lineStyle = if (!m.shrunk) chatTextStyle else remember(chatTextStyle) {
                        chatTextStyle.copy(
                            fontSize = chatTextStyle.fontSize.takeIf { it.isSpecified }?.times(fail.terrible.dev.heidrun.NAMES_SHRUNK) ?: chatTextStyle.fontSize,
                            lineHeight = chatTextStyle.lineHeight.takeIf { it.isSpecified }?.times(fail.terrible.dev.heidrun.NAMES_SHRUNK) ?: chatTextStyle.lineHeight,
                        )
                    }
                    IrcLinkifiedText(
                        text = ts + bodyText,
                        mircColorsEnabled = mircColorsEnabled,
                        ansiColorsEnabled = ansiColorsEnabled,
                        linkStyle = linkStyle,
                        onAnnotationClick = onAnnotationClick,
                        style = lineStyle,
                        findHighlight = findHighlight,
                        findHighlightBg = hlBg,
                        findHighlightFg = hlFg,
                        prefixLength = ts.length,
                        prefixColor = timestampColor,
                        modifier = shownText,
                    )
                }
            } else if (m.isAction) {
                val fromDisplay = displayNick(fromNick)
                val fromBase = baseNick(fromDisplay)
                val botPrefix = stringResource(R.string.chat_bot_prefix)
                val operPrefix = stringResource(R.string.chat_oper_prefix)
                val viaText = m.relayedBy?.let { stringResource(R.string.chat_relayed_via, it) }
                val annotated = remember(ts, fromDisplay, fromBase, bodyText, colorizeNicks,
                    mircColorsEnabled, ansiColorsEnabled, linkStyle, encScheme, m.unencrypted, m.fromOper, m.fromBot, displayName, botPrefix, operPrefix,
                    timestampColor, readByPeer, readLabel, m.isMention, markers, viaText) {
                    buildAnnotatedString {
                        if (encScheme != null) { appendInlineContent(ENC_INLINE_ID, encAlt); append(" ") }
                        else if (m.unencrypted) { appendInlineContent(PLAIN_INLINE_ID, plainAlt); append(" ") }
                        appendTimestamp(ts, timestampColor); append("* ")
                        // draft/oper-tag: an amber star marks messages from IRC operators, read as its prefix.
                        if (m.fromOper) appendInlineContent(OPER_INLINE_ID, operPrefix)
                        // Bot Mode: a robot icon marks messages from bots.
                        if (m.fromBot) { appendInlineContent(BOT_INLINE_ID, botPrefix); }
                        pushStringAnnotation(tag = ANN_NICK, annotation = fromBase)
                        withStyle(SpanStyle(
                            color = if (colorizeNicks) nickColor(fromBase) else Color.Unspecified,
                            fontWeight = if (m.isMention) androidx.compose.ui.text.font.FontWeight.Bold else null,
                        )) {
                            if (markers) append(nickMarker(fromBase)).append(' ')
                            append(fromDisplay)
                        }
                        pop()
                        if (displayName != null) {
                            withStyle(SpanStyle(color = Color.Gray)) { append(" ($displayName)") }
                        }
                        // draft/relaymsg: who relayed it, so a bridged nick can't pass as a person here.
                        if (viaText != null) withStyle(SpanStyle(color = Color.Gray)) { append(" "); append(viaText) }
                        append(" ")
                        appendIrcStyledLinkified(bodyText, linkStyle, mircColorsEnabled, ansiColorsEnabled, chatBackground)
                        if (readByPeer) { append(" "); appendInlineContent(STATUS_INLINE_ID, readLabel) }
                    }
                }
                AnnotatedClickableText(text = annotated, onAnnotationClick = onAnnotationClick, style = chatTextStyle, inlineContent = inlineBadges, modifier = shownText)
            } else {
                val fromDisplay = displayNick(fromNick)
                val fromBase = baseNick(fromDisplay)
                val botPrefix = stringResource(R.string.chat_bot_prefix)
                val operPrefix = stringResource(R.string.chat_oper_prefix)
                val viaText = m.relayedBy?.let { stringResource(R.string.chat_relayed_via, it) }
                val annotated = remember(ts, fromDisplay, fromBase, bodyText, colorizeNicks,
                    mircColorsEnabled, ansiColorsEnabled, linkStyle, encScheme, m.unencrypted, m.fromOper, m.fromBot, displayName, botPrefix, operPrefix,
                    timestampColor, nickStyle, readByPeer, readLabel, m.isMention, markers, viaText) {
                    buildAnnotatedString {
                        if (encScheme != null) { appendInlineContent(ENC_INLINE_ID, encAlt); append(" ") }
                        else if (m.unencrypted) { appendInlineContent(PLAIN_INLINE_ID, plainAlt); append(" ") }
                        appendTimestamp(ts, timestampColor); append(nickStyle.open)
                        // draft/oper-tag: an amber star marks messages from IRC operators, read as its prefix.
                        if (m.fromOper) appendInlineContent(OPER_INLINE_ID, operPrefix)
                        // Bot Mode: a robot icon marks messages from bots.
                        if (m.fromBot) { appendInlineContent(BOT_INLINE_ID, botPrefix); }
                        pushStringAnnotation(tag = ANN_NICK, annotation = fromBase)
                        withStyle(SpanStyle(
                            color = if (colorizeNicks) nickColor(fromBase) else Color.Unspecified,
                            fontWeight = if (m.isMention) androidx.compose.ui.text.font.FontWeight.Bold else null,
                        )) {
                            if (markers) append(nickMarker(fromBase)).append(' ')
                            append(fromDisplay)
                        }
                        pop()
                        if (displayName != null) {
                            withStyle(SpanStyle(color = Color.Gray)) { append(" ($displayName)") }
                        }
                        // draft/relaymsg: who relayed it, so a bridged nick can't pass as a person here.
                        if (viaText != null) withStyle(SpanStyle(color = Color.Gray)) { append(" "); append(viaText) }
                        append(nickStyle.close); append(" ")
                        appendIrcStyledLinkified(bodyText, linkStyle, mircColorsEnabled, ansiColorsEnabled, chatBackground)
                        if (readByPeer) { append(" "); appendInlineContent(STATUS_INLINE_ID, readLabel) }
                    }
                }
                AnnotatedClickableText(text = annotated, onAnnotationClick = onAnnotationClick, style = chatTextStyle, inlineContent = inlineBadges, modifier = shownText)
            }
        } // end Box

        if (collapsible) {
            Text(
                text = if (isExpanded) {
                    stringResource(R.string.chat_show_less)
                } else {
                    pluralStringResource(R.plurals.chat_show_more, hiddenLines, hiddenLines)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .focusHighlight()
                    .clickable(role = Role.Button, enabled = !copyRangeMode, onClick = onToggleExpanded)
                    // The message's folded state, as expand and collapse actions.
                    .semantics {
                        if (isExpanded) collapse { onToggleExpanded(); true }
                        else expand { onToggleExpanded(); true }
                    }
                    .padding(top = 2.dp, bottom = 2.dp),
            )
        }

        if (imagePreviewsEnabled) {
            // m.text, not bodyText: a link below the fold is still worth previewing, and
            // the preview list must not shuffle when the user expands the message.
            val msgUrls = remember(m.id, m.text) {
                messageUrls(m.text).take(3).toList()
            }
            for (previewUrl in msgUrls) {
                InlinePreview(url = previewUrl, previewsEnabled = true, wifiOnly = imagePreviewsWifiOnly)
            }
        }
        if (linkPreviewsEnabled) {
            val titleUrl = remember(m.id, m.text, imagePreviewsEnabled) {
                linkPreviewUrl(messageUrls(m.text).take(3).toList(), mediaPreviewsShown = imagePreviewsEnabled)
            }
            if (titleUrl != null) LinkPreviewCard(url = titleUrl, wifiOnly = imagePreviewsWifiOnly)
        }
        if (m.reactions.isNotEmpty()) {
            ReactionRow(
                reactions = m.reactions,
                myNick = myNick,
                onToggle = m.msgId?.let { id -> onToggleReaction?.let { toggle -> { text: String, mine: Boolean -> toggle(id, text, mine) } } },
                onAdd = m.msgId?.let { id -> onAddReaction?.let { add -> { add(id) } } },
                onShowWho = onShowReactions,
            )
        }

        if (!m.isMotd || selBufName != "*server*") {
            Spacer(Modifier.height(4.dp))
        }
    } // end Column
}

/** A message whose reactions are being shown, and the one picked, or null for all of them. */
internal data class ReactionDetailsTarget(val messageId: Long, val reaction: String?)

/**
 * Who reacted to a message. A chip per reaction filters the list, with All first; All lists each
 * person once with the reactions they used. Tapping a person opens their actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReactionDetailsSheet(
    reactions: Map<String, Set<String>>,
    selected: String?,
    onSelect: (String?) -> Unit,
    myNick: String?,
    nickLabel: (String) -> String,
    nickColor: (String) -> Color,
    displayName: (String) -> String?,
    onNickClick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // Same order as the chips under the message.
    val ordered = remember(reactions) {
        reactions.entries.sortedWith(
            compareByDescending<Map.Entry<String, Set<String>>> { it.value.size }.thenBy { it.key }
        )
    }
    val everyone = remember(ordered) {
        val byNick = LinkedHashMap<String, Pair<String, MutableList<String>>>()
        for ((text, nicks) in ordered) {
            for (n in nicks) byNick.getOrPut(n.lowercase()) { n to mutableListOf() }.second.add(text)
        }
        byNick.values.map { (nick, used) -> nick to used.toList() }
    }
    val rows: List<Pair<String, List<String>>> =
        if (selected == null) everyone else reactions[selected].orEmpty().map { it to emptyList() }
    val youLabel = stringResource(R.string.chat_reaction_you)

    // Named as a pane, so the screen reader says which sheet opened.
    val sheetTitle = stringResource(R.string.chat_reactions_title)
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = Modifier.semantics { paneTitle = sheetTitle }) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.chat_reactions_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = selected == null,
                    onClick = { onSelect(null) },
                    label = { Text("${stringResource(R.string.chat_reactions_all)} ${everyone.size}") },
                    modifier = Modifier
                        .then(if (selected == null) Modifier.tvInitialFocus() else Modifier)
                        .focusHighlight(RoundedCornerShape(8.dp)),
                )
                for ((text, nicks) in ordered) {
                    FilterChip(
                        selected = selected == text,
                        onClick = { onSelect(text) },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 120.dp),
                                )
                                Text(" ${nicks.size}")
                            }
                        },
                        modifier = Modifier
                            .then(if (selected == text) Modifier.tvInitialFocus() else Modifier)
                            .focusHighlight(RoundedCornerShape(8.dp)),
                    )
                }
            }
            HorizontalDivider(Modifier.padding(top = 8.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
            ) {
                items(rows) { (nick, used) ->
                    val isMe = myNick != null && nick.equals(myNick, ignoreCase = true)
                    val shownName = displayName(nick)
                    ListItem(
                        headlineContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = nickLabel(nick),
                                    color = nickColor(nick),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (isMe) {
                                    Text(
                                        text = " ($youLabel)",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        },
                        supportingContent = if (shownName == null) null else {
                            { Text(shownName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        },
                        trailingContent = if (used.isEmpty()) null else {
                            {
                                Text(
                                    text = used.joinToString(" "),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 160.dp),
                                )
                            }
                        },
                        modifier = Modifier.focusHighlight().clickable(role = Role.Button) { onNickClick(nick) },
                    )
                }
            }
        }
    }
}

/**
 * The reactions on a message, as chips beneath it. Sized to their content, since draft/react
 * takes a short word as readily as an emoji, and truncated so one cannot take the row. A chip
 * the user is part of is filled. Tapping toggles their own reaction; a long press shows who
 * reacted.
 */
@Composable
private fun ReactionRow(
    reactions: Map<String, Set<String>>,
    myNick: String?,
    onToggle: ((String, Boolean) -> Unit)?,
    onAdd: (() -> Unit)? = null,
    onShowWho: ((String) -> Unit)? = null,
) {
    val whoLabel = stringResource(R.string.chat_reactions_who)
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, top = 2.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // Stable order, so a chip does not move under the user's finger.
        val ordered = reactions.entries.sortedWith(
            compareByDescending<Map.Entry<String, Set<String>>> { it.value.size }.thenBy { it.key }
        )
        for ((text, nicks) in ordered) {
            val mine = myNick != null && nicks.any { it.equals(myNick, ignoreCase = true) }
            val shape = RoundedCornerShape(10.dp)
            val description = stringResource(R.string.chat_reaction_cd, text, nicks.joinToString(", "))
            val yoursLabel = stringResource(R.string.chat_reaction_yours)
            // Say what a double tap does: it adds or takes back your reaction, for everyone.
            val toggleLabel = stringResource(if (mine) R.string.chat_reaction_remove else R.string.chat_reaction_add)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    // A 48dp touch area around the small chip, without making it look bigger.
                    .minimumInteractiveComponentSize()
                    .clip(shape)
                    .background(
                        if (mine) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                    // Yours is outlined too, so it can be told without the tint.
                    .then(if (mine) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                    .then(
                        if (onToggle == null && onShowWho == null) Modifier
                        else Modifier
                            .focusHighlight(shape)
                            .combinedClickable(
                                role = Role.Button,
                                onClickLabel = if (onToggle != null) toggleLabel else whoLabel,
                                onLongClickLabel = whoLabel,
                                onLongClick = onShowWho?.let { show -> { show(text) } },
                                onClick = {
                                    if (onToggle != null) onToggle(text, mine) else onShowWho?.invoke(text)
                                },
                            )
                    )
                    .clearAndSetSemantics {
                        contentDescription = description
                        if (mine) stateDescription = yoursLabel
                    }
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(
                    text = text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.widthIn(max = 120.dp),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                // Always shown, so a chip does not resize when someone joins it.
                Text(
                    text = " ${nicks.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Add another without going through the message menu.
        if (onAdd != null) {
            val shape = RoundedCornerShape(10.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .focusHighlight(shape)
                    .clickable(role = Role.Button, onClick = onAdd)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.chat_react_custom),
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Messages longer than this many lines collapse behind a "show more" toggle. */
private const val COLLAPSE_LINES = 8

/** A message's place in the chat list, counted from the oldest (0), and the list's size. */
internal data class ListPosition(val row: Int, val count: Int)

/** Swipe to reply is on; when off, Reply is only in the message's actions. */
internal val LocalSwipeToReply = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Nick markers is on: a shape before each nick, for telling people apart without colour. */
internal val LocalNickMarkers = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Shapes that look different from each other at a glance, without colour. */
private const val NICK_MARKERS = "●▲■◆★▼✚◐◇○"

/** The shape for [nick], the same every time: chosen from its folded name. */
internal fun nickMarker(nick: String): Char =
    NICK_MARKERS[(nick.lowercase().hashCode() and 0x7fffffff) % NICK_MARKERS.length]

/** Don't dim text is on: unsent messages aren't faded (their state is said in words too). */
internal val LocalFullStrengthText = androidx.compose.runtime.staticCompositionLocalOf { false }

/** What Also read with each message has said with a message, set by the chat list. */
internal val LocalSpeechExtras = androidx.compose.runtime.compositionLocalOf { SpeechExtra.entries.toSet() }

/** How a message is read when focused: the speech settings' wording, as read-aloud uses. */
internal val LocalMessageSpeech = androidx.compose.runtime.compositionLocalOf<((UiMessage) -> String)?> { null }

/** Set by the chat list around each item, so the message can say where it is. */
internal val LocalListPosition = androidx.compose.runtime.compositionLocalOf<ListPosition?> { null }

internal const val ANN_URL = "URL"

internal const val ANN_CHAN = "CHAN"

internal const val ANN_NICK = "NICK"

private const val ENC_INLINE_ID = "encbadge"
private const val PLAIN_INLINE_ID = "plainbadge"
private const val OPER_INLINE_ID = "operbadge"
