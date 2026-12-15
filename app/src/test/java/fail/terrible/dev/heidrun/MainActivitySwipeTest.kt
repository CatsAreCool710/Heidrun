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

import android.app.ActivityManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAppTask

/**
 * Swiping Heidrun away from Recents. Android finishes its window, and the task has gone from
 * Recents by then; with no keep-alive service running, the window is the only part told. With
 * Keep the connection alive off, Heidrun ends as Exit does; with it on, the connection stays.
 * Robolectric can't end the process, so the view model is asked whether it's ending.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivitySwipeTest {
    private fun appWith(keepAlive: Boolean): IrcViewModel {
        FakeAndroidKeyStore.install()
        val vm = ApplicationProvider.getApplicationContext<HeidrunApp>().ircViewModel
        val deadline = System.currentTimeMillis() + TEST_TIMEOUT_MS
        while (!vm.state.value.settingsLoaded) {
            check(System.currentTimeMillis() < deadline) { "settings never read" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        vm.updateSettings { copy(keepAliveInBackground = keepAlive) }
        shadowOf(Looper.getMainLooper()).idle()
        return vm
    }

    /** The window finished, as Android does when the task is swiped away or Back closes it. */
    private fun finishWindow(inRecentsStill: Boolean) {
        val window = Robolectric.buildActivity(MainActivity::class.java).setup()
        if (inRecentsStill) {
            val task = ShadowAppTask.newInstance()
            Shadow.extract<ShadowAppTask>(task).setTaskInfo(
                ActivityManager.RecentTaskInfo().apply {
                    // TaskInfo.taskId is Android 10's; before it the task's number is id.
                    if (android.os.Build.VERSION.SDK_INT >= 29) taskId = window.get().taskId
                    else @Suppress("DEPRECATION") run { id = window.get().taskId }
                }
            )
            val am = ApplicationProvider.getApplicationContext<HeidrunApp>().getSystemService(ActivityManager::class.java)
            shadowOf(am).setAppTasks(listOf(task))
        }
        window.get().finish()
        window.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun swipedAwayWithoutKeepAliveHeidrunEnds() {
        val vm = appWith(keepAlive = false)
        finishWindow(inRecentsStill = false)
        assertTrue(vm.exiting.get())
    }

    @Test
    fun swipedAwayWithKeepAliveTheConnectionStays() {
        val vm = appWith(keepAlive = true)
        finishWindow(inRecentsStill = false)
        assertFalse(vm.exiting.get())
    }

    @Test
    fun closedWithBackHeidrunIsLeftAsItIs() {
        // Back on Android 11 and older finishes the window too, but the task stays in Recents.
        val vm = appWith(keepAlive = false)
        finishWindow(inRecentsStill = true)
        assertFalse(vm.exiting.get())
    }

    @Test
    @Config(sdk = [28])
    fun closedWithBackOnAndroid9HeidrunIsLeftAsItIs() {
        // Android 9 has no TaskInfo.taskId, so the task in Recents is found by its id.
        val vm = appWith(keepAlive = false)
        finishWindow(inRecentsStill = true)
        assertFalse(vm.exiting.get())
    }
}
