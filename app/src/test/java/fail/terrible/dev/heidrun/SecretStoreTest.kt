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

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.data.SecretStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Passwords kept in [SecretStore]: one that can't be read this time is kept for the next, and only
 * one whose key is gone for good is dropped.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SecretStoreTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val secrets by lazy { SecretStore(ctx) }

    @Before fun keystore() = FakeAndroidKeyStore.install()

    @After fun keystoreWell() { FakeAndroidKeyStore.failingReads = 0 }

    private fun saveAll() {
        secrets.setSaslPassword("n", "sasl-pw")
        secrets.setServerPassword("n", "server-pw")
        secrets.setProxyPassword("n", "proxy-pw")
        secrets.setNickServPassword("n", "nickserv-pw")
    }

    private fun assertAllThere() {
        assertEquals("sasl-pw", secrets.getSaslPassword("n"))
        assertEquals("server-pw", secrets.getServerPassword("n"))
        assertEquals("proxy-pw", secrets.getProxyPassword("n"))
        assertEquals("nickserv-pw", secrets.getNickServPassword("n"))
    }

    @Test
    fun aKeystoreThatFailsOnceLosesNothing() {
        saveAll()
        // Each read fails once, as a busy keystore can: not read now, but kept, key and all.
        FakeAndroidKeyStore.failingReads = 1
        secrets.getSaslPassword("n")
        FakeAndroidKeyStore.failingReads = 1
        secrets.getServerPassword("n")
        FakeAndroidKeyStore.failingReads = 1
        secrets.getProxyPassword("n")
        FakeAndroidKeyStore.failingReads = 1
        secrets.getNickServPassword("n")
        FakeAndroidKeyStore.failingReads = 1
        secrets.getSaslPasswordResult("n")
        assertAllThere()
    }

    @Test
    fun aKeystoreThatFailsOnceIsntTakenForAKeyThatsGone() {
        saveAll()
        FakeAndroidKeyStore.failingReads = 1
        // Not "enter it again": it's still there.
        assertEquals(SecretStore.SecretResult.Unavailable, secrets.getSaslPasswordResult("n"))
        assertEquals(SecretStore.SecretResult.Value("sasl-pw"), secrets.getSaslPasswordResult("n"))
    }

    @Test
    fun aWriteWhileTheKeystoreFailsDoesntReplaceTheKey() {
        saveAll()
        FakeAndroidKeyStore.failingReads = 1
        runCatching { secrets.setSaslPassword("other", "x") }
        assertAllThere()
    }

    @Test
    fun aKeyThatsGoneForGoodDropsWhatItKept() {
        saveAll()
        java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry("heidrun_secrets_aesgcm_v1")
        assertEquals(SecretStore.SecretResult.KeystoreInvalidated, secrets.getSaslPasswordResult("n"))
        assertEquals(SecretStore.SecretResult.NotSet, secrets.getSaslPasswordResult("n"))
        assertNull(secrets.getServerPassword("n"))
        // And new ones can be saved again.
        secrets.setServerPassword("n", "new")
        assertEquals("new", secrets.getServerPassword("n"))
    }
}
