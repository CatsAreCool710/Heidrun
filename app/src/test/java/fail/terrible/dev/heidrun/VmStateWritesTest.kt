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

import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Each change to the whole state is made as an update of the state as it is, so a change made
 * meanwhile, on another thread or by what the change itself calls, is kept.
 */
class VmStateWritesTest : VmTest() {
    /**
     * Runs [action] [times] times while another thread keeps changing the state, as a restore
     * does when it's done; the changes of that thread put back.
     */
    private fun VmHarness.lostWhile(times: Int = 300, action: (Int) -> Unit): Int {
        val stop = AtomicBoolean(false)
        val lost = AtomicInteger()
        val other = thread {
            var i = 0
            while (!stop.get()) {
                i++
                vm._state.update { it.copy(backupMessage = "$i") }
                if ((vm._state.value.backupMessage?.toIntOrNull() ?: 0) < i) lost.incrementAndGet()
            }
        }
        try {
            repeat(times) { action(it) }
        } finally {
            stop.set(true)
            other.join()
        }
        return lost.get()
    }

    /** In #c with bob, both in its nick list. */
    private fun VmHarness.withBob() {
        join("#c", "me", "bob")
        hear(":srv 366 me #c :End of /NAMES list")
        waitFor { vm.state.value.nicklists[vm.bufKey(netId, "#c")]?.any { "bob" in it } == true }
    }

    private fun VmHarness.awayNicks() = vm.state.value.connections[netId]?.awayNicks.orEmpty()

    @Test
    fun choosingANetwork() {
        val h = app()
        assertEquals(0, h.lostWhile { h.vm.setActiveNetwork(h.netId) })
    }

    @Test
    fun correctingTheConnectionOnReturning() {
        val h = app()
        assertEquals(0, h.lostWhile {
            // Shown as down while it's up, which returning to the app corrects.
            h.vm._state.update { st -> st.copy(connections = st.connections + (h.netId to st.connections.getValue(h.netId).copy(connected = false))) }
            h.vm.resyncConnectionsOnResume()
        })
    }

    @Test
    fun mergingBuffersThatDifferOnlyInCase() {
        val h = app()
        assertEquals(0, h.lostWhile { i ->
            val keep = h.vm.bufKey(h.netId, "#Dup$i")
            val drop = h.vm.bufKey(h.netId, "#dup$i")
            h.vm.ensureBuffer(keep)
            h.vm.ensureBuffer(drop)
            h.vm.mergeDuplicateBuffers(keep, listOf(drop))
        })
    }

    @Test
    fun startingABanList() {
        val h = app()
        assertEquals(0, h.lostWhile { h.vm.startBanList(h.netId, "#c") })
    }

    @Test
    fun joinsAndParts() {
        val h = app()
        h.withBob()
        assertEquals(0, h.lostWhile(150) { i -> h.hear(if (i % 2 == 0) ":bob!b@h PART #c" else ":bob!b@h JOIN #c") })
    }

    @Test
    fun kicks() {
        val h = app()
        h.withBob()
        assertEquals(0, h.lostWhile(150) { i -> h.hear(if (i % 2 == 0) ":me!u@h KICK #c bob :out" else ":bob!b@h JOIN #c") })
    }

    @Test
    fun nickChanges() {
        val h = app()
        h.withBob()
        assertEquals(0, h.lostWhile(150) { i -> h.hear(if (i % 2 == 0) ":bob!b@h NICK bobby" else ":bobby!b@h NICK bob") })
    }

    @Test
    fun channelRenames() {
        val h = app(profile = { copy(caps = caps.copy(channelRename = true)) })
        h.withBob()
        assertEquals(0, h.lostWhile(150) { i -> h.hear(if (i % 2 == 0) ":srv RENAME #c #d :moved" else ":srv RENAME #d #c :back") })
    }

    @Test
    fun modeChanges() {
        val h = app()
        h.withBob()
        assertEquals(0, h.lostWhile(150) { i -> h.hear(if (i % 2 == 0) ":srv MODE #c +o bob" else ":srv MODE #c -o bob") })
    }

    @Test
    fun someoneAwayWhoLeavesTheLastChannelYouShareIsNoLongerAway() {
        val h = app(caps = "echo-message away-notify")
        h.withBob()
        h.hear(":bob!b@h AWAY :lunch")
        h.waitFor { "bob" in h.awayNicks() }
        h.hear(":bob!b@h PART #c")
        h.waitFor { "bob" !in h.awayNicks() }
    }

    @Test
    fun someoneAwayKickedFromTheLastChannelYouShareIsNoLongerAway() {
        val h = app(caps = "echo-message away-notify")
        h.withBob()
        h.hear(":bob!b@h AWAY :lunch")
        h.waitFor { "bob" in h.awayNicks() }
        h.hear(":me!u@h KICK #c bob :out")
        h.waitFor { "bob" !in h.awayNicks() }
    }
}
