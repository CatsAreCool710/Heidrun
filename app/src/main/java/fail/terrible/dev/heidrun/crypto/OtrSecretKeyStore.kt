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

package fail.terrible.dev.heidrun.crypto

import fail.terrible.dev.heidrun.data.SecretStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Locale

/**
 * The OTR key and trusted fingerprints, kept in [SecretStore] under the same Keystore-wrapped
 * encryption as every other secret. One key for the whole app, as OTR clients have one per
 * account; trust is per network and nick.
 */
class OtrSecretKeyStore(
    private val store: SecretStore,
    /** A saved key couldn't be read and a new one was made: everyone will see a new fingerprint. */
    private val onReplaced: () -> Unit = {},
) : OtrKeyStore {
    private var pair: KeyPair? = null
    private var trust: MutableSet<String>? = null

    @Synchronized
    override fun keyPair(): KeyPair {
        pair?.let { return it }
        val saved = store.getOtrBlob(KEY)
        val kp = saved?.let { runCatching { decode(it) }.getOrNull() }
            ?: KeyPairGenerator.getInstance("DSA").apply { initialize(1024) }.generateKeyPair()
                .also {
                    store.setOtrBlob(KEY, encode(it))
                    // Made the first time without a word; made again over one that was there, said.
                    if (saved != null) onReplaced()
                }
        pair = kp
        return kp
    }

    private fun trustSet(): MutableSet<String> = trust ?: (
        store.getOtrBlob(TRUST)?.toString(Charsets.UTF_8)?.lines()?.filter { it.isNotBlank() }?.toMutableSet()
            ?: mutableSetOf()
        ).also { trust = it }

    private fun entry(networkId: String, nick: String, fingerprint: String) =
        networkId + "\t" + nick.lowercase(Locale.ROOT) + "\t" + OtrBridge.format(fingerprint)

    @Synchronized
    override fun isTrusted(networkId: String, nick: String, fingerprint: String): Boolean =
        entry(networkId, nick, fingerprint) in trustSet()

    @Synchronized
    override fun knows(networkId: String, nick: String): Boolean {
        val prefix = networkId + "\t" + nick.lowercase(Locale.ROOT) + "\t"
        return trustSet().any { it.startsWith(prefix) }
    }

    @Synchronized
    override fun setTrusted(networkId: String, nick: String, fingerprint: String, trusted: Boolean) {
        val set = trustSet()
        val changed = if (trusted) set.add(entry(networkId, nick, fingerprint)) else set.remove(entry(networkId, nick, fingerprint))
        if (changed) store.setOtrBlob(TRUST, set.joinToString("\n").toByteArray(Charsets.UTF_8))
    }

    private fun encode(kp: KeyPair): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { d ->
            val priv = kp.private.encoded
            val pub = kp.public.encoded
            d.writeInt(priv.size); d.write(priv)
            d.writeInt(pub.size); d.write(pub)
        }
        return out.toByteArray()
    }

    private fun decode(blob: ByteArray): KeyPair {
        DataInputStream(ByteArrayInputStream(blob)).use { d ->
            val priv = ByteArray(d.readInt()).also { d.readFully(it) }
            val pub = ByteArray(d.readInt()).also { d.readFully(it) }
            val kf = KeyFactory.getInstance("DSA")
            return KeyPair(kf.generatePublic(X509EncodedKeySpec(pub)), kf.generatePrivate(PKCS8EncodedKeySpec(priv)))
        }
    }

    private companion object {
        const val KEY = "key"
        const val TRUST = "trust"
    }
}
