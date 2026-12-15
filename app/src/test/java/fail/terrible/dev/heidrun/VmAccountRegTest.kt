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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Registering an account with the network itself, by IRCv3's draft/account-registration. */
class VmAccountRegTest : VmTest() {
    private fun reg(verify: Boolean = false, flags: String = "custom-account-name") = app(
        caps = "echo-message draft/account-registration=$flags",
        network = { registerNeedsVerify = verify; account("taken", "pw12") },
    )

    private fun VmHarness.regState() = vm.state.value.connections[netId]?.regState ?: RegState()
    private fun VmHarness.account() = vm.state.value.connections[netId]?.myAccount

    @Test
    fun theCapsFlagsAreRead() {
        val h = reg(flags = "before-connect,email-required,custom-account-name")
        assertTrue(h.vm.serverSupportsAccountReg(h.netId))
        assertEquals(listOf("before-connect", "email-required", "custom-account-name"), h.vm.accountRegFlags(h.netId))
    }

    @Test
    fun registeringLogsYouIn() {
        val h = reg()
        h.vm.registerAccount(h.netId, "newacct", "", "hunter22")
        // No email given is sent as *, and the password as the last parameter, so it may hold spaces.
        h.sent { it == "REGISTER newacct * :hunter22" }
        h.waitFor { h.regState().phase == RegPhase.SUCCESS }
        assertEquals("newacct", h.regState().account)
        h.waitFor { h.account() == "newacct" }
        assertEquals("newacct", h.server.state.loggedInAs)
        assertTrue(h.lines("*server*").any { "newacct" in it })
    }

    @Test
    fun aBlankAccountRegistersYourNick() {
        val h = reg()
        h.vm.registerAccount(h.netId, " ", "me@example.org", "hunter22")
        h.sent { it == "REGISTER * me@example.org :hunter22" }
        h.waitFor { h.server.state.loggedInAs == "me" }
    }

    @Test
    fun anAccountThatExistsFailsWithTheServersWords() {
        val h = reg()
        h.vm.registerAccount(h.netId, "taken", "", "hunter22")
        h.waitFor { h.regState().phase == RegPhase.FAILED }
        assertTrue(h.regState().message.orEmpty(), "Account already exists" in h.regState().message.orEmpty())
        assertEquals(null, h.account())
    }

    @Test
    fun aWeakPasswordFails() {
        val h = reg()
        h.vm.registerAccount(h.netId, "newacct", "", "pw")
        h.waitFor { h.regState().phase == RegPhase.FAILED }
        assertEquals(null, h.server.state.loggedInAs)
    }

    @Test
    fun aCodeIsAskedForAndAWrongOneRefused() {
        val h = reg(verify = true)
        h.vm.registerAccount(h.netId, "newacct", "you@example.org", "hunter22")
        h.waitFor { h.regState().phase == RegPhase.VERIFY_REQUIRED }
        assertEquals("newacct", h.regState().account)
        h.vm.verifyAccount(h.netId, "newacct", "nope")
        h.waitFor { h.regState().phase == RegPhase.FAILED }
        // The account is kept from before, as the failure doesn't name it.
        assertEquals("newacct", h.regState().account)
        assertEquals(null, h.server.state.loggedInAs)
    }

    @Test
    fun theRightCodeFinishesTheAccountWaiting() {
        val h = reg(verify = true)
        h.vm.registerAccount(h.netId, "newacct", "you@example.org", "hunter22")
        h.waitFor { h.regState().phase == RegPhase.VERIFY_REQUIRED }
        // Left blank, the account waiting for a code is the one verified, not the nick.
        h.vm.verifyAccount(h.netId, "", "  ${h.server.state.verifyCode} ")
        h.sent { it == "VERIFY newacct :${h.server.state.verifyCode}" }
        h.waitFor { h.regState().phase == RegPhase.SUCCESS }
        h.waitFor { h.account() == "newacct" }
    }

    @Test
    fun thePasswordCanBeSavedForSasl() {
        val h = reg()
        h.vm.registerAccount(h.netId, "newacct", "", "hunter22")
        h.waitFor { h.regState().phase == RegPhase.SUCCESS }
        // With the network's settings open, which then show the password, so saving them keeps it.
        h.vm.startEditNetwork(h.netId)
        h.waitFor { h.vm.state.value.editingNetwork?.id == h.netId }
        h.vm.saveSaslCredentialsAfterRegister(h.netId, "newacct", "hunter22")
        h.waitFor { h.vm.state.value.networks.first { it.id == h.netId }.saslEnabled }
        h.waitFor { h.vm.state.value.editingNetwork?.saslPassword == "hunter22" }
        val p = h.vm.state.value.networks.first { it.id == h.netId }
        assertEquals("newacct", p.saslAuthcid)
        assertEquals(SaslMechanism.PLAIN, p.saslMechanism)
        assertEquals("hunter22", (h.vm.repo.secretStore.getSaslPassword(h.netId)))
    }

    @Test
    fun clearingStartsTheDialogAfresh() {
        val h = reg()
        h.vm.registerAccount(h.netId, "taken", "", "hunter22")
        h.waitFor { h.regState().phase == RegPhase.FAILED }
        h.vm.clearRegState(h.netId)
        h.waitFor { h.regState() == RegState() }
    }

    @Test
    fun withoutTheCapNothingIsSent() {
        val h = app()
        assertFalse(h.vm.serverSupportsAccountReg(h.netId))
        assertEquals(emptyList<String>(), h.vm.accountRegFlags(h.netId))
        h.vm.registerAccount(h.netId, "newacct", "", "hunter22")
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { it.startsWith("REGISTER") })
    }
}
