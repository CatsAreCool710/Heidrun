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
    fun eachSchemeHasItsOwnLabel() {
        // FiSH is called weak, so it's never taken for the strong ones.
        assertEquals(R.string.chat_enc_agm_prefix, encryptionPrefixRes(E2eScheme.AGM))
        assertEquals(R.string.chat_enc_fish_prefix, encryptionPrefixRes(E2eScheme.BLOWFISH))
        assertEquals(R.string.chat_enc_otr_prefix, encryptionPrefixRes(E2eScheme.OTR))
    }

    @Test
    fun aFishMessageIsReadAsWeak() {
        val h = app()
        val weak = h.ctx.getString(R.string.chat_enc_fish_prefix)
        val said = h.vm.speechFor("bob", "hi", false, 0L, E2eScheme.BLOWFISH)
        assertTrue(said, said.startsWith(weak))
        assertFalse(said, h.ctx.getString(R.string.chat_enc_otr_prefix) in said)
    }
}
