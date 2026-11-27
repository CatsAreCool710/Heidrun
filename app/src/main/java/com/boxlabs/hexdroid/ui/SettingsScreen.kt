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

    val showBatteryHelpDialogState = remember { mutableStateOf(false) }
    var showBatteryHelpDialog by showBatteryHelpDialogState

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
    val logsBytesState = remember { mutableStateOf<Long?>(null) }
    var logsBytes by logsBytesState
    val confirmDeleteLogsState = remember { mutableStateOf(false) }
    var confirmDeleteLogs by confirmDeleteLogsState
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


    fun releaseFolder(old: String?, stillUsed: String?) = releaseFolderGrant(ctx, old, stillUsed)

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
                appearanceSettings(state, s, ctx, onUpdate, onePage, uiFontPicker, chatFontPicker)
            }

            if (onePage || current == SettingsCategory.MEDIA) {
                mediaSettings(state, s, ctx, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.CHAT) {
                chatSettings(state, s, ctx, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.ALIASES) {
                aliasSettings(state, s, ctx, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.HIGHLIGHTS) {
                highlightSettings(state, s, ctx, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.IRC) {
                ircSettings(state, s, ctx, onUpdate, onePage, onOpenIgnoreList, onOpenScripts, onWebPushToggled, onSelectPushDistributor, showBatteryHelpDialogState)
            }

            if (onePage || current == SettingsCategory.NOTIFICATIONS) {
                notificationSettings(state, s, ctx, onUpdate, onePage, onPreviewSound, onPreviewHaptic, onPreviewHighlightVibration)
            }

            if (onePage || current == SettingsCategory.ACCESSIBILITY) {
                accessibilitySettings(state, s, ctx, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.LOGGING) {
                loggingSettings(state, s, ctx, onUpdate, onePage, logsBytesState, confirmDeleteLogsState, exportLogsLauncher, folderPicker)
            }

            if (onePage || current == SettingsCategory.PRIVACY) {
                privacySettings(state, s, ctx, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.HISTORY) {
                historySettings(state, s, ctx, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.TRANSFERS) {
                transferSettings(state, s, ctx, onUpdate, onePage, dccFolderPicker)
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
