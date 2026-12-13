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
        h.vm.enableAge(h.netId, "#c")
        h.vm.sendInput("/msg bob,#c hi", serverKey(h.netId))
        // The plain one still gets it; the +AGE one gets it encrypted or not at all.
        h.sent { it == "PRIVMSG bob :hi" }
        val sent = h.server.pending()
        assertTrue(sent.toString(), sent.none { it.startsWith("PRIVMSG bob,#c") || it.startsWith("PRIVMSG #c,bob") || it == "PRIVMSG #c :hi" })
    }

    @Test
    fun textThatStartsWithAgesNameIsntSentPlainToAnAgeTarget() {
        val h = app()
        h.join("#c", "alice")
        h.vm.enableAge(h.netId, "#c")
        // +AGE's own lines start "AGE " and never go this way, so nothing sent this way is one.
        h.vm.sendInput("/msg #c +AGE is on here, so this is private", serverKey(h.netId))
        h.vm.sendInput("/msg bob after", serverKey(h.netId))
        h.sent { it == "PRIVMSG bob :after" }
        val sent = h.server.pending()
        assertTrue(sent.toString(), sent.none { "this is private" in it })
        val refused = h.ctx.getString(R.string.core_age_plaintext_refused, "#c")
        h.waitFor { h.vm.state.value.buffers.values.any { b -> b.messages.any { refused in it.text } } }
    }

    @Test
    fun plainTargetsStillGoTogether() {
        val h = app()
        h.vm.sendInput("/msg bob,carol hi", serverKey(h.netId))
        h.sent { it == "PRIVMSG bob,carol :hi" }
    }
}
