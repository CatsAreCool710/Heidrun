/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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


package fail.terrible.dev.heydrun

import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/** SASL ECDSA-NIST256P-CHALLENGE: the account name, then a signature of the challenge. */
class SaslEcdsaTest {

    private val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val harnesses = mutableListOf<IrcTestHarness>()

    @After
    fun tearDown() = harnesses.forEach { it.close() }

    @Test
    fun theChallengeIsSignedWithTheKey() {
        val server = FakeIrcServer("sasl=ECDSA-NIST256P-CHALLENGE", simulate = false)
        val client = IrcClient(IrcConfig(
            host = "127.0.0.1", port = server.port, useTls = false, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "u", realname = "r",
            sasl = SaslConfig.Enabled(SaslMechanism.ECDSA_NIST256P_CHALLENGE, "myaccount", null,
                ecdsaSign = { SaslEcdsaKeys.sign(kp.private, it) }),
        ))
        client.strings = { id, _ -> "s$id" }
        client.plurals = { id, q, _ -> "p$id/$q" }
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
        scope.launch { client.events().collect {} }
        try {
            assertEquals("AUTHENTICATE ECDSA-NIST256P-CHALLENGE", server.expect { it.startsWith("AUTHENTICATE") })
            server.send("AUTHENTICATE +")
            val name = server.expect { it.startsWith("AUTHENTICATE") }.removePrefix("AUTHENTICATE ")
            assertEquals("myaccount", String(Base64.getDecoder().decode(name)))
            val challenge = ByteArray(32) { it.toByte() }
            server.send("AUTHENTICATE " + Base64.getEncoder().encodeToString(challenge))
            val sig = Base64.getDecoder().decode(server.expect { it.startsWith("AUTHENTICATE") }.removePrefix("AUTHENTICATE "))
            val ok = Signature.getInstance("NONEwithECDSA").run {
                initVerify(kp.public)
                update(challenge)
                verify(sig)
            }
            assertTrue(ok)
        } finally {
            scope.cancel()
            client.forceClose()
            server.close()
        }
    }

    @Test
    fun loggingInAgainAfterRegistrationEndsNoNegotiation() {
        val h = IrcTestHarness("echo-message sasl=ECDSA-NIST256P-CHALLENGE", simulate = false).also { harnesses += it }
        assertTrue(h.client.hasCap("sasl"))
        val sasl = SaslConfig.Enabled(SaslMechanism.ECDSA_NIST256P_CHALLENGE, "acct", null,
            ecdsaSign = { SaslEcdsaKeys.sign(kp.private, it) })
        assertTrue(h.run { h.client.reauthenticate(sasl) })
        assertEquals("AUTHENTICATE ECDSA-NIST256P-CHALLENGE", h.server.expect { it.startsWith("AUTHENTICATE") })
        h.server.send("AUTHENTICATE +")
        h.server.expect { it.startsWith("AUTHENTICATE") }
        h.server.send("AUTHENTICATE " + Base64.getEncoder().encodeToString(ByteArray(32)))
        h.server.expect { it.startsWith("AUTHENTICATE") }
        h.server.send(":srv 903 me :SASL authentication successful")
        h.sync("loggedin")
        // Registration was over long ago: no second CAP END.
        assertTrue(h.server.pending().none { it == "CAP END" })
    }

    @Test
    fun thePublicKeyIsTheCompressedPoint() {
        val pub = kp.public as ECPublicKey
        val bytes = Base64.getDecoder().decode(SaslEcdsaKeys.compressed(pub))
        assertEquals(33, bytes.size)
        assertEquals(if (pub.w.affineY.testBit(0)) 3 else 2, bytes[0].toInt())
        assertEquals(pub.w.affineX, java.math.BigInteger(1, bytes.copyOfRange(1, 33)))
    }
}
