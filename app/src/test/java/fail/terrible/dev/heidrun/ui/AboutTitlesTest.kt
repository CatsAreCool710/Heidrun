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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** About's card titles are in capitals as the language they're in writes them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "tr")
class AboutTitlesTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun turkishIIsADottedCapital() {
        rule.setContent { AboutScreen(onBack = {}) }
        val title = ctx.getString(R.string.about_dev_title).uppercase(java.util.Locale.forLanguageTag("tr"))
        // Turkish's i in capitals is İ, with its dot; I is the capital of ı.
        assertTrue(title, 'İ' in title)
        rule.onNodeWithText(title).assertExists()
    }

    @Test
    fun theCreditsAreInTheAppsLanguage() {
        rule.setContent { AboutScreen(onBack = {}) }
        rule.onNodeWithText(ctx.getString(R.string.about_credit_sounds), substring = true).assertExists()
    }
}
