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
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress

/**
 * The address a DCC offer gives: this end of the connection to the IRC server when the other
 * side could reach it, as that's the network the phone is using, and otherwise the phone's own.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DccAddressTest {
    private val dcc = DccManager(ApplicationProvider.getApplicationContext<Context>())
    private fun ip(s: String) = InetAddress.getByName(s)

    @Test
    fun theConnectionsIpv4AddressIsGivenAsANumber() {
        // 192.0.2.7 as one number: 192×2²⁴ + 0×2¹⁶ + 2×2⁸ + 7.
        assertEquals("3221225991", dcc.dccAddressField(ip("192.0.2.7")))
    }

    @Test
    fun anAddressNoOneElseCanReachIsPassedOver() {
        val without = dcc.dccAddressField()
        // Through a proxy on the phone, or with nothing but a link-local address to hand.
        assertEquals(without, dcc.dccAddressField(ip("127.0.0.1")))
        assertEquals(without, dcc.dccAddressField(ip("169.254.10.20")))
        assertEquals(without, dcc.dccAddressField(ip("0.0.0.0")))
    }

    @Test
    fun anIpv6ConnectionIsGivenOnlyWithoutIpv4() {
        // More clients understand IPv4, so an IPv4 address the phone has comes first.
        val expected = dcc.localIpv4OrNull()?.let { dcc.dccAddressField() } ?: "2001:db8::5"
        assertEquals(expected, dcc.dccAddressField(ip("2001:db8::5")))
    }
}
