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
 * The OTR keys and trusted fingerprints, kept in [SecretStore] under the same Keystore-wrapped
 * encryption as every other secret, and never in a backup. Each network has a key of its own, so
 * one fingerprint can't link your nicks on two networks, except a network from before that, which
 * keeps the key all networks shared then, so nobody who verified it has to again. Trust is per
 * network and nick.
 */
class OtrSecretKeyStore(
    private val store: SecretStore,
    /** A saved key couldn't be read and a new one was made: everyone will see a new fingerprint. */
    private val onReplaced: () -> Unit = {},
    /** The saved trusted fingerprints couldn't be read: nobody is verified any more. */
    private val onTrustLost: () -> Unit = {},
) {
    /** Each network's key, once it's been asked for, so which one it uses can't change while running. */
    private val pairs = HashMap<String, KeyPair>()
    /** The key every network shared before, once read. */
    private var shared: KeyPair? = null
    private var trust: MutableSet<String>? = null

    /** [networkId]'s key and the trust kept for it, for its bridge; [ownKey] as [keyPair] takes it. */
    fun forNetwork(networkId: String, ownKey: () -> Boolean): OtrKeyStore = object : OtrKeyStore {
        override fun keyPair(): KeyPair = keyPair(networkId, ownKey())
        override fun isTrusted(networkId: String, nick: String, fingerprint: String) =
            this@OtrSecretKeyStore.isTrusted(networkId, nick, fingerprint)
        override fun setTrusted(networkId: String, nick: String, fingerprint: String, trusted: Boolean) =
            this@OtrSecretKeyStore.setTrusted(networkId, nick, fingerprint, trusted)
        override fun knows(networkId: String, nick: String) = this@OtrSecretKeyStore.knows(networkId, nick)
    }

    /**
     * The key [networkId] uses, made the first time it's needed. Its own once it has one, or when
     * [ownKey] says it was added since keys were per network. Otherwise the key every network
     * shared before, when there is one; with none ever made, nobody can have verified one, and
     * it gets its own too.
     */
    @Synchronized
    fun keyPair(networkId: String, ownKey: Boolean): KeyPair {
        pairs[networkId]?.let { return it }
        val own = ownKey || store.hasOtrBlob(ownName(networkId)) || !store.hasOtrBlob(KEY)
        val kp = if (own) load(ownName(networkId)) else shared ?: load(KEY).also { shared = it }
        pairs[networkId] = kp
        return kp
    }

    /** A new key of its own for [networkId], in place of whichever it used. */
    @Synchronized
    fun newKey(networkId: String): KeyPair {
        val kp = generate()
        store.setOtrBlob(ownName(networkId), encode(kp))
        pairs[networkId] = kp
        return kp
    }

    /** [networkId]'s own key goes, with the network. */
    @Synchronized
    fun removeKey(networkId: String) {
        store.removeOtrBlob(ownName(networkId))
        pairs.remove(networkId)
    }

    /** The key saved as [name], or a new one saved there. */
    private fun load(name: String): KeyPair {
        // Whether one was there, read or not: one that can't be decrypted reads as none.
        val was = store.hasOtrBlob(name)
        val saved = store.getOtrBlob(name)
        return saved?.let { runCatching { decode(it) }.getOrNull() }
            ?: generate().also {
                store.setOtrBlob(name, encode(it))
                // Made the first time without a word; made again over one that was there, said.
                if (was) onReplaced()
            }
    }

    private fun generate(): KeyPair = KeyPairGenerator.getInstance("DSA").apply { initialize(1024) }.generateKeyPair()

    private fun trustSet(): MutableSet<String> = trust ?: (
        store.getOtrBlob(TRUST)?.toString(Charsets.UTF_8)?.lines()?.filter { it.isNotBlank() }?.toMutableSet()
            ?: mutableSetOf<String>().also { if (store.hasOtrBlob(TRUST)) onTrustLost() }
        ).also { trust = it }

    private fun entry(networkId: String, nick: String, fingerprint: String) =
        networkId + "\t" + nick.lowercase(Locale.ROOT) + "\t" + OtrBridge.format(fingerprint)

    @Synchronized
    fun isTrusted(networkId: String, nick: String, fingerprint: String): Boolean =
        entry(networkId, nick, fingerprint) in trustSet()

    @Synchronized
    fun knows(networkId: String, nick: String): Boolean {
        val prefix = networkId + "\t" + nick.lowercase(Locale.ROOT) + "\t"
        return trustSet().any { it.startsWith(prefix) }
    }

    @Synchronized
    fun setTrusted(networkId: String, nick: String, fingerprint: String, trusted: Boolean) {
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

    internal companion object {
        private const val KEY = "key"
        private const val TRUST = "trust"

        /** Where a network's own key is kept. */
        fun ownName(networkId: String) = "$KEY:$networkId"
    }
}
