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

/** Someone typing: said or played for private conversations, and in a channel only when it's set to. */
class VmTypingAlertTest : VmTest() {

    @Test
    fun aChannelLeftAtDefaultSaysNothingWhenSomeoneTypes() {
        val h = app(caps = "echo-message message-tags") { copy(typingAlert = TypingAlert.BOTH) }
        h.join("#c", "bob")
        h.newSpeech()
        h.clearSounds()
        h.hear("@+typing=active :bob!b@h TAGMSG #c")
        h.waitFor { h.vm.state.value.buffers[h.vm.bufKey(h.netId, "#c")]?.typingNicks?.contains("bob") == true }
        assertTrue(h.newSpeech().toString(), h.newSpeech().none { "typing" in it })
        assertTrue(!h.played(AppSound.TYPING))
    }

    @Test
    fun aPrivateConversationSaysWhoIsTyping() {
        val h = app(caps = "echo-message message-tags") { copy(typingAlert = TypingAlert.SPEAK) }
        // Only a private conversation you have: a stranger typing at you says nothing until it opens.
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.waitFor { h.vm.state.value.buffers.containsKey(h.vm.bufKey(h.netId, "bob")) }
        h.newSpeech()
        h.hear("@+typing=active :bob!b@h TAGMSG me")
        h.waitFor { h.newSpeech().any { "bob" in it && "typing" in it } }
    }
}
