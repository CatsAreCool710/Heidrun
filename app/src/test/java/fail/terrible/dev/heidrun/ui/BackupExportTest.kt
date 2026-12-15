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
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SettingsRequest
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings, Backup: saving a backup with its passwords. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupExportTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private var state by mutableStateOf(UiState(settingsRequest = SettingsRequest(SettingsCategory.BACKUP.name)))
    private val exported = mutableListOf<Pair<Uri, String?>>()

    // The file picker: what's asked of it is noted, and the test gives its answer.
    private val launched = mutableListOf<Int>()
    private val registry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            launched += requestCode
        }
    }
    private val owner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry get() = registry
    }

    private fun inDialog(text: String) = rule.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    private fun typePassphrase(pass: String) {
        val fields = rule.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog()))
        fields[0].performTextInput(pass)
        fields[1].performTextInput(pass)
        inDialog(ctx.getString(R.string.backup_export_action)).performClick()
        rule.waitForIdle()
    }

    @Test
    fun thePassphraseIsAskedAgainWhenHeidrunWasClosedWhileTheFileWasChosen() {
        val tester = StateRestorationTester(rule)
        tester.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                SettingsScreen(
                    state = state,
                    onBack = {},
                    onUpdate = {},
                    onOpenNetworks = {},
                    onOpenIgnoreList = {},
                    onExportBackup = { uri, pass -> exported += uri to pass },
                    onSettingsRequestDone = { state = state.copy(settingsRequest = null) },
                )
            }
        }
        rule.onNode(hasText(ctx.getString(R.string.settings_export_backup))).performClick()
        rule.onNode(hasContentDescription(ctx.getString(R.string.backup_include_passwords), substring = true) and isToggleable())
            .performClick()
        typePassphrase("correct horse")
        assertEquals(1, launched.size)

        // Heidrun is closed while the picker is open, and opened again to take its answer.
        tester.emulateSavedInstanceStateRestore()
        val file = Uri.parse("content://test/backup.json")
        rule.runOnIdle { registry.dispatchResult(launched.last(), Activity.RESULT_OK, Intent().setData(file)) }
        rule.waitForIdle()

        // Not saved without the passwords asked for: the passphrase is asked for again.
        assertEquals(emptyList<Pair<Uri, String?>>(), exported)
        typePassphrase("correct horse")
        assertEquals(listOf<Pair<Uri, String?>>(file to "correct horse"), exported)
    }

    @Test
    fun withoutPasswordsTheFileIsWrittenAtOnce() {
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                SettingsScreen(
                    state = state,
                    onBack = {},
                    onUpdate = {},
                    onOpenNetworks = {},
                    onOpenIgnoreList = {},
                    onExportBackup = { uri, pass -> exported += uri to pass },
                    onSettingsRequestDone = { state = state.copy(settingsRequest = null) },
                )
            }
        }
        rule.onNode(hasText(ctx.getString(R.string.settings_export_backup))).performClick()
        inDialog(ctx.getString(R.string.backup_export_action)).performClick()
        rule.waitForIdle()
        val file = Uri.parse("content://test/backup.json")
        rule.runOnIdle { registry.dispatchResult(launched.last(), Activity.RESULT_OK, Intent().setData(file)) }
        rule.waitForIdle()
        assertEquals(listOf<Pair<Uri, String?>>(file to null), exported)
    }
}
