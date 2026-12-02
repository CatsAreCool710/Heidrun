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

import org.junit.Assert.assertEquals
import org.junit.Test

/** /sysinfo's sizes, percentages and amounts, each way System info's How it's written sets them. */
class VmSysinfoFormatTest : VmTest() {
    private val gib = 1L shl 30
    private val mib = 1L shl 20

    private fun with(edit: UiSettings.() -> UiSettings) = app(settings = edit)

    @Test
    fun sizesAsAlwaysBy1024WithOneDecimal() {
        val h = with { this }
        assertEquals("8.0GB", h.vm.fmtBytes(8 * gib))
        assertEquals("512MB", h.vm.fmtBytes(512 * mib))
        assertEquals("1000B", h.vm.fmtBytes(1000))
    }

    @Test
    fun sizesBy1000AsAndroidsSettingsShowStorage() {
        val h = with { copy(sysinfoSizes = SysinfoSizes.GB_1000) }
        assertEquals("8.6GB", h.vm.fmtBytes(8 * gib))
        assertEquals("128.0GB", h.vm.fmtBytes(128_000_000_000))
    }

    @Test
    fun sizesInGibAndMib() {
        val h = with { copy(sysinfoSizes = SysinfoSizes.GIB) }
        assertEquals("8.0GiB", h.vm.fmtBytes(8 * gib))
        assertEquals("512MiB", h.vm.fmtBytes(512 * mib))
    }

    @Test
    fun decimalsFromNoneToTwoAndNoMore() {
        assertEquals("8GB", with { copy(sysinfoDecimals = 0) }.vm.fmtBytes(8 * gib + gib / 4))
        assertEquals("8.25GB", with { copy(sysinfoDecimals = 2) }.vm.fmtBytes(8 * gib + gib / 4))
        assertEquals("8.25GB", with { copy(sysinfoDecimals = 9) }.vm.fmtBytes(8 * gib + gib / 4))
    }

    @Test
    fun percentagesStayWithinNoughtAndAHundred() {
        val h = with { this }
        assertEquals("25.6%", h.vm.fmtPct(0.256))
        assertEquals("100.0%", h.vm.fmtPct(1.7))
        assertEquals("0.0%", h.vm.fmtPct(-0.2))
    }

    @Test
    fun amountsAsTotalUsedAndFreeOrWithPercentages() {
        assertEquals("8.0GB", with { copy(sysinfoAmounts = SysinfoAmounts.TOTAL) }.vm.fmtAmounts(8 * gib, 2 * gib))
        assertEquals("8.0GB total, 6.0GB used, 2.0GB free",
            with { copy(sysinfoAmounts = SysinfoAmounts.USED_FREE) }.vm.fmtAmounts(8 * gib, 2 * gib))
        assertEquals("8.0GB total, 6.0GB (75.0%) used, 2.0GB (25.0%) free",
            with { this }.vm.fmtAmounts(8 * gib, 2 * gib))
    }

    @Test
    fun moreFreeThanThereIsShowsNoneUsed() {
        assertEquals("1.0GB total, 0B (0.0%) used, 2.0GB (100.0%) free", with { this }.vm.fmtAmounts(gib, 2 * gib))
        assertEquals("0B total, 0B (0.0%) used, 0B (100.0%) free", with { this }.vm.fmtAmounts(0, 0))
    }

    /** Named by Android's own numbers for them, not by guesses at them. */
    @Test
    fun wifiSecurityAndStandardsByAndroidsNumbers() {
        assertEquals("WPA2", wifiSecurityName(android.net.wifi.WifiInfo.SECURITY_TYPE_PSK))
        assertEquals("WPA3", wifiSecurityName(android.net.wifi.WifiInfo.SECURITY_TYPE_SAE))
        assertEquals("WPA enterprise", wifiSecurityName(android.net.wifi.WifiInfo.SECURITY_TYPE_EAP))
        assertEquals("WPA3 enterprise", wifiSecurityName(android.net.wifi.WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE))
        assertEquals("WPA3 enterprise 192-bit", wifiSecurityName(android.net.wifi.WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT))
        assertEquals("enhanced open", wifiSecurityName(android.net.wifi.WifiInfo.SECURITY_TYPE_OWE))
        assertEquals("Wi-Fi 6", wifiStandardName(android.net.wifi.ScanResult.WIFI_STANDARD_11AX))
        assertEquals("Wi-Fi 7", wifiStandardName(android.net.wifi.ScanResult.WIFI_STANDARD_11BE))
        assertEquals("WiGig", wifiStandardName(android.net.wifi.ScanResult.WIFI_STANDARD_11AD))
    }

    @Test
    fun soundOutputsByKindNotName() {
        assertEquals("speaker", audioOutKind(android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertEquals("Bluetooth", audioOutKind(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertEquals("Bluetooth", audioOutKind(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO))
        assertEquals("Bluetooth LE", audioOutKind(android.media.AudioDeviceInfo.TYPE_BLE_HEADSET))
        assertEquals("Bluetooth LE", audioOutKind(android.media.AudioDeviceInfo.TYPE_BLE_BROADCAST))
        assertEquals("wired headphones", audioOutKind(android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET))
        assertEquals("hearing aid", audioOutKind(android.media.AudioDeviceInfo.TYPE_HEARING_AID))
        assertEquals(null, audioOutKind(android.media.AudioDeviceInfo.TYPE_TELEPHONY))
    }

    /** Nothing playing elsewhere is the speaker, whatever else is connected. */
    @Test
    fun soundWithNothingElseInUseIsTheSpeaker() {
        assertEquals("speaker", with { this }.vm.audioOutInfo())
    }
}
