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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which DCC addresses are on this device or its network: through a proxy, Heidrun refuses them,
 * so the proxy isn't made to connect into its own network. Every form a DCC offer's address can
 * take is checked, as the parser leaves it.
 */
class VmLocalHostTest : VmTest() {
    private val vm by lazy { app().vm }

    private fun local(vararg hosts: String) = hosts.forEach { assertTrue(it, vm.isLocalHost(it)) }
    private fun public(vararg hosts: String) = hosts.forEach { assertFalse(it, vm.isLocalHost(it)) }

    @Test
    fun loopbackAndPrivateIpv4AreLocal() =
        local("127.0.0.1", "127.8.9.1", "10.0.0.1", "172.16.0.1", "172.31.255.255", "192.168.1.1", "169.254.1.1", "localhost")

    @Test
    fun publicIpv4IsNot() = public("8.8.8.8", "172.15.0.1", "172.32.0.1", "11.0.0.1", "192.169.0.1")

    @Test
    fun thisHostIsLocal() = local("0.0.0.0", "0.1.2.3")

    @Test
    fun ipv6LoopbackLinkLocalAndUniqueLocalAreLocal() =
        local("::1", "0:0:0:0:0:0:0:1", "::", "fe80::1", "FE80::1", "fd12:3456::1", "fc00::1", "[::1]")

    @Test
    fun ipv4InIpv6IsJudgedByItsIpv4() {
        local("::ffff:127.0.0.1", "::ffff:192.168.1.1", "::ffff:10.0.0.1")
        public("::ffff:8.8.8.8")
    }

    @Test
    fun publicIpv6IsNot() = public("2001:db8::1", "2a00:1450::1")

    @Test
    fun hostnamesThatLookLikeIpv6PrefixesAreNot() = public("fcafe.chat", "fdn.example", "fe80.example")

    @Test
    fun mdnsNamesAreLocal() = local("printer.local", "PRINTER.LOCAL")

    @Test
    fun theLanCheckLeavesOutThisDevice() {
        listOf("127.0.0.1", "::1", "0:0:0:0:0:0:0:1", "::ffff:127.0.0.1", "localhost").forEach { assertFalse(it, vm.isLanHost(it)) }
        listOf("192.168.1.1", "::ffff:192.168.1.1", "fe80::1").forEach { assertTrue(it, vm.isLanHost(it)) }
    }
}
