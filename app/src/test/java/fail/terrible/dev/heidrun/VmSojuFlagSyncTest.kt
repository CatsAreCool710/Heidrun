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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mutes and pins shared with soju (soju.im/muted, soju.im/pinned): soju lists its values, then
 * confirms the subscription; a value changed elsewhere is taken, one changed here is sent.
 */
class VmSojuFlagSyncTest : VmTest() {
    private fun soju(shareMutes: Boolean = true) = app(
        caps = "echo-message draft/metadata-2 soju.im/bouncer-networks",
        welcome = DEFAULT_WELCOME.map { if (" 005 " in it) ":srv 005 me CHANTYPES=# PREFIX=(ov)@+ BOUNCER_NETID=1 :are supported" else it },
        profile = { copy(isBouncer = true, bouncerKind = BouncerKind.SOJU, sojuShareMutes = shareMutes) },
    ).also { h ->
        // soju joins the channels itself.
        h.hear(":me!u@h JOIN #c")
        h.hear(":me!u@h JOIN #d")
        h.waitFor { h.buffer("#c") != null && h.buffer("#d") != null }
    }

    private fun VmHarness.key(ch: String) = vm.bufKey(netId, ch)
    private fun VmHarness.muted(ch: String) = vm.channelPrefsFor(key(ch)).muted
    private fun VmHarness.soju(target: String, value: String) = hear(":srv 761 me $target soju.im/muted * :$value")
    private fun VmHarness.subscribed() = hear(":srv 770 me soju.im/muted soju.im/pinned")

    @Test
    fun theSharedKeysAreSubscribedTo() {
        val h = soju()
        h.sent { it == "METADATA * SUB soju.im/muted soju.im/pinned" }
        val mutesOff = soju(shareMutes = false)
        mutesOff.sent { it == "METADATA * SUB soju.im/pinned" }
    }

    @Test
    fun aMuteMadeElsewhereIsTakenOnceTheListIsDone() {
        val h = soju()
        h.soju("#c", "1")
        // Only collected until soju confirms the subscription.
        assertFalse(h.muted("#c"))
        h.subscribed()
        h.waitFor { h.muted("#c") }
    }

    @Test
    fun aMuteMadeHereIsSentAfterTheList() {
        val h = soju()
        h.vm.setChannelPrefs(h.key("#d"), h.vm.channelPrefsFor(h.key("#d")).copy(muted = true))
        h.subscribed()
        h.sent { it.startsWith("METADATA #d SET soju.im/muted") && it.endsWith("1") }
    }

    @Test
    fun aMuteLiftedElsewhereIsLiftedHere() {
        val h = soju()
        h.soju("#c", "1")
        h.subscribed()
        h.waitFor { h.muted("#c") }
        // Another client unmutes it.
        h.soju("#c", "0")
        h.waitFor { !h.muted("#c") }
    }

    @Test
    fun afterTheListChangesHereGoStraightToSoju() {
        val h = soju()
        h.subscribed()
        h.vm.setChannelPrefs(h.key("#c"), h.vm.channelPrefsFor(h.key("#c")).copy(muted = true))
        h.sent { it.startsWith("METADATA #c SET soju.im/muted") && it.endsWith("1") }
    }

    @Test
    fun withMutesNotSharedNothingIsSent() {
        val h = soju(shareMutes = false)
        // Only what was subscribed to is confirmed.
        h.hear(":srv 770 me soju.im/pinned")
        h.vm.setChannelPrefs(h.key("#c"), h.vm.channelPrefsFor(h.key("#c")).copy(muted = true))
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { it.startsWith("METADATA #c SET soju.im/muted") })
    }
}
