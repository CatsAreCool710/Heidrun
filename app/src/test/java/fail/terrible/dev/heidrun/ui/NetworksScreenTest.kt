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
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.CapPrefs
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

/** The Networks screen, with a network's details beside the list as on a wide screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w900dp-h800dp")
class NetworksScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)
    private val net = NetworkProfile(id = "net", name = "Libera", host = "irc.libera.chat", port = 6697, useTls = true,
        allowInvalidCerts = false, nick = "me", altNick = null, username = "me", realname = "me",
        saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList())

    private val deleted = mutableListOf<String>()

    private fun show() = rule.setContent {
        NetworksScreen(
            state = UiState(networks = listOf(net), activeNetworkId = net.id),
            onBack = {}, onSelect = {}, onAdd = {}, onEdit = {}, onDelete = { deleted += it },
            onSetAutoConnect = { _, _ -> }, onSetShowInSidebar = { _, _ -> }, onConnect = {}, onDisconnect = {},
            onAllowPlaintextConnect = {}, onDismissPlaintextWarning = {}, onOpenSettings = {},
        )
    }

    private val inDialog = hasAnyAncestor(isDialog())

    @Test
    @Config(qualifiers = "de-w900dp-h800dp")
    fun theDetailsSayTlsInTheAppsLanguage() {
        show()
        // In German, as the app is.
        rule.onNodeWithText(str(R.string.network_tls_on), substring = true).assertExists()
        assertEquals("TLS an", str(R.string.network_tls_on))
    }

    @Test
    fun deletingANetworkAsksFirst() {
        show()
        val delete = hasText(str(R.string.delete)) and hasClickAction()
        rule.onNode(delete).performScrollTo().performClick()
        // Asked, not yet gone; Cancel keeps it.
        rule.onNodeWithText(str(R.string.network_delete_title, "Libera")).assertExists()
        rule.onNodeWithText(str(R.string.network_delete_body)).assertExists()
        assertEquals(emptyList<String>(), deleted)
        rule.onNode(hasText(str(R.string.cancel)) and inDialog).performClick()
        assertEquals(emptyList<String>(), deleted)
        // Delete in the question deletes it.
        rule.onNode(delete).performScrollTo().performClick()
        rule.onNode(delete and inDialog).performClick()
        assertEquals(listOf("net"), deleted)
    }
}
