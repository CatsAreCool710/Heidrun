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

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.IntegrationInstructions
import androidx.compose.material.icons.filled.RecentActors
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fail.terrible.dev.heidrun.bouncerOf
import fail.terrible.dev.heidrun.bufferKey
import fail.terrible.dev.heidrun.canLoadOlder
import fail.terrible.dev.heidrun.loadOlderAndSay
import fail.terrible.dev.heidrun.moveBufferPin
import fail.terrible.dev.heidrun.openLinks
import fail.terrible.dev.heidrun.openMentions
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.pinnedInNetwork
import fail.terrible.dev.heidrun.requestClose
import fail.terrible.dev.heidrun.sendSojuChannelUpdate
import fail.terrible.dev.heidrun.serverSupportsAccountReg
import fail.terrible.dev.heidrun.serverSupportsMetadata
import fail.terrible.dev.heidrun.setBufferPinned
import fail.terrible.dev.heidrun.splitBufferKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.Density
import fail.terrible.dev.heidrun.ui.kit.SymbolIcon
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.opensMenu

/** The chat screen's top bar: the conversation's name, its status, and the actions and menus. Moved from ChatScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatTopBar(
    boldActive: Boolean,
    cfg: Configuration,
    density: Density,
    drawerState: androidx.compose.material3.DrawerState,
    focusManager: androidx.compose.ui.focus.FocusManager,
    isChannel: Boolean,
    isIrcOper: Boolean,
    isWide: Boolean,
    italicActive: Boolean,
    keyboardController: androidx.compose.ui.platform.SoftwareKeyboardController?,
    launcherExpanded: Boolean,
    onLauncherExpandedChange: (Boolean) -> Unit,
    onAbout: () -> Unit,
    onDisconnect: () -> Unit,
    onEnterFloating: Function0<Unit>?,
    onExit: () -> Unit,
    onOpenList: () -> Unit,
    onOpenNetworks: () -> Unit,
    onOpenScripts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTransfers: () -> Unit,
    onReconnect: () -> Unit,
    onRefreshNicklist: () -> Unit,
    onRunLauncher: (String) -> Unit,
    onToggleBufferList: () -> Unit,
    onToggleNickList: () -> Unit,
    overflowExpanded: Boolean,
    onOverflowExpandedChange: (Boolean) -> Unit,
    reverseActive: Boolean,
    scope: kotlinx.coroutines.CoroutineScope,
    scriptLaunchers: List<Pair<String, String>>,
    selBufName: String,
    selNetId: String,
    selectedBgColor: Int?,
    selectedFgColor: Int?,
    onShowChannelSettingsChange: (Boolean) -> Unit,
    onShowColorPickerChange: (Boolean) -> Unit,
    /** Whether Text formatting is open, which its button closes. */
    formattingOpen: Boolean = false,
    onShowEncryptionDialogChange: (Boolean) -> Unit,
    onShowIrcOpToolsChange: (Boolean) -> Unit,
    onShowLogSearchChange: (Boolean) -> Unit,
    onShowFindChange: (Boolean) -> Unit = {},
    onShowMetadataEditorChange: (Boolean) -> Unit,
    showNickSheet: Boolean,
    onShowNickSheetChange: (Boolean) -> Unit,
    onShowNotifyListChange: (Boolean) -> Unit,
    onShowRegistrationChange: (Boolean) -> Unit,
    state: UiState,
    topBarSubtitle: String?,
    topBarTitle: String,
    underlineActive: Boolean,
    viewModel: fail.terrible.dev.heidrun.IrcViewModel?,
) {
    // The soju channel options dialog, by the buffer key of the channel it was opened on.
    var sojuChannelOpen by remember { mutableStateOf<String?>(null) }
    sojuChannelOpen?.let { key ->
        SojuChannelDialog(
            channel = key.substringAfter("::"),
            onApply = { cmd -> sojuChannelOpen = null; viewModel?.sendSojuChannelUpdate(key, cmd) },
            onDismiss = { sojuChannelOpen = null },
        )
    }
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val imeInsets = WindowInsets.ime
    // A menu opened over the keyboard is placed in the space above it and stays there once the
    // keyboard closes, covering the top bar. Close the keyboard first, then open the menu.
    fun openMenu(open: () -> Unit) {
        if (imeInsets.getBottom(density) == 0) {
            open()
            return
        }
        keyboardController?.hide()
        focusManager.clearFocus()
        scope.launch {
            var waitedMs = 0
            while (imeInsets.getBottom(density) > 0 && waitedMs < 600) {
                delay(16)
                waitedMs += 16
            }
            open()
        }
    }
    val compact = state.settings.compactMode
    val barHeight = when {
        cfg.orientation == Configuration.ORIENTATION_LANDSCAPE -> if (compact) 40.dp else 44.dp
        compact -> 40.dp
        else -> 50.dp
    }
    // Compact mode slims the bar: smaller icon-button touch targets, smaller
    // accent buttons + glyphs, tighter spacing and a smaller title.
    val iconBtnSize  = if (compact) 36.dp else 40.dp   // ☰ and ⋮ buttons
    val accentBtnSize = if (compact) 22.dp else 25.dp  // colour + nicklist buttons
    val accentGlyphSize = if (compact) 16.dp else 20.dp
    val barHPadding  = if (compact) 2.dp else 4.dp
    val barSpacing   = if (compact) 2.dp else 4.dp
    val titleStyle   = if (compact) MaterialTheme.typography.titleSmall
                       else MaterialTheme.typography.titleMedium

    val cs = MaterialTheme.colorScheme
    val topBarBrush = remember(cs) {
        Brush.verticalGradient(
            listOf(
                cs.surfaceColorAtElevation(6.dp),
                cs.surface
            )
        )
    }

    Surface(
        tonalElevation = 2.dp,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .background(topBarBrush)
    ) {
        Column(Modifier.fillMaxWidth()) {
            // Keep content below the system status bar without making the app bar itself overly tall.
            Spacer(Modifier.height(topInset))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = barHeight)
                    .padding(horizontal = barHPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(barSpacing)
            ) {
                // A Box rather than an IconButton: IconButton enforces a 48dp minimum
                // touch target, which overflows a bar shorter than that and is clipped
                // by it, taking the top and bottom of the focus ring with it.
                if (isWide) {
                    BarIconButton(
                        size = iconBtnSize,
                        onClick = onToggleBufferList,
                    ) { MentionsDot(state.unseenMentions > 0) { SymbolIcon("☰", stringResource(R.string.conversation_list_button)) } }
                } else if (!state.settings.networkTabsAtBottom) {
                    // The bottom bar replaces the drawer in this mode, so drop the opener.
                    BarIconButton(
                        size = iconBtnSize,
                        onClick = { scope.launch { drawerState.open() } },
                    ) { MentionsDot(state.unseenMentions > 0) { SymbolIcon("☰", stringResource(R.string.conversation_list_button)) } }
                }

                Column(Modifier.weight(1f)) {
                    Text(
                        text = topBarTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                        // Line height tightened to its own font size: the default leading
                        // would push the two-line stack past the fixed bar height at
                        // larger system font scales.
                        style = titleStyle.copy(lineHeight = titleStyle.fontSize * 1.1f),
                    )
                    // Do not disturb shares the second line with the modes, so the bar keeps its height.
                    val dndNote = if (fail.terrible.dev.heidrun.dndOn(state.settings.dndUntilMs)) stringResource(R.string.dnd_title) else null
                    val modesNote = topBarSubtitle?.let { stringResource(R.string.chat_modes_label, it) }
                    if (dndNote != null || modesNote != null) {
                        Text(
                            text = listOfNotNull(dndNote, modesNote).joinToString(", "),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall.copy(lineHeight = 12.sp),
                            color = LocalContentColor.current.copy(alpha = 0.7f),
                        )
                    }
                }

                // Colour/formatting picker button. No background: the sweep gradient
                // is painted onto the FormatColorText glyph itself (SrcAtop over an
                // offscreen layer masks it to the icon shape). When formatting is
                // active, the B/I/U/A indicator is tinted with the selected foreground
                // colour if one is set, else the same sweep brush.
                run {
                    val colorInteraction = remember { MutableInteractionSource() }
                    val colorPressed by colorInteraction.collectIsPressedAsState()
                    val hasActiveFormatting =
                        selectedFgColor != null || selectedBgColor != null ||
                                boldActive || italicActive || underlineActive || reverseActive
                    val formattingLabel = stringResource(R.string.chat_text_formatting)
                    val activeStyles = listOfNotNull(
                        if (boldActive) stringResource(R.string.format_bold) else null,
                        if (italicActive) stringResource(R.string.format_italic) else null,
                        if (underlineActive) stringResource(R.string.format_underline) else null,
                        if (selectedFgColor != null) stringResource(R.string.chat_text_colour) else null,
                        if (selectedBgColor != null) stringResource(R.string.chat_bg_colour) else null,
                    ).joinToString(", ")
                    val fontSweep = remember {
                        Brush.sweepGradient(
                            colors = listOf(
                                Color(0xFFFF6B6B),
                                Color(0xFFFFE66D),
                                Color(0xFF4ECDC4),
                                Color(0xFF45B7D1),
                                Color(0xFFDDA0DD),
                                Color(0xFFFF6B6B)
                            )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(accentBtnSize)
                            .scale(if (colorPressed) 0.92f else 1f)
                            .focusHighlight(CircleShape)
                            .clickable(
                                role = Role.Button,
                                interactionSource = colorInteraction,
                                indication = ripple(bounded = false),
                                onClick = { onShowColorPickerChange(!formattingOpen) }
                            )
                            // One name whatever it shows: the B/I/U indicator would read as letters.
                            .clearAndSetSemantics {
                                contentDescription = formattingLabel
                                role = Role.Button
                                if (activeStyles.isNotEmpty()) stateDescription = activeStyles
                                onClick { onShowColorPickerChange(!formattingOpen); true }
                                // Open or closed, said as the state, as a drop-down's is.
                                if (formattingOpen) collapse { onShowColorPickerChange(false); true }
                                else expand { onShowColorPickerChange(true); true }
                            }
                            .padding(4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hasActiveFormatting) {
                            val activeFg = selectedFgColor?.let { mircColor(it) }
                            Text(
                                text = buildString {
                                    if (boldActive) append("B")
                                    if (italicActive) append("I")
                                    if (underlineActive) append("U")
                                }.ifEmpty { "A" },
                                color = activeFg ?: MaterialTheme.colorScheme.primary,
                                fontWeight = if (boldActive) FontWeight.Bold else FontWeight.Medium,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontStyle = if (italicActive) FontStyle.Italic else FontStyle.Normal,
                                    textDecoration = if (underlineActive) TextDecoration.Underline else TextDecoration.None
                                )
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.FormatColorText,
                                contentDescription = stringResource(R.string.chat_text_formatting),
                                tint = Color.Black,   // opaque base; replaced by the gradient below
                                modifier = Modifier
                                    .size(accentGlyphSize)
                                    .graphicsLayer {
                                        compositingStrategy = CompositingStrategy.Offscreen
                                        alpha = if (colorPressed) 0.7f else 1f
                                    }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(brush = fontSweep, blendMode = BlendMode.SrcAtop)
                                    }
                            )
                        }
                    }
                }

                // Nicklist button. No background: flat theme-tinted icon (dimmed to
                // 40% when the current buffer isn't a channel, so it still reads as
                // unavailable now that the coloured pill is gone).
                run {
                    val nicklistInteraction = remember { MutableInteractionSource() }
                    val nicklistPressed by nicklistInteraction.collectIsPressedAsState()
                    // Whether the list is showing, as a pane or as the sheet: read as expanded or
                    // collapsed, the usual state for a button that shows and hides a panel.
                    val nicklistShown = if (isWide || state.settings.portraitNicklistOverlay) state.showNickList else showNickSheet
                    val toggleNickList = {
                        if (isWide || state.settings.portraitNicklistOverlay) {
                            onToggleNickList()
                        } else {
                            val next = !showNickSheet
                            onShowNickSheetChange(next)
                            if (next) onRefreshNicklist()
                        }
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(accentBtnSize)
                            .scale(if (nicklistPressed) 0.92f else 1f)
                            .alpha(if (isChannel) 1f else 0.4f)
                            .then(
                                if (isChannel) {
                                    Modifier.focusHighlight(CircleShape).semantics {
                                        if (nicklistShown) collapse { toggleNickList(); true }
                                        else expand { toggleNickList(); true }
                                    }.clickable(
                                        role = Role.Button,
                                        interactionSource = nicklistInteraction,
                                        indication = ripple(bounded = false),
                                        onClick = toggleNickList,
                                    )
                                } else Modifier.semantics(mergeDescendants = true) {
                                    // Read as a disabled button, not only shown faded.
                                    role = Role.Button
                                    disabled()
                                }
                            )
                            .padding(4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RecentActors,
                            contentDescription = stringResource(R.string.chat_user_list),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                .copy(alpha = if (nicklistPressed) 0.6f else 1f),
                            modifier = Modifier.size(accentGlyphSize)
                        )
                    }
                }

                if (scriptLaunchers.isNotEmpty()) {
                    Box {
                        BarIconButton(
                            size = iconBtnSize,
                            onClick = { openMenu { onLauncherExpandedChange(true) } },
                            modifier = Modifier.opensMenu(launcherExpanded) { open ->
                                if (open) openMenu { onLauncherExpandedChange(true) } else onLauncherExpandedChange(false)
                            },
                            initialFocus = false,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.IntegrationInstructions,
                                 contentDescription = stringResource(R.string.chat_cd_launch_scripts),
                                 tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                 modifier = Modifier.size(accentGlyphSize)
                            )
                        }
                        DropdownMenu(
                            expanded = launcherExpanded,
                            onDismissRequest = { onLauncherExpandedChange(false) }
                        ) {
                            scriptLaunchers.forEach { (label, command) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                                 onClick = { onLauncherExpandedChange(false); onRunLauncher(command) }
                                )
                            }
                        }
                    }
                }

                Box {
                    BarIconButton(
                        size = iconBtnSize,
                        onClick = { openMenu { onOverflowExpandedChange(true) } },
                        modifier = Modifier.opensMenu(overflowExpanded) { open ->
                            if (open) openMenu { onOverflowExpandedChange(true) } else onOverflowExpandedChange(false)
                        },
                        initialFocus = false,
                    ) { SymbolIcon("⋮", stringResource(R.string.more_actions_button)) }
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { onOverflowExpandedChange(false) }
                    ) {
                        // The menu
                        data class MenuEntry(
                            val label: String,
                            val enabled: Boolean = true,
                            /** Starts a group: a divider is drawn above it. */
                            val groupStart: Boolean = false,
                            val onClick: () -> Unit,
                        )

                        // In groups, a divider above each that has anything in it: this conversation's
                        // own first, as they're what the menu is opened for most; then finding things;
                        // then the network; then Heidrun's own, as Android menus end; and Exit last.
                        val conversation = mutableListOf<MenuEntry>()
                        val finding = mutableListOf<MenuEntry>()
                        val network = mutableListOf<MenuEntry>()
                        val app = mutableListOf<MenuEntry>()
                        // Encryption is only meaningful for channel/query buffers, not the
                        // *server*/*status* tab. selNetId can be blank if no networks exist
                        // yet; viewModel can be null in preview/test.
                        if (viewModel != null &&
                            selNetId.isNotBlank() &&
                            selBufName.isNotBlank() &&
                            selBufName != "*server*" &&
                            selBufName != "*status*"
                        ) {
                            conversation += MenuEntry(stringResource(
                                if (isChannel) R.string.menu_channel_settings else R.string.menu_conversation_settings
                            )) { onOverflowExpandedChange(false); onShowChannelSettingsChange(true) }
                            conversation += MenuEntry(stringResource(R.string.menu_secure_chat)) { onOverflowExpandedChange(false); onShowEncryptionDialogChange(true) }
                            val selKey = bufferKey(selNetId, selBufName)
                            val selPinned = state.channelPrefs[fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor(selKey)]?.pinned == true
                            conversation += MenuEntry(stringResource(if (selPinned) R.string.menu_unpin else R.string.menu_pin)) {
                                onOverflowExpandedChange(false); viewModel.setBufferPinned(selKey, !selPinned)
                            }
                            if (selPinned) {
                                val pins = viewModel.pinnedInNetwork(selKey)
                                val at = pins.indexOf(fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor(selKey))
                                if (at > 0) conversation += MenuEntry(stringResource(R.string.menu_pin_up)) { onOverflowExpandedChange(false); viewModel.moveBufferPin(selKey, true) }
                                if (at in 0 until pins.lastIndex) conversation += MenuEntry(stringResource(R.string.menu_pin_down)) { onOverflowExpandedChange(false); viewModel.moveBufferPin(selKey, false) }
                            }
                            // Close, here as well as on the conversation's row and tab, where it's a
                            // screen reader's action only: not every screen reader offers those.
                            val closeEntry = MenuEntry(stringResource(R.string.chat_cd_close_label, selBufName)) {
                                onOverflowExpandedChange(false); viewModel.requestClose(selKey)
                            }
                            if (isChannel && canDetach(state, bufferKey(selNetId, selBufName)) { k: String -> splitBufferKey(k) }) {
                                conversation += MenuEntry(stringResource(R.string.menu_detach)) { onOverflowExpandedChange(false); viewModel.sendInput("/detach") }
                                // soju's own options for this channel, as set or found by detection.
                                if (state.bouncerOf(selNetId) == fail.terrible.dev.heidrun.BouncerKind.SOJU) {
                                    conversation += MenuEntry(stringResource(R.string.menu_soju_channel)) { onOverflowExpandedChange(false); sojuChannelOpen = bufferKey(selNetId, selBufName) }
                                }
                            }
                            // Last, as it can't be undone from here.
                            conversation += closeEntry
                        }
                        if (viewModel != null) {
                            // Mentions and the notify list live in the conversation list's toolbar,
                            // which tabs at the bottom replace.
                            if (!isWide && state.settings.networkTabsAtBottom) {
                                val unseen = state.unseenMentions
                                finding += MenuEntry(
                                    if (unseen > 0) stringResource(R.string.menu_mentions_count, unseen)
                                    else stringResource(R.string.menu_mentions)
                                ) { onOverflowExpandedChange(false); viewModel.openMentions() }
                                if (selNetId.isNotBlank() && state.networks.any { it.id == selNetId }) {
                                    finding += MenuEntry(stringResource(R.string.menu_notify_list)) { onOverflowExpandedChange(false); onShowNotifyListChange(true) }
                                }
                            }
                            // The Links list, as an IRC client's URL catcher.
                            finding += MenuEntry(stringResource(R.string.links_title)) { onOverflowExpandedChange(false); viewModel.openLinks() }
                            // This conversation, its lines loaded and kept; then every conversation's history.
                            finding += MenuEntry(stringResource(R.string.menu_find)) { onOverflowExpandedChange(false); onShowFindChange(true) }
                            // As the button at the top of the conversation, without going up to it.
                            val sel = state.selectedBuffer
                            if (sel.isNotBlank() && viewModel.canLoadOlder(sel)) {
                                finding += MenuEntry(stringResource(R.string.chat_history_load_older)) { onOverflowExpandedChange(false); viewModel.loadOlderAndSay(sel) }
                            }
                            finding += MenuEntry(stringResource(if (state.settings.keepHistory) R.string.history_search_title else R.string.menu_search_logs)) { onOverflowExpandedChange(false); onShowLogSearchChange(true) }
                        }
                        finding += MenuEntry(stringResource(R.string.menu_channel_list)) { onOverflowExpandedChange(false); onOpenList() }
                        // draft/metadata-2 editor and draft/account-registration dialog,
                        // shown only when the connected server negotiated the cap.
                        if (viewModel != null && selNetId.isNotBlank() &&
                            viewModel.serverSupportsMetadata(selNetId)) {
                            network += MenuEntry(stringResource(R.string.menu_edit_metadata)) {
                                onOverflowExpandedChange(false); onShowMetadataEditorChange(true)
                            }
                        }
                        if (viewModel != null && selNetId.isNotBlank() &&
                            viewModel.serverSupportsAccountReg(selNetId) &&
                            state.connections[selNetId]?.myAccount == null) {
                            network += MenuEntry(stringResource(R.string.menu_register_account)) {
                                onOverflowExpandedChange(false); onShowRegistrationChange(true)
                            }
                        }
                        if (isIrcOper) {
                            network += MenuEntry(stringResource(R.string.menu_ircop_tools)) { onOverflowExpandedChange(false); onShowIrcOpToolsChange(true) }
                        }
                        network += MenuEntry(stringResource(R.string.menu_networks)) { onOverflowExpandedChange(false); onOpenNetworks() }
                        network += MenuEntry(
                            stringResource(R.string.menu_reconnect),
                            enabled = state.networks.isNotEmpty() && !state.connecting
                        ) { onOverflowExpandedChange(false); onReconnect() }
                        network += MenuEntry(stringResource(R.string.menu_disconnect)) { onOverflowExpandedChange(false); onDisconnect() }
                        // Heidrun's own Do not disturb, without typing /dnd.
                        app += MenuEntry(stringResource(if (fail.terrible.dev.heidrun.dndOn(state.settings.dndUntilMs)) R.string.menu_dnd_off else R.string.menu_dnd_on)) {
                            onOverflowExpandedChange(false); viewModel?.sendInput("/dnd")
                        }
                        app += MenuEntry(stringResource(R.string.menu_file_transfers)) { onOverflowExpandedChange(false); onOpenTransfers() }
                        if (onEnterFloating != null) {
                            app += MenuEntry(stringResource(R.string.menu_float)) { onOverflowExpandedChange(false); onEnterFloating() }
                        }
                        app += MenuEntry(stringResource(R.string.scripts_title)) { onOverflowExpandedChange(false); onOpenScripts() }
                        app += MenuEntry(stringResource(R.string.menu_settings)) { onOverflowExpandedChange(false); onOpenSettings() }
                        app += MenuEntry(stringResource(R.string.menu_about)) { onOverflowExpandedChange(false); onAbout() }
                        val exit = listOf(MenuEntry(stringResource(R.string.menu_exit)) { onOverflowExpandedChange(false); onExit() })
                        val entries = listOf(conversation, finding, network, app, exit).filter { it.isNotEmpty() }
                            .flatMapIndexed { g, group -> group.mapIndexed { i, e -> if (i == 0 && g > 0) e.copy(groupStart = true) else e } }

                        // Material's own menu rows: 48dp each, and the menu scrolls when they
                        // don't all fit, rather than squeezing rows below a usable size.
                        entries.forEach { e ->
                            if (e.groupStart) HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(e.label) },
                                onClick = e.onClick,
                                enabled = e.enabled,
                                modifier = Modifier.focusHighlight(),
                            )
                        }
                    }
                }
            }
        }
    }
}
