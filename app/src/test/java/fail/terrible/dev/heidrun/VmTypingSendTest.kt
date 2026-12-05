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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Telling others you're typing, when that's switched on: active as you type, paused when you
 * stop, done when you clear the box, leave, or go to the background, and nothing for a command.
 */
class VmTypingSendTest : VmTest() {
    /** In #c with bob, with #d open too, and telling others you type when [on]. */
    private fun typing(on: Boolean = true) = app(
        caps = "echo-message message-tags",
        profile = { copy(sendPace = SendPace.OFF) },
    ) { copy(sendTypingIndicator = on) }.also {
        it.join("#c", "bob")
        it.join("#d", "bob")
        it.look("#c")
    }

    private fun VmHarness.typingSent() = server.pending().filter { "+typing=" in it }

    /** [ms] pass on Android's clock, with what was due meanwhile run. */
    private fun VmHarness.later(ms: Long) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
        hear(":srv NOTICE me :later")
    }

    @Test
    fun nothingIsSentUnlessItsSwitchedOn() {
        val h = typing(on = false)
        h.vm.notifyTypingChanged("hello")
        h.later(31_000)
        assertEquals(emptyList<String>(), h.typingSent())
    }

    @Test
    fun typingThenClearingTheBox() {
        val h = typing()
        h.vm.notifyTypingChanged("h")
        h.sent { it == "@+typing=active TAGMSG #c" }
        // Not again within 3 seconds.
        h.vm.notifyTypingChanged("he")
        h.vm.notifyTypingChanged("")
        h.sent { it == "@+typing=done TAGMSG #c" }
        assertEquals(listOf("@+typing=active TAGMSG #c", "@+typing=done TAGMSG #c"), h.typingSent())
    }

    @Test
    fun pausedAfterSixSecondsAndDoneAfterThirty() {
        val h = typing()
        h.vm.notifyTypingChanged("hello")
        h.sent { it == "@+typing=active TAGMSG #c" }
        h.later(6_100)
        h.sent { it == "@+typing=paused TAGMSG #c" }
        h.later(24_100)
        h.sent { it == "@+typing=done TAGMSG #c" }
    }

    @Test
    fun sendingTheMessageEndsItWithoutADone() {
        val h = typing()
        h.vm.notifyTypingChanged("hello")
        h.sent { it == "@+typing=active TAGMSG #c" }
        h.vm.sendInput("hello", h.vm.bufKey(h.netId, "#c"))
        h.sent { it == "PRIVMSG #c :hello" }
        h.later(31_000)
        assertEquals(listOf("@+typing=active TAGMSG #c"), h.typingSent())
    }

    @Test
    fun aCommandIsntTyping() {
        val h = typing()
        h.vm.notifyTypingChanged("/jo")
        h.later(31_000)
        assertEquals(emptyList<String>(), h.typingSent())
        // Typed text turned into a command ends it.
        h.vm.notifyTypingChanged("hello")
        h.sent { it == "@+typing=active TAGMSG #c" }
        h.vm.notifyTypingChanged("/j")
        h.sent { it == "@+typing=done TAGMSG #c" }
    }

    @Test
    fun movingToAnotherConversationEndsItInTheFirst() {
        val h = typing()
        h.vm.notifyTypingChanged("hello")
        h.sent { it == "@+typing=active TAGMSG #c" }
        h.look("#d")
        h.vm.notifyTypingChanged("hi")
        h.sent { it == "@+typing=active TAGMSG #d" }
        h.sent { it == "@+typing=done TAGMSG #c" }
    }

    @Test
    fun goingToTheBackgroundEndsIt() {
        val h = typing()
        h.vm.notifyTypingChanged("hello")
        h.sent { it == "@+typing=active TAGMSG #c" }
        h.vm.cancelTypingOnBackground()
        h.sent { it == "@+typing=done TAGMSG #c" }
        // And nothing more after it.
        h.later(31_000)
        assertTrue(h.typingSent().toString(), h.typingSent().none { "paused" in it })
    }
}
