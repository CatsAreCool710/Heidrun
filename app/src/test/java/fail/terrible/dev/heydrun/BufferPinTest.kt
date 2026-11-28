/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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


package fail.terrible.dev.heydrun

import fail.terrible.dev.heydrun.data.ChannelPrefs
import fail.terrible.dev.heydrun.data.ChannelPrefsCodec
import fail.terrible.dev.heydrun.data.NetworkProfile
import fail.terrible.dev.heydrun.ui.orderedBuffers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pinned buffers: kept with a buffer's settings, and shown first in their network. */
class BufferPinTest {

    @Test
    fun aPinIsSavedAndLoaded() {
        val saved = ChannelPrefsCodec.encode(mapOf("net::#a" to ChannelPrefs(pinned = true, syncedPin = true)))
        val back = ChannelPrefsCodec.decode(saved)["net::#a"]!!
        assertTrue(back.pinned)
        assertTrue(back.syncedPin)
        // Unpinned with nothing else set is the default, so it isn't stored.
        assertEquals("{}", ChannelPrefsCodec.encode(mapOf("net::#b" to ChannelPrefs(pinned = false))))
    }

    @Test
    fun onlyOpenPinsAreInTheOrder() {
        val st = UiState(
            buffers = mapOf("net::#a" to UiBuffer("#a"), "net::#c" to UiBuffer("#c")),
            channelPrefs = mapOf(
                "net::#a" to ChannelPrefs(pinned = true, pinOrder = 2),
                "net::#b" to ChannelPrefs(pinned = true, pinOrder = 1),
                "net::#c" to ChannelPrefs(pinned = true, pinOrder = 3),
            ),
        )
        // #b is pinned but not open, so #a can't be moved above it.
        assertEquals(listOf("net::#a", "net::#c"), st.openPins("net"))
    }

    @Test
    fun pinsKeepTheirOrder() {
        val nets = listOf(NetworkProfile(id = "net", name = "Net", host = "h", port = 6697, useTls = true, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "me", realname = "me",
            saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList()))
        val keys = setOf("net::*server*", "net::#a", "net::#b", "net::#c")
        val pins = mapOf("net::#c" to 1, "net::#a" to 2)
        assertEquals(listOf("net::*server*", "net::#c", "net::#a", "net::#b"), orderedBuffers(keys, nets, pins))
        // The order is saved with the pin.
        val back = ChannelPrefsCodec.decode(ChannelPrefsCodec.encode(mapOf("net::#c" to ChannelPrefs(pinned = true, pinOrder = 3))))
        assertEquals(3, back["net::#c"]!!.pinOrder)
    }

    @Test
    fun pinnedConversationsComeFirstAfterTheServerBuffer() {
        val nets = listOf(NetworkProfile(id = "net", name = "Net", host = "h", port = 6697, useTls = true, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "me", realname = "me",
            saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList()))
        val keys = setOf("net::*server*", "net::#alpha", "net::#zeta", "net::bob")
        assertEquals(
            listOf("net::*server*", "net::#zeta", "net::#alpha", "net::bob"),
            orderedBuffers(keys, nets, pinned = mapOf(ChannelPrefsCodec.keyFor("net::#zeta") to 1)),
        )
    }
}
