/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Reads each /sysinfo detail on a real phone with Heydrun's own permissions, so one Android
 * refuses shows as missing rather than crashing. What each gave is logged under "SysinfoOnPhone".
 */
@RunWith(AndroidJUnit4::class)
class SysinfoOnPhoneTest {
    @Test
    fun everyDetailReadsWithoutAPermission() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val details = linkedMapOf<String, () -> Any?>(
            "swap" to { swapTotalBytes() },
            "removable" to { ctx.removableStorage() },
            "vulkan" to { ctx.vulkanVersion() },
            "headroom" to { ctx.thermalHeadroom() },
            "refresh" to { ctx.refreshRange() },
            "hdr" to { ctx.hdrKinds() },
            "wide" to { ctx.wideColour() },
            "brightness" to { ctx.brightness() },
            "audio" to { ctx.audioFeatures() },
            "software" to { ctx.moreSoftware() },
            "carrier" to { ctx.carrierMore() },
            "drm" to { widevineInfo() },
            "codecs" to { videoCodecs() },
            "charging" to { ctx.chargingInfo() },
            "state" to { ctx.phoneState() },
            "region" to { ctx.regionInfo() },
            "inputs" to { ctx.otherInputs() },
            "security" to { ctx.securityInfo() },
            "dns" to { ctx.dnsInfo() },
        )
        for ((name, read) in details) Log.i("SysinfoOnPhone", "$name = ${read()}")
    }
}
