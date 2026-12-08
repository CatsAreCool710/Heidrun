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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app's own commands: /agm-key, /gsearch, /window, /detach, the mode lists, /motd and /unalias. */
class VmInputCommandsTest : VmTest() {
    private fun VmHarness.type(line: String, where: String = "#c") = vm.sendInput(line, vm.bufKey(netId, where))
    private fun VmHarness.said(text: String, where: String = "#c") = lines(where).any { text in it }

    /** In #c with bob. */
    private fun inChannel() = app().also { it.join("#c", "bob") }

    private fun key(bytes: Int) = java.util.Base64.getEncoder().encodeToString(ByteArray(bytes) { it.toByte() })

    @Test
    fun anAgmKeySharedWithYouEncryptsWhatYouSend() {
        val h = inChannel()
        h.type("/agm-key set #c not*base64!")
        h.waitFor { h.said("invalid base64") }
        h.type("/agm-key set #c ${key(16)}")
        h.waitFor { h.said("expected 32-byte key (got 16 bytes") }
        h.type("/agm-key set #c")
        h.waitFor { h.said("Usage: /agm-key set") }
        assertNull(h.vm.e2eKeyStore.get(h.netId, "#c"))

        h.type("/agm-key set #c ${key(32)}")
        h.waitFor { h.said("AGM key installed for #c") }
        h.type("hello there")
        val sent = h.sent { it.startsWith("PRIVMSG #c :") }
        assertTrue(sent, sent.startsWith("PRIVMSG #c :+AGM ") && "hello" !in sent)

        h.type("/agm-key info")
        h.waitFor { h.said("#c: scheme=") }
        h.type("/agm-key clear")
        h.waitFor { h.said("AGM key cleared for #c") }
        assertNull(h.vm.e2eKeyStore.get(h.netId, "#c"))
        h.type("/agm-key info")
        h.waitFor { h.said("No encryption key configured for #c") }
        h.type("/agm-key nonsense")
        h.waitFor { h.said("/agm-key gen [target]") }
    }

    @Test
    fun aGeneratedAgmKeyIsShownToShare() {
        val h = inChannel()
        h.type("/agm-key gen", "*server*")
        h.waitFor { h.said("/agm-key gen needs a target", "*server*") }
        h.type("/agm-key gen")
        h.waitFor { h.said("AGM key generated for #c") }
        val shared = h.lines("#c").first { "/agm-key set #c " in it }.substringAfter("/agm-key set #c ").trim()
        assertEquals(32, java.util.Base64.getDecoder().decode(shared.padEnd((shared.length + 3) / 4 * 4, '=')).size)
        assertTrue(h.vm.e2eKeyStore.get(h.netId, "#c") != null)
    }

    @Test
    fun gsearchFindsAcrossConversations() {
        val h = inChannel()
        h.hear(":bob!b@h PRIVMSG #c :pizza tonight?")
        h.hear(":bob!b@h PRIVMSG me :more Pizza")
        h.type("/gsearch")
        h.waitFor { h.said("Usage: /gsearch") }
        h.type("/gsearch sushi")
        h.waitFor { h.said("No matches for \"sushi\"") }
        h.type("/gsearch pizza")
        h.waitFor { h.said("Found 2 matches for \"pizza\"") }
        val found = h.vm.state.value.findOverlay!!
        assertEquals("pizza", found.query)
        assertEquals(2, found.matchIds.size)
        // The newest first.
        assertEquals(found.matchIds.lastIndex, found.currentIndex)
    }

    @Test
    fun windowByNumberStepAndName() {
        val h = app()
        h.join("#a")
        h.join("#b")
        h.look("#a")
        val order = h.vm.conversationOrder.ifEmpty { h.vm.state.value.buffers.keys.toList() }
        val a = order.indexOf(h.vm.bufKey(h.netId, "#a"))
        fun on() = h.vm.state.value.selectedBuffer

        h.type("/window next", "#a")
        h.waitFor { on() == order[(a + 1) % order.size] }
        h.type("/window prev", on()!!.substringAfter("::"))
        h.waitFor { on() == h.vm.bufKey(h.netId, "#a") }
        h.type("/window ${order.indexOf(h.vm.bufKey(h.netId, "#b")) + 1}", "#a")
        h.waitFor { on() == h.vm.bufKey(h.netId, "#b") }
        h.type("/window 99", "#b")
        h.waitFor { h.said("No buffer 99", "#b") }
        h.type("/window goto", "#b")
        h.waitFor { h.said("/window", "#b") }
        h.type("/window list", "#b")
        h.waitFor { h.lines("#b").any { "#a" in it && "#b" in it } }
    }

    @Test
    fun detachNeedsAChannelAndABouncer() {
        val h = inChannel()
        h.type("/detach", "*server*")
        h.waitFor { h.said("Leave a channel here only", "*server*") }
        h.type("/detach")
        h.waitFor { h.said("/detach works through ZNC or soju") }
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { it.startsWith("PART") || it.startsWith("DETACH") })
    }

    @Test
    fun exceptAndInviteListsAskTheServer() {
        val h = inChannel()
        h.type("/exceptlist", "*server*")
        h.waitFor { h.said("Usage: /exceptlist", "*server*") }
        h.type("/invexlist nowhere", "*server*")
        h.waitFor { h.said("Usage: /invexlist", "*server*") }
        h.type("/exceptlist")
        h.sent { it == "MODE #c +e" }
        h.type("/invexlist #c", "*server*")
        h.sent { it == "MODE #c +I" }
    }

    @Test
    fun motdAsksAgain() {
        val h = app()
        h.type("/motd", "*server*")
        h.sent { it == "MOTD" }
        h.type("/motd other.example", "*server*")
        h.sent { it == "MOTD other.example" }
    }

    @Test
    fun unaliasRemovesOne() {
        val h = app()
        h.type("/alias add greet /say hello", "*server*")
        h.waitFor { h.vm.state.value.settings.commandAliases["greet"] == "/say hello" }
        h.type("/unalias", "*server*")
        h.waitFor { h.said("Usage: /unalias", "*server*") }
        h.type("/unalias greet", "*server*")
        h.waitFor { h.said("Alias removed: /greet", "*server*") }
        h.waitFor { "greet" !in h.vm.state.value.settings.commandAliases }
    }

    @Test
    fun anAliasNamedLikeHeidrunsOwnCommandIsRefused() {
        // It would never run, as the command comes first; one for a server's command runs.
        val h = app()
        h.type("/alias add list /say hello", "*server*")
        h.waitFor { h.said(h.ctx.getString(R.string.vm_alias_own_command, "list"), "*server*") }
        h.type("/alias add whois /say hello", "*server*")
        h.waitFor { h.vm.state.value.settings.commandAliases["whois"] == "/say hello" }
        assertTrue("list" !in h.vm.state.value.settings.commandAliases)
    }

    @Test
    fun anActionInTheRawLogIsNotSentThere() {
        val h = app { copy(rawLog = true) }.also { it.join("#c", "bob") }
        val raw = h.vm.RAW_BUFFER
        h.waitFor { h.buffer(raw) != null }
        h.type("/me waves", raw)
        h.type("/slap bob", raw)
        val notSent = "*** " + h.ctx.getString(R.string.vm_server_buffer_text)
        h.waitFor { h.lines(raw).count { it == notSent } >= 2 }
        h.type("hello", "#c")
        h.sent { it == "PRIVMSG #c :hello" }
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("PRIVMSG $raw") })
    }

    @Test
    fun redactInTheRawLogNeedsTheChannelNamed() {
        val h = app(caps = "echo-message draft/message-redaction") { copy(rawLog = true) }.also { it.join("#c", "bob") }
        val raw = h.vm.RAW_BUFFER
        h.waitFor { h.buffer(raw) != null }
        h.type("/redact abc123", raw)
        h.waitFor { h.lines(raw).any { it == "*** " + h.ctx.getString(R.string.core_redact_wrong_buffer) } }
        h.type("/redact #c abc123", raw)
        h.sent { it.startsWith("REDACT #c abc123") }
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("REDACT $raw") })
    }
}
