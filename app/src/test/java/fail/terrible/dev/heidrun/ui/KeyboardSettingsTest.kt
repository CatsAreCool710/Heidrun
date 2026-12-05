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
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings, Keyboard: the two Enter switches, and finding them by search. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeyboardSettingsTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int) = ctx.getString(id)

    @Test
    fun onScreenEnterSendsIsOffAndTurnsOn() {
        var settings by mutableStateOf(UiSettings())
        rule.setContent {
            LazyColumn { keyboardSettings(UiState(), settings, ctx, { settings = settings.it() }, onePage = false) }
        }
        val row = str(R.string.setting_onscreen_enter_sends)
        rule.onRow(row).assertIsOff().performClick()
        rule.onRow(row).assertIsOn()
        assertTrue(settings.onScreenEnterSends)
        // The physical keyboard's switch is its own.
        assertTrue(settings.sendOnEnter)
    }

    private fun search(query: String): List<SettingsSearchEntry> {
        var found = emptyList<SettingsSearchEntry>()
        rule.setContent { found = rememberSettingsSearchResults(query) }
        // The other languages load on a background thread the rule doesn't wait for; one still
        // loading when the test ends runs into the next test's setup.
        rule.waitUntil(10_000) { allLanguagesHaystack != null }
        rule.waitForIdle()
        return found
    }

    @Test
    fun searchingForTheOnScreenKeyboardFindsItsSwitch() {
        val titles = search("gboard enter").map { it.titleRes }
        assertTrue(R.string.setting_onscreen_enter_sends in titles)
        assertFalse(R.string.setting_send_on_enter in titles)
    }

    @Test
    fun searchingForAPhysicalKeyboardFindsItsSwitch() {
        val titles = search("physical enter").map { it.titleRes }
        assertTrue(R.string.setting_send_on_enter in titles)
        assertFalse(R.string.setting_onscreen_enter_sends in titles)
    }
}
