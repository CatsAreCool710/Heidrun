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

import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.push.parseZncPushForm
import fail.terrible.dev.heidrun.ui.canDetach
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ZNC push's address and form, and when detaching is offered. */
class BouncerExtrasTest {

    @Test
    fun zncPushUriCarriesKeyNetworkAndKeywords() {
        assertEquals(
            "https://push.example/up/abc?hxk=k1&hxn=net+1&c={context}&n={nick}",
            zncPushUri("https://push.example/up/abc", "k1", "net 1"),
        )
    }

    @Test
    fun zncPushUriJoinsAnEndpointWithAQuery() {
        assertEquals(
            "https://push.example/up?token=t&hxk=k&hxn=n&c={context}&n={nick}",
            zncPushUri("https://push.example/up?token=t", "k", "n"),
        )
    }

    @Test
    fun zncPushUriForTheWholeAccountAsksForZncsNetwork() {
        assertEquals(
            "https://push.example/up?hxk=k&hxn=n&c={context}&n={nick}&zn={network}",
            zncPushUri("https://push.example/up", "k", "n", zncNetwork = true),
        )
    }

    @Test
    fun passwordsSentToABouncerAreDottedOut() {
        assertEquals("sasl set-plain -network libera alice ••••••", maskBouncerSecrets("BouncerServ", "sasl set-plain -network libera alice hunter2"))
        assertEquals("sasl set-plain \"al ice\" ••••••", maskBouncerSecrets("BouncerServ", "sasl set-plain \"al ice\" \"hunt er2\""))
        assertEquals("network update libera -pass •••••• -nick me", maskBouncerSecrets("BouncerServ", "network update libera -pass \"s p\" -nick me"))
        assertEquals("set message_uri ••••••", maskBouncerSecrets("*push", "set message_uri https://x/?hxk=k"))
        assertEquals("Set Password alice ••••••", maskBouncerSecrets("*controlpanel", "Set Password alice pw"))
        assertEquals("network status", maskBouncerSecrets("BouncerServ", "network status"))
        assertEquals("ListNetworks", maskBouncerSecrets("*status", "ListNetworks"))
    }

    @Test
    fun bouncerServCommandsQuoteTheirArguments() {
        assertEquals("network update \"libera\" -enabled false", sojuEnableCommand("libera", false))
        assertEquals("sasl set-plain -network \"my net\" \"alice\" \"pa\\\"ss\"", sojuSaslCommand("my net", "alice", "pa\"ss"))
        assertEquals("network update \"libera\" -connect-command \"\"", sojuConnectCommandsCommand("libera", listOf(" ", "")))
        assertEquals(
            "network update \"libera\" -connect-command \"PRIVMSG NickServ :IDENTIFY pw\" -connect-command \"MODE me +i\"",
            sojuConnectCommandsCommand("libera", listOf("PRIVMSG NickServ :IDENTIFY pw", "MODE me +i")),
        )
        // Their passwords don't show where they're echoed.
        assertEquals("sasl set-plain -network \"my net\" \"alice\" ••••••", maskBouncerSecrets("BouncerServ", sojuSaslCommand("my net", "alice", "pa ss")))
        assertEquals("network update \"libera\" -connect-command ••••••", maskBouncerSecrets("BouncerServ", sojuConnectCommandsCommand("libera", listOf("PRIVMSG NickServ :IDENTIFY pw"))))
    }

    @Test
    fun znclistModsIsReadAsZncWritesIt() {
        // ZNC's ListStyle rows: the name in bold, then ": args" only when there are some.
        fun read(vararg lines: String) = ZncPushSetup(ZncPushMode.NETWORK).also { s ->
            for (l in lines) s.readListModsLine(stripIrcFormatting(l))
        }
        val forUser = read("", "User modules:", "\u0002chansaver\u000f", "\u0002push\u000f", "", "Network modules:", "\u0002simple_away\u000f: -notimer")
        assertTrue(forUser.loadedForUser)
        assertFalse(forUser.loadedForNetwork)
        val forNetwork = read("Your user has no modules loaded.", "Network modules:", "\u0002push\u000f: x")
        assertTrue(forNetwork.loadedForNetwork)
        // A module whose name or arguments merely include the word isn't it.
        val neither = read("User modules:", "\u0002pushover\u000f", "\u0002perform\u000f: push this")
        assertFalse(neither.loadedForUser)
        // An empty network table is the last line.
        assertTrue(ZncPushSetup(ZncPushMode.NETWORK).readListModsLine("This network has no modules loaded."))
    }

    @Test
    fun sojuChannelOptionsSendOnlyWhatChanges() {
        assertEquals(null, sojuChannelUpdateCommand("#c"))
        assertEquals("channel update \"#c\" -relay-detached highlight -detach-after 1h30m",
            sojuChannelUpdateCommand("#c", relayDetached = "highlight", detachAfter = "1h30m"))
        assertTrue(isSojuDuration("0") && isSojuDuration("30m") && isSojuDuration("2.5h") && isSojuDuration("1h30m"))
        // soju's durations have no days, and no sign.
        assertFalse(isSojuDuration("1d") || isSojuDuration("-5m") || isSojuDuration("30"))
    }

    @Test
    fun sojuAdminCommandsAreAsSojusCodeTakesThem() {
        assertEquals("user create -username \"bob\" -password \"pw\" -admin", sojuUserCreateCommand("bob", "pw", admin = true))
        assertEquals("user update \"bob\" -enabled false", sojuUserEnableCommand("bob", false))
        // soju's token: the first three bytes of SHA-1("bob"), 48181acd22b3edaebc8a447868a7df7ce629920a.
        assertEquals("user delete \"bob\" 48181a", sojuUserDeleteCommand("bob"))
        assertEquals("server notice \"down at 10\"", sojuServerNoticeCommand("down at 10"))
        // The new user's password doesn't show where it's echoed.
        assertEquals("user create -username \"bob\" -password •••••• -admin", maskBouncerSecrets("BouncerServ", sojuUserCreateCommand("bob", "p w", true)))
    }

    @Test
    fun zncNetworksAreAddedAsZncTakesThem() {
        assertEquals("AddServer \$me libera irc.libera.chat +6697", zncAddServerCommand("libera", "irc.libera.chat", null, tls = true, password = null))
        assertEquals("AddServer \$me oftc irc.oftc.net 6667 pw", zncAddServerCommand("oftc", "irc.oftc.net", 6667, tls = false, password = "pw"))
        assertTrue(isZncNetworkName("libera_2") && !isZncNetworkName("my net") && !isZncNetworkName(""))
        // ZNC's isalnum is ASCII.
        assertFalse(isZncNetworkName("café"))
        assertTrue(isZncHost("irc.oftc.net") && !isZncHost("irc.oftc.net 7000") && !isZncHost(" "))
        // The server password doesn't show where the command is echoed.
        assertEquals("AddServer \$me oftc irc.oftc.net 6667 ••••••", maskBouncerSecrets("*controlpanel", "AddServer \$me oftc irc.oftc.net 6667 pw"))
        assertEquals("AddServer irc.oftc.net +6697 ••••••", maskBouncerSecrets("*status", "AddServer irc.oftc.net +6697 pw"))
        assertEquals("AddServer irc.oftc.net +6697", maskBouncerSecrets("*status", "AddServer irc.oftc.net +6697"))
    }

    @Test
    fun bouncerSecretsStayOutOfTheRawLogAndEchoes() {
        // The raw log and debug reports, outgoing.
        assertEquals("PRIVMSG BouncerServ :sasl set-plain -network \"n\" \"u\" ••••••",
            redactRawLine("PRIVMSG BouncerServ :sasl set-plain -network \"n\" \"u\" \"pw\""))
        assertEquals("PRIVMSG *push :set message_uri ••••••", redactRawLine("PRIVMSG *push :set message_uri https://x/?hxk=k"))
        // The same, sent as ZNC's own command, as Heidrun sends its module commands.
        assertEquals("ZNC *push set message_uri ••••••", redactRawLine("ZNC *push set message_uri https://x/?hxk=k"))
        assertEquals("ZNC *playback PLAY * 0", redactRawLine("ZNC *playback PLAY * 0"))
        // A /msg typed to the bouncer, as echoed in the buffer it was typed in.
        assertEquals("set secret ••••••", redactServiceText("*push", "set secret abc"))
        // controlpanel repeats the password in its answer, shown and logged.
        val reply = "Added IRC Server irc.oftc.net 6667 pw to network oftc for user me."
        assertEquals("Added IRC Server irc.oftc.net 6667 •••••• to network oftc for user me.", maskBouncerReply("*controlpanel", reply))
        assertEquals(":*controlpanel!znc@znc.in PRIVMSG me :Added IRC Server irc.oftc.net 6667 •••••• to network oftc for user me.",
            redactRawLine(":*controlpanel!znc@znc.in PRIVMSG me :$reply"))
        // Without a password, nothing to hide.
        assertEquals("Added IRC Server irc.oftc.net +6697 to network oftc for user me.",
            maskBouncerReply("*controlpanel", "Added IRC Server irc.oftc.net +6697 to network oftc for user me."))
    }

    @Test
    fun aLoadFailureIsMatchedToItsModule() {
        assertTrue(zncLoadFailed("Unable to load push: Unable to find module push.", "push"))
        assertTrue(zncLoadFailed("Unable to load module controlpanel: Module controlpanel aborted.", "controlpanel"))
        assertFalse(zncLoadFailed("Unable to load push: Access denied.", "controlpanel"))
        assertFalse(zncLoadFailed("Unable to load pushover: x", "push"))
    }

    @Test
    fun zncPushUriAsksForNoMessage() {
        assertFalse("{message}" in zncPushUri("https://push.example/up", "k", "n"))
    }

    @Test
    fun zncPushFormIsDecoded() {
        assertEquals(
            mapOf("hxk" to "k1", "hxn" to "net 1", "c" to "#chan", "n" to "alice"),
            parseZncPushForm("hxk=k1&hxn=net+1&c=%23chan&n=alice\n"),
        )
    }

    @Test
    fun zncPushFormSkipsBrokenFields() {
        assertEquals(mapOf("n" to "bob"), parseZncPushForm("=x&n=bob&c&m=%zz"))
    }

    private fun split(key: String) = key.substringBefore('|') to key.substringAfter('|')

    private fun state(
        connected: Boolean = true,
        detected: String? = null,
        kind: BouncerKind = BouncerKind.NONE,
        isBouncer: Boolean = false,
    ) = UiState(
        connections = mapOf("n" to NetConnState(connected = connected, detectedBouncer = detected)),
        networks = listOf(
            NetworkProfile(
                id = "n", name = "n", host = "h", port = 6697, useTls = true, allowInvalidCerts = false,
                nick = "me", altNick = null, username = "u", realname = "r",
                saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList(),
                isBouncer = isBouncer, bouncerKind = kind,
            ),
        ),
    )

    @Test
    fun detachIsOfferedForChannelsThroughZncOrSoju() {
        assertTrue(canDetach(state(detected = "ZNC"), "n|#a", ::split))
        assertTrue(canDetach(state(isBouncer = true, kind = BouncerKind.SOJU), "n|#a", ::split))
        assertTrue(canDetach(state(isBouncer = true, kind = BouncerKind.ZNC), "n|&local", ::split))
    }

    @Test
    fun detachIsNotOfferedOtherwise() {
        assertFalse("plain server", canDetach(state(), "n|#a", ::split))
        assertFalse("a query", canDetach(state(detected = "soju"), "n|alice", ::split))
        assertFalse("the server buffer", canDetach(state(detected = "soju"), "n|*server*", ::split))
        assertFalse("disconnected", canDetach(state(connected = false, detected = "soju"), "n|#a", ::split))
        assertFalse("unknown network", canDetach(state(detected = "soju"), "x|#a", ::split))
    }

    @Test
    fun zncPushUriAsksForTheTextOnlyWhenWanted() {
        assertEquals(
            "https://push.example/up?hxk=k&hxn=n&c={context}&n={nick}&m={message}",
            zncPushUri("https://push.example/up", "k", "n", withText = true),
        )
    }
}
