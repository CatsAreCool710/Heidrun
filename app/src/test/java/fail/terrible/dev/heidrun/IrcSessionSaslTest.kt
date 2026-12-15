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

import java.security.SecureRandom
import java.util.Base64
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SASL as the session plays it, line by line: which mechanism it uses of those the server offers,
 * when it won't, what it sends for PLAIN and EXTERNAL, and how each way of stopping still ends
 * capability negotiation so registration goes on, or quits where the network asks to be
 * disconnected if the login fails.
 */
class IrcSessionSaslTest {
    private val parser = IrcParser()

    private fun session(
        mechanism: SaslMechanism,
        password: String? = "hunter2",
        authcid: String? = null,
        tls: Boolean = true,
        invalidCerts: Boolean = false,
        username: String = "heidrun",
        disconnectOnFail: Boolean = false,
        bouncer: Boolean = false,
    ) = IrcSession(
        IrcConfig(
            host = "irc.example.net", port = if (tls) 6697 else 6667, useTls = tls, allowInvalidCerts = invalidCerts,
            nick = "me", altNick = null, username = username, realname = "Me",
            sasl = SaslConfig.Enabled(mechanism, authcid, password),
            saslDisconnectOnFail = disconnectOnFail, isBouncer = bouncer,
        ),
        SecureRandom(),
    ).apply { strings = { id, _ -> "#$id" } }

    private fun IrcSession.hear(line: String) = onMessage(parser.parse(line)!!)

    /** The server offers [sasl] (its cap value, or none) and acknowledges it: what the session does. */
    private fun IrcSession.offered(sasl: String?): List<IrcAction> {
        hear(":srv CAP * LS :" + (if (sasl == null) "sasl" else "sasl=$sasl"))
        return hear(":srv CAP * ACK :sasl")
    }

    private fun List<IrcAction>.sent() = filterIsInstance<IrcAction.Send>().map { it.line }
    private fun List<IrcAction>.said(id: Int) = any { (it is IrcAction.EmitError && it.text == "#$id") || (it is IrcAction.EmitStatus && it.text == "#$id") }
    private fun b64(s: String) = Base64.getEncoder().encodeToString(s.toByteArray())

    @Test
    fun theOneSetIsUsedWhereItsOffered() {
        assertEquals(listOf("AUTHENTICATE PLAIN"), session(SaslMechanism.PLAIN).offered("PLAIN,SCRAM-SHA-256").sent())
        assertEquals(listOf("AUTHENTICATE EXTERNAL"), session(SaslMechanism.EXTERNAL).offered(null).sent())
    }

    @Test
    fun plainBecomesScramWhereScramIsOffered() {
        val a = session(SaslMechanism.PLAIN).offered("SCRAM-SHA-256,SCRAM-SHA-512")
        assertEquals(listOf("AUTHENTICATE SCRAM-SHA-512"), a.sent())
        assertTrue(a.said(R.string.session_sasl_mech_upgraded))
        assertEquals(listOf("AUTHENTICATE SCRAM-SHA-256"), session(SaslMechanism.SCRAM_SHA_512).offered("SCRAM-SHA-256").sent())
    }

    @Test
    fun scramFallsBackToPlainOnlyOverCheckedTls() {
        val ok = session(SaslMechanism.SCRAM_SHA_256).offered("PLAIN")
        assertEquals(listOf("AUTHENTICATE PLAIN"), ok.sent())
        assertTrue(ok.said(R.string.session_sasl_mech_downgraded))

        val clear = session(SaslMechanism.SCRAM_SHA_256, tls = false).offered("PLAIN")
        assertEquals(listOf("CAP END"), clear.sent())
        assertTrue(clear.said(R.string.session_sasl_mech_no_downgrade_cleartext))

        val unchecked = session(SaslMechanism.SCRAM_SHA_256, invalidCerts = true).offered("PLAIN")
        assertEquals(listOf("CAP END"), unchecked.sent())
        assertTrue(unchecked.said(R.string.session_sasl_mech_no_downgrade_unverified))
    }

    @Test
    fun externalIsNeverSwappedForAnother() {
        val a = session(SaslMechanism.EXTERNAL).offered("PLAIN,SCRAM-SHA-256")
        assertEquals(listOf("CAP END"), a.sent())
        assertTrue(a.said(R.string.session_sasl_mech_unavailable))
        assertEquals(listOf("CAP END"), session(SaslMechanism.PLAIN).offered("EXTERNAL").sent())
    }

    @Test
    fun plainSendsTheLoginOverTls() {
        val s = session(SaslMechanism.PLAIN, authcid = "acct")
        s.offered("PLAIN")
        assertEquals(listOf("AUTHENTICATE " + b64("\u0000acct\u0000hunter2")), s.hear("AUTHENTICATE +").sent())
    }

    @Test
    fun withoutAnAccountNamePlainUsesTheUsernameOrElseTheNick() {
        val nick = session(SaslMechanism.PLAIN)
        nick.offered("PLAIN")
        assertEquals(listOf("AUTHENTICATE " + b64("\u0000me\u0000hunter2")), nick.hear("AUTHENTICATE +").sent())
        val user = session(SaslMechanism.PLAIN, username = "alice")
        user.offered("PLAIN")
        assertEquals(listOf("AUTHENTICATE " + b64("\u0000alice\u0000hunter2")), user.hear("AUTHENTICATE +").sent())
    }

    @Test
    fun aLongLoginIsSentIn400ByteLinesEndingWithAPlusWhenItFillsTheLast() {
        // "\0me\0" and the password, 300 bytes in all: 400 characters of base64 exactly.
        val s = session(SaslMechanism.PLAIN, password = "p".repeat(296))
        s.offered("PLAIN")
        val sent = s.hear("AUTHENTICATE +").sent()
        assertEquals(2, sent.size)
        assertEquals(400, sent[0].removePrefix("AUTHENTICATE ").length)
        assertEquals("AUTHENTICATE +", sent[1])
        val longer = session(SaslMechanism.PLAIN, password = "p".repeat(400))
        longer.offered("PLAIN")
        val lines = longer.hear("AUTHENTICATE +").sent().map { it.removePrefix("AUTHENTICATE ") }
        assertEquals(b64("\u0000me\u0000" + "p".repeat(400)), lines.joinToString(""))
        assertTrue(lines.dropLast(1).all { it.length == 400 } && lines.last().length < 400)
    }

    @Test
    fun plainWithoutTlsOrAPasswordStopsAndRegistrationGoesOn() {
        for (s in listOf(session(SaslMechanism.PLAIN, tls = false), session(SaslMechanism.PLAIN, password = ""))) {
            s.offered("PLAIN")
            val a = s.hear("AUTHENTICATE +")
            assertEquals(listOf("AUTHENTICATE *", "CAP END"), a.sent())
            assertTrue(a.none { it is IrcAction.Send && "hunter2" in it.line })
        }
    }

    @Test
    fun scramWithoutAPasswordStops() {
        val s = session(SaslMechanism.SCRAM_SHA_256, password = null)
        s.offered("SCRAM-SHA-256")
        val a = s.hear("AUTHENTICATE +")
        assertEquals(listOf("AUTHENTICATE *", "CAP END"), a.sent())
        assertTrue(a.said(R.string.session_sasl_scram_no_pw))
    }

    @Test
    fun externalAnswersWithAnEmptyResponse() {
        val s = session(SaslMechanism.EXTERNAL, password = null)
        s.offered("EXTERNAL")
        assertEquals(listOf("AUTHENTICATE +"), s.hear("AUTHENTICATE +").sent())
    }

    @Test
    fun theServerStoppingItOrSayingSomethingElseEndsIt() {
        val aborted = session(SaslMechanism.PLAIN)
        aborted.offered("PLAIN")
        val a = aborted.hear("AUTHENTICATE *")
        assertEquals(listOf("CAP END"), a.sent())
        assertTrue(a.said(R.string.session_sasl_plain_aborted))

        val odd = session(SaslMechanism.PLAIN)
        odd.offered("PLAIN")
        val b = odd.hear("AUTHENTICATE Zm9v")
        assertEquals(listOf("AUTHENTICATE *", "CAP END"), b.sent())

        val ext = session(SaslMechanism.EXTERNAL)
        ext.offered("EXTERNAL")
        assertEquals(listOf("AUTHENTICATE *", "CAP END"), ext.hear("AUTHENTICATE Zm9v").sent())
    }

    @Test
    fun plainSendsTheLoginAsTyped() {
        // Servers compare PLAIN's password as it was set, so it isn't changed on the way: a
        // Roman numeral four stays one, and a Hebrew word with digits after it is sent at all.
        for (pw in listOf("pass\u2163", "\u05E9\u05DC\u05D5\u05DD123", "caf\u0065\u0301", "a\u00A0b")) {
            val s = session(SaslMechanism.PLAIN, authcid = "acct", password = pw)
            s.offered("PLAIN")
            assertEquals(pw, listOf("AUTHENTICATE " + b64("\u0000acct\u0000$pw")), s.hear("AUTHENTICATE +").sent())
        }
    }

    @Test
    fun anAccountNameThatCantBeSentStopsCleanly() {
        // A NUL would end the field early, and the rest be read as the password.
        val s = session(SaslMechanism.PLAIN, authcid = "bad\u0000name")
        s.offered("PLAIN")
        val a = s.hear("AUTHENTICATE +")
        assertEquals(listOf("AUTHENTICATE *", "CAP END"), a.sent())
        assertTrue(a.said(R.string.session_sasl_prep_failed))
    }

    /** Quit, with the login said to have failed, and registration not ended. */
    private fun quits(a: List<IrcAction>) {
        assertEquals(a.sent().toString(), "QUIT", a.sent().lastOrNull())
        assertTrue(a.sent().none { it == "CAP END" })
        assertEquals(1, a.count { it is IrcAction.EmitAuthFailed })
    }

    @Test
    fun withDisconnectOnFailALoginStoppedHereQuitsRatherThanRegistering() {
        val noPassword = session(SaslMechanism.PLAIN, password = "", disconnectOnFail = true)
        noPassword.offered("PLAIN")
        quits(noPassword.hear("AUTHENTICATE +"))

        val noTls = session(SaslMechanism.PLAIN, tls = false, disconnectOnFail = true)
        noTls.offered("PLAIN")
        quits(noTls.hear("AUTHENTICATE +"))

        quits(session(SaslMechanism.EXTERNAL, disconnectOnFail = true).offered("PLAIN"))
        quits(session(SaslMechanism.SCRAM_SHA_256, tls = false, disconnectOnFail = true).offered("PLAIN"))
    }

    @Test
    fun withDisconnectOnFailTheServerStoppingTheLoginQuits() {
        val aborted = session(SaslMechanism.PLAIN, disconnectOnFail = true)
        aborted.offered("PLAIN")
        quits(aborted.hear("AUTHENTICATE *"))

        val odd = session(SaslMechanism.PLAIN, disconnectOnFail = true)
        odd.offered("PLAIN")
        quits(odd.hear("AUTHENTICATE Zm9v"))

        val other = session(SaslMechanism.PLAIN, disconnectOnFail = true)
        other.offered(null)
        quits(other.hear(":srv 908 me SCRAM-SHA-256 :are available SASL mechanisms"))
    }

    @Test
    fun withDisconnectOnFailAServerWithoutSaslIsQuit() {
        val s = session(SaslMechanism.PLAIN, disconnectOnFail = true)
        s.hear(":srv CAP * LS :echo-message server-time")
        val a = s.hear(":srv CAP * ACK :echo-message server-time")
        quits(a)
        assertTrue(a.said(R.string.session_sasl_not_offered))

        // Nothing it asks for at all, so there's no answer to wait for.
        val bare = session(SaslMechanism.PLAIN, disconnectOnFail = true)
        quits(bare.hear(":srv CAP * LS :example.org/unknown"))

        // Refused when asked for.
        val refused = session(SaslMechanism.PLAIN, disconnectOnFail = true)
        refused.hear(":srv CAP * LS :sasl")
        quits(refused.hear(":srv CAP * NAK :sasl"))
    }

    @Test
    fun withDisconnectOnFailAServerThatIgnoresCapIsQuitAtItsWelcome() {
        // A server without CAP answers it as an unknown command and welcomes us: no login.
        val s = session(SaslMechanism.PLAIN, disconnectOnFail = true)
        assertTrue(s.hear(":srv 421 * CAP :Unknown command").isEmpty())
        val a = s.hear(":srv 001 me :Welcome")
        quits(a)
        assertTrue(a.said(R.string.session_sasl_not_offered))

        // Without the switch, registering goes on.
        val stays = session(SaslMechanism.PLAIN)
        stays.hear(":srv 421 * CAP :Unknown command")
        assertTrue(stays.hear(":srv 001 me :Welcome").isEmpty())

        // Nor does a welcome after a login that succeeded quit.
        val ok = session(SaslMechanism.PLAIN, disconnectOnFail = true)
        ok.offered("PLAIN")
        ok.hear("AUTHENTICATE +")
        ok.hear(":srv 903 me :SASL authentication successful")
        assertTrue(ok.hear(":srv 001 me :Welcome").sent().isEmpty())
    }

    @Test
    fun aServerThatIgnoresCapDoesntGetUsRegisteredWithoutTheLogin() {
        // The whole client: it quits at the welcome, and nothing counts it as registered.
        val server = java.net.ServerSocket(0)
        val received = java.util.concurrent.LinkedBlockingQueue<String>()
        kotlin.concurrent.thread(isDaemon = true) {
            runCatching {
                server.accept().use { s ->
                    val input = s.getInputStream().bufferedReader()
                    val out = s.getOutputStream().bufferedWriter()
                    fun say(line: String) { out.write(line + "\r\n"); out.flush() }
                    while (true) {
                        val line = input.readLine() ?: break
                        received.add(line)
                        if (line.startsWith("CAP ")) say(":srv 421 * CAP :Unknown command")
                        if (line.startsWith("USER ")) {
                            say(":srv 001 me :Welcome")
                            say(":srv 005 me CHANTYPES=# :are supported")
                            say(":srv 376 me :End of MOTD")
                        }
                        if (line == "QUIT") break
                    }
                }
            }
        }
        val client = IrcClient(IrcConfig(
            host = "127.0.0.1", port = server.localPort, useTls = false, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r",
            sasl = SaslConfig.Enabled(SaslMechanism.PLAIN, null, "hunter2"), saslDisconnectOnFail = true,
        ))
        client.strings = { id, _ -> "s$id" }
        client.plurals = { id, q, _ -> "p$id/$q" }
        val events = java.util.concurrent.CopyOnWriteArrayList<IrcEvent>()
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
        scope.launch { client.events().collect { events.add(it) } }
        try {
            val deadline = System.currentTimeMillis() + TEST_TIMEOUT_MS
            var quit = false
            while (!quit && System.currentTimeMillis() < deadline) {
                quit = received.poll(100, java.util.concurrent.TimeUnit.MILLISECONDS) == "QUIT"
            }
            assertTrue(quit)
            while (events.none { it is IrcEvent.AuthFailed } && System.currentTimeMillis() < deadline) Thread.sleep(10)
            assertTrue(events.any { it is IrcEvent.AuthFailed })
            // The welcome's handling is done by now; give it a moment all the same.
            Thread.sleep(300)
            assertTrue(events.none { it is IrcEvent.Registered })
        } finally {
            scope.cancel()
            client.forceClose()
            server.close()
        }
    }

    @Test
    fun withDisconnectOnFailALoginThatSucceedsRegisters() {
        val s = session(SaslMechanism.PLAIN, disconnectOnFail = true)
        s.offered("PLAIN")
        s.hear("AUTHENTICATE +")
        assertEquals(listOf("CAP END"), s.hear(":srv 903 me :SASL authentication successful").sent())
    }

    @Test
    fun aBouncerIsLeftToDropTheConnectionItself() {
        val s = session(SaslMechanism.PLAIN, password = "", disconnectOnFail = true, bouncer = true)
        s.offered("PLAIN")
        val a = s.hear("AUTHENTICATE +").sent()
        assertEquals("CAP END", a.last())
        assertTrue(a.none { it == "QUIT" })
    }

    @Test
    fun scramSuccessBeforeTheServerProvedItselfIsAFailedLogin() {
        // A 903 after the first SCRAM step: nothing has shown the server knows the password.
        val s = session(SaslMechanism.SCRAM_SHA_256, disconnectOnFail = true)
        s.offered("SCRAM-SHA-256")
        s.hear("AUTHENTICATE +")
        val a = s.hear(":srv 903 me :SASL authentication successful")
        quits(a)
        assertTrue(a.said(R.string.session_scram_sig_failed))

        // Carrying on without the login where the network says to, but not as logged in.
        val off = session(SaslMechanism.SCRAM_SHA_256)
        off.offered("SCRAM-SHA-256")
        off.hear("AUTHENTICATE +")
        val b = off.hear(":srv 903 me :SASL authentication successful")
        assertEquals(listOf("CAP END"), b.sent())
        assertEquals(1, b.count { it is IrcAction.EmitAuthFailed })
        assertTrue(b.none { it is IrcAction.EmitStatus && it.text == "#${R.string.session_sasl_success}" })
    }
}
