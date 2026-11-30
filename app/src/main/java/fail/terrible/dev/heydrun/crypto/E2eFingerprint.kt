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

package fail.terrible.dev.heydrun.crypto

import java.security.MessageDigest

/**
 * A short fingerprint of an E2E key for out-of-band comparison: SHA-256(scheme tag || key), first
 * 40 bits, as 8 base32 characters (e.g. `K4XR-T9BS`). Matching it with another key costs about 2^40
 * hashes. Rendered through [Crockford32].
 *
 * A FiSH key is a passphrase people chose, often short, so its fingerprint comes from a slow
 * PBKDF2 instead: someone who sees it can't test guesses quickly. Each is worked out once and kept.
 */
object E2eFingerprint {

    fun compute(scheme: E2eScheme, key: ByteArray): String {
        if (scheme == E2eScheme.BLOWFISH) return slow(key)
        val sha = MessageDigest.getInstance("SHA-256")
        sha.update(byteArrayOf(scheme.fingerprintTag))
        sha.update(key)
        // First 40 bits -> 8 base32 chars, grouped 4-4: identical output to the
        // previous inline encoder (verified byte-for-byte over random inputs).
        return Crockford32.encode(sha.digest(), chars = 8, group = 4)
    }

    /** Slow fingerprints already worked out, by a hash of the key, never the key itself. */
    private val slowDone = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun slow(key: ByteArray): String {
        val id = MessageDigest.getInstance("SHA-256").digest(key).joinToString("") { "%02x".format(it) }
        slowDone[id]?.let { return it }
        val chars = CharArray(key.size) { (key[it].toInt() and 0xff).toChar() }
        val spec = javax.crypto.spec.PBEKeySpec(chars, SLOW_SALT, SLOW_ROUNDS, 256)
        val out = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return Crockford32.encode(out, chars = 8, group = 4).also { slowDone[id] = it }
    }

    private val SLOW_SALT = "heydrun/fish-fingerprint/v1".toByteArray()
    private const val SLOW_ROUNDS = 200_000
}
