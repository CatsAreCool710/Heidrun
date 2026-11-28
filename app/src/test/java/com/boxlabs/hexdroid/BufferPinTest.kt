/*
* HexDroidIRC - An IRC Client for Android
* Copyright (C) 2026 boxlabs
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


package com.boxlabs.hexdroid

import com.boxlabs.hexdroid.data.ChannelPrefsCodec
import com.boxlabs.hexdroid.data.NetworkProfile
import com.boxlabs.hexdroid.ui.orderedBuffers
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pinned buffers are shown first in their network, after its server buffer. */
class BufferPinTest {

    @Test
    fun pinnedConversationsComeFirstAfterTheServerBuffer() {
        val nets = listOf(NetworkProfile(id = "net", name = "Net", host = "h", port = 6697, useTls = true, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "me", realname = "me",
            saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList()))
        val keys = setOf("net::*server*", "net::#alpha", "net::#zeta", "net::bob")
        assertEquals(
            listOf("net::*server*", "net::#zeta", "net::#alpha", "net::bob"),
            orderedBuffers(keys, nets, pinned = setOf(ChannelPrefsCodec.keyFor("net::#zeta"))),
        )
    }
}
