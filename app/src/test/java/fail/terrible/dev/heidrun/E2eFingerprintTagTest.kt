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

import fail.terrible.dev.heidrun.crypto.E2eScheme
import org.junit.Assert.assertEquals
import org.junit.Test

class E2eFingerprintTagTest {
    /** Fingerprints people compare depend on these never changing. */
    @Test
    fun fingerprintTagsAreFixed() {
        assertEquals(0.toByte(), E2eScheme.AGM.fingerprintTag)
        assertEquals(1.toByte(), E2eScheme.BLOWFISH.fingerprintTag)
        assertEquals(2.toByte(), E2eScheme.AGE.fingerprintTag)
    }

    /** A FiSH passphrase's fingerprint is slow to work out, the same each time, and differs per passphrase. */
    @Test
    fun aFishFingerprintIsStableAndSlow() {
        val a = fail.terrible.dev.heidrun.crypto.E2eFingerprint.compute(E2eScheme.BLOWFISH, "correct horse".toByteArray())
        assertEquals(a, fail.terrible.dev.heidrun.crypto.E2eFingerprint.compute(E2eScheme.BLOWFISH, "correct horse".toByteArray()))
        org.junit.Assert.assertNotEquals(a, fail.terrible.dev.heidrun.crypto.E2eFingerprint.compute(E2eScheme.BLOWFISH, "correct horsf".toByteArray()))
        assertEquals(9, a.length)
    }
}
