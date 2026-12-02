/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Modifier
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import fail.terrible.dev.heydrun.Feedback
import fail.terrible.dev.heydrun.acceptDcc
import fail.terrible.dev.heydrun.acceptDccResume
import fail.terrible.dev.heydrun.addScriptRepo
import fail.terrible.dev.heydrun.addZncNetwork
import fail.terrible.dev.heydrun.addZncServer
import fail.terrible.dev.heydrun.answerIdentify
import fail.terrible.dev.heydrun.answerInvite
import fail.terrible.dev.heydrun.answerZncLoad
import fail.terrible.dev.heydrun.cancelClose
import fail.terrible.dev.heydrun.cancelIncomingDcc
import fail.terrible.dev.heydrun.cancelOutgoingDcc
import fail.terrible.dev.heydrun.checkZncPush
import fail.terrible.dev.heydrun.clearDccTransfer
import fail.terrible.dev.heydrun.clearLinks
import fail.terrible.dev.heydrun.closeScriptView
import fail.terrible.dev.heydrun.copyUrl
import fail.terrible.dev.heydrun.dccSendPickLaunched
import fail.terrible.dev.heydrun.dccSendPickResult
import fail.terrible.dev.heydrun.dccSendPickUnavailable
import fail.terrible.dev.heydrun.deleteZncNetwork
import fail.terrible.dev.heydrun.dismissLink
import fail.terrible.dev.heydrun.feedback
import fail.terrible.dev.heydrun.finishClose
import fail.terrible.dev.heydrun.getPartialFor
import fail.terrible.dev.heydrun.sendReportToOps
import fail.terrible.dev.heydrun.reportText
import fail.terrible.dev.heydrun.closeReport
import fail.terrible.dev.heydrun.canReportToOps
import fail.terrible.dev.heydrun.answerTerms
import fail.terrible.dev.heydrun.showTerms
import fail.terrible.dev.heydrun.ignoreNick
import fail.terrible.dev.heydrun.ignoreNotifications
import fail.terrible.dev.heydrun.initScripts
import fail.terrible.dev.heydrun.installCatalogueScript
import fail.terrible.dev.heydrun.installScript
import fail.terrible.dev.heydrun.installScriptFromLink
import fail.terrible.dev.heydrun.loadScriptCatalogue
import fail.terrible.dev.heydrun.openIgnoreList
import fail.terrible.dev.heydrun.openLinkSource
import fail.terrible.dev.heydrun.openUrl
import fail.terrible.dev.heydrun.readScript
import fail.terrible.dev.heydrun.rejectDcc
import fail.terrible.dev.heydrun.rejectDccChat
import fail.terrible.dev.heydrun.reloadScripts
import fail.terrible.dev.heydrun.removeScript
import fail.terrible.dev.heydrun.removeScriptRepo
import fail.terrible.dev.heydrun.requestDccSendPick
import fail.terrible.dev.heydrun.runScriptLauncher
import fail.terrible.dev.heydrun.scriptFilePickResult
import fail.terrible.dev.heydrun.scriptScreenChanged
import fail.terrible.dev.heydrun.scriptViewAction
import fail.terrible.dev.heydrun.sendBouncerServ
import fail.terrible.dev.heydrun.setAlwaysOn
import fail.terrible.dev.heydrun.setDccAutoAccept
import fail.terrible.dev.heydrun.setDccEnabled
import fail.terrible.dev.heydrun.setDccSendMode
import fail.terrible.dev.heydrun.setIgnoreTypes
import fail.terrible.dev.heydrun.setLinksFilter
import fail.terrible.dev.heydrun.setScriptEnabled
import fail.terrible.dev.heydrun.setScriptOption
import fail.terrible.dev.heydrun.setScriptOptionValue
import fail.terrible.dev.heydrun.setUpZncPush
import fail.terrible.dev.heydrun.pinSojuClientCert
import fail.terrible.dev.heydrun.R
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import fail.terrible.dev.heydrun.AppScreen
import fail.terrible.dev.heydrun.acceptDccChat
import fail.terrible.dev.heydrun.answerIrcLink
import fail.terrible.dev.heydrun.buildDebugInfo
import fail.terrible.dev.heydrun.confirmShare
import fail.terrible.dev.heydrun.deleteNetwork
import fail.terrible.dev.heydrun.loadOlderHistory
import fail.terrible.dev.heydrun.previewAppHaptic
import fail.terrible.dev.heydrun.previewAppSound
import fail.terrible.dev.heydrun.previewHighlightVibration
import fail.terrible.dev.heydrun.restoreBackup
import fail.terrible.dev.heydrun.saveEditingNetwork
import fail.terrible.dev.heydrun.setNetworkAutoConnect
import fail.terrible.dev.heydrun.shareFile
import fail.terrible.dev.heydrun.showZncPushCommands
import fail.terrible.dev.heydrun.sojuClientCertCommand
import fail.terrible.dev.heydrun.splitBufferKey
import fail.terrible.dev.heydrun.startDccChat
import fail.terrible.dev.heydrun.sysinfoPreview
import fail.terrible.dev.heydrun.testZncPush
import fail.terrible.dev.heydrun.trustFirstCertificate
import fail.terrible.dev.heydrun.turnOffZncPush
import fail.terrible.dev.heydrun.ui.script.ScriptsScreen
import fail.terrible.dev.heydrun.ui.script.ScriptViewHost
import fail.terrible.dev.heydrun.IrcViewModel
import fail.terrible.dev.heydrun.cancelShare
import fail.terrible.dev.heydrun.clearMentions
import fail.terrible.dev.heydrun.deliverShare
import fail.terrible.dev.heydrun.dismissMention
import fail.terrible.dev.heydrun.openMention
import fail.terrible.dev.heydrun.resolvePasteGuard
import fail.terrible.dev.heydrun.sendComposerReply
import fail.terrible.dev.heydrun.data.ThemeMode
import fail.terrible.dev.heydrun.ui.theme.HeydrunTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import fail.terrible.dev.heydrun.INTRO_TOUR_VERSION
import fail.terrible.dev.heydrun.ui.tour.IntroTourOverlay
import fail.terrible.dev.heydrun.ui.tour.IntroTourActionId
import androidx.compose.ui.platform.LocalWindowInfo
import fail.terrible.dev.heydrun.unignoreNick
import fail.terrible.dev.heydrun.unignoreNotifications
import fail.terrible.dev.heydrun.updateCatalogueScripts
import kotlinx.coroutines.delay
import fail.terrible.dev.heydrun.ui.tour.LocalTourRegistry
import fail.terrible.dev.heydrun.ui.tour.LocalTourEvents
import fail.terrible.dev.heydrun.ui.tour.TourEvent
import fail.terrible.dev.heydrun.speakNow
import fail.terrible.dev.heydrun.ui.tour.TourRegistry
import fail.terrible.dev.heydrun.ui.tour.buildIntroTour
import fail.terrible.dev.heydrun.ui.kit.CheckRow
import fail.terrible.dev.heydrun.ui.kit.FieldKind
import fail.terrible.dev.heydrun.ui.kit.KitField
import fail.terrible.dev.heydrun.ui.kit.ConfirmDialog
import fail.terrible.dev.heydrun.ui.kit.DialogAction
import fail.terrible.dev.heydrun.ui.kit.KitDialog
import fail.terrible.dev.heydrun.ui.kit.LocalFeedback
import fail.terrible.dev.heydrun.ui.kit.LocalThickFocus
import kotlinx.coroutines.flow.collectLatest

@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun AppRoot(
    vm: IrcViewModel,
    onExit: () -> Unit = {},
) {
    // LocalActivity rather than casting the context, which a wrapped context would break.
    val mainActivity = LocalActivity.current as? fail.terrible.dev.heydrun.MainActivity
    val state by vm.state.collectAsStateWithLifecycle()
    val scriptLaunchers by vm.scriptLaunchers.collectAsState()
    val mountedScriptView by vm.scriptView.collectAsState()
    val scriptFilePick by vm.scriptFilePick.collectAsState()
    val scriptFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> vm.scriptFilePickResult(uri) }
    // DCC send file choice. The target is held in the view model, so it survives the activity
    // being recreated while the picker is open.
    val dccSendPick by vm.dccSendPick.collectAsState()
    val dccSendPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> vm.dccSendPickResult(uri) }
    val launchDccSendPicker: (IrcViewModel.DccSendPick) -> Unit = { pick ->
        vm.dccSendPickLaunched(pick.id)
        try {
            dccSendPicker.launch(arrayOf(pick.mimeFilter))
        } catch (_: android.content.ActivityNotFoundException) {
            vm.dccSendPickUnavailable()
        }
    }

    val bouncerActions = remember(vm) {
        BouncerNetworkActions(
            refresh = vm::refreshBouncerNetworks,
            import = vm::cloneBouncerNetwork,
            importAll = vm::importAllBouncerNetworks,
            add = vm::addBouncerNetwork,
            edit = vm::editBouncerNetwork,
            delete = vm::deleteBouncerNetwork,
            serv = vm::sendBouncerServ,
            zncAdd = vm::addZncNetwork,
            zncAddServer = vm::addZncServer,
            zncDelete = vm::deleteZncNetwork,
        )
    }

    val tourRegistry = remember { TourRegistry() }
    var tourActive by rememberSaveable { mutableStateOf(false) }
    var tourStepIndex by rememberSaveable { mutableIntStateOf(0) }
    var tourReturnScreen by rememberSaveable { mutableStateOf<AppScreen?>(null) }
    var tourSuppressedThisSession by rememberSaveable { mutableStateOf(false) }

    // Android 17+: request ACCESS_LOCAL_NETWORK when user tries to connect to a LAN server.
    var localNetworkPermissionNetId by remember { mutableStateOf<String?>(null) }
    val requestLocalNetwork = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val netId = localNetworkPermissionNetId
        localNetworkPermissionNetId = null
        if (granted && netId != null) vm.retryAfterLocalNetworkPermission(netId)
        else vm.dismissLocalNetworkWarning()
    }

    // Android 17+: the same permission for a DCC offer from a peer on the local network, asked when
    // it's accepted.
    val requestDccLan = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> vm.onDccLanPermissionResult(granted) }
    LaunchedEffect(state.dccLanPermissionAsk) {
        if (state.dccLanPermissionAsk) requestDccLan.launch("android.permission.ACCESS_LOCAL_NETWORK")
    }

    // Track whether the welcome screen was shown and completed this session.
    var welcomeCompletedThisSession by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.initScripts() }

    // Show the welcome screen on first launch (before the tour).
    // It's gated on settingsLoaded so we don't flash it before prefs are read.
    val showWelcome = state.settingsLoaded &&
        !state.settings.welcomeCompleted &&
        !welcomeCompletedThisSession
    // Then the permissions step. It is saved, since choosing a language on the welcome screen
    // can recreate the activity.
    val showPermissions = state.settingsLoaded && !showWelcome && !state.settings.permissionsStepDone

    // Keep the step list stable while the tour is running.
    // (Dynamic insertion/removal can cause the tour to "jump" screens unexpectedly.)
    val tourContext = LocalContext.current
    val tourSteps = remember { buildIntroTour(tourContext) }
    // Resources rather than the context, so the step announced follows a language change.
    val tourRes = androidx.compose.ui.platform.LocalResources.current
    val currentTourStep = tourSteps.getOrNull(tourStepIndex).takeIf { tourActive }

    val startTour: (auto: Boolean) -> Unit = { auto ->
        // Remember where the user was so we can return them when the tour ends.
        tourReturnScreen = state.screen
        tourActive = true
        tourStepIndex = 0
        // Mark as seen immediately so it doesn't replay forever if the app is closed mid-tour,
        // and so a user who skips it won't see it again on next startup.
        if (state.settings.introTourSeenVersion < INTRO_TOUR_VERSION) {
            vm.updateSettings { copy(introTourSeenVersion = INTRO_TOUR_VERSION) }
        }
    }

    val finishTour: () -> Unit = {
        tourSuppressedThisSession = true
        tourActive = false
        vm.updateSettings { copy(introTourSeenVersion = INTRO_TOUR_VERSION) }
        tourReturnScreen?.let { vm.goTo(it) }
        tourReturnScreen = null
    }

    // Auto-run on first launch (or after a tour bump).
    LaunchedEffect(state.settingsLoaded, state.settings.introTourSeenVersion) {
        if (state.settingsLoaded && !tourActive && !tourSuppressedThisSession && state.settings.introTourSeenVersion < INTRO_TOUR_VERSION && tourSteps.isNotEmpty()) {
            startTour(true)
        }
    }

    // Keep navigation in sync with the active tour step.
    LaunchedEffect(tourActive, tourStepIndex, state.screen) {
        if (!tourActive) return@LaunchedEffect
        val desired = currentTourStep?.screen ?: return@LaunchedEffect
        if (state.screen != desired) vm.goTo(desired)
    }

    // Clear stale target rects when the tour step changes, not on every screen change.
    // Clearing on screen change was too aggressive: lazy-column items off-screen never
    // re-register, leaving the registry permanently empty for those steps.
    LaunchedEffect(tourStepIndex) { tourRegistry.targets.clear() }

    // The interactive steps: a step asking for something goes on once the app reports it done.
    var tourJustDone by remember { mutableStateOf(false) }
    val advanceTour: () -> Unit = {
        val next = tourStepIndex + 1
        if (next >= tourSteps.size) finishTour() else tourStepIndex = next
    }
    val reportTourEvent: (TourEvent) -> Unit = { ev ->
        if (tourActive && tourSteps.getOrNull(tourStepIndex)?.waitFor == ev) {
            tourJustDone = true
            advanceTour()
        }
    }
    // Each step is spoken as it comes, "Step 3 of 13: title. What to do.", after "Done." when
    // the last one was done, as SandFly's tutorial does; a task's step again after 25 seconds,
    // three times at most. On a wide screen, where the list is always shown, its steps are left out.
    val tourWide = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= 600.dp
    val tourDone = stringResource(R.string.tour_step_done)
    LaunchedEffect(tourActive, tourStepIndex) {
        if (!tourActive) return@LaunchedEffect
        val s = tourSteps.getOrNull(tourStepIndex) ?: return@LaunchedEffect
        if (s.skipWhenWide && tourWide) {
            advanceTour()
            return@LaunchedEffect
        }
        delay(350)
        // A step with a task leaves the screen reader where it is, so it's spoken. Any other
        // moves the screen reader to its title, which reads it; speaking it too read it twice.
        val text = tourRes.getString(R.string.tour_step_announce, tourStepIndex + 1, tourSteps.size, s.title, s.body)
        if (s.waitFor != null) {
            vm.speakNow(if (tourJustDone) "$tourDone $text" else text)
        } else if (tourJustDone) vm.speakNow(tourDone)
        tourJustDone = false
        if (s.waitFor != null) repeat(3) {
            delay(25_000)
            vm.speakNow(text)
        }
    }


    // Keep connection state in sync when returning to foreground.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.resyncConnectionsOnResume()
            }
        }
        val lifecycle = lifecycleOwner.lifecycle
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }


    val reduceMotion = rememberReduceMotion()
    val themeMode = state.settings.themeMode
    val darkTheme = when (themeMode) {
        ThemeMode.DARK, ThemeMode.MATRIX, ThemeMode.TERMINAL, ThemeMode.HIGH_CONTRAST_DARK -> true
        ThemeMode.LIGHT, ThemeMode.HIGH_CONTRAST_LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }


    // Ensure status/nav bar icon colors follow the in-app theme selection (not just system night mode).
    val view = LocalView.current
    val activity = LocalActivity.current
    DisposableEffect(darkTheme, view) {
        activity?.let { act ->
            val controller = WindowCompat.getInsetsController(act.window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            // On pre-API 30, the system bars are painted using the XML theme colours
            // (values/themes.xml hard-codes white for light mode). When the user picks a
            // dark in-app theme those XML colours are never updated, producing white
            // stripes on the status and nav bars. Set them programmatically here so they
            // always match the active in-app theme regardless of OS version.
            @Suppress("DEPRECATION") // statusBarColor/navigationBarColor deprecated in API 35,
            // but this branch only runs on pre-API 30 where they are the correct API.
            if (Build.VERSION.SDK_INT < 30) {
                val barColor = if (darkTheme) 0xFF121212.toInt() else 0xFFFFFFFF.toInt()
                act.window.statusBarColor = barColor
                act.window.navigationBarColor = barColor
            }
        }
        onDispose { }
    }

    val baseDensity = LocalDensity.current
    val fontScale = state.settings.fontScale.coerceIn(0.60f, 2.00f)
    // Replacing the density drops Android 14's non-linear font scaling, so only when needed.
    val scaledDensity = if (fontScale == 1f) baseDensity
        else Density(density = baseDensity.density, fontScale = baseDensity.fontScale * fontScale)

    key(themeMode, state.settings.fontChoice, state.settings.customFontPath) {
        HeydrunTheme(
            themeMode = themeMode,
            themeColor = state.settings.themeColor,
            themeColorCustomInt = state.settings.themeColorCustomInt,
            fontChoice = state.settings.fontChoice,
            customFontPath = state.settings.customFontPath,
            fullStrengthText = state.settings.fullStrengthText,
        ) {
        Surface(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Always listening: a mention flashes only with Flash for mentions on, which the
                // sender checks, and a script's flash uses it too.
                .mentionFlash(vm.mentionFlash, MaterialTheme.colorScheme.tertiary)
                // Test tags as view ids, so SandFly's scripts and custom labels can name controls.
                .semantics { testTagsAsResourceId = true }
        ) {
        // The app's feedback, one snackbar at a time above every screen: seen, and read as a
        // polite live region (see IrcViewModel.feedback).
        val feedbackHost = remember { androidx.compose.material3.SnackbarHostState() }
        LaunchedEffect(Unit) {
            vm.feedbackMessages.collectLatest { feedbackHost.currentSnackbarData?.dismiss(); feedbackHost.showSnackbar(it) }
        }
        // Closing a conversation whose history is kept, with When you close a conversation on Ask.
        state.closeAsk?.let { ask ->
            val (askNet, askName) = fail.terrible.dev.heydrun.splitBufferKey(ask.key)
            val netName = state.networks.firstOrNull { it.id == askNet }?.name ?: askNet
            CloseHistoryDialog(
                name = bufferLabel(ask.key, state.networks),
                fileName = conversationFileName(netName, askName),
                onKeep = { remember ->
                    if (remember) vm.updateSettings { copy(closedHistory = closedHistoryFor(delete = false)) }
                    vm.finishClose(ask.key, deleteHistory = false, ask.parted)
                },
                onDelete = { remember ->
                    if (remember) vm.updateSettings { copy(closedHistory = closedHistoryFor(delete = true)) }
                    vm.finishClose(ask.key, deleteHistory = true, ask.parted)
                },
                onExport = { uri -> vm.exportConversation(uri, askNet, askName) },
                onCancel = { vm.cancelClose() },
            )
        }
        androidx.compose.material3.SnackbarHost(
            feedbackHost,
            Modifier.align(Alignment.BottomCenter).zIndex(10f).navigationBarsPadding().imePadding(),
        )

        // Welcome screen gate: shown before everything else on first launch.
        if (showWelcome) {
            WelcomeScreen(
                onContinue = { langCode, nick, keepHistory, keepLogs, keepEncrypted ->
                    vm.completeWelcome(langCode, nick, keepHistory, keepLogs, keepEncrypted, termsAccepted = true)
                    welcomeCompletedThisSession = true
                }
            )
        } else if (showPermissions) {
            PermissionsScreen(onContinue = { vm.completePermissionsStep() })
        } else {

        CompositionLocalProvider(
            LocalFeedback provides { text -> vm.feedback(text, Feedback.RESULT) },
            LocalDensity provides scaledDensity,
            LocalTourRegistry provides tourRegistry,
            LocalTourEvents provides reportTourEvent,
            LocalReduceMotion provides reduceMotion,
            LocalThickFocus provides state.settings.thickFocus,
            LocalNickMarkers provides state.settings.nickMarkers,
            LocalSwipeToReply provides state.settings.swipeToReply,
            LocalFullStrengthText provides state.settings.fullStrengthText,
            androidx.compose.material3.LocalMinimumInteractiveComponentSize provides
                (if (state.settings.largerTargets) 56.dp else 48.dp),
            fail.terrible.dev.heydrun.ui.script.LocalScriptImagesAllowed provides state.settings.scriptImagesEnabled,
        ) {

            // Tour back handling: step back, or exit the tour on the first step.
            // Back steps back through the tour. While a step asks for something, the app's own Back
            // (closing the list or the menu, which is what the step wants) comes first; Back that
            // would leave the app says how to leave the tour instead, as SandFly's tutorial does.
            val tourBackHint = stringResource(R.string.tour_back_hint)
            BackHandler(enabled = tourActive) {
                if (currentTourStep?.waitFor != null) {
                    vm.speakNow(tourBackHint)
                    return@BackHandler
                }
                if (tourStepIndex > 0) tourStepIndex -= 1 else finishTour()
            }

            // Only intercept back when we have an in-app screen to pop.
            BackHandler(enabled = !tourActive && state.screen != AppScreen.CHAT) {
                when (state.screen) {
                    AppScreen.NETWORK_EDIT -> vm.cancelEditNetwork()
                    AppScreen.LIST,
                    AppScreen.SETTINGS,
                    AppScreen.TRANSFERS,
                    AppScreen.SCRIPTS,
                    AppScreen.ABOUT -> vm.backToChat()
                    AppScreen.IGNORE -> vm.goTo(AppScreen.SETTINGS)
                    // Mirror the top-bar arrow: Trusted Senders was opened from Transfers,
                    // so system Back returns there rather than jumping to chat.
                    AppScreen.DCC_TRUSTED -> vm.goTo(AppScreen.TRANSFERS)
                    AppScreen.NETWORKS -> vm.backToChat()
                    else -> vm.backToChat()
                }
            }


            // A pane title per screen, so the screen reader says where a navigation landed;
            // in chat it is the buffer, so switching buffers says which one opened. Settings
            // and the network editor set their own, as their sections change the title too.
            val screenTitle: String? = when (state.screen) {
                AppScreen.CHAT -> state.selectedBuffer.takeIf { it.isNotBlank() }
                    ?.let { bufferLabel(it, state.networks) }
                AppScreen.NETWORKS -> stringResource(R.string.networks_title)
                AppScreen.LIST -> stringResource(R.string.list_channels_title)
                AppScreen.SCRIPTS -> stringResource(R.string.scripts_title)
                AppScreen.TRANSFERS -> stringResource(R.string.transfers_title)
                AppScreen.ABOUT -> stringResource(R.string.about_title)
                AppScreen.DCC_TRUSTED -> stringResource(R.string.dcc_trusted_title)
                AppScreen.IGNORE -> stringResource(R.string.ignore_title)
                AppScreen.MENTIONS -> stringResource(R.string.mentions_title)
                AppScreen.LINKS -> stringResource(R.string.links_title)
                else -> null
            }
            Box(modifier = Modifier.fillMaxSize().then(
                if (screenTitle != null) Modifier.semantics { paneTitle = screenTitle } else Modifier
            )) {

            // Preserve each screen's rememberSaveable state across navigation.
            val screenStateHolder = rememberSaveableStateHolder()
            // Once an edit ends, saved or left, the network editor opens afresh next time: at
            // its list of sections, not the page last open. A trip away mid-edit keeps it.
            val editingNetwork = state.editingNetwork != null
            LaunchedEffect(editingNetwork) {
                if (!editingNetwork) screenStateHolder.removeState(AppScreen.NETWORK_EDIT)
            }
            // The screen stays usable and readable during the tour, which asks the user to use it.
            Box(Modifier.fillMaxSize()) {
            screenStateHolder.SaveableStateProvider(state.screen) {

            val ctxCopied = stringResource(R.string.copied)
            when (state.screen) {
                AppScreen.CHAT -> ChatScreen(
                    state = state,
                    onSelectBuffer = vm::openBuffer,
                    onSend = vm::sendUserInput,
                    onSendReply = vm::sendComposerReply,
                    onSendReaction = { msgId, emoji, remove -> vm.sendReaction(msgId, emoji, remove) },
                    onDisconnect = vm::disconnectActive,
                    onReconnect = vm::reconnectActive,
                    onExit = onExit,
                    onEnterFloating = mainActivity?.let { act -> { act.toggleFloatingWindow() } },
                    onToggleBufferList = vm::toggleBufferList,
                    onToggleNickList = vm::toggleNickList,
                    onToggleChannelsOnly = vm::toggleChannelsOnly,
                    onWhois = vm::whois,
                    onIgnoreNick = vm::ignoreNick,
                    onSetDccAutoAccept = vm::setDccAutoAccept,
                    onUnignoreNick = vm::unignoreNick,
                    onIgnoreNotifications = vm::ignoreNotifications,
                    onUnignoreNotifications = vm::unignoreNotifications,
					onRefreshNicklist = vm::refreshNicklistForSelectedBuffer,
					onRefreshChannelModes = vm::refreshChannelModesForSelectedBuffer,
                    onDccSendFile = { nick -> vm.requestDccSendPick(nick) },
                    onDccChat = vm::startDccChat,
                    onOpenList = { vm.goTo(AppScreen.LIST) },
                    onOpenSettings = { vm.goTo(AppScreen.SETTINGS) },
                    onOpenScripts = { vm.goTo(AppScreen.SCRIPTS) },
                    scriptLaunchers = scriptLaunchers.map { it.label to it.command },
                    onRunLauncher = vm::runScriptLauncher,
                    onOpenNetworks = { vm.goTo(AppScreen.NETWORKS) },
                    onOpenTransfers = { vm.goTo(AppScreen.TRANSFERS) },
                    onSysInfo = { vm.sendInput("/sysinfo") },
                    onAbout = { vm.goTo(AppScreen.ABOUT) },
                    onUpdateSettings = vm::updateSettings,
                    onReorderNetworks = vm::reorderNetworks,
                    onToggleNetworkExpanded = vm::toggleNetworkExpanded,
                    onTypingChanged = vm::notifyTypingChanged,
                    onMarkRead = vm::markBufferRead,
                    onViewingLatest = vm::onViewingLatest,
                    onHighlightConsumed = vm::clearHighlightScroll,
                    onCloseFindOverlay = vm::closeFindOverlay,
                    onFindNavigate = vm::findNavigate,
                    onShareTextConsumed = vm::consumeShareText,
                    onCollapseAllNetworks = vm::collapseOrExpandAllNetworks,
                    onMarkAllBuffersRead = vm::markAllBuffersRead,
                    onSearchFromToolbar = vm::searchFromToolbar,
                    onLoadOlderHistory = vm::loadOlderHistory,
                    draftFor = vm::draftFor,
                    onDraftChanged = vm::saveDraft,
                    viewModel = vm,
                    tourActive = tourActive,
                    tourTarget = currentTourStep?.target,
                )

                AppScreen.NETWORKS -> NetworksScreen(
                    state = state,
					onBack = vm::backToChat,
                    onSelect = vm::setActiveNetwork,
                    onAdd = vm::startAddNetwork,
                    onEdit = vm::startEditNetwork,
                    onDelete = vm::deleteNetwork,
                    onSetAutoConnect = vm::setNetworkAutoConnect,
                    onSetShowInSidebar = vm::setNetworkShowInSidebar,
                    onConnect = { netId -> vm.connectNetwork(netId, openServerBuffer = true) },
                    onDisconnect = vm::disconnectNetwork,
                    onAllowPlaintextConnect = vm::allowPlaintextAndConnect,
                    onDismissPlaintextWarning = vm::dismissPlaintextWarning,
                    onRequestLocalNetworkPermission = { netId ->
                        localNetworkPermissionNetId = netId
                        requestLocalNetwork.launch("android.permission.ACCESS_LOCAL_NETWORK")
                    },
                    onDismissLocalNetworkWarning = vm::dismissLocalNetworkWarning,
                    onOpenSettings = { vm.goTo(AppScreen.SETTINGS) },
                    onReorder = vm::reorderNetworks,
                    onToggleFavourite = vm::toggleFavourite,
                    bouncerActions = bouncerActions,
                    onDismissBouncerCloneMessage = vm::clearBouncerCloneMessage,
                    tourActive = tourActive,
                    tourTarget = currentTourStep?.target,
                )

                AppScreen.NETWORK_EDIT -> NetworkEditScreen(
                    state = state,
                    onCancel = vm::cancelEditNetwork,
                    onSave = vm::saveEditingNetwork,
                    onTrustFirstCert = vm::trustFirstCertificate,
                    stsPolicyActive = state.editingNetwork?.host
                        ?.let { vm.hasActiveStsPolicy(it) } == true,
                    onClearStsPolicy = {
                        state.editingNetwork?.host?.let { vm.clearStsPolicy(it) }
                    },
                    onToggleOnePage = { vm.updateSettings { copy(settingsOnePage = !settingsOnePage) } },
                    onCertFingerprint = vm::networkCertFingerprint,
                    onAddCertToServices = vm::addCertToServices,
                    accountServiceFor = vm::accountService,
                    onSetAlwaysOn = vm::setAlwaysOn,
                    onSetUpZncPush = vm::setUpZncPush,
                    onShowZncPushCommands = vm::showZncPushCommands,
                    onZncPushTool = { id, tool ->
                        when (tool) {
                            "check" -> vm.checkZncPush(id)
                            "test" -> vm.testZncPush(id)
                            "off" -> vm.turnOffZncPush(id)
                        }
                    },
                    onPinSojuCert = vm::pinSojuClientCert,
                    onSojuCertCommand = vm::sojuClientCertCommand,
                )

                AppScreen.LIST -> ListScreen(
                    state = state,
                    onBack = vm::backToChat,
                    onRefresh = vm::requestList,
                    onFilterChange = vm::setListFilter,
                    onSortChange = vm::setListSort,
                    onJoin = vm::joinChannel,
                    onOpenSettings = { vm.goTo(AppScreen.SETTINGS) },
                )

                AppScreen.SETTINGS -> SettingsScreen(
                    state = state,
                    onBack = vm::backToChat,
                    onUpdate = vm::updateSettings,
                    onRunTour = {
	                        startTour(false)
                    },
                    onOpenNetworks = { vm.goTo(AppScreen.NETWORKS) },
                    onOpenIgnoreList = vm::openIgnoreList,
                    onOpenScripts = { vm.goTo(AppScreen.SCRIPTS) },
                    tourActive = tourActive,
                    tourTarget = currentTourStep?.target,
                    onExportBackup = { uri, passphrase -> vm.exportBackup(uri, passphrase) },
                    onMeasureLogs = vm::internalLogsSize,
                    onExportLogs = vm::exportInternalLogs,
                    onDeleteLogs = vm::deleteInternalLogs,
                    onSettingsRequestDone = vm::settingsRequestDone,
                    onMeasureHistory = vm::keptHistorySize,
                    onExportHistory = vm::exportKeptHistory,
                    onListClosed = vm::closedConversations,
                    onOpenClosed = vm::openClosedConversation,
                    onExportClosed = { uri, c -> vm.exportConversation(uri, c.netId, c.buffer) },
                    onDeleteClosed = { c, done -> vm.deleteClosedConversation(c, done) },
                    onDeleteHistory = vm::deleteKeptHistory,
                    onImportBackup = { uri -> vm.importBackup(uri) },
                    onRestoreBackup = { uri, passphrase, withoutPasswords -> vm.restoreBackup(uri, passphrase, withoutPasswords) },
                    onCancelRestore = vm::cancelRestore,
                    onClearBackupMessage = vm::clearBackupMessage,
                    onWebPushToggled = vm::applyWebPushSetting,
                    onSelectPushDistributor = vm::selectPushDistributor,
                    onPreviewSound = { vm.previewAppSound(it) },
                    onPreviewHaptic = { vm.previewAppHaptic(it) },
                    onPreviewHighlightVibration = { vm.previewHighlightVibration(it) },
                    sysinfoPreview = {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { vm.sysinfoPreview() }
                    },
                )

                AppScreen.SCRIPTS -> {
                    val scriptsState by vm.scriptsState.collectAsState()
                    val catalogue by vm.scriptCatalogue.collectAsState()
                    val scriptCtx = LocalContext.current
                    val importLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.OpenDocument()
                    ) { uri ->
                        if (uri != null) runCatching {
                            val nm = scriptCtx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                                val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                                if (i >= 0 && c.moveToFirst()) c.getString(i) else null
                            } ?: "imported.hex"
                            val src = scriptCtx.contentResolver.openInputStream(uri)
                                ?.bufferedReader()?.use { it.readText() }
                            if (src != null) vm.installScript(nm, src)
                        }
                    }
                    ScriptsScreen(
                        state = scriptsState,
                        onBack = vm::backToChat,
                        onToggle = { name, enabled -> vm.setScriptEnabled(name, enabled) },
                        onOption = { script, option, on -> vm.setScriptOption(script, option, on) },
                        onOptionValue = { script, option, value -> vm.setScriptOptionValue(script, option, value) },
                        onRemove = { name -> vm.removeScript(name) },
                        onReloadAll = { vm.reloadScripts() },
                        onImportFile = { importLauncher.launchPicker(scriptCtx, arrayOf("*/*")) },
                        onPaste = { name, source -> vm.installScript(name, source) },
                        onRead = { name -> vm.readScript(name) },
                        catalogue = catalogue,
                        onBrowse = { vm.loadScriptCatalogue() },
                        onInstallFromCatalogue = { vm.installCatalogueScript(it) },
                        onUpdateAllFromCatalogue = { vm.updateCatalogueScripts(it) },
                        onInstallLink = { vm.installScriptFromLink(it) },
                        onAddRepo = { vm.addScriptRepo(it) },
                        onRemoveRepo = { vm.removeScriptRepo(it) },
                    )
                }

                AppScreen.TRANSFERS -> TransfersScreen(
                    state = state,
                    onBack = vm::backToChat,
                    onOpenTrusted = { vm.goTo(AppScreen.DCC_TRUSTED) },
                    onAccept = vm::acceptDcc,
                    onReject = vm::rejectDcc,
                    onAcceptChat = vm::acceptDccChat,
                    onRejectChat = vm::rejectDccChat,
                    onSendFile = { nick -> vm.requestDccSendPick(nick) },
                    onStartChat = vm::startDccChat,
                    onShareFile = vm::shareFile,
                    onSetDccEnabled = vm::setDccEnabled,
                    onSetDccSendMode = vm::setDccSendMode,
                    onCancelOutgoing = vm::cancelOutgoingDcc,
                    onCancelIncoming = vm::cancelIncomingDcc,
                    onClearTransfer = vm::clearDccTransfer,
                    onAcceptResume = vm::acceptDccResume,
                    partialFor = vm::getPartialFor,
                    tourActive = tourActive,
                    tourTarget = currentTourStep?.target
                )

                AppScreen.ABOUT -> AboutScreen(
                    onBack = vm::backToChat,
                    onBuildDebugInfo = vm::buildDebugInfo,
                    onShowTerms = { vm.showTerms() },
                )

                AppScreen.DCC_TRUSTED -> DccTrustedScreen(
                    state = state,
                    onBack = { vm.goTo(AppScreen.TRANSFERS) },
                    onSetDccAutoAccept = vm::setDccAutoAccept,
                )
            
                AppScreen.IGNORE -> IgnoreListScreen(
                    state = state,
                    onBack = { vm.goTo(AppScreen.SETTINGS) },
                    onIgnoreNick = vm::ignoreNick,
                    onUnignoreNick = vm::unignoreNick,
                    onSetIgnoreTypes = vm::setIgnoreTypes,
                )

                AppScreen.MENTIONS -> MentionsScreen(
                    state = state,
                    onBack = vm::backToChat,
                    onOpen = { entry -> vm.openMention(entry) },
                    onDismiss = { entry -> vm.dismissMention(entry) },
                    onClearAll = { vm.clearMentions() },
                )

                AppScreen.LINKS -> LinksScreen(
                    state = state,
                    onBack = vm::backToChat,
                    onFilter = { vm.setLinksFilter(it) },
                    onOpenLink = { vm.openUrl(it.url) },
                    onCopy = { vm.copyUrl(it.url); vm.speakNow(ctxCopied) },
                    onGoToMessage = { vm.openLinkSource(it) },
                    onDismiss = { vm.dismissLink(it) },
                    onClearAll = { vm.clearLinks() },
                )
}
            }
            } // end screen content


    val step = currentTourStep
    if (tourActive && step != null) {
        IntroTourOverlay(
            step = step,
            stepIndex = tourStepIndex,
            stepCount = tourSteps.size,
            registry = tourRegistry,
            onBack = if (tourStepIndex > 0) ({ tourStepIndex -= 1 }) else null,
            onNext = {
                val next = tourStepIndex + 1
                if (next >= tourSteps.size) {
	                    finishTour()
	                } else {
	                    tourStepIndex = next
	                }
            },
            onSkip = {
	                finishTour()
            },
            onSkipStep = advanceTour,
            onAction = { actionId ->
                when (actionId) {
                    IntroTourActionId.ADD_SUPPORT_NETWORK -> vm.addSupportNetwork()
                }
            },
        )
    }

    // A script asked for a file. The picker only opens once the user agrees here, so a script
    // cannot put a file chooser on screen by itself, and declining answers the script with
    // nothing rather than leaving it waiting.
    scriptFilePick?.let { pick ->
        ConfirmDialog(
            title = stringResource(R.string.script_pick_file_title),
            body = if (pick.buffer.isNullOrBlank()) {
                stringResource(R.string.script_pick_file_body)
            } else {
                stringResource(R.string.script_pick_file_body_in, pick.buffer)
            },
            confirmLabel = stringResource(R.string.script_pick_file_choose),
            onConfirm = {
                try {
                    scriptFilePicker.launch(arrayOf(pick.mimeFilter))
                } catch (_: android.content.ActivityNotFoundException) {
                    vm.scriptFilePickResult(null)
                }
            },
            onDismiss = { vm.scriptFilePickResult(null) },
            destructive = false,
        )
    }

    // A DCC send waiting for its file. From the nick menu the picker opens straight away; from
    // /dcc send a prompt names the recipient first.
    dccSendPick?.takeIf { !it.launched }?.let { pick ->
        if (pick.confirm) {
            ConfirmDialog(
                title = stringResource(R.string.dcc_send_pick_title, pick.nick),
                body = stringResource(R.string.dcc_send_pick_body, pick.nick, pick.networkName),
                confirmLabel = stringResource(R.string.script_pick_file_choose),
                onConfirm = { launchDccSendPicker(pick) },
                onDismiss = { vm.dccSendPickResult(null) },
                destructive = false,
            )
        } else {
            LaunchedEffect(pick.id) { launchDccSendPicker(pick) }
        }
    }

    mountedScriptView?.let { mv ->
        ScriptViewHost(
            view = mv,
            onAction = vm::scriptViewAction,
            onClose = vm::closeScriptView,
            onScreenChanged = vm::scriptScreenChanged,
        )
    }

    // Text held by the paste guard until the user chooses how to send it.
    state.pasteGuard?.let { req ->
        PasteGuardDialog(req = req, onChoice = { choice -> vm.resolvePasteGuard(choice) })
    }

    // A ZNC module Heydrun would load: nothing is loaded on the server without the user's say.
    state.zncLoadPrompts.firstOrNull()?.let { p ->
        var dontAsk by remember(p) { mutableStateOf(false) }
        KitDialog(
            title = stringResource(if (p.module == "push") R.string.znc_load_push_title else R.string.znc_load_cp_title),
            onDismiss = { vm.answerZncLoad(p.id, false, false) },
            dismissLabel = stringResource(R.string.znc_load_cancel),
            confirm = DialogAction(stringResource(R.string.znc_load_confirm)) { vm.answerZncLoad(p.id, true, dontAsk) },
        ) {
            Text(stringResource(when {
                p.module != "push" -> R.string.znc_load_cp_body
                p.forAccount -> R.string.znc_load_push_user_body
                else -> R.string.znc_load_push_body
            }))
            // What else happens once it's loaded, so agreeing covers it.
            if (p.module == "push" && p.forAccount) Text(stringResource(R.string.znc_load_push_user_copies))
            CheckRow(stringResource(R.string.znc_load_dont_ask), dontAsk, { dontAsk = it })
        }
    }

    // An invite, with Ask to join on: Join, or Ignore, which only closes it; and, if ticked, the
    // inviter's further invites are ignored, which the ignore list can undo.
    state.invitePrompts.firstOrNull()?.let { p ->
        val netName = state.networks.firstOrNull { it.id == p.netId }?.name?.takeIf { it.isNotBlank() } ?: p.netId
        var ignoreMore by remember(p) { mutableStateOf(false) }
        KitDialog(
            title = stringResource(R.string.invite_prompt_title, p.channel),
            onDismiss = { vm.answerInvite(false, ignoreMore) },
            confirm = DialogAction(stringResource(R.string.list_join_button), onClick = { vm.answerInvite(true, ignoreMore) }),
            dismissLabel = stringResource(R.string.invite_ignore),
        ) {
            Text(stringResource(R.string.invite_prompt_body, p.from, p.channel, netName))
            CheckRow(stringResource(R.string.invite_ignore_more, p.from), ignoreMore, { ignoreMore = it })
        }
    }

    // The terms of use, before anything typed is sent, or to read from About; and a report.
    state.termsPrompt?.let { TermsDialog(it, state.settings.termsAccepted) { agreed -> vm.answerTerms(agreed) } }
    state.reportTarget?.let { t ->
        val net = state.networks.firstOrNull { it.id == t.netId }
        ReportDialog(
            target = t,
            netName = net?.name?.takeIf { it.isNotBlank() } ?: t.netId,
            alreadyIgnored = net?.ignoredNicks.orEmpty().any { it.equals(t.nick, ignoreCase = true) },
            toOps = vm.canReportToOps(t),
            reportText = { why -> vm.reportText(t, why) },
            onSendToOps = { why -> vm.sendReportToOps(t, why) },
            onIgnore = { vm.ignoreNick(t.netId, t.nick) },
            onClose = { vm.closeReport() },
        )
    }

    // NickServ asking you to identify, on a network with no login set: the password, sent only
    // once you choose Identify, and kept for next time if ticked.
    state.identifyPrompts.firstOrNull()?.let { p ->
        val netName = state.networks.firstOrNull { it.id == p.netId }?.name?.takeIf { it.isNotBlank() } ?: p.netId
        var password by remember(p) { mutableStateOf("") }
        var save by remember(p) { mutableStateOf(false) }
        val passLabel = stringResource(R.string.network_sasl_password_label)
        KitDialog(
            title = stringResource(R.string.identify_prompt_title),
            onDismiss = { vm.answerIdentify(null, false) },
            dismissLabel = stringResource(R.string.identify_prompt_not_now),
            confirm = DialogAction(
                stringResource(R.string.identify_prompt_identify),
                blockedBy = if (password.isEmpty()) stringResource(R.string.kit_needed, passLabel) else null,
            ) { vm.answerIdentify(password, save) },
        ) {
            Text(stringResource(R.string.identify_prompt_body, p.nick, netName))
            KitField(
                value = password,
                onValueChange = { password = it },
                label = passLabel,
                kind = FieldKind.PASSWORD,
                required = true,
            )
            CheckRow(stringResource(R.string.identify_prompt_save), save, { save = it })
        }
    }

    // An IRC link from elsewhere, for a saved network: joins or connects only once agreed.
    state.ircLinkPrompt?.let { prompt ->
        ConfirmDialog(
            title = stringResource(R.string.irc_link_title),
            body = prompt,
            confirmLabel = stringResource(R.string.irc_link_open),
            onConfirm = { vm.answerIrcLink(true) },
            onDismiss = { vm.answerIrcLink(false) },
            destructive = false,
        )
    }

    // Files shared to a conversation shortcut: uploaded only once agreed.
    state.pendingShareConfirm?.let { (target, share) ->
        // "#channel on Network", so it's plain where the files will go.
        val netName = state.networks.firstOrNull { it.id == splitBufferKey(target).first }?.name ?: splitBufferKey(target).first
        val where = target.substringAfter("::") + " (" + netName + ")"
        ConfirmDialog(
            title = pluralStringResource(R.plurals.share_confirm_title, share.uris.size, share.uris.size, where),
            body = stringResource(R.string.share_confirm_text),
            confirmLabel = stringResource(R.string.share_confirm_upload),
            onConfirm = { vm.confirmShare() },
            onDismiss = { vm.cancelShare() },
            destructive = false,
        )
    }

    // Something shared from another app without a conversation picked yet.
    state.pendingShare?.let { share ->
        ShareTargetDialog(
            state = state,
            share = share,
            onPick = { key -> vm.deliverShare(key, share) },
            onDismiss = { vm.cancelShare() },
        )
    }
}

        } // end else (welcome completed)
        // Captions for sounds, over everything, at the top.
        if (state.settings.soundCaptions) {
            SoundCaptions(vm.soundCaption, Modifier.align(Alignment.TopCenter))
        }
        } // end Box (TV safe-area inset)
        }
        }
    }
    }
}
