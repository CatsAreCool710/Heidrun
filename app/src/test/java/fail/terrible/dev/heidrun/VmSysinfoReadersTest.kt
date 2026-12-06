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
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowBuild
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.net.InetAddress

/**
 * What /sysinfo's parts and the phone's variables read, the ones that tell most about you
 * first: the screen reader, accessibility tools, automation apps and how you're online.
 */
class VmSysinfoReadersTest : VmTest() {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    /** The accessibility services on, as Android's setting of them lists them. */
    private fun servicesOn(vararg services: String) =
        Settings.Secure.putString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, services.joinToString(":"))

    @Test
    fun theScreenReaderOnByItsName() {
        val h = app()
        servicesOn("com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService")
        assertEquals("TalkBack", h.vm.sysinfoValue("screenreader"))
        servicesOn("com.nirenr.talkman/com.nirenr.talkman.TalkManAccessibilityService")
        assertEquals("Jieshuo", h.vm.sysinfoValue("screenreader"))
        assertEquals("Jieshuo", h.vm.deviceVar("screenreader"))
    }

    @Test
    fun withNoScreenReaderOnItSaysNone() {
        val h = app()
        servicesOn("net.dinglisch.android.taskerm/net.dinglisch.android.taskerm.MyAccessibilityService")
        shadowOf(ctx.getSystemService(android.view.accessibility.AccessibilityManager::class.java)).setTouchExplorationEnabled(false)
        assertEquals("none", h.vm.sysinfoValue("screenreader"))
        // Touch exploration on means one is, whichever it is.
        shadowOf(ctx.getSystemService(android.view.accessibility.AccessibilityManager::class.java)).setTouchExplorationEnabled(true)
        assertEquals("a screen reader", h.vm.sysinfoValue("screenreader"))
    }

    @Test
    fun automationAppsAndOtherServicesApart() {
        val h = app()
        servicesOn(
            "net.dinglisch.android.taskerm/net.dinglisch.android.taskerm.MyAccessibilityService",
            "com.joaomgcd.autoinput/com.joaomgcd.autoinput.service.ServiceAccessibility",
            "com.example.helper/com.example.helper.Service",
            "com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService",
        )
        assertEquals("Tasker, com.joaomgcd.autoinput", h.vm.sysinfoValue("automation"))
        assertEquals("com.example.helper", h.vm.sysinfoValue("services"))
        servicesOn()
        assertEquals("none", h.vm.sysinfoValue("automation"))
        assertEquals("none", h.vm.sysinfoValue("services"))
    }

    @Test
    fun accessibilityFeaturesOnAreNamed() {
        val h = app()
        servicesOn()
        assertEquals("none", h.vm.sysinfoValue("accessibility"))
        val cr = ctx.contentResolver
        Settings.Secure.putInt(cr, "accessibility_display_magnification_enabled", 1)
        Settings.Secure.putInt(cr, "accessibility_captioning_enabled", 1)
        Settings.Global.putFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertEquals("magnification, captions, animations off", h.vm.sysinfoValue("accessibility"))
    }

    // How you're online.

    private fun online(vararg transports: Int, bandwidth: Pair<Int, Int>? = null, metered: Boolean = false) {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = ShadowNetworkCapabilities.newInstance()
        for (t in transports) shadowOf(caps).addTransportType(t)
        shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!metered) shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        bandwidth?.let { (down, up) ->
            shadowOf(caps).setLinkDownstreamBandwidthKbps(down)
            shadowOf(caps).setLinkUpstreamBandwidthKbps(up)
        }
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
    }

    @Test
    fun howYoureOnlineAndThroughWhat() {
        val h = app()
        online(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_VPN)
        assertEquals("Wi-Fi, through a VPN", h.vm.sysinfoValue("network"))
        online(NetworkCapabilities.TRANSPORT_CELLULAR, bandwidth = 50_000 to 10_000, metered = true)
        assertEquals("mobile data", h.vm.sysinfoValue("network"))
        assertEquals("metered, 50 Mbps down, 10 Mbps up", h.vm.sysinfoValue("netdetail"))
        // A VPN alone is just that.
        online(NetworkCapabilities.TRANSPORT_VPN)
        assertEquals("VPN", h.vm.sysinfoValue("network"))
        assertEquals("not metered", h.vm.sysinfoValue("netdetail"))
    }

    @Test
    fun privateAddressesAreThoseOnlyYourOwnNetworkReaches() {
        fun private(a: String) = isPrivateAddress(InetAddress.getByName(a))
        for (a in listOf("192.168.1.2", "10.0.0.1", "172.16.5.4", "169.254.1.1", "127.0.0.1", "100.64.0.1", "100.127.255.254",
                "fe80::1", "fd12:3456::1", "fc00::1", "::1")) {
            assertTrue(a, private(a))
        }
        // Just outside the carrier's shared range, and public addresses.
        for (a in listOf("100.63.255.255", "100.128.0.1", "8.8.8.8", "2001:db8::1", "2a00:1450::1")) {
            assertFalse(a, private(a))
        }
    }

    // The phone.

    @Test
    fun basebandOnceForEachVersion() {
        val h = app()
        ShadowBuild.setRadioVersion("G998BXXU1, G998BXXU1 ,")
        assertEquals("G998BXXU1", h.vm.sysinfoValue("baseband"))
        ShadowBuild.setRadioVersion("A1,B2")
        assertEquals("A1, B2", h.vm.sysinfoValue("baseband"))
    }

    @Test
    fun hardwareFeaturesTheRestartsAndTheBattery() {
        val h = app()
        shadowOf(ctx.packageManager).setSystemFeature(android.content.pm.PackageManager.FEATURE_NFC, true)
        shadowOf(ctx.packageManager).setSystemFeature(android.content.pm.PackageManager.FEATURE_UWB, true)
        val features = h.vm.sysinfoValue("features")!!
        assertTrue(features, features.startsWith("NFC") && "UWB" in features)

        Settings.Global.putInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, 7)
        assertEquals("7", h.vm.sysinfoValue("restarts"))
        Settings.Global.putInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, 0)
        assertEquals(null, h.vm.sysinfoValue("restarts"))

        val bm = shadowOf(ctx.getSystemService(BatteryManager::class.java))
        bm.setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 80)
        bm.setIsCharging(true)
        assertEquals("80%, charging", h.vm.deviceVar("battery"))
        bm.setIsCharging(false)
        assertEquals("80%", h.vm.deviceVar("battery"))
        // A level Android doesn't know isn't given.
        bm.setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, -1)
        assertEquals(null, h.vm.deviceVar("battery"))
    }

    @Test
    fun howHotThePhoneIs() {
        val h = app()
        val pm = shadowOf(ctx.getSystemService(android.os.PowerManager::class.java))
        pm.setIsPowerSaveMode(false)
        for ((status, said) in listOf(
            android.os.PowerManager.THERMAL_STATUS_MODERATE to "running hot",
            android.os.PowerManager.THERMAL_STATUS_CRITICAL to "overheating",
            android.os.PowerManager.THERMAL_STATUS_SHUTDOWN to "about to shut down from heat",
        )) {
            pm.setCurrentThermalStatus(status)
            val power = h.vm.sysinfoValue("power")!!
            assertTrue(power, power.startsWith("battery saver off, $said"))
        }
    }

    @Test
    fun thePhonesVariables() {
        val h = app()
        ShadowBuild.setManufacturer("Samsung")
        ShadowBuild.setModel("SM-F776U1")
        assertEquals("Samsung", h.vm.deviceVar("manufacturer"))
        assertEquals("SM-F776U1", h.vm.deviceVar("model"))
        assertEquals(android.os.Build.VERSION.SDK_INT.toString(), h.vm.deviceVar("sdk"))
        assertEquals(java.util.Locale.getDefault().toLanguageTag(), h.vm.deviceVar("locale"))
        assertTrue(h.vm.deviceVar("cpu")!!, h.vm.deviceVar("cpu")!!.matches(Regex("\\d+-core .+")))
        assertTrue(h.vm.deviceVar("storage")!!, " free of " in h.vm.deviceVar("storage")!!)
    }
}
