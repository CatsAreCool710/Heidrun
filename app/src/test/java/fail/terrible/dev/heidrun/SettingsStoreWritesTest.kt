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

import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The settings store is written from a background thread, whoever asks. A write asked for on the
 * main thread once had DataStore's writer wait for the main thread while holding the store; when
 * a test ended with one mid-way, its main thread stopped and every later write in that process
 * waited for good, failing every test after it. The tests run in order: the first leaves a write
 * from the main thread as a test ends, and the second writes after it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SettingsStoreWritesTest {
    private fun repo() = SettingsRepository(ApplicationProvider.getApplicationContext())

    /** Only sets up the next test, which checks: nothing here to assert. */
    @Test
    fun a_aWriteFromTheMainThreadIsLeftAsTheTestEnds() {
        CoroutineScope(Dispatchers.Main.immediate).launch { repo().setLastNetworkId("left") }
        // Time for the write to get as far as it can without the main thread running.
        Thread.sleep(500)
    }

    @Test
    fun b_theNextWriteStillFinishes() {
        val done = AtomicBoolean(false)
        val t = kotlin.concurrent.thread(isDaemon = true) {
            runCatching { runBlocking { withTimeout(10_000) { repo().setLastNetworkId("next") } } }
                .onSuccess { done.set(true) }
        }
        t.join(15_000)
        assertTrue("the write after it never finished", done.get())
    }
}
