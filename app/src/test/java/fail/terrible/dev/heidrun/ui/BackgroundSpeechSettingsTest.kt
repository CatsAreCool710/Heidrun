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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings, Accessibility, Voice: Read aloud when Heidrun isn't open, and what it needs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackgroundSpeechSettingsTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    /** The switch on with Keep the connection alive off: said in the switch's own item. */
    @Test
    fun withKeepTheConnectionAliveOffTheSwitchSaysItNeedsIt() {
        var settings by mutableStateOf(UiSettings(keepAliveInBackground = false))
        rule.setContent {
            LazyColumn { accessibilitySettings(UiState(), settings, ctx, { settings = settings.it() }, onePage = false) }
        }
        val label = ctx.getString(R.string.setting_tts_background)
        val needs = ctx.getString(R.string.setting_tts_background_needs_keep_alive)
        val goTo = ctx.getString(R.string.settings_go_to, ctx.getString(R.string.setting_keep_alive))
        // Off, it isn't said, whatever Keep the connection alive is.
        rule.onNode(hasRowWords(label)).assertExists()
        rule.onNode(hasWords(needs)).assertDoesNotExist()
        settings = settings.copy(speech = settings.speech.copy(inBackground = true))
        rule.waitForIdle()
        // Read with the switch, as part of its description, and a way to go and turn it on.
        rule.onNode(hasRowWords(label) and hasWords(needs)).assertExists()
        rule.onNode(hasWords(goTo)).assertExists()
        // With Keep the connection alive on, neither.
        settings = settings.copy(keepAliveInBackground = true)
        rule.waitForIdle()
        rule.onNode(hasWords(needs)).assertDoesNotExist()
        rule.onNode(hasWords(goTo)).assertDoesNotExist()
    }
}
