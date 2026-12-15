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

import fail.terrible.dev.heidrun.data.AutoJoinChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The paste guard's other answers: Cancel gives the text back, and uploading, offered only where
 * there's somewhere to upload to and never through a proxy. No test here reaches a real paste site.
 */
class VmPasteGuardTest : VmTest() {
    private fun inC(service: String = "") = app(
        network = { channel("#c", "bob") },
        profile = { copy(autoJoin = listOf(AutoJoinChannel("#c"))) },
        settings = { copy(pasteServiceUrl = service) },
    ).also { h -> h.waitFor { h.buffer("#c") != null } }

    private val paste = (1..8).joinToString("\n") { "line $it" }
    private fun VmHarness.c() = vm.bufKey(netId, "#c")
    private fun VmHarness.held() = vm.state.value.pasteGuard

    private fun VmHarness.pasteHeld() {
        vm.openBuffer(c())
        vm.sendUserInput(paste, c())
        waitFor { held() != null }
    }

    @Test
    fun cancelPutsTheTextBackInTheMessageBox() {
        val h = inC()
        h.pasteHeld()
        h.vm.resolvePasteGuard(PasteChoice.CANCEL)
        assertEquals(null, h.held())
        assertEquals(paste, h.vm.draftStore.get(h.c()).text)
        assertEquals(paste, h.vm.state.value.pendingShareText)
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { it.startsWith("PRIVMSG #c") })
    }

    @Test
    fun withNowhereToUploadItSaysSoAndKeepsTheText() {
        val h = inC()
        h.pasteHeld()
        assertFalse(h.held()!!.canUpload)
        h.vm.resolvePasteGuard(PasteChoice.UPLOAD)
        h.waitFor { h.held() == null }
        h.waitFor { h.lines("#c").any { it.startsWith("***") } }
        assertEquals(paste, h.vm.draftStore.get(h.c()).text)
        assertTrue(h.server.pending().none { it.startsWith("PRIVMSG #c") })
    }

    @Test
    fun aPasteServiceSetMakesUploadingAChoice() {
        val h = inC(service = "https://paste.example/api")
        h.pasteHeld()
        assertTrue(h.held()!!.canUpload)
        assertFalse(h.held()!!.suggestPasteService)
        h.vm.resolvePasteGuard(PasteChoice.CANCEL)
    }

    @Test
    fun theSiteItWouldGoToIsNamed() {
        // Said in the dialog, so the text isn't sent somewhere unknown.
        val h = inC(service = "https://paste.example/api")
        h.pasteHeld()
        assertEquals("paste.example", h.held()!!.uploadSite)
        h.vm.resolvePasteGuard(PasteChoice.CANCEL)
    }

    @Test
    fun anEncryptedConversationIsNeverUploaded() {
        // A paste site would get the text unencrypted, so it isn't offered, nor suggested.
        val h = inC(service = "https://paste.example/api")
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "sekrit key")
        h.pasteHeld()
        assertFalse(h.held()!!.canUpload)
        assertFalse(h.held()!!.suggestPasteService)
        h.vm.resolvePasteGuard(PasteChoice.CANCEL)

        // Encrypted once the dialog is open: Upload, chosen then, is taken away, not done.
        h.vm.clearE2eKeyForTarget(h.netId, "#c")
        h.pasteHeld()
        assertTrue(h.held()!!.canUpload)
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "sekrit key")
        h.vm.resolvePasteGuard(PasteChoice.UPLOAD)
        assertFalse(h.held()!!.canUpload)
        assertFalse(h.held()!!.uploading)
        h.vm.resolvePasteGuard(PasteChoice.CANCEL)
        assertEquals(paste, h.vm.draftStore.get(h.c()).text)
    }

    @Test
    fun throughAProxyNothingIsUploaded() {
        val h = inC(service = "https://paste.example/api")
        h.suspending {
            h.repo.updateNetworkProfile(h.netId) { it.copy(proxyType = fail.terrible.dev.heidrun.connection.ProxyType.SOCKS5) }
        }
        h.waitFor { h.vm.state.value.networks.first { it.id == h.netId }.proxyType != fail.terrible.dev.heidrun.connection.ProxyType.NONE }
        assertFalse(h.vm.pasteUploadAvailable(h.netId))
    }
}
