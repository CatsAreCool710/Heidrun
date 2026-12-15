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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** SCRAM-SHA-256 and SCRAM-SHA-512 against a server side built from the JDK's own PBKDF2. */
class ScramClientTest {

    private val b64 = Base64.getEncoder()

    /** What a server holding [password] expects as proof, and sends as its signature. */
    private fun server(hash: String, password: String, salt: ByteArray, iter: Int, authMessage: String): Pair<String, String> {
        val mac = "Hmac" + hash.replace("-", "")
        val bits = if (hash == "SHA-512") 512 else 256
        val salted = SecretKeyFactory.getInstance("PBKDF2With$mac")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, iter, bits)).encoded
        fun hmac(k: ByteArray, d: String) = Mac.getInstance(mac).apply { init(SecretKeySpec(k, mac)) }.doFinal(d.toByteArray())
        val clientKey = hmac(salted, "Client Key")
        val stored = MessageDigest.getInstance(hash).digest(clientKey)
        val sig = hmac(stored, authMessage)
        val proof = ByteArray(clientKey.size) { (clientKey[it].toInt() xor sig[it].toInt()).toByte() }
        return b64.encodeToString(proof) to b64.encodeToString(hmac(hmac(salted, "Server Key"), authMessage))
    }

    /**
     * A client part-way through with a server that knows [serverPassword]: it has sent its proof,
     * checked here, and waits for the server's last word. Returns it and the signature a server
     * knowing the password would send.
     */
    private fun upToTheProof(hash: String = "SHA-256", serverPassword: String = "pencil"): Pair<ScramSha256Client, String> {
        val salt = "saltysaltsalt123".toByteArray()
        val c = ScramSha256Client("user", "pencil", "clientnonce", hash = hash)
        val first = c.clientFirstMessage()
        val serverFirst = "r=clientnonceSERVERPART,s=${b64.encodeToString(salt)},i=4096"
        val final = (c.onServerMessage(serverFirst) as ScramNext.SendClientFinal).clientFinal
        val withoutProof = final.substringBefore(",p=")
        val authMessage = first.removePrefix("n,,") + "," + serverFirst + "," + withoutProof
        val (proof, serverSig) = server(hash, serverPassword, salt, 4096, authMessage)
        if (serverPassword == "pencil") assertEquals(proof, final.substringAfter(",p="))
        return c to serverSig
    }

    private fun roundTrip(hash: String) {
        val (c, serverSig) = upToTheProof(hash)
        assertEquals(ScramNext.Done(true), c.onServerMessage("v=$serverSig"))
    }

    @Test fun scramSha256() = roundTrip("SHA-256")

    @Test fun scramSha512() {
        roundTrip("SHA-512")
        // A SHA-512 proof is 64 bytes.
        val c = ScramSha256Client("u", "p", "n", hash = "SHA-512")
        c.clientFirstMessage()
        val final = (c.onServerMessage("r=nX,s=${b64.encodeToString(ByteArray(16))},i=4096") as ScramNext.SendClientFinal).clientFinal
        assertTrue(Base64.getDecoder().decode(final.substringAfter(",p=")).size == 64)
    }

    @Test
    fun theMostAthemeAllowsIsAccepted() {
        // Atheme's pbkdf2v2_rounds goes up to five million.
        val c = ScramSha256Client("u", "p", "n")
        c.clientFirstMessage()
        assertTrue(c.onServerMessage("r=nX,s=${b64.encodeToString(ByteArray(16))},i=5000000") is ScramNext.SendClientFinal)
    }

    @Test(timeout = 5_000)
    fun aServerAskingForEndlessWorkIsRefused() {
        // Two billion rounds would keep the phone busy for most of an hour.
        val c = ScramSha256Client("u", "p", "n")
        c.clientFirstMessage()
        assertEquals(ScramNext.Done(false), c.onServerMessage("r=nX,s=${b64.encodeToString(ByteArray(16))},i=2147483647"))
    }

    /** The signature is what proves the server knows the password: anyone else's is refused. */
    @Test
    fun aServerThatDoesntKnowThePasswordIsRefused() {
        val (c, wrong) = upToTheProof(serverPassword = "not pencil")
        val (_, right) = upToTheProof()
        assertTrue(wrong != right && wrong.length == right.length)
        assertEquals(ScramNext.Done(false), c.onServerMessage("v=$wrong"))
    }

    @Test
    fun aSignatureOffByOneCharacterIsRefused() {
        val (c, right) = upToTheProof()
        val off = (if (right[0] == 'A') 'B' else 'A') + right.drop(1)
        assertEquals(ScramNext.Done(false), c.onServerMessage("v=$off"))
    }

    @Test
    fun noSignatureAtAllIsRefused() {
        val (c, _) = upToTheProof()
        assertEquals(ScramNext.Done(false), c.onServerMessage("x=1"))
    }

    @Test
    fun anErrorFromTheServerIsAFailedLogin() {
        val (c, _) = upToTheProof()
        assertEquals(ScramNext.Done(false), c.onServerMessage("e=invalid-proof"))
        // Even beside the right signature.
        val (c2, right) = upToTheProof()
        assertEquals(ScramNext.Done(false), c2.onServerMessage("e=other-error,v=$right"))
    }

    /** RFC 5802: the server's nonce starts with the client's and adds its own. */
    @Test
    fun aNonceThatDoesntExtendOursIsRefused() {
        val salt = b64.encodeToString(ByteArray(16))
        for (nonce in listOf("someoneelseSERVERPART", "clientnonce", "clientnonc", "")) {
            val c = ScramSha256Client("u", "p", "clientnonce")
            c.clientFirstMessage()
            assertEquals(nonce, ScramNext.Done(false), c.onServerMessage("r=$nonce,s=$salt,i=4096"))
        }
    }

    /** RFC 7677 asks for at least 4096 iterations; fewer would make the password cheap to guess. */
    @Test
    fun tooFewIterationsAreRefused() {
        val salt = b64.encodeToString(ByteArray(16))
        for (iter in listOf("1", "0", "-1", "4095", "many")) {
            val c = ScramSha256Client("u", "p", "n")
            c.clientFirstMessage()
            assertEquals(iter, ScramNext.Done(false), c.onServerMessage("r=nX,s=$salt,i=$iter"))
        }
    }
}
