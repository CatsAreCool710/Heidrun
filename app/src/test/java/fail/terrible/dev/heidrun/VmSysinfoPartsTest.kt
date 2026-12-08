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
import android.content.Intent
import android.os.BatteryManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** What /sysinfo's parts say, from the phone as Android tells it. */
class VmSysinfoPartsTest : VmTest() {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val zone = java.util.TimeZone.getDefault()
    @After fun zoneBack() = java.util.TimeZone.setDefault(zone)

    private fun battery(vararg extras: Pair<String, Any>) {
        val i = Intent(Intent.ACTION_BATTERY_CHANGED)
        for ((k, v) in extras) when (v) {
            is Int -> i.putExtra(k, v)
            is String -> i.putExtra(k, v)
        }
        @Suppress("DEPRECATION") ctx.sendStickyBroadcast(i)
    }

    @Test
    fun performanceClassesAreNamedForTheirAndroid() {
        assertEquals("11", performanceClassName(30))
        assertEquals("12", performanceClassName(31))
        assertEquals("12", performanceClassName(32))
        assertEquals("13", performanceClassName(33))
        assertEquals("15", performanceClassName(35))
        assertNull(performanceClassName(0))
    }

    @Test
    fun brightnessAsSetAndWhetherItAdjusts() {
        val cr = ctx.contentResolver
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        assertEquals("brightness 50%", ctx.brightness())
        // The lowest setting isn't read as off.
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, 1)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
        assertEquals("brightness 1%, adaptive brightness", ctx.brightness())
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, 255)
        assertEquals("brightness 100%, adaptive brightness", ctx.brightness())
    }

    @Test
    fun chargingFromWhatAndHowFast() {
        battery(BatteryManager.EXTRA_PLUGGED to 0, BatteryManager.EXTRA_VOLTAGE to 3850)
        assertEquals("not charging, 3.85 V", ctx.chargingInfo())
        battery(BatteryManager.EXTRA_PLUGGED to BatteryManager.BATTERY_PLUGGED_USB, BatteryManager.EXTRA_VOLTAGE to 5000)
        // Microamps, negative on some phones: its size is what counts.
        shadowOf(ctx.getSystemService(BatteryManager::class.java)).setIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW, -1_500_000)
        assertTrue(ctx.chargingInfo()!!, ctx.chargingInfo()!!.startsWith("from USB, 5.00 V, 7.5 W"))
        battery(BatteryManager.EXTRA_PLUGGED to BatteryManager.BATTERY_PLUGGED_WIRELESS)
        assertTrue(ctx.chargingInfo()!!, ctx.chargingInfo()!!.startsWith("from wireless"))
    }

    @Test
    fun batteryHealthInEitherUnit() {
        val h = app { copy(sysinfoEnabled = true) }
        battery(BatteryManager.EXTRA_HEALTH to BatteryManager.BATTERY_HEALTH_GOOD, BatteryManager.EXTRA_TEMPERATURE to 315,
            BatteryManager.EXTRA_TECHNOLOGY to "Li-ion")
        assertTrue(h.vm.sysinfoValue("batteryhealth")!!, h.vm.sysinfoValue("batteryhealth")!!.startsWith("good, 31.5°C, Li-ion"))
        h.vm.updateSettings { copy(sysinfoFahrenheit = true) }
        h.waitFor { h.vm.state.value.settings.sysinfoFahrenheit }
        assertTrue(h.vm.sysinfoValue("batteryhealth")!!.startsWith("good, 88.7°F"))
    }

    @Test
    fun theSettingsThePhoneIsIn() {
        val cr = ctx.contentResolver
        Settings.Global.putInt(cr, Settings.Global.AIRPLANE_MODE_ON, 1)
        Settings.Global.putInt(cr, Settings.Global.AUTO_TIME, 0)
        ctx.getSystemService(android.media.AudioManager::class.java).ringerMode = android.media.AudioManager.RINGER_MODE_VIBRATE
        val state = ctx.phoneState()!!
        for (said in listOf("airplane mode on", "vibrate", "automatic time off")) assertTrue(state, said in state)
        Settings.Global.putInt(cr, Settings.Global.AIRPLANE_MODE_ON, 0)
        assertTrue(ctx.phoneState()!!.contains("airplane mode off"))
    }

    @Test
    fun howThePhoneIsSecured() {
        shadowOf(ctx.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(false)
        assertTrue(ctx.securityInfo()!!.startsWith("no screen lock"))
        shadowOf(ctx.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(true)
        shadowOf(ctx.getSystemService(android.app.admin.DevicePolicyManager::class.java))
            .setStorageEncryptionStatus(android.app.admin.DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER)
        shadowOf(ctx.packageManager).setSystemFeature(android.content.pm.PackageManager.FEATURE_STRONGBOX_KEYSTORE, true)
        assertEquals("screen lock set, encrypted, StrongBox", ctx.securityInfo())
    }

    @Test
    fun theClockAndNothingElseAttached() {
        Settings.System.putString(ctx.contentResolver, Settings.System.TIME_12_24, "24")
        assertTrue(ctx.regionInfo()!!, "; 24-hour clock" in ctx.regionInfo()!!)
        Settings.System.putString(ctx.contentResolver, Settings.System.TIME_12_24, "12")
        assertTrue("; 12-hour clock" in ctx.regionInfo()!!)
        assertEquals("none", ctx.otherInputs())
    }

    /** The language tells where you may be from: only region, a part that reveals more, says it. */
    @Test
    fun theLanguageIsInRegionNotSoftware() {
        val h = app()
        val software = h.vm.sysinfoValue("software")!!
        assertFalse(software, java.util.Locale.getDefault().toLanguageTag() in software)
        val language = java.util.Locale.getDefault().getDisplayName(java.util.Locale.ENGLISH)
        assertTrue(ctx.regionInfo()!!, ctx.regionInfo()!!.startsWith(language))
        assertTrue(SYSINFO_PART_LIST.single { it.key == "region" }.revealing)
    }

    @Test
    fun theCarrierWhereItsFromAndRoaming() {
        val h = app { copy(sysinfoEnabled = true) }
        val tm = shadowOf(ctx.getSystemService(android.telephony.TelephonyManager::class.java))
        tm.setNetworkOperatorName("Example Mobile")
        tm.setSimCountryIso("gb")
        tm.setNetworkCountryIso("fr")
        tm.setIsNetworkRoaming(true)
        assertTrue(h.vm.sysinfoValue("carrier")!!, h.vm.sysinfoValue("carrier")!!.startsWith("Example Mobile, SIM GB, network FR, roaming"))
    }

    @Test
    fun theTimeZoneTheNameAndTheRestarts() {
        val h = app { copy(sysinfoEnabled = true) }
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Kolkata"))
        assertEquals("Time zone: Asia/Kolkata (UTC+05:30)", h.vm.sysInfoPart("timezone"))
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
        assertEquals("UTC (UTC+00:00)", h.vm.sysinfoValue("timezone"))

        Settings.Global.putString(ctx.contentResolver, Settings.Global.DEVICE_NAME, "Alice's phone")
        assertEquals("Device name: Alice's phone", h.vm.sysInfoPart("devicename"))
        Settings.Global.putInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, 0)
        assertNull(h.vm.sysInfoPart("restarts"))
        Settings.Global.putInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, 42)
        assertEquals("Times started: 42", h.vm.sysInfoPart("restarts"))
    }

    @Test
    fun batterySaverAndHeidrunsOwnCounts() {
        val h = app { copy(sysinfoEnabled = true) }
        shadowOf(ctx.getSystemService(android.os.PowerManager::class.java)).setIsPowerSaveMode(true)
        assertTrue(h.vm.sysinfoValue("power")!!.startsWith("battery saver on"))
        h.join("#c")
        val heidrun = h.vm.sysinfoValue("heidrun")!!
        assertTrue(heidrun, heidrun.endsWith("on 1 network, 1 channel"))
        assertTrue(h.vm.sysinfoValue("sleep")!!.startsWith("awake "))
        assertNull(h.vm.sysInfoPart("no such part"))
    }

    @Test
    fun memorySaysWhenItsLow() {
        val h = app { copy(sysinfoEnabled = true) }
        val mi = android.app.ActivityManager.MemoryInfo().apply { totalMem = 8L shl 30; availMem = 1L shl 28; lowMemory = true }
        shadowOf(ctx.getSystemService(android.app.ActivityManager::class.java)).setMemoryInfo(mi)
        assertTrue(h.vm.sysInfoPart("memory")!!, h.vm.sysInfoPart("memory")!!.endsWith(", low on memory"))
        mi.lowMemory = false
        shadowOf(ctx.getSystemService(android.app.ActivityManager::class.java)).setMemoryInfo(mi)
        assertFalse(h.vm.sysInfoPart("memory")!!.contains("low on memory"))
    }

    @Test
    fun whatHeidrunItselfIsUsing() {
        val h = app { copy(sysinfoEnabled = true) }
        val use = h.vm.sysInfoPart("heidrunuse")!!
        assertTrue(use, Regex("""Heidrun is using: .+ memory, .+ CPU time, .+ of logs, \d+ scripts?""").matches(use))
    }

    @Test
    fun eachVolumeAsAPercentage() {
        val h = app { copy(sysinfoEnabled = true, sysinfoDecimals = 0) }
        val am = ctx.getSystemService(android.media.AudioManager::class.java)
        shadowOf(am).setStreamMaxVolume(10)
        am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 5, 0)
        am.setStreamVolume(android.media.AudioManager.STREAM_RING, 10, 0)
        am.setStreamVolume(android.media.AudioManager.STREAM_NOTIFICATION, 0, 0)
        am.setStreamVolume(android.media.AudioManager.STREAM_ACCESSIBILITY, 8, 0)
        assertEquals("Volume: media 50%, ring 100%, notifications 0%, accessibility 80%", h.vm.sysInfoPart("volumes"))
    }

    @Test
    fun theServerItsSentOnAndItsLag() {
        val h = app(welcome = listOf(":srv 001 me :Welcome", ":srv 004 me srv.example solanum-1.0 iow ov", ":srv 376 me :End of MOTD")) { copy(sysinfoEnabled = true) }
        h.vm.openBuffer(h.vm.bufKey(h.netId, "*server*"))
        h.vm.handleEvent(h.netId, IrcEvent.LagUpdated(120))
        // Read from the welcome on the connection's own thread.
        h.waitFor { h.vm.runtimes[h.netId]?.client?.serverVersion != null }
        assertEquals("Server: srv.example solanum-1.0, lag 120 ms", h.vm.sysInfoPart("ircserver"))
        // Not where there's no network.
        h.suspending { h.vm.disconnectNetwork(h.netId).join() }
        assertNull(h.vm.sysInfoPart("ircserver"))
    }
}
