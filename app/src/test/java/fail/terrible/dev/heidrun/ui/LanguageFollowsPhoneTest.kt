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

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Heidrun follows the phone's language unless one apart from the phone's is chosen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LanguageFollowsPhoneTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun thePhonesOwnLanguageIsTheOneItShowsAnyway() {
        assertTrue(isPhoneLanguage("en", Locale.US))
        assertTrue(isPhoneLanguage("en", Locale.UK))
        assertTrue(isPhoneLanguage("en-US", Locale.US))
        assertTrue(isPhoneLanguage("zh", Locale.SIMPLIFIED_CHINESE))
        assertTrue(isPhoneLanguage("pt", Locale.forLanguageTag("pt-BR")))
    }

    @Test
    fun anotherLanguageRegionOrScriptIsChosenApart() {
        assertFalse(isPhoneLanguage("de", Locale.US))
        assertFalse(isPhoneLanguage("en-GB", Locale.US))
        // Heidrun's Chinese is simplified, so it isn't a phone set to traditional.
        assertFalse(isPhoneLanguage("zh", Locale.TRADITIONAL_CHINESE))
        assertFalse(isPhoneLanguage("", Locale.US))
    }

    @Test
    fun settingsOffersSystemToFollowThePhone() {
        var picked: String? = "de"
        rule.setContent { LanguagePicker(currentCode = "de") { picked = it } }
        rule.onNodeWithText("Deutsch", useUnmergedTree = true).performClick()
        rule.onNodeWithText("System").performClick()
        assertEquals(null, picked)
    }
}
