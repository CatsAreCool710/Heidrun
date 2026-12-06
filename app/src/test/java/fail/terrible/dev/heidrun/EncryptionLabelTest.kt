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

import fail.terrible.dev.heidrun.crypto.E2eScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What an encrypted message is called, on screen and read aloud: no more than it is. */
class EncryptionLabelTest : VmTest() {
    @Test
    fun ageIsForwardSecretOnlyInAQuery() {
        // A channel's +AGE shares one group key until someone leaves, so a stolen key reads
        // the channel's messages back to then.
        assertEquals(R.string.chat_enc_age_prefix, encryptionPrefixRes(E2eScheme.AGE, inChannel = false))
        assertEquals(R.string.chat_enc_agm_prefix, encryptionPrefixRes(E2eScheme.AGE, inChannel = true))
        assertEquals(R.string.chat_enc_fish_prefix, encryptionPrefixRes(E2eScheme.BLOWFISH, inChannel = true))
    }

    @Test
    fun aChannelsAgeMessageIsntReadAsForwardSecret() {
        val h = app()
        val forwardSecret = h.ctx.getString(R.string.chat_enc_age_prefix)
        val encrypted = h.ctx.getString(R.string.chat_enc_agm_prefix)
        fun said(inChannel: Boolean) = h.vm.speechFor("bob", "hi", false, 0L, E2eScheme.AGE, inChannel = inChannel)
        assertTrue(said(false), forwardSecret in said(false))
        assertTrue(said(true), encrypted in said(true))
        assertFalse(said(true), forwardSecret in said(true))
    }
}
