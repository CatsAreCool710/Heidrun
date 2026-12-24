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

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.app.ActivityOptionsCompat
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A log folder chosen in Settings is passed on, the same one again too, so it's tried again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogFolderPickTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val tree = "content://test/tree/logs"

    // The folder picker: it answers with the folder there is already.
    private val owner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(Uri.parse(tree)))
            }
        }
    }

    @Test
    fun choosingTheSameFolderAgainIsPassedOn() {
        val chosen = mutableListOf<String>()
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                SettingsScreen(
                    state = UiState().let { it.copy(settings = it.settings.copy(loggingEnabled = true, logFolderUri = tree), logFolderUnreadable = true,
                        settingsRequest = SettingsRequest(SettingsCategory.LOGGING.name)) },
                    onBack = {},
                    onUpdate = {},
                    onOpenNetworks = {},
                    onOpenIgnoreList = {},
                    onSettingsRequestDone = {},
                    onLogFolderChosen = { chosen += it },
                )
            }
        }
        rule.waitForIdle()
        val choose = hasText(rule.activity.getString(R.string.setting_choose_folder)) and hasClickAction()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(choose)
        rule.onNode(choose).performClick()
        rule.waitForIdle()
        assertEquals(listOf(tree), chosen)
    }
}
