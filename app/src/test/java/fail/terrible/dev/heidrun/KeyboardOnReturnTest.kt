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

import android.content.ComponentName
import android.view.WindowManager.LayoutParams
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Coming back to the app leaves the keyboard as it was. With Android's default, a focused message
 * box had the keyboard opened again every time the app came back, even after it closed itself, as
 * the braille keyboard does on sending.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeyboardOnReturnTest {
    private fun softInputMode(activity: Class<*>): Int {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        return ctx.packageManager.getActivityInfo(ComponentName(ctx, activity), 0).softInputMode
    }

    @Test
    fun theAppLeavesTheKeyboardAsItWas() {
        val mode = softInputMode(MainActivity::class.java)
        assertEquals(LayoutParams.SOFT_INPUT_STATE_UNCHANGED, mode and LayoutParams.SOFT_INPUT_MASK_STATE)
        assertEquals(LayoutParams.SOFT_INPUT_ADJUST_RESIZE, mode and LayoutParams.SOFT_INPUT_MASK_ADJUST)
    }

    @Test
    fun aBubbleLeavesTheKeyboardAsItWas() {
        val mode = softInputMode(BubbleActivity::class.java)
        assertEquals(LayoutParams.SOFT_INPUT_STATE_UNCHANGED, mode and LayoutParams.SOFT_INPUT_MASK_STATE)
        assertEquals(LayoutParams.SOFT_INPUT_ADJUST_RESIZE, mode and LayoutParams.SOFT_INPUT_MASK_ADJUST)
    }
}
