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
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

/** A preview that failed loads again when its button is pressed again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InlinePreviewRetryTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    private fun onTransport(transport: Int) {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addTransportType(transport)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
    }

    @Test
    fun pressingAFailedPreviewTriesAgain() {
        onTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        rule.setContent { InlinePreview("https://example.invalid/a.png", previewsEnabled = true, wifiOnly = true) }
        rule.onNodeWithContentDescription(ctx.getString(R.string.img_load_preview), substring = true).performClick()
        val wifiOnly = ctx.getString(R.string.img_wifi_only)
        rule.onNodeWithContentDescription(wifiOnly, substring = true).assertExists()
        // On Wi-Fi now, so another try gets past that.
        onTransport(NetworkCapabilities.TRANSPORT_WIFI)
        rule.onNodeWithContentDescription(wifiOnly, substring = true).performClick()
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription(wifiOnly, substring = true).assertCountEquals(0)
    }

    /**
     * A preview that failed, scrolled away and back, doesn't load again by itself: only a press
     * does. Its saved state comes back as before it was pressed.
     */
    @Test
    fun aFailedPreviewDoesntLoadAgainByItselfWhenItComesBack() {
        onTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val again = androidx.compose.ui.test.junit4.StateRestorationTester(rule)
        again.setContent { InlinePreview("https://example.invalid/a.png", previewsEnabled = true, wifiOnly = true) }
        val load = ctx.getString(R.string.img_load_preview) + ", example.invalid/a.png"
        rule.onNodeWithContentDescription(load).performClick()
        rule.onNodeWithContentDescription(ctx.getString(R.string.img_wifi_only), substring = true).assertExists()
        again.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        rule.onNodeWithContentDescription(load).assertExists()
    }

    /** Pictures Android can't decode aren't offered: AVIF only from Android 12. */
    @Test
    @Config(sdk = [30])
    fun anAvifLinkIsntOfferedBeforeAndroid12() {
        assertFalse(isPreviewableImageUrl("https://example.org/cat.avif"))
        assertFalse(isPreviewableImageType("image/avif"))
    }

    @Test
    fun anAvifLinkIsOfferedAndLoadedFromAndroid12() {
        assertTrue(isPreviewableImageUrl("https://example.org/cat.avif"))
        assertTrue(isPreviewableImageType("image/avif"))
        assertTrue(isPreviewableImageType("image/png"))
        assertFalse(isPreviewableImageType("image/svg+xml"))
    }

    /** After a failure the button says why, which link, and that pressing it tries again. */
    @Test
    fun aFailedPreviewsButtonSaysItTriesTheLinkAgain() {
        onTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        rule.setContent { InlinePreview("https://example.invalid/a.png", previewsEnabled = true, wifiOnly = true) }
        rule.onNodeWithContentDescription(ctx.getString(R.string.img_load_preview), substring = true).performClick()
        rule.onNodeWithContentDescription(
            ctx.getString(R.string.img_wifi_only) + ". " + ctx.getString(R.string.img_try_again_link, "example.invalid/a.png")
        ).assertExists()
    }
}
