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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.CapPrefs
import fail.terrible.dev.heidrun.NetConnState
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SaslMechanism
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.data.NetworkProfile
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Transfers screen's Send page: it says which network a file or chat goes on, and lets you pick it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TransfersSendTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)

    private fun net(id: String, name: String) = NetworkProfile(id = id, name = name, host = "irc.example.org", port = 6697, useTls = true,
        allowInvalidCerts = false, nick = "me", altNick = null, username = "me", realname = "me",
        saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList())

    private val sent = mutableListOf<Pair<String, String>>()
    private val chats = mutableListOf<Pair<String, String>>()

    private fun show() {
        val base = UiState()
        val state = base.copy(
            networks = listOf(net("a", "Alpha"), net("b", "Beta"), net("c", "Gamma")),
            // Gamma isn't connected, so nothing can go on it.
            connections = mapOf("a" to NetConnState(connected = true), "b" to NetConnState(connected = true)),
            activeNetworkId = "a",
            settings = base.settings.copy(dccEnabled = true),
        )
        rule.setContent {
            MaterialTheme {
                TransfersScreen(
                    state = state, onBack = {}, onAccept = {}, onReject = {}, onAcceptChat = {}, onRejectChat = {},
                    onStartChat = { nick, netId -> chats += nick to netId },
                    onSendFile = { nick, netId -> sent += nick to netId },
                    onShareFile = {}, onSetDccEnabled = {}, onSetDccSendMode = {},
                )
            }
        }
        rule.onNodeWithText(str(R.string.transfers_tab_send)).performClick()
    }

    @Test
    fun withNoNetworkConnectedItSaysSoAndSendsNothing() {
        val base = UiState()
        rule.setContent {
            MaterialTheme {
                TransfersScreen(
                    state = base.copy(networks = listOf(net("a", "Alpha")), activeNetworkId = "a", settings = base.settings.copy(dccEnabled = true)),
                    onBack = {}, onAccept = {}, onReject = {}, onAcceptChat = {}, onRejectChat = {},
                    onStartChat = { nick, netId -> chats += nick to netId },
                    onSendFile = { nick, netId -> sent += nick to netId },
                    onShareFile = {}, onSetDccEnabled = {}, onSetDccSendMode = {},
                )
            }
        }
        rule.onNodeWithText(str(R.string.transfers_tab_send)).performClick()
        rule.onNodeWithText(str(R.string.transfers_no_network)).assertExists()
        rule.onAllNodesWithText(str(R.string.transfers_target_nick))[0].performTextInput("bob")
        rule.onNodeWithText(str(R.string.transfers_pick_file)).performClick()
        assertEquals(emptyList<Pair<String, String>>(), sent)
    }

    @Test
    fun aFileGoesOnTheNetworkShownAndAnotherCanBeChosen() {
        show()
        // Said before anything is sent: a drop-down list named Network, showing the active one.
        val network = rule.onNode(hasContentDescription(str(R.string.ignore_network_label)))
        network.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Alpha"))
        network.performClick()
        // Only connected networks are offered.
        assertEquals(0, rule.onAllNodesWithText("Gamma").fetchSemanticsNodes().size)
        rule.onNodeWithText("Beta").performClick()
        network.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Beta"))
        rule.onAllNodesWithText(str(R.string.transfers_target_nick))[0].performTextInput("bob")
        rule.onNodeWithText(str(R.string.transfers_pick_file)).performClick()
        assertEquals(listOf("bob" to "b"), sent)
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(str(R.string.transfers_start_dcc_chat)))
        rule.onAllNodesWithText(str(R.string.transfers_target_nick)).let { it[it.fetchSemanticsNodes().size - 1] }.performTextInput("carol")
        rule.onNodeWithText(str(R.string.transfers_start_dcc_chat)).performClick()
        assertEquals(listOf("carol" to "b"), chats)
    }
}
