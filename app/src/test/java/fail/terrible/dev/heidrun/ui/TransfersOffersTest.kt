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
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.DccChatOffer
import fail.terrible.dev.heidrun.DccOffer
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Transfers screen's Offers page: what each offer is, in the app's language. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TransfersOffersTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun turboAndEncryptedOffersSaySoInTheAppsLanguage() {
        val base = UiState()
        val state = base.copy(
            settings = base.settings.copy(dccEnabled = true),
            dccOffers = listOf(DccOffer(netId = "a", from = "bob", filename = "song.ogg", ip = "192.0.2.1", port = 5000, size = 1000, turbo = true, secure = true)),
            dccChatOffers = listOf(DccChatOffer(netId = "a", from = "carol", ip = "192.0.2.2", port = 5001, secure = true)),
        )
        rule.setContent {
            MaterialTheme {
                TransfersScreen(
                    state = state, onBack = {}, onAccept = {}, onReject = {}, onAcceptChat = {}, onRejectChat = {},
                    onStartChat = { _, _ -> }, onSendFile = { _, _ -> },
                    onShareFile = {}, onSetDccEnabled = {}, onSetDccSendMode = {},
                )
            }
        }
        rule.onNodeWithText(ctx.getString(R.string.transfers_tab_offers), substring = true).performClick()
        rule.waitForIdle()
        val turbo = ctx.getString(R.string.transfers_turbo)
        val encrypted = ctx.getString(R.string.transfers_encrypted)
        // Shown on each offer, and read with it.
        assertTrue(rule.onAllNodesWithText(turbo, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodesWithText(encrypted, substring = true, useUnmergedTree = true).fetchSemanticsNodes().size >= 2)
        assertTrue(rule.onAllNodesWithText("tls", substring = false, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }
}
