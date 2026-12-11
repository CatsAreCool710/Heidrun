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

import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pings of every connection go out together, so they wake the radio once rather than once each. */
class IrcPingBeatTest {
    private val harnesses = mutableListOf<IrcTestHarness>()

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    private fun nowMs() = System.nanoTime() / 1_000_000

    @Test
    fun connectionsMadeAtAnyTimePingOnTheSameBeat() {
        val beat = 1_000L
        fun connect() = IrcTestHarness("echo-message", setup = { it.pingIntervalForTestMs = beat }).also { synchronized(harnesses) { harnesses += it } }
        // When each ping was answered, from the lag it gives; the server answers at once.
        val heard = java.util.concurrent.ConcurrentHashMap<IrcTestHarness, MutableList<Long>>()
        val watching = java.util.concurrent.atomic.AtomicBoolean(true)
        val watcher = Thread {
            while (watching.get()) {
                for (h in synchronized(harnesses) { harnesses.toList() }) {
                    val times = heard.getOrPut(h) { java.util.Collections.synchronizedList(mutableListOf()) }
                    val n = h.events.count { it is IrcEvent.LagUpdated }
                    while (times.size < n) times += nowMs()
                }
                Thread.sleep(2)
            }
        }.apply { isDaemon = true; start() }
        try {
            // Each is made half a beat after a beat, so on their own their pings would come half
            // a beat or more off it; on the beat, they come just after it.
            fun atHalfBeat() { while (Math.floorMod(nowMs(), beat) !in 500L..510L) Thread.sleep(1) }
            atHalfBeat()
            val a = connect()
            atHalfBeat()
            val b = connect()
            val deadline = System.currentTimeMillis() + TEST_TIMEOUT_MS
            while (heard[a].orEmpty().size < 3 || heard[b].orEmpty().size < 3) {
                check(System.currentTimeMillis() < deadline) { "timed out waiting for pings" }
                Thread.sleep(10)
            }
            val fromA = heard.getValue(a).toList()
            val fromB = heard.getValue(b).toList()
            for (t in fromA + fromB) {
                assertTrue("pings $fromA and $fromB", Math.floorMod(t, beat) < 200)
            }
        } finally {
            watching.set(false)
            watcher.join()
        }
    }
}
