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

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Notification sounds: a preview kept quiet when the phone is, and the app's sounds given to the
 * notification categories, each replaced by a new version that keeps what you set for it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationSoundsTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val nm = ctx.getSystemService(NotificationManager::class.java)
    private val am = ctx.getSystemService(AudioManager::class.java)
    private val helper = NotificationHelper(ctx)

    /** Each test's Android starts with no categories, but the flags saying they're made last the process. */
    @Before
    fun noCategoriesYet() {
        for (name in listOf("channelsReady", "alertChannelsReady")) {
            NotificationHelper::class.java.getDeclaredField(name).apply { isAccessible = true }.setBoolean(null, false)
        }
    }

    private fun channel(base: String): NotificationChannel? = nm.getNotificationChannel(helper.versioned(base))

    @Test
    fun aPreviewPlaysOnlyWhenThePhoneWould() {
        am.ringerMode = AudioManager.RINGER_MODE_NORMAL
        assertTrue(helper.previewChannelSound(pm = true))
        am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        assertFalse(helper.previewChannelSound(pm = true))
        am.ringerMode = AudioManager.RINGER_MODE_NORMAL
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        assertFalse(helper.previewChannelSound(pm = false))
        // On another stream it's the app's own sound, not the notification's, so it plays.
        assertTrue(helper.previewChannelSound(pm = false, stream = AppSoundStream.ACCESSIBILITY))
    }

    @Test
    fun eachCategoryGetsANewVersionWithItsSound() {
        helper.ensureChannels()
        assertEquals(NotificationHelper.CH_PM, helper.versioned(NotificationHelper.CH_PM))
        val n = helper.applyAppSounds(mapOf("MENTION" to "content://sounds.example/mention.ogg"))
        assertTrue("$n", n >= 4)
        assertEquals(NotificationHelper.CH_PM + "_s1", helper.versioned(NotificationHelper.CH_PM))
        assertNull(nm.getNotificationChannel(NotificationHelper.CH_PM))
        assertEquals("content://sounds.example/mention.ogg", channel(NotificationHelper.CH_HIGHLIGHT_SOUND)!!.sound.toString())
        // One not chosen gets Heidrun's own, by name.
        assertEquals("android.resource://${ctx.packageName}/raw/snd_private", channel(NotificationHelper.CH_PM)!!.sound.toString())
        // And again: the next version, the one before gone.
        helper.applyAppSounds(emptyMap())
        assertEquals(NotificationHelper.CH_PM + "_s2", helper.versioned(NotificationHelper.CH_PM))
        assertNull(nm.getNotificationChannel(NotificationHelper.CH_PM + "_s1"))
        assertEquals("android.resource://${ctx.packageName}/raw/snd_mention", channel(NotificationHelper.CH_HIGHLIGHT_SOUND)!!.sound.toString())
    }

    @Test
    fun aNetworkSeenAfterSoundsWereAppliedGetsThemToo() {
        helper.applyAppSounds(mapOf("MENTION" to "content://sounds.example/mention.ogg"))
        helper.ensureNetworkChannels("Libera")
        assertEquals("content://sounds.example/mention.ogg", channel(NotificationHelper.networkHighlightChannelId("Libera", sound = true))!!.sound.toString())
        assertEquals("android.resource://${ctx.packageName}/raw/snd_private", channel(NotificationHelper.networkPmChannelId("Libera"))!!.sound.toString())
    }

    @Test
    fun whatYouSetForACategoryIsKept() {
        helper.ensureChannels()
        // As if changed in Android's settings: quieter, no vibration, no badge, through Do Not Disturb.
        val id = helper.versioned(NotificationHelper.CH_PM)
        // The fake Android hands back the category it holds, so it's changed where it's kept.
        val old = nm.getNotificationChannel(id)!!.apply {
            importance = NotificationManager.IMPORTANCE_LOW
            enableVibration(false)
            setShowBadge(false)
            setBypassDnd(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_SECRET
        }
        assertFalse("set up", nm.getNotificationChannel(id)!!.canShowBadge())
        helper.applyAppSounds(emptyMap())
        val now = channel(NotificationHelper.CH_PM)!!
        assertEquals(NotificationManager.IMPORTANCE_LOW, now.importance)
        assertFalse(now.shouldVibrate())
        assertFalse(now.canShowBadge())
        assertTrue(now.canBypassDnd())
        assertEquals(android.app.Notification.VISIBILITY_SECRET, now.lockscreenVisibility)
        assertEquals(old.name, now.name)
    }

    @Test
    fun aMessagePostedAfterUsesTheNewVersion() {
        helper.applyAppSounds(emptyMap())
        helper.notifyHighlight("net", "alice", "alice: hi", playSound = true, from = "alice", originalText = "hi")
        val posted = shadowOf(nm).allNotifications.single()
        assertEquals(helper.versioned(NotificationHelper.CH_HIGHLIGHT_SOUND), posted.channelId)
    }
}
