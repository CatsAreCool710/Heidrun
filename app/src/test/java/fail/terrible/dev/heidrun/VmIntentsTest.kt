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

package fail.terrible.dev.heidrun

import android.app.NotificationManager
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/**
 * What opening Heidrun from a notification does, and from an intent another app made: Heidrun's
 * main screen is open to every app, so only what names a real network and conversation opens one.
 */
class VmIntentsTest : VmTest() {
    /** The intent tapping the notification with [text] opens Heidrun with. */
    private fun VmHarness.tapped(text: String): Intent {
        waitFor { notifications().any { text in it } }
        val n = shadowOf(ctx.getSystemService(NotificationManager::class.java)).allNotifications.first { n ->
            val e = n.extras
            listOfNotNull(e.getCharSequence("android.text"), e.getCharSequence("android.bigText")).any { text in it } ||
                (e.getParcelableArray("android.messages")?.any { (it as Bundle).getCharSequence("text")?.contains(text) == true } == true)
        }
        return shadowOf(n.contentIntent).savedIntent
    }

    private fun VmHarness.from(netId: String?, buffer: String?) = Intent(ctx, MainActivity::class.java).apply {
        netId?.let { putExtra(NotificationHelper.EXTRA_NETWORK_ID, it) }
        buffer?.let { putExtra(NotificationHelper.EXTRA_BUFFER, it) }
    }

    private fun VmHarness.selected() = vm.state.value.selectedBuffer

    @Test
    fun tappingAMentionOpensItsConversationAtTheMessage() {
        val h = app()
        h.join("#c", "alice")
        h.join("#other")
        h.look("#other")
        h.background()
        h.hear(":alice!a@h PRIVMSG #c :me: look here")
        h.vm.handleIntent(h.tapped("look here"))
        h.waitFor { h.selected() == h.vm.bufKey(h.netId, "#c") }
        assertEquals(AppScreen.CHAT, h.vm.state.value.screen)
        val st = h.vm.state.value
        assertEquals(h.vm.bufKey(h.netId, "#c"), st.pendingHighlightBufferKey)
        assertTrue(st.pendingHighlightAnchor.toString(), st.pendingHighlightAnchor != null)
        // Once the conversation has shown it, it's let go.
        h.vm.clearHighlightScroll()
        assertNull(h.vm.state.value.pendingHighlightAnchor)
        assertNull(h.vm.state.value.pendingHighlightBufferKey)
    }

    @Test
    fun tappingAPrivateMessageOpensThatConversation() {
        val h = app()
        h.background()
        h.hear(":alice!a@h PRIVMSG me :are you there")
        h.vm.handleIntent(h.tapped("are you there"))
        h.waitFor { h.selected() == h.vm.bufKey(h.netId, "alice") }
    }

    @Test
    fun aNameThatIsntAnIrcNameOpensNothing() {
        val h = app()
        h.join("#c")
        h.look("#c")
        val before = h.vm.state.value.buffers.keys
        for (bad in listOf("#a b", "#a,#b", ":x", "#a\r\nQUIT", "")) h.vm.handleIntent(h.from(h.netId, bad))
        h.hear(":srv NOTICE me :settled")
        assertEquals(h.vm.bufKey(h.netId, "#c"), h.selected())
        assertEquals(before, h.vm.state.value.buffers.keys)
    }

    @Test
    fun aNetworkThatIsntThereChangesNothing() {
        val h = app()
        h.join("#c")
        h.look("#c")
        val before = h.vm.state.value.buffers.keys
        // A notification left from a network since deleted, or an intent another app made up.
        h.vm.handleIntent(h.from("gone", "#c"))
        h.vm.handleIntent(h.from("gone", null))
        h.hear(":srv NOTICE me :settled")
        assertEquals(h.netId, h.vm.state.value.activeNetworkId)
        assertEquals(h.vm.bufKey(h.netId, "#c"), h.selected())
        assertEquals(before, h.vm.state.value.buffers.keys)
    }

    @Test
    fun acceptingAFileNeedsThisRunsToken() {
        val h = app()
        h.hear(":alice!a@h PRIVMSG me :\u0001DCC SEND notes.txt 2130706433 5000 10\u0001")
        h.waitFor { h.vm.state.value.dccOffers.isNotEmpty() }
        h.vm.handleIntent(h.from(h.netId, null)
            .putExtra(NotificationHelper.EXTRA_ACTION, NotificationHelper.ACTION_ACCEPT_DCC)
            .putExtra(NotificationHelper.EXTRA_DCC_FROM, "alice")
            .putExtra(NotificationHelper.EXTRA_DCC_FILENAME, "notes.txt")
            .putExtra(NotificationHelper.EXTRA_ACTION_TOKEN, "guessed"))
        h.hear(":srv NOTICE me :settled")
        assertEquals(1, h.vm.state.value.dccOffers.size)
        assertTrue(h.vm.state.value.screen != AppScreen.TRANSFERS)
    }

    @Test
    fun openTransfersOpensThem() {
        val h = app()
        h.vm.handleIntent(h.from(h.netId, null).putExtra(NotificationHelper.EXTRA_ACTION, NotificationHelper.ACTION_OPEN_TRANSFERS))
        h.waitFor { h.vm.state.value.screen == AppScreen.TRANSFERS }
    }

    @Test
    fun anIntentWithNothingInItChangesNothing() {
        val h = app()
        h.join("#c")
        h.look("#c")
        h.vm.handleIntent(Intent(h.ctx, MainActivity::class.java))
        h.vm.handleIntent(null)
        assertEquals(h.vm.bufKey(h.netId, "#c"), h.selected())
        assertNull(h.vm.state.value.pendingHighlightAnchor)
    }

    @Test
    fun aTapThatStartsHeidrunWaitsForTheSavedNetworks() {
        val h = app()
        h.join("#c", "alice")
        h.join("#other")
        h.look("#other")
        h.background()
        h.hear(":alice!a@h PRIVMSG #c :me: look here")
        val tap = h.tapped("look here")
        // As when the tap itself started Heidrun: its networks aren't read yet.
        val saved = h.vm.state.value.networks
        h.vm.networksRead.value = false
        h.vm._state.update { it.copy(networks = emptyList()) }
        h.vm.handleIntent(tap)
        h.vm._state.update { it.copy(networks = saved) }
        h.vm.networksRead.value = true
        h.waitFor { h.selected() == h.vm.bufKey(h.netId, "#c") }
    }
}
