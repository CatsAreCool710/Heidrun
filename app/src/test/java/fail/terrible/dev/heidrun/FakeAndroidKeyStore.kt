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

import android.security.keystore.KeyGenParameterSpec
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * Android's keystore, as far as SecretStore uses it, kept in memory: Robolectric has none, so a
 * test that saves a password, as for SASL, would otherwise fail on "AndroidKeyStore not found".
 * The keys are plain AES keys; what's tested is the app's use of them, not the hardware's.
 */
internal object FakeAndroidKeyStore {
    private val keys = ConcurrentHashMap<String, Key>()

    /** How many of the next key reads fail, as a busy keystore's can, the key still there. */
    @Volatile var failingReads = 0

    class Store : KeyStoreSpi() {
        override fun engineGetKey(alias: String, password: CharArray?): Key? {
            if (failingReads > 0) {
                failingReads--
                throw java.security.UnrecoverableKeyException("Keystore busy")
            }
            return keys[alias]
        }
        override fun engineGetCertificateChain(alias: String): Array<Certificate>? = null
        override fun engineGetCertificate(alias: String): Certificate? = null
        override fun engineGetCreationDate(alias: String): Date? = if (keys.containsKey(alias)) Date() else null
        override fun engineSetKeyEntry(alias: String, key: Key, password: CharArray?, chain: Array<out Certificate>?) { keys[alias] = key }
        override fun engineSetKeyEntry(alias: String, key: ByteArray, chain: Array<out Certificate>?) = throw UnsupportedOperationException()
        override fun engineSetCertificateEntry(alias: String, cert: Certificate) = throw UnsupportedOperationException()
        override fun engineDeleteEntry(alias: String) { keys.remove(alias) }
        override fun engineAliases(): Enumeration<String> = Collections.enumeration(keys.keys.toList())
        override fun engineContainsAlias(alias: String) = keys.containsKey(alias)
        override fun engineSize() = keys.size
        override fun engineIsKeyEntry(alias: String) = keys.containsKey(alias)
        override fun engineIsCertificateEntry(alias: String) = false
        override fun engineGetCertificateAlias(cert: Certificate): String? = null
        override fun engineStore(stream: OutputStream?, password: CharArray?) = Unit
        override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
    }

    class AesKeys : KeyGeneratorSpi() {
        private var alias: String? = null
        private var bits = 256
        override fun engineInit(random: SecureRandom?) = Unit
        override fun engineInit(params: AlgorithmParameterSpec?, random: SecureRandom?) {
            val spec = params as KeyGenParameterSpec
            alias = spec.keystoreAlias
            if (spec.keySize > 0) bits = spec.keySize
        }
        override fun engineInit(keysize: Int, random: SecureRandom?) { bits = keysize }
        override fun engineGenerateKey(): SecretKey {
            val key = SecretKeySpec(ByteArray(bits / 8).also { SecureRandom().nextBytes(it) }, "AES")
            alias?.let { keys[it] = key }
            return key
        }
    }

    private class Provider : @Suppress("DEPRECATION") java.security.Provider("AndroidKeyStore", 1.0, "Heidrun's tests") {
        init {
            put("KeyStore.AndroidKeyStore", Store::class.java.name)
            put("KeyGenerator.AES", AesKeys::class.java.name)
        }
    }

    /** Puts [key] under [alias], as Android's keystore holds a key made in it, with no certificate needed. */
    fun put(alias: String, key: Key) { keys[alias] = key }

    /**
     * Registers the fake keystore. Security's providers are shared by the whole test run, while
     * each Android version Robolectric runs has its own copy of these classes, so one registered
     * under another version is replaced: its classes can't take this version's key specs.
     */
    fun install() {
        val there = Security.getProvider("AndroidKeyStore")
        if (there != null && there.javaClass === Provider::class.java) return
        if (there != null) Security.removeProvider("AndroidKeyStore")
        Security.addProvider(Provider())
    }
}
