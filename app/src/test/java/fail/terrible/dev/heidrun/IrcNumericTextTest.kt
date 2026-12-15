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
import org.junit.Test

/**
 * How each numeric is shown, from lines as the ircds send them: the server's own words where it
 * gives them, Heidrun's wording where it doesn't.
 */
class IrcNumericTextTest {
    private val client = IrcClient(IrcConfig(
        host = "irc.example.org", port = 6697, useTls = true, allowInvalidCerts = false,
        nick = "me", altNick = null, username = "u", realname = "r",
    )).apply {
        strings = { id, args -> "s$id" + args.joinToString("") { "|$it" } }
        plurals = { id, n, args -> "p$id#$n" + args.joinToString("") { "|$it" } }
    }

    private fun shown(line: String) = client.formatNumeric(IrcParser().parse(line)!!)
    private fun s(id: Int, vararg args: Any) = "s$id" + args.joinToString("") { "|$it" }

    @Test
    fun aRegisteredNickIsSaidInTheServersWords() {
        // UnrealIRCd, Bahamut and ngIRCd each word it their own way, none naming an account.
        assertEquals("alice is identified for this nick", shown(":irc.example.org 307 me alice :is identified for this nick"))
        assertEquals("alice has identified for this nick", shown(":irc.example.org 307 me alice :has identified for this nick"))
        assertEquals("alice is a registered nick", shown(":irc.example.org 307 me alice :is a registered nick"))
    }

    @Test
    fun aHiddenHostIsNamed() {
        // UnrealIRCd says "displayed", Solanum "hidden".
        assertEquals("Clk-1A2B.example is now your displayed host", shown(":irc.example.org 396 me Clk-1A2B.example :is now your displayed host"))
        assertEquals(s(R.string.core_hidden_host, "user/alice"), shown(":irc.example.org 396 me user/alice"))
    }

    @Test
    fun userCountsAreTheServersOrCounted() {
        // UnrealIRCd's and Solanum's wording, the count first.
        assertEquals("3 operator(s) online", shown(":irc.example.org 252 me 3 :operator(s) online"))
        assertEquals("2 unknown connection(s)", shown(":irc.example.org 253 me 2 :unknown connection(s)"))
        assertEquals("40 channels formed", shown(":irc.example.org 254 me 40 :channels formed"))
        assertEquals("p${R.plurals.core_lusers_operators}#3|3", shown(":irc.example.org 252 me 3"))
        assertEquals("p${R.plurals.core_lusers_unknown_conns}#2|2", shown(":irc.example.org 253 me 2"))
        assertEquals("p${R.plurals.core_lusers_channels}#1|1", shown(":irc.example.org 254 me 1"))
        assertEquals(s(R.string.core_lusers_251, "?", "?", "?"), shown(":irc.example.org 251 me"))
        assertEquals(s(R.string.core_lusers_255, "10", "1"), shown(":irc.example.org 255 me 10 1"))
        assertEquals(s(R.string.core_lusers_265, "10", "20"), shown(":irc.example.org 265 me 10 20"))
        assertEquals(s(R.string.core_lusers_266, "?", "?"), shown(":irc.example.org 266 me"))
    }

    @Test
    fun aChannelsAddressFromServicesIsShown() {
        // Anope's ChanServ sends it on join.
        assertEquals(s(R.string.core_channel_url, "https://example.org"), shown(":services.example.org 328 me #c :https://example.org"))
    }

    @Test
    fun whoisLinesNameWhoTheyreAbout() {
        // UnrealIRCd, its bold left out.
        assertEquals("is a Bot on ExampleNet", shown(":irc.example.org 335 me alice :is a \u0002Bot\u0002 on ExampleNet"))
        assertEquals(s(R.string.core_whois_bot, "alice"), shown(":irc.example.org 335 me alice"))
        // Solanum names the address; with nothing, Heidrun says what the line is.
        assertEquals("alice 192.0.2.1 actually using host", shown(":irc.example.org 338 me alice 192.0.2.1 :actually using host"))
        assertEquals(s(R.string.core_whois_actual_host, "alice"), shown(":irc.example.org 338 me alice"))
        assertEquals("alice is connecting from ~a@host.example 192.0.2.1", shown(":irc.example.org 378 me alice :is connecting from ~a@host.example 192.0.2.1"))
        assertNull(shown(":irc.example.org 378 me alice"))
        assertEquals("alice is using modes +iwx", shown(":irc.example.org 379 me alice :is using modes +iwx"))
        assertNull(shown(":irc.example.org 379 me alice"))
        // Nefarious's certificate fingerprint.
        assertEquals("alice has client certificate fingerprint ab12", shown(":irc.example.org 616 me alice :has client certificate fingerprint ab12"))
        assertNull(shown(":irc.example.org 616 me alice"))
        // Idle without its numbers says nothing.
        assertNull(shown(":irc.example.org 317 me alice :seconds idle, signon time"))
    }

    @Test
    fun aOneWordLastParameterSentWithoutItsColonIsShown() {
        // soju, and Ergo for most replies, put no colon before a last parameter of one word.
        assertEquals(s(R.string.core_whois_is, "alice", "a@host.example") + " (Alice)", shown(":irc.example.org 311 me alice a host.example * Alice"))
        assertEquals(s(R.string.core_whois_using, "alice", "irc.example.org") + " (Hub)", shown(":irc.example.org 312 me alice irc.example.org Hub"))
        assertEquals(s(R.string.core_whois_channels, "alice", "#heidrun"), shown(":irc.example.org 319 me alice #heidrun"))
        assertEquals(s(R.string.core_whois_away, "alice", "brb"), shown(":irc.example.org 301 me alice brb"))
        // With nothing there, as before.
        assertEquals(s(R.string.core_whois_away, "alice", s(R.string.core_away_default)), shown(":irc.example.org 301 me alice"))
        assertEquals(s(R.string.core_whois_is, "alice", "a@host.example"), shown(":irc.example.org 311 me alice a host.example *"))
    }

    @Test
    fun metadataInWhoisIsKeyAndValueWithoutControlCharacters() {
        assertEquals("alice display-name: Alice", shown(":irc.example.org 760 me alice display-name * :Ali\u0007ce"))
        assertEquals(s(R.string.core_whois_metadata_set, "alice", "avatar"), shown(":irc.example.org 760 me alice avatar *"))
    }

    @Test
    fun errorsAreTheServersOrSaid() {
        assertEquals("Cannot send to nick/channel", shown(":irc.example.org 404 me #c :Cannot send to nick/channel"))
        assertEquals(s(R.string.core_err_cannot_send_to_channel), shown(":irc.example.org 404 me #c"))
        assertEquals("ghost There was no such nickname", shown(":irc.example.org 406 me ghost :There was no such nickname"))
        assertEquals(s(R.string.core_err_no_such_nickname), shown(":irc.example.org 406 me"))
        assertEquals("FOO Unknown command", shown(":irc.example.org 421 me FOO :Unknown command"))
        assertEquals(s(R.string.core_err_unknown_command_named, "FOO"), shown(":irc.example.org 421 me FOO"))
        assertEquals(s(R.string.core_err_unknown_command), shown(":irc.example.org 421 me"))
        assertEquals(s(R.string.core_err_no_such_server), shown(":irc.example.org 402 me"))
    }

    @Test
    fun adminRepliesAreLabelled() {
        // UnrealIRCd's ADMIN reply.
        assertEquals("Administrative info about irc.example.org", shown(":irc.example.org 256 me :Administrative info about irc.example.org"))
        assertEquals(s(R.string.core_admin_info), shown(":irc.example.org 256 me"))
        assertEquals(s(R.string.core_admin_location, "Example Town"), shown(":irc.example.org 257 me :Example Town"))
        assertEquals(s(R.string.core_admin_info_line, "Example Net"), shown(":irc.example.org 258 me :Example Net"))
        assertEquals(s(R.string.core_admin_contact, "admin@example.org"), shown(":irc.example.org 259 me :admin@example.org"))
        assertEquals(s(R.string.core_admin_extended, "More"), shown(":irc.example.org 260 me :More"))
        assertNull(shown(":irc.example.org 257 me"))
    }

    @Test
    fun callerIdAndAcceptListAreSolanumsWordsOrSaid() {
        assertEquals("alice a@host.example is messaging you, and you have umode +g. The message was discarded.",
            shown(":irc.example.org 718 me alice a@host.example :is messaging you, and you have umode +g. The message was discarded."))
        assertEquals(s(R.string.core_callerid_blocked, "alice", "a@host.example", "alice"), shown(":irc.example.org 718 me alice a@host.example"))
        assertEquals(s(R.string.core_callerid_informed, "alice"), shown(":irc.example.org 717 me alice"))
        assertEquals(s(R.string.core_callerid_target, "alice"), shown(":irc.example.org 716 me alice"))
        // Solanum lists each accepted nick alone.
        assertEquals(s(R.string.core_accept_entry, "alice"), shown(":irc.example.org 281 me alice"))
        assertEquals("End of /ACCEPT list.", shown(":irc.example.org 282 me :End of /ACCEPT list."))
        assertEquals(s(R.string.core_accept_end), shown(":irc.example.org 282 me"))
        assertEquals(s(R.string.core_accept_full), shown(":irc.example.org 456 me"))
        assertEquals("alice is already on your accept list", shown(":irc.example.org 457 me alice :is already on your accept list"))
        assertEquals(s(R.string.core_accept_exists, "alice"), shown(":irc.example.org 457 me alice"))
        assertEquals(s(R.string.core_accept_not, "alice"), shown(":irc.example.org 458 me alice"))
    }

    @Test
    fun theServersBlockListIsShown() {
        // UnrealIRCd sends the mask alone, ircu after the nick.
        assertEquals(s(R.string.core_silence_entry, "*!*@spam.example"), shown(":irc.example.org 271 me *!*@spam.example"))
        assertEquals(s(R.string.core_silence_entry, "*!*@spam.example"), shown(":irc.example.org 271 me me *!*@spam.example"))
        assertEquals("End of Silence List", shown(":irc.example.org 272 me :End of Silence List"))
        assertEquals(s(R.string.core_silence_end), shown(":irc.example.org 272 me"))
        assertEquals("*!*@x Your silence list is full", shown(":irc.example.org 511 me *!*@x :Your silence list is full"))
        assertEquals(s(R.string.core_silence_full, ""), shown(":irc.example.org 511 me"))
    }
}
