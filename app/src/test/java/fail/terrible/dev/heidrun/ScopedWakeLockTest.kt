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

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference

/**
 * The wake lock held while a network connects. When it connects again, the new connection takes
 * a new lock and lets go of the old one, while the old connection, ending on another thread,
 * lets go of the same lock: neither may throw, as Android does for a lock released twice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScopedWakeLockTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun reconnectingWhileTheOldConnectionEndsThrowsNothing() {
        val thrown = AtomicReference<Throwable>()
        repeat(2_000) {
            val old = KeepAliveService.acquireScopedWakeLock(ctx, "net")
            val go = CountDownLatch(1)
            // The old connection ending, releasing its own lock.
            val ending = Thread {
                go.await()
                runCatching { KeepAliveService.releaseScopedWakeLock("net", old) }.onFailure { thrown.compareAndSet(null, it) }
            }
            ending.start()
            go.countDown()
            // The new connection starting, letting go of the old lock it finds.
            val new = runCatching { KeepAliveService.acquireScopedWakeLock(ctx, "net") }
                .onFailure { thrown.compareAndSet(null, it) }.getOrNull()
            ending.join()
            new?.let { KeepAliveService.releaseScopedWakeLock("net", it) }
        }
        assertEquals(null, thrown.get())
    }
}
