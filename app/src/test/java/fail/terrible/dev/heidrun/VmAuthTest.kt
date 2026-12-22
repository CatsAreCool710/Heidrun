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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Logging in: SASL, and NickServ answered with the service auth command, against the test
 * server's services in the words of Atheme, Anope and Ergo.
 */
class VmAuthTest : VmTest() {
    private fun VmHarness.account() = vm.state.value.connections[netId]?.myAccount

    private fun sasl(mechanism: SaslMechanism, password: String) = app(
        caps = "echo-message sasl=PLAIN,SCRAM-SHA-256",
        profile = { copy(saslEnabled = true, saslMechanism = mechanism, saslAuthcid = "me", saslPassword = password) },
        network = { account("me", "hunter2") },
        // A failed login, PLAIN refused without TLS among them, quits before the welcome.
        registers = mechanism != SaslMechanism.PLAIN && password == "hunter2",
    )

    @Test
    fun aPasswordWhoseKeyIsGoneIsSaid() {
        // As after a screen lock change can: what the keystore kept can't be read again.
        val h = app()
        h.repo.secretStore.setServerPassword(h.netId, "server-pw")
        h.repo.secretStore.setProxyPassword(h.netId, "proxy-pw")
        h.repo.secretStore.setNickServPassword(h.netId, "nickserv-pw")
        java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry("heidrun_secrets_aesgcm_v1")
        // Read, as connecting reads them: gone, and each said in the network's server buffer.
        assertNull(h.repo.secretStore.getServerPassword(h.netId))
        assertNull(h.repo.secretStore.getProxyPassword(h.netId))
        assertNull(h.repo.secretStore.getNickServPassword(h.netId))
        for (res in listOf(R.string.vm_server_password_lost, R.string.vm_proxy_password_lost, R.string.vm_nickserv_password_lost)) {
            val said = h.ctx.getString(res)
            h.waitFor { h.lines("*server*").any { said in it } }
        }
    }

    /**
     * A SASL password whose Keystore key is gone, as after a screen lock change, is said in the
     * server buffer as the network connects, and removed, so it isn't said again.
     */
    @Test
    fun aSaslPasswordWhoseKeyIsGoneIsSaidAndRemoved() {
        val h = sasl(SaslMechanism.SCRAM_SHA_256, "hunter2")
        h.waitFor { h.account() == "me" }
        h.suspending { h.vm.disconnectNetwork(h.netId).join() }
        h.waitFor { h.vm.state.value.connections[h.netId]?.connected != true }
        java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry("heidrun_secrets_aesgcm_v1")
        val said = h.ctx.getString(R.string.vm_sasl_keystore_invalid)
        h.vm.connectNetwork(h.netId)
        h.waitFor { h.lines("*server*").any { said in it } }
        assertEquals(fail.terrible.dev.heidrun.data.SecretStore.SecretResult.NotSet, h.repo.secretStore.getSaslPasswordResult(h.netId))
    }

    @Test
    fun plainIsRefusedWithoutTlsAndThePasswordNeverSent() {
        val h = sasl(SaslMechanism.PLAIN, "hunter2")
        h.sent { it == "AUTHENTICATE *" }
        val credentials = java.util.Base64.getEncoder().encodeToString("me\u0000me\u0000hunter2".toByteArray())
        assertTrue(h.server.pending().none { "hunter2" in it || credentials in it })
        assertEquals(null, h.account())
    }

    @Test
    fun scramLogsInWithoutSendingThePassword() {
        val h = sasl(SaslMechanism.SCRAM_SHA_256, "hunter2")
        h.waitFor { h.account() == "me" }
        assertEquals("me", h.server.state.loggedInAs)
        assertTrue(h.server.pending().any { it == "AUTHENTICATE SCRAM-SHA-256" })
        assertTrue(h.server.pending().none { "hunter2" in it })
    }

    @Test
    fun aWrongScramPasswordSaysLoginFailed() {
        val h = sasl(SaslMechanism.SCRAM_SHA_256, "wrong")
        h.waitFor { h.notifications().any { "Login failed" in it || "login failed" in it.lowercase() } || h.lines("*server*").any { "rejected" in it.lowercase() } }
        assertEquals(null, h.account())
        assertEquals(null, h.server.state.loggedInAs)
    }

    /** A wrong SCRAM password on a network that joins #c, disconnecting on failure or not. */
    private fun failingSasl(disconnect: Boolean) = app(
        caps = "echo-message sasl=SCRAM-SHA-256",
        profile = {
            copy(
                saslEnabled = true, saslMechanism = SaslMechanism.SCRAM_SHA_256, saslAuthcid = "me", saslPassword = "wrong",
                saslDisconnectOnFail = disconnect, autoJoin = listOf(AutoJoinChannel("#c")),
            )
        },
        network = { account("me", "hunter2") },
        registers = !disconnect,
    )

    @Test
    fun aFailedSaslLoginDisconnectsBeforeRegistering() {
        val h = failingSasl(disconnect = true)
        h.sent { it.startsWith("QUIT") }
        h.waitFor { h.netId in h.vm.authBlockedReconnect }
        // Registration never ended, so nothing was joined without the login's cloak.
        assertTrue(h.server.pending().toString(), h.server.pending().none { it == "CAP END" || it.startsWith("JOIN") })
    }

    @Test
    fun aFailedSaslLoginCanCarryOnWithoutIt() {
        val h = failingSasl(disconnect = false)
        h.sent { it == "JOIN #c" }
        assertTrue(h.server.pending().none { it.startsWith("QUIT") })
        assertFalse(h.netId in h.vm.authBlockedReconnect)
        assertEquals(null, h.account())
    }

    @Test
    fun aSaslUsernameOtherThanTheNickOnBitlBeeIsAFailedLogin() {
        // BitlBee answers it with 902 alone, so nothing else ends the exchange.
        val h = app(
            caps = "echo-message sasl=SCRAM-SHA-256",
            profile = {
                copy(saslEnabled = true, saslMechanism = SaslMechanism.SCRAM_SHA_256, saslAuthcid = "other", saslPassword = "hunter2",
                    saslDisconnectOnFail = false)
            },
            network = { account("other", "hunter2"); saslNickOnly = true },
        )
        // Said, and the connection carries on without the login, as the profile asks.
        h.waitFor { h.lines("*server*").any { "Your SASL username does not match your nickname" in it } }
        assertTrue(h.vm.runtimes[h.netId]?.client?.registered == true)
        assertEquals(null, h.account())
    }

    /** QuakeNet, with Q's AUTH as the Service auth command. */
    private fun quakeNet(password: String) = app(
        soundGate = everySound,
        profile = { copy(serviceAuthCommand = "/msg Q@CServe.quakenet.org AUTH me $password", autoJoin = listOf(AutoJoinChannel("#c"))) },
        network = { quakeNetQ = true; account("me", "hunter2") },
        settings = { copy(appSoundsEnabled = true) },
    )

    @Test
    fun qIsAnsweredByChallengeAuthWithoutThePassword() {
        val h = quakeNet("hunter2")
        h.waitFor { h.server.state.loggedInAs == "me" }
        h.waitFor { h.played(AppSound.IDENTIFIED) }
        h.sent { it == "JOIN #c" }
        val sent = h.server.pending()
        assertTrue(sent.toString(), sent.any { it == "PRIVMSG Q@CServe.quakenet.org :CHALLENGE" })
        assertTrue(sent.toString(), sent.any { it.startsWith("PRIVMSG Q@CServe.quakenet.org :CHALLENGEAUTH me ") && it.endsWith(" HMAC-SHA-256") })
        assertTrue(sent.none { "hunter2" in it })
    }

    @Test
    fun aWrongQPasswordSoundsAsFailed() {
        val h = quakeNet("wrong")
        h.waitFor { h.played(AppSound.IDENTIFY_FAILED) }
        assertEquals(null, h.server.state.loggedInAs)
        assertTrue(h.server.pending().none { "wrong" in it })
    }

    /** Your nick is registered, and no login is set for the network. */
    private fun noLogin() = app(network = { services = FakeIrcState.Services.ATHEME; account("me", "hunter2") })

    private fun VmHarness.offered() = vm.state.value.identifyPrompts.any { it.netId == netId && it.nick == "me" }
    private fun VmHarness.profile() = vm.state.value.networks.first { it.id == netId }

    @Test
    fun nickServAskingOffersToIdentify() {
        val h = noLogin()
        h.waitFor { h.offered() }
        h.vm.answerIdentify("hunter2", save = false)
        h.sent { it == "PRIVMSG NickServ :IDENTIFY me hunter2" }
        h.waitFor { h.server.state.loggedInAs == "me" }
        assertFalse(h.offered())
        assertEquals(null, h.profile().serviceAuthCommand)
        assertEquals(null, h.repo.secretStore.getNickServPassword(h.netId))
        assertFalse(h.profile().saslEnabled)
    }

    @Test
    fun theOfferCanSaveTheLoginForNextTime() {
        val h = noLogin()
        h.waitFor { h.offered() }
        h.vm.answerIdentify("hunter2", save = true)
        // Without TLS, as the NickServ password, since SASL PLAIN isn't sent in the clear.
        h.waitFor { h.repo.secretStore.getNickServPassword(h.netId) == "hunter2" }
        assertEquals(null, h.profile().serviceAuthCommand)
        h.waitFor { h.server.state.loggedInAs == "me" }
    }

    @Test
    fun notNowIsntAskedAgainOnThisConnection() {
        val h = noLogin()
        h.waitFor { h.offered() }
        h.vm.answerIdentify(null, save = false)
        h.hear(":NickServ!NickServ@services.test NOTICE me :This nickname is registered. Please choose a different nickname, or identify via \u0002/msg NickServ IDENTIFY me <password>\u0002")
        assertFalse(h.offered())
        assertTrue(h.server.pending().none { it.startsWith("PRIVMSG NickServ") })
    }

    @Test
    fun withALoginSetThereIsNoOffer() {
        val h = identifying(FakeIrcState.Services.ATHEME)
        h.waitFor { h.played(AppSound.IDENTIFIED) }
        h.hear(":srv NOTICE me :settled")
        assertFalse(h.offered())
    }

    @Test
    fun aNickServFromElsewhereIsntOffered() {
        val h = app(profile = { copy(nickServHost = "services.test") })
        h.hear(":NickServ!evil@else.test NOTICE me :This nickname is registered. Please choose a different nickname, or identify via \u0002/msg NickServ IDENTIFY me <password>\u0002")
        h.hear(":srv NOTICE me :settled")
        assertFalse(h.offered())
    }

    /** A registered nick on a network with [services], identified by the service auth command. */
    /** Each step's sound however soon the services answer, as these are about which sound it is. */
    private val everySound = SoundGateSettings(soundGapMs = 0)

    private fun identifying(services: FakeIrcState.Services, password: String = "hunter2") = app(
        soundGate = everySound,
        profile = {
            copy(
                serviceAuthCommand = "/msg NickServ IDENTIFY me $password",
                autoJoin = listOf(AutoJoinChannel("#c")),
            )
        },
        network = { this.services = services; account("me", "hunter2") },
        settings = { copy(appSoundsEnabled = true) },
    )

    @Test
    fun theServiceAuthCommandIdentifiesBeforeJoiningOnAtheme() {
        val h = identifying(FakeIrcState.Services.ATHEME)
        h.sent { it == "JOIN #c" }
        val sent = h.server.pending()
        val identify = sent.indexOf("PRIVMSG NickServ :IDENTIFY me hunter2")
        assertTrue(sent.toString(), identify >= 0 && identify < sent.indexOf("JOIN #c"))
        h.waitFor { h.server.state.loggedInAs == "me" }
        h.waitFor { h.played(AppSound.IDENTIFIED) }
        // NickServ's prompt was answered rather than left to say it again.
        assertTrue(h.lines("*server*").any { "This nickname is registered" in it })
    }

    @Test
    fun theNickServPasswordIdentifiesBeforeJoining() {
        val h = app(
            profile = { copy(nickServPassword = "hunter2", autoJoin = listOf(AutoJoinChannel("#c"))) },
            network = { services = FakeIrcState.Services.ATHEME; account("me", "hunter2") },
        )
        h.sent { it == "JOIN #c" }
        val sent = h.server.pending()
        val identify = sent.indexOf("PRIVMSG NickServ :IDENTIFY me hunter2")
        assertTrue(sent.toString(), identify >= 0 && identify < sent.indexOf("JOIN #c"))
        h.waitFor { h.server.state.loggedInAs == "me" }
    }

    @Test
    fun loggedInBySaslTheNickServPasswordIsntSentToo() {
        // As HexChat, which logs in one way: NickServ would only say you're logged in already.
        val h = app(
            caps = "echo-message sasl=SCRAM-SHA-256",
            profile = {
                copy(
                    saslEnabled = true, saslMechanism = SaslMechanism.SCRAM_SHA_256, saslAuthcid = "me", saslPassword = "hunter2",
                    nickServPassword = "hunter2", autoJoin = listOf(AutoJoinChannel("#c")),
                )
            },
            network = { services = FakeIrcState.Services.ATHEME; account("me", "hunter2") },
        )
        h.sent { it == "JOIN #c" }
        assertTrue(h.server.pending().none { "IDENTIFY" in it })
    }

    @Test
    fun asLoggedOutTheTrustedNickServIsAnsweredAgain() {
        val h = app(
            profile = { copy(nickServPassword = "hunter2") },
            network = { services = FakeIrcState.Services.ATHEME; account("me", "hunter2") },
        )
        h.waitFor { h.server.state.loggedInAs == "me" }
        val identify = "PRIVMSG NickServ :IDENTIFY me hunter2"
        // Services restarted and ask again; the last try was long enough ago. (Logged in by
        // NickServ alone, with no 900, the connection has no account to say it's logged in.)
        // Services' own asking on connecting is handled first, inside the gap.
        h.hear(":srv NOTICE me :settled")
        h.vm.serviceAuthSentAtMs.clear()
        assertEquals(1, h.server.pending().count { it == identify })
        // Someone else using the nick NickServ while services were away isn't sent the password.
        h.hear(":NickServ!imposter@elsewhere.example NOTICE me :This nickname is registered. Please choose a different nickname, or identify via /msg NickServ IDENTIFY me <password>")
        assertEquals(1, h.server.pending().count { it == identify })
        h.hear(":NickServ!NickServ@services.test NOTICE me :This nickname is registered. Please choose a different nickname, or identify via /msg NickServ IDENTIFY me <password>")
        h.waitFor { h.server.pending().count { it == identify } == 2 }
        assertTrue(h.lines("*server*").any { h.ctx.getString(R.string.vm_identifying_again) in it })
    }

    @Test
    fun authServIsLearnedAndAddsACertificateItsOwnWay() {
        val h = app()
        assertEquals("NickServ", h.vm.accountService(h.netId))
        assertTrue(h.vm.addCertToServices(h.netId, "ab12", "NickServ"))
        h.sent { it == "PRIVMSG NickServ :CERT ADD ab12" }
        // srvx and X3's AuthServ, once it has said something here.
        h.hear(":AuthServ!AuthServ@services.example NOTICE me :You are not authenticated with AuthServ.")
        assertEquals("AuthServ", h.vm.accountService(h.netId))
        assertTrue(h.vm.addCertToServices(h.netId, "ab12", h.vm.accountService(h.netId)))
        h.sent { it == "PRIVMSG AuthServ :ADDCERTFP ab12" }
    }

    @Test
    fun theNickServPasswordGoesBeforeTheCustomCommand() {
        val h = app(
            profile = { copy(nickServPassword = "hunter2", serviceAuthCommand = "/msg NickServ IDENTIFY me wrong") },
            network = { services = FakeIrcState.Services.ATHEME; account("me", "hunter2") },
        )
        h.waitFor { h.server.state.loggedInAs == "me" }
        assertFalse(h.server.pending().toString(), h.server.pending().any { "wrong" in it })
    }

    @Test
    fun aWrongPasswordSoundsAsFailedOnEachServices() {
        for (s in FakeIrcState.Services.entries) {
            val h = identifying(s, password = "wrong")
            h.waitFor { h.played(AppSound.IDENTIFY_FAILED) }
            assertFalse(s.name, h.played(AppSound.IDENTIFIED))
            h.close()
        }
    }

    @Test
    fun anopeAndErgoIdentifyToo() {
        for (s in listOf(FakeIrcState.Services.ANOPE, FakeIrcState.Services.ERGO)) {
            val h = identifying(s)
            h.waitFor { h.server.state.loggedInAs == "me" }
            h.waitFor { h.played(AppSound.IDENTIFIED) }
            h.close()
        }
    }

    /** As [identifying], with NickServ slow to answer until the test releases it. */
    private fun slowNickServ(password: String = "hunter2") = app(
        profile = { copy(serviceAuthCommand = "/msg NickServ IDENTIFY me $password", autoJoin = listOf(AutoJoinChannel("#c"))) },
        network = { services = FakeIrcState.Services.ATHEME; account("me", "hunter2"); holdNickServ = true },
    )

    /** [ms] pass on Android's clock, with what was due meanwhile run. */
    private fun VmHarness.later(ms: Long) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
        hear(":srv NOTICE me :later")
    }

    @Test
    fun channelsWaitForNickServToSayYoureIdentified() {
        val h = slowNickServ()
        h.sent { it == "PRIVMSG NickServ :IDENTIFY me hunter2" }
        h.later(3000)
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("JOIN") })
        h.server.releaseNickServ()
        h.sent { it == "JOIN #c" }
    }

    @Test
    fun aWrongPasswordJoinsAtOnceToo() {
        val h = slowNickServ(password = "wrong")
        h.sent { it.startsWith("PRIVMSG NickServ :IDENTIFY") }
        h.server.releaseNickServ()
        h.sent { it == "JOIN #c" }
    }

    @Test
    fun aSilentNickServIsWaitedForOnlyAWhile() {
        val h = slowNickServ()
        h.sent { it.startsWith("PRIVMSG NickServ :IDENTIFY") }
        h.later(5000)
        assertTrue(h.server.pending().none { it.startsWith("JOIN") })
        h.later(6000)
        h.sent { it == "JOIN #c" }
    }

    /**
     * An old session of yours holds your nick, as after a reconnect, so you're in as me2, logged
     * in by SASL ([sasl]) or not.
     */
    private fun nickHeld(services: FakeIrcState.Services, sasl: Boolean = true) = app(
        caps = "echo-message sasl=SCRAM-SHA-256",
        profile = {
            copy(altNick = "me2").let {
                if (sasl) it.copy(saslEnabled = true, saslMechanism = SaslMechanism.SCRAM_SHA_256, saslAuthcid = "me", saslPassword = "hunter2") else it
            }
        },
        network = { this.services = services; account("me", "hunter2"); user("me") },
        settings = { copy(nickRegainEnabled = true) },
    )

    private fun VmHarness.nick() = vm.state.value.connections[netId]?.myNick

    /** Welcomed on the fallback nick: until the welcome is handled, the state shows the one configured. */
    private fun VmHarness.onFallback() = waitFor { nick() == "me2" }

    @Test
    fun nickServIsntAsked() {
        val h = nickHeld(FakeIrcState.Services.ATHEME)
        h.sent { it == "NICK me" }
        val until = System.currentTimeMillis() + 6_000
        h.waitFor(10_000) { System.currentTimeMillis() > until }
        assertTrue(h.server.pending().none { "GHOST" in it || "RECOVER" in it })
        assertEquals("me2", h.nick())
    }

    @Test
    fun withoutServicesThereIsNoPrompt() {
        val h = app(profile = { copy(autoJoin = listOf(AutoJoinChannel("#c"))) })
        h.sent { it == "JOIN #c" }
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.lines("*server*").none { "nickname is registered" in it.lowercase() })
    }

    @Test
    fun aServerWithoutSaslIsQuitRatherThanJoinedWithoutTheLogin() {
        val h = app(
            caps = "echo-message",
            profile = {
                copy(saslEnabled = true, saslMechanism = SaslMechanism.SCRAM_SHA_256, saslAuthcid = "me", saslPassword = "hunter2",
                    autoJoin = listOf(AutoJoinChannel("#c")))
            },
            registers = false,
        )
        h.sent { it.startsWith("QUIT") }
        h.waitFor { h.netId in h.vm.authBlockedReconnect }
        assertTrue(h.server.pending().toString(), h.server.pending().none { it == "CAP END" || it.startsWith("JOIN") })
    }

    @Test
    fun withDisconnectOffAServerWithoutSaslIsJoinedWithoutTheLogin() {
        val h = app(
            caps = "echo-message",
            profile = {
                copy(saslEnabled = true, saslMechanism = SaslMechanism.SCRAM_SHA_256, saslAuthcid = "me", saslPassword = "hunter2",
                    saslDisconnectOnFail = false, autoJoin = listOf(AutoJoinChannel("#c")))
            },
        )
        h.sent { it == "JOIN #c" }
        assertTrue(h.server.pending().none { it.startsWith("QUIT") })
    }
}
