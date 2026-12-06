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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The slash commands for what only some servers have: each says so where the server hasn't it,
 * and sends what the specification says where it has.
 */
class SlashCapCommandsTest {
    private val harnesses = mutableListOf<IrcTestHarness>()

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    private fun client(caps: String = "") = IrcTestHarness("echo-message $caps").also { harnesses += it }

    private val registering = listOf("NICK ", "USER ", "CAP ", "PONG ", "AUTHENTICATE")

    /** Runs `/[line]` from [buffer] and gives the next line the server receives, past registration's. */
    private fun IrcTestHarness.sends(line: String, buffer: String = "#c"): String {
        run { client.handleSlashCommand(line, buffer) }
        return server.expect { got -> registering.none { got.startsWith(it) } }
    }

    /** What `/[line]` says back, as a notice or a server line, having sent the server nothing. */
    private fun IrcTestHarness.says(line: String, buffer: String = "#c"): String {
        // What connecting, or the last command, set off is in first.
        sync("before $line")
        val before = events.size
        run { client.handleSlashCommand(line, buffer) }
        sync("after $line")
        assertTrue(line, server.pending().none { got -> registering.none { got.startsWith(it) } })
        // A command's own reply comes by a way of its own, merged with the server's lines, so it
        // may come after the marker.
        var said: String? = null
        waitFor {
            said = events.drop(before).firstNotNullOfOrNull { ev ->
                when (ev) {
                    is IrcEvent.Notice -> ev.text.takeIf { ev.from == "*" }
                    is IrcEvent.ServerText -> ev.text
                    else -> null
                }
            }
            said != null
        }
        return said!!
    }

    @Test
    fun persistence() {
        assertEquals("s${R.string.core_no_persistence}", client().says("persistence on"))
        val h = client("draft/persistence")
        assertEquals("PERSISTENCE GET", h.sends("persistence"))
        assertEquals("PERSISTENCE SET ON", h.sends("persistence on"))
        assertEquals("PERSISTENCE SET DEFAULT", h.sends("persistence Default"))
        assertEquals("s${R.string.core_usage_persistence}", h.says("persistence maybe"))
    }

    @Test
    fun clientCertificates() {
        assertEquals("s${R.string.core_no_clientcert}", client().says("clientcert list"))
        val h = client("soju.im/client-cert")
        assertEquals("CLIENTCERT LIST", h.sends("clientcert list"))
        assertEquals("CLIENTCERT DELETE", h.sends("clientcert delete"))
        assertEquals("CLIENTCERT DELETE abc123", h.sends("clientcert delete abc123"))
        // A fingerprint with colons in would be read as a trailing parameter.
        assertEquals("s${R.string.core_usage_clientcert}", h.says("clientcert delete ab:cd"))
        assertEquals("s${R.string.core_usage_clientcert}", h.says("clientcert"))
    }

    @Test
    fun setname() {
        assertEquals("s${R.string.core_no_setname}", client().says("setname New Name"))
        assertEquals("SETNAME :New  Name", client("setname").sends("setname New  Name"))
    }

    @Test
    fun redact() {
        assertEquals("s${R.string.core_no_redact}", client().says("redact abc"))
        val h = client("draft/message-redaction")
        assertEquals("REDACT #c abc", h.sends("redact abc"))
        assertEquals("REDACT #d abc :off  topic", h.sends("redact #d abc off  topic"))
        // A first word that isn't a channel is the message's id, as ids can look like anything.
        assertEquals("REDACT bob xyz :oops", h.sends("redact xyz oops", buffer = "bob"))
        assertEquals("s${R.string.core_usage_redact}", h.says("redact"))
        assertEquals("s${R.string.core_redact_wrong_buffer}", h.says("redact abc", buffer = "*server*"))
    }

    @Test
    fun metadata() {
        assertEquals("s${R.string.core_no_metadata}", client().says("metadata"))
        val h = client("draft/metadata-2")
        // The keys it shows, asked for on connecting.
        h.server.expect { it.startsWith("METADATA * SUB ") }
        assertEquals("METADATA * LIST", h.sends("metadata"))
        assertEquals("METADATA * SUB avatar url", h.sends("metadata sub avatar url"))
        assertEquals("METADATA * UNSUB url", h.sends("metadata unsub url"))
        assertEquals("METADATA * SUBS", h.sends("metadata subs"))
        assertEquals("METADATA bob GET avatar", h.sends("metadata bob get avatar"))
        assertEquals("METADATA #c LIST", h.sends("metadata #c list"))
        assertEquals("METADATA * SET url", h.sends("metadata url"))
        assertEquals("METADATA * SET status :out  for lunch", h.sends("metadata status out  for lunch"))
        assertEquals("s${R.string.core_usage_metadata_sub}", h.says("metadata sub"))
    }

    @Test
    fun registerFillsTheSlotsLeftOut() {
        assertEquals("s${R.string.core_no_registration}", client().says("register pw"))
        val h = client("draft/account-registration")
        assertEquals("REGISTER * * :pw", h.sends("register pw"))
        assertEquals("REGISTER * me@example.org :pw", h.sends("register me@example.org pw"))
        // Without custom-account-name, the account is your nick.
        assertEquals("s${R.string.core_register_nick_is_account}", h.says("register acct me@example.org pw"))
        assertEquals("s${R.string.core_usage_syntax}", h.says("register"))
    }

    @Test
    fun registerWithAnAccountNameAndAnEmailTheServerNeeds() {
        val h = client("draft/account-registration=custom-account-name,email-required")
        assertEquals("REGISTER acct me@example.org :pass  word", h.sends("register acct me@example.org pass  word"))
        // The server's answer comes in its own time; it isn't what the next command says.
        h.waitFor { h.events.any { it is IrcEvent.ServerText && "successfully registered" in it.text } }
        assertEquals("s${R.string.core_usage_syntax}s${R.string.core_register_email_required}", h.says("register pw"))
    }

    @Test
    fun verify() {
        assertEquals("s${R.string.core_no_verify}", client().says("verify 123"))
        val h = client("draft/account-registration")
        assertEquals("VERIFY acct :123", h.sends("verify acct 123"))
        assertEquals("VERIFY me :123", h.sends("verify 123"))
        assertEquals("s${R.string.core_usage_verify}", h.says("verify"))
    }

    @Test
    fun markRead() {
        assertEquals("s${R.string.core_no_read_markers}", client().says("markread"))
        val h = client("draft/read-marker")
        assertTrue(Regex("MARKREAD #c timestamp=\\d{4}-\\d\\d-\\d\\dT[0-9:.]+Z").matches(h.sends("markread")))
        assertEquals("MARKREAD bob timestamp=2026-01-02T03:04:05.000Z", h.sends("markread bob 2026-01-02T03:04:05.000Z"))
        assertEquals("READ #c timestamp=2026-01-02T03:04:05.000Z", client("soju.im/read").sends("markread #c 2026-01-02T03:04:05.000Z"))
    }
}
