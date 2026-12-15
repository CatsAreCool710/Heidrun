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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.CapPrefs
import fail.terrible.dev.heidrun.SaslMechanism
import fail.terrible.dev.heidrun.ThemeColor
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.data.NetworkProfile
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Controls are at least 48 dp each way, Android's least for a touch target. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TouchTargetsTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    /** What can be touched that is under 48 dp, by its words, with its size. */
    private fun small(nodes: List<SemanticsNode>): List<String> {
        val d = Density(ctx)
        val least = with(d) { 48f * density } - 0.5f
        return nodes.filter { it.touchBoundsInRoot.width < least || it.touchBoundsInRoot.height < least }.map { n ->
            val words = n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.joinToString()
                ?: n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString()
                ?: "?"
            "$words: ${(n.touchBoundsInRoot.width / d.density).toInt()} by ${(n.touchBoundsInRoot.height / d.density).toInt()} dp"
        }
    }

    @Test
    fun theAccentColoursAreBigEnough() {
        rule.setContent { ThemeColorPicker(current = ThemeColor.DEFAULT, customInt = null, onPick = {}, onCustom = {}) }
        assertEquals(emptyList<String>(), small(rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()))
    }

    @Test
    fun aboutsButtonsAndLinksAreBigEnough() {
        rule.setContent { AboutScreen(onBack = {}) }
        // Each measured on screen, as one scrolled out of view measures nothing.
        val all = rule.onAllNodes(hasClickAction())
        val tooSmall = (0 until all.fetchSemanticsNodes().size).flatMap { i ->
            runCatching { all[i].performScrollTo() }
            rule.waitForIdle()
            small(listOf(all[i].fetchSemanticsNode()))
        }
        assertEquals(emptyList<String>(), tooSmall)
    }

    @Test
    fun aNetworksHandleToMoveItIsBigEnough() {
        val net = NetworkProfile(id = "net", name = "Libera", host = "irc.libera.chat", port = 6697, useTls = true,
            allowInvalidCerts = false, nick = "me", altNick = null, username = "me", realname = "me",
            saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList())
        val other = net.copy(id = "net2", name = "OFTC", host = "irc.oftc.net")
        rule.setContent {
            NetworksScreen(
                state = UiState(networks = listOf(net, other), activeNetworkId = net.id),
                onBack = {}, onSelect = {}, onAdd = {}, onEdit = {}, onDelete = {},
                onSetAutoConnect = { _, _ -> }, onSetShowInSidebar = { _, _ -> }, onConnect = {}, onDisconnect = {},
                onAllowPlaintextConnect = {}, onDismissPlaintextWarning = {}, onOpenSettings = {},
            )
        }
        val handles = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions), useUnmergedTree = true)
            .fetchSemanticsNodes().filter { n -> n.config[SemanticsActions.CustomActions].isNotEmpty() && !n.config.contains(SemanticsActions.OnClick) }
        assertEquals(true, handles.isNotEmpty())
        assertEquals(emptyList<String>(), small(handles))
    }
}
