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

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.SecureRandom

/**
 * AES-256-GCM for the `+AGM` scheme. The line is `+AGM <base64(0x02 || nonce(12) || ciphertext ||
 * tag(16))>`. The AAD names the version, the conversation and the sender, lowercased, so a
 * ciphertext can't be replayed into another conversation or passed off as someone else's. The
 * plaintext starts with the time it was sent (8 bytes, ms), and a live message more than
 * [MAX_AGE_MS] from now is refused, so one replayed after a restart, when the cache of recent
 * nonces is empty, isn't taken as new. Nonces are random per message, never counters, since a
 * counter reset under the same key would break GCM.
 *
 * Version 1, with the conversation alone as the AAD and no time, is read only from history
 * playback, for what was sent before.
 */
internal class AesGcmCipher(private val key: ByteArray) : E2eCipher {
    init {
        require(key.size == 32) { "AES-256-GCM requires a 32-byte key, got ${key.size}" }
    }

    override val scheme: E2eScheme = E2eScheme.AGM

    private val rng = SecureRandom()

    override fun encrypt(plaintext: String, aadContext: String, sender: String): String {
        val nonce = ByteArray(NONCE_LEN).also { rng.nextBytes(it) }
        val body = java.nio.ByteBuffer.allocate(TIME_LEN).putLong(now()).array() + plaintext.toByteArray(StandardCharsets.UTF_8)
        // AAD binds the conversation into the auth tag - replaying #foo's ciphertext
        // into #bar (or one query into another) fails the integrity check.
        // lowercase(Locale.ROOT) is mandatory here, NOT the default-locale
        // lowercase(): on a Turkish-locale device "#IRC".lowercase() yields "#ırc"
        // (dotless i), so the AAD bytes would differ from an English device's "#irc"
        // and two users in the same channel on different locales would fail
        // every decrypt. Locale.ROOT does Unicode locale-independent case folding.
        val ct = AesGcm.seal(key, nonce, body, aadV2(aadContext, sender))

        val out = ByteArray(1 + NONCE_LEN + ct.size)
        out[0] = VERSION
        System.arraycopy(nonce, 0, out, 1, NONCE_LEN)
        System.arraycopy(ct, 0, out, 1 + NONCE_LEN, ct.size)

        return "${scheme.wirePrefix} " + Base64.encodeToString(out, Base64.NO_WRAP or Base64.NO_PADDING)
    }

    override fun decrypt(wireText: String, aadContext: String, allowRepeat: Boolean, sender: String, claimedAtMs: Long?): String? {
        val prefix = "${scheme.wirePrefix} "
        if (!wireText.startsWith(prefix)) return null
        val b64 = wireText.substring(prefix.length).trim()
        // Tolerate both padded and unpadded base64. We emit unpadded (NO_PADDING)
        val raw = try {
            Base64.decode(b64, Base64.DEFAULT)
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (raw.size < 1 + NONCE_LEN + TAG_BYTES) return null
        // Version 1 only as history, which may hold what was sent before version 2. Not on a
        // server's time alone: it seals in neither its time nor its sender.
        val v2 = raw[0] == VERSION
        if (!v2 && !(raw[0] == VERSION_1 && allowRepeat && claimedAtMs == null)) return null

        val nonce = raw.copyOfRange(1, 1 + NONCE_LEN)
        val ctAndTag = raw.copyOfRange(1 + NONCE_LEN, raw.size)

        // Computed once and reused for both the AAD and the replay-cache key so the two
        // can never disagree about how the conversation id is folded.
        val convLower = aadContext.lowercase(java.util.Locale.ROOT)

        // AesGcm.open returns null on a bad tag (wrong key, tamper, or wrong AAD
        // i.e. replayed-across-conversations); surface that as a failed decrypt.
        val ptBytes = AesGcm.open(
            key, nonce, ctAndTag,
            if (v2) aadV2(aadContext, sender) else convLower.toByteArray(StandardCharsets.UTF_8),
        ) ?: return null
        val plaintext = if (v2) {
            if (ptBytes.size < TIME_LEN) return null
            val sentAt = java.nio.ByteBuffer.wrap(ptBytes, 0, TIME_LEN).long
            // Live messages are new: one sent long ago is a replay, unless history brings it.
            if (!allowRepeat && kotlin.math.abs(now() - sentAt) > MAX_AGE_MS) return null
            // Taken as a repeat by the server's time alone, it must have been sent then.
            if (claimedAtMs != null && kotlin.math.abs(claimedAtMs - sentAt) > MAX_AGE_MS) return null
            String(ptBytes, TIME_LEN, ptBytes.size - TIME_LEN, StandardCharsets.UTF_8)
        } else String(ptBytes, StandardCharsets.UTF_8)

        // Replay guard
        val replayKey = convLower + "\u0000" +
        Base64.encodeToString(nonce, Base64.NO_WRAP or Base64.NO_PADDING)
        synchronized(seenNonces) {
            if (seenNonces.put(replayKey, PRESENT) != null && !allowRepeat) {
                // Already seen for this conversation -> replayed/duplicate. Drop it.
                return null
            }
        }
        return plaintext
    }

    /**
     * Bounded LRU of recently authenticated `conversation\u0000nonce` keys. access-order =
     * true + [removeEldestEntry] gives insertion with automatic eviction of the least
     * recently seen entry once [REPLAY_CACHE_MAX] is exceeded, so memory stays flat no
     * matter how long the session runs. Guarded by `synchronized` because decrypt() can be
     * invoked from multiple threads.
     */
    private val seenNonces = object : LinkedHashMap<String, Boolean>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>): Boolean =
        size > REPLAY_CACHE_MAX
    }

    /** Version 2's AAD: the version, the conversation and the sender, lowercased the same way everywhere. */
    private fun aadV2(aadContext: String, sender: String): ByteArray =
        ("heidrun/+AGM/v2\u0000" + aadContext.lowercase(java.util.Locale.ROOT) + "\u0000" + sender.lowercase(java.util.Locale.ROOT))
            .toByteArray(StandardCharsets.UTF_8)

    companion object {
        /** The clock messages are timed by; a test can set it. */
        internal var now: () -> Long = { System.currentTimeMillis() }
        private const val VERSION: Byte = 0x02
        private const val VERSION_1: Byte = 0x01
        private const val TIME_LEN = 8
        /** How far a live message's time may be from now: clocks differ, and lines can be slow. */
        private const val MAX_AGE_MS = 10 * 60_000L
            private const val NONCE_LEN = 12
            private const val TAG_BITS = 128
            private const val TAG_BYTES = TAG_BITS / 8

            // Upper bound on remembered nonces per cipher (i.e. per key, across all
            // conversations that use it). 2048 covers very heavy use while costing well under
            // ~200 KB worst case; the oldest entry is evicted past this.
            private const val REPLAY_CACHE_MAX = 2048
            // Sentinel value for the set-like LinkedHashMap (we only care about key presence).
            private const val PRESENT = true
    }
}
