/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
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

import org.junit.Assert.assertTrue
import org.junit.Test

/** A notification's Join, Ergo's always-on, and asking soju to know this phone's certificate. */
class VmNotificationActionsTest : VmTest() {
    @Test
    fun joinFromAnInviteJoinsThatChannelOnly() {
        val h = app()
        h.vm.joinFromNotification(h.netId, "#invited")
        h.sent { it == "JOIN #invited" }
    }

    @Test
    fun aCraftedChannelNameJoinsNothing() {
        val h = app()
        // From someone else's invite: one channel name, or nothing at all.
        for (name in listOf("#a,#b", "#a 0", "#a\r\nQUIT", "bob", "", "0")) h.vm.joinFromNotification(h.netId, name)
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("JOIN") || it == "QUIT" })
    }

    @Test
    fun alwaysOnIsSetOnTheServer() {
        val h = app()
        h.vm.setAlwaysOn(h.netId, true)
        h.sent { it == "PERSISTENCE SET ON" }
        h.vm.setAlwaysOn(h.netId, false)
        h.sent { it == "PERSISTENCE SET OFF" }
    }

    @Test
    fun sojuIsAskedToKnowThisPhoneByItsModel() {
        val h = app(caps = "echo-message soju.im/client-cert")
        h.vm.pinSojuClientCert(h.netId)
        h.sent { it == "CLIENTCERT CREATE :Heydrun on ${android.os.Build.MODEL}" }
    }

    @Test
    fun notWithoutSojusCapability() {
        val h = app()
        h.vm.pinSojuClientCert(h.netId)
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { it.startsWith("CLIENTCERT") })
    }
}
