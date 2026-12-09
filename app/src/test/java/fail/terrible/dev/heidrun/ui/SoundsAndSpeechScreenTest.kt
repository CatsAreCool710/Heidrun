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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SetupStep
import fail.terrible.dev.heidrun.SoundSet
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.soundSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Sounds and speech setup step, and Choose again in Settings, In-app sounds. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoundsAndSpeechScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int) = ctx.getString(id)

    @Test
    fun choosingASetTurnsOnItsSoundsAndOffersVibration() {
        var settings by mutableStateOf(UiSettings())
        var done = false
        rule.setContent { SoundsAndSpeechScreen(settings, { settings = settings.it() }, { done = true }) }
        val vibrate = str(R.string.firstrun_vibrate)
        rule.onAllNodes(hasRowWords(vibrate)).assertCountEquals(0)
        rule.onRow(str(R.string.sound_set_essentials)).performScrollTo().performClick()
        assertTrue(settings.appSoundsEnabled)
        assertEquals(SoundSet.ESSENTIALS, settings.soundSet())
        rule.onRow(vibrate).performScrollTo().performClick()
        assertTrue(settings.appHapticsEnabled)
        assertEquals(settings.appSoundsOff, settings.appHapticsOff)
        rule.onNodeWithText(str(R.string.welcome_continue)).performClick()
        assertTrue(done)
    }

    @Test
    fun vibrationWithNoSoundsCanStillBeTurnedOff() {
        // As someone who chose vibration alone in Settings finds it on Choose again.
        var settings by mutableStateOf(UiSettings(appSoundsEnabled = false, appHapticsEnabled = true))
        rule.setContent { SoundsAndSpeechScreen(settings, { settings = settings.it() }, {}) }
        rule.onRow(str(R.string.firstrun_vibrate)).performScrollTo().performClick()
        assertFalse(settings.appHapticsEnabled)
    }

    @Test
    fun chooseAgainInInAppSoundsOpensTheStepAgain() {
        var settings by mutableStateOf(UiSettings(setupStepsDone = setOf(SetupStep.SOUNDS)))
        rule.setContent {
            LazyColumn { soundSettings(settings, { settings = settings.it() }, onePage = false, onPreviewSound = {}, onPreviewHaptic = {}) }
        }
        rule.onRow(str(R.string.firstrun_choose_again)).performClick()
        assertFalse(SetupStep.SOUNDS in settings.setupStepsDone)
    }
}
