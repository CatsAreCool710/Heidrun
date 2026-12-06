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

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.ChatAction
import fail.terrible.dev.heidrun.KeyCombo
import fail.terrible.dev.heidrun.actionFor
import fail.terrible.dev.heidrun.ageOn
import fail.terrible.dev.heidrun.getE2eKeyInfo
import fail.terrible.dev.heidrun.otrStateWords
import fail.terrible.dev.heidrun.otrUiInfo
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiMessage
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.speakNow
import fail.terrible.dev.heidrun.stripIrcFormatting
import fail.terrible.dev.heidrun.ui.theme.LocalAccentColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import fail.terrible.dev.heidrun.data.Draft
import androidx.compose.runtime.MutableState
import fail.terrible.dev.heidrun.ui.kit.KeyboardPanel
import fail.terrible.dev.heidrun.ui.kit.KeyboardPanelButton
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback
import fail.terrible.dev.heidrun.ui.kit.feedbackAbove
import fail.terrible.dev.heidrun.ui.kit.announced
import fail.terrible.dev.heidrun.ui.kit.announcedWhenSettled
import fail.terrible.dev.heidrun.ui.kit.deleteBeforeCursor
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

/** How long after a chat opens the emoji data starts loading, so it doesn't slow the chat's own opening. */
private const val EMOJI_WARMUP_DELAY_MS = 1_500L

/** The message composer at the bottom of the chat: the message field, its buttons, hints and formatting. Moved from ChatScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatComposer(
    boldActive: Boolean,
    buffersByNet: Map<String, NetBuffers>,
    canBan: Boolean,
    canKick: Boolean,
    canTopic: Boolean,
    chatTextStyle: androidx.compose.ui.text.TextStyle,
    completionNicks: List<String>,
    draftFor: (String) -> Draft,
    focusManager: androidx.compose.ui.focus.FocusManager,
    /** The formatting items for the message field's text menu, each with what it does. */
    formatMenu: List<Pair<String, () -> Unit>>,
    inputFocus: androidx.compose.ui.focus.FocusRequester,
    onInputHasFocusChange: (Boolean) -> Unit,
    inputHistory: MutableList<String>,
    isChannel: Boolean,
    italicActive: Boolean,
    /** The current conversation and its field, read when an upload finishes (it may have changed). */
    liveInputState: () -> MutableState<TextFieldValue>,
    liveSelected: () -> String,
    messages: List<UiMessage>,
    netName: (String) -> String,
    networkIconOf: (String) -> String?,
    nicklist: List<String>,
    onDraftChanged: (String, String, Int) -> Unit,
    onSelectBuffer: (String) -> Unit,
    onSend: (String) -> Unit,
    onTypingChanged: (String) -> Unit,
    selBufName: String,
    selNetId: String,
    selected: String,
    selectedBgColor: Int?,
    selectedFgColor: Int?,
    onShowChanOpsChange: (Boolean) -> Unit,
    onShowEmojiPickerChange: (Boolean) -> Unit,
    /** The emoji panel, drawn under the message field in the keyboard's place, at the height given. */
    emojiPanel: @Composable ColumnScope.() -> Unit = {},
    /** Whether Text formatting is open, in the keyboard's place as the emoji are. */
    showFormatting: Boolean = false,
    onShowFormattingChange: (Boolean) -> Unit = {},
    formattingPanel: @Composable ColumnScope.() -> Unit = {},
    /** Beside Show keyboard, at the top of Text formatting: its heading, Clear all and Done. */
    formattingKeys: @Composable RowScope.() -> Unit = {},
    onShowEncryptionDialogChange: (Boolean) -> Unit,
    splitKey: (String) -> Pair<String, String>,
    state: UiState,
    typingNicks: Set<String>,
    underlineActive: Boolean,
    viewModel: fail.terrible.dev.heidrun.IrcViewModel?,
    reviewLast: (Int) -> Unit,
    reviewNext: () -> Unit,
    reviewPrevious: () -> Unit,
    reviewRepeat: () -> Unit = {},
    reviewCopy: () -> Unit = {},
    sendNow: () -> Unit,
    inputState: androidx.compose.runtime.MutableState<androidx.compose.ui.text.input.TextFieldValue>,
    conversationUi: ConversationUiState,
    ui: ChatScreenState,
) {
    var input by inputState
    // Reaches the message field's text box, from the input row and the emoji panel under it.
    val fieldControl = remember { MessageFieldControl() }
    // Text formatting opens from the formatting button and the field's text menu: the keyboard
    // goes, as the panel takes its place.
    LaunchedEffect(showFormatting) { if (showFormatting) fieldControl.hideKeyboard() }
    // A panel in the keyboard's place closed: the cursor goes back to the field, and the keyboard
    // only for Show keyboard or a touch on the field, not Back or Done.
    val panelOpen = ui.showEmojiPicker || showFormatting
    var panelWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(panelOpen) {
        if (panelOpen) panelWasOpen = true
        else if (panelWasOpen) {
            panelWasOpen = false
            kotlinx.coroutines.delay(100)
            fieldControl.focusWithoutKeyboard()
        }
    }
    var historyIndex by conversationUi::historyIndex
    var inputSnapshot by conversationUi::inputSnapshot
    var pendingReply by conversationUi::pendingReply
    var lastCtrlAMs by ui::lastCtrlAMs
    val cs = MaterialTheme.colorScheme
    val bottomBarBrush = remember(cs) {
        Brush.verticalGradient(
            listOf(
                cs.surfaceColorAtElevation(6.dp),
                cs.surface
            )
        )
    }

    // Command-hint query: non-null only when user has typed at least one letter after /
    // (bare "/" alone doesn't trigger - it would show all 68 commands at once)
    val cmdQuery = remember(input.text) {
        val t = input.text
        if (t.length >= 2 && t.startsWith("/") && !t.contains(" ")) t.drop(1) else null
    }

    // Subcommand-hint query: non-null when the user has typed a known parent
    // command followed by a space and is (optionally) partway through a sub-verb.
    // E.g. "/ns " → Pair("ns", ""); "/ns ID" → Pair("ns", "ID"); "/znc list" →
    // Pair("znc", "list"). Unknown parent commands (no SUB_COMMANDS entry)
    // and any input with a *second* space — meaning the user has moved past
    // the sub-verb into its args — return null so the bar dismisses cleanly.
    val subCmdQuery: Pair<String, String>? = remember(input.text) {
        val t = input.text
        if (!t.startsWith("/") || t.length < 2) return@remember null
        val firstSpace = t.indexOf(' ')
        if (firstSpace < 0) return@remember null  // still typing the parent command
        val parent = t.substring(1, firstSpace).lowercase()
        if (subCommandsFor(parent) == null) return@remember null
        val rest = t.substring(firstSpace + 1)
        // Stop hinting once the user has moved past the sub-verb into its arguments.
        // For BouncerServ-style two-word sub-verbs ("network status") we do allow
        // one embedded space, but only while the second token is still a prefix
        // match — this is handled naturally because the subcommand names in the
        // SUB_COMMANDS entry already contain that space.
        if (rest.count { it == ' ' } > subCommandMaxSpaces(parent)) return@remember null
        parent to rest
    }

    // Tab completion of nicks, for anyone with a physical keyboard.
    var nickCycle by remember { mutableStateOf<NickCycle?>(null) }

    /**
     * Completes the word before the cursor against the nicklist, as [completeNickIn] does.
     * Returns false when there is nothing to complete.
     */
    fun completeNick(backwards: Boolean): Boolean {
        val next = completeNickIn(input.text, input.selection.start, input.selection.collapsed, completionNicks, nickCycle, backwards)
            ?: return false
        input = TextFieldValue(next.text, TextRange(next.cursor))
        nickCycle = next
        return true
    }

    // Emoji-hint query: the word after a ":" at the end, as in ":thumbs", and the emoji data to
    // search, loaded off the main thread. It's loaded once the chat has settled, so the first ":"
    // and the first Insert emoji don't wait for it, or at once if a ":" comes first.
    val emojiQ = remember(input.text) { emojiQuery(input.text) }
    val composerCtx = LocalContext.current
    val emojiLang = LocalConfiguration.current.locales[0].language
    val emojiData by produceState(EmojiAssets.cached(emojiLang), emojiLang, emojiQ != null) {
        if (value == null) {
            if (emojiQ == null) delay(EMOJI_WARMUP_DELAY_MS)
            value = withContext(Dispatchers.Default) { EmojiAssets.load(composerCtx, emojiLang) }
        }
    }

    // Nick-hint query: non-null when the word at cursor starts with "@" and has ≥1 char after it.
    // Only active in channel buffers (not server buffers or DCC chat).
    val nickQuery = remember(input.text, completionNicks) {
        if (completionNicks.isEmpty()) null else mentionQuery(input.text)
    }

    // User-facing commands from loaded .hex scripts (e.g. /tr). Every script alias becomes
    // a command, so drop internal helpers (which contain '_') and anything that duplicates
    // a built-in. This surfaces script commands in the chips without the helper noise.
    val scriptCmdLabel = stringResource(R.string.cmd_script_command)
    val scriptCmdHints = remember(viewModel, scriptCmdLabel) {
        (viewModel?.scriptEngine?.commandNames() ?: emptyList())
            .filter { '_' !in it && IRC_COMMANDS.none { c -> c.name.equals(it, ignoreCase = true) } }
            .sorted()
            .map { IrcCommand(it, "/$it", description = scriptCmdLabel) }
    }
    // Your aliases, each with what it runs, exactly as written.
    val aliases = viewModel?.state?.value?.settings?.commandAliases ?: emptyMap()
    val aliasLabel = stringResource(R.string.cmd_alias_hint, "%s")
    val aliasHints = remember(aliases, aliasLabel) {
        aliases.filterKeys { a -> IRC_COMMANDS.none { c -> c.name.equals(a, ignoreCase = true) } }
            .toSortedMap()
            .map { (name, runs) -> IrcCommand(name, "/$name", description = aliasLabel.replace("%s", runs.trim())) }
    }
    val extraCmdHints = aliasHints + scriptCmdHints

    // What picking a suggestion puts in the message field.
    fun pickWhole(completion: String) {
        input = TextFieldValue(completion, TextRange(completion.length))
    }
    fun pickNick(completion: String) {
        // Replace the @prefix token at the end of input with the chosen completion
        val t = input.text
        val atIdx = t.lastIndexOf('@')
        pickWhole(if (atIdx >= 0) t.substring(0, atIdx) + completion else completion)
    }
    fun pickEmoji(e: String) {
        val t = input.text
        pickWhole(t.substring(0, t.lastIndexOf(':')) + e)
        EmojiRecents.add(composerCtx, e)
    }
    /**
     * A ":name:" just closed with its second colon becomes its emoji, as ":heart:" does ❤️: the
     * first suggestion for the name, in the skin tone chosen. Null when [after] isn't that.
     */
    fun closeEmoji(before: TextFieldValue, after: TextFieldValue): TextFieldValue? {
        if (after.text.length <= before.text.length || !after.selection.collapsed || after.selection.start != after.text.length) return null
        val name = closedEmojiName(after.text) ?: return null
        val data = emojiData ?: return null
        val e = data.suggest(name).firstOrNull()?.let { data.toned(it, state.settings.emojiSkinTone) } ?: return null
        val t = after.text.dropLast(name.length + 2) + e
        EmojiRecents.add(composerCtx, e)
        return TextFieldValue(t, TextRange(t.length))
    }

    // The suggestions showing, each as it's read and what picking it does, for the message
    // field's actions and keys as well as the row above it. suggestionAt is the one chosen from
    // the field, or -1; Escape hides them until the text changes.
    var hiddenFor by remember { mutableStateOf<String?>(null) }
    val suggestionsHidden = hiddenFor == input.text
    val suggestions: List<Pair<String, () -> Unit>> = when {
        suggestionsHidden -> emptyList()
        nickQuery != null && cmdQuery == null && subCmdQuery == null ->
            nickMatches(nickQuery, completionNicks).map { n -> nickSpoken(n) to { pickNick(nickCompletion(n, nickQuery, input.text)) } }
        subCmdQuery != null ->
            subCommandMatches(subCmdQuery.first, subCmdQuery.second).map { c -> c.name to { pickWhole("/${subCmdQuery.first} ${c.name} ") } }
        cmdQuery != null ->
            commandMatches(cmdQuery, extraCmdHints, offExtraCommands(state.settings)).map { c -> "/${c.name}" to { pickWhole("/${c.name} ") } }
        emojiQ != null ->
            emojiData?.let { d -> emojiMatches(emojiQ, d, state.settings.emojiSkinTone).map { e -> e to { pickEmoji(e) } } }.orEmpty()
        else -> emptyList()
    }
    var chosenSuggestion by remember(input.text) { mutableIntStateOf(-1) }
    val suggestionAt = chosenSuggestion.takeIf { it in suggestions.indices } ?: -1
    /** Moves the chosen suggestion [by] one either way, round from the end to the start. */
    fun moveSuggestion(by: Int) {
        val n = suggestions.size
        if (n > 0) chosenSuggestion = if (suggestionAt < 0) (if (by > 0) 0 else n - 1) else (suggestionAt + by + n) % n
    }
    fun useSuggestion() {
        suggestions.getOrNull(suggestionAt.coerceAtLeast(0))?.second?.invoke()
    }


    Column(modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .imePadding()
    ) {
        // Conversation switcher pinned just above the input bar (Settings > Network tabs > Tabs at
        // bottom). It lists EVERY network and all of its buffers in one scrollable row: each
        // network's server tab (network name + connection dot) followed by that network's channels
        // and PMs. It replaces the drawer, which is disabled while this mode is on.
        if (state.settings.networkTabsAtBottom) {
            // Same network ordering/visibility the drawer uses (favourites first, then sort order,
            // then name; only networks kept in the switcher, plus whichever one you're viewing),
            // recomputed here from state because visibleNets is scoped to the drawer.
            val barOpenNet = splitKey(selected).first
            val barNets = state.networks
                .sortedWith(compareBy({ !it.isFavourite }, { it.sortOrder }, { it.name }))
                .filter { it.showInSidebar || it.id == barOpenNet }
            val allTabKeys = barNets.flatMap { net ->
                val g = buffersByNet[net.id]
                listOf(g?.serverKey ?: "${net.id}::*server*") + (g?.others ?: emptyList())
            }
            if (allTabKeys.isNotEmpty()) {
                val barSelIdx = allTabKeys.indexOf(selected).coerceIn(0, allTabKeys.lastIndex)
                // key() on the tab set. ScrollableTabRow caches its subcomposition and reads
                // tabPositions[selectedTabIndex] during layout; when the set shrinks (a network
                // disconnects, a buffer closes) that cached index can momentarily point one past the
                // new, shorter list and throw IndexOutOfBounds. A fresh identity per set discards the
                // stale layout state and sidesteps the crash.
                key(allTabKeys) {
                SecondaryScrollableTabRow(
                    selectedTabIndex = barSelIdx,
                    edgePadding = 0.dp,
                    containerColor = Color.Transparent,
                ) {
                    allTabKeys.forEachIndexed { i, key ->
                        val (keyNet, keyName) = splitKey(key)
                        val isServerTab = keyName == "*server*"
                        // server tab shows the network name; channel/PM tabs show the buffer name
                        // (channels already carry their #/& sigil, so PMs read as bare nicks).
                        val label = if (isServerTab) netName(keyNet) else keyName
                        val con = state.connections[keyNet]
                        val dot = when {
                            con?.connected == true  -> MaterialTheme.colorScheme.primary
                            con?.connecting == true -> connectingDotColour()
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val b = state.buffers[key]
                        val unread = b?.unread ?: 0
                        val hi = b?.highlights ?: 0
                        // Close is one of the tab's actions for a screen reader, rather than a
                        // stop of its own; touch, keyboard and D-pad still use the button.
                        val closeTabLabel = stringResource(R.string.chat_cd_close_label, label)
                        Tab(
                            selected = i == barSelIdx,
                            onClick = { onSelectBuffer(key) },
                            modifier = Modifier
                                .focusHighlight()
                                .then(
                                    if (isServerTab) Modifier else Modifier.semantics {
                                        customActions = listOf(
                                            CustomAccessibilityAction(closeTabLabel) { onSend("/closekey $key"); true }
                                        )
                                    }
                                ),
                            text = {
                                // Read as one phrase, name first: "Libera, connected, 3 unread", or
                                // "#rust, 2 unread" for a conversation.
                                val tabConText = if (isServerTab) connectionDescription(con?.connected == true, con?.connecting == true) else null
                                val tabBadge = unreadDescription(unread, hi).takeIf { unread > 0 }
                                val tabSpoken = listOfNotNull(label, tabConText, tabBadge).joinToString(", ")
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.clearAndSetSemantics { contentDescription = tabSpoken },
                                ) {
                                    // The connection dot rides each network's server tab; the
                                    // conversation tabs under it are named alone.
                                    if (isServerTab) {
                                        val conText = connectionDescription(con?.connected == true, con?.connecting == true)
                                        ConnectionDot(con?.connected == true, con?.connecting == true, dot, conText)
                                        networkIconOf(keyNet)?.let { iconUrl ->
                                            var sbmp by remember(iconUrl) { mutableStateOf(RemoteImage.cached(iconUrl)) }
                                            LaunchedEffect(iconUrl) { if (sbmp == null) sbmp = RemoteImage.fetch(iconUrl) }
                                            sbmp?.let {
                                                Image(
                                                    bitmap = it,
                                                    contentDescription = null,
                                                    filterQuality = FilterQuality.High,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)),
                                                )
                                            }
                                        }
                                    }
                                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val badgeText = unreadDescription(unread, hi)
                                    if (unread > 0) {
                                        Badge(
                                            containerColor = if (hi > 0) MaterialTheme.colorScheme.error
                                                             else MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.clearAndSetSemantics { contentDescription = badgeText },
                                        ) { Text((if (hi > 0) "@" else "") + if (unread > 99) "99+" else "$unread") }
                                    }
                                    // Close button on conversation tabs.
                                    if (!isServerTab) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = closeTabLabel,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .semantics { hideFromAccessibility() }
                                                .minimumInteractiveComponentSize()
                                                .clip(CircleShape)
                                                .focusHighlight(CircleShape)
                                                .clickable(role = Role.Button) { onSend("/closekey $key") }
                                                .padding(16.dp)
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
                }
            }
        }
        // Priority: nick hints > subcommand hints > command hints. Nick hints
        // win on channels (user is mid-@mention). Subcommand hints win when
        // we're past the parent-command space. Command hints are the baseline.
        // What the suggestions are, read out: the one chosen from the message field at once, or,
        // with Read suggestions as you type on, the first and how many once typing pauses.
        val suggestionSaid = when {
            suggestions.isEmpty() -> ""
            suggestionAt >= 0 -> stringResource(R.string.chat_suggestion_position, suggestions[suggestionAt].first, suggestionAt + 1, suggestions.size)
            state.settings.readSuggestions -> stringResource(R.string.chat_suggestion_position, suggestions[0].first, 1, suggestions.size)
            else -> ""
        }
        // The suggestions, shown in a pop-up attached to the message field. The pop-up says them
        // itself: as it holds the suggestions, it isn't a stop of its own for a screen reader.
        // What it said last is kept while it's away, as when Heidrun is left and come back to, so
        // the same suggestion isn't read again; they're read afresh once there are none.
        val lastSuggestionSaid = remember { mutableStateOf("") }
        val noSuggestions = suggestions.isEmpty()
        LaunchedEffect(noSuggestions) { if (noSuggestions) lastSuggestionSaid.value = "" }
        val suggestionsContent: (@Composable () -> Unit)? = if (suggestions.isEmpty()) null else { {
        Box(Modifier.announcedWhenSettled(suggestionSaid, if (suggestionAt >= 0) 0L else 700L, fromEmpty = true, lastSaid = lastSuggestionSaid)) {
        if (suggestionsHidden) Unit
        else if (nickQuery != null && cmdQuery == null && subCmdQuery == null) {
            NickHints(
                prefix = nickQuery,
                nicks = completionNicks,
                inputText = input.text,
                selected = suggestionAt,
                onPick = ::pickNick,
            )
        }
        // Subcommand hints — shown after the user has typed a parent with a
        // known sub-verb set (e.g. "/ns ", "/znc list", "/bouncerserv network ").
        else if (subCmdQuery != null) {
            val (parent, verbPrefix) = subCmdQuery
            SubCommandHints(
                parentCmd = parent,
                query = verbPrefix,
                selected = suggestionAt,
                onPick = ::pickWhole,
            )
        }
        // Command hints popup - rendered above the input row inside a Column
        else if (cmdQuery != null) {
            CommandHints(
                query = cmdQuery,
                scriptCommands = extraCmdHints,
                hidden = offExtraCommands(state.settings),
                selected = suggestionAt,
                onPick = ::pickWhole,
            )
        }
        // Emoji hints, for a ":" and a word at the end, as in ":thumbs".
        else if (emojiQ != null) {
            emojiData?.let { data ->
                EmojiHints(
                    query = emojiQ,
                    data = data,
                    tone = state.settings.emojiSkinTone,
                    selected = suggestionAt,
                    onPick = ::pickEmoji,
                )
            }
        }
        }
        } }

    // Where the bar starts, in the window: the suggestions pop-up sits just above it.
    var barTop by remember { mutableIntStateOf(0) }
    Surface(
        tonalElevation = 2.dp,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { barTop = it.positionInWindow().y.roundToInt() }
            // The app's snackbar sits above the message field and any panel under it.
            .feedbackAbove()
            .background(bottomBarBrush)
    ) {
        Column(Modifier.fillMaxWidth()) {
        // Typing indicator: shown above the input row whenever someone is composing.
        // Visible even while the user is typing their own message.
        // The last non-empty set, so the bar keeps its text while it animates out.
        val lastTypers = remember { mutableStateOf(typingNicks) }
        SideEffect { if (typingNicks.isNotEmpty()) lastTypers.value = typingNicks }
        AnimatedVisibility(
            visible = typingNicks.isNotEmpty(),
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it })
        ) {
            val typers = typingNicks.ifEmpty { lastTypers.value }
            // The dots are animated below, so the strings' own ellipsis is dropped.
            val typingLabel = when (typers.size) {
                0 -> ""
                1 -> stringResource(R.string.typing_one, typers.first())
                2 -> {
                    val (a, b) = typers.toList()
                    stringResource(R.string.typing_two, a, b)
                }
                else -> stringResource(R.string.typing_several)
            }.trimEnd('…', '.')
            // Animate three dots cycling 0→1→2→3 dots every 500ms.
            val dotCount by produceState(initialValue = 0) {
                while (true) {
                    kotlinx.coroutines.delay(500L)
                    value = (value + 1) % 4
                }
            }
            val dots = ".".repeat(dotCount).padEnd(3, ' ')  // keeps width stable
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .clearAndSetSemantics { contentDescription = typingLabel },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = typingLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                )
                Text(
                    text = dots,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    ),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                )
            }
        }
        // Reply bar: shown when the user long-pressed a message to reply to it.
        // Must be in the Column (not the Row) so it stacks vertically above the input.
        val replyTarget = pendingReply
        // Choosing Reply moves to the message field, and the bar below says what the
        // reply is to, so the screen reader user knows it took.
        LaunchedEffect(replyTarget) {
            if (replyTarget != null) runCatching { inputFocus.requestFocus() }
        }
        if (replyTarget != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Reply,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                val replyText = buildString {
                    if (replyTarget.from != null) append("${replyTarget.from}: ")
                    append(shortened(stripIrcFormatting(replyTarget.text), REPLY_QUOTE_CHARS))
                }
                Text(
                    text = replyText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                        .announced(stringResource(R.string.chat_replying_to, replyText)),
                )
                IconButton(
                    onClick = { pendingReply = null },
                    modifier = Modifier.focusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.chat_cd_cancel_reply),
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // E2E lock badge at the start of the input row when the buffer has +AGE on, a key or
            // Off-the-Record; tapping it opens the EncryptionDialog. Re-derived from state.e2eKeyVersion.
            if (viewModel != null && selNetId.isNotBlank() &&
                selBufName.isNotBlank() && selBufName != "*server*" && selBufName != "*status*"
            ) {
                // Read off the main thread: the key may come from secure storage, and its
                // fingerprint is a hash.
                val keyInfoState = androidx.compose.runtime.produceState<fail.terrible.dev.heidrun.IrcViewModel.E2eKeyInfo?>(
                    null, selNetId, selBufName, state.e2eKeyVersion,
                ) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { viewModel.getE2eKeyInfo(selNetId, selBufName) }.getOrNull()
                    }
                }
                val keyInfo = keyInfoState.value
                // An Off-the-Record conversation shows the padlock too, saying how it stands.
                val otrWords = remember(selNetId, selBufName, state.e2eKeyVersion) {
                    viewModel.otrUiInfo(selNetId, selBufName)
                        .takeIf { it.state != fail.terrible.dev.heidrun.crypto.OtrBridge.State.PLAINTEXT }
                        ?.let { viewModel.otrStateWords(it) }
                }
                // +AGE goes first, as it's what a message is sent with when it's on.
                val ageIsOn = remember(selNetId, selBufName, state.e2eKeyVersion) { viewModel.ageOn(selNetId, selBufName) }
                if (ageIsOn || keyInfo != null || otrWords != null) {
                    IconButton(
                        onClick = { onShowEncryptionDialogChange(true) },
                        modifier = Modifier.focusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = if (ageIsOn) stringResource(R.string.chat_cd_age_on)
                                else if (otrWords != null) stringResource(R.string.chat_cd_otr, otrWords)
                                else stringResource(R.string.chat_cd_encryption_configured, keyInfo!!.scheme.displayName, keyInfo.fingerprint),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            // Attach button inside the message box: shown when the server advertises a
            // soju.im/FILEHOST upload endpoint (soju, Ergo, standalone filehost servers).
            // Picks a document, uploads it, and appends the resulting URL to the input so
            // the user can add text before sending.
            val filehostUrl = state.connections[selNetId]?.filehostUrl
            val canAttach = viewModel != null && filehostUrl != null
            var uploading by remember { mutableStateOf(false) }
            val ctxUpload = LocalContext.current
            val uploadedText = stringResource(R.string.upload_done)
            val uploadFailedText = stringResource(R.string.upload_failed)
            val feedback = LocalFeedback.current
            val filePicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null && !uploading && viewModel != null) {
                    uploading = true
                    val startKey = selected
                    viewModel.uploadFileToFilehost(selNetId, uri) { url, err ->
                        uploading = false
                        if (url != null) {
                            if (liveSelected() == startKey) {
                                val target = liveInputState()
                                val cur = target.value
                                val sep = if (cur.text.isEmpty() || cur.text.endsWith(" ")) "" else " "
                                val newText = cur.text + sep + url
                                target.value = cur.copy(
                                    text = newText,
                                    selection = TextRange(newText.length)
                                )
                            } else if (startKey.isNotBlank()) {
                                // The user moved on; the link goes into that buffer's draft.
                                val draft = draftFor(startKey)
                                val sep = if (draft.text.isEmpty() || draft.text.endsWith(" ")) "" else " "
                                val newText = draft.text + sep + url
                                onDraftChanged(startKey, newText, newText.length)
                            }
                            // The "Uploading" status just goes; say it worked and where the link went.
                            viewModel.speakNow(uploadedText)
                        } else {
                            feedback(err ?: uploadFailedText)
                        }
                    }
                }
            }
            // Build the text style for the input based on active formatting
            val defaultTextColor = MaterialTheme.colorScheme.onSurface
            val inputTextStyle = chatTextStyle.copy(
                color = selectedFgColor?.let { mircColor(it) } ?: defaultTextColor,
                fontWeight = if (boldActive) FontWeight.Bold else chatTextStyle.fontWeight,
                fontStyle = if (italicActive) FontStyle.Italic else FontStyle.Normal,
                textDecoration = if (underlineActive) TextDecoration.Underline else TextDecoration.None,
                background = selectedBgColor?.let { mircColor(it) } ?: Color.Unspecified,
                // Chat line spacing applies to the backlog, not the composer.
                // Trim.Both here clamps back to the font's own metrics, so the input
                // box is the same height on Tight, Normal and Relaxed.
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both,
                ),
            )

            // The field shows formatting as it will look; its text menu has formatting items (see
            // formatMenu).
            val stopSpeakingLabel = stringResource(R.string.review_stop)
            val nextSuggestionLabel = stringResource(R.string.chat_suggestion_next)
            val previousSuggestionLabel = stringResource(R.string.chat_suggestion_previous)
            val useSuggestionLabel = stringResource(R.string.chat_suggestion_use)
            val fieldActions = buildList<Pair<String, () -> Unit>> {
                if (suggestions.isNotEmpty()) {
                    add(nextSuggestionLabel to { moveSuggestion(1) })
                    add(previousSuggestionLabel to { moveSuggestion(-1) })
                    add(useSuggestionLabel to { useSuggestion() })
                }
                if (state.settings.speechEngine == fail.terrible.dev.heidrun.SpeechEngine.TEXT_TO_SPEECH)
                    add(stopSpeakingLabel to { viewModel?.stopSpeaking() })
            }
            /** Keys from a physical keyboard in the message field, before the field's own. */
            val fieldKey: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = fieldKey@{ ev ->
                        // Before the text box's own handling, which would put in a new line for
                        // Enter, as on ChromeOS and keyboards attached to tablets.
                        if (ev.type != KeyEventType.KeyDown) return@fieldKey false
                        // Reviewing messages without leaving the field: Ctrl+Shift+1 to Ctrl+Shift+0 (as set) the
                        // newest ten; stepping back and forth and stopping speech are on the keys set in Keyboard
                        // shortcuts (Ctrl+Shift+Up, Down and End, and Ctrl+Space, by default).
                        if (state.settings.reviewNumberModifier.matches(ev.isCtrlPressed, ev.isAltPressed, ev.isShiftPressed)) {
                            val n = when (ev.key) {
                                Key.One -> 1; Key.Two -> 2; Key.Three -> 3; Key.Four -> 4; Key.Five -> 5
                                Key.Six -> 6; Key.Seven -> 7; Key.Eight -> 8; Key.Nine -> 9; Key.Zero -> 10
                                else -> 0
                            }
                            if (n > 0) { reviewLast(n); return@fieldKey true }
                        }
                        // Line editing keys: Ctrl+A and Ctrl+E to the start and end, Ctrl+U
                        // deletes to the start, Ctrl+W the word before the cursor. Ctrl+B,
                        // Ctrl+K, Ctrl+_ and Ctrl+O put in bold, colour, underline and reset.
                        if (ev.isCtrlPressed && !ev.isAltPressed && !ev.isShiftPressed) {
                            val t = input.text
                            val cur = input.selection.min
                            fun put(v: String, at: Int) {
                                input = TextFieldValue(v, androidx.compose.ui.text.TextRange(at))
                            }
                            fun insert(code: Char) {
                                val v = t.substring(0, cur) + code + t.substring(input.selection.max)
                                put(v, cur + 1)
                            }
                            when (ev.key) {
                                Key.A -> {
                                    // Once to the start; twice quickly to select all.
                                    val now = System.currentTimeMillis()
                                    if (now - lastCtrlAMs < 500) {
                                        input = TextFieldValue(t, androidx.compose.ui.text.TextRange(0, t.length))
                                        lastCtrlAMs = 0L
                                    } else {
                                        put(t, 0)
                                        lastCtrlAMs = now
                                    }
                                    return@fieldKey true
                                }
                                Key.E -> { put(t, t.length); return@fieldKey true }
                                Key.U -> { put(t.substring(cur), 0); return@fieldKey true }
                                Key.W -> {
                                    var start = cur
                                    while (start > 0 && t[start - 1].isWhitespace()) start--
                                    while (start > 0 && !t[start - 1].isWhitespace()) start--
                                    put(t.substring(0, start) + t.substring(cur), start)
                                    return@fieldKey true
                                }
                                Key.B -> { insert('\u0002'); return@fieldKey true }
                                Key.K -> { insert('\u0003'); return@fieldKey true }
                                Key.Minus -> { insert('\u001F'); return@fieldKey true }
                                Key.O -> { insert('\u000F'); return@fieldKey true }
                                else -> {}
                            }
                        }
                        // Stepping through recent messages, on the keys set in Keyboard shortcuts.
                        KeyCombo.of(ev.isCtrlPressed, ev.isAltPressed, ev.isShiftPressed, ev.isMetaPressed, ev.key.nativeKeyCode)
                            ?.let { state.settings.actionFor(it) }
                            ?.let { action ->
                                when (action) {
                                    ChatAction.SEND -> { sendNow(); return@fieldKey true }
                                    ChatAction.REVIEW_PREVIOUS -> { reviewPrevious(); return@fieldKey true }
                                    ChatAction.REVIEW_NEXT -> { reviewNext(); return@fieldKey true }
                                    ChatAction.REVIEW_NEWEST -> { reviewLast(1); return@fieldKey true }
                                    ChatAction.REVIEW_REPEAT -> { reviewRepeat(); return@fieldKey true }
                                    // Copying text selected in the field still copies it.
                                    ChatAction.REVIEW_COPY -> if (input.selection.collapsed) { reviewCopy(); return@fieldKey true }
                                    else -> Unit
                                }
                            }
                        // With suggestions showing: Down and Up choose one, Tab or Enter uses it (Tab the
                        // first if none is chosen), and Escape hides them. Enter sends as usual until
                        // one is chosen, and Up and Down recall sent messages once they're hidden.
                        if (suggestions.isNotEmpty() && !ev.isCtrlPressed && !ev.isAltPressed && !ev.isMetaPressed) {
                            when (ev.key) {
                                Key.DirectionDown -> { moveSuggestion(1); return@fieldKey true }
                                Key.DirectionUp -> { moveSuggestion(-1); return@fieldKey true }
                                Key.Tab -> if (!ev.isShiftPressed) { useSuggestion(); return@fieldKey true }
                                Key.Enter, Key.NumPadEnter ->
                                    if (!ev.isShiftPressed && suggestionAt >= 0) { useSuggestion(); return@fieldKey true }
                                Key.Escape -> { hiddenFor = input.text; return@fieldKey true }
                                else -> {}
                            }
                        }
                        return@fieldKey when (ev.key) {
                            Key.Enter, Key.NumPadEnter -> {
                                // Enter sends, with Send on Enter on; Shift+Enter, or Enter with
                                // it off, starts a new line.
                                if (ev.isShiftPressed || !state.settings.sendOnEnter) return@fieldKey false
                                sendNow()
                                true
                            }
                            Key.Tab -> {
                                // Consumed only when it completed a nick; otherwise Tab
                                // moves focus on, so keyboard users can always leave.
                                completeNick(backwards = ev.isShiftPressed)
                            }
                            Key.Escape -> {
                                // Cancels a reply first, then leaves the field.
                                if (pendingReply != null) pendingReply = null
                                else { focusManager.clearFocus(); fieldControl.clearFocus() }
                                true
                            }
                            Key.DirectionUp -> {
                                // Up-arrow recalls input history. Only intercepted when the
                                // input is empty or the cursor is on the first line — otherwise
                                // it would steal cursor movement during multi-line editing.
                                if (inputHistory.isEmpty()) return@fieldKey false
                                if (input.text.contains('\n') &&
                                    input.selection.start > input.text.indexOf('\n')) {
                                    return@fieldKey false
                                }
                                if (historyIndex == -1) inputSnapshot = input.text
                                val next = (if (historyIndex == -1) inputHistory.lastIndex
                                            else (historyIndex - 1).coerceAtLeast(0))
                                historyIndex = next
                                val recalled = inputHistory[next]
                                input = TextFieldValue(recalled, androidx.compose.ui.text.TextRange(recalled.length))
                                true
                            }
                            Key.DirectionDown -> {
                                // Down-arrow walks forward through history; same first-line
                                // guard as Up so cursor movement still works while editing.
                                if (historyIndex == -1) return@fieldKey false
                                if (input.text.contains('\n') &&
                                    input.selection.start <= input.text.lastIndexOf('\n')) {
                                    return@fieldKey false
                                }
                                val next = historyIndex + 1
                                if (next > inputHistory.lastIndex) {
                                    historyIndex = -1
                                    val snap = inputSnapshot
                                    input = TextFieldValue(snap, androidx.compose.ui.text.TextRange(snap.length))
                                } else {
                                    historyIndex = next
                                    val recalled = inputHistory[next]
                                    input = TextFieldValue(recalled, androidx.compose.ui.text.TextRange(recalled.length))
                                }
                                true
                            }
                            else -> false
                        }
            }
            val fieldFocused = ui.inputHasFocus
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .border(
                        if (fieldFocused) 2.dp else 1.dp,
                        if (fieldFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        RoundedCornerShape(4.dp),
                    )
                    .padding(end = if (canAttach) 0.dp else 8.dp),
                // Emoji button at the start of the box and the attach button at its end, both kept
                // on the bottom line as the box grows.
                verticalAlignment = Alignment.Bottom,
            ) {
                // Opens the emoji panel in the keyboard's place, and while it's open, brings the
                // keyboard back in place of it.
                KeyboardPanelButton(
                    open = ui.showEmojiPicker,
                    onOpenChange = onShowEmojiPickerChange,
                    icon = Icons.Default.EmojiEmotions,
                    label = stringResource(R.string.chat_cd_emoji),
                    hideKeyboard = fieldControl::hideKeyboard,
                    showKeyboard = fieldControl::showKeyboard,
                    modifier = Modifier.minimumInteractiveComponentSize().size(40.dp).focusHighlight(CircleShape),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    // Kept short: the messages are on screen to explore by touch, and Jump to
                    // unread is a button. Only stopping the text-to-speech engine has nowhere
                    // else to be, as TalkBack's own gestures stop only TalkBack.
                    // With suggestions showing, moving through them and using one, without leaving
                    // the field; each is read out as it's chosen.
                    MessageField(
                        value = input,
                        onValueChange = { new ->
                            input = closeEmoji(input, new) ?: new
                            onTypingChanged(input.text)
                        },
                        label = stringResource(R.string.chat_message_label),
                        textStyle = inputTextStyle,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        cursorColor = MaterialTheme.colorScheme.primary,
                        background = selectedBgColor?.let { mircColor(it) } ?: Color.Unspecified,
                        onFocusChange = onInputHasFocusChange,
                        onKey = fieldKey,
                        // The keyboard's Send key, as Enter: a suggestion chosen is used first.
                        onSend = { if (suggestionAt >= 0) useSuggestion() else sendNow() },
                        actions = fieldActions,
                        menu = formatMenu,
                        suggestionsBottom = barTop,
                        suggestions = suggestionsContent,
                        control = fieldControl,
                        modifier = Modifier.fillMaxWidth().focusRequester(inputFocus),
                        enterSends = state.settings.onScreenEnterSends,
                    )
                }
                if (canAttach) {
                    // One button throughout, busy while uploading, so focus stays on it rather than being
                    // lost when it's swapped for a spinner. Live only while uploading, so the screen
                    // reader hears it start, and "Uploaded" (spoken when it ends) isn't talked over.
                    val uploadName = stringResource(R.string.chat_cd_upload_file)
                    val uploadingText = stringResource(R.string.paste_uploading)
                    IconButton(
                        onClick = { if (!uploading) filePicker.launchPicker(ctxUpload, arrayOf("*/*")) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .focusHighlight(CircleShape)
                            .semantics {
                                contentDescription = uploadName
                                if (uploading) {
                                    liveRegion = LiveRegionMode.Polite
                                    stateDescription = uploadingText
                                }
                            },
                    ) {
                        if (uploading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp).clearAndSetSemantics {},
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.AttachFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (isChannel && (canKick || canBan || canTopic)) {
                val opsInteraction = remember { MutableInteractionSource() }
                val opsPressed by opsInteraction.collectIsPressedAsState()
                val accents = LocalAccentColors.current

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .scale(if (opsPressed) 0.92f else 1f)
                        .background(
                            brush = Brush.linearGradient(colors = accents.channelTools),
                            shape = RoundedCornerShape(4.dp)
                        )
                        .focusHighlight(RoundedCornerShape(4.dp))
                        .focusRequester(ui.channelToolsButton)
                        .clickable(
                            role = Role.Button,
                            interactionSource = opsInteraction,
                            indication = ripple(bounded = false),
                            onClick = { onShowChanOpsChange(true) }
                        )
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Build,
                        contentDescription = stringResource(R.string.chat_channel_tools),
                        tint = accents.onAccent.copy(alpha = if (opsPressed) 0.7f else 1f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            run {
                val sendInteraction = remember { MutableInteractionSource() }
                val sendPressed by sendInteraction.collectIsPressedAsState()
                val accents = LocalAccentColors.current

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .scale(if (sendPressed) 0.92f else 1f)
                        .background(
                            brush = Brush.linearGradient(colors = accents.send),
                            shape = RoundedCornerShape(4.dp)
                        )
                        .focusHighlight(RoundedCornerShape(4.dp))
                        .clickable(
                            role = Role.Button,
                            interactionSource = sendInteraction,
                            indication = ripple(bounded = false),
                            onClick = sendNow
                        )
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.chat_send_message),
                        tint = accents.onAccent.copy(alpha = if (sendPressed) 0.7f else 1f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } // closes Row
        // The emoji, in the keyboard's place.
        KeyboardPanel(
            open = ui.showEmojiPicker,
            onClose = { onShowEmojiPickerChange(false) },
            fieldFocused = ui.inputHasFocus,
            title = stringResource(R.string.chat_cd_emoji),
            onShowKeyboard = {
                onShowEmojiPickerChange(false)
                fieldControl.showKeyboard()
            },
            onDelete = {
                deleteBeforeCursor(input)?.let { (left, gone) ->
                    input = left
                    onTypingChanged(left.text)
                    gone
                }
            },
            content = emojiPanel,
        )
        // Text formatting, in the keyboard's place.
        KeyboardPanel(
            open = showFormatting,
            onClose = { onShowFormattingChange(false) },
            fieldFocused = ui.inputHasFocus,
            title = stringResource(R.string.chat_text_formatting),
            onShowKeyboard = {
                onShowFormattingChange(false)
                fieldControl.showKeyboard()
            },
            keys = formattingKeys,
            content = formattingPanel,
        )
    } // closes Column(Modifier.fillMaxWidth) wrapping typing indicator + Row
    } // closes Surface
    } // closes Column with the system bar and keyboard padding
}
