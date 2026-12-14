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

import org.junit.Assert.assertTrue
import org.junit.Test

/** /msg to several targets at once. */
class VmMsgTargetsTest : VmTest() {

    @Test
    fun anEncryptedTargetAmongSeveralGetsNoPlaintext() {
        val h = app()
        h.join("#c", "alice")
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "a long enough passphrase")
        h.vm.sendInput("/msg bob,#c hi", serverKey(h.netId))
        // The plain one still gets it; the keyed one gets it encrypted.
        h.sent { it == "PRIVMSG bob :hi" }
        h.sent { it.startsWith("PRIVMSG #c :+OK ") }
        val sent = h.server.pending()
        assertTrue(sent.toString(), sent.none { it.startsWith("PRIVMSG bob,#c") || it.startsWith("PRIVMSG #c,bob") || it == "PRIVMSG #c :hi" })
    }

    @Test
    fun plainTargetsStillGoTogether() {
        val h = app()
        h.vm.sendInput("/msg bob,carol hi", serverKey(h.netId))
        h.sent { it == "PRIVMSG bob,carol :hi" }
    }
}
