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

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fail.terrible.dev.heidrun.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import fail.terrible.dev.heidrun.AppSound
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.FontChoice
import fail.terrible.dev.heidrun.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.saveable.rememberSaveable
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.SymbolIcon
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.pageKeyScroll
import fail.terrible.dev.heidrun.ui.kit.ConfirmDialog
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.InfoDialog
import fail.terrible.dev.heidrun.ui.kit.KitDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: UiState,
    onBack: () -> Unit,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onOpenNetworks: () -> Unit,
    onOpenIgnoreList: () -> Unit,
    onOpenScripts: () -> Unit = {},
    /** Export a backup to the picked file, with passwords encrypted by the passphrase when one is given. */
    onExportBackup: (Uri, String?) -> Unit = { _, _ -> },
    /** Bytes used by logs in app storage. */
    onMeasureLogs: suspend () -> Long = { 0L },
    onExportLogs: (Uri) -> Unit = {},
    onDeleteLogs: (onDone: () -> Unit) -> Unit = {},
    /** A log folder was chosen, given by its address; the same one again too. */
    onLogFolderChosen: (String) -> Unit = {},
    /** The page a command asked for has been opened. */
    onSettingsRequestDone: () -> Unit = {},
    /** Bytes the kept history takes. */
    onMeasureHistory: suspend () -> Long = { 0L },
    onExportHistory: (Uri, fail.terrible.dev.heidrun.HistoryExport) -> Unit = { _, _ -> },
    /** Every conversation with history kept, to choose what to export. */
    onListKept: suspend () -> List<fail.terrible.dev.heidrun.ClosedConversation> = { emptyList() },
    onListClosed: suspend () -> List<fail.terrible.dev.heidrun.ClosedConversation> = { emptyList() },
    onOpenClosed: (fail.terrible.dev.heidrun.ClosedConversation) -> Unit = {},
    onDeleteClosed: (fail.terrible.dev.heidrun.ClosedConversation, () -> Unit) -> Unit = { _, _ -> },
    onDeleteHistory: (onDone: () -> Unit) -> Unit = {},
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
    /** Says a line in Heidrun's own voice, for Try voice; false when its engine can't start. */
    onTryVoice: () -> Boolean = { true },
    /** What each /sysinfo part sends from this phone, for System info to show; read off the main thread. */
    sysinfoPreview: suspend () -> Map<String, String?> = { emptyMap() },
) {
    val s = state.settings
    val ctx = LocalContext.current

    val showBatteryHelpDialogState = remember { mutableStateOf(false) }
    var showBatteryHelpDialog by showBatteryHelpDialogState

    // Backup / restore state
    var showExportDialog by remember { mutableStateOf(false) }
    // Held only between the export dialog and the file picker's answer, and never kept with the
    // screen's saved state. If Heidrun is closed meanwhile, only that passwords were wanted is
    // kept, and the passphrase is asked again for the file chosen, rather than the backup being
    // written without them.
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
    var exportWantsPasswords by rememberSaveable { mutableStateOf(false) }
    var askPassphraseFor by rememberSaveable { mutableStateOf<String?>(null) }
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
        "heidrun_backup_$ts.json"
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
    val historyBytesState = remember { mutableStateOf<Long?>(null) }
    var historyBytes by historyBytesState
    val confirmDeleteHistoryState = remember { mutableStateOf(false) }
    var confirmDeleteHistory by confirmDeleteHistoryState
    LaunchedEffect(s.keepHistory) { historyBytes = onMeasureHistory() }
    // Closed conversations with history kept, read when Kept history opens and after one goes.
    var closedConversations by remember { mutableStateOf<List<fail.terrible.dev.heidrun.ClosedConversation>?>(null) }
    // The history export sheet: for one closed conversation, or to choose among all kept.
    var exportOnly by remember { mutableStateOf<fail.terrible.dev.heidrun.ClosedConversation?>(null) }
    var exportChoices by remember { mutableStateOf<List<fail.terrible.dev.heidrun.ClosedConversation>?>(null) }
    var confirmDeleteClosed by remember { mutableStateOf<fail.terrible.dev.heidrun.ClosedConversation?>(null) }
    val exportLogsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) onExportLogs(uri)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val pass = pendingExportPassphrase
        when {
            uri == null -> {}
            exportWantsPasswords && pass == null -> askPassphraseFor = uri.toString()
            else -> onExportBackup(uri, pass)
        }
        pendingExportPassphrase = null
        exportWantsPasswords = false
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
            onLogFolderChosen(uri.toString())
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
    val current = if (railLayout) (picked ?: SettingsCategory.entries.first()) else picked

    // One page: every category in one continuous list.
    val onePage = s.settingsOnePage
    LaunchedEffect(current, onePage) {
        if (onePage || current == SettingsCategory.KEPT_HISTORY) closedConversations = onListClosed()
    }
    var jumpTo by remember { mutableStateOf<SettingsCategory?>(null) }
    // Where each one-page heading sits in the list, noted as the list is built, so a jump goes
    // straight there instead of paging down until the heading appears.
    val headingIndex = remember { HashMap<String, Int>() }
    var jumpedTo by remember { mutableStateOf<SettingsCategory?>(null) }
    // A setting gone to from another page or from search: its page opens, then its row comes into
    // view and takes the screen reader's focus for a moment.
    var goneTo by remember { mutableStateOf<SettingTarget?>(null) }
    var targetKey by remember { mutableStateOf<String?>(null) }
    // Gives the row [key] the screen reader's focus for a moment, as going to a setting does.
    suspend fun focusRow(key: String) {
        targetKey = key
        kotlinx.coroutines.delay(1500)
        if (targetKey == key) targetKey = null
    }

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

    // The page a command opened, such as /sysinfo settings: Back from it goes back to the chat,
    // where the command was typed, rather than up through Settings.
    var openedByCommand by remember { mutableStateOf<SettingsCategory?>(null) }
    fun upOrOut() {
        if (openedByCommand != null && picked == openedByCommand) { openedByCommand = null; onBack() }
        else {
            // Back on the page above, on the button that opened this one.
            val from = picked
            picked = from?.parent
            val key = from?.openerKey
            if (from?.parent != null && key != null) goneTo = SettingTarget(from.parent, key)
        }
    }

    // Back goes up from the open category: on a narrow screen to the list, beside the list only
    // from a page within a page, such as Server notices within Notifications.
    val backGoesUp = !onePage && picked != null && (!railLayout || picked?.parent != null)
    // Back closes search first, then the open category, then the screen.
    BackHandler(enabled = searchOpen || backGoesUp) {
        if (searchOpen) closeSearch() else upOrOut()
    }

    val screenTitle = if (!onePage && !railLayout && current != null) stringResource(current.titleRes)
        else stringResource(R.string.settings_title)
    // The pane title has the screen reader say which screen or section opened.
    Scaffold(
        modifier = Modifier.semantics { paneTitle = screenTitle },
        topBar = {
            TopAppBar(
                title = {
                    Heading(screenTitle, style = androidx.compose.material3.LocalTextStyle.current, fontWeight = null)
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            when {
                                searchOpen -> closeSearch()
                                backGoesUp -> upOrOut()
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
                val known = headingIndex[key]
                if (known != null) listState.scrollToItem(known) else listState.scrollToItem(0)
                for (step in 0 until (if (known != null) 0 else 100)) {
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
            jumpedTo = target
        }
        // A page a command asked for, such as /sysinfo settings, and its row when it names one.
        LaunchedEffect(state.settingsRequest) {
            val r = state.settingsRequest ?: return@LaunchedEffect
            val cat = SettingsCategory.entries.firstOrNull { it.name == r.page }
            if (cat != null) {
                if (onePage) jumpTo = cat else { picked = cat; lastPicked = cat; openedByCommand = cat }
                if (r.key != null) goneTo = SettingTarget(cat, r.key)
            }
            onSettingsRequestDone()
        }
        // A setting gone to: once its page is open and any heading jump is done, page down to its
        // row, bring it to the top and give it the screen reader's focus, then let go.
        LaunchedEffect(goneTo) {
            val target = goneTo ?: return@LaunchedEffect
            snapshotFlow { jumpTo }.first { it == null }
            withFrameNanos { }
            withFrameNanos { }
            try {
                // Down from where the page is, then once from the top, for a row above it.
                var fromTop = false
                for (step in 0 until 100) {
                    val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == target.key }
                    if (hit != null) {
                        listState.scrollToItem(hit.index)
                        break
                    }
                    if (!listState.canScrollForward) {
                        if (fromTop) break
                        fromTop = true
                        listState.scrollToItem(0)
                    } else listState.scrollBy(listState.layoutInfo.viewportSize.height * 0.9f)
                    withFrameNanos { }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best effort, as for headings.
            }
            targetKey = target.key
            delay(1500)
            targetKey = null
            if (goneTo == target) goneTo = null
        }
        // The heading holds the screen reader's focus for a moment after a jump, then lets go.
        LaunchedEffect(jumpedTo) {
            if (jumpedTo != null) {
                kotlinx.coroutines.delay(1000)
                jumpedTo = null
            }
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
            KitField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = stringResource(R.string.buffer_toolbar_search_action),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).focusRequester(searchFocus).focusHighlight(RoundedCornerShape(4.dp)),
                leadingIcon = Icons.Filled.Search,
                trailing = {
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
                imeAction = ImeAction.Search,
                onImeAction = { focusManager.clearFocus() },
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
                found = searchResults,
                settings = s,
                hasLogs = (logsBytes ?: 0L) > 0L,
                onOpen = { entry ->
                    // One its screen hides until another is on goes to that one, which says so.
                    val need = entry.need as? SearchNeed.Setting
                    val target = need?.target?.takeIf { !need.isOn(s) }
                    if (target != null) {
                        if (onePage) jumpTo = target.category else { picked = target.category; lastPicked = target.category }
                        goneTo = target
                    } else if (onePage) jumpTo = entry.category else picked = entry.category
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
                    modifier = if (railLayout) {
                        Modifier.width(RAIL_WIDTH).fillMaxHeight()
                    } else {
                        Modifier.fillMaxSize()
                    },
                )
                if (railLayout) VerticalDivider()
            }

            // What each /sysinfo part sends, read once System info is shown.
            val sysinfoShown = onePage || current == SettingsCategory.SYSINFO || SYSINFO_GROUPS.any { it.first == current }
            val sysinfoFormat = listOf(s.sysinfoSizes, s.sysinfoDecimals, s.sysinfoAmounts, s.sysinfoUptime, s.sysinfoFahrenheit, s.sysinfoSeparator)
            val sysinfoValues by androidx.compose.runtime.produceState<Map<String, String?>?>(null, sysinfoShown, sysinfoFormat) {
                if (sysinfoShown) value = sysinfoPreview()
            }
            if (onePage || current != null) {
            CompositionLocalProvider(
                LocalJumpedCategory provides jumpedTo,
                LocalTargetSetting provides targetKey,
                LocalGoToSetting provides { t: SettingTarget ->
                    if (onePage) jumpTo = t.category else { picked = t.category; lastPicked = t.category }
                    goneTo = t
                },
            ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pageKeyScroll(listState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)

) {
            headingIndex.clear()
            with(IndexingListScope(this, headingIndex)) {
            if (onePage) item(key = "one_page_jump") { OnePageJumpMenu { jumpTo = it } }
            if (onePage || current == SettingsCategory.ACCESSIBILITY) {
                accessibilitySettings(state, s, ctx, onUpdate, onePage, onOpenSpeechLevels = { picked = SettingsCategory.SPEECH_LEVELS }, onTryVoice = onTryVoice)
            }

            if (onePage || current == SettingsCategory.SPEECH_LEVELS) {
                speechLevelSettings(s, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.KEYBOARD) {
                keyboardSettings(state, s, ctx, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.NOTIFICATIONS) {
                notificationSettings(state, s, ctx, onUpdate, onePage, onPreviewSound, onPreviewHaptic, onPreviewHighlightVibration)
                highlightSettings(state, s, ctx, onUpdate, onePage)
                // Server notices has a page of its own; on one page it follows this one.
                if (!onePage) item(key = "snote_open") {
                    Column(Modifier.fillMaxWidth()) {
                        KitButton(label = stringResource(R.string.snote_title), onClick = { picked = SettingsCategory.SNOTES }, modifier = Modifier.settingTarget("snote_open"))
                        Text(stringResource(R.string.snote_title_desc), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (onePage || current == SettingsCategory.SNOTES) {
                serverNoticeSettings(s, onUpdate, onePage, onOpen = { picked = it })
            }
            // Each group of server notices, a page of its own; on one page, each after Server notices.
            for ((page, _) in SNOTE_GROUPS) {
                if (onePage || current == page) snoteGroupSettings(page, s, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.SOUNDS) {
                soundSettings(s, onUpdate, onePage, onPreviewSound, onPreviewHaptic, onOpenGroup = { picked = it })
            }

            if (onePage || current == SettingsCategory.SOUND_FLOOD) soundFloodSettings(s, onUpdate, onePage)

            // Each kind of event's sounds, a page of its own; on one page, each after In-app sounds.
            for ((page, _) in SOUND_GROUPS) {
                if ((onePage && (s.appSoundsEnabled || s.appHapticsEnabled)) || current == page) {
                    soundGroupSettings(page, s, onUpdate, onePage, onPreviewSound, onPreviewHaptic,
                        onOpen = { if (onePage) jumpTo = it else picked = it })
                }
            }

            if (onePage || current == SettingsCategory.CHAT) {
                chatSettings(state, s, ctx, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.APPEARANCE) {
                appearanceSettings(state, s, ctx, onUpdate, onePage, uiFontPicker, chatFontPicker)
                paneLayoutSettings(s, onUpdate)
            }

            if (onePage || current == SettingsCategory.IRC) {
                ircSettings(state, s, ctx, onUpdate, onePage, onWebPushToggled, onSelectPushDistributor, showBatteryHelpDialogState)
            }

            if (onePage || current == SettingsCategory.EXTRAS) {
                extrasSettings(state, s, ctx, onUpdate, onePage, onOpenScripts, onOpenSysinfo = { picked = SettingsCategory.SYSINFO })
            }

            if (onePage || current == SettingsCategory.ALIASES) {
                aliasSettings(state, s, ctx, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.SYSINFO) {
                sysinfoSettings(s, onUpdate, onePage, onOpen = { picked = it })
            }
            // Its parts, by how much they tell, each a page; on one page, each after System info.
            for ((page, _) in SYSINFO_GROUPS) {
                if (onePage || current == page) sysinfoPartSettings(page, s, onUpdate, onePage, sysinfoValues)
            }

            if (onePage || current == SettingsCategory.PRIVACY) {
                privacySettings(state, s, ctx, onUpdate, onePage, onOpenIgnoreList)
            }

            if (onePage || current == SettingsCategory.MEDIA) {
                mediaSettings(state, s, ctx, onUpdate, onePage)
                transferSettings(state, s, ctx, onUpdate, onePage, dccFolderPicker)
            }

            if (onePage || current == SettingsCategory.LOGGING) {
                loggingSettings(state, s, ctx, onUpdate, onePage, logsBytesState, confirmDeleteLogsState, exportLogsLauncher, folderPicker,
                    onOpenKeptHistory = { picked = SettingsCategory.KEPT_HISTORY })
                historySettings(state, s, ctx, onUpdate, onePage)
            }

            if (onePage || current == SettingsCategory.KEPT_HISTORY) {
                keptHistorySettings(s, ctx, onUpdate, onePage, historyBytesState, confirmDeleteHistoryState,
                    onExportAll = { logsScope.launch { exportChoices = onListKept() } },
                    closed = closedConversations,
                    onOpenClosed = onOpenClosed,
                    onExportClosed = { c -> exportOnly = c },
                    onDeleteClosed = { c -> confirmDeleteClosed = c },
                )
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
                        KitButton(label = stringResource(R.string.settings_export_backup), onClick = { showExportDialog = true }, style = ButtonStyle.FILLED)
                        KitButton(label = stringResource(R.string.settings_restore_backup), onClick = {
                            importBackupLauncher.launchPicker(ctx, arrayOf("application/json", "text/plain", "*/*"))
                        })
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
        }
    }
    if (showExportDialog) {
        ExportBackupDialog(
            onExport = { passphrase ->
                showExportDialog = false
                pendingExportPassphrase = passphrase
                exportWantsPasswords = passphrase != null
                exportBackupLauncher.launchPicker(ctx, backupFileName)
            },
            onDismiss = { showExportDialog = false },
        )
    }
    askPassphraseFor?.let { target ->
        ExportBackupDialog(
            again = true,
            onExport = { passphrase ->
                askPassphraseFor = null
                onExportBackup(Uri.parse(target), passphrase)
            },
            // The file the picker made stays empty: it goes, rather than look like a backup.
            onDismiss = {
                askPassphraseFor = null
                runCatching { android.provider.DocumentsContract.deleteDocument(ctx.contentResolver, Uri.parse(target)) }
            },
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
        // Restoring replaces the settings and networks there are now.
        ConfirmDialog(
            title = stringResource(R.string.settings_restore_confirm_title),
            body = stringResource(R.string.setting_restore_confirm),
            confirmLabel = stringResource(R.string.settings_restore_confirm_ok),
            onConfirm = {
                showRestoreConfirmDialog = false
                pendingRestoreUri?.let { uri -> onImportBackup(uri) }
                pendingRestoreUri = null
            },
            onDismiss = {
                showRestoreConfirmDialog = false
                pendingRestoreUri = null
            },
        )
    }

    // Backup / restore result dialog
    if (confirmDeleteLogs) {
        ConfirmDialog(
            title = stringResource(R.string.setting_logs_delete_title),
            body = stringResource(R.string.setting_logs_delete_body),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                confirmDeleteLogs = false
                onDeleteLogs { logsScope.launch { logsBytes = onMeasureLogs(); focusRow("logs_size") } }
            },
            onDismiss = { confirmDeleteLogs = false },
        )
    }

    exportOnly?.let { c ->
        HistoryExportDialog(
            title = stringResource(R.string.setting_history_export),
            only = c,
            choices = emptyList(),
            onExport = onExportHistory,
            onDismiss = { exportOnly = null },
        )
    }
    exportChoices?.let { all ->
        HistoryExportDialog(
            title = stringResource(R.string.setting_history_export_all),
            only = null,
            choices = all,
            onExport = onExportHistory,
            onDismiss = { exportChoices = null },
        )
    }
    confirmDeleteClosed?.let { c ->
        ConfirmDialog(
            title = stringResource(R.string.closed_delete_title, c.buffer),
            body = stringResource(R.string.closed_delete_body),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                confirmDeleteClosed = null
                onDeleteClosed(c) {
                    logsScope.launch {
                        closedConversations = onListClosed(); historyBytes = onMeasureHistory()
                        // Its row is gone: the screen reader goes to the list's heading, or the next one.
                        focusRow(if (closedConversations.isNullOrEmpty()) "history_all_hdr" else "closed_hdr")
                    }
                }
            },
            onDismiss = { confirmDeleteClosed = null },
        )
    }

    if (confirmDeleteHistory) {
        ConfirmDialog(
            title = stringResource(R.string.setting_history_delete_title),
            body = stringResource(R.string.setting_history_delete_body),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                confirmDeleteHistory = false
                onDeleteHistory { logsScope.launch { historyBytes = onMeasureHistory(); closedConversations = onListClosed(); focusRow("history_all_hdr") } }
            },
            onDismiss = { confirmDeleteHistory = false },
        )
    }

    if (showBackupResultDialog && state.backupMessage != null) {
        InfoDialog(
            title = stringResource(if (state.backupIsError) R.string.setting_backup_error else R.string.setting_backup_done),
            onDismiss = {
                showBackupResultDialog = false
                onClearBackupMessage()
            },
            closeLabel = stringResource(R.string.settings_ok),
        ) {
            Text(state.backupMessage)
        }
    }

    if (showBatteryHelpDialog) {
        KitDialog(
            title = stringResource(R.string.setting_keep_alive),
            onDismiss = { showBatteryHelpDialog = false },
            dismissLabel = stringResource(R.string.not_now),
            confirm = DialogAction(stringResource(R.string.perm_allow)) {
                showBatteryHelpDialog = false
                requestUnrestrictedBattery(ctx)
            },
        ) {
            Text(stringResource(R.string.setting_battery_tip))
            // Before the buttons: unrestricted battery use isn't always enough.
            Text(stringResource(R.string.battery_maker_note))
            val tipsDescription = stringResource(R.string.battery_phone_tips_cd)
            KitButton(label = stringResource(R.string.battery_phone_tips), onClick = {
                showBatteryHelpDialog = false
                ctx.startActivityOrToast(
                    Intent(Intent.ACTION_VIEW, Uri.parse(dontKillMyAppUrl())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }, description = tipsDescription, style = ButtonStyle.TEXT)
        }
    }

}

/** [base], noting the index at which each one-page heading ("hdr_" key) lands, for jumps. */
private class IndexingListScope(
    private val base: androidx.compose.foundation.lazy.LazyListScope,
    private val headings: MutableMap<String, Int>,
) : androidx.compose.foundation.lazy.LazyListScope by base {
    private var count = 0

    override fun item(
        key: Any?,
        contentType: Any?,
        content: @Composable androidx.compose.foundation.lazy.LazyItemScope.() -> Unit,
    ) {
        if (key is String && key.startsWith("hdr_")) headings[key] = count
        count++
        base.item(key, contentType, content)
    }

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable androidx.compose.foundation.lazy.LazyItemScope.(index: Int) -> Unit,
    ) {
        this.count += count
        base.items(count, key, contentType, itemContent)
    }
}
