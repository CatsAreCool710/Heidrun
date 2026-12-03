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

/**
 * End-to-end schemes, dispatched by wire prefix so several can coexist:
 *   +OK  <base64>  FiSH Blowfish (legacy)
 *   +AGM <base64>  AES-256-GCM with a shared key
 *   +AGE           identity-based, forward-secret; declared last so the other ordinals don't shift.
 *     Its messages go through AgeChannel/AgeWire, not E2eCodec (see cipherFor).
 *   ?OTR           Off-the-Record, for private conversations; carried by OtrBridge, not E2eCodec.
 */
enum class E2eScheme(
    val wirePrefix: String,
    val displayName: String,
    /**
     * Mixed into key fingerprints. Fixed here rather than taken from the order of this list,
     * so moving or adding a scheme can't change every fingerprint people compare; these are
     * the values the order gave, so fingerprints are unchanged.
     */
    val fingerprintTag: Byte,
) {
    AGM("+AGM", "AES-256-GCM", 0),
    BLOWFISH("+OK", "FiSH", 1),
    AGE("+AGE", "Authenticated Group Exchange", 2),
    OTR("?OTR", "Off-the-Record", 3);

    companion object {
        /** Returns the scheme whose wire prefix matches the start of [text], or null. */
        fun detect(text: String): E2eScheme? = entries.firstOrNull { text.startsWith("${it.wirePrefix} ") }

        fun fromName(name: String?): E2eScheme? = when (name?.uppercase()) {
            "AGM"      -> AGM
            "BLOWFISH",
            "FISH",
            "OK"       -> BLOWFISH
            "AGE"      -> AGE
            else       -> null
        }
    }
}
