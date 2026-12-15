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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What notifies, what doesn't, and what Do not disturb holds back. */
class VmNotificationsTest : VmTest() {
    private fun VmHarness.notified(text: String) = notifications().any { text in it }

    @Test
    fun aPrivateMessageNotifiesInTheBackground() {
        val h = app()
        h.join("#c", "alice")
        h.background()
        h.hear(":alice!a@h PRIVMSG me :are you there")
        assertTrue(h.notifications().toString(), h.notified("are you there"))
    }

    @Test
    fun aPrivateMessageAboutAChannelSaysWhichInItsNotification() {
        val h = app(caps = "message-tags")
        h.background()
        h.hear("@+draft/channel-context=#c :alice!a@h PRIVMSG me :about that")
        assertTrue(h.notifications().toString(), h.notified("[#c] about that"))
    }

    @Test
    fun aMentionNotifiesAndAnOrdinaryLineDoesnt() {
        val h = app()
        h.join("#c", "alice")
        h.background()
        h.hear(":alice!a@h PRIVMSG #c :just chatting")
        h.hear(":alice!a@h PRIVMSG #c :me: look at this")
        assertTrue(h.notifications().toString(), h.notified("look at this"))
        assertFalse(h.notifications().toString(), h.notified("just chatting"))
    }

    @Test
    fun theConversationOnScreenDoesntNotify() {
        val h = app()
        h.hear(":alice!a@h PRIVMSG me :first")
        h.look("alice")
        h.hear(":alice!a@h PRIVMSG me :seen already")
        assertFalse(h.notifications().toString(), h.notified("seen already"))
    }

    @Test
    fun withNotificationsOffNothingNotifies() {
        val h = app { copy(notificationsEnabled = false) }
        h.background()
        h.hear(":alice!a@h PRIVMSG me :quiet")
        assertFalse(h.notified("quiet"))
    }

    @Test
    fun ignoringSomeonesNotificationsKeepsTheirMessages() {
        val h = app()
        h.vm.ignoreNotifications(h.netId, "alice")
        h.background()
        h.hear(":alice!a@h PRIVMSG me :still delivered")
        assertTrue(h.lines("alice").any { "still delivered" in it })
        assertFalse(h.notified("still delivered"))
    }

    // Do not disturb.

    private val anHourFromNow get() = System.currentTimeMillis() + 3_600_000L

    @Test
    fun doNotDisturbHoldsBackReadingAndSounds() {
        val h = app { copy(appSoundsEnabled = true, dndUntilMs = anHourFromNow) }
        h.join("#c", "alice")
        h.look("#c")
        h.newSpeech(); h.clearSounds()
        h.hear(":alice!a@h PRIVMSG #c :hello")
        val said = h.newSpeech()
        assertTrue(said.toString(), said.none { "hello" in it })
        assertFalse(h.played(AppSound.MESSAGE))
        // Shown all the same.
        assertTrue(h.lines("#c").any { "hello" in it })
    }

    @Test
    fun doNotDisturbLetsThroughWhoItsToldTo() {
        val h = app { copy(dndUntilMs = anHourFromNow, dndAllowNicks = listOf("alice")) }
        h.join("#c", "alice", "bob")
        h.look("#c")
        h.newSpeech()
        h.hear(":bob!b@h PRIVMSG #c :from bob")
        h.hear(":alice!a@h PRIVMSG #c :from alice")
        val said = h.newSpeech()
        assertTrue(said.toString(), said.any { "from alice" in it })
        assertTrue(said.toString(), said.none { "from bob" in it })
    }

    @Test
    fun doNotDisturbThatHasEndedHoldsNothing() {
        val h = app { copy(dndUntilMs = System.currentTimeMillis() - 1_000L) }
        h.join("#c", "alice")
        h.look("#c")
        h.newSpeech()
        h.hear(":alice!a@h PRIVMSG #c :back to normal")
        assertTrue(h.newSpeech().any { "back to normal" in it })
    }

    @Test
    fun withPrivateMessagesOffAPrivateMessageDoesntNotifyAsAMention() {
        val h = app { copy(notifyOnPrivateMessages = false) }
        h.join("#c", "alice")
        h.background()
        h.hear(":alice!a@h PRIVMSG me :quiet please")
        assertFalse(h.notifications().toString(), h.notified("quiet please"))
        // A mention in a channel still does.
        h.hear(":alice!a@h PRIVMSG #c :me: over here")
        assertTrue(h.notifications().toString(), h.notified("over here"))
    }
    /** alice's private message, in FiSH under a key you share, with Heidrun in the background. */
    private fun anEncryptedPrivateMessage(settings: UiSettings.() -> UiSettings = { this }): VmHarness {
        val h = app(settings = settings)
        h.vm.setE2eBlowfishPassphrase(h.netId, "alice", "sekrit key")
        h.background()
        val line = fail.terrible.dev.heidrun.crypto.BlowfishCipher("sekrit key".toByteArray()).encrypt("meet at noon", "alice", "alice")
        h.hear(":alice!a@h PRIVMSG me :$line")
        // Read and shown in the conversation.
        assertTrue(h.lines("alice").toString(), h.lines("alice").any { "meet at noon" in it })
        return h
    }

    @Test
    fun anEncryptedMessagesTextIsntInItsNotification() {
        val h = anEncryptedPrivateMessage()
        assertTrue(h.notifications().toString(), h.notified(h.ctx.getString(R.string.push_encrypted)))
        assertFalse(h.notifications().toString(), h.notified("meet at noon"))
    }

    @Test
    fun anEncryptedMessagesTextIsInItsNotificationWhenAskedFor() {
        val h = anEncryptedPrivateMessage { copy(encryption = encryption.copy(notifyEncryptedText = true)) }
        assertTrue(h.notifications().toString(), h.notified("meet at noon"))
    }
}
