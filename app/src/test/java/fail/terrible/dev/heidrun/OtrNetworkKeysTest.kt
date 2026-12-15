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
import fail.terrible.dev.heidrun.crypto.OtrSecretKeyStore
import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.data.SecretStore
import fail.terrible.dev.heidrun.data.SettingsJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.KeyPair
import java.security.KeyPairGenerator

/**
 * The Off-the-Record key each network uses: its own for a network added since keys were per
 * network, and for every network where no key was ever made; the key all networks shared before,
 * for a network from then, so nobody who verified it has to again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OtrNetworkKeysTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val secrets by lazy { SecretStore(ctx) }

    @Before fun keystore() = FakeAndroidKeyStore.install()

    private fun keys() = OtrSecretKeyStore(secrets)

    /** An install from before: the one key every network used, stored as it was then. */
    private fun sharedKeyFromBefore(): KeyPair {
        val kp = KeyPairGenerator.getInstance("DSA").apply { initialize(1024) }.generateKeyPair()
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { d ->
            d.writeInt(kp.private.encoded.size); d.write(kp.private.encoded)
            d.writeInt(kp.public.encoded.size); d.write(kp.public.encoded)
        }
        secrets.setOtrBlob("key", out.toByteArray())
        return kp
    }

    private fun KeyPair.same(other: KeyPair) = public.encoded.contentEquals(other.public.encoded)

    @Test
    fun aNetworkFromBeforeKeepsTheSharedKey() {
        val shared = sharedKeyFromBefore()
        assertTrue(keys().keyPair("libera", ownKey = false).same(shared))
        assertTrue(keys().keyPair("oftc", ownKey = false).same(shared))
    }

    @Test
    fun aNewNetworkGetsAKeyOfItsOwn() {
        val shared = sharedKeyFromBefore()
        val k = keys()
        val a = k.keyPair("new1", ownKey = true)
        val b = k.keyPair("new2", ownKey = true)
        assertFalse(a.same(shared))
        assertFalse(b.same(shared))
        assertFalse(a.same(b))
        // The same after a restart.
        assertTrue(keys().keyPair("new1", ownKey = true).same(a))
    }

    @Test
    fun withNoKeyEverMadeEveryNetworkGetsItsOwn() {
        // Nobody could have verified a key that was never made, so no network shares one.
        val k = keys()
        val a = k.keyPair("libera", ownKey = false)
        val b = k.keyPair("oftc", ownKey = false)
        assertFalse(a.same(b))
        assertTrue(keys().keyPair("libera", ownKey = false).same(a))
        // A network restored from a backup afterwards doesn't bring a shared key back.
        assertFalse(keys().keyPair("restored", ownKey = false).same(a))
    }

    @Test
    fun aNewKeyChangesOnlyThatNetwork() {
        val shared = sharedKeyFromBefore()
        val k = keys()
        val newOne = k.keyPair("new1", ownKey = true)
        val made = k.newKey("libera")
        assertFalse(made.same(shared))
        assertTrue(k.keyPair("libera", ownKey = false).same(made))
        assertTrue(k.keyPair("oftc", ownKey = false).same(shared))
        assertTrue(k.keyPair("new1", ownKey = true).same(newOne))
        // Kept, on this phone, whatever the network says.
        assertTrue(keys().keyPair("libera", ownKey = false).same(made))
        assertTrue(keys().keyPair("oftc", ownKey = false).same(shared))
    }

    @Test
    fun aRemovedNetworksKeyGoes() {
        sharedKeyFromBefore()
        val k = keys()
        val made = k.keyPair("new1", ownKey = true)
        k.removeKey("new1")
        assertFalse(keys().keyPair("new1", ownKey = true).same(made))
    }

    @Test
    fun theTrustedFingerprintsStayWithTheNetwork() {
        val k = keys()
        val libera = k.forNetwork("libera") { true }
        libera.setTrusted("libera", "bob", "AAAA", true)
        assertTrue(libera.knows("libera", "bob"))
        assertFalse(libera.knows("oftc", "bob"))
        assertTrue(keys().forNetwork("libera") { true }.isTrusted("libera", "Bob", "AAAA"))
    }

    /** The Keystore key every secret is encrypted with goes, as after a screen lock change can. */
    private fun keystoreKeyLost() {
        java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry("heidrun_secrets_aesgcm_v1")
    }

    @Test
    fun aKeyThatCantBeReadIsMadeAgainAndSaid() {
        keys().keyPair("libera", ownKey = true)
        keystoreKeyLost()
        var said = 0
        OtrSecretKeyStore(secrets, onReplaced = { said++ }).keyPair("libera", ownKey = true)
        assertEquals(1, said)
    }

    @Test
    fun trustThatCantBeReadIsSaid() {
        keys().forNetwork("libera") { true }.setTrusted("libera", "bob", "AAAA", true)
        keystoreKeyLost()
        var said = 0
        val k = OtrSecretKeyStore(secrets, onTrustLost = { said++ }).forNetwork("libera") { true }
        assertFalse(k.isTrusted("libera", "bob", "AAAA"))
        assertFalse(k.knows("libera", "bob"))
        // Once, not at every look.
        assertEquals(1, said)
    }

    @Test
    fun aFirstKeyAndNoTrustYetAreNotSaid() {
        var said = 0
        val k = OtrSecretKeyStore(secrets, onReplaced = { said++ }, onTrustLost = { said++ })
        k.keyPair("libera", ownKey = true)
        assertFalse(k.isTrusted("libera", "bob", "AAAA"))
        assertEquals(0, said)
    }

    @Test
    fun whichNetworksAreFromBefore() {
        // Saved before keys were per network: from before. Made since: its own.
        val old = SettingsJson.parseNetworks("""[{"id":"n1","name":"N","host":"irc.example.org","port":6697}]""").single()
        assertFalse(old.otrOwnKey)
        val made = SettingsJson.defaultNetworks().first().copy(id = "n2", otrOwnKey = true)
        assertTrue(SettingsJson.parseNetworks(SettingsJson.toNetworksJson(listOf(made)).toString()).single().otrOwnKey)
        assertTrue(NetworkProfile(id = "n3", name = "N", host = "h", port = 6697, useTls = true, allowInvalidCerts = false,
            nick = "me", altNick = null, username = "me", realname = "me", saslEnabled = false,
            saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList()).otrOwnKey)
        // The networks a list never saved starts with are from before, as an older install's are.
        assertTrue(SettingsJson.defaultNetworks().none { it.otrOwnKey })
        assertNotEquals(old, made)
    }
}
