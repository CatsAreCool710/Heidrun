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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Commands about your own commands and conversations: /alias, /clear, /pin and /mentions. */
class VmBufferCommandsTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.aliases() = vm.state.value.settings.commandAliases
    private fun VmHarness.said(text: String, where: String = "#c") = waitFor { lines(where).any { text in it } }

    @Test
    fun anAliasIsAddedUsedListedAndRemoved() {
        val h = app()
        h.join("#c", "me", "bob")
        h.type("/alias add hi /say hello \$1")
        h.waitFor { h.aliases()["hi"] == "/say hello \$1" }
        h.said("Alias saved: /hi > /say hello \$1")
        // Named in capitals, it's the same alias.
        h.type("/HI bob")
        h.sent { it == "PRIVMSG #c :hello bob" }
        h.type("/alias")
        h.said("/hi  >  /say hello \$1")
        h.type("/alias remove hi")
        h.waitFor { "hi" !in h.aliases() }
        h.said("Alias removed: /hi")
    }

    @Test
    fun anAliasThatRunsAllchanOnItselfStops() {
        val h = app()
        for (c in listOf("#a", "#b", "#c")) h.join(c, "me", "bob")
        h.type("/alias add boom allchan /boom")
        h.waitFor { h.aliases()["boom"] == "allchan /boom" }
        h.type("/boom")
        val nested = h.ctx.getString(R.string.vm_all_nested)
        h.waitFor(10_000) { listOf("#a", "#b", "#c").any { c -> h.lines(c).any { nested in it } } }
        // A moment for any more to come, of which there should be none.
        Thread.sleep(1_000)
        assertTrue(h.server.pending().toString(), h.server.pending().count { it.startsWith("BOOM", ignoreCase = true) } <= 3)
    }

    @Test
    fun anAliasStillRunsInAllchan() {
        val h = app()
        for (c in listOf("#a", "#b")) h.join(c, "me", "bob")
        h.type("/alias add wave /say hi all", "#a")
        h.waitFor { "wave" in h.aliases() }
        h.type("/allchan /wave", "#a")
        h.sent { it == "PRIVMSG #a :hi all" }
        h.sent { it == "PRIVMSG #b :hi all" }
    }

    @Test
    fun aBadAliasNameIsRefused() {
        val h = app()
        h.join("#c", "me")
        h.type("/alias add a/b /say x")
        h.said("can't contain spaces")
        assertFalse("a/b" in h.aliases())
    }

    @Test
    fun removedDefaultAliasesComeBack() {
        val h = app()
        h.join("#c", "me")
        h.type("/alias remove j")
        h.waitFor { "j" !in h.aliases() }
        h.type("/alias add mine /say mine")
        h.waitFor { "mine" in h.aliases() }
        h.type("/alias defaults")
        h.waitFor { h.aliases()["j"] == DEFAULT_ALIASES["j"] }
        // Your own are kept.
        assertTrue("mine" in h.aliases())
        h.said("Default aliases brought back: 1")
    }

    @Test
    fun clearEmptiesTheConversationAndNothingComesBack() {
        val h = app { copy(keepHistory = true) }
        h.join("#c", "me", "bob")
        h.hear(":bob!b@h PRIVMSG #c :before clearing")
        h.type("/clear")
        h.waitFor { h.lines("#c").isEmpty() }
        val key = h.vm.bufKey(h.netId, "#c")
        h.vm.loadOlderHistory(key)
        h.hear(":bob!b@h PRIVMSG #c :after clearing")
        assertEquals(listOf("after clearing"), h.lines("#c").filter { "clearing" in it })
    }

    @Test
    fun pinAndUnpin() {
        val h = app()
        h.join("#c", "me")
        val key = h.vm.bufKey(h.netId, "#c")
        h.type("/pin")
        h.waitFor { h.vm.channelPrefsFor(key).pinned }
        h.type("/unpin")
        h.waitFor { !h.vm.channelPrefsFor(key).pinned }
    }

    @Test
    fun theServerBufferIsntPinned() {
        val h = app()
        h.type("/pin", "*server*")
        h.said("Only channels and private conversations can be pinned", "*server*")
        assertFalse(h.vm.channelPrefsFor(h.vm.bufKey(h.netId, "*server*")).pinned)
    }

    @Test
    fun mentionsOpensTheList() {
        val h = app()
        h.join("#c", "me", "bob")
        h.hear(":bob!b@h PRIVMSG #c :me: look at this")
        h.type("/mentions")
        h.waitFor { h.vm.state.value.screen == AppScreen.MENTIONS }
        h.waitFor { h.vm.state.value.mentions.any { "look at this" in it.text } }
    }
}
