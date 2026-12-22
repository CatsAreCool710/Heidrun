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

import android.app.Notification
import android.app.NotificationManager
import android.media.AudioManager
import android.os.Looper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Vibrate in the background: what can sound while Heidrun isn't on screen vibrates as In-app
 * vibration has it, with or without its sound, once for each event, in place of its notification's
 * vibration and Vibrate for mentions and private messages.
 */
class VmBackgroundVibrationTest : VmTest() {
    /** Each vibration started, in order: an event's own by its sound's name, a category's as "category". */
    private val vibrations = CopyOnWriteArrayList<String>()
    /** Each Vibrate for mentions and private messages. */
    private val highlightVibrations = CopyOnWriteArrayList<Boolean>()
    /** Each notification category whose sound Heidrun played for a notification posted silently. */
    private val channelSounds = CopyOnWriteArrayList<String>()

    @After
    fun forget() {
        KeepAliveService.isRunning = false
        vibrationStarted = null
        highlightVibrated = null
        NotificationHelper.channelSoundPlayed = null
    }

    /**
     * Heidrun in the background with Keep the connection alive running, In-app vibration on and
     * the ringer at [ringer], as [settings] has the rest; in #a with alice.
     */
    private fun inTheBackground(ringer: Int = AudioManager.RINGER_MODE_NORMAL, settings: UiSettings.() -> UiSettings): VmHarness {
        val h = app { copy(keepAliveInBackground = true, appHapticsEnabled = true).settings() }
        KeepAliveService.isRunning = true
        h.ctx.getSystemService(AudioManager::class.java).ringerMode = ringer
        h.join("#a", "alice")
        h.background()
        h.pastTheSoundGap()
        h.clearSounds()
        vibrationStarted = { vibrations += it }
        highlightVibrated = { highlightVibrations += it }
        NotificationHelper.channelSoundPlayed = { channelSounds += it }
        return h
    }

    private val UiSettings.vibrating get() = copy(sounds = sounds.copy(vibrateInBackground = true))

    private fun VmHarness.conversation(buffer: String): Notification? =
        shadowOf(ctx.getSystemService(NotificationManager::class.java))
            .getNotification(NotificationHelper.notifTagFor(netId, buffer), NotificationHelper.NOTIF_ID_CONVERSATION)

    /** Posted without its category's sound or vibration, for Heidrun to give its own. */
    private val Notification.silent get() = groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY

    @Test
    fun withItOffNothingIsFeltThatWasntBefore() {
        // Play sounds in the background on: the channel's message sounds without vibrating, and
        // the private message vibrates as its category would and with Vibrate for mentions and
        // private messages, as before there was a switch.
        val on = inTheBackground(AudioManager.RINGER_MODE_VIBRATE) {
            copy(appSoundsEnabled = true, appSoundsInBackground = true, vibrateOnHighlight = true, bufferSounds = BufferSounds.ALL)
        }
        on.hear(":alice!a@h PRIVMSG #a :anyone around")
        on.waitFor { on.played(AppSound.MESSAGE) }
        on.hear(":bob!b@h PRIVMSG me :are you there")
        on.waitFor { on.conversation("bob") != null }
        assertTrue(on.played(AppSound.PRIVATE))
        assertTrue(on.conversation("bob")!!.silent)
        assertEquals(listOf("category", "PRIVATE"), vibrations.toList())
        assertEquals(listOf(true), highlightVibrations.toList())
        assertEquals(emptyList<String>(), channelSounds.toList())
    }

    @Test
    fun withItAndBackgroundSoundsOffNotificationsAreAsBefore() {
        val h = inTheBackground(AudioManager.RINGER_MODE_VIBRATE) {
            copy(appSoundsEnabled = true, vibrateOnHighlight = true, bufferSounds = BufferSounds.ALL)
        }
        h.hear(":alice!a@h PRIVMSG #a :anyone around")
        h.hear(":bob!b@h PRIVMSG me :are you there")
        h.waitFor { h.conversation("bob") != null }
        // Android sounds and vibrates for the notification; Heidrun only as Vibrate for mentions
        // and private messages says.
        assertFalse(h.conversation("bob")!!.silent)
        assertFalse(h.played(AppSound.MESSAGE))
        assertEquals(listOf("PRIVATE"), vibrations.toList())
        assertEquals(listOf(true), highlightVibrations.toList())
        assertEquals(emptyList<String>(), channelSounds.toList())
    }

    @Test
    fun aMessageVibratesWithItsSoundOff() {
        // With In-app sounds and Play sounds in the background both off.
        val h = inTheBackground { copy(bufferSounds = BufferSounds.ALL).vibrating }
        h.hear(":alice!a@h PRIVMSG #a :anyone around")
        h.waitFor { vibrations.isNotEmpty() }
        assertEquals(listOf("MESSAGE"), vibrations.toList())
        assertFalse(h.played(AppSound.MESSAGE))
    }

    @Test
    fun aPrivateMessageVibratesOnceAsHeidrunHasIt() {
        // On vibrate, its category would vibrate, and Vibrate for mentions and private messages
        // too: only Heidrun's own vibration is felt.
        val h = inTheBackground(AudioManager.RINGER_MODE_VIBRATE) { copy(vibrateOnHighlight = true).vibrating }
        h.hear(":bob!b@h PRIVMSG me :are you there")
        h.waitFor { h.conversation("bob") != null }
        assertTrue(h.conversation("bob")!!.silent)
        assertEquals(listOf("PRIVATE"), vibrations.toList())
        assertEquals(emptyList<Boolean>(), highlightVibrations.toList())
        // Android wouldn't have sounded on vibrate, so nor does Heidrun for it.
        assertEquals(emptyList<String>(), channelSounds.toList())
    }

    @Test
    fun withoutHeidrunsSoundTheNotificationsOwnStillPlays() {
        val h = inTheBackground { vibrating }
        h.hear(":bob!b@h PRIVMSG me :are you there")
        h.waitFor { h.conversation("bob") != null }
        // Posted silently, so its category can't vibrate, and its sound played as Android would.
        assertTrue(h.conversation("bob")!!.silent)
        assertEquals(1, channelSounds.size)
        assertEquals(listOf("PRIVATE"), vibrations.toList())
        assertFalse(h.played(AppSound.PRIVATE))
    }

    @Test
    fun withBackgroundSoundsTooAMentionSoundsAndVibratesOnce() {
        val h = inTheBackground(AudioManager.RINGER_MODE_VIBRATE) {
            copy(appSoundsEnabled = true, appSoundsInBackground = true, vibrateOnHighlight = true).vibrating
        }
        h.hear(":alice!a@h PRIVMSG #a :me: look")
        h.waitFor { h.conversation("#a") != null }
        h.waitFor { vibrations.isNotEmpty() }
        assertTrue(h.played(AppSound.MENTION))
        assertEquals(listOf("MENTION"), vibrations.toList())
        assertEquals(emptyList<Boolean>(), highlightVibrations.toList())
        assertEquals(emptyList<String>(), channelSounds.toList())
    }

    @Test
    fun soundAndVibrationAreHeldBackTogether() {
        // Two private messages at once: the second is too soon after the first, and is posted
        // without sound and without vibrating.
        val h = inTheBackground { vibrating }
        h.server.send(":bob!b@h PRIVMSG me :are you there")
        h.hear(":carol!c@h PRIVMSG me :and you")
        h.waitFor { h.conversation("bob") != null && h.conversation("carol") != null }
        assertEquals(listOf("PRIVATE"), vibrations.toList())
        assertEquals(1, channelSounds.size)
        assertTrue(h.conversation("bob")!!.silent && h.conversation("carol")!!.silent)
    }

    @Test
    fun aLostConnectionVibratesOnceInPlaceOfItsCategory() {
        val h = inTheBackground(AudioManager.RINGER_MODE_VIBRATE) { vibrating }
        h.server.drop()
        val title = h.ctx.getString(R.string.alert_connection_lost_title, "Test")
        val posted = { shadowOf(h.ctx.getSystemService(NotificationManager::class.java)).allNotifications
            .firstOrNull { it.extras.getCharSequence("android.title")?.toString() == title } }
        h.waitFor { posted() != null }
        h.waitFor { vibrations.isNotEmpty() }
        assertTrue(posted()!!.silent)
        assertEquals(listOf("DISCONNECTED"), vibrations.toList())
    }

    @Test
    fun aRepeatVibratesOnceAsTheFirstAlertDid() {
        val h = inTheBackground(AudioManager.RINGER_MODE_VIBRATE) { copy(repeatAlerts = 1, vibrateOnHighlight = true).vibrating }
        h.hear(":bob!b@h PRIVMSG me :are you there")
        h.waitFor { h.conversation("bob") != null }
        assertEquals(listOf("PRIVATE"), vibrations.toList())
        vibrations.clear()
        val first = h.conversation("bob")!!
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(REPEAT_ALERT_INTERVAL_MS))
        h.waitFor { h.conversation("bob") !== first }
        h.waitFor { vibrations.isNotEmpty() }
        assertTrue(h.conversation("bob")!!.silent)
        assertEquals(listOf("PRIVATE"), vibrations.toList())
        assertEquals(emptyList<Boolean>(), highlightVibrations.toList())
    }

    @Test
    fun itKeepsToWhatKeepsBackgroundSoundsQuiet() {
        val h = inTheBackground { copy(bufferSounds = BufferSounds.ALL).vibrating }
        // Keep the connection alive not running.
        KeepAliveService.isRunning = false
        h.hear(":alice!a@h PRIVMSG #a :anyone around")
        KeepAliveService.isRunning = true
        // Heidrun's Do not disturb.
        h.vm.updateSettings { copy(dndUntilMs = System.currentTimeMillis() + 3_600_000L) }
        h.waitFor { h.vm.state.value.settings.dndUntilMs > 0L }
        h.pastTheSoundGap()
        h.hear(":alice!a@h PRIVMSG #a :still there")
        assertEquals(emptyList<String>(), vibrations.toList())
        h.vm.updateSettings { copy(dndUntilMs = 0L) }
        h.waitFor { h.vm.state.value.settings.dndUntilMs == 0L }
        // A muted channel; the server buffer, where the test's own notice comes, isn't.
        h.vm.muteBufferUntil(h.vm.bufKey(h.netId, "#a"), System.currentTimeMillis() + 3_600_000L)
        h.pastTheSoundGap()
        h.hear(":alice!a@h PRIVMSG #a :hello?")
        assertFalse(vibrations.toString(), "MESSAGE" in vibrations)
    }
}
