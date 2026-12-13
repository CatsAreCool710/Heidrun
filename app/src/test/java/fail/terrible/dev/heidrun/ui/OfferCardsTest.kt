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

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import fail.terrible.dev.heidrun.DccChatOffer
import fail.terrible.dev.heidrun.DccOffer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** File and chat offers as a screen reader meets them: each button says whose offer it's for. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OfferCardsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aFileOffersButtonsNameTheFileAndWhoItsFrom() {
        rule.setContent {
            MaterialTheme {
                FileOfferCard(
                    offer = DccOffer(from = "alice", filename = "report.pdf", ip = "10.0.0.1", port = 5000, size = 10),
                    dccEnabled = true, partialBytes = 4, onAccept = {}, onAcceptResume = {}, onReject = {}, unitsInFull = false,
                )
            }
        }
        // With two offers waiting, plain "Accept" and "Reject" would read the same for both.
        rule.onNodeWithContentDescription("Accept, report.pdf, alice").assertExists()
        rule.onNodeWithContentDescription("Resume, report.pdf, alice").assertExists()
        rule.onNodeWithContentDescription("Reject, report.pdf, alice").assertExists()
    }

    @Test
    fun aChatOffersButtonsNameWhoItsFrom() {
        rule.setContent {
            MaterialTheme {
                ChatOfferCard(offer = DccChatOffer(from = "bob", ip = "10.0.0.1", port = 5000), dccEnabled = true, onAccept = {}, onReject = {})
            }
        }
        rule.onNodeWithContentDescription("Accept, bob").assertExists()
        rule.onNodeWithContentDescription("Reject, bob").assertExists()
    }
}
