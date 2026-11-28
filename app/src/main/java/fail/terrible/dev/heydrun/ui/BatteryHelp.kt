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

package fail.terrible.dev.heydrun.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Asks Android to let Heydrun run unrestricted in the background: the system's own "Let app
 * always run in the background?" prompt. Some phones don't offer it, so those get the battery
 * optimisation list instead, to find Heydrun there.
 */
@SuppressLint("BatteryLife") // A chat app holding a connection open: a use Play allows.
internal fun requestUnrestrictedBattery(ctx: Context) {
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
        .setData(Uri.parse("package:${ctx.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val started = runCatching { ctx.startActivity(direct) }.isSuccess
    if (!started) {
        ctx.startActivityOrToast(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** Makers dontkillmyapp.com has a page for, by the name Android reports. */
private val DONT_KILL_MY_APP_VENDORS = setOf(
    "samsung", "oneplus", "xiaomi", "huawei", "honor", "oppo", "vivo", "realme", "asus",
    "sony", "nokia", "motorola", "google", "lenovo", "meizu", "wiko", "htc", "blackview",
    "unihertz", "tecno", "infinix",
)

/**
 * dontkillmyapp.com's page for this phone's maker, which explains the extra battery settings
 * some makers add beyond Android's, or its home page for others. The site's content is CC-BY;
 * it is linked and credited by name, not copied.
 */
internal fun dontKillMyAppUrl(): String {
    val maker = Build.MANUFACTURER.orEmpty().lowercase().trim()
    val vendor = when (maker) {
        "redmi", "poco" -> "xiaomi"
        else -> maker
    }
    return if (vendor in DONT_KILL_MY_APP_VENDORS) "https://dontkillmyapp.com/$vendor" else "https://dontkillmyapp.com/"
}
