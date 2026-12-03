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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.CapPrefs
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SaslMechanism
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.data.NetworkProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Where the network editor puts its fields: the server password with the server's address. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NetworkEditLayoutTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val net = NetworkProfile(id = "net", name = "Net", host = "irc.example.org", port = 6697, useTls = true,
        allowInvalidCerts = false, nick = "me", altNick = null, username = "me", realname = "me",
        saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList())

    private fun show(onSave: (NetworkProfile) -> Unit = {}) = rule.setContent {
        NetworkEditScreen(UiState(editingNetwork = net), onCancel = {}, onSave = { p, _, _ -> onSave(p) })
    }

    private fun open(section: Int) = rule.onNodeWithText(ctx.getString(section)).performScrollTo().performClick()

    @Test
    fun theServerPasswordIsWithTheHost() {
        var saved: NetworkProfile? = null
        show { saved = it }
        open(R.string.network_section_connection)
        rule.onNodeWithText(ctx.getString(R.string.network_host_label)).assertExists()
        rule.onNodeWithText(ctx.getString(R.string.network_server_password_label)).performScrollTo().performTextInput("hunter2")
        rule.onNodeWithText(ctx.getString(R.string.save)).performClick()
        assertEquals("hunter2", saved?.serverPassword)
    }

    @Test
    fun theNickServPasswordIsUnderIdentity() {
        var saved: NetworkProfile? = null
        show { saved = it }
        open(R.string.network_section_identity)
        rule.onNodeWithText(ctx.getString(R.string.network_nickserv_password_label)).performScrollTo().performTextInput("hunter2")
        // With a password to answer with, NickServ asking again can be answered.
        rule.onNodeWithText(ctx.getString(R.string.setting_identify_again)).assertExists()
        rule.onNodeWithText(ctx.getString(R.string.save)).performClick()
        assertEquals("hunter2", saved?.nickServPassword)
    }

    @Test
    fun autoConnectHasNoPassword() {
        show()
        open(R.string.network_section_autoconnect)
        rule.onNodeWithText(ctx.getString(R.string.network_auto_reconnect_label)).assertExists()
        assertTrue(rule.onAllNodesWithText(ctx.getString(R.string.network_server_password_label)).fetchSemanticsNodes().isEmpty())
    }
}
