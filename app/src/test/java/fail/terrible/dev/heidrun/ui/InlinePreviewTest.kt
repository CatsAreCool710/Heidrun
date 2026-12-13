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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A preview loads nothing until asked: fetching it tells the site your IP address. Wi-Fi only is
 * on and the test has no Wi-Fi, so a load that starts says so, without reaching the network.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InlinePreviewTest {
    @get:Rule
    val rule = createComposeRule()

    private fun s(id: Int) = ApplicationProvider.getApplicationContext<android.content.Context>().getString(id)

    private fun nothingLoadsUntilAsked(url: String) {
        rule.setContent { InlinePreview(url = url, previewsEnabled = true, wifiOnly = true) }
        rule.waitForIdle()
        // Named with its link, so two previews in a row don't read the same.
        rule.onNodeWithContentDescription(s(R.string.img_load_preview) + ", " + url.substringAfter("://")).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(s(R.string.img_wifi_only)).assertExists()
    }

    @Test
    fun aYouTubeThumbnailWaitsForATap() = nothingLoadsUntilAsked("https://www.youtube.com/watch?v=dQw4w9WgXcQ")

    @Test
    fun anImageWaitsForATap() = nothingLoadsUntilAsked("https://example.org/cat.png")
}
