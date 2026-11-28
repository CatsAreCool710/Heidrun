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

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * Per-network keys for SASL ECDSA-NIST256P-CHALLENGE, held in Android Keystore so the private key
 * never leaves the phone. The public key is registered with the network's services once
 * (Atheme: /msg NickServ SET PUBKEY), and each login signs the server's challenge with it.
 */
object SaslEcdsaKeys {
    private const val ALIAS_PREFIX = "heydrun_sasl_ecdsa_"

    private fun alias(networkId: String) = ALIAS_PREFIX + networkId

    private fun keystore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    /** Makes [networkId]'s key unless it exists. Slow (hardware-backed): never on the main thread. */
    @Synchronized
    fun ensure(networkId: String) {
        if (keystore().containsAlias(alias(networkId))) return
        val spec = KeyGenParameterSpec.Builder(alias(networkId), KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            // The challenge is signed as it is, unhashed, as ecdsatool and Atheme do.
            .setDigests(KeyProperties.DIGEST_NONE)
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
            .apply { initialize(spec) }
            .generateKeyPair()
    }

    /** The public key as services take it: base64 of the compressed point. Null when there's none. */
    fun publicKey(networkId: String): String? = runCatching {
        val key = keystore().getCertificate(alias(networkId))?.publicKey as? ECPublicKey ?: return null
        compressed(key)
    }.getOrNull()

    /** Signs challenges with [networkId]'s key, or null when it has none. */
    fun signer(networkId: String): ((ByteArray) -> ByteArray)? {
        val key = runCatching { keystore().getKey(alias(networkId), null) as? PrivateKey }.getOrNull() ?: return null
        return { challenge -> sign(key, challenge) }
    }

    fun delete(networkId: String) {
        runCatching { keystore().deleteEntry(alias(networkId)) }
    }

    /** An ECDSA signature of [challenge] itself, unhashed, in DER. */
    internal fun sign(key: PrivateKey, challenge: ByteArray): ByteArray =
        Signature.getInstance("NONEwithECDSA").run {
            initSign(key)
            update(challenge)
            sign()
        }

    /** 0x02 or 0x03 by the parity of y, then x in 32 bytes, base64. */
    internal fun compressed(key: ECPublicKey): String {
        val x = key.w.affineX.toByteArray().let { b -> ByteArray(32).also { b.copyInto(it, 32 - minOf(32, b.size), maxOf(0, b.size - 32)) } }
        val prefix: Byte = if (key.w.affineY.testBit(0)) 0x03 else 0x02
        return Base64.getEncoder().encodeToString(byteArrayOf(prefix) + x)
    }
}
