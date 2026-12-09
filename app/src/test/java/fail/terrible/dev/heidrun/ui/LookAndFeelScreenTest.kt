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
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SetupStep
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Look and feel setup step, and Choose again in Settings, Appearance. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LookAndFeelScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int) = ctx.getString(id)

    /** Appearance's font file pickers, which these tests don't open. */
    private val noPicker = object : ActivityResultLauncher<Array<String>>() {
        override fun launch(input: Array<String>, options: ActivityOptionsCompat?) {}
        override fun unregister() {}
        override val contract: ActivityResultContract<Array<String>, *> = ActivityResultContracts.OpenDocument()
    }

    @Test
    fun hidingJoinsPartsAndQuitsSetsAllThreeAndContinueEndsTheStep() {
        var settings by mutableStateOf(UiSettings())
        var done = false
        rule.setContent { LookAndFeelScreen(settings, { settings = settings.it() }, { done = true }) }
        rule.onRow(str(R.string.firstrun_presence_hide)).performScrollTo().performClick()
        assertTrue(settings.hideJoins && settings.hideParts && settings.hideQuits)
        assertFalse(done)
        rule.onNodeWithText(str(R.string.welcome_continue)).performClick()
        assertTrue(done)
    }

    @Test
    fun chooseAgainInAppearanceOpensTheStepAgain() {
        var settings by mutableStateOf(UiSettings(setupStepsDone = setOf(SetupStep.LOOK)))
        rule.setContent {
            LazyColumn { appearanceSettings(UiState(), settings, ctx, { settings = settings.it() }, onePage = false, noPicker, noPicker) }
        }
        rule.onRow(str(R.string.firstrun_choose_again)).performClick()
        assertFalse(SetupStep.LOOK in settings.setupStepsDone)
    }
}
