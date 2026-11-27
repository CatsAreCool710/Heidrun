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

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.boxlabs.hexdroid.AppSound
import com.boxlabs.hexdroid.AppSoundStream
import com.boxlabs.hexdroid.HapticType
import com.boxlabs.hexdroid.SpeechEngine
import com.boxlabs.hexdroid.actionFor
import com.boxlabs.hexdroid.keyFor
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import com.boxlabs.hexdroid.ChatFontStyle
import com.boxlabs.hexdroid.FontChoice
import com.boxlabs.hexdroid.NickStyle
import com.boxlabs.hexdroid.R
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.boxlabs.hexdroid.SmartFilter
import com.boxlabs.hexdroid.ThemeColor
import com.boxlabs.hexdroid.PasteService
import com.boxlabs.hexdroid.data.eventPrefs
import com.boxlabs.hexdroid.data.withEventPrefs
import com.boxlabs.hexdroid.TimestampStyle
import com.boxlabs.hexdroid.UiSettings
import com.boxlabs.hexdroid.UiState
import com.boxlabs.hexdroid.VibrateIntensity
import com.boxlabs.hexdroid.SpeechOrder
import com.boxlabs.hexdroid.SpeechTime
import com.boxlabs.hexdroid.data.ThemeMode
import com.boxlabs.hexdroid.ui.tour.TourTarget
import com.boxlabs.hexdroid.ui.tour.tourTarget
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: UiState,
    onBack: () -> Unit,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onRunTour: () -> Unit,
    onOpenNetworks: () -> Unit,
    onOpenIgnoreList: () -> Unit,
    onOpenScripts: () -> Unit = {},
    tourActive: Boolean = false,
    tourTarget: TourTarget? = null,
    /** Export a backup to the picked file, with passwords encrypted by the passphrase when one is given. */
    onExportBackup: (Uri, String?) -> Unit = { _, _ -> },
    /** Bytes used by logs in app storage. */
    onMeasureLogs: suspend () -> Long = { 0L },
    onExportLogs: (Uri) -> Unit = {},
    onDeleteLogs: (onDone: () -> Unit) -> Unit = {},
    onImportBackup: (Uri) -> Unit = {},
    /** Restore again once the passphrase for a backup's passwords is known, or without them. */
    onRestoreBackup: (Uri, String?, Boolean) -> Unit = { _, _, _ -> },
    onCancelRestore: () -> Unit = {},
    onClearBackupMessage: () -> Unit = {},
    onWebPushToggled: (Boolean) -> Unit = {},
    /**
     * Pick [distributor] as the UnifiedPush target and subscribe with the server's VAPID key
     */
    onSelectPushDistributor: (distributor: String) -> Unit = {},
    /** Plays one of the app's sounds, for its Play button. */
    onPreviewSound: (AppSound) -> Unit = {},
    onPreviewHaptic: (AppSound) -> Unit = {},
    onPreviewHighlightVibration: (Boolean) -> Unit = {},
) {
    val s = state.settings
    val ctx = LocalContext.current

    var showBatteryHelpDialog by remember { mutableStateOf(false) }

    // Backup / restore state
    var showExportDialog by remember { mutableStateOf(false) }
    // Held only between the export dialog and the file picker's answer.
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var showBackupResultDialog by remember { mutableStateOf(false) }

    // Show result dialog whenever a backup message arrives
    LaunchedEffect(state.backupMessage) {
        if (state.backupMessage != null) showBackupResultDialog = true
    }

    // Filename for the backup uses a timestamp so files don't collide
    val backupFileName = remember {
        val ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
        "heydrun_backup_$ts.json"
    }

    // Logs in app storage can't be reached from outside the app, so Logging offers their size,
    // an export to a zip of the user's choosing, and deletion.
    var logsBytes by remember { mutableStateOf<Long?>(null) }
    var confirmDeleteLogs by remember { mutableStateOf(false) }
    val logsScope = rememberCoroutineScope()
    // Measured with or without a chosen folder: logs written to app storage before a folder was
    // picked stay there, and need the same way out.
    LaunchedEffect(s.logFolderUri) { logsBytes = onMeasureLogs() }
    val exportLogsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) onExportLogs(uri)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) onExportBackup(uri, pendingExportPassphrase)
        pendingExportPassphrase = null
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingRestoreUri = uri
            showRestoreConfirmDialog = true
        }
    }


    /** Give up the folder grant for [old] unless [stillUsed] (the other folder setting) is the same tree. */
    fun releaseFolder(old: String?, stillUsed: String?) {
        if (old.isNullOrBlank() || old == stillUsed) return
        runCatching {
            ctx.contentResolver.releasePersistableUriPermission(
                Uri.parse(old),
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, flags) }
            val old = s.logFolderUri
            onUpdate { copy(logFolderUri = uri.toString()) }
            if (old != uri.toString()) releaseFolder(old, s.dccDownloadFolderUri)
        }
    }

    val dccFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, flags) }
            val old = s.dccDownloadFolderUri
            onUpdate { copy(dccDownloadFolderUri = uri.toString()) }
            if (old != uri.toString()) releaseFolder(old, s.logFolderUri)
        }
    }

    // UI font file picker
    val uiFontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val path = copyFontToInternal(ctx, uri, "ui")
            if (path != null) {
                onUpdate { copy(fontChoice = FontChoice.CUSTOM, customFontPath = path) }
            }
        }
    }

    // Chat font file picker
    val chatFontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val path = copyFontToInternal(ctx, uri, "chat")
            if (path != null) {
                onUpdate { copy(chatFontChoice = FontChoice.CUSTOM, customChatFontPath = path) }
            }
        }
    }

    val listState = rememberLazyListState()

    // Two level navigation: a rail beside the content on TV and tablets, a hub page
    // that opens one category at a time on phones.
    val railLayout = useSideRailNav()
    var picked by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    // The category last opened, so the list puts focus back on it when the user returns.
    var lastPicked by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    val current = if (railLayout) (picked ?: SettingsCategory.APPEARANCE) else picked

    // One page: every category in one continuous list. The tour points at the category
    // panel, so it runs in the categorised layout.
    val onePage = s.settingsOnePage && !tourActive
    var jumpTo by remember { mutableStateOf<SettingsCategory?>(null) }

    // Search spans every category, so while it is open the field and its results
    // replace both panes. Picking a result opens the category holding that setting.
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val searchResults = rememberSettingsSearchResults(searchQuery)

    fun closeSearch() {
        searchOpen = false
        searchQuery = ""
    }

    // Back closes search first, then the open category, then the screen.
    BackHandler(enabled = searchOpen || (!onePage && !railLayout && picked != null)) {
        if (searchOpen) closeSearch() else picked = null
    }

    val screenTitle = if (!onePage && !railLayout && current != null) stringResource(current.titleRes)
        else stringResource(R.string.settings_title)
    // The pane title has the screen reader say which screen or section opened.
    Scaffold(
        modifier = Modifier.semantics { paneTitle = screenTitle },
        topBar = {
            TopAppBar(
                title = {
                    Text(screenTitle, modifier = Modifier.semantics { heading() })
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            when {
                                searchOpen -> closeSearch()
                                !onePage && !railLayout && picked != null -> picked = null
                                else -> onBack()
                            }
                        },
                        modifier = Modifier.focusHighlight()
                    ) { SymbolIcon("←", stringResource(R.string.back)) }
                },
                actions = {
                    OnePageToggle(onePage = s.settingsOnePage) {
                        onUpdate { copy(settingsOnePage = !settingsOnePage) }
                    }
                    IconButton(
                        onClick = { if (searchOpen) closeSearch() else searchOpen = true },
                        modifier = Modifier.focusHighlight()
                    ) {
                        Icon(
                            if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = stringResource(
                                if (searchOpen) R.string.close else R.string.buffer_toolbar_search_action
                            )
                        )
                    }
                    IconButton(onClick = onOpenNetworks, modifier = Modifier.focusHighlight()) { SymbolIcon("🌐", stringResource(R.string.menu_networks)) }
                }
            )
        }
    ) { padding ->

        // Tour: both settings steps point at the category panel, so make sure it is
        // the visible pane before the overlay measures its target.
        LaunchedEffect(tourActive, tourTarget) {
            if (!tourActive) return@LaunchedEffect
            when (tourTarget) {
                TourTarget.SETTINGS_APPEARANCE_SECTION,
                TourTarget.SETTINGS_RUN_TOUR -> {
                    closeSearch()
                    if (!railLayout) picked = null
                }
                else -> Unit
            }
        }

        // Reset the scroll position when the open category changes, otherwise a short
        // page opens scrolled past its own content.
        LaunchedEffect(current) {
            if (!onePage) runCatching { listState.scrollToItem(0) }
        }

        // One page: bring a search result's category heading to the top. Headings only have
        // an index once laid out, so page down from the top until it is.
        LaunchedEffect(jumpTo) {
            val target = jumpTo ?: return@LaunchedEffect
            val key = "hdr_${target.name}"
            try {
                listState.scrollToItem(0)
                for (step in 0 until 100) {
                    val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
                    if (hit != null) {
                        listState.scrollToItem(hit.index)
                        break
                    }
                    if (!listState.canScrollForward) break
                    listState.scrollBy(listState.layoutInfo.viewportSize.height * 0.9f)
                    // One step per frame, so a long page scrolls rather than stalling.
                    withFrameNanos { }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A list that was just replaced can refuse to scroll; the jump is best effort.
            }
            if (jumpTo == target) jumpTo = null
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                // Edge-to-edge: the keyboard doesn't shrink the window, so keep the content above it.
                .consumeWindowInsets(padding)
                .imePadding()
        ) {

        if (searchOpen) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text(stringResource(R.string.buffer_toolbar_search_action)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.focusHighlight()
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.clear)
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .focusRequester(searchFocus)
                    .focusHighlight(RoundedCornerShape(4.dp))
            )

            // Opening search puts the caret in the field, so the keyboard is up
            // and typing starts straight away.
            LaunchedEffect(Unit) {
                runCatching { searchFocus.requestFocus() }
            }

            HorizontalDivider()
        }

        if (searchOpen && searchQuery.isNotBlank()) {
            SettingsSearchResults(
                results = searchResults,
                onOpen = { entry ->
                    if (onePage) jumpTo = entry.category else picked = entry.category
                    closeSearch()
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else {

        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (!onePage && (railLayout || current == null)) {
                SettingsNavPanel(
                    current = current,
                    rail = railLayout,
                    returnTo = if (current == null) lastPicked else null,
                    onSelect = { picked = it; lastPicked = it },
                    onRunTour = onRunTour,
                    modifier = if (railLayout) {
                        Modifier.width(RAIL_WIDTH).fillMaxHeight()
                    } else {
                        Modifier.fillMaxSize()
                    },
                )
                if (railLayout) VerticalDivider()
            }

            if (onePage || current != null) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pageKeyScroll(listState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)

) {
            if (onePage) item(key = "set_1") { IntroTourCard(onRunTour) }
            if (onePage || current == SettingsCategory.APPEARANCE) {
            if (onePage) item(key = "hdr_APPEARANCE") { OnePageHeader(SettingsCategory.APPEARANCE) }
            item(key = "set_2") {
                LanguagePicker(
                    currentCode = s.appLanguage,
                    onPick = { code ->
                        onUpdate { copy(appLanguage = code) }
                        com.boxlabs.hexdroid.ui.applyLocale(ctx, code)
                    }
                )
            }

            item(key = "set_3") {
                ThemePicker(s.themeMode) { mode -> onUpdate { copy(themeMode = mode) } }
            }

            if (s.themeMode != ThemeMode.MATRIX && s.themeMode != ThemeMode.TERMINAL &&
                s.themeMode != ThemeMode.HIGH_CONTRAST_DARK && s.themeMode != ThemeMode.HIGH_CONTRAST_LIGHT) {
                item(key = "set_4") {
                    var showCustom by remember { mutableStateOf(false) }
                    if (showCustom) {
                        NickColourPickerDialog(
                            initial = s.themeColorCustomInt?.let { Color(it) } ?: Color(0xFF2563EB.toInt()),
                            title = stringResource(R.string.setting_theme_colour),
                            onDismiss = { showCustom = false },
                            onConfirm = { picked ->
                                onUpdate { copy(themeColor = ThemeColor.CUSTOM, themeColorCustomInt = picked.toArgb()) }
                                showCustom = false
                            },
                        )
                    }
                    ThemeColorPicker(
                        current = s.themeColor,
                        customInt = s.themeColorCustomInt,
                        onPick = { c -> onUpdate { copy(themeColor = c) } },
                        onCustom = { showCustom = true },
                    )
                }
            }

            item(key = "set_5") {
                FontPicker(
                    fieldLabel = stringResource(R.string.setting_ui_font),
                    current = s.fontChoice,
                    customFontName = getCustomFontName(s.customFontPath),
                    onPick = { choice ->
                        onUpdate { copy(fontChoice = choice) }
                    },
                    onPickCustom = {
                        uiFontPicker.launchPicker(ctx, arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf"))
                    }
                )
            }

            item(key = "set_6") {
                FontPicker(
                    fieldLabel = stringResource(R.string.setting_chat_font),
                    current = s.chatFontChoice,
                    customFontName = getCustomFontName(s.customChatFontPath),
                    onPick = { choice ->
                        onUpdate { copy(chatFontChoice = choice) }
                    },
                    onPickCustom = {
                        chatFontPicker.launchPicker(ctx, arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf"))
                    }
                )
            }

            item(key = "set_7") {
                ChatFontStylePicker(current = s.chatFontStyle) { style ->
                    onUpdate { copy(chatFontStyle = style) }
                }
            }

            item(key = "set_8") {
                SettingToggle(stringResource(R.string.setting_compact_mode), s.compactMode) { onUpdate { copy(compactMode = !compactMode) } }
            }

            item(key = "set_9") {
                Column {
                    SettingToggle(stringResource(R.string.setting_network_tabs), s.networkTabs) {
                        onUpdate { copy(networkTabs = !networkTabs) }
                    }
                    Text(
                        stringResource(R.string.setting_network_tabs_desc),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                    )
                    SettingToggle(stringResource(R.string.setting_network_tabs_bottom), s.networkTabsAtBottom) {
                        onUpdate { copy(networkTabsAtBottom = !networkTabsAtBottom) }
                    }
                    Text(
                        stringResource(R.string.setting_network_tabs_bottom_desc),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                    )
                }
            }

            item(key = "set_10") {
                val fontSteps = listOf(0.60f, 0.70f, 0.75f, 0.80f, 0.85f, 0.90f, 0.95f, 1.00f,
                                       1.05f, 1.10f, 1.15f, 1.20f, 1.30f, 1.40f, 1.50f, 1.75f, 2.00f)
                val currentIdx = fontSteps.indexOfMinBy { kotlin.math.abs(it - s.fontScale) }
                    .coerceIn(0, fontSteps.lastIndex)
                Column {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.setting_font_size_label),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { if (currentIdx > 0) onUpdate { copy(fontScale = fontSteps[currentIdx - 1]) } },
                            enabled = currentIdx > 0,
                            modifier = Modifier.widthIn(min = 40.dp).focusHighlight(RoundedCornerShape(50))
                        ) { SymbolIcon("−", stringResource(R.string.setting_size_smaller)) }
                        Text(
                            "${(s.fontScale * 100).toInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )
                        OutlinedButton(
                            onClick = { if (currentIdx < fontSteps.lastIndex) onUpdate { copy(fontScale = fontSteps[currentIdx + 1]) } },
                            enabled = currentIdx < fontSteps.lastIndex,
                            modifier = Modifier.widthIn(min = 40.dp).focusHighlight(RoundedCornerShape(50))
                        ) { SymbolIcon("+", stringResource(R.string.setting_size_larger)) }
                    }
                    // Not on TV. A Slider consumes D-pad left and right to change its value
                    // and centre does nothing, so focus lands on it and cannot be moved off
                    // again. The minus and plus buttons above cover the same ground with the
                    // remote, so the slider is simply not offered there.
                    if (!isTvDevice()) {
                        val sliderName = stringResource(R.string.setting_font_size_label)
                        val sliderValue = "${(s.fontScale * 100).toInt()}%"
                        Slider(
                            value = currentIdx.toFloat(),
                            onValueChange = { v ->
                                val idx = v.toInt().coerceIn(0, fontSteps.lastIndex)
                                onUpdate { copy(fontScale = fontSteps[idx]) }
                            },
                            valueRange = 0f..(fontSteps.lastIndex.toFloat()),
                            steps = fontSteps.lastIndex - 1,
                            // The slider moves over step numbers; say the size they stand for.
                            modifier = Modifier.semantics {
                                contentDescription = sliderName
                                stateDescription = sliderValue
                            },
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("60%", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(
                            onClick = { onUpdate { copy(fontScale = 1.0f) } },
                            enabled = s.fontScale != 1.0f, modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                        ) {
                            Text(stringResource(R.string.settings_reset_100), style = MaterialTheme.typography.labelSmall)
                        }
                        Text("150%", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item(key = "set_11") {
                // Gap between messages. Glyph size is the font-size slider above and the
                // leading within a message is the control below, so all three are
                // independent of each other.
                val spacingSteps = listOf(
                    0.0f to R.string.setting_line_spacing_tight,
                    0.15f to R.string.setting_line_spacing_normal,
                    0.45f to R.string.setting_line_spacing_relaxed,
                )
                SpacingStepRow(
                    label = stringResource(R.string.setting_line_spacing_label),
                    desc = stringResource(R.string.setting_line_spacing_desc),
                    steps = spacingSteps,
                    current = s.chatLineSpacing,
                    onSelect = { value -> onUpdate { copy(chatLineSpacing = value) } },
                )
            }

            item(key = "set_12") {
                // Leading within one message. Applied with Trim.None in ChatScreen so the
                // row pitch is identical across JetBrains Mono, Inter, Open Sans and any
                // custom font, instead of following each font's own vertical metrics.
                val lineHeightSteps = listOf(
                    1.0f to R.string.setting_line_spacing_tight,
                    1.15f to R.string.setting_line_spacing_normal,
                    1.35f to R.string.setting_line_spacing_relaxed,
                )
                SpacingStepRow(
                    label = stringResource(R.string.setting_font_line_height_label),
                    desc = stringResource(R.string.setting_font_line_height_desc),
                    steps = lineHeightSteps,
                    current = s.chatFontLineHeight,
                    onSelect = { value -> onUpdate { copy(chatFontLineHeight = value) } },
                )
            }

            item(key = "set_13") {
                // Offset, not an absolute size: the nicklist font is derived from the
                // pane width so dragging it wider still enlarges the text. This shifts
                // that whole ramp up or down.
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.setting_nicklist_font_label),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onUpdate { copy(nicklistFontOffset = nicklistFontOffset - 1) } },
                            enabled = s.nicklistFontOffset > -3,
                            modifier = Modifier.widthIn(min = 40.dp).focusHighlight(RoundedCornerShape(50))
                        ) { SymbolIcon("\u2212", stringResource(R.string.setting_size_smaller)) }
                        Text(
                            if (s.nicklistFontOffset > 0) "+${s.nicklistFontOffset}" else "${s.nicklistFontOffset}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )
                        OutlinedButton(
                            onClick = { onUpdate { copy(nicklistFontOffset = nicklistFontOffset + 1) } },
                            enabled = s.nicklistFontOffset < 4,
                            modifier = Modifier.widthIn(min = 40.dp).focusHighlight(RoundedCornerShape(50))
                        ) { SymbolIcon("+", stringResource(R.string.setting_size_larger)) }
                    }
                    Text(
                        stringResource(R.string.setting_nicklist_font_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }

            }

            if (onePage || current == SettingsCategory.MEDIA) {
            if (onePage) item(key = "hdr_MEDIA") { OnePageHeader(SettingsCategory.MEDIA) }

            item(key = "set_14") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_image_previews), s.imagePreviewsEnabled) {
                        onUpdate { copy(imagePreviewsEnabled = !imagePreviewsEnabled) }
                    }
                    Text(stringResource(R.string.setting_image_previews_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                }
            }

            item(key = "set_15") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_avatars), s.avatarsEnabled) {
                        onUpdate { copy(avatarsEnabled = !avatarsEnabled) }
                    }
                    Text(stringResource(R.string.setting_avatars_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                }
            }

            item(key = "set_16") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_link_previews), s.linkPreviewsEnabled) {
                        onUpdate { copy(linkPreviewsEnabled = !linkPreviewsEnabled) }
                    }
                    Text(stringResource(R.string.setting_link_previews_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                }
            }

            if (s.imagePreviewsEnabled || s.linkPreviewsEnabled) {
                item(key = "set_17") {
                    Column(Modifier.fillMaxWidth()) {
                        SettingToggle(stringResource(R.string.setting_previews_wifi_only), s.imagePreviewsWifiOnly) {
                            onUpdate { copy(imagePreviewsWifiOnly = !imagePreviewsWifiOnly) }
                        }
                        Text(stringResource(R.string.setting_previews_wifi_only_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                    }
                }
            }

            }

            if (onePage || current == SettingsCategory.CHAT) {
            if (onePage) item(key = "hdr_CHAT") { OnePageHeader(SettingsCategory.CHAT) }
            item(key = "set_18") {
                SettingToggle(stringResource(R.string.setting_colorise_nicks), s.colorizeNicks) { onUpdate { copy(colorizeNicks = !colorizeNicks) } }
                SettingToggle(stringResource(R.string.setting_show_nick_icons), s.showNickIcons) { onUpdate { copy(showNickIcons = !showNickIcons) } }
            }

            // Own nick colour: Auto (hash-based) or Custom (colour wheel)
            item(key = "set_19") {
                var showPicker by remember { mutableStateOf(false) }
                val customArgb = s.ownNickColorInt
                val customColor = if (customArgb != null) Color(customArgb) else null

                if (showPicker) {
                    NickColourPickerDialog(
                        initial = customColor ?: Color(0xFF_FF6600.toInt()),
                        onDismiss = { showPicker = false },
                        onConfirm = { picked ->
                            onUpdate { copy(ownNickColorInt = picked.toArgb()) }
                            showPicker = false
                        },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.setting_own_nick_colour_title))
                        Text(
                            if (customColor == null)
                                stringResource(R.string.setting_own_nick_colour_auto)
                            else
                                stringResource(R.string.setting_own_nick_colour_custom),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (customColor != null) {
                            // Swatch showing current colour — tap to re-pick
                            val pickLabel = stringResource(R.string.setting_own_nick_colour_pick)
                            val swatchHex = colourHex(customColor)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(customColor)
                                    .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    .focusHighlight(CircleShape)
                                    .semantics { contentDescription = pickLabel; stateDescription = swatchHex }
                                    .clickable(role = Role.Button) { showPicker = true }
                            )
                            TextButton(onClick = { onUpdate { copy(ownNickColorInt = null) } }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                Text(stringResource(R.string.setting_own_nick_colour_reset))
                            }
                        } else {
                            OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                Text(stringResource(R.string.setting_own_nick_colour_pick))
                            }
                        }
                    }
                }
            }

            item(key = "set_20") {
                SettingToggle(stringResource(R.string.setting_mirc_colours), s.mircColorsEnabled) { onUpdate { copy(mircColorsEnabled = !mircColorsEnabled) } }
            }

            item(key = "set_21") {
                SettingToggle(stringResource(R.string.setting_ansi_colours), s.ansiColorsEnabled) { onUpdate { copy(ansiColorsEnabled = !ansiColorsEnabled) } }
            }
            item(key = "set_22") {
                SettingToggle(stringResource(R.string.setting_art_detection), s.artDetectionEnabled) { onUpdate { copy(artDetectionEnabled = !artDetectionEnabled) } }
            }
            item(key = "set_23") { SettingToggle(stringResource(R.string.setting_color_channel_events), s.colorChannelEvents) { onUpdate { copy(colorChannelEvents = !colorChannelEvents) } } }
            item(key = "group_presence") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_group_presence), s.groupPresence) {
                        onUpdate { copy(groupPresence = !groupPresence) }
                    }
                    Text(stringResource(R.string.setting_group_presence_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "set_24") { SettingToggle(stringResource(R.string.setting_show_topic_bar), s.showTopicBar) { onUpdate { copy(showTopicBar = !showTopicBar) } } }
            item(key = "open_first_unread") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_open_first_unread), s.openAtFirstUnread) {
                        onUpdate { copy(openAtFirstUnread = !openAtFirstUnread) }
                    }
                    Text(stringResource(R.string.setting_open_first_unread_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "set_25") { SettingToggle(stringResource(R.string.setting_show_timestamps), s.showTimestamps) { onUpdate { copy(showTimestamps = !showTimestamps) } } }
            item(key = "set_26") {
                OutlinedTextField(
                    value = s.timestampFormat,
                    onValueChange = { v -> onUpdate { copy(timestampFormat = v) } },
                    label = { Text(stringResource(R.string.setting_timestamp_format)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item(key = "set_27") { TimestampStylePicker(s.timestampStyle) { v -> onUpdate { copy(timestampStyle = v) } } }
            item(key = "set_28") {
                var showPicker by remember { mutableStateOf(false) }
                val tsColor = s.timestampColorInt?.let { Color(it) }

                if (showPicker) {
                    NickColourPickerDialog(
                        initial = tsColor ?: Color(0xFF_9E9E9E.toInt()),
                        onDismiss = { showPicker = false },
                        onConfirm = { picked ->
                            onUpdate { copy(timestampColorInt = picked.toArgb()) }
                            showPicker = false
                        },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.setting_timestamp_colour))
                        Text(
                            if (tsColor == null) stringResource(R.string.setting_timestamp_colour_default)
                            else stringResource(R.string.setting_own_nick_colour_custom),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (tsColor != null) {
                            val pickLabel = stringResource(R.string.setting_own_nick_colour_pick)
                            val swatchHex = colourHex(tsColor)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(tsColor)
                                    .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    .focusHighlight(CircleShape)
                                    .semantics { contentDescription = pickLabel; stateDescription = swatchHex }
                                    .clickable(role = Role.Button) { showPicker = true }
                            )
                            TextButton(onClick = { onUpdate { copy(timestampColorInt = null) } }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                Text(stringResource(R.string.setting_own_nick_colour_reset))
                            }
                        } else {
                            OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                Text(stringResource(R.string.setting_own_nick_colour_pick))
                            }
                        }
                    }
                }
            }
            item(key = "set_29") { NickStylePicker(s.nickStyle) { v -> onUpdate { copy(nickStyle = v) } } }
            item(key = "set_30") {
                ChatFormatPreview(
                    timestampStyle = s.timestampStyle,
                    timestampColor = s.timestampColorInt?.let { Color(it) },
                    nickStyle = s.nickStyle,
                )
            }
            item(key = "set_31") { SettingToggle(stringResource(R.string.setting_hide_motd), s.hideMotdOnConnect) { onUpdate { copy(hideMotdOnConnect = !hideMotdOnConnect) } } }
            item(key = "set_32") {
                ChannelEventsCard(
                    s = s,
                    // The window applies wherever the filter is on, including a channel's own setting.
                    showWindow = s.smartFilter || state.channelPrefs.values.any { it.events?.smartFilter == true },
                    onUpdate = onUpdate,
                )
            }
            item(key = "set_33") { SectionTitle(stringResource(R.string.section_landscape)) }
            item(key = "set_34") { SettingToggle(stringResource(R.string.setting_show_buffers_default), s.defaultShowBufferList) { onUpdate { copy(defaultShowBufferList = !defaultShowBufferList) } } }
            item(key = "set_35") { SettingToggle(stringResource(R.string.setting_show_nicklist_default), s.defaultShowNickList) { onUpdate { copy(defaultShowNickList = !defaultShowNickList) } } }

            item(key = "set_36") { SectionTitle(stringResource(R.string.section_portrait)) }
            item(key = "set_37") {
                Column {
                    SettingToggle(stringResource(R.string.setting_portrait_nicklist_overlay), s.portraitNicklistOverlay) {
                        onUpdate { copy(portraitNicklistOverlay = !portraitNicklistOverlay) }
                    }
                    Text(
                        stringResource(R.string.setting_portrait_nicklist_overlay_desc),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                    )
                }
            }

            item(key = "set_38") { SectionTitle(stringResource(R.string.section_paste_guard)) }
            item(key = "set_39") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_paste_guard), s.pasteGuardEnabled) {
                        onUpdate { copy(pasteGuardEnabled = !pasteGuardEnabled) }
                    }
                    Text(stringResource(R.string.setting_paste_guard_desc), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    NumberSettingField(
                        value = s.pasteGuardLines,
                        range = 1..50,
                        onCommit = { n -> onUpdate { copy(pasteGuardLines = n) } },
                        label = { Text(stringResource(R.string.setting_paste_guard_lines)) },
                        enabled = s.pasteGuardEnabled,
                        modifier = Modifier.widthIn(max = 220.dp),
                    )
                }
            }
            item(key = "set_40") {
                Column(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.setting_paste_service_desc), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                    val urlOk = s.pasteServiceUrl.isBlank() || PasteService.isUsable(s.pasteServiceUrl)
                    // The field's own label, so a screen reader names it (a title above isn't tied to it).
                    OutlinedTextField(
                        value = s.pasteServiceUrl,
                        onValueChange = { v -> onUpdate { copy(pasteServiceUrl = v.trim()) } },
                        label = { Text(stringResource(R.string.setting_paste_service)) },
                        placeholder = { Text("https://paste.example/api.php") },
                        isError = !urlOk,
                        supportingText = if (urlOk) null else ({ Text(stringResource(R.string.setting_paste_service_https)) }),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            }

            if (onePage || current == SettingsCategory.ALIASES) {
            if (onePage) item(key = "hdr_ALIASES") { OnePageHeader(SettingsCategory.ALIASES) }
            item(key = "set_41") {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(
                        "Define your own commands. In the expansion use \$channel (current buffer), " +
                        "\$network/\$server, \$1–\$9 (arguments), \$* (all arguments), \$me (your nick). " +
                        "Example: name “bl”, expansion “msg *backlog \$channel \$1” lets you type /bl 50.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))

                    val aliases = s.commandAliases.toSortedMap()
                    if (aliases.isEmpty()) {
                        Text(stringResource(R.string.settings_no_aliases), style = MaterialTheme.typography.bodySmall)
                    } else {
                        aliases.forEach { (name, expansion) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("/$name", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        expansion,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = { onUpdate { copy(commandAliases = commandAliases - name) } }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                    Text(stringResource(R.string.remove))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    var newName by remember { mutableStateOf("") }
                    var newExpansion by remember { mutableStateOf("") }
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(stringResource(R.string.settings_alias_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = newExpansion,
                        onValueChange = { newExpansion = it },
                        label = { Text(stringResource(R.string.settings_alias_expansion)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    val cleanName = newName.trim().removePrefix("/").lowercase()
                    val valid = cleanName.isNotBlank() && newExpansion.isNotBlank() &&
                        cleanName.none { it.isWhitespace() || it == '/' }
                    Button(
                        onClick = {
                            val name = cleanName
                            val expansion = newExpansion.trim()
                            onUpdate { copy(commandAliases = commandAliases + (name to expansion)) }
                            newName = ""
                            newExpansion = ""
                        },
                        enabled = valid, modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                    ) { Text(stringResource(R.string.settings_add_alias)) }
                }
            }

            }

            if (onePage || current == SettingsCategory.HIGHLIGHTS) {
            if (onePage) item(key = "hdr_HIGHLIGHTS") { OnePageHeader(SettingsCategory.HIGHLIGHTS) }

            item(key = "set_42") { SettingToggle(stringResource(R.string.setting_highlight_on_nick), s.highlightOnNick) { onUpdate { copy(highlightOnNick = !highlightOnNick) } } }

            item(key = "set_43") {
                var wordsText by remember(s.extraHighlightWords) { mutableStateOf(s.extraHighlightWords.joinToString("\n")) }
                OutlinedTextField(
                    value = wordsText,
                    onValueChange = { v ->
                        wordsText = v
                        val words = v.lines().map { it.trim() }.filter { it.isNotBlank() }.distinct()
                        onUpdate { copy(extraHighlightWords = words) }
                    },
                    label = { Text(stringResource(R.string.setting_extra_highlights)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            }

            if (onePage || current == SettingsCategory.IRC) {
            if (onePage) item(key = "hdr_IRC") { OnePageHeader(SettingsCategory.IRC) }

            item(key = "set_44") {
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.setting_ignore_list), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.setting_ignore_list_desc), style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = onOpenIgnoreList, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.manage)) }
                    }
                }
            }

            item(key = "set_45") {
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_scripts), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.settings_scripts_desc), style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = onOpenScripts, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.manage)) }
                    }
                }
            }

            item(key = "set_46") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_script_images), s.scriptImagesEnabled) {
                        onUpdate { copy(scriptImagesEnabled = !scriptImagesEnabled) }
                    }
                    Text(stringResource(R.string.setting_script_images_desc), style = MaterialTheme.typography.bodySmall)
                }
            }

            item(key = "set_47") {
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = s.rawLog, role = Role.Switch, onValueChange = { want -> onUpdate { copy(rawLog = want) } }).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_raw_log), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.settings_raw_log_desc), style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = s.rawLog,
                            onCheckedChange = null,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                }
            }

            item(key = "set_48") {
                OutlinedTextField(
                    value = s.quitMessage,
                    onValueChange = { v -> onUpdate { copy(quitMessage = v) } },
                    label = { Text(stringResource(R.string.setting_quit_message)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }

            item(key = "set_49") {
                OutlinedTextField(
                    value = s.partMessage,
                    onValueChange = { v -> onUpdate { copy(partMessage = v) } },
                    label = { Text(stringResource(R.string.setting_part_message)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
            item(key = "set_50") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_auto_away), s.autoAwayEnabled) {
                        onUpdate { copy(autoAwayEnabled = !autoAwayEnabled) }
                    }
                    Text(stringResource(R.string.setting_auto_away_desc), style = MaterialTheme.typography.bodySmall)
                    if (s.autoAwayEnabled) {
                        Spacer(Modifier.height(8.dp))
                        NumberSettingField(
                            value = s.autoAwayMinutes,
                            range = 1..240,
                            onCommit = { n -> onUpdate { copy(autoAwayMinutes = n) } },
                            label = { Text(stringResource(R.string.setting_auto_away_minutes)) },
                            modifier = Modifier.widthIn(max = 220.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = s.autoAwayMessage,
                            onValueChange = { v -> onUpdate { copy(autoAwayMessage = v) } },
                            label = { Text(stringResource(R.string.setting_auto_away_message)) },
                            placeholder = { Text(stringResource(R.string.auto_away_default)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SettingToggle(stringResource(R.string.setting_auto_away_bouncers), s.autoAwayOnBouncers) {
                            onUpdate { copy(autoAwayOnBouncers = !autoAwayOnBouncers) }
                        }
                        Text(stringResource(R.string.setting_auto_away_bouncers_desc), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item(key = "set_51") { SettingToggle(stringResource(R.string.setting_connection_status), s.showConnectionStatusNotification) { onUpdate { copy(showConnectionStatusNotification = !showConnectionStatusNotification) } } }
            item(key = "set_52") {
                SettingToggle(
                    stringResource(R.string.setting_keep_alive),
                    s.keepAliveInBackground
                ) {
                    val newValue = !s.keepAliveInBackground
                    // connectOnBoot is inert without the foreground service, so clear it here
                    // rather than leaving a stored true behind a disabled switch.
                    onUpdate {
                        copy(
                            keepAliveInBackground = newValue,
                            connectOnBoot = if (newValue) connectOnBoot else false,
                        )
                    }

                    // When enabling, guide user to disable battery optimizations (user-driven, Play-safe)
                    if (newValue) {
                        val pm = ctx.getSystemService(PowerManager::class.java)
                        if (!pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
                            showBatteryHelpDialog = true
                        }
                    }
                }
            }

            item(key = "set_53") {
                // Only meaningful with keep-alive on: without the foreground service a
                // boot-time connection is killed almost immediately, so the toggle is
                // disabled (and forced off) rather than doing nothing.
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = s.connectOnBoot, enabled = s.keepAliveInBackground, role = Role.Switch, onValueChange = { want -> onUpdate { copy(connectOnBoot = want) } }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.setting_connect_on_boot), modifier = Modifier.weight(1f))
                        Switch(
                            // Store what the switch shows. Deriving `checked` from
                            // keepAliveInBackground while toggling only connectOnBoot let the
                            // stored value stay true behind an unchecked switch, then snap back
                            // on when keep-alive was re-enabled.
                            checked = s.connectOnBoot,
                            enabled = s.keepAliveInBackground,
                            onCheckedChange = null,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                    Text(
                        stringResource(R.string.setting_connect_on_boot_desc),
                        style = MaterialTheme.typography.bodySmall,
                    )

                    Row(
                        Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(16.dp)).toggleable(value = s.connectOnBootWifiOnly, enabled = s.keepAliveInBackground && s.connectOnBoot, role = Role.Switch, onValueChange = { want -> onUpdate { copy(connectOnBootWifiOnly = want) } }).padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.setting_boot_wifi_only))
                            Text(
                                stringResource(R.string.setting_boot_wifi_only_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = s.connectOnBootWifiOnly,
                            enabled = s.keepAliveInBackground && s.connectOnBoot,
                            onCheckedChange = null,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                }
            }

            item(key = "set_54") { SettingToggle(stringResource(R.string.setting_auto_reconnect), s.autoReconnectEnabled) { onUpdate { copy(autoReconnectEnabled = !autoReconnectEnabled) } } }

            item(key = "set_55") {
                // Web Push. Needs both a distributor app on the device and a server that supports the extension
                val distributors = remember { com.boxlabs.hexdroid.push.WebPushManager.availableDistributors(ctx) }
                val current = com.boxlabs.hexdroid.push.WebPushManager.currentDistributor(ctx)
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .focusHighlight(RoundedCornerShape(16.dp))
                            .toggleable(value = s.webPushEnabled, enabled = distributors.isNotEmpty(), role = Role.Switch) { want ->
                                onUpdate { copy(webPushEnabled = want) }
                                onWebPushToggled(want)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.setting_webpush), modifier = Modifier.weight(1f))
                        Switch(
                            checked = s.webPushEnabled,
                            enabled = distributors.isNotEmpty(),
                            onCheckedChange = null,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                    Text(
                        stringResource(R.string.setting_webpush_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (distributors.isEmpty()) {
                        Text(
                            stringResource(R.string.setting_webpush_no_distributor),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else if (s.webPushEnabled && distributors.size > 1) {
                        // Only worth asking when there is a choice to make; with one
                        // installed the connector's default resolution is the right answer.
                        Spacer(Modifier.height(4.dp))
                        distributors.forEach { d ->
                            TextButton(
                                onClick = { onSelectPushDistributor(d) },
                                modifier = Modifier.focusHighlight(RoundedCornerShape(16.dp)),
                            ) {
                                Text(
                                    if (d == current) stringResource(R.string.setting_webpush_distributor_current, d) else d,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "set_56") {
                Column(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.setting_reconnect_interval), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.setting_reconnect_interval_desc), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    NumberSettingField(
                        value = s.autoReconnectDelaySec,
                        range = 5..600,
                        onCommit = { n -> onUpdate { copy(autoReconnectDelaySec = n) } },
                        label = { Text(stringResource(R.string.setting_seconds)) },
                        enabled = s.autoReconnectEnabled,
                        modifier = Modifier.widthIn(max = 180.dp)
                    )
                }
            }

            item(key = "set_57") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_rejoin_on_kick), s.rejoinOnKick) {
                        onUpdate { copy(rejoinOnKick = !rejoinOnKick) }
                    }
                    Text(
                        stringResource(R.string.setting_rejoin_on_kick_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "set_58") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_nick_regain), s.nickRegainEnabled) {
                        onUpdate { copy(nickRegainEnabled = !nickRegainEnabled) }
                    }
                    Text(
                        stringResource(R.string.setting_nick_regain_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            }

            if (onePage || current == SettingsCategory.NOTIFICATIONS) {
            if (onePage) item(key = "hdr_NOTIFICATIONS") { OnePageHeader(SettingsCategory.NOTIFICATIONS) }

            item(key = "set_59") { SettingToggle(stringResource(R.string.setting_enable_notifications), s.notificationsEnabled) { onUpdate { copy(notificationsEnabled = !notificationsEnabled) } } }
            item(key = "set_60") { SettingToggle(stringResource(R.string.setting_notify_highlights), s.notifyOnHighlights) { onUpdate { copy(notifyOnHighlights = !notifyOnHighlights) } } }
            item(key = "set_61") { SettingToggle(stringResource(R.string.setting_notify_pm), s.notifyOnPrivateMessages) { onUpdate { copy(notifyOnPrivateMessages = !notifyOnPrivateMessages) } } }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                item(key = "set_62") {
                    Column(Modifier.fillMaxWidth()) {
                        SettingToggle(stringResource(R.string.setting_bubbles), s.bubblesEnabled) {
                            onUpdate { copy(bubblesEnabled = !bubblesEnabled) }
                        }
                        Text(stringResource(R.string.setting_bubbles_desc), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item(key = "set_63") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_notify_list_alerts), s.notifyListAlerts) {
                        onUpdate { copy(notifyListAlerts = !notifyListAlerts) }
                    }
                    Text(stringResource(R.string.setting_notify_list_alerts_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "set_64") { SettingToggle(stringResource(R.string.setting_sound_highlight), s.playSoundOnHighlight) { onUpdate { copy(playSoundOnHighlight = !playSoundOnHighlight) } } }
            // The notification sounds as Android has them now, which may be the user's own choice.
            item(key = "notif_sound_preview") {
                val mentionLabel = stringResource(R.string.notif_play_mention_cd)
                val pmLabel = stringResource(R.string.notif_play_pm_cd)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { com.boxlabs.hexdroid.NotificationHelper(ctx).previewChannelSound(pm = false) },
                        modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = mentionLabel },
                    ) { Text(stringResource(R.string.notif_play_mention)) }
                    OutlinedButton(
                        onClick = { com.boxlabs.hexdroid.NotificationHelper(ctx).previewChannelSound(pm = true) },
                        modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = pmLabel },
                    ) { Text(stringResource(R.string.notif_play_pm)) }
                }
            }
            item(key = "mention_in_view") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_mention_in_view), s.mentionSoundInView) {
                        onUpdate { copy(mentionSoundInView = !mentionSoundInView) }
                    }
                    Text(stringResource(R.string.setting_mention_in_view_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "notify_while_open") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_notify_while_open), s.notifyWhileOpen) {
                        onUpdate { copy(notifyWhileOpen = !notifyWhileOpen) }
                    }
                    Text(stringResource(R.string.setting_notify_while_open_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "set_65") { SettingToggle(stringResource(R.string.setting_vibrate_highlight), s.vibrateOnHighlight) { onUpdate { copy(vibrateOnHighlight = !vibrateOnHighlight) } } }
            if (s.vibrateOnHighlight) {
                item(key = "set_66") {
                    VibrateIntensityPicker(current = s.vibrateIntensity) { picked ->
                        onUpdate { copy(vibrateIntensity = picked) }
                    }
                }
                item(key = "highlight_vibration_preview") {
                    val mentionLabel = stringResource(R.string.vibrate_preview_mention_cd)
                    val pmLabel = stringResource(R.string.vibrate_preview_pm_cd)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { onPreviewHighlightVibration(false) },
                            modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = mentionLabel },
                        ) { Text(stringResource(R.string.vibrate_preview_mention)) }
                        OutlinedButton(
                            onClick = { onPreviewHighlightVibration(true) },
                            modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = pmLabel },
                        ) { Text(stringResource(R.string.vibrate_preview_pm)) }
                    }
                }
            }

            // The permissions screen again, with what each permission is for.
            item(key = "review_permissions") {
                Column(Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onUpdate { copy(permissionsStepDone = false) } },
                        modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                    ) { Text(stringResource(R.string.setting_review_permissions)) }
                    Text(stringResource(R.string.setting_review_permissions_desc), style = MaterialTheme.typography.bodySmall)
                }
            }

            // Android's own settings for each notification category: sound, vibration, importance.
            item(key = "notif_categories") {
                Column(Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            com.boxlabs.hexdroid.NotificationHelper(ctx).ensureChannels()
                            ctx.startActivityOrToast(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                    ) { Text(stringResource(R.string.setting_notif_categories)) }
                    Text(stringResource(R.string.setting_notif_categories_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "app_sounds") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_app_sounds), s.appSoundsEnabled) {
                        onUpdate { copy(appSoundsEnabled = !appSoundsEnabled) }
                    }
                    Text(stringResource(R.string.setting_app_sounds_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "app_haptics") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_app_haptics), s.appHapticsEnabled) {
                        onUpdate { copy(appHapticsEnabled = !appHapticsEnabled) }
                    }
                    Text(stringResource(R.string.setting_app_haptics_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (s.appHapticsEnabled) {
                item(key = "app_haptic_type") {
                    ChoicePicker(
                        label = stringResource(R.string.setting_haptic_type),
                        choices = listOf(
                            HapticType.EFFECTS to stringResource(R.string.haptic_type_effects),
                            HapticType.PULSES to stringResource(R.string.haptic_type_pulses),
                            HapticType.ON_OFF to stringResource(R.string.haptic_type_on_off),
                        ),
                        current = s.appHapticType,
                    ) { v -> onUpdate { copy(appHapticType = v) } }
                }
                item(key = "app_haptic_strength") {
                    VibrateIntensityPicker(current = s.appHapticStrength) { picked -> onUpdate { copy(appHapticStrength = picked) } }
                }
                item(key = "app_haptic_silent") {
                    SettingToggle(stringResource(R.string.setting_haptic_silent), s.appHapticWhenSilent) {
                        onUpdate { copy(appHapticWhenSilent = !appHapticWhenSilent) }
                    }
                }
            }
            if (s.appSoundsEnabled || s.appHapticsEnabled) {
                // A switch per kind of sound, each with Play and Change. Keys are the setting
                // names, which are unique.
                for (snd in AppSound.toggles) {
                    item(key = "app_sound_" + snd.toggle) { SoundRow(snd, s, onUpdate, onPreviewSound, onPreviewHaptic) }
                }
                item(key = "app_sound_volume") {
                    val volumeLabel = stringResource(R.string.setting_sound_volume)
                    val volumeValue = "${(s.appSoundVolume * 100).toInt()}%"
                    Column(Modifier.fillMaxWidth()) {
                        Text(volumeLabel, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics {})
                        RemoteSafeSlider(s.appSoundVolume, { v -> onUpdate { copy(appSoundVolume = v) } }, 0f..1f, 0.1f,
                            volumeLabel, volumeValue, steps = 9)
                    }
                }
                item(key = "app_sound_stream") {
                    Column(Modifier.fillMaxWidth()) {
                        ChoicePicker(
                            label = stringResource(R.string.setting_sound_stream),
                            choices = listOf(
                                AppSoundStream.NOTIFICATION to stringResource(R.string.sound_stream_notification),
                                AppSoundStream.MEDIA to stringResource(R.string.sound_stream_media),
                                AppSoundStream.ACCESSIBILITY to stringResource(R.string.sound_stream_accessibility),
                                AppSoundStream.ALARM to stringResource(R.string.sound_stream_alarm),
                            ),
                            current = s.appSoundStream,
                        ) { v -> onUpdate { copy(appSoundStream = v) } }
                        // What the chosen channel means: its volume, and when it stays quiet.
                        Text(
                            stringResource(
                                when (s.appSoundStream) {
                                    AppSoundStream.NOTIFICATION -> R.string.sound_stream_notification_desc
                                    AppSoundStream.MEDIA -> R.string.sound_stream_media_desc
                                    AppSoundStream.ACCESSIBILITY -> R.string.sound_stream_accessibility_desc
                                    AppSoundStream.ALARM -> R.string.sound_stream_alarm_desc
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            }

            if (onePage || current == SettingsCategory.ACCESSIBILITY) {
            if (onePage) item(key = "hdr_ACCESSIBILITY") { OnePageHeader(SettingsCategory.ACCESSIBILITY) }

            item(key = "a11y_hdr_reading") { SettingsSubheading(stringResource(R.string.a11y_group_reading)) }
            item(key = "set_71") {
                ChoicePicker(
                    label = stringResource(R.string.setting_speech_order),
                    choices = listOf(
                        SpeechOrder.NICK_FIRST to stringResource(R.string.speech_order_nick_first),
                        SpeechOrder.MESSAGE_FIRST to stringResource(R.string.speech_order_message_first),
                    ),
                    current = s.speechOrder,
                ) { v -> onUpdate { copy(speechOrder = v) } }
            }
            if (s.showTimestamps) item {
                ChoicePicker(
                    label = stringResource(R.string.setting_speech_time),
                    choices = listOf(
                        SpeechTime.BEFORE to stringResource(R.string.speech_time_before),
                        SpeechTime.AFTER to stringResource(R.string.speech_time_after),
                    ),
                    current = s.speechTime,
                ) { v -> onUpdate { copy(speechTime = v) } }
            }
            item(key = "set_72") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_speech_strip_brackets), s.speechStripBrackets) { onUpdate { copy(speechStripBrackets = !speechStripBrackets) } }
                    Text(stringResource(R.string.setting_speech_strip_brackets_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "set_73") {
                Column(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = s.speechTemplate,
                        onValueChange = { v -> onUpdate { copy(speechTemplate = v) } },
                        label = { Text(stringResource(R.string.setting_speech_template)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(stringResource(R.string.setting_speech_template_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "speech_brief") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_speech_brief), s.speechBrief) {
                        onUpdate { copy(speechBrief = !speechBrief) }
                    }
                    Text(stringResource(R.string.setting_speech_brief_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "speech_symbols") {
                Column(Modifier.fillMaxWidth()) {
                    ChoicePicker(
                        label = stringResource(R.string.setting_speech_symbols),
                        choices = listOf(
                            com.boxlabs.hexdroid.SpeechSymbols.SCREEN_READER to stringResource(R.string.speech_symbols_screen_reader),
                            com.boxlabs.hexdroid.SpeechSymbols.COUNT to stringResource(R.string.speech_symbols_count),
                            com.boxlabs.hexdroid.SpeechSymbols.DROP to stringResource(R.string.speech_symbols_drop),
                        ),
                        current = s.speechSymbols,
                    ) { v -> onUpdate { copy(speechSymbols = v) } }
                    Text(stringResource(R.string.setting_speech_symbols_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "a11y_hdr_aloud") { SettingsSubheading(stringResource(R.string.a11y_group_aloud)) }
            item(key = "set_67") { SettingToggle(stringResource(R.string.setting_read_messages_aloud), s.readMessagesAloud) { onUpdate { copy(readMessagesAloud = !readMessagesAloud) } } }
            if (s.readMessagesAloud) {
                item(key = "set_68") {
                    Column(Modifier.fillMaxWidth()) {
                        SettingToggle(stringResource(R.string.setting_read_events_aloud), s.readEventsAloud) { onUpdate { copy(readEventsAloud = !readEventsAloud) } }
                        Text(stringResource(R.string.setting_read_events_aloud_desc), style = MaterialTheme.typography.bodySmall)
                    }
                }
                item(key = "set_69") { SettingToggle(stringResource(R.string.setting_read_own_messages_aloud), s.readOwnMessagesAloud) { onUpdate { copy(readOwnMessagesAloud = !readOwnMessagesAloud) } } }
                item(key = "speech_busy") {
                    Column(Modifier.fillMaxWidth()) {
                        SettingToggle(stringResource(R.string.setting_busy_summary), s.speechBusySummary) {
                            onUpdate { copy(speechBusySummary = !speechBusySummary) }
                        }
                        Text(stringResource(R.string.setting_busy_summary_desc), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item(key = "a11y_hdr_alerts") { SettingsSubheading(stringResource(R.string.a11y_group_alerts)) }
            item(key = "set_70") {
                Column(Modifier.fillMaxWidth()) {
                    ChoicePicker(
                        label = stringResource(R.string.setting_speech_engine),
                        choices = listOf(
                            SpeechEngine.SCREEN_READER to stringResource(R.string.speech_engine_screen_reader),
                            SpeechEngine.TEXT_TO_SPEECH to stringResource(R.string.speech_engine_tts),
                        ),
                        current = s.speechEngine,
                    ) { v -> onUpdate { copy(speechEngine = v) } }
                    Text(stringResource(R.string.setting_speech_engine_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "announce_other") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_announce_other), s.announceOtherConversations) {
                        onUpdate { copy(announceOtherConversations = !announceOtherConversations) }
                    }
                    Text(stringResource(R.string.setting_announce_other_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "typing_alert") {
                Column(Modifier.fillMaxWidth()) {
                    ChoicePicker(
                        label = stringResource(R.string.setting_typing_alert),
                        choices = listOf(
                            com.boxlabs.hexdroid.TypingAlert.OFF to stringResource(R.string.speech_off),
                            com.boxlabs.hexdroid.TypingAlert.SOUND to stringResource(R.string.typing_alert_sound),
                            com.boxlabs.hexdroid.TypingAlert.SPEAK to stringResource(R.string.typing_alert_speak),
                            com.boxlabs.hexdroid.TypingAlert.BOTH to stringResource(R.string.typing_alert_both),
                        ),
                        current = s.typingAlert,
                    ) { v -> onUpdate { copy(typingAlert = v) } }
                    Text(stringResource(R.string.setting_typing_alert_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "a11y_hdr_vision") { SettingsSubheading(stringResource(R.string.a11y_group_vision)) }
            // Shortcuts to the Appearance settings low vision needs most, kept in step with them.
            item(key = "a11y_high_contrast") {
                val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
                val on = s.themeMode == ThemeMode.HIGH_CONTRAST_DARK || s.themeMode == ThemeMode.HIGH_CONTRAST_LIGHT
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_a11y_high_contrast), on) {
                        val dark = when (s.themeMode) {
                            ThemeMode.LIGHT, ThemeMode.HIGH_CONTRAST_LIGHT -> false
                            ThemeMode.SYSTEM -> systemDark
                            else -> true
                        }
                        onUpdate {
                            copy(themeMode = when {
                                on && dark -> ThemeMode.DARK
                                on -> ThemeMode.LIGHT
                                dark -> ThemeMode.HIGH_CONTRAST_DARK
                                else -> ThemeMode.HIGH_CONTRAST_LIGHT
                            })
                        }
                    }
                    Text(stringResource(R.string.setting_a11y_high_contrast_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "a11y_readable_font") {
                val on = s.fontChoice == FontChoice.ATKINSON_HYPERLEGIBLE && s.chatFontChoice == FontChoice.ATKINSON_HYPERLEGIBLE
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_a11y_readable_font), on) {
                        onUpdate {
                            if (on) copy(fontChoice = FontChoice.OPEN_SANS, chatFontChoice = FontChoice.MONOSPACE)
                            else copy(fontChoice = FontChoice.ATKINSON_HYPERLEGIBLE, chatFontChoice = FontChoice.ATKINSON_HYPERLEGIBLE)
                        }
                    }
                    Text(stringResource(R.string.setting_a11y_readable_font_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "a11y_bold_text") {
                val on = s.chatFontStyle == ChatFontStyle.BOLD || s.chatFontStyle == ChatFontStyle.BOLD_ITALIC
                SettingToggle(stringResource(R.string.setting_a11y_bold_text), on) {
                    onUpdate {
                        copy(chatFontStyle = when (chatFontStyle) {
                            ChatFontStyle.REGULAR -> ChatFontStyle.BOLD
                            ChatFontStyle.ITALIC -> ChatFontStyle.BOLD_ITALIC
                            ChatFontStyle.BOLD -> ChatFontStyle.REGULAR
                            ChatFontStyle.BOLD_ITALIC -> ChatFontStyle.ITALIC
                        })
                    }
                }
            }
            item(key = "a11y_full_strength") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_full_strength_text), s.fullStrengthText) {
                        onUpdate { copy(fullStrengthText = !fullStrengthText) }
                    }
                    Text(stringResource(R.string.setting_full_strength_text_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "a11y_nick_markers") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_nick_markers), s.nickMarkers) {
                        onUpdate { copy(nickMarkers = !nickMarkers) }
                    }
                    Text(stringResource(R.string.setting_nick_markers_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "a11y_thick_focus") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_thick_focus), s.thickFocus) {
                        onUpdate { copy(thickFocus = !thickFocus) }
                    }
                    Text(stringResource(R.string.setting_thick_focus_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "a11y_hdr_hearing") { SettingsSubheading(stringResource(R.string.a11y_group_hearing)) }
            item(key = "sound_captions") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_sound_captions), s.soundCaptions) {
                        onUpdate { copy(soundCaptions = !soundCaptions) }
                    }
                    Text(stringResource(R.string.setting_sound_captions_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "camera_flash_mention") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_camera_flash), s.cameraFlashOnMention) {
                        onUpdate { copy(cameraFlashOnMention = !cameraFlashOnMention) }
                    }
                    Text(stringResource(R.string.setting_camera_flash_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "flash_mention") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_flash_mention), s.flashOnMention) {
                        onUpdate { copy(flashOnMention = !flashOnMention) }
                    }
                    Text(stringResource(R.string.setting_flash_mention_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "a11y_hdr_interaction") { SettingsSubheading(stringResource(R.string.a11y_group_interaction)) }
            item(key = "a11y_hdr_keys") { SettingsSubheading(stringResource(R.string.key_group)) }
            item(key = "keys_buffer_numbers") {
                ChoicePicker(
                    label = stringResource(R.string.key_buffer_numbers),
                    choices = com.boxlabs.hexdroid.NumberModifier.entries.map { it to (it.label ?: stringResource(R.string.speech_off)) },
                    current = s.bufferNumberModifier,
                ) { v -> onUpdate { copy(bufferNumberModifier = v) } }
            }
            item(key = "keys_review_numbers") {
                ChoicePicker(
                    label = stringResource(R.string.key_review_numbers),
                    choices = com.boxlabs.hexdroid.NumberModifier.entries.map { it to (it.label ?: stringResource(R.string.speech_off)) },
                    current = s.reviewNumberModifier,
                ) { v -> onUpdate { copy(reviewNumberModifier = v) } }
            }
            for (action in com.boxlabs.hexdroid.ChatAction.entries) {
                item(key = "key_" + action.id) {
                    var capturing by remember { mutableStateOf(false) }
                    val label = stringResource(action.labelRes)
                    val current = s.keyFor(action)?.describe() ?: stringResource(R.string.speech_off)
                    OutlinedButton(
                        onClick = { capturing = true },
                        modifier = Modifier.fillMaxWidth().focusHighlight(RoundedCornerShape(50)),
                    ) { Text(stringResource(R.string.key_row, label, current)) }
                    if (capturing) {
                        val labels = com.boxlabs.hexdroid.ChatAction.entries.associateWith { stringResource(it.labelRes) }
                        KeyCaptureDialog(
                            actionLabel = label,
                            usedBy = { combo -> s.actionFor(combo)?.takeIf { it != action }?.let { labels[it] } },
                            onSave = { combo ->
                                // The key moves here from any action that had it.
                                val taken = s.actionFor(combo)?.takeIf { it != action }
                                onUpdate {
                                    copy(keyBindings = keyBindings + (action.id to combo.encode()) +
                                        (if (taken != null) mapOf(taken.id to "") else emptyMap()))
                                }
                                capturing = false
                            },
                            onReset = { onUpdate { copy(keyBindings = keyBindings - action.id) }; capturing = false },
                            onTurnOff = { onUpdate { copy(keyBindings = keyBindings + (action.id to "")) }; capturing = false },
                            onDismiss = { capturing = false },
                        )
                    }
                }
            }
            item(key = "keys_reset_all") {
                TextButton(
                    onClick = { onUpdate { copy(keyBindings = emptyMap(), bufferNumberModifier = com.boxlabs.hexdroid.NumberModifier.CTRL, reviewNumberModifier = com.boxlabs.hexdroid.NumberModifier.CTRL_SHIFT) } },
                    modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                ) { Text(stringResource(R.string.key_reset_all)) }
            }
            item(key = "swipe_to_reply") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_swipe_to_reply), s.swipeToReply) {
                        onUpdate { copy(swipeToReply = !swipeToReply) }
                    }
                    Text(stringResource(R.string.setting_swipe_to_reply_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "larger_targets") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_larger_targets), s.largerTargets) {
                        onUpdate { copy(largerTargets = !largerTargets) }
                    }
                    Text(stringResource(R.string.setting_larger_targets_desc), style = MaterialTheme.typography.bodySmall)
                }
            }
            }

            if (onePage || current == SettingsCategory.LOGGING) {
            if (onePage) item(key = "hdr_LOGGING") { OnePageHeader(SettingsCategory.LOGGING) }

            item(key = "set_74") { SettingToggle(stringResource(R.string.setting_enable_logging), s.loggingEnabled) { onUpdate { copy(loggingEnabled = !loggingEnabled) } } }
            item(key = "set_75") { SettingToggle(stringResource(R.string.setting_log_server), s.logServerBuffer) { onUpdate { copy(logServerBuffer = !logServerBuffer) } } }

            item(key = "set_76") {
                val label = if (s.logFolderUri.isNullOrBlank()) stringResource(R.string.setting_log_internal) else stringResource(R.string.setting_log_custom)
                Column(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.setting_log_folder), style = MaterialTheme.typography.titleSmall)
                    Text(label, style = MaterialTheme.typography.bodySmall)
                    if (!s.logFolderUri.isNullOrBlank()) {
                        Text(s.logFolderUri, style = MaterialTheme.typography.bodySmall)
                    }
                    // Shown when LogWriter has flagged this tree URI as unreadable, typically after
                    // a backup restore on a fresh install, since SAF grants don't survive a
                    // restore. "Choose folder" below re-grants it, and the warning clears when
                    // settings update.
                    if (state.logFolderUnreadable) {
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.setting_log_permission_lost),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { folderPicker.launchPicker(ctx, null) }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.setting_choose_folder)) }
                        if (!s.logFolderUri.isNullOrBlank()) {
                            OutlinedButton(onClick = {
                                releaseFolder(s.logFolderUri, s.dccDownloadFolderUri)
                                onUpdate { copy(logFolderUri = null) }
                            }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                Text(stringResource(R.string.reset))
                            }
                        }
                    }
                    // Logs in app storage: what they take, and a way to export or delete them. Shown
                    // without a folder, and with one while older logs remain in app storage. Nothing
                    // is shown until the size has been measured.
                    val bytes = logsBytes
                    val usingFolder = !s.logFolderUri.isNullOrBlank()
                    if (bytes != null && (!usingFolder || bytes > 0L)) {
                        val size = android.text.format.Formatter.formatShortFileSize(ctx, bytes)
                        Text(
                            when {
                                bytes == 0L -> stringResource(R.string.setting_logs_none)
                                usingFolder -> stringResource(R.string.setting_logs_size_leftover, size)
                                else -> stringResource(R.string.setting_logs_size, size)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        if (bytes > 0L) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
                                        exportLogsLauncher.launchPicker(ctx, "heydrun_logs_$ts.zip")
                                    },
                                    modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                                ) { Text(stringResource(R.string.setting_logs_export)) }
                                OutlinedButton(
                                    onClick = { confirmDeleteLogs = true },
                                    modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
                                ) { Text(stringResource(R.string.setting_logs_delete)) }
                            }
                        }
                    }
                }
            }

            item(key = "set_77") {
                NumberSettingField(
                    value = s.retentionDays,
                    range = 0..365,
                    onCommit = { n -> onUpdate { copy(retentionDays = n) } },
                    label = { Text(stringResource(R.string.setting_retention_days)) },
                    supportingText = {
                        Text(
                            if (s.retentionDays <= 0) stringResource(R.string.setting_retention_forever)
                            else stringResource(R.string.setting_retention_days_hint)
                        )
                    },
                )
            }

            item(key = "set_78") {
                NumberSettingField(
                    value = s.maxScrollbackLines,
                    range = 200..5000,
                    onCommit = { n -> onUpdate { copy(maxScrollbackLines = n) } },
                    label = { Text(stringResource(R.string.setting_max_scrollback)) },
                )
            }

            }

            if (onePage || current == SettingsCategory.PRIVACY) {
            if (onePage) item(key = "hdr_PRIVACY") { OnePageHeader(SettingsCategory.PRIVACY) }

            item(key = "confirm_irc_links") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_confirm_irc_links), s.confirmIrcLinks) {
                        onUpdate { copy(confirmIrcLinks = !confirmIrcLinks) }
                    }
                    Text(stringResource(R.string.setting_confirm_irc_links_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                }
            }

            item(key = "set_79") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_send_typing), s.sendTypingIndicator) {
                        onUpdate { copy(sendTypingIndicator = !sendTypingIndicator) }
                    }
                    Text(stringResource(R.string.setting_send_typing_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                }
            }

            item(key = "set_80") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_receive_typing), s.receiveTypingIndicator) {
                        onUpdate { copy(receiveTypingIndicator = !receiveTypingIndicator) }
                    }
                    Text(stringResource(R.string.setting_receive_typing_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                }
            }

            item(key = "set_81") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_read_receipts), s.readReceiptsEnabled) {
                        onUpdate { copy(readReceiptsEnabled = !readReceiptsEnabled) }
                    }
                    Text(stringResource(R.string.setting_read_receipts_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                }
            }

            item(key = "set_82") {
                Column(Modifier.fillMaxWidth()) {
                    SettingToggle(stringResource(R.string.setting_ctcp_replies), s.ctcpRepliesEnabled) {
                        onUpdate { copy(ctcpRepliesEnabled = !ctcpRepliesEnabled) }
                    }
                    Text(stringResource(R.string.setting_ctcp_replies_desc), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                }
            }
            if (s.ctcpRepliesEnabled) {
                item(key = "ctcp_version_reply") {
                    OutlinedTextField(
                        value = s.ctcpVersionReply,
                        onValueChange = { v -> onUpdate { copy(ctcpVersionReply = v) } },
                        label = { Text(stringResource(R.string.setting_ctcp_version_reply)) },
                        supportingText = { Text(stringResource(R.string.setting_ctcp_reply_blank)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
                item(key = "ctcp_userinfo_reply") {
                    OutlinedTextField(
                        value = s.ctcpUserinfoReply,
                        onValueChange = { v -> onUpdate { copy(ctcpUserinfoReply = v) } },
                        label = { Text(stringResource(R.string.setting_ctcp_userinfo_reply)) },
                        supportingText = { Text(stringResource(R.string.setting_ctcp_reply_blank_name)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }

            }

            if (onePage || current == SettingsCategory.HISTORY) {
            if (onePage) item(key = "hdr_HISTORY") { OnePageHeader(SettingsCategory.HISTORY) }

            item(key = "set_83") {
                Column(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.setting_history_limit), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.setting_history_limit_desc), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    NumberSettingField(
                        value = s.ircHistoryLimit,
                        range = 0..500,
                        onCommit = { n -> onUpdate { copy(ircHistoryLimit = n) } },
                        label = { Text(stringResource(R.string.setting_messages)) },
                    )
                }
            }

            item(key = "set_84") { SettingToggle(stringResource(R.string.setting_count_unread), s.ircHistoryCountsAsUnread) { onUpdate { copy(ircHistoryCountsAsUnread = !ircHistoryCountsAsUnread) } } }
            item(key = "set_85") { SettingToggle(stringResource(R.string.setting_trigger_notif), s.ircHistoryTriggersNotifications) { onUpdate { copy(ircHistoryTriggersNotifications = !ircHistoryTriggersNotifications) } } }

            }

            if (onePage || current == SettingsCategory.TRANSFERS) {
            if (onePage) item(key = "hdr_TRANSFERS") { OnePageHeader(SettingsCategory.TRANSFERS) }

            item(key = "set_86") { SettingToggle(stringResource(R.string.setting_enable_dcc), s.dccEnabled) { onUpdate { copy(dccEnabled = !dccEnabled) } } }

            if (s.dccEnabled) {
                item(key = "set_87") {
                    SettingToggle(stringResource(R.string.setting_dcc_secure), s.dccSecure) {
                        onUpdate { copy(dccSecure = !dccSecure) }
                    }
                }
                item(key = "set_88") {
                    Text(
                        stringResource(R.string.setting_dcc_secure_desc),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = androidx.compose.ui.Modifier.padding(bottom = 4.dp)
                    )
                }
            }

            item(key = "set_89") {
                val dccFolderLabel = if (s.dccDownloadFolderUri.isNullOrBlank()) stringResource(R.string.setting_dcc_downloads_default) else stringResource(R.string.setting_dcc_downloads_custom)
                Column(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.setting_download_folder), style = MaterialTheme.typography.titleSmall)
                    Text(dccFolderLabel, style = MaterialTheme.typography.bodySmall)
                    if (!s.dccDownloadFolderUri.isNullOrBlank()) {
                        Text(s.dccDownloadFolderUri, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { dccFolderPicker.launchPicker(ctx, null) }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.setting_choose_folder)) }
                        if (!s.dccDownloadFolderUri.isNullOrBlank()) {
                            OutlinedButton(onClick = {
                                releaseFolder(s.dccDownloadFolderUri, s.logFolderUri)
                                onUpdate { copy(dccDownloadFolderUri = null) }
                            }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                                Text(stringResource(R.string.reset))
                            }
                        }
                    }
                }
            }

            item(key = "set_90") {
                NumberSettingField(
                    value = s.dccIncomingPortMin,
                    range = 1..65535,
                    onCommit = { n ->
                        onUpdate { copy(dccIncomingPortMin = n, dccIncomingPortMax = maxOf(dccIncomingPortMax, n)) }
                    },
                    label = { Text(stringResource(R.string.setting_incoming_port_min)) },
                )
            }

            item(key = "set_91") {
                NumberSettingField(
                    value = s.dccIncomingPortMax,
                    range = 1..65535,
                    onCommit = { n ->
                        onUpdate { copy(dccIncomingPortMax = n, dccIncomingPortMin = minOf(dccIncomingPortMin, n)) }
                    },
                    label = { Text(stringResource(R.string.setting_incoming_port_max)) },
                )
            }

            }

            if (onePage || current == SettingsCategory.BACKUP) {
            if (onePage) item(key = "hdr_BACKUP") { OnePageHeader(SettingsCategory.BACKUP) }

            item(key = "set_92") {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.setting_backup_export_desc),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { showExportDialog = true }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                            Text(stringResource(R.string.settings_export_backup))
                        }
                        OutlinedButton(onClick = {
                            importBackupLauncher.launchPicker(ctx, arrayOf("application/json", "text/plain", "*/*"))
                        }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                            Text(stringResource(R.string.settings_restore_backup))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.setting_restore_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "set_93") { Spacer(Modifier.height(16.dp)) }
                }
            }
            }
        }

        }
        }
    }
    if (showExportDialog) {
        ExportBackupDialog(
            onExport = { passphrase ->
                showExportDialog = false
                pendingExportPassphrase = passphrase
                exportBackupLauncher.launchPicker(ctx, backupFileName)
            },
            onDismiss = { showExportDialog = false },
        )
    }

    state.restorePassphraseUri?.let { pending ->
        RestorePassphraseDialog(
            wrong = state.restorePassphraseWrong,
            onRestore = { passphrase -> onRestoreBackup(Uri.parse(pending), passphrase, false) },
            onRestoreWithout = { onRestoreBackup(Uri.parse(pending), null, true) },
            onDismiss = onCancelRestore,
        )
    }

    // Restore confirmation dialog
    if (showRestoreConfirmDialog) {
        AlertDialog(
            onDismissRequest = {
                showRestoreConfirmDialog = false
                pendingRestoreUri = null
            },
            title = { Text(stringResource(R.string.settings_restore_confirm_title)) },
            text = {
                Text(
                    stringResource(R.string.setting_restore_confirm)
                )
            },
            confirmButton = {
                Button(onClick = {
                    showRestoreConfirmDialog = false
                    pendingRestoreUri?.let { uri -> onImportBackup(uri) }
                    pendingRestoreUri = null
                }, modifier = Modifier.tvInitialFocus().focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.settings_restore_confirm_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRestoreConfirmDialog = false
                    pendingRestoreUri = null
                }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Backup / restore result dialog
    if (confirmDeleteLogs) {
        AlertDialog(
            onDismissRequest = { confirmDeleteLogs = false },
            title = { Text(stringResource(R.string.setting_logs_delete_title)) },
            text = { Text(stringResource(R.string.setting_logs_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteLogs = false
                    onDeleteLogs { logsScope.launch { logsBytes = onMeasureLogs() } }
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteLogs = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (showBackupResultDialog && state.backupMessage != null) {
        AlertDialog(
            onDismissRequest = {
                showBackupResultDialog = false
                onClearBackupMessage()
            },
            title = {
                Text(stringResource(if (state.backupIsError) R.string.setting_backup_error else R.string.setting_backup_done))
            },
            text = { Text(state.backupMessage) },
            confirmButton = {
                TextButton(onClick = {
                    showBackupResultDialog = false
                    onClearBackupMessage()
                }, modifier = Modifier.tvInitialFocus().focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.settings_ok))
                }
            }
        )
    }

    if (showBatteryHelpDialog) {
        AlertDialog(
            onDismissRequest = { showBatteryHelpDialog = false },
            title = { Text(stringResource(R.string.setting_keep_alive)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.setting_battery_tip)
                    )
                    // Before the buttons: unrestricted battery use isn't always enough.
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.battery_maker_note))
                    val tipsDescription = stringResource(R.string.battery_phone_tips_cd)
                    TextButton(onClick = {
                        showBatteryHelpDialog = false
                        ctx.startActivityOrToast(
                            Intent(Intent.ACTION_VIEW, Uri.parse(dontKillMyAppUrl())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }, modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics {
                        contentDescription = tipsDescription
                    }) {
                        Text(stringResource(R.string.battery_phone_tips))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showBatteryHelpDialog = false
                    requestUnrestrictedBattery(ctx)
                }, modifier = Modifier.tvInitialFocus().focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.perm_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatteryHelpDialog = false }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                    Text(stringResource(R.string.not_now))
                }
            }
        )
    }

}
