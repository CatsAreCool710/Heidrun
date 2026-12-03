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

import fail.terrible.dev.heidrun.ui.SOUND_GROUPS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which services' notices and which quits have sounds of their own. */
class ServiceSoundsTest {

    @Test
    fun nickServsAnswersHaveTheirSounds() {
        assertEquals(AppSound.IDENTIFY, serviceNoticeSound("NickServ", "This nickname is registered. Please choose a different nickname, or identify via /msg NickServ IDENTIFY <password>"))
        assertEquals(AppSound.IDENTIFIED, serviceNoticeSound("NickServ", "You are now identified for \u0002alice\u0002."))
        assertEquals(AppSound.IDENTIFIED, serviceNoticeSound("nickserv", "Password accepted - you are now recognized."))
        assertEquals(AppSound.IDENTIFY_FAILED, serviceNoticeSound("NickServ", "Invalid password for alice."))
        assertNull(serviceNoticeSound("NickServ", "Information on alice (account alice):"))
    }

    /** As each services package words it, from its source. */
    @Test
    fun eachServicesPackagesOwnWords() {
        fun ns(text: String) = serviceNoticeSound("NickServ", text)
        // Anope 2.1, modules/nickserv: NOTICE by default.
        assertEquals(AppSound.IDENTIFY, ns("This nickname is registered and has protection enabled. If it belongs to you, type \u0002/msg NickServ IDENTIFY alice password\u0002 to identify to your account."))
        assertEquals(AppSound.IDENTIFIED, ns("Password accepted - you are now recognized."))
        assertEquals(AppSound.IDENTIFY_FAILED, ns("Password incorrect."))
        // Anope 2.0, include/language.h: NICK_IS_SECURE and NICK_IS_REGISTERED, over several lines.
        assertEquals(AppSound.IDENTIFY, ns("This nickname is registered and protected.  If it is your"))
        assertEquals(AppSound.IDENTIFY, ns("(If this is your nick, type \u0002/msg NickServ IDENTIFY \u001Fpassword\u001F\u0002.)"))
        // Atheme, modules/nickserv/identify.c and main.c, as on Libera.
        assertEquals(AppSound.IDENTIFY, ns("This nickname is registered. Please choose a different nickname, or identify via \u0002/msg NickServ IDENTIFY alice <password>\u0002"))
        assertEquals(AppSound.IDENTIFIED, ns("You are now identified for \u0002alice\u0002."))
        assertEquals(AppSound.IDENTIFIED, ns("You are now logged in as \u0002alice\u0002."))
        assertEquals(AppSound.IDENTIFY_FAILED, ns("Invalid password for \u0002alice\u0002."))
        // Ergo, irc/nickserv.go.
        assertEquals(AppSound.IDENTIFIED, ns("You're now logged in as alice"))
        assertEquals(AppSound.IDENTIFY_FAILED, ns("Authentication failed: Invalid account credentials"))
        assertEquals(AppSound.IDENTIFY_FAILED, ns("Authentication failed: Account does not exist"))
        // OFTC's oftc-ircservices, languages/nickserv.en.lang.
        assertEquals(AppSound.IDENTIFY, ns("This nickname is registered and protected.  If it is your nickname, you may"))
        assertEquals(AppSound.IDENTIFIED, ns("You are successfully identified as \u0002alice\u0002."))
        assertEquals(AppSound.IDENTIFIED, ns("for nickname alice.  You have been automatically identified."))
        assertEquals(AppSound.IDENTIFY_FAILED, ns("Identify failed as alice.  You may have entered an incorrect password."))
        // DALnet, docs.dal.net: its NickServ is addressed at its server.
        assertEquals(AppSound.IDENTIFY, ns("This nick is owned by someone else. Please choose another."))
        assertEquals(AppSound.IDENTIFY, ns("If this is your nick, type: /msg NickServ@services.dal.net IDENTIFY password"))
        // Atheme with ENFORCE.
        assertEquals(AppSound.IDENTIFY, ns("You have 30 seconds to identify to your nickname before it is changed."))
        // Undernet's X (GNUworld), QuakeNet's Q (newserv) and GameSurge's AuthServ (srvx) do NickServ's job.
        assertEquals(AppSound.IDENTIFIED, serviceNoticeSound("X", "AUTHENTICATION SUCCESSFUL as alice"))
        assertEquals(AppSound.IDENTIFY_FAILED, serviceNoticeSound("X", "AUTHENTICATION FAILED as alice (Invalid Password)"))
        assertEquals(AppSound.IDENTIFIED, serviceNoticeSound("Q", "You are now logged in as alice."))
        assertEquals(AppSound.IDENTIFY_FAILED, serviceNoticeSound("Q", "Username or password incorrect."))
        assertEquals(AppSound.IDENTIFIED, serviceNoticeSound("AuthServ", "I recognize you."))
        assertEquals(AppSound.IDENTIFY_FAILED, serviceNoticeSound("AuthServ", "Incorrect password; please try again."))
        // Someone else saying the same is nothing.
        assertNull(serviceNoticeSound("bob", "I recognize you."))
        // Already logged in is neither.
        assertNull(ns("You're already logged into an account"))
        assertNull(ns("You are already logged in as \u0002alice\u0002."))
    }

    @Test
    fun memoServsNewMemoHasItsSound() {
        assertEquals(AppSound.MEMO, serviceNoticeSound("MemoServ", "You have 2 new memos."))
        assertEquals(AppSound.MEMO, serviceNoticeSound("MemoServ", "You have a new memo from bob."))
        assertNull(serviceNoticeSound("MemoServ", "Memo 1 has been deleted."))
    }

    @Test
    fun othersNoticesHaveNone() {
        assertNull(serviceNoticeSound("bob", "You are now identified"))
        assertNull(serviceNoticeSound("ChanServ", "This nickname is registered"))
    }

    @Test
    fun theSoundsPageListsEverySoundOnce() {
        val listed = SOUND_GROUPS.flatMap { it.second }
        assertEquals("listed twice", listed.size, listed.toSet().size)
        assertEquals("missing", AppSound.toggles.toSet() - listed.toSet(), emptySet<AppSound>())
    }

    @Test
    fun capitalsAloneLookLikeCapsLock() {
        assertTrue(looksLikeCapsLock("HELLO EVERYONE"))
        assertTrue(looksLikeCapsLock("\u0002WHERE ARE YOU?\u0002"))
        assertFalse(looksLikeCapsLock("Hello everyone"))
        assertFalse(looksLikeCapsLock("OK"))
        assertFalse(looksLikeCapsLock("NASA and ESA"))
        assertFalse(looksLikeCapsLock("你好你好你好"))
        assertFalse(looksLikeCapsLock("12345 !!!"))
    }

    @Test
    fun packFilesMatchHeidrunsAndOtherClientsNames() {
        assertEquals(AppSound.NETSPLIT, soundForPackFile("netsplit.wav"))
        assertEquals(AppSound.NOTIFY_ONLINE, soundForPackFile("Notify-Online.OGG"))
        assertEquals(AppSound.IDENTIFY_FAILED, soundForPackFile("snd_identify_failed.wav"))
        assertEquals(AppSound.MENTION, soundForPackFile("NickHighlight.wav"))
        assertEquals(AppSound.MESSAGE, soundForPackFile("channel-message.wav"))
        assertEquals(AppSound.OWN_MESSAGE, soundForPackFile("own_msg.mp3"))
        assertNull(soundForPackFile("join.txt"))
        assertNull(soundForPackFile("Intro.mp3"))
    }

    @Test
    fun aPackPrefersHeidrunsOwnName() {
        val m = soundPackMatches(listOf("hilight.wav", "mention.wav", "join.wav", "readme.txt"))
        assertEquals("mention.wav", m["MENTION"])
        assertEquals("join.wav", m["JOIN"])
        assertEquals(2, m.size)
    }

    @Test
    fun aNetsplitsQuitReasonNamesTwoServers() {
        assertTrue(isNetsplitReason("tantalum.libera.chat zirconium.libera.chat"))
        assertTrue(isNetsplitReason("*.net *.split"))
        assertFalse(isNetsplitReason("Ping timeout: 240 seconds"))
        assertFalse(isNetsplitReason("Quit: bye"))
        assertFalse(isNetsplitReason(null))
    }

    @Test
    fun nickServByTheNameTheNetworkGives() {
        assertEquals(AppSound.IDENTIFY, serviceNoticeSound("NS", "This nickname is registered.", nickServ = "NS"))
        assertNull(serviceNoticeSound("NickServ", "This nickname is registered.", nickServ = "NS"))
    }

    @Test
    fun onlyTheNetworksOwnNickServIsAnswered() {
        // None set: the one that spoke first after connecting.
        assertTrue(isTrustedNickServ("", "NickServ@services.libera.chat", "nickserv@Services.Libera.Chat"))
        assertFalse(isTrustedNickServ("", "NickServ@services.libera.chat", "NickServ@user/mallory"))
        assertFalse(isTrustedNickServ("", null, "NickServ@services.libera.chat"))
        // A user@host, or a host alone.
        assertTrue(isTrustedNickServ("NickServ@services.libera.chat", null, "NickServ@services.libera.chat"))
        assertFalse(isTrustedNickServ("NickServ@services.libera.chat", null, "other@services.libera.chat"))
        assertTrue(isTrustedNickServ("services.libera.chat", "x@elsewhere", "NickServ@services.libera.chat"))
        assertFalse(isTrustedNickServ("services.libera.chat", "NickServ@user/mallory", "NickServ@user/mallory"))
    }
}
