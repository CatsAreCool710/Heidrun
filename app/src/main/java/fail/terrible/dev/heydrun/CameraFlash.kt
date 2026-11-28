/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import kotlinx.coroutines.delay

/**
 * Blinks the camera light twice, like the phone's own flash notifications, for a mention seen
 * without hearing it. Uses the torch, which needs no camera permission; does nothing on a phone
 * without a light, or while another app has the camera.
 */
internal suspend fun blinkCameraLight(context: Context) {
    val cm = context.getSystemService(CameraManager::class.java) ?: return
    val id = runCatching {
        cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
    }.getOrNull() ?: return
    try {
        repeat(2) {
            cm.setTorchMode(id, true)
            delay(150)
            cm.setTorchMode(id, false)
            delay(150)
        }
    } catch (_: Exception) {
        runCatching { cm.setTorchMode(id, false) }
    }
}
