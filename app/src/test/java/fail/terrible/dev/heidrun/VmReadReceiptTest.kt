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
import org.junit.Test

/**
 * Read receipts, HexDroid's own client tag: once you've read the newest message in a private
 * conversation, the other person's client can show it. Off unless turned on.
 */
class VmReadReceiptTest : VmTest() {
    private val caps = "echo-message message-tags"

    private fun receipts(h: VmHarness) = h.server.pending().filter { it.endsWith(" TAGMSG bob") || it.endsWith(" TAGMSG #c") }

    private fun receipt(id: String) = "@+$READ_RECEIPT_TAG=$id TAGMSG bob"

    /** [ms] pass on Android's clock, with what was due meanwhile run. */
    private fun VmHarness.later(ms: Long) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
        hear(":srv NOTICE me :later")
    }

    /** Opens [name] scrolled to its newest message, as the chat screen reports it. */
    private fun VmHarness.reading(name: String) {
        look(name)
        vm.onViewingLatest(vm.bufKey(netId, name), true)
    }

    private fun on(): UiSettings.() -> UiSettings = { copy(readReceiptsEnabled = true) }

    @Test
    fun readingTheirNewestMessageTellsThemOnce() {
        val h = app(caps = caps, settings = on())
        h.hear("@msgid=m1 :bob!b@h PRIVMSG me :hi")
        h.reading("bob")
        h.waitFor { receipts(h).isNotEmpty() }
        assertEquals(listOf(receipt("m1")), receipts(h))
        // Looking again tells them nothing new; their next message, read as it comes, does.
        h.vm.onViewingLatest(h.vm.bufKey(h.netId, "bob"), false)
        h.reading("bob")
        h.later(h.vm.READ_RECEIPT_DELAY_MS + 100)
        h.hear("@msgid=m2 :bob!b@h PRIVMSG me :still there?")
        h.waitFor { receipts(h).size > 1 }
        assertEquals(listOf(receipt("m1"), receipt("m2")), receipts(h))
    }

    @Test
    fun notWhileScrolledUpOrInTheBackground() {
        val h = app(caps = caps, settings = on())
        h.hear("@msgid=m1 :bob!b@h PRIVMSG me :hi")
        h.look("bob")
        val key = h.vm.bufKey(h.netId, "bob")
        h.vm.onViewingLatest(key, false)
        h.vm.sendReadReceipt(key)
        h.later(h.vm.READ_RECEIPT_DELAY_MS + 100)
        h.vm.viewingLatestKey = key
        h.background()
        h.hear("@msgid=m2 :bob!b@h PRIVMSG me :you there?")
        h.vm.sendReadReceipt(key)
        h.later(h.vm.READ_RECEIPT_DELAY_MS + 100)
        // Back in front, it goes, for the newest.
        AppVisibility.isForeground = true
        AppVisibility.isActivityStarted = true
        h.hear("@msgid=m3 :bob!b@h PRIVMSG me :hello?")
        h.vm.sendReadReceipt(key)
        h.waitFor { receipts(h).isNotEmpty() }
        assertEquals(listOf(receipt("m3")), receipts(h))
    }

    @Test
    fun notForChannelsOrYourOwnLines() {
        val h = app(caps = caps, settings = on())
        h.join("#c", "bob")
        h.hear("@msgid=c1 :bob!b@h PRIVMSG #c :hi all")
        h.reading("#c")
        h.later(h.vm.READ_RECEIPT_DELAY_MS + 100)
        h.hear("@msgid=m1 :bob!b@h PRIVMSG me :hi")
        h.reading("bob")
        h.vm.sendInput("hello", h.vm.bufKey(h.netId, "bob"))
        h.waitFor { receipts(h).isNotEmpty() }
        // For bob's line, not the one you sent after it.
        assertEquals(listOf(receipt("m1")), receipts(h))
    }

    @Test
    fun offUnlessTurnedOn() {
        val h = app(caps = caps)
        h.hear("@msgid=m1 :bob!b@h PRIVMSG me :hi")
        h.reading("bob")
        h.later(h.vm.READ_RECEIPT_DELAY_MS + 100)
        h.hear(":srv NOTICE me :and after")
        assertEquals(emptyList<String>(), receipts(h))
    }
}
