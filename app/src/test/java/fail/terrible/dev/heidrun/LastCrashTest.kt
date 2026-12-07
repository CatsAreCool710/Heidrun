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
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The last crash, kept for the debug report. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LastCrashTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val before = Thread.getDefaultUncaughtExceptionHandler()
    @After fun putBack() = Thread.setDefaultUncaughtExceptionHandler(before)

    @Test
    fun aCrashIsKeptAndWithNoOtherHandlerOnlyItsThreadEnds() {
        // As on a plain Java machine, with no handler of Android's to pass the crash to.
        Thread.setDefaultUncaughtExceptionHandler(null)
        LastCrash.forget(ctx)
        LastCrash.install(ctx)
        val t = Thread({ throw IllegalStateException("boom") }, "crasher")
        t.start()
        t.join(5_000)
        // Still here, so the process wasn't ended, and the crash was kept.
        val kept = LastCrash.read(ctx).orEmpty()
        assertTrue(kept, "Thread: crasher" in kept && "boom" in kept)
    }
}
