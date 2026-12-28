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

import android.content.ClipData
import android.content.ClipboardManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sounds for getting around Heidrun, and for joining and leaving channels yourself: off at first. */
class VmAroundSoundsTest : VmTest() {
    private val around = setOf(
        AppSound.BUFFER_OPENED, AppSound.BUFFER_CLOSED, AppSound.SWITCHED, AppSound.COPIED, AppSound.EDGE,
        AppSound.COMMAND_FAILED, AppSound.OWN_JOIN, AppSound.OWN_PART, AppSound.UPLOAD_DONE, AppSound.REMINDER,
    )

    private fun allOn() = app { copy(appSoundsEnabled = true, appSoundsOff = emptySet()) }
    private fun asAtFirst() = app { copy(appSoundsEnabled = true) }

    /** Which of these, and of JOIN and PART, have played since the last clearSounds. */
    private fun VmHarness.heard(): Set<AppSound> = (around + AppSound.JOIN + AppSound.PART).filter { played(it) }.toSet()

    private fun VmHarness.type(text: String, buffer: String) = vm.sendInput(text, vm.bufKey(netId, buffer))

    @Test
    fun theyreAllOffAtFirst() {
        val off = UiSettings().appSoundsOff
        for (s in around) assertTrue(s.name, s.toggle in off)
    }

    @Test
    fun openingAConversationAndGoingToOneSoundDifferently() {
        val h = allOn()
        h.join("#c", "alice")
        h.look("#c")
        h.clearSounds()
        h.look("alice")
        assertEquals(setOf(AppSound.BUFFER_OPENED), h.heard())
        h.pastTheSoundGap()
        h.clearSounds()
        h.look("#c")
        assertEquals(setOf(AppSound.SWITCHED), h.heard())
        // Already there.
        h.pastTheSoundGap()
        h.clearSounds()
        h.look("#c")
        assertEquals(emptySet<AppSound>(), h.heard())
    }

    @Test
    fun slashQueryOpensWithItsSound() {
        val h = allOn()
        h.join("#c", "alice")
        h.look("#c")
        h.clearSounds()
        h.type("/query alice", "#c")
        h.waitFor { h.vm.state.value.selectedBuffer == h.vm.bufKey(h.netId, "alice") }
        assertEquals(setOf(AppSound.BUFFER_OPENED), h.heard())
    }

    @Test
    fun joiningAChannelIsOneSound() {
        val h = allOn()
        h.join("#c", "alice")
        h.look("#c")
        h.pastTheSoundGap()
        h.clearSounds()
        h.vm.joinChannel("#new")
        h.hear(":me!u@h JOIN #new")
        assertEquals(setOf(AppSound.OWN_JOIN), h.heard())
    }

    @Test
    fun theServersConversationOpenedByConnectingIsSilent() {
        val h = allOn()
        h.look("alice")
        h.clearSounds()
        h.vm.connectNetwork(h.netId, force = true, openServerBuffer = true)
        h.waitFor { h.vm.state.value.selectedBuffer == serverKey(h.netId) }
        assertEquals(emptySet<AppSound>(), h.heard())
    }

    @Test
    fun closingAPrivateChatSounds() {
        val h = allOn()
        h.join("#c", "alice")
        h.look("alice")
        h.pastTheSoundGap()
        h.clearSounds()
        h.type("/close", "alice")
        h.waitFor { h.buffer("alice") == null }
        assertTrue(h.played(AppSound.BUFFER_CLOSED))
        assertFalse(h.played(AppSound.OWN_PART))
    }

    @Test
    fun yourJoinAndPartHaveTheirOwnSounds() {
        val h = allOn()
        h.hear(":me!u@h JOIN #c")
        h.look("#c")
        h.pastTheSoundGap()
        h.clearSounds()
        h.hear(":alice!a@h JOIN #c")
        assertEquals(setOf(AppSound.JOIN), h.heard())
        h.pastTheSoundGap()
        h.clearSounds()
        h.hear(":me!u@h PART #c")
        assertEquals(setOf(AppSound.OWN_PART), h.heard())
        h.pastTheSoundGap()
        h.clearSounds()
        h.hear(":me!u@h JOIN #c")
        assertEquals(setOf(AppSound.OWN_JOIN), h.heard())
    }

    @Test
    fun withThemOffYourJoinAndPartSoundAsAnyones() {
        val h = asAtFirst()
        h.hear(":me!u@h JOIN #c")
        h.look("#c")
        h.pastTheSoundGap()
        h.clearSounds()
        h.hear(":me!u@h PART #c")
        assertEquals(setOf(AppSound.PART), h.heard())
        h.pastTheSoundGap()
        h.clearSounds()
        h.hear(":me!u@h JOIN #c")
        assertEquals(setOf(AppSound.JOIN), h.heard())
    }

    @Test
    fun closingAChannelIsOneSound() {
        val h = allOn()
        h.join("#c", "alice")
        h.look("#c")
        h.pastTheSoundGap()
        h.clearSounds()
        h.type("/close", "#c")
        h.hear(":me!u@h PART #c")
        h.waitFor { h.buffer("#c") == null }
        assertTrue(h.played(AppSound.BUFFER_CLOSED))
        assertFalse(h.played(AppSound.OWN_PART))
        assertFalse(h.played(AppSound.PART))
    }

    @Test
    fun aPartThatClosesItsChannelIsOneSound() {
        val h = allOn()
        h.vm.updateSettings { copy(partClosesBuffer = true, closedHistory = ClosedHistory.KEEP) }
        h.join("#c", "alice")
        h.look("#c")
        h.pastTheSoundGap()
        h.clearSounds()
        h.type("/part", "#c")
        h.waitFor { h.buffer("#c") == null }
        assertTrue(h.played(AppSound.BUFFER_CLOSED))
        assertFalse(h.played(AppSound.OWN_PART))
    }

    @Test
    fun aCommandThatDoesntWorkSounds() {
        val h = allOn()
        h.join("#c", "alice")
        h.look("#c")
        // One the server doesn't know, one Heidrun handles, and one it checks before sending.
        for (go in listOf<() -> Unit>(
            { h.hear(":srv 421 me FROB :Unknown command") },
            { h.type("/say", "#c") },
            { h.type("/invite", "#c") },
        )) {
            h.pastTheSoundGap()
            h.clearSounds()
            go()
            h.waitFor { h.played(AppSound.COMMAND_FAILED) }
        }
    }

    @Test
    fun copyingSoundsWhileHeidrunIsOpen() {
        val h = allOn()
        h.join("#c")
        h.look("#c")
        h.clearSounds()
        val clipboard = h.ctx.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("", "hello"))
        h.waitFor { h.played(AppSound.COPIED) }
        h.pastTheSoundGap()
        h.clearSounds()
        // Another app's, even with sounds in the background on.
        h.vm.updateSettings { copy(appSoundsInBackground = true, keepAliveInBackground = true) }
        KeepAliveService.isRunning = true
        try {
            AppVisibility.isForeground = false
            clipboard.setPrimaryClip(ClipData.newPlainText("", "from another app"))
            h.pastTheSoundGap()
            assertFalse(h.played(AppSound.COPIED))
        } finally {
            KeepAliveService.isRunning = false
        }
    }

    @Test
    fun theEndOfTheMessagesSounds() {
        val h = allOn()
        h.join("#c")
        h.look("#c")
        h.clearSounds()
        h.vm.reviewEdge("No newer messages")
        assertEquals(setOf(AppSound.EDGE), h.heard())
    }
}
