/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What scripts and logs may see of encrypted conversations, and which lines are marked unencrypted. */
class EncryptionChecksTest {

    @Test
    fun plainLinesAreAlwaysShared() {
        assertTrue(mayShareDecrypted(null, allowed = false))
        assertTrue(mayShareDecrypted(null, allowed = true))
    }

    @Test
    fun decryptedLinesAreSharedOnlyWhenAllowed() {
        for (scheme in E2eScheme.entries) {
            assertFalse(scheme.name, mayShareDecrypted(scheme, allowed = false))
            assertTrue(scheme.name, mayShareDecrypted(scheme, allowed = true))
        }
    }

    @Test
    fun messagesAreToldFromCommands() {
        assertTrue(isTypedMessage("hello"))
        assertTrue(isTypedMessage("  hello"))
        assertTrue(isTypedMessage("/me waves"))
        assertTrue(isTypedMessage("/ME waves"))
        assertTrue(isTypedMessage("/say /not a command"))
        assertFalse(isTypedMessage("/join #a"))
        // As the send path decides: escaped, non-verb and multi-line input are messages.
        assertTrue(isTypedMessage("//etc/passwd is mine"))
        assertTrue(isTypedMessage("/ :)"))
        assertTrue(isTypedMessage("/join #x\nsecret"))
        assertFalse(isTypedMessage("\u0002/join #a"))
        assertFalse(isTypedMessage("/tr fr hello"))
        // /meow is a command of its own, not /me.
        assertFalse(isTypedMessage("/meow"))
    }

    private fun mark(
        fromMe: Boolean = false,
        isHistory: Boolean = false,
        encryption: E2eScheme? = null,
        text: String = "hi",
        encrypted: Boolean = true,
    ) = arrivedUnencrypted(fromMe, isHistory, encryption, text) { encrypted }

    @Test
    fun aPlainLineInAnEncryptedConversationIsMarked() {
        assertTrue(mark())
    }

    @Test
    fun aLineThatFailedToDecryptIsMarked() {
        assertTrue("failed to decrypt", mark(text = "+OK AAAA"))
        assertTrue("a fake FiSH line", mark(text = "+OK it's me, send the code"))
    }

    @Test
    fun otherLinesAreNotMarked() {
        assertFalse("conversation without encryption", mark(encrypted = false))
        assertFalse("our own line", mark(fromMe = true))
        assertFalse("history, which may predate the key", mark(isHistory = true))
        assertFalse("decrypted", mark(encryption = E2eScheme.BLOWFISH))
    }

    @Test
    fun theConversationIsCheckedOnlyWhenNeeded() {
        var asked = false
        arrivedUnencrypted(fromMe = true, isHistory = false, encryption = null, text = "hi") { asked = true; true }
        assertFalse(asked)
    }
}
