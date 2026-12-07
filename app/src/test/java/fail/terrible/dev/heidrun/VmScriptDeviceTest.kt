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

import android.os.VibratorManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** What scripts can read of the phone, $screen.*, and its vibrating for them. */
class VmScriptDeviceTest : VmTest() {
    @Test
    fun theScreenIsReadAsItIsNow() {
        val h = app()
        RuntimeEnvironment.setQualifiers("w640dp-h360dp-land")
        assertEquals("1", h.vm.scriptScreenInfo("landscape"))
        assertEquals("640", h.vm.scriptScreenInfo("width"))
        assertEquals("360", h.vm.scriptScreenInfo("height"))
        assertEquals("0", h.vm.scriptScreenInfo("tv"))
        RuntimeEnvironment.setQualifiers("w360dp-h640dp-port")
        assertEquals("0", h.vm.scriptScreenInfo("landscape"))
        assertEquals("360", h.vm.scriptScreenInfo("width"))
        RuntimeEnvironment.setQualifiers("television")
        assertEquals("1", h.vm.scriptScreenInfo("tv"))

        assertEquals("0", h.vm.scriptScreenInfo("reader"))
        shadowOf(h.ctx.getSystemService(AccessibilityManager::class.java)).setTouchExplorationEnabled(true)
        assertEquals("1", h.vm.scriptScreenInfo("reader"))

        assertEquals("1", h.vm.scriptScreenInfo("motion"))
        // Remove animations.
        Settings.Global.putFloat(h.ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertEquals("0", h.vm.scriptScreenInfo("motion"))

        assertEquals("", h.vm.scriptScreenInfo("colour"))
    }

    private fun VmHarness.vibration() =
        shadowOf(ctx.getSystemService(VibratorManager::class.java).defaultVibrator).vibrationAttributesFromLastVibration

    @Test
    fun aScriptVibratesOnlyWithVibrationOnAndHeidrunInFront() {
        val h = app()
        h.vm.scriptVibrate("mention")
        assertNull(h.vibration())

        h.suspending { h.repo.updateSettings { it.copy(appHapticsEnabled = true) } }
        h.waitFor { h.vm.state.value.settings.appHapticsEnabled }
        h.background()
        h.vm.scriptVibrate("mention")
        assertNull(h.vibration())

        AppVisibility.isForeground = true
        AppVisibility.isActivityStarted = true
        h.vm.scriptVibrate("mention")
        assertNotNull(h.vibration())
    }
}
