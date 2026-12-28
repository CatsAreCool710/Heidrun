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

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.SendToMobile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.IntegrationInstructions
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.RecentActors
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.ripple
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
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
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material3.BadgedBox
import fail.terrible.dev.heidrun.askTerms
import fail.terrible.dev.heidrun.ChatAction
import fail.terrible.dev.heidrun.ChatFontStyle
import fail.terrible.dev.heidrun.KeyCombo
import fail.terrible.dev.heidrun.LIKELY_CHANNEL_PREFIXES
import fail.terrible.dev.heidrun.SlashInput
import fail.terrible.dev.heidrun.actionFor
import fail.terrible.dev.heidrun.addToNotifyList
import fail.terrible.dev.heidrun.bufferKey
import fail.terrible.dev.heidrun.bufferKeyFor
import fail.terrible.dev.heidrun.canLoadOlder
import fail.terrible.dev.heidrun.channelPrefsFor
import fail.terrible.dev.heidrun.firstUnreadAt
import fail.terrible.dev.heidrun.goToOldest
import fail.terrible.dev.heidrun.loadMessageContext
import fail.terrible.dev.heidrun.maySetMode
import fail.terrible.dev.heidrun.openMentions
import fail.terrible.dev.heidrun.otrStateWords
import fail.terrible.dev.heidrun.otrUiInfo
import fail.terrible.dev.heidrun.removeFromNotifyList
import fail.terrible.dev.heidrun.repeatLastSpeech
import fail.terrible.dev.heidrun.reviewSpeech
import fail.terrible.dev.heidrun.FontChoice
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiMessage
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.data.eventPrefs
import fail.terrible.dev.heidrun.setChannelPrefs
import fail.terrible.dev.heidrun.reviewEdge
import fail.terrible.dev.heidrun.speakNow
import fail.terrible.dev.heidrun.speakUnreadSummary
import fail.terrible.dev.heidrun.splitBufferKey
import fail.terrible.dev.heidrun.spokenMessage
import fail.terrible.dev.heidrun.stripIrcFormatting
import fail.terrible.dev.heidrun.supportsChatHistory
import fail.terrible.dev.heidrun.timePattern
import fail.terrible.dev.heidrun.ui.components.LagBar
import fail.terrible.dev.heidrun.ui.theme.LocalAccentColors
import fail.terrible.dev.heidrun.ui.theme.fontFamilyForChoice
import fail.terrible.dev.heidrun.watchStatus
import fail.terrible.dev.heidrun.networkIconFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import fail.terrible.dev.heidrun.ui.kit.ConfirmDialog
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.ReturnFocusOnClose
import fail.terrible.dev.heidrun.ui.kit.copyText
import fail.terrible.dev.heidrun.ui.kit.dpadResize
import fail.terrible.dev.heidrun.ui.kit.resizeHandleSemantics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: UiState,
    onSelectBuffer: (String) -> Unit,
    onSend: (String) -> Unit,
    /** Send a threaded reply to [msgId]. Falls back to quote-prefix on servers without draft/reply. */
    onSendReply: (networkId: String, buffer: String, text: String, from: String, originalText: String, msgId: String?) -> Unit = { _, _, _, _, _, _ -> },
    onSendReaction: (msgId: String, emoji: String, remove: Boolean) -> Unit = { _, _, _ -> },
    onDisconnect: () -> Unit,
    onReconnect: () -> Unit,
    onExit: () -> Unit,
    /** Open the resizable overlay, asking for the permission first if it is missing. */
    onEnterFloating: (() -> Unit)? = null,
    onToggleBufferList: () -> Unit,
    onToggleNickList: () -> Unit,
    onToggleChannelsOnly: () -> Unit,
    onWhois: (String) -> Unit,
    onIgnoreNick: (String, String) -> Unit,
    onUnignoreNick: (String, String) -> Unit,
    onSetDccAutoAccept: (String, String, Boolean) -> Unit = { _, _, _ -> },
    /** Mute/unmute highlight & PM notifications from a nick (adds/removes a bare-nick entry in highlightIgnoreMasks). */
    onIgnoreNotifications: (String, String) -> Unit,
    onUnignoreNotifications: (String, String) -> Unit,
    onRefreshNicklist: () -> Unit,
    /** Silent MODE refresh for the ops drawer; does not echo numerics to any buffer. */
    onRefreshChannelModes: () -> Unit,
    /** Called when user taps "DCC Send File" in nick actions. Opens file picker then calls /dcc send. */
    onDccSendFile: ((targetNick: String) -> Unit)? = null,
    /** Called when user taps "DCC Chat" in nick actions. */
    onDccChat: ((targetNick: String) -> Unit)? = null,
    onOpenList: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenScripts: () -> Unit = {},
    scriptLaunchers: List<Pair<String, String>> = emptyList(),
    onRunLauncher: (command: String) -> Unit = {},
    onOpenNetworks: () -> Unit,
    onOpenTransfers: () -> Unit,
    onSysInfo: () -> Unit,
    onAbout: () -> Unit,
    onUpdateSettings: (UiSettings.() -> UiSettings) -> Unit,
    onReorderNetworks: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
    onToggleNetworkExpanded: (netId: String) -> Unit = {},
    /** Called on every input text change so the ViewModel can send draft/typing TAGMSGs. */
    onTypingChanged: (String) -> Unit = {},
    /**
     * Called when the user has read up to the latest message in a buffer (at bottom or buffer switch).
     * The ViewModel forwards this as MARKREAD / READ to the server when the cap is active.
     */
    onMarkRead: (bufferKey: String) -> Unit = {},
    /** Reports whether a buffer's newest message is on screen, for read receipts. */
    onViewingLatest: (bufferKey: String, atLatest: Boolean) -> Unit = { _, _ -> },
    onHighlightConsumed: () -> Unit = {},
    onCloseFindOverlay: () -> Unit = {},
    onFindNavigate: (Int) -> Unit = {},
    onShareTextConsumed: () -> Unit = {},
    /** Buffer-list toolbar actions. */
    onCollapseAllNetworks: () -> Unit = {},
    onMarkAllBuffersRead: () -> Unit = {},
    onSearchFromToolbar: (query: String, global: Boolean) -> Unit = { _, _ -> },
    /** Fetch the page of messages older than the top of [bufferKey]'s scrollback. */
    onLoadOlderHistory: (bufferKey: String) -> Unit = {},
    /** Unsent composer text and caret for [bufferKey], restored when the buffer is selected. */
    draftFor: (bufferKey: String) -> fail.terrible.dev.heidrun.data.Draft =
        { fail.terrible.dev.heidrun.data.Draft.EMPTY },
    /** Park the composer's current text and caret against [bufferKey]. Blank text discards the draft. */
    onDraftChanged: (bufferKey: String, text: String, cursor: Int) -> Unit = { _, _, _ -> },
    /**
     * Optional reference to the ViewModel for features that need a richer API than
     * fits in a callback list — currently the EncryptionDialog, which exposes
     * generate/import/clear/snapshot calls. Nullable so previews and tests can
     * construct ChatScreen without an IrcViewModel; the encryption menu entry is
     * hidden when this is null.
     */
    viewModel: fail.terrible.dev.heidrun.IrcViewModel? = null,
) {
    val ui = rememberChatScreenState()
    val scope = rememberCoroutineScope()
    val viewConfiguration = LocalViewConfiguration.current
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    // A line the server refused: say so with Send again, as messaging apps do.
    viewModel?.let { vm ->
        val notDeliveredText = stringResource(R.string.chat_not_delivered)
        val sendAgainText = stringResource(R.string.chat_send_again)
        LaunchedEffect(vm) {
            vm.undelivered.collect { (key, text, again) ->
                val result = snackbarHostState.showSnackbar(
                    message = "$notDeliveredText: $text",
                    actionLabel = sendAgainText,
                    withDismissAction = true,
                    duration = androidx.compose.material3.SnackbarDuration.Long,
                )
                if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.sendInput(again, key)
            }
        }
    }
    val clipboard = LocalClipboard.current
    val cfg = LocalConfiguration.current
    val windowDp = LocalWindowInfo.current.containerDpSize
    // Side-by-side panes by width, Material's 600 dp "medium" breakpoint, not by orientation: a
    // cover screen (the Razr's is wider than tall) is too small for them, and a tablet held
    // upright has room.
    val isWide = windowDp.width >= 600.dp

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)


    // Back closes the conversation list when it's open, as Android's drawers do, rather than
    // leaving the app with it open.
    androidx.activity.compose.BackHandler(enabled = !isWide && drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    // A buffer opened from outside the drawer (a notification, a link, a shortcut) is shown,
    // not left underneath a drawer that was open when the app was left.
    LaunchedEffect(state.selectedBuffer) {
        if (!isWide && drawerState.isOpen) drawerState.close()
    }

    /** Membership prefix symbols: the common set plus any the selected network adds in PREFIX. */
    val nickPrefixChars = "~&@%+" + (state.connections[splitBufferKey(state.selectedBuffer).first]?.prefixSymbols ?: "")

    fun baseNick(display: String): String = display.trimStart { it in nickPrefixChars }

    fun nickPrefix(display: String): Char? =
        display.firstOrNull()?.takeIf { it in nickPrefixChars }

    fun netName(netId: String): String =
        state.networks.firstOrNull { it.id == netId }?.name ?: netId


    // Keyed on the *set of buffer keys* (not the full buffers map) so this only recomputes
    // when buffers are added or removed — not on every incoming message. Unread/highlight
    // counts are read directly in BufferRow/sidebarItems below, not cached here.
    val bufferKeySet = state.buffers.keys
    val chanTypesByNet = state.connections.mapValues { it.value.chanTypes }
    // Pinned conversations come first in their network, after the server buffer.
    val pinnedKeys = remember(state.channelPrefs) { state.channelPrefs.filterValues { it.pinned }.mapValues { it.value.pinOrder } }
    val buffersByNet = remember(bufferKeySet, state.channelsOnly, chanTypesByNet, pinnedKeys) {
        val groups = mutableMapOf<String, MutableList<String>>()
        for (k in bufferKeySet) {
            val idx = k.indexOf("::")
            if (idx <= 0) continue
            val netId = k.take(idx)
            groups.getOrPut(netId) { mutableListOf() }.add(k)
        }

        groups.mapValues { (netId, keys) ->
            val serverKey = "$netId::*server*"
            val others = keys.asSequence()
                .filter { it != serverKey }
                .filter { key ->
                    val (_, name) = splitBufferKey(key)
                    when {
                        state.channelsOnly -> name.firstOrNull()?.let { it in (chanTypesByNet[netId] ?: LIKELY_CHANNEL_PREFIXES) } == true
                        else -> true
                    }
                }
                .sortedWith(compareBy<String>(
                    { fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor(it) !in pinnedKeys },
                    { pinnedKeys[fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor(it)] ?: 0 },
                    { splitBufferKey(it).second.lowercase() },
                ))
                .toList()

            NetBuffers(serverKey, others)
        }
    }

    val selected = state.selectedBuffer
    val (selNetId, selBufName) = splitBufferKey(selected)
    val selNetName = netName(selNetId)

    val buf = state.buffers[selected]
    val messages = buf?.messages ?: emptyList()
    val topic = buf?.topic
    val typingNicks = if (state.settings.receiveTypingIndicator) buf?.typingNicks.orEmpty() else emptySet()
    val peerReadAtMs = if (state.settings.readReceiptsEnabled) buf?.peerReadAtMs else null
    // Art blocks the user chose to read as ordinary lines, by first message id.
    val artShownAsText = remember(selected) { mutableStateListOf<Long>() }
    // Folded joins, parts and quits opened to show each line, by their oldest message id.
    val presenceShown = remember(selected) { mutableStateListOf<Long>() }

    // Separator position. Advances with each message on the active buffer; cleared by the scroll-to-bottom button.
    val firstUnreadIndex = remember(messages, buf?.lastReadTimestamp, buf?.unread) {
        firstUnreadAt(messages, buf?.lastReadTimestamp, buf?.unread ?: 0)
    }

    val inputState = remember(selected) {
        val restored = if (selected.isBlank()) fail.terrible.dev.heidrun.data.Draft.EMPTY else draftFor(selected)
        mutableStateOf(
            TextFieldValue(
                restored.text,
                TextRange(restored.cursor.coerceIn(0, restored.text.length)),
            )
        )
    }
    var input by inputState
    // When Ctrl+A was last pressed, so a second press can select all.
    var lastCtrlAMs by ui::lastCtrlAMs
    // Remove animations: scrolls jump, and highlights hold still instead of flashing.
    val reduceMotion = LocalReduceMotion.current
    /** The buffer and composer on screen now, for async results that outlive the ones they started from. */
    val liveSelected by rememberUpdatedState(selected)
    val liveInputState by rememberUpdatedState(inputState)

    // Keyed on the selected buffer because the composer state above is too
    LaunchedEffect(selected) {
        val key = selected.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        snapshotFlow { input }
            .collect { onDraftChanged(key, it.text, it.selection.start) }
    }
    /** Non-null when the user has tapped Reply on a message: cleared after send or cancel. */
    val conversationUi = remember(selected) { ConversationUiState() }
    var pendingReply by conversationUi::pendingReply
    var inputHasFocus by ui::inputHasFocus
    val inputFocus = remember { FocusRequester() }

    // A physical keyboard is attached (Chromebooks, tablets with a keyboard).
    // Typing then goes to the message field wherever focus happens to be.
    val hardwareKeyboard = cfg.keyboard == Configuration.KEYBOARD_QWERTY

    // Pre-fill input with text shared from another app via the system share sheet.
    LaunchedEffect(state.pendingShareText, selected) {
        val shared = state.pendingShareText ?: return@LaunchedEffect
        if (state.pendingShareTarget != null && state.pendingShareTarget != selected) return@LaunchedEffect
        input = TextFieldValue(shared, androidx.compose.ui.text.TextRange(shared.length))
        onShareTextConsumed()
    }

    val inputHistory = remember(selected) { mutableListOf<String>() }
    var historyIndex by conversationUi::historyIndex
    var inputSnapshot by conversationUi::inputSnapshot

    var showColorPicker by rememberSaveable { mutableStateOf(false) }
    // Set when the colour sheet was opened from the selection toolbar: a swatch then colours
    // this range of the input instead of the whole message.
    var colourForSelection by ui::colourForSelection
    LaunchedEffect(showColorPicker) { if (!showColorPicker) colourForSelection = null }
    val formatLabels = listOf(
        stringResource(R.string.format_bold),
        stringResource(R.string.format_italic),
        stringResource(R.string.format_underline),
        stringResource(R.string.format_colour),
        stringResource(R.string.format_clear),
    )
    var selectedFgColor by rememberSaveable { mutableStateOf<Int?>(null) }   // 0-15 or null
    var selectedBgColor by rememberSaveable { mutableStateOf<Int?>(null) }   // 0-15 or null
    var boldActive by rememberSaveable { mutableStateOf(false) }
    var italicActive by rememberSaveable { mutableStateOf(false) }
    var underlineActive by rememberSaveable { mutableStateOf(false) }
    var reverseActive by rememberSaveable { mutableStateOf(false) }
    // Formatting items appended to the input's text menu, after Cut/Copy/Paste. They act on the
    // selection, or on what's typed next when nothing is selected.
    val formatMenu: List<Pair<String, () -> Unit>> = listOf(
        formatLabels[0] to { input = toggleFormat(input, '\u0002') },
        formatLabels[1] to { input = toggleFormat(input, '\u001D') },
        formatLabels[2] to { input = toggleFormat(input, '\u001F') },
        formatLabels[3] to { colourForSelection = input.selection; showColorPicker = true },
        formatLabels[4] to { input = clearFormat(input) },
    )

    // As the phone does follows its 12- or 24-hour setting, read again as the screen is drawn.
    val phone24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val timePattern = state.settings.timePattern(phone24)
    val timeFmt = remember(timePattern) { fail.terrible.dev.heidrun.timeFormatter(timePattern) }

    val selConn = state.connections[selNetId]
    val isChannel = selBufName.firstOrNull()?.let { it in (selConn?.chanTypes ?: LIKELY_CHANNEL_PREFIXES) } == true

    /** True for a one-to-one conversation: not a channel, server or DCC pseudo buffer. */
    val isPrivateMessage = !isChannel &&
        selBufName.isNotBlank() &&
        !selBufName.startsWith("*") &&
        !selBufName.startsWith("DCCCHAT:")

    // "Harden" the nicklist: whenever the nicklist becomes visible, ask the server for a fresh
    // snapshot (throttled in the ViewModel to avoid spamming).
    LaunchedEffect(isWide, state.showNickList, state.selectedBuffer, isChannel, state.settings.portraitNicklistOverlay) {
        if ((isWide || state.settings.portraitNicklistOverlay) && state.showNickList && isChannel) {
            onRefreshNicklist()
        }
    }
    val nicklist = state.nicklists[selected].orEmpty()

    // Map base nick -> display nick (including any mode prefix like @/+/%/&/~)
    // Used for rendering message prefixes like <@User>.
    val nickDisplayByBase = remember(nicklist) {
        nicklist
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .associateBy(
                keySelector = { baseNick(it).lowercase() },
                valueTransform = { it }
            )
    }

    fun displayNick(nick: String): String {
        if (!isChannel) return nick
        return nickDisplayByBase[nick.lowercase()] ?: nick
    }

    val myNick = state.connections[selNetId]?.myNick ?: state.myNick

    /**
     * Nicks offered by Tab and by the @ hint bar: a channel's member list, or the two people
     * in a private message, which has no member list of its own.
     */
    val completionNicks = remember(isChannel, isPrivateMessage, nicklist, selBufName, myNick) {
        when {
            isChannel -> nicklist
            isPrivateMessage -> listOf(selBufName, myNick).filter { it.isNotBlank() }.distinct()
            else -> emptyList()
        }
    }
    val myDisplay = nicklist.firstOrNull { baseNick(it).equals(myNick, ignoreCase = true) }
    val myPrefix = myDisplay?.let { nickPrefix(it) }
    /** True when our highest prefix ranks at or above the one for channel mode [mode] in PREFIX. */
    fun hasRankOf(mode: Char): Boolean {
        val symbols = selConn?.prefixSymbols ?: "~&@%+"
        val mine = myPrefix?.let { symbols.indexOf(it) }?.takeIf { it >= 0 } ?: return false
        val needed = (selConn?.prefixModes ?: "qaohv").indexOf(mode).takeIf { it >= 0 } ?: return false
        return mine <= needed
    }
    val isOp = hasRankOf('o')
    val isHalfOpOrAbove = isOp || hasRankOf('h')
    val canKick  = isChannel && isHalfOpOrAbove
    val canBan   = isChannel && maySetMode('b', isOp, isHalfOpOrAbove)
    val canTopic = isChannel && isHalfOpOrAbove
    val canMode  = isChannel && isHalfOpOrAbove
    val isIrcOper = state.connections[selNetId]?.isIrcOper == true
    val selNetUnproxied = state.networks.firstOrNull { it.id == selNetId }?.proxyType ==
        fail.terrible.dev.heidrun.connection.ProxyType.NONE
    val hasReactionSupport = state.connections[selNetId]?.hasReactionSupport == true
    // draft/metadata-2 display names for this network, keyed by lowercased nick.
    val metadataDisplayNames = state.connections[selNetId]?.displayNames ?: emptyMap()
    // draft/metadata-2 avatars, same keying. Shown only when the user has turned avatars on
    // AND this profile is unproxied - an avatar URL is chosen by the remote user, so
    // fetching it from a Tor/SOCKS profile would bypass the proxy and leak the user's IP
    // (same rule as filehost uploads). Notifications apply the same rule.
    val metadataAvatars: Map<String, String> =
        if (state.settings.avatarsEnabled &&
            state.networks.firstOrNull { it.id == selNetId }?.proxyType ==
                fail.terrible.dev.heidrun.connection.ProxyType.NONE
        ) state.connections[selNetId]?.avatarUrls ?: emptyMap()
        else emptyMap()
    // draft/metadata-2 nick colours (6 hex digits, no #), keyed by lowercased nick.
    // Applied below a manual own-nick override, above the hash colour.
    val metadataColors = state.connections[selNetId]?.nickColors ?: emptyMap()
    // draft/metadata-2 status text, keyed by lowercased nick. Shown as secondary
    // text in the nick list.
    val metadataStatuses = state.connections[selNetId]?.statuses ?: emptyMap()
    // Casefolded nicks currently marked away (from away-notify / WHOX), used to dim
    // their rows in the member list.
    val awayNicks = state.connections[selNetId]?.awayNicks ?: emptySet()
    // Lowercased nicks known to be bots (BOT mode letter in WHO/WHOX, or a bot tag),
    // badged in the member list and nick sheet.
    val botNicks = state.connections[selNetId]?.botNicks ?: emptySet()

    fun networkIconOf(netId: String): String? = state.networkIconFor(netId)
    val currentModeString = if (isChannel) state.buffers[selected]?.modeString else null

    val bgLum = MaterialTheme.colorScheme.background.luminance()
    val minContrast = textContrast()

    // Collect all own nicks across every connected network so the custom colour
    // fires for your nick regardless of which buffer is active.
    val myNickBase = baseNick(myNick).lowercase()
    val allMyNicks = remember(state.connections) {
        state.connections.values
            .mapTo(mutableSetOf()) { baseNick(it.myNick).lowercase() }
            .also { it.add(myNickBase) }  // include the global fallback nick too
    }

    // Sorted base nicks used by nicklistColorMap inside NicklistContent and by
    // the adjacency-nudge logic. Nick colours in messages use a stable hash so
    // they never shift when someone joins or leaves.
    val sortedBaseNicks = remember(nicklist) {
        nicklist
            .map { baseNick(it).lowercase() }
            .filter { it.isNotBlank() }
            .sorted()
    }

    // draft/metadata-2 `color`: 6 hex digits, already validated at ingest. Parsed to
    // an opaque Color, or null if somehow unparseable (belt-and-braces). A colour too
    // close to the theme background (e.g. #000000 on a dark theme) is rejected so the
    // nick doesn't vanish; the caller then falls back to the readable hash colour.
    fun metadataNickColor(base: String): Color? {
        val hex = metadataColors[base] ?: return null
        val c = runCatching { Color("ff$hex".toLong(16)) }.getOrNull() ?: return null
        // Below 4.5:1, the minimum for text, or 7:1 in a high contrast theme, the hash colour is used.
        return if (NickColors.contrast(c, bgLum) < minContrast) null else c
    }

    fun nickColor(nick: String): Color {
        if (!state.settings.colorizeNicks) return Color.Unspecified
        val base = baseNick(nick).lowercase()
        val custom = state.settings.ownNickColorInt
        if (custom != null && base in allMyNicks) return Color(custom)
        // A user's self-chosen colour (via metadata) wins over the hash, but never
        // over your own manual override for your own nick, handled above.
        metadataNickColor(base)?.let { return it }
        // Stable hash-based colour for messages — never changes regardless of who
        // else is in the channel. The nicklist panel uses nicklistColorMap
        // (pre-computed with adjacency nudge) instead.
        return NickColors.colorForNick(base, bgLum, minContrast)
    }

    var showNickSheet by ui::showNickSheet

    var showNickActions by ui::showNickActions
    /** Nick awaiting confirmation before DCC auto-accept is switched on; null when idle. */
    var confirmAutoAcceptFor by ui::confirmAutoAcceptFor
    var selectedNick by ui::selectedNick
    /** Message long-pressed: shown in a small context sheet with Copy / Reply options. */
    var longPressedMessage by ui::longPressedMessage
    // Network, conversation and msgid of a message waiting on "Delete this message?".
    var confirmRedact by ui::confirmRedact
    /** msgid awaiting a typed reaction, or null when the prompt is closed. */
    var customReactionFor by ui::customReactionFor
    // The message whose reactions are being shown, and the reaction picked (null for all).
    var reactionDetails by ui::reactionDetails

    /** When true, message rows show checkboxes for multi-message copy selection. */
    var copyRangeMode by ui::copyRangeMode
    val copiedText = stringResource(R.string.copied)
    val announceCopied = {
        if (android.os.Build.VERSION.SDK_INT < 33) viewModel?.speakNow(copiedText)
    }
    /** IDs of messages checked in copy-range mode. */
    var selectedMsgIds by ui::selectedMsgIds
    // Ids of long messages the user has expanded. Hoisted rather than held inside the row
    // so the choice survives the row being recycled out of the LazyColumn and back.
    var expandedMsgIds by ui::expandedMsgIds

    var showChanOps by ui::showChanOps
    var showIrcOpTools by ui::showIrcOpTools
    var showChanListSheet by ui::showChanListSheet
    var chanListTab by ui::chanListTab
    var opsNick by ui::opsNick
    var opsReason by ui::opsReason
    // Ban mask keyword passed to /ban and /kb: h host (default), n nick, a account, d domain.
    var opsBanType by ui::opsBanType
    val topicUi = remember(selected, topic) { TopicUiState() }
    val topicDraft = remember(selected) { TopicDraft(topic) }
    LaunchedEffect(topicDraft, topic) { topicDraft.follow(topic) }
    var opsTopic by topicDraft::text
    var showTopicQuickEdit by ui::showTopicQuickEdit
    /**
     * Whether the EncryptionDialog is currently open. Owned at this scope so the
     * dropdown menu item can flip it, and so the dialog auto-closes when the user
     * switches buffer (the `remember(selected)` resets it to false).
     */
    var showEncryptionDialog by conversationUi::showEncryptionDialog
    var showChannelSettings by conversationUi::showChannelSettings
    var showLogSearch by ui::showLogSearch
    var showFind by ui::showFind
    // Metadata editor and guided account-registration dialogs. Keyed to the selected
    // network so switching networks dismisses a stale dialog.
    val networkUi = remember(selNetId) { NetworkUiState() }
    var showMetadataEditor by networkUi::showMetadataEditor
    var showRegistration by networkUi::showRegistration
    var topicExpanded by topicUi::topicExpanded
    var topicHasOverflow by topicUi::topicHasOverflow

    var overflowExpanded by ui::overflowExpanded
    var launcherExpanded by ui::launcherExpanded
    var showNotifyList by networkUi::showNotifyList
    var showEmojiPicker by ui::showEmojiPicker
    // Text formatting takes the emoji's place, from wherever it opens.
    LaunchedEffect(showColorPicker) { if (showColorPicker) showEmojiPicker = false }


    // Nick list default settings should only apply in landscape (split pane).
    // In portrait we show the nick list as a temporary bottom sheet when the user taps the icon.
    LaunchedEffect(isWide, selected, isChannel) {
        if (isWide || !isChannel) showNickSheet = false
    }

    // /nlist: the nick list as this screen shows it, beside the chat or as the sheet.
    val nlistWide by rememberUpdatedState(isWide)
    val nlistChannel by rememberUpdatedState(isChannel)
    val nlistPanel by rememberUpdatedState(state.settings.portraitNicklistOverlay)
    val nlistShown by rememberUpdatedState(state.showNickList)
    LaunchedEffect(viewModel) {
        val vm = viewModel ?: return@LaunchedEffect
        vm.nickListRequests.collect { asked ->
            if (nlistWide || nlistPanel) {
                val want = asked ?: !nlistShown
                if (want != nlistShown) onToggleNickList()
                vm.nickListAnswered(want)
            } else {
                // The sheet is for a channel's people only.
                val want = (asked ?: !showNickSheet) && nlistChannel
                if (want && !showNickSheet) onRefreshNicklist()
                showNickSheet = want
                vm.nickListAnswered(want)
            }
        }
    }

    var sendAfterTerms by remember { mutableStateOf(false) }
    fun sendNow() {
        // Spaces at the start are kept, as typed: an indent, or a line that starts with a slash
        // sent as text.
        val t = input.text.trimEnd()
        if (t.isBlank()) return
        // Nothing is sent before the terms of use are agreed to: they're asked for, and what's
        // typed stays in the box, sent once they're agreed to.
        if (viewModel != null && !state.settings.termsAccepted) {
            sendAfterTerms = true
            viewModel.askTerms()
            return
        }

        // Build IRC formatting prefix based on active formatting state
        // Strip any leading IRC formatting bytes from the raw input for command detection.
        // This mirrors the ViewModel's strippedForCommandCheck so we agree on what's a command.
        val isCommand = SlashInput.isCommand(SlashInput.stripLeadingFormatting(t))

        val formattedText = if (isCommand) {
            // Commands: never prepend formatting — the slash must be the first character
            // so the ViewModel can detect and parse it correctly without stripping.
            t
        } else buildString {
            if (boldActive) append("\u0002")
            if (italicActive) append("\u001D")
            if (underlineActive) append("\u001F")
            if (reverseActive) append("\u0016")

            if (selectedFgColor != null) {
                append("\u0003")
                append(selectedFgColor.toString().padStart(2, '0'))
                if (selectedBgColor != null) {
                    append(",")
                    append(selectedBgColor.toString().padStart(2, '0'))
                }
            }

            append(t)
        }

        if (inputHistory.lastOrNull() != t) inputHistory.add(t)
        if (inputHistory.size > 50) inputHistory.removeAt(0)
        historyIndex = -1
        inputSnapshot = ""

        val reply = pendingReply
        input = TextFieldValue("")

        if (reply != null && !isCommand) {
            // Route through reply path so the ViewModel can attach draft/reply tag if supported.
            // Only clear pendingReply once it has actually been consumed, so a slash command
            // typed while a reply is pending doesn't silently discard the reply context.
            pendingReply = null
            onSendReply(
                selNetId,
                selBufName,
                formattedText,
                reply.from ?: "",
                stripIrcFormatting(reply.text).take(100),
                reply.msgId,
            )
        } else {
            // Clear reply context only when there is none pending, or when the user typed
            // a plain message (not a command with a pending reply still active).
            if (reply == null || !isCommand) pendingReply = null
            onSend(formattedText)
        }
    }

    // Agreed to: send what was waiting. Not now: it stays in the box, unsent.
    LaunchedEffect(state.settings.termsAccepted, state.termsPrompt) {
        if (!sendAfterTerms || state.termsPrompt != null) return@LaunchedEffect
        sendAfterTerms = false
        if (state.settings.termsAccepted) sendNow()
    }

    fun openNickActions(nickDisplay: String) {
        selectedNick = baseNick(nickDisplay)
        showNickActions = true
        viewModel?.lookUpNickAway(selectedNick)
    }

    fun mention(nick: String) {
        val newText = if (input.text.isBlank()) "$nick: " else input.text + " $nick"
        input = TextFieldValue(newText, TextRange(newText.length))
    }

    /** Replaces the selection in the message box with [text] and puts the cursor after it. */
    fun insertAtCursor(text: String) {
        val len = input.text.length
        val start = minOf(input.selection.start, input.selection.end).coerceIn(0, len)
        val end = maxOf(input.selection.start, input.selection.end).coerceIn(0, len)
        val newText = input.text.replaceRange(start, end, text)
        input = TextFieldValue(newText, TextRange(start + text.length))
        onTypingChanged(newText)
    }

    @Composable
    fun BufferDrawer(modifier: Modifier = Modifier) {
        BufferDrawerPane(
            modifier = modifier,
            buffersByNet = buffersByNet,
            drawerState = drawerState,
            isWide = isWide,
            networkIconOf = ::networkIconOf,
            onCollapseAllNetworks = onCollapseAllNetworks,
            onMarkAllBuffersRead = onMarkAllBuffersRead,
            onReorderNetworks = onReorderNetworks,
            onSearchFromToolbar = onSearchFromToolbar,
            onSelectBuffer = onSelectBuffer,
            onSend = onSend,
            onToggleNetworkExpanded = onToggleNetworkExpanded,
            scope = scope,
            selNetId = selNetId,
            selected = selected,
            onShowNotifyListChange = { showNotifyList = it },
            splitKey = ::splitBufferKey,
            state = state,
            viewModel = viewModel,
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun NicklistContent(modifier: Modifier = Modifier, nickPaneDp: Dp = Dp.Unspecified) {
        NicklistPane(
            modifier = modifier,
            nickPaneDp = nickPaneDp,
            awayNicks = awayNicks,
            baseNick = ::baseNick,
            bgLum = bgLum,
            botNicks = botNicks,
            metadataAvatars = metadataAvatars,
            metadataDisplayNames = metadataDisplayNames,
            metadataNickColor = ::metadataNickColor,
            nickPrefix = ::nickPrefix,
            nicklist = nicklist,
            sortedBaseNicks = sortedBaseNicks,
            onOpenQuery = { nick -> onSelectBuffer(bufferKey(selNetId, nick)) },
            onWhois = onWhois,
            onMention = { nick -> mention(nick) },
            state = state,
            openNickActions = { n ->
                ui.nickActionsFromList = baseNick(n).lowercase()
                openNickActions(n)
            },
            focusNick = ui.nicklistFocusNick,
        )
    }

    // Fresh listState per buffer — each buffer independently remembers its scroll position.
    val listState = remember(selected) { LazyListState() }
    val srOn = fail.terrible.dev.heidrun.ui.kit.screenReaderOn()

    // Track whether the user has deliberately scrolled up to read history.
    // Reset to false on every buffer switch so new buffers start in auto-scroll mode.
    // Set to true when the list is scrolling AND the user is the one driving it
    // (isScrollInProgress catches both flings and active drags).
    // We detect "scrolled away from bottom" by watching firstVisibleItemIndex: once it
    // goes above 0 during a user-initiated scroll, we latch userScrolledUp = true.
    // Pressing the scroll-to-bottom button resets it.
    var userScrolledUp by conversationUi::userScrolledUp
    // Hoisted out of BoxWithConstraints so the "jump to unread" buttiobn can reference it.
    // -1 means no unread messages to scroll to.
    var unreadScrollTarget by conversationUi::unreadScrollTarget

    // isAtBottom is still needed to drive the scroll-to-bottom button visibility.
    val isAtBottom by remember(selected) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }
    LaunchedEffect(selected) {
        snapshotFlow { isAtBottom }.collect { onViewingLatest(selected, it) }
    }

    // Offered whenever the server can answer and has not said it has nothing older. Not
    // conditional on the buffer holding a message: with nothing to anchor on the ViewModel
    // asks for the server's most recent page instead.
    val selectedBufferHistoryLoading = state.buffers[selected]?.historyLoading ?: false
    val historyBackfillAvailable = run {
        val buf = state.buffers[selected]
        buf != null &&
            !buf.historyExhausted &&
            viewModel?.canLoadOlder(selected) == true
    }

    // Auto-load when the top scrolls into view. Derived from the layout rather than a
    // snapshotFlow over visibleItemsInfo, which recomputes every frame. Requesting is
    // idempotent, so a repeat trigger mid-request is harmless.
    val atOldestLoaded by remember(selected) {
        derivedStateOf {
            val info = listState.layoutInfo
            info.totalItemsCount > 0 &&
                info.visibleItemsInfo.lastOrNull()?.index == info.totalItemsCount - 1
        }
    }
    LaunchedEffect(selected, historyBackfillAvailable) {
        if (!historyBackfillAvailable) return@LaunchedEffect
        snapshotFlow { atOldestLoaded }
            .collect { atTop -> if (atTop) onLoadOlderHistory(selected) }
    }

    // True once the user has jumped/scrolled to the unread marker this session.
    // Distinct from userScrolledUp, the jump-to-unread button should stay visible
    // while the user is scrolling up toward unread messages, not disappear the moment
    // scrolling starts.
    var hasReachedUnread by conversationUi::hasReachedUnread
    // The message the screen reader's focus moves to after a jump, by id or msgid. Cleared a
    // moment later, so the same jump can move it again; not at once, as accessibility events
    // are batched and a flag set and cleared within one batch would never be sent.
    var a11yFocusKey by conversationUi::a11yFocusKey
    LaunchedEffect(a11yFocusKey) {
        if (a11yFocusKey != null) {
            kotlinx.coroutines.delay(1000)
            a11yFocusKey = null
        }
    }
    // When the message actions close, put the screen reader back on that message; after Reply
    // the input has it instead. A dialog or sheet opened from the actions (Delete's question,
    // who reacted, another reaction) keeps focus while it's up; the message gets it back once
    // the last of them closes.
    var actionsMsgId by ui::actionsMsgId
    val actionsChildOpen = confirmRedact != null || customReactionFor != null || reactionDetails != null
    LaunchedEffect(longPressedMessage, actionsChildOpen) {
        val open = longPressedMessage
        if (open != null) {
            if (actionsMsgId == null) ui.replyWhenActionsOpened = pendingReply
            actionsMsgId = open.id
        } else if (actionsMsgId != null && !actionsChildOpen) {
            focusAfterActions(actionsMsgId, ui.replyWhenActionsOpened, pendingReply)?.let { a11yFocusKey = it }
            actionsMsgId = null
            ui.replyWhenActionsOpened = null
        }
    }
    // The nick actions give focus back to the message or user list row they were opened from,
    // unless one of them opened channel tools, which then has it.
    LaunchedEffect(showNickActions) {
        if (!showNickActions) {
            if (!showChanOps) {
                ui.nickActionsFromMsg?.let { a11yFocusKey = it }
                ui.nickActionsFromList?.let { ui.nicklistFocusNick = it }
            }
            ui.nickActionsFromMsg = null
            ui.nickActionsFromList = null
        }
    }
    LaunchedEffect(ui.nicklistFocusNick) {
        if (ui.nicklistFocusNick != null) {
            kotlinx.coroutines.delay(1000)
            ui.nicklistFocusNick = null
        }
    }
    // Other sheets give focus back to where it's wanted next: the message field after choosing a
    // colour or emoji, and the channel tools button after its sheet (or the lists opened from it).
    // The panels in the keyboard's place return focus to the field themselves (ChatComposer).
    ReturnFocusOnClose(showChanOps || showChanListSheet, ui.channelToolsButton)

    // Watch for user-driven scrolls away from the bottom.
    LaunchedEffect(selected) {
        snapshotFlow { listState.isScrollInProgress to listState.firstVisibleItemIndex }
            .collect { (scrolling, idx) ->
                if (scrolling && idx > 0) userScrolledUp = true
                // Only clear the flag once the fling/scroll has fully come to rest at index 0.
                if (!scrolling && idx == 0) userScrolledUp = false
            }
    }

    // On buffer switch: scroll to newest message.
	// Advance readmarker by the ViewModel whenever new
    // messages arrive on a selected buffer (append() > newLastRead when isSelected),
    // and explicitly when the user taps scroll-to-bottom
     LaunchedEffect(selected) {
         // Skip the scroll-to-bottom if a highlight notification is targeting this buffer.
         // Both this effect and the highlight LaunchedEffect fire concurrently on buffer switch;
         // if we scroll to 0 here the buffer-switch scroll can land after the highlight scroll
         // and silently undo it, leaving the user at the bottom instead of the flagged message.
         val highlightTargetsHere = state.pendingHighlightAnchor != null &&
             state.pendingHighlightBufferKey == selected
         if (!highlightTargetsHere) {
             listState.scrollToItem(0)
         }
         // Close the /find overlay when switching to a different buffer (local search only).
         // Global search spans all buffers so stays open while navigating.
         val fo = state.findOverlay
         if (fo != null && !fo.bufferKey.startsWith("GLOBAL:") &&
             fo.bufferKey != selected) {
             onCloseFindOverlay()
         }
     }

    // Auto-scroll to newest when a new message arrives, unless the user has scrolled up.
    // baselineMsgId is captured at buffer-switch time so the first LaunchedEffect execution
    // (same buffer, same lastMsgId) is always a no-op and never races with the switch above.
    val lastMsgId = messages.lastOrNull()?.id
    val baselineMsgId = remember(selected) { lastMsgId }
    // Nor while the screen reader is on a message: moving the list could take that message off
    // the screen, and the screen reader with it, to the message field. Swiping on, or the button
    // to the newest, goes on from there.
    val chatView = androidx.compose.ui.platform.LocalView.current
    val listArea = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
    // Asked for before the frame's layout, which places the new message, so the list shows it in
    // the same layout rather than keeping the line before and scrolling after: a scroll the
    // screen reader didn't make plays its scroll sound, once for every message.
    val followedMsgId = remember(selected) { arrayOf(lastMsgId) }
    SideEffect {
        if (lastMsgId != followedMsgId[0]) {
            followedMsgId[0] = lastMsgId
            if (lastMsgId != baselineMsgId && !userScrolledUp &&
                listArea[0]?.let { screenReaderFocusIsIn(chatView, it) } != true
            ) listState.requestScrollToItem(0)
        }
    }

    val reversedMessages = remember(messages) { messages.reversed() }

    // The jump-to-unread button goes once the first unread message has been on screen, however
    // it got there, and comes back only when another message is the first unread one.
    val firstUnreadId = messages.getOrNull(firstUnreadIndex)?.id
    LaunchedEffect(selected, firstUnreadId) {
        hasReachedUnread = false
        snapshotFlow {
            unreadOnScreen(unreadScrollTarget, listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1)
        }.first { it }
        hasReachedUnread = true
    }

    /**
     * Scrolls to the first unread message and moves the screen reader there, as the Jump to
     * unread button, the setting to open there, and the keys and actions for it do. False when
     * there's nothing unread to jump to.
     */
    fun jumpToFirstUnread(): Boolean {
        val target = unreadScrollTarget
        if (target < 0) return false
        val landOn = firstUnreadMessage(firstUnreadIndex, reversedMessages, target)?.id
        scope.launch {
            runCatching { listState.scrollToItemMotion(reduceMotion, target) }
            userScrolledUp = true
            hasReachedUnread = true
            a11yFocusKey = landOn
        }
        return true
    }

    /** Reads the line at the top of the screen, where paging landed: the newest-first list's last item shown. */
    fun readTopLine() {
        val shown = listState.layoutInfo.visibleItemsInfo.sortedByDescending { it.index }
        for (item in shown) {
            // A line's key holds its id: "S:<id>", and a block's its first line's, "A:<id>".
            val id = (item.key as? String)?.split(':')?.getOrNull(1)?.toLongOrNull() ?: continue
            val m = messages.firstOrNull { it.id == id } ?: continue
            viewModel?.let { it.speakNow(it.reviewSpeech(m), interrupt = true) }
            return
        }
    }

    // Conversations in buffer list order, for moving between them from the keyboard.
    val orderedKeys = state.networks.flatMap { n ->
        buffersByNet[n.id]?.let { g -> listOfNotNull(g.serverKey) + g.others } ?: emptyList()
    }
    SideEffect { viewModel?.conversationOrder = orderedKeys }
    var showSwitcher by ui::showSwitcher
    fun goToRelative(step: Int) {
        if (orderedKeys.isEmpty()) return
        val i = orderedKeys.indexOf(selected)
        val next = orderedKeys[((if (i < 0) 0 else i) + step).mod(orderedKeys.size)]
        onSelectBuffer(next)
    }
    /** The next (or previous) conversation with unread messages; mentions first going forward. */
    fun goToUnread(forward: Boolean) {
        val n = orderedKeys.size
        if (n == 0) return
        val start = orderedKeys.indexOf(selected).coerceAtLeast(0)
        val order = (1..n).map { d -> orderedKeys[(start + if (forward) d else -d).mod(n)] }.filter { it != selected }
        val withMention = order.firstOrNull { (state.buffers[it]?.highlights ?: 0) > 0 }
        val target = (if (forward) withMention else null) ?: order.firstOrNull { (state.buffers[it]?.unread ?: 0) > 0 }
        if (target != null) onSelectBuffer(target)
    }
    /** The first conversation of the next network (Ctrl+X). */
    fun goToNextNetwork() {
        val nets = state.networks.map { it.id }.filter { !buffersByNet[it]?.let { g -> listOfNotNull(g.serverKey) + g.others }.isNullOrEmpty() }
        if (nets.size < 2) return
        val cur = nets.indexOf(splitBufferKey(selected).first)
        val next = nets[((if (cur < 0) 0 else cur) + 1).mod(nets.size)]
        buffersByNet[next]?.let { g -> (listOfNotNull(g.serverKey) + g.others).firstOrNull() }?.let(onSelectBuffer)
    }
    /**
     * Chat-wide keys, on Ctrl, which screen readers leave alone (TalkBack and
     * SandFly hold Alt): Ctrl+1 to Ctrl+0 and Ctrl+Alt+1 to Ctrl+Alt+0 for buffers 1 to 20,
     * Ctrl+N / Ctrl+P to the next or previous, Ctrl+X to the next network, Ctrl+Shift+A to the
     * next with activity, Ctrl+G to go to one by name. Each can be changed in Settings, Keyboard
     * shortcuts. Ctrl+Page Down / Up, Ctrl+(Shift+)Tab and Page Up / Down are fixed.
     */
    fun chatShortcut(ev: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (ev.type != KeyEventType.KeyDown) return false
        val ctrl = ev.isCtrlPressed
        val alt = ev.isAltPressed
        val shift = ev.isShiftPressed
        // Window keys: Alt+1 to Alt+0 are 1 to 10, Alt+Q to Alt+O are 11 to 20 (the
        // modifier can be changed in Settings).
        val settings = state.settings
        val numbers = settings.bufferNumberModifier
        val digit = when (ev.key) {
            Key.One -> 1; Key.Two -> 2; Key.Three -> 3; Key.Four -> 4; Key.Five -> 5
            Key.Six -> 6; Key.Seven -> 7; Key.Eight -> 8; Key.Nine -> 9; Key.Zero -> 10
            else -> 0
        }
        val letter = when (ev.key) {
            Key.Q -> 11; Key.W -> 12; Key.E -> 13; Key.R -> 14; Key.T -> 15
            Key.Y -> 16; Key.U -> 17; Key.I -> 18; Key.O -> 19
            else -> 0
        }
        // 1 to 10 on the number row; 11 to 20 on the letter row (Alt) or the number row with Alt added (Ctrl).
        val windowNumber = when {
            digit > 0 && numbers.matches(ctrl, alt, shift) -> digit
            numbers.upperRowIsLetters && letter > 0 && numbers.matches(ctrl, alt, shift) -> letter
            !numbers.upperRowIsLetters && digit > 0 && numbers.matchesUpper(ctrl, alt, shift) -> digit + 10
            else -> 0
        }
        if (windowNumber > 0) { orderedKeys.getOrNull(windowNumber - 1)?.let(onSelectBuffer); return true }
        // The keys chosen in Settings, Keyboard shortcuts.
        val combo = KeyCombo.of(ctrl, alt, shift, ev.isMetaPressed, ev.key.nativeKeyCode)
        val action = combo?.let { settings.actionFor(it) }
        // A key that cuts, copies or pastes still does while text is selected in the message field.
        val editingKey = combo != null && combo.ctrl && !combo.alt &&
            combo.keyCode in setOf(android.view.KeyEvent.KEYCODE_X, android.view.KeyEvent.KEYCODE_C, android.view.KeyEvent.KEYCODE_V)
        if (action != null && !action.inMessageField && !(editingKey && !input.selection.collapsed)) {
            when (action) {
                ChatAction.NEXT_BUFFER -> goToRelative(1)
                ChatAction.PREV_BUFFER -> goToRelative(-1)
                ChatAction.NEXT_ACTIVE -> goToUnread(true)
                ChatAction.PREV_ACTIVE -> goToUnread(false)
                ChatAction.NEXT_NETWORK -> goToNextNetwork()
                ChatAction.GO_TO -> showSwitcher = true
                ChatAction.UNREAD_SUMMARY -> viewModel?.speakUnreadSummary()
                ChatAction.FIRST_UNREAD -> jumpToFirstUnread()
                ChatAction.NEWEST -> scope.launch { runCatching { listState.scrollToItemMotion(reduceMotion, 0) } }
                ChatAction.OLDEST -> viewModel?.goToOldest(selected)
                ChatAction.STOP_SPEAKING -> viewModel?.stopSpeaking()
                ChatAction.REPEAT_SPEECH -> viewModel?.repeatLastSpeech()
                ChatAction.REVIEW_PREVIOUS, ChatAction.REVIEW_NEXT, ChatAction.REVIEW_NEWEST,
                ChatAction.REVIEW_REPEAT, ChatAction.REVIEW_COPY, ChatAction.SEND -> Unit
            }
            return true
        }
        return when {
            ctrl && ev.key == Key.PageDown -> { goToRelative(1); true }
            ctrl && ev.key == Key.PageUp -> { goToRelative(-1); true }
            ctrl && ev.key == Key.Tab -> { goToRelative(if (shift) -1 else 1); true }
            !ctrl && !alt && (ev.key == Key.PageUp || ev.key == Key.PageDown) -> {
                // The list is newest-first, so older messages are a positive scroll. As far as Page
                // Up and Page Down move says, then the line now at the top is read, as you'd see it.
                val page = listState.layoutInfo.viewportSize.height * state.settings.pageSize.fraction
                scope.launch {
                    runCatching { listState.scrollByMotion(reduceMotion, if (ev.key == Key.PageUp) page else -page) }
                    if (srOn) readTopLine()
                }
                true
            }
            else -> false
        }
    }

    // How a message is read when focused, the same words read-aloud uses.
    val messageSpeech: ((UiMessage) -> String)? = viewModel?.let { vm -> { m: UiMessage -> vm.spokenMessage(m) } }

    // The review cursor: read recent messages without leaving the message field, as the keys
    // and actions below do. It's a place in [messages], oldest first; -1 before the first use.
    var reviewPos by conversationUi::reviewPos
    val noMessagesText = stringResource(R.string.review_none)
    val noOlderText = stringResource(R.string.review_no_older)
    val newestText = stringResource(R.string.review_newest)
    fun reviewSay(i: Int) {
        val m = messages.getOrNull(i) ?: return
        reviewPos = i
        viewModel?.let { it.speakNow(it.reviewSpeech(m), interrupt = true) }
    }
    /** Reads the [n]th newest message. */
    fun reviewLast(n: Int = 1) {
        if (messages.isEmpty()) { viewModel?.speakNow(noMessagesText, interrupt = true); return }
        reviewSay((messages.size - n).coerceAtLeast(0))
    }
    /** Reads the reviewed message again, or the newest when none is yet. */
    fun reviewRepeat() {
        if (reviewPos in messages.indices) reviewSay(reviewPos) else reviewLast(1)
    }
    val reviewClipboard = androidx.compose.ui.platform.LocalContext.current
    /** Copies the reviewed message, or the newest, as "<nick> text", and says so. */
    fun reviewCopy() {
        val m = messages.getOrNull(if (reviewPos in messages.indices) reviewPos else messages.size - 1) ?: run {
            viewModel?.speakNow(noMessagesText, interrupt = true); return
        }
        // With the chat's own nick brackets.
        val style = state.settings.nickStyle
        val text = (m.from?.let { "${style.open}$it${style.close} " } ?: "") + stripIrcFormatting(m.text)
        copyText(reviewClipboard, text, confirmation = null)
        viewModel?.speakNow(copiedText, interrupt = true)
    }
    fun reviewPrevious() {
        val from = if (reviewPos < 0) messages.size else reviewPos
        if (from - 1 < 0) viewModel?.reviewEdge(noOlderText) else reviewSay(from - 1)
    }
    fun reviewNext() {
        if (reviewPos < 0 || reviewPos + 1 >= messages.size) viewModel?.reviewEdge(newestText) else reviewSay(reviewPos + 1)
    }

    // With Open conversations at the first unread message on, switching to a conversation with
    // unread messages lands on the first of them, as Slack and others can, instead of the newest.
    LaunchedEffect(selected) {
        if (!state.settings.openAtFirstUnread) return@LaunchedEffect
        if (state.pendingHighlightAnchor != null && state.pendingHighlightBufferKey == selected) return@LaunchedEffect
        val found = kotlinx.coroutines.withTimeoutOrNull(1_500) {
            snapshotFlow { unreadScrollTarget }.first { it >= 0 }
        }
        if (found != null) jumpToFirstUnread()
    }

    // ── Highlight scroll & flicker ────────────────────────────────────────────
    // When the user taps a notification, state.pendingHighlightAnchor is set to a
    // stable cross-session anchor.  Format: "msgid:<ircId>", "ts:<sec>|<nick>|<text>",
    // or legacy "uiid:<Long>".  We resolve it against the current buffer, scroll to
    // the message and pulse its background 3× so the eye is drawn to it.
    var flickerMsgId by ui::flickerMsgId
    val flickerAlpha = remember { Animatable(0f) }
    // The highlight flashing now, and its flash. The flash runs on its own, so a message arriving
    // meanwhile, which runs the effect below again, doesn't scroll, flash and move the screen
    // reader back to it over and over.
    val highlightFlash = remember { HighlightFlash() }

    // Maps between UiMessage ids and LazyColumn indices, which differ where art blocks merge
    // messages. Filled once displayItems is built; effects keyed on it retry when it arrives.
    var msgIdToDisplayIdxHoisted by ui::msgIdToDisplayIdxHoisted
    var displayIdxToMsgIdHoisted  by remember { mutableStateOf(emptyMap<Int, Long>()) }
    /** IRCv3 msgid String → displayItems index; populated together with [msgIdToDisplayIdxHoisted]. */
    var msgStrToDisplayIdxHoisted by ui::msgStrToDisplayIdxHoisted
    /** IRCv3 msgid String → (from, text) for O(1) reply-quote label rendering. */
    var msgIdToTextHoisted by ui::msgIdToTextHoisted

    // Resolve an anchor to (display index, exact). Uses the display map when populated; before
    // that, falls back to the reversedMessages index, reported as not exact so the caller keeps the
    // anchor and finishes with an exact scroll once the map arrives.
    fun resolveAnchor(anchor: String): Pair<Int, Boolean> {
        fun msgToDisplayIdx(msg: UiMessage?): Pair<Int, Boolean> {
            if (msg == null) return -1 to false
            val mapIdx = msgIdToDisplayIdxHoisted[msg.id]
            if (mapIdx != null) return mapIdx to true
            // Map not yet populated (or this message postdates its last sync) -
            // fall back to the reversedMessages index.
            return reversedMessages.indexOf(msg) to false
        }

        if (anchor.startsWith("msgid:")) {
            val ircId = anchor.removePrefix("msgid:")
            return msgToDisplayIdx(reversedMessages.firstOrNull { it.msgId == ircId })
        }
        if (anchor.startsWith("ts:")) {
            val rest = anchor.removePrefix("ts:")
            val parts = rest.split("|", limit = 3)
            val anchorSec = parts.getOrNull(0)?.toLongOrNull() ?: return -1 to false
            val anchorNick = parts.getOrNull(1)?.lowercase()
            val anchorText = parts.getOrNull(2)?.lowercase().orEmpty()
            val msg = reversedMessages.firstOrNull { m ->
                val deltaSec = kotlin.math.abs(m.timeMs / 1000 - anchorSec)
                // The anchor stored stripIrcFormatting(text); UiMessage.text is RAW (codes intact,
                // stripping happens at render time), so strip here too or any colour/format code in
                // the first 80 chars makes startsWith fail and the tap silently times out.
                deltaSec <= 3 &&
                    m.from?.lowercase() == anchorNick &&
                    stripIrcFormatting(m.text).take(80).lowercase().startsWith(anchorText.take(80))
            }
            return msgToDisplayIdx(msg)
        }
        if (anchor.startsWith("uiid:")) {
            val id = anchor.removePrefix("uiid:").toLongOrNull() ?: return -1 to false
            return msgToDisplayIdx(reversedMessages.firstOrNull { it.id == id })
        }
        return -1 to false
    }

    // Clear pending anchor only when the user manually navigates to a DIFFERENT buffer
    // than the one the notification pointed to. If selected == the anchor's buffer (the
    // normal notification-tap path), do NOT clear. the scroll effect needs it.
    LaunchedEffect(selected) {
        val anchorBuf = state.pendingHighlightBufferKey
        if (state.pendingHighlightAnchor != null &&
            anchorBuf != null && selected != anchorBuf) {
            highlightFlash.job?.cancel()
            flickerMsgId = null
            flickerAlpha.snapTo(0f)
            onHighlightConsumed()
        }
    }

    // Exit copy-range mode whenever the user switches buffer so that stale
    // selectedMsgIds from the previous buffer don't carry over to the new one.
    LaunchedEffect(selected) { ui.closeBufferSheets() }

    // The highlight last scrolled to, so one not yet reached isn't taken as left behind.
    var highlightScrolledTo by remember { mutableStateOf<String?>(null) }
    // Drive scroll and flicker. Re-runs when the anchor changes, the list grows (scrollback
    // finished loading) or the display map arrives. Until msgIdToDisplayIdxHoisted is populated
    // (cold notification tap, first frame), resolveAnchor only has the reversedMessages index,
    // which drifts from the LazyColumn index where art blocks merge messages. That pass scrolls
    // approximately and keeps the anchor alive; only the exact pass after the map syncs flickers
    // and consumes it.
    LaunchedEffect(state.pendingHighlightAnchor, reversedMessages.size, msgIdToDisplayIdxHoisted) {
        val anchor = state.pendingHighlightAnchor ?: return@LaunchedEffect
        // Already there and flashing: a message arriving meanwhile changes nothing.
        if (anchor == highlightFlash.anchor && highlightFlash.job?.isActive == true) return@LaunchedEffect
        val (displayIdx, exact) = resolveAnchor(anchor)
        val age = System.currentTimeMillis() - state.pendingHighlightSetAtMs
        if (displayIdx < 0) {
            if (age > 8_000L) onHighlightConsumed()
            return@LaunchedEffect
        }
        if (displayIdx == 0 && isAtBottom) {
            onHighlightConsumed()
            return@LaunchedEffect
        }
        if (!exact && age <= 8_000L) {
            // Approximate phase: get the user near the target now, finish when the
            // map lands. If the map never arrives (shouldn't happen, but the 8s
            // guard mirrors the unresolvable-anchor timeout), the next pass falls
            // through and completes with the approximate index rather than leaving
            // the anchor to interfere with future taps.
            listState.scrollToItemMotion(reduceMotion, displayIdx)
            highlightScrolledTo = anchor
            return@LaunchedEffect
        }
        listState.scrollToItemMotion(reduceMotion, displayIdx)
        highlightScrolledTo = anchor
        highlightFlash.job?.cancel()
        highlightFlash.anchor = anchor
        // Use the pre-built reverse map for O(1) msgId lookup instead of a linear scan.
        flickerMsgId = displayIdxToMsgIdHoisted[displayIdx]
        // The flash is only seen; move the screen reader there too.
        a11yFocusKey = flickerMsgId
        highlightFlash.job = scope.launch {
            if (reduceMotion) {
                flickerAlpha.snapTo(0.38f)
                delay(1000)
                flickerAlpha.snapTo(0f)
            } else repeat(3) {
                flickerAlpha.animateTo(0.38f, animationSpec = tween(durationMillis = 130))
                flickerAlpha.animateTo(0f,    animationSpec = tween(durationMillis = 220))
            }
            flickerMsgId = null
            onHighlightConsumed()
        }
    }

    // Once the user scrolls back to bottom after reading highlighted history,
    // clear any lingering anchor so it doesn't interfere with future taps.
    // skipFirstIsAtBottom guards against the initial composition where isAtBottom
    // is already true — we must not consume pendingHighlightAnchor before the
    // highlight LaunchedEffect has had a chance to scroll and flicker.
    val skipFirstIsAtBottom = remember { mutableStateOf(true) }
    LaunchedEffect(isAtBottom) {
        if (skipFirstIsAtBottom.value) {
            skipFirstIsAtBottom.value = false
            return@LaunchedEffect
        }
        if (highlightLeftBehind(state.pendingHighlightAnchor, highlightScrolledTo, isAtBottom)) {
            highlightFlash.job?.cancel()
            flickerMsgId = null
            flickerAlpha.snapTo(0f)
            onHighlightConsumed()
        }
    }

    // Scroll when the find overlay navigates to a new result.
    val findOverlay = state.findOverlay
    // The find result last scrolled to by the list's own map, so the list growing doesn't move
    // back to it; until then, the map arriving scrolls again.
    var findScrolledFor by remember { mutableStateOf<Any?>(null) }
    LaunchedEffect(findOverlay?.currentIndex, findOverlay?.bufferKey, selected, msgIdToDisplayIdxHoisted) {
        val ov = findOverlay ?: return@LaunchedEffect
        if (findScrolledFor === ov) return@LaunchedEffect
        val isGlobal = ov.bufferKey.startsWith("GLOBAL:")
        if (!isGlobal && ov.bufferKey != selected) return@LaunchedEffect
        val targetId = ov.matchIds.getOrNull(ov.currentIndex) ?: return@LaunchedEffect
        if (isGlobal) {
            // Find which buffer contains this message.
            val targetKey = state.buffers.entries.firstOrNull { (_, buf) ->
                buf.messages.any { it.id == targetId }
            }?.key
            if (targetKey != null && targetKey != selected) {
                // Navigate to the buffer — scroll will happen on next recompose once
                // selected == targetKey and reversedMessages is updated.
                onSelectBuffer(targetKey)
            } else if (targetKey == selected) {
                findSpot(targetId, msgIdToDisplayIdxHoisted, reversedMessages)?.let { spot ->
                    listState.scrollToItemMotion(reduceMotion, spot.index)
                    a11yFocusKey = targetId
                    if (spot.exact) findScrolledFor = ov
                }
            }
        } else {
            // Focus the match too, so the screen reader reads it, not just the count.
            findSpot(targetId, msgIdToDisplayIdxHoisted, reversedMessages)?.let { spot ->
                listState.scrollToItemMotion(reduceMotion, spot.index)
                a11yFocusKey = targetId
                if (spot.exact) findScrolledFor = ov
            }
        }
    }

    val density = LocalDensity.current

    val uriHandler = LocalUriHandler.current
    val linkCtx = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val (baseWeight, baseStyle) = when (state.settings.chatFontStyle) {
        ChatFontStyle.REGULAR -> FontWeight.Normal to FontStyle.Normal
        ChatFontStyle.BOLD -> FontWeight.Bold to FontStyle.Normal
        ChatFontStyle.ITALIC -> FontWeight.Normal to FontStyle.Italic
        ChatFontStyle.BOLD_ITALIC -> FontWeight.Bold to FontStyle.Italic
    }

    // Held across recompositions: resolving this hits the filesystem for a custom font,
    // and ChatScreen recomposes on every incoming line.
    val chatFontFamily = remember(state.settings.chatFontChoice, state.settings.customChatFontPath) {
        fontFamilyForChoice(state.settings.chatFontChoice, state.settings.customChatFontPath)
    }
    // Art needs equal-width columns: the bundled monospace, unless the chat font is already
    // monospace or a font file the user chose.
    val artFontFamily = remember(state.settings.chatFontChoice, chatFontFamily) {
        when (state.settings.chatFontChoice) {
            FontChoice.MONOSPACE, FontChoice.CUSTOM -> chatFontFamily
            else -> fontFamilyForChoice(FontChoice.MONOSPACE)
        }
    }

    // Held across recompositions so every message Text sees the same instance. A style
    // rebuilt each time is only skippable while it stays equal to the last one, and a
    // freshly built font family breaks that equality, which re-lays-out the whole
    // scrollback on every recomposition.
    val bodyMedium = MaterialTheme.typography.bodyMedium
    val chatLineHeightFactor = state.settings.chatFontLineHeight.coerceIn(0.9f, 2.0f)
    val chatTextStyle = remember(bodyMedium, chatFontFamily, baseWeight, baseStyle, chatLineHeightFactor) {
        bodyMedium.copy(
            fontFamily = chatFontFamily,
            fontWeight = baseWeight,
            fontStyle = baseStyle,
            // Font line height: the leading between the wrapped lines of ONE message.
            lineHeight = bodyMedium.fontSize * chatLineHeightFactor,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.None,
            ),
        )
    }

    // Chat line spacing: the gap between one message and the next, and nothing else.
    // Stored as a fraction of the font size so the steps scale with the font size slider.
    val chatItemGap = with(density) {
        MaterialTheme.typography.bodyMedium.fontSize.toDp() *
            state.settings.chatLineSpacing.coerceIn(0f, 1.5f)
    }

    val linkStyle = SpanStyle(
        color = MaterialTheme.colorScheme.primary,
        textDecoration = TextDecoration.Underline
    )

    val onAnnotationClick: (String, String) -> Unit = { tag, value ->
        when (tag) {
            ANN_URL -> uriHandler.openUriOrToast(linkCtx, value)
            ANN_CHAN -> {
                // Option A: treat #channel as a channel on the currently active network.
                val netId = selNetId.ifBlank { state.activeNetworkId ?: selNetId }
                onSend("/join $value")
                if (netId.isNotBlank()) onSelectBuffer(bufferKey(netId, value))
            }

            ANN_NICK -> {
                if (value.isNotBlank()) openNickActions(value)
            }
        }
    }

    val topBarTitle = if (selBufName == "*server*") selNetName else "$selNetName:$selBufName"

    // Show the channel's modes next to the name. Rendered
    // as a subtitle under the title rather than appended to it.
    val topBarSubtitle = if (isChannel && selBufName != "*server*") {
        state.buffers[selected]?.modeDisplay?.takeIf { it.isNotBlank() }
    } else null

    val topBar: @Composable () -> Unit = {
        ChatTopBar(
            boldActive = boldActive,
            cfg = cfg,
            density = density,
            drawerState = drawerState,
            focusManager = focusManager,
            isChannel = isChannel,
            isIrcOper = isIrcOper,
            isWide = isWide,
            italicActive = italicActive,
            keyboardController = keyboardController,
            launcherExpanded = launcherExpanded,
            onLauncherExpandedChange = { launcherExpanded = it },
            onAbout = onAbout,
            onDisconnect = onDisconnect,
            onEnterFloating = onEnterFloating,
            onExit = onExit,
            onOpenList = onOpenList,
            onOpenNetworks = onOpenNetworks,
            onOpenScripts = onOpenScripts,
            onOpenSettings = onOpenSettings,
            onOpenTransfers = onOpenTransfers,
            onReconnect = onReconnect,
            onRefreshNicklist = onRefreshNicklist,
            onRunLauncher = onRunLauncher,
            onToggleBufferList = onToggleBufferList,
            onToggleNickList = onToggleNickList,
            overflowExpanded = overflowExpanded,
            onOverflowExpandedChange = { overflowExpanded = it },
            reverseActive = reverseActive,
            scope = scope,
            scriptLaunchers = scriptLaunchers,
            selBufName = selBufName,
            selNetId = selNetId,
            selectedBgColor = selectedBgColor,
            selectedFgColor = selectedFgColor,
            onShowChannelSettingsChange = { showChannelSettings = it },
            onShowColorPickerChange = { showColorPicker = it },
            formattingOpen = showColorPicker,
            onShowEncryptionDialogChange = { showEncryptionDialog = it },
            onShowIrcOpToolsChange = { showIrcOpTools = it },
            onShowLogSearchChange = { showLogSearch = it },
            onShowFindChange = { showFind = it },
            onShowMetadataEditorChange = { showMetadataEditor = it },
            showNickSheet = showNickSheet,
            onShowNickSheetChange = { showNickSheet = it },
            onShowNotifyListChange = { showNotifyList = it },
            onShowRegistrationChange = { showRegistration = it },
            state = state,
            topBarSubtitle = topBarSubtitle,
            topBarTitle = topBarTitle,
            underlineActive = underlineActive,
            viewModel = viewModel,
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun MessagesPane(modifier: Modifier = Modifier) {
        ChatMessagesPane(
            modifier = modifier,
            onListPlaced = { listArea[0] = it },
            a11yFocusKey = a11yFocusKey,
            onA11yFocusKeyChange = { a11yFocusKey = it },
            announceCopied = announceCopied,
            artFontFamily = artFontFamily,
            artShownAsText = artShownAsText,
            baseNick = ::baseNick,
            buf = buf,
            canTopic = canTopic,
            chatItemGap = chatItemGap,
            chatTextStyle = chatTextStyle,
            clipboard = clipboard,
            copyRangeMode = copyRangeMode,
            onCopyRangeModeChange = { copyRangeMode = it },
            onCustomReactionForChange = { customReactionFor = it },
            onDisplayIdxToMsgIdHoistedChange = { displayIdxToMsgIdHoisted = it },
            displayNick = ::displayNick,
            findOverlay = findOverlay,
            firstUnreadIndex = firstUnreadIndex,
            flickerAlpha = flickerAlpha,
            flickerMsgId = flickerMsgId,
            focusManager = focusManager,
            hasReachedUnread = hasReachedUnread,
            hasReactionSupport = hasReactionSupport,
            onDeleteMessage = if (state.connections[selNetId]?.hasRedactionSupport == true && selBufName != "*server*") {
                { id: String -> confirmRedact = Triple(selNetId, selBufName, id) }
            } else null,
            historyBackfillAvailable = historyBackfillAvailable,
            isAtBottom = isAtBottom,
            isChannel = isChannel,
            jumpToFirstUnread = ::jumpToFirstUnread,
            keyboardController = keyboardController,
            linkStyle = linkStyle,
            listState = listState,
            onLongPressedMessageChange = { longPressedMessage = it },
            messageSpeech = messageSpeech,
            messages = messages,
            metadataDisplayNames = metadataDisplayNames,
            msgIdToDisplayIdxHoisted = msgIdToDisplayIdxHoisted,
            onMsgIdToDisplayIdxHoistedChange = { msgIdToDisplayIdxHoisted = it },
            msgIdToTextHoisted = msgIdToTextHoisted,
            onMsgIdToTextHoistedChange = { msgIdToTextHoisted = it },
            msgStrToDisplayIdxHoisted = msgStrToDisplayIdxHoisted,
            onMsgStrToDisplayIdxHoistedChange = { msgStrToDisplayIdxHoisted = it },
            myNick = myNick,
            nickColor = ::nickColor,
            onAnnotationClick = onAnnotationClick,
            onCloseFindOverlay = onCloseFindOverlay,
            onFindNavigate = onFindNavigate,
            onLoadOlderHistory = onLoadOlderHistory,
            onMarkRead = onMarkRead,
            peerReadAtMs = peerReadAtMs,
            onPendingReplyChange = { pendingReply = it },
            presenceShown = presenceShown,
            onReactionDetailsChange = { reactionDetails = it },
            reversedMessages = reversedMessages,
            // Only show the separator when the user has scrolled up to read history.
            // At the bottom they can already see new messages, so rendering it there is just noise
            // (and it always appears at the very bottom when there's only one new message).
            showUnreadSeparator = userScrolledUp,
            scope = scope,
            selBufName = selBufName,
            selNetUnproxied = selNetUnproxied,
            selected = selected,
            selectedBufferHistoryLoading = selectedBufferHistoryLoading,
            onShowTopicQuickEditChange = { showTopicQuickEdit = it },
            state = state,
            timeFmt = timeFmt,
            topic = topic,
            topicExpanded = topicExpanded,
            onTopicExpandedChange = { topicExpanded = it },
            topicHasOverflow = topicHasOverflow,
            onTopicHasOverflowChange = { topicHasOverflow = it },
            unreadScrollTarget = unreadScrollTarget,
            onUnreadScrollTargetChange = { unreadScrollTarget = it },
            onUserScrolledUpChange = { userScrolledUp = it },
            viewModel = viewModel,
            ui = ui,
        )
    } // end MessagesPane

	val bottomBar: @Composable () -> Unit = {
        ChatComposer(
            boldActive = boldActive,
            buffersByNet = buffersByNet,
            canBan = canBan,
            canKick = canKick,
            canTopic = canTopic,
            chatTextStyle = chatTextStyle,
            completionNicks = completionNicks,
            draftFor = draftFor,
            focusManager = focusManager,
            formatMenu = formatMenu,
            inputFocus = inputFocus,
            onInputHasFocusChange = { inputHasFocus = it },
            inputHistory = inputHistory,
            isChannel = isChannel,
            italicActive = italicActive,
            liveInputState = { liveInputState },
            liveSelected = { liveSelected },
            messages = messages,
            netName = ::netName,
            networkIconOf = ::networkIconOf,
            nicklist = nicklist,
            onDraftChanged = onDraftChanged,
            onSelectBuffer = onSelectBuffer,
            onSend = onSend,
            onTypingChanged = onTypingChanged,
            selBufName = selBufName,
            selNetId = selNetId,
            selected = selected,
            selectedBgColor = selectedBgColor,
            selectedFgColor = selectedFgColor,
            onShowChanOpsChange = { showChanOps = it },
            // One panel in the keyboard's place at a time.
            onShowEmojiPickerChange = { showEmojiPicker = it; if (it) showColorPicker = false },
            showFormatting = showColorPicker,
            onShowFormattingChange = { showColorPicker = it },
            formattingKeys = {
                TextFormattingKeys(
                    onClearAll = {
                        selectedFgColor = null
                        selectedBgColor = null
                        boldActive = false
                        italicActive = false
                        underlineActive = false
                        reverseActive = false
                    },
                    onClose = { showColorPicker = false },
                )
            },
            formattingPanel = {
                TextFormattingPanel(
                    boldActive = boldActive,
                    onBoldActiveChange = { boldActive = it },
                    chatTextStyle = chatTextStyle,
                    colourForSelection = colourForSelection,
                    input = input,
                    onInputChange = { input = it },
                    italicActive = italicActive,
                    onItalicActiveChange = { italicActive = it },
                    reverseActive = reverseActive,
                    onReverseActiveChange = { reverseActive = it },
                    selectedBgColor = selectedBgColor,
                    onSelectedBgColorChange = { selectedBgColor = it },
                    selectedFgColor = selectedFgColor,
                    onSelectedFgColorChange = { selectedFgColor = it },
                    onClose = { showColorPicker = false },
                    underlineActive = underlineActive,
                    onUnderlineActiveChange = { underlineActive = it },
                )
            },
            emojiPanel = {
                EmojiPanel(
                    onPick = { emoji -> insertAtCursor(emoji) },
                    tone = state.settings.emojiSkinTone,
                    onTone = { t -> onUpdateSettings { copy(emojiSkinTone = t) } },
                )
            },
            onShowEncryptionDialogChange = { showEncryptionDialog = it },
            splitKey = ::splitBufferKey,
            state = state,
            typingNicks = typingNicks,
            underlineActive = underlineActive,
            viewModel = viewModel,
            reviewLast = ::reviewLast,
            reviewNext = ::reviewNext,
            reviewPrevious = ::reviewPrevious,
            reviewRepeat = ::reviewRepeat,
            reviewCopy = ::reviewCopy,
            sendNow = ::sendNow,
            inputState = inputState,
            conversationUi = conversationUi,
            ui = ui,
        )
        } // closes bottomBar

    val scaffoldContent: @Composable (PaddingValues) -> Unit = { padding ->
        if (!isWide) {
            // Portrait: either full-width messages, or split messages + nicklist pane
            // When overlay mode is on, use the persisted showNickList (same as landscape)
            if (state.settings.portraitNicklistOverlay && state.showNickList && isChannel) {
                val density = LocalDensity.current
                val portraitScreenW = windowDp.width
                val portraitScreenWpx = with(density) { portraitScreenW.toPx().coerceAtLeast(1f) }

                val minPortraitNickFrac = 0.20f
                val maxPortraitNickFrac = 0.55f
                var portraitNickFrac by remember(state.settings.portraitNickPaneFrac) {
                    mutableFloatStateOf(
                        state.settings.portraitNickPaneFrac.coerceIn(
                            minPortraitNickFrac,
                            maxPortraitNickFrac
                        )
                    )
                }
                val nickPaneW = (portraitScreenW * portraitNickFrac).coerceIn(
                    70.dp,
                    portraitScreenW * maxPortraitNickFrac
                )

                var portraitDragging by remember { mutableStateOf(false) }
                val portraitDragSt = rememberDraggableState { dxPx ->
                    val dxFrac = dxPx / portraitScreenWpx
                    portraitNickFrac = (portraitNickFrac - dxFrac).coerceIn(
                        minPortraitNickFrac,
                        maxPortraitNickFrac
                    )
                }

                Row(Modifier
                    .fillMaxSize()
                    .padding(padding)) {
                    MessagesPane(Modifier
                        .weight(1f)
                        .fillMaxHeight())

                    // Thin drag handle
                    val portraitStepPx = with(LocalDensity.current) { 16.dp.toPx() }
                    val savePortraitFrac = {
                        val clamped = portraitNickFrac.coerceIn(
                            minPortraitNickFrac,
                            maxPortraitNickFrac
                        )
                        portraitNickFrac = clamped
                        onUpdateSettings { copy(portraitNickPaneFrac = clamped) }
                    }
                    Box(
                        modifier = Modifier
                            // 24 dp to touch, around a 1 dp line: a thin strip is hard to catch.
                            .width(24.dp)
                            .fillMaxHeight()
                            .dpadResize(
                                onLeft = {
                                    portraitNickFrac = (portraitNickFrac + portraitStepPx / portraitScreenWpx)
                                        .coerceIn(minPortraitNickFrac, maxPortraitNickFrac)
                                },
                                onRight = {
                                    portraitNickFrac = (portraitNickFrac - portraitStepPx / portraitScreenWpx)
                                        .coerceIn(minPortraitNickFrac, maxPortraitNickFrac)
                                },
                                onEnd = { savePortraitFrac() },
                            )
                            .resizeHandleSemantics(
                                name = stringResource(R.string.resize_user_list),
                                fraction = portraitNickFrac,
                                range = minPortraitNickFrac..maxPortraitNickFrac,
                                step = portraitStepPx / portraitScreenWpx,
                                onSet = { f ->
                                    portraitNickFrac = f
                                    savePortraitFrac()
                                },
                            )
                            .draggable(
                                orientation = Orientation.Horizontal,
                                state = portraitDragSt,
                                startDragImmediately = true,
                                onDragStarted = { portraitDragging = true },
                                onDragStopped = {
                                    portraitDragging = false
                                    savePortraitFrac()
                                },
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        VerticalDivider(
                            modifier = Modifier.fillMaxHeight(),
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = if (portraitDragging) 0.8f else 0.3f
                            )
                        )
                    }

                    NicklistContent(
                        modifier = Modifier.width(nickPaneW).fillMaxHeight(),
                        nickPaneDp = nickPaneW
                    )
                }
            } else {
                MessagesPane(Modifier
                    .fillMaxSize()
                    .padding(padding))
            }
        } else {

            val density = LocalDensity.current
            val screenWdp = windowDp.width.value.coerceAtLeast(1f)
            val screenW = windowDp.width
            val screenWpx = with(density) { screenW.toPx().coerceAtLeast(1f) }

            val minBufferDp = 130.dp
            val maxBufferDp = 320.dp
            val minNickDp = 110.dp
            val maxNickDp = 280.dp

            val minBufferFrac = (minBufferDp.value / screenWdp).coerceIn(0.10f, 0.60f)
            val maxBufferFrac = (maxBufferDp.value / screenWdp).coerceIn(0.10f, 0.60f)
            val minNickFrac = (minNickDp.value / screenWdp).coerceIn(0.08f, 0.55f)
            val maxNickFrac = (maxNickDp.value / screenWdp).coerceIn(0.08f, 0.55f)

            // Persisted fractions (updated on drag end). Clamped on the way in: the
            // default sits below minNickFrac on purpose (so the pane opens at its
            // narrowest on any screen)
            var bufferFrac by remember(state.settings.bufferPaneFracLandscape, screenWdp) {
                mutableFloatStateOf(
                    state.settings.bufferPaneFracLandscape.coerceIn(minBufferFrac, maxBufferFrac)
                )
            }
            var nickFrac by remember(state.settings.nickPaneFracLandscape, screenWdp) {
                mutableFloatStateOf(
                    state.settings.nickPaneFracLandscape.coerceIn(minNickFrac, maxNickFrac)
                )
            }

            // Subtle "hint" pulse to make split handles discoverable.
            var showResizeHint by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                showResizeHint = true
                delay(1600)
                showResizeHint = false
            }
            // Composed only while hinting: a running infinite transition asks for every frame.
            val handleAlpha = if (showResizeHint && !reduceMotion) {
                val inf = rememberInfiniteTransition(label = "splitHint")
                val pulseAlpha by inf.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 0.85f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(700),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pulseAlpha"
                )
                pulseAlpha
            } else 0.25f

            @Composable
            fun SplitHandle(
                name: String,
                fraction: Float,
                range: ClosedFloatingPointRange<Float>,
                onSet: (Float) -> Unit,
                onDragDeltaPx: (Float) -> Unit,
                onDragEnd: () -> Unit,
            ) {
                var dragging by remember { mutableStateOf(false) }

                val dragState = rememberDraggableState { deltaPx ->
                    onDragDeltaPx(deltaPx)
                }

                // One D-pad step
                val stepPx = with(LocalDensity.current) { 16.dp.toPx() }

                Box(
                    modifier = Modifier
                        // Bigger touch target helps a lot in landscape / gesture navigation.
                        .width(24.dp)
                        .fillMaxHeight()
                        .dpadResize(
                            onLeft = { onDragDeltaPx(-stepPx) },
                            onRight = { onDragDeltaPx(stepPx) },
                            onEnd = onDragEnd,
                        )
                        .resizeHandleSemantics(
                            name = name,
                            fraction = fraction,
                            range = range,
                            step = stepPx / screenWpx,
                            onSet = onSet,
                        )
                        .draggable(
                            orientation = Orientation.Horizontal,
                            state = dragState,
                            startDragImmediately = true,
                            onDragStarted = { dragging = true },
                            onDragStopped = {
                                dragging = false
                                onDragEnd()
                            },
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight(),
                        thickness = 2.dp,
                        color = MaterialTheme.colorScheme.outline.copy(
                            alpha = if (dragging) 0.9f else handleAlpha
                        )
                    )
                }
            }

            val bufferPaneW = (screenW * bufferFrac).coerceIn(minBufferDp, maxBufferDp)
            val nickPaneW = (screenW * nickFrac).coerceIn(minNickDp, maxNickDp)

            // In split-pane mode (landscape), keep side panes above the global input bar.
            // Scaffold's padding already accounts for top/bottom bars.
            Row(Modifier
                .fillMaxSize()
                .padding(padding)) {
                if (state.showBufferList) {
                    Surface(tonalElevation = 1.dp) {
                        BufferDrawer(Modifier
                            .width(bufferPaneW)
                            .fillMaxHeight())
                    }
                    SplitHandle(
                        name = stringResource(R.string.resize_conversation_list),
                        fraction = bufferFrac,
                        range = minBufferFrac..maxBufferFrac,
                        onSet = { f ->
                            bufferFrac = f
                            onUpdateSettings { copy(bufferPaneFracLandscape = f) }
                        },
                        onDragDeltaPx = { dxPx ->
                            val dxFrac = dxPx / screenWpx
                            bufferFrac =
                                (bufferFrac + dxFrac).coerceIn(minBufferFrac, maxBufferFrac)
                        },
                        onDragEnd = {
                            val clamped = bufferFrac.coerceIn(minBufferFrac, maxBufferFrac)
                            bufferFrac = clamped
                            onUpdateSettings { copy(bufferPaneFracLandscape = clamped) }
                        }
                    )
                }

                MessagesPane(Modifier
                    .weight(1f)
                    .fillMaxHeight())

                if (state.showNickList && isChannel) {
                    SplitHandle(
                        name = stringResource(R.string.resize_user_list),
                        fraction = nickFrac,
                        range = minNickFrac..maxNickFrac,
                        onSet = { f ->
                            nickFrac = f
                            onUpdateSettings { copy(nickPaneFracLandscape = f) }
                        },
                        onDragDeltaPx = { dxPx ->
                            // Dragging the boundary right should shrink the nick pane.
                            val dxFrac = dxPx / screenWpx
                            nickFrac = (nickFrac - dxFrac).coerceIn(minNickFrac, maxNickFrac)
                        },
                        onDragEnd = {
                            val clamped = nickFrac.coerceIn(minNickFrac, maxNickFrac)
                            nickFrac = clamped
                            onUpdateSettings { copy(nickPaneFracLandscape = clamped) }
                        }
                    )
                    Surface(tonalElevation = 1.dp) {
                        NicklistContent(
                            modifier = Modifier.width(nickPaneW).fillMaxHeight(),
                            nickPaneDp = nickPaneW
                        )
                    }
                }
            }
        }
    }

    if (showSwitcher) {
        val unreadFmt = @Composable { u: Int, h: Int -> unreadDescription(u, h).takeIf { it.isNotBlank() } }
        val entries = orderedKeys.map { k ->
            val (net, name) = splitBufferKey(k)
            val b = state.buffers[k]
            SwitcherEntry(
                key = k,
                name = if (name == "*server*") (state.networks.firstOrNull { it.id == net }?.name ?: net) else name,
                network = state.networks.firstOrNull { it.id == net }?.name ?: net,
                unread = unreadFmt(b?.unread ?: 0, b?.highlights ?: 0),
            )
        }
        QuickSwitcher(entries, onPick = { k -> showSwitcher = false; onSelectBuffer(k) }, onDismiss = { showSwitcher = false })
    }

    val scaffold: @Composable () -> Unit = {
        Scaffold(
            modifier = Modifier
                .onPreviewKeyEvent { ev -> chatShortcut(ev) }
                // With a physical keyboard, typing anywhere in the chat goes to the message field.
                .typingGoesToMessage(active = { hardwareKeyboard && !inputHasFocus }) { typed ->
                    val start = input.selection.min
                    val end = input.selection.max
                    val text = input.text.substring(0, start) + typed + input.text.substring(end)
                    input = TextFieldValue(text, TextRange(start + 1))
                    onTypingChanged(text)
                    runCatching { inputFocus.requestFocus() }
                }
                // Clear of the navigation bar and of camera cutouts at the sides, as on a cover
                // screen or a phone held sideways.
                .windowInsetsPadding(
                    WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(
                        WindowInsetsSides.Horizontal
                    )
                ),
            topBar = topBar,
            bottomBar = bottomBar,
            snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0),
            content = scaffoldContent,
        )
    }

    // The chat is inside the drawer whether or not the screen is wide, so turning the phone doesn't
    // rebuild it: rebuilt, the message field lost focus and the keyboard closed, such as a braille
    // keyboard that turns the phone to landscape. When wide, the buffers are beside the chat
    // instead, so the drawer is empty, closed, and can't be opened.
    LaunchedEffect(isWide) { if (isWide && !drawerState.isClosed) drawerState.snapTo(DrawerValue.Closed) }
    ModalNavigationDrawer(
        drawerState = drawerState,
        // The bottom bar lists every network and buffer, so the drawer is redundant then: block the
        // swipe-to-open gesture (the drawer button is hidden to match).
        // Also block the open-swipe while the message input has focus: the drawer's
        // drag zone covers the whole screen, so a rightward drag inside the input
        // (moving the cursor, extending a selection) was opening the buffer list
        // instead. Gestures stay enabled while the drawer is OPEN so it can always
        // be swiped closed regardless of focus.
        gesturesEnabled = !isWide && !state.settings.networkTabsAtBottom &&
            (drawerState.isOpen || !inputHasFocus),
        drawerContent = {
            // Match the landscape pane: surface colour at 1 dp tonal elevation, so both drawers
            // are the same shade.
            if (!isWide) ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerTonalElevation = 1.dp,
            ) { BufferDrawer() }
        }
    ) {
        scaffold()
    }

    if (!isWide) {
        // Bottom sheet mode (original behaviour) – only when overlay is disabled
        if (!state.settings.portraitNicklistOverlay && showNickSheet && isChannel) {
            // Named as a pane, so the screen reader says which sheet opened.
            val sheetTitle = stringResource(R.string.chat_user_list)
            ModalBottomSheet(
                modifier = Modifier.semantics { paneTitle = sheetTitle },
                onDismissRequest = {
                    showNickSheet = false
                }
            ) {
                NicklistContent(Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 520.dp))
            }
        }
    }

    ChannelToolsSheet(
        canBan = canBan,
        canKick = canKick,
        canMode = canMode,
        canTopic = canTopic,
        chanListTab = chanListTab,
        onChanListTabChange = { chanListTab = it },
        currentModeString = currentModeString,
        isChannel = isChannel,
        onRefreshChannelModes = onRefreshChannelModes,
        onSend = onSend,
        opsBanType = opsBanType,
        onOpsBanTypeChange = { opsBanType = it },
        opsNick = opsNick,
        onOpsNickChange = { opsNick = it },
        opsReason = opsReason,
        onOpsReasonChange = { opsReason = it },
        opsTopic = opsTopic,
        onOpsTopicChange = { opsTopic = it },
        selBufName = selBufName,
        selNetName = selNetName,
        showChanListSheet = showChanListSheet,
        onShowChanListSheetChange = { showChanListSheet = it },
        showChanOps = showChanOps,
        onShowChanOpsChange = { showChanOps = it },
        topic = topic,
        registeredOnlyMode = selConn?.registeredOnlyMode ?: 'r',
        // What your rank may set, of what the server has.
        maySet = { m -> maySetMode(m, isOp, isHalfOpOrAbove) && selConn?.channelModes?.let { m in it } != false },
    )

    // IRCop tools
    if (showIrcOpTools) {
        IrcOpToolsSheet(netName = selNetName, onSend = onSend, onDismiss = { showIrcOpTools = false })
    }


    ChannelListsSheet(
        canBan = canBan,
        chanListTab = chanListTab,
        onChanListTabChange = { chanListTab = it },
        chatTextStyle = chatTextStyle,
        isChannel = isChannel,
        onSend = onSend,
        scope = scope,
        selBufName = selBufName,
        selNetId = selNetId,
        selNetName = selNetName,
        selected = selected,
        showChanListSheet = showChanListSheet,
        onShowChanListSheetChange = { showChanListSheet = it },
        state = state,
    )

    // Per-target end-to-end encryption dialog. Reached from the overflow menu when
    // the active buffer is a channel or query (the menu entry hides itself on the
    // server buffer because it has no remote correspondent). The dialog itself
    // handles its full lifecycle - generate/import/clear/share/clear - and we just
    // own the open/close state here so that switching buffers auto-closes it via
    // the remember(selected) reset above.
    if (showEncryptionDialog && viewModel != null && selNetId.isNotBlank() && selBufName.isNotBlank()) {
        EncryptionDialog(
            networkId = selNetId,
            target = selBufName,
            viewModel = viewModel,
            onDismiss = { showEncryptionDialog = false },
        )
    }

    // Find in conversation: the text, then the find bar moves through the matches, older ones
    // brought in from the kept history.
    if (showFind && viewModel != null && selected.isNotBlank()) {
        var findText by remember { mutableStateOf(state.findOverlay?.query.orEmpty()) }
        val findFocus = remember { androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(Unit) { runCatching { findFocus.requestFocus() } }
        val go = { viewModel.searchFromToolbar(findText); showFind = false }
        fail.terrible.dev.heidrun.ui.kit.KitDialog(
            title = stringResource(R.string.menu_find),
            onDismiss = { showFind = false },
            confirm = fail.terrible.dev.heidrun.ui.kit.DialogAction(stringResource(R.string.find_go)) { go() },
            contentTakesFocus = true,
        ) {
            fail.terrible.dev.heidrun.ui.kit.KitField(
                value = findText,
                onValueChange = { findText = it },
                label = stringResource(R.string.find_text),
                hint = stringResource(R.string.find_empty_hint),
                modifier = Modifier.focusRequester(findFocus),
                imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                onImeAction = { go() },
            )
        }
    }

    if (showLogSearch && viewModel != null) {
        LogSearchDialog(
            viewModel = viewModel,
            bufferKey = selected.takeIf { it.isNotBlank() && selBufName.isNotBlank() },
            // As the conversation is named in its title bar: a server conversation by its network.
            bufferName = selBufName.takeIf { it.isNotBlank() }?.let { bufferLabel(selected, state.networks) },
            loggingEnabled = state.settings.loggingEnabled,
            onDismiss = { showLogSearch = false },
            keepHistory = state.settings.keepHistory,
        )
    }

    if (showChannelSettings && viewModel != null && selected.isNotBlank()) {
        val (selNet, selName) = fail.terrible.dev.heidrun.splitBufferKey(selected)
        val netName = state.networks.firstOrNull { it.id == selNet }?.name ?: selNet
        // Just this conversation, with the export's options.
        var exporting by remember { mutableStateOf(false) }
        if (exporting) HistoryExportDialog(
            title = stringResource(R.string.setting_history_export),
            only = fail.terrible.dev.heidrun.ClosedConversation(selNet, selName, netName),
            choices = emptyList(),
            onExport = { uri, e -> viewModel.exportHistory(uri, e) },
            onDismiss = { exporting = false },
        )
        // Offered only when something of it is kept.
        val hasKept by androidx.compose.runtime.produceState(false, selected) { value = viewModel.hasKeptHistory(selected) }
        ChannelSettingsDialog(
            name = selBufName,
            isChannel = isChannel,
            prefs = viewModel.channelPrefsFor(selected),
            globalEvents = state.settings.eventPrefs(),
            onSave = { p ->
                viewModel.setChannelPrefs(selected, p)
                showChannelSettings = false
            },
            onDismiss = { showChannelSettings = false },
            onExportHistory = if (!hasKept) null else ({ exporting = true }),
        )
    }

    if (showMetadataEditor && viewModel != null && selNetId.isNotBlank()) {
        MetadataEditorDialog(
            networkId = selNetId,
            viewModel = viewModel,
            onDismiss = { showMetadataEditor = false },
        )
    }

    if (showRegistration && viewModel != null && selNetId.isNotBlank()) {
        RegistrationDialog(
            networkId = selNetId,
            viewModel = viewModel,
            onDismiss = { showRegistration = false },
        )
    }

    confirmRedact?.let { (net, buf, msgId) ->
        ConfirmDialog(
            title = stringResource(R.string.chat_delete_confirm_title),
            body = stringResource(R.string.chat_delete_confirm_body),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                viewModel?.redactMessage(net, buf, msgId)
                confirmRedact = null
            },
            onDismiss = { confirmRedact = null },
        )
    }

    // Typed reaction: draft/react carries arbitrary text, not just emoji.
    customReactionFor?.let { reactMsgId ->
        CustomReactionDialog(
            key = reactMsgId,
            onSend = { text -> onSendReaction(reactMsgId, text, false) },
            onDismiss = { customReactionFor = null },
            tone = state.settings.emojiSkinTone,
            onTone = { t -> onUpdateSettings { copy(emojiSkinTone = t) } },
        )
    }

    // Topic quick-edit dialog appears when an op long-presses the topic bar.
    if (showTopicQuickEdit && canTopic) {
        val editDraft = remember { TopicDraft(topic) }
        LaunchedEffect(topic) { editDraft.follow(topic) }
        var editTopicText by editDraft::text
        KitDialog(
            title = stringResource(R.string.topic_edit_title),
            onDismiss = { showTopicQuickEdit = false },
            confirm = DialogAction(stringResource(R.string.topic_set)) {
                // One line: what follows a line break would be said in the channel.
                val t = fail.terrible.dev.heidrun.oneLine(editTopicText).trim()
                onSend("/topic $selBufName $t")
                showTopicQuickEdit = false
            },
        ) {
            KitField(
                value = editTopicText,
                onValueChange = { editTopicText = it },
                label = stringResource(R.string.topic_edit_label),
                singleLine = false,
                maxLines = 4,
            )
        }
    }

    // Who reacted to a message. Read from the buffer each time, so it follows reactions
    // arriving while it is open, and closes once the message has none left.
    reactionDetails?.let { target ->
        val reacted = remember(messages, target.messageId) {
            messages.firstOrNull { it.id == target.messageId }
        }
        if (reacted == null || reacted.reactions.isEmpty()) {
            LaunchedEffect(target) { reactionDetails = null }
        } else {
            ReactionDetailsSheet(
                reactions = reacted.reactions,
                selected = target.reaction?.takeIf { it in reacted.reactions },
                onSelect = { r -> reactionDetails = target.copy(reaction = r) },
                myNick = myNick,
                nickLabel = ::displayNick,
                nickColor = ::nickColor,
                displayName = { n ->
                    val b = baseNick(n)
                    metadataDisplayNames[b.lowercase()]?.takeIf { !it.equals(b, ignoreCase = true) }
                },
                onNickClick = { n ->
                    reactionDetails = null
                    openNickActions(n)
                },
                onDismiss = { reactionDetails = null },
            )
        }
    }

    // Message long-press context sheet; Copy and Reply actions.
    val ctxMsg = longPressedMessage
    MessageActionsSheet(
        ctxMsg = ctxMsg,
        state = state,
        viewModel = viewModel,
        scope = scope,
        snackbarHostState = snackbarHostState,
        selNetId = selNetId,
        selBufName = selBufName,
        myNick = myNick,
        hasReactionSupport = hasReactionSupport,
        uriHandler = uriHandler,
        clipboard = clipboard,
        onSendReaction = onSendReaction,
        onSend = onSend,
        announceCopied = announceCopied,
        longPressedMessage = longPressedMessage,
        onLongPressedMessageChange = { longPressedMessage = it },
        selectedMsgIds = selectedMsgIds,
        onSelectedMsgIdsChange = { selectedMsgIds = it },
        reactionDetails = reactionDetails,
        onReactionDetailsChange = { reactionDetails = it },
        pendingReply = pendingReply,
        onPendingReplyChange = { pendingReply = it },
        customReactionFor = customReactionFor,
        onCustomReactionForChange = { customReactionFor = it },
        copyRangeMode = copyRangeMode,
        onCopyRangeModeChange = { copyRangeMode = it },
        confirmRedact = confirmRedact,
        onConfirmRedactChange = { confirmRedact = it },
    )

    if (showNotifyList && viewModel != null && selNetId.isNotBlank()) {
        val conn = state.connections[selNetId]
        NotifyListDialog(
            networkName = selNetName,
            nicks = state.networks.firstOrNull { it.id == selNetId }?.notifyList.orEmpty(),
            status = { nick -> conn?.watchStatus(nick) },
            connected = conn?.connected == true,
            monitorAvailable = conn?.monitorSupported,
            alertsOn = state.settings.notifyListAlerts,
            onToggleAlerts = { on -> onUpdateSettings { copy(notifyListAlerts = on) } },
            onAdd = { nick -> viewModel.addToNotifyList(selNetId, nick) },
            onRemove = { nick -> viewModel.removeFromNotifyList(selNetId, nick) },
            onOpenQuery = { nick ->
                showNotifyList = false
                onSelectBuffer(viewModel.bufferKeyFor(selNetId, nick))
            },
            onDismiss = { showNotifyList = false },
        )
    }

    confirmAutoAcceptFor?.let { pendingNick ->
        // Accepting files without asking is a risk, so it's marked as one, with focus on Cancel.
        ConfirmDialog(
            title = stringResource(R.string.dcc_auto_confirm_title, pendingNick),
            body = stringResource(R.string.dcc_auto_confirm_body, pendingNick),
            confirmLabel = stringResource(R.string.dcc_auto_confirm_ok),
            onConfirm = {
                onSetDccAutoAccept(selNetId, pendingNick, true)
                confirmAutoAcceptFor = null
                showNickActions = false
            },
            onDismiss = { confirmAutoAcceptFor = null },
            icon = Icons.Default.Warning,
        )
    }

    NickActionsSheet(
        awayNicks = awayNicks,
        botNicks = botNicks,
        canBan = canBan,
        canKick = canKick,
        canMode = canMode,
        canGiveOp = isOp,
        confirmAutoAcceptFor = confirmAutoAcceptFor,
        onConfirmAutoAcceptForChange = { confirmAutoAcceptFor = it },
        isChannel = isChannel,
        mention = ::mention,
        metadataAvatars = metadataAvatars,
        metadataDisplayNames = metadataDisplayNames,
        metadataStatuses = metadataStatuses,
        myNick = myNick,
        nickDisplayByBase = nickDisplayByBase,
        nickPrefix = ::nickPrefix,
        onDccChat = onDccChat,
        onDccSendFile = onDccSendFile,
        onIgnoreNick = onIgnoreNick,
        onIgnoreNotifications = onIgnoreNotifications,
        onSelectBuffer = onSelectBuffer,
        onSend = onSend,
        onSetDccAutoAccept = onSetDccAutoAccept,
        onUnignoreNick = onUnignoreNick,
        onUnignoreNotifications = onUnignoreNotifications,
        onWhois = onWhois,
        opsNick = opsNick,
        onOpsNickChange = { opsNick = it },
        opsReason = opsReason,
        onOpsReasonChange = { opsReason = it },
        selBufName = selBufName,
        selNetId = selNetId,
        selectedNick = selectedNick,
        showChanOps = showChanOps,
        onShowChanOpsChange = { showChanOps = it },
        showNickActions = showNickActions,
        onShowNickActionsChange = { showNickActions = it },
        state = state,
        viewModel = viewModel,
    )
}

/**
 * True when the highlight a notification asked for, [anchor], is left behind on coming back to
 * the bottom, and can go: only once it was scrolled to, [scrolledTo]. Before, being at the bottom
 * is only where a conversation opened from the notification starts.
 */
internal fun highlightLeftBehind(anchor: String?, scrolledTo: String?, isAtBottom: Boolean): Boolean =
    isAtBottom && anchor != null && anchor == scrolledTo

/** The highlight being flashed, [anchor], and the flash, so new messages arriving don't start it over. */
private class HighlightFlash {
    var anchor: String? = null
    var job: kotlinx.coroutines.Job? = null
}
