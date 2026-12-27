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

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What reveals you, or reaches a site someone else chose, is off until you turn it on: in a new
 * install, and in settings saved before the setting was there.
 */
class PrivacyDefaultsTest {
    /** Each such setting, by name, as it is in [s]. */
    private fun revealing(s: UiSettings) = mapOf(
        "imagePreviewsEnabled" to s.imagePreviewsEnabled,
        "linkPreviewsEnabled" to s.linkPreviewsEnabled,
        "avatarsEnabled" to s.avatarsEnabled,
        "networkIconsEnabled" to s.networkIconsEnabled,
        "scriptImagesEnabled" to s.scriptImagesEnabled,
        "sendTypingIndicator" to s.sendTypingIndicator,
        "readReceiptsEnabled" to s.readReceiptsEnabled,
        "dccEnabled" to s.dccEnabled,
        "sysinfoEnabled" to s.sysinfoEnabled,
        "nowPlayingEnabled" to s.nowPlayingEnabled,
        "autoAwayEnabled" to s.away.auto,
        "awayReply" to s.away.reply,
        "awayTold" to (s.away.told != AwayTold.NONE),
        "webPushEnabled" to s.webPushEnabled,
        "loggingEnabled" to s.loggingEnabled,
        "keepHistory" to s.keepHistory,
    )

    @Test
    fun aNetworksOwnCertificateIsOffUntilTurnedOn() {
        // As in other clients, a network gets a certificate only when you ask for one.
        assertEquals(false, fail.terrible.dev.heidrun.data.NetworkProfile(id = "n", name = "n", host = "h", port = 6697, useTls = true,
            allowInvalidCerts = false, nick = "me", altNick = null, username = "u", realname = "r",
            saslEnabled = false, saslMechanism = SaslMechanism.PLAIN, caps = CapPrefs(), autoJoin = emptyList()).autoClientCert)
    }

    @Test
    fun offInANewInstall() =
        assertEquals(emptyList<String>(), revealing(UiSettings()).filterValues { it }.keys.toList())

    @Test
    fun offInSettingsSavedBeforeThem() {
        val read = fail.terrible.dev.heidrun.data.SettingsJson.parseSettings("{}")
        assertEquals(emptyList<String>(), revealing(read).filterValues { it }.keys.toList())
    }

    /**
     * Scripts reading encrypted messages is off in a new install, and stays as it was in one
     * already in use. A new install has no settings saved, as the welcome screen goes by; every
     * save writes the switch, so settings saved by an install in use have it, as it was then.
     */
    @Test
    fun scriptsReadingEncryptedIsOffInANewInstall() {
        val json = fail.terrible.dev.heidrun.data.SettingsJson
        assertEquals(false, UiSettings().scriptsReadEncrypted)
        assertEquals(false, json.parseSettings(null).scriptsReadEncrypted)
        // The first save, as finishing the welcome screen makes, keeps it off.
        val firstSave = json.toSettingsJson(json.parseSettings(null).copy(welcomeCompleted = true)).toString()
        assertEquals(false, json.parseSettings(firstSave).scriptsReadEncrypted)
    }

    @Test
    fun scriptsReadingEncryptedStaysAsItWasInAnInstallInUse() {
        val json = fail.terrible.dev.heidrun.data.SettingsJson
        // Saved before the switch was there: scripts read them, as they did then.
        assertEquals(true, json.parseSettings("""{"welcomeCompleted":true}""").scriptsReadEncrypted)
        // Saved with it left on, as it was to start with until now, or turned off.
        assertEquals(true, json.parseSettings("""{"welcomeCompleted":true,"scriptsReadEncrypted":true}""").scriptsReadEncrypted)
        assertEquals(false, json.parseSettings("""{"welcomeCompleted":true,"scriptsReadEncrypted":false}""").scriptsReadEncrypted)
    }

    /**
     * Answering CTCP requests, which gives anyone who asks the phone's time zone, Heidrun's
     * version and the real name, is off in a new install, and stays as it was in one in use.
     */
    @Test
    fun ctcpRepliesAreOffInANewInstall() {
        val json = fail.terrible.dev.heidrun.data.SettingsJson
        assertEquals(false, UiSettings().ctcpRepliesEnabled)
        assertEquals(false, json.parseSettings(null).ctcpRepliesEnabled)
        // The first save, as finishing the welcome screen makes, keeps it off.
        val firstSave = json.toSettingsJson(json.parseSettings(null).copy(welcomeCompleted = true)).toString()
        assertEquals(false, json.parseSettings(firstSave).ctcpRepliesEnabled)
    }

    @Test
    fun ctcpRepliesStayAsTheyWereInAnInstallInUse() {
        val json = fail.terrible.dev.heidrun.data.SettingsJson
        // Saved without the switch, as an install that never had it: answered, as then.
        assertEquals(true, json.parseSettings("""{"welcomeCompleted":true}""").ctcpRepliesEnabled)
        // Saved with it left on, as it was to start with until now, or turned off.
        assertEquals(true, json.parseSettings("""{"welcomeCompleted":true,"ctcpRepliesEnabled":true}""").ctcpRepliesEnabled)
        assertEquals(false, json.parseSettings("""{"welcomeCompleted":true,"ctcpRepliesEnabled":false}""").ctcpRepliesEnabled)
    }
}
