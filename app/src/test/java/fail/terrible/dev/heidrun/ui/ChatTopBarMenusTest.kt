/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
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

import android.content.Context
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The chat's own menus, More actions and the script launchers, say they're menus. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChatTopBarMenusTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    private var overflow by mutableStateOf(false)
    private var launchers by mutableStateOf(false)

    private fun show() {
        rule.setContent {
            MaterialTheme {
                ChatTopBar(
                    boldActive = false, cfg = LocalConfiguration.current, density = LocalDensity.current,
                    drawerState = rememberDrawerState(DrawerValue.Closed), focusManager = LocalFocusManager.current,
                    isChannel = true, isIrcOper = false, isWide = false, italicActive = false, keyboardController = null,
                    launcherExpanded = launchers, onLauncherExpandedChange = { launchers = it },
                    onAbout = {}, onDisconnect = {}, onEnterFloating = null, onExit = {}, onOpenList = {},
                    onOpenNetworks = {}, onOpenScripts = {}, onOpenSettings = {}, onOpenTransfers = {},
                    onReconnect = {}, onRefreshNicklist = {}, onRunLauncher = {}, onToggleBufferList = {},
                    onToggleNickList = {}, overflowExpanded = overflow, onOverflowExpandedChange = { overflow = it },
                    reverseActive = false, scope = rememberCoroutineScope(), scriptLaunchers = listOf("Hello" to "/say hello"),
                    selBufName = "#c", selNetId = "n", selectedBgColor = null, selectedFgColor = null,
                    onShowChannelSettingsChange = {}, onShowColorPickerChange = {}, onShowEncryptionDialogChange = {},
                    onShowIrcOpToolsChange = {}, onShowLogSearchChange = {}, onShowMetadataEditorChange = {},
                    showNickSheet = false, onShowNickSheetChange = {}, onShowNotifyListChange = {},
                    onShowRegistrationChange = {}, state = UiState(), topBarSubtitle = null, topBarTitle = "#c",
                    underlineActive = false, viewModel = null,
                )
            }
        }
    }

    private fun assertAMenu(name: String) {
        rule.onNodeWithContentDescription(name)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .performClick()
        rule.onNodeWithContentDescription(name).assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
    }

    @Test
    fun moreActionsSaysItsAMenu() {
        show()
        assertAMenu(ctx.getString(R.string.more_actions_button))
    }

    @Test
    fun theScriptLaunchersSayTheyreAMenu() {
        show()
        assertAMenu(ctx.getString(R.string.chat_cd_launch_scripts))
    }
}
