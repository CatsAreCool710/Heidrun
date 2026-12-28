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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.CapPrefs
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SaslMechanism
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.connection.ProxyType
import fail.terrible.dev.heidrun.data.NetworkProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the network editor makes of what's typed in it, and what it won't save. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NetworkEditFieldsTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val net = NetworkProfile(id = "net", name = "Net", host = "irc.example.org", port = 6667, useTls = false,
        allowInvalidCerts = false, nick = "me", altNick = null, username = "me", realname = "me",
        saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList())

    private var saved: NetworkProfile? = null
    private var cancelled = false
    private val trusted = mutableListOf<Pair<String, fail.terrible.dev.heidrun.TrustChange>>()

    private fun show(n: NetworkProfile = net) = rule.setContent {
        NetworkEditScreen(UiState(editingNetwork = n), onCancel = { cancelled = true }, onSave = { p, _, _ -> saved = p })
    }

    private fun text(id: Int) = ctx.getString(id)
    /** Opens [section] from the list of sections, which only lays out the ones in view. */
    private fun open(section: Int) {
        rule.onNode(androidx.compose.ui.test.hasScrollToNodeAction())
            .performScrollToNode(androidx.compose.ui.test.hasText(text(section)))
        rule.onNodeWithText(text(section)).performClick()
    }
    private fun type(label: Int, value: String) = rule.onNodeWithText(text(label)).performScrollTo().performTextReplacement(value)
    private fun save() = rule.onNodeWithText(text(R.string.save)).performClick()

    /** The host field with [link] pasted in, saved. */
    private fun pasteHost(link: String): NetworkProfile {
        show()
        open(R.string.network_section_connection)
        type(R.string.network_host_label, link)
        save()
        return saved!!
    }

    @Test
    fun anIrcsLinkFillsInHostPortAndTls() {
        val p = pasteHost("ircs://irc.example.net:7000/#heidrun")
        assertEquals("irc.example.net", p.host)
        assertEquals(7000, p.port)
        assertTrue(p.useTls)
    }

    @Test
    fun aLinkWithoutAPortTakesItsSchemesPort() {
        val p = pasteHost("ircs://irc.example.net")
        assertEquals("irc.example.net", p.host)
        assertEquals(6697, p.port)
        assertTrue(p.useTls)
    }

    @Test
    fun aPlusBeforeThePortMeansTls() {
        val p = pasteHost("irc://irc.example.net:+6697")
        assertEquals("irc.example.net", p.host)
        assertEquals(6697, p.port)
        assertTrue(p.useTls)
    }

    @Test
    fun aSchemeInCapitalsIsStillALink() {
        // As a keyboard that starts with a capital types it.
        val p = pasteHost("Ircs://irc.example.net:6697")
        assertEquals("irc.example.net", p.host)
        assertEquals(6697, p.port)
        assertTrue(p.useTls)
    }

    @Test
    fun aNickInALinkIsntPartOfTheHost() {
        val p = pasteHost("ircs://me@irc.example.net:6697")
        assertEquals("irc.example.net", p.host)
        assertEquals(6697, p.port)
    }

    @Test
    fun aPortOutOfRangeIsntSaved() {
        show()
        open(R.string.network_section_connection)
        type(R.string.network_port_label, "70000")
        save()
        assertNull(saved)
        assertTrue(rule.onAllNodesWithText(text(R.string.netedit_port_range)).fetchSemanticsNodes().isNotEmpty())
        // Put right, it saves.
        type(R.string.network_port_label, "6697")
        save()
        assertEquals(6697, saved?.port)
    }

    @Test
    fun aProxysPortIsCheckedWhenAProxyIsOn() {
        show(net.copy(proxyType = ProxyType.SOCKS5, proxyHost = "127.0.0.1", proxyPort = 9050))
        open(R.string.network_section_proxy)
        type(R.string.network_proxy_port_label, "0")
        save()
        assertNull(saved)
        assertTrue(rule.onAllNodesWithText(text(R.string.netedit_port_range)).fetchSemanticsNodes().isNotEmpty())
        // The Tor Browser preset puts in its port.
        rule.onNodeWithText(text(R.string.network_proxy_preset_tor_browser)).performScrollTo().performClick()
        save()
        assertEquals(9150, saved?.proxyPort)
        assertEquals(ProxyType.SOCKS5, saved?.proxyType)
    }

    @Test
    fun autojoinLinesKeepTheirKeys() {
        show()
        open(R.string.network_section_autojoin)
        // The field is named as its section is.
        val field = rule.onNode(androidx.compose.ui.test.hasSetTextAction() and androidx.compose.ui.test.hasText(text(R.string.network_section_autojoin)))
        field.performScrollTo().performTextReplacement("#one\n  #two secret \n\n#three")
        save()
        val aj = saved!!.autoJoin
        assertEquals(listOf("#one", "#two", "#three"), aj.map { it.channel })
        assertEquals(listOf(null, "secret", null), aj.map { it.key })
    }

    @Test
    fun leavingUnchangedDoesntAsk() {
        show()
        rule.onNodeWithContentDescription(text(R.string.cancel)).performClick()
        assertTrue(cancelled)
    }

    @Test
    fun leavingWithAChangeAsksFirst() {
        show()
        open(R.string.network_section_connection)
        type(R.string.network_name_label, "Renamed")
        rule.onNodeWithContentDescription(text(R.string.back)).performClick()
        rule.onNodeWithContentDescription(text(R.string.cancel)).performClick()
        assertFalse(cancelled)
        rule.onNodeWithText(text(R.string.editor_discard_title)).assertExists()
        rule.onNodeWithText(text(R.string.editor_discard)).performClick()
        assertTrue(cancelled)
        assertNull(saved)
    }
    @Test
    fun trustingCertificateNamesKeepsWhatWasTyped() {
        // A connection stopped at a certificate for other names, and the editor open on it.
        val tlsNet = net.copy(useTls = true, port = 6697)
        rule.setContent {
            NetworkEditScreen(
                UiState(editingNetwork = tlsNet, networks = listOf(tlsNet),
                    connections = mapOf(tlsNet.id to fail.terrible.dev.heidrun.NetConnState(tlsHostnameMismatchIdentities = listOf("other.example.org")))),
                onCancel = { cancelled = true }, onSave = { p, _, _ -> saved = p },
                onChangeTrust = { id, change -> trusted += id to change },
            )
        }
        open(R.string.network_section_connection)
        type(R.string.network_name_label, "Renamed")
        rule.onNodeWithText(text(R.string.network_trust_cert_names)).performScrollTo().performClick()
        // That change alone, not a save over what was typed, nor closing.
        assertEquals(listOf("net" to fail.terrible.dev.heidrun.TrustChange.TRUST_NAMES), trusted)
        assertNull(saved)
        assertFalse(cancelled)
        save()
        assertEquals("Renamed", saved?.name)
    }
    @Test
    fun savingKeepsWhatChangedElsewhereMeanwhile() {
        var state by androidx.compose.runtime.mutableStateOf(UiState(editingNetwork = net, networks = listOf(net)))
        rule.setContent {
            NetworkEditScreen(state, onCancel = { cancelled = true }, onSave = { p, _, _ -> saved = p })
        }
        // While the editor is open: someone added to the notify list, and SASL turned on after
        // registering an account.
        state = state.copy(networks = listOf(net.copy(notifyList = listOf("bob"), saslEnabled = true, saslAuthcid = "acct")))
        rule.waitForIdle()
        open(R.string.network_section_connection)
        type(R.string.network_name_label, "Renamed")
        save()
        val p = saved!!
        assertEquals("Renamed", p.name)
        assertEquals(listOf("bob"), p.notifyList)
        assertTrue(p.saslEnabled)
        assertEquals("acct", p.saslAuthcid)
    }

    @Test
    fun aKnownNetworkFillsInANewOne() {
        rule.setContent {
            NetworkEditScreen(UiState(editingNetwork = net.copy(useTls = true, port = 6697)), onCancel = {}, onSave = { p, _, _ -> saved = p })
        }
        open(R.string.network_section_connection)
        rule.onNodeWithText(text(R.string.known_networks_choose)).performScrollTo().performClick()
        rule.onNodeWithText(text(R.string.known_networks_search)).performTextReplacement("gamesurge")
        // Read as one item, with that it isn't encrypted.
        rule.onNodeWithContentDescription("GameSurge, irc.gamesurge.net, " + text(R.string.networks_tag_no_tls)).performClick()
        rule.onNodeWithText(text(R.string.known_networks_search)).assertDoesNotExist()
        save()
        assertEquals(listOf("GameSurge", "irc.gamesurge.net", 6667, false),
            listOf(saved!!.name, saved!!.host, saved!!.port, saved!!.useTls))
        // Heidrun still asks before it connects without TLS, and the rest is as it was.
        assertFalse(saved!!.allowInsecurePlaintext)
        assertEquals("me", saved!!.nick)
    }

    @Test
    fun aSavedNetworkIsntOfferedAnother() {
        rule.setContent {
            NetworkEditScreen(UiState(editingNetwork = net, networks = listOf(net)), onCancel = {}, onSave = { _, _, _ -> })
        }
        open(R.string.network_section_connection)
        rule.onNodeWithText(text(R.string.network_host_label)).assertExists()
        rule.onNodeWithText(text(R.string.known_networks_choose)).assertDoesNotExist()
    }
}
