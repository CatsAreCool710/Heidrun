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

import org.junit.Assert.assertEquals
import org.junit.Test

/** The device name goes into the SASL PLAIN login on Ergo only. */
class ErgoDeviceTest {

    private fun config(device: String?, kind: BouncerKind = BouncerKind.NONE) = IrcConfig(
        host = "h", port = 6697, useTls = true, allowInvalidCerts = false,
        nick = "me", altNick = null, username = "u", realname = "r",
        bouncerKind = kind, bouncerClientId = device,
    )

    @Test
    fun ergoGetsTheDeviceName() {
        assertEquals("alice@phone", ergoDeviceAuthcid("alice", config("phone"), setOf("sasl", "draft/persistence")))
    }

    @Test
    fun otherServersGetThePlainAccount() {
        assertEquals("alice", ergoDeviceAuthcid("alice", config("phone"), setOf("sasl")))
    }

    @Test
    fun noDeviceOrABouncerLeavesItAlone() {
        val caps = setOf("draft/persistence")
        assertEquals("alice", ergoDeviceAuthcid("alice", config(null), caps))
        assertEquals("alice", ergoDeviceAuthcid("alice", config("phone", BouncerKind.SOJU), caps))
        assertEquals("alice@laptop", ergoDeviceAuthcid("alice@laptop", config("phone"), caps))
    }
}
