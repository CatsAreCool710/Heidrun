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
import android.os.Looper
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/**
 * Repeat alerts, caller ID, error notifications, the connection notification, and which
 * network and conversation a pushed message is about.
 */
class VmNotificationsMoreTest : VmTest() {
    private val VmHarness.nm get() = ctx.getSystemService(NotificationManager::class.java)

    /** [buffer]'s conversation notification as posted now, or null when it isn't in the shade. */
    private fun VmHarness.conversation(buffer: String): Notification? =
        shadowOf(nm).getNotification(NotificationHelper.notifTagFor(netId, buffer), NotificationHelper.NOTIF_ID_CONVERSATION)

    /** The time until the next repeat alert, gone by. */
    private fun twoMinutesPass() =
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(REPEAT_ALERT_INTERVAL_MS))

    private val anHourFromNow get() = System.currentTimeMillis() + 3_600_000L

    /** Longer than the keep-alive service's updates wait to coalesce. */
    private val KEEPALIVE_SETTLE_MS = 800L

    // Repeat alerts.

    /** A private message from alice in the background, with Repeat alerts at [times]. */
    private fun aPrivateMessageWithRepeats(times: Int, more: UiSettings.() -> UiSettings = { this }): VmHarness {
        val h = app(settings = { copy(repeatAlerts = times).more() })
        h.background()
        h.hear(":alice!a@h PRIVMSG me :are you there")
        return h
    }

    private fun VmHarness.repeating(buffer: String) = vm.bufKey(netId, buffer) in vm.repeatAlertJobs

    @Test
    fun repeatAlertsComeAsOftenAsSetThenStop() {
        val h = aPrivateMessageWithRepeats(2)
        h.waitFor { h.repeating("alice") }
        val first = h.conversation("alice")!!
        twoMinutesPass()
        h.waitFor { h.conversation("alice") !== first }
        val second = h.conversation("alice")
        twoMinutesPass()
        h.waitFor { h.conversation("alice") !== second }
        h.waitFor { !h.repeating("alice") }
    }

    @Test
    fun aRepeatIsDueByTheClockWithThePhoneAsleep() {
        // A wake-up alarm, as a coroutine's wait counts only the time the phone is awake.
        val h = aPrivateMessageWithRepeats(2)
        h.waitFor { h.repeating("alice") }
        val am = shadowOf(h.ctx.getSystemService(android.app.AlarmManager::class.java))
        assertTrue(am.scheduledAlarms.toString(), am.scheduledAlarms.any { it.type == android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP && it.onAlarmListener != null })
        // Ended with the repeats: none left behind.
        h.nm.cancel(NotificationHelper.notifTagFor(h.netId, "alice"), NotificationHelper.NOTIF_ID_CONVERSATION)
        h.vm.updateSettings { copy(repeatAlerts = 0) }
        twoMinutesPass()
        h.waitFor { !h.repeating("alice") }
        assertTrue(am.scheduledAlarms.toString(), am.scheduledAlarms.none { it.onAlarmListener != null })
    }

    @Test
    fun dismissingTheConversationEndsTheRepeats() {
        val h = aPrivateMessageWithRepeats(3)
        h.waitFor { h.repeating("alice") }
        h.nm.cancel(NotificationHelper.notifTagFor(h.netId, "alice"), NotificationHelper.NOTIF_ID_CONVERSATION)
        twoMinutesPass()
        h.waitFor { !h.repeating("alice") }
        // Not brought back.
        assertNull(h.conversation("alice"))
    }

    /** Once [gone] has taken alice's conversation from the shade, a repeat that comes due isn't an alert. */
    private fun aRepeatForNothingIsntCounted(gone: VmHarness.() -> Unit) {
        val h = aPrivateMessageWithRepeats(3)
        h.waitFor { h.repeating("alice") }
        h.gone()
        twoMinutesPass()
        h.waitFor { !h.repeating("alice") }
        // So it neither holds back the next message, coming at once, nor counts towards a flood.
        assertEquals(SoundGate.PLAY, h.vm.askSoundGate(AppSound.PRIVATE, peek = true))
        SoundGate.shared.settings = SoundGateSettings(alertGapMs = 0L, floodCount = 1)
        assertEquals(SoundGate.PLAY, h.vm.askSoundGate(AppSound.PRIVATE, peek = true))
    }

    @Test
    fun aRepeatDueAfterTheConversationIsDismissedDoesntHoldBackTheNextAlert() = aRepeatForNothingIsntCounted {
        nm.cancel(NotificationHelper.notifTagFor(netId, "alice"), NotificationHelper.NOTIF_ID_CONVERSATION)
    }

    @Test
    fun aRepeatDueAfterTheConversationIsReadDoesntHoldBackTheNextAlert() = aRepeatForNothingIsntCounted {
        vm.notifier.cancelBuffer(netId, "alice")
    }

    @Test
    fun comingBackToHeidrunEndsTheRepeats() {
        val h = aPrivateMessageWithRepeats(3)
        h.waitFor { h.repeating("alice") }
        val first = h.conversation("alice")
        AppVisibility.isForeground = true
        twoMinutesPass()
        h.waitFor { !h.repeating("alice") }
        assertTrue(h.conversation("alice") === first)
    }

    @Test
    fun turningRepeatsDownMeanwhileEndsThem() {
        val h = aPrivateMessageWithRepeats(3)
        h.waitFor { h.repeating("alice") }
        h.vm.updateSettings { copy(repeatAlerts = 0) }
        h.waitFor { h.vm.state.value.settings.repeatAlerts == 0 }
        twoMinutesPass()
        h.waitFor { !h.repeating("alice") }
    }

    @Test
    fun doNotDisturbHasNoRepeats() {
        val h = aPrivateMessageWithRepeats(3) { copy(dndUntilMs = anHourFromNow) }
        h.waitFor { h.conversation("alice") != null }
        assertFalse(h.repeating("alice"))
    }

    // Caller ID.

    private val blocked = ":srv 718 me spammer s@host.example :is messaging you, and you have umode +g."

    @Test
    fun someoneCallerIdBlockedNotifiesOnceAMinuteWithAccept() {
        val h = app()
        h.background()
        h.hear(blocked)
        val title = h.ctx.getString(R.string.notif_callerid_title, "spammer")
        h.waitFor { h.notifications().any { title in it && h.ctx.getString(R.string.notif_callerid_text, "Test") in it } }
        val posted = shadowOf(h.nm).allNotifications.single { it.extras.getCharSequence("android.title") == title }
        assertEquals(listOf(h.ctx.getString(R.string.notif_callerid_accept)), posted.actions.map { it.title.toString() })

        // Within the minute, not again.
        h.nm.cancelAll()
        h.hear(blocked)
        assertFalse(h.notifications().any { title in it })

        h.vm.acceptCallerFromNotification(h.netId, "spammer")
        h.sent { it == "ACCEPT spammer" }
    }

    @Test
    fun callerIdFollowsPrivateMessageNotifications() {
        val h = app(settings = { copy(notifyOnPrivateMessages = false) })
        h.background()
        h.hear(blocked)
        assertFalse(h.notifications().any { "spammer" in it })
    }

    // Errors from the server.

    /** The error notifications posted now, each as its title and text. */
    private fun VmHarness.errorNotifications() = shadowOf(nm).allNotifications
        .filter { it.channelId == NotificationHelper.CH_ERROR }
        .map { it.extras.getCharSequence("android.title").toString() + ": " + it.extras.getCharSequence("android.text") }

    private val failed = ":srv FAIL NICK NICKNAME_RESERVED :Nickname is reserved by a different account"

    @Test
    fun aServerErrorNotifiesOnlyWhereAskedFor() {
        val h = app(profile = { copy(notifyOnErrors = true) })
        h.background()
        h.hear(failed)
        // Titled with the network's name, not *server*.
        h.waitFor { h.errorNotifications() == listOf("Test: FAIL NICK NICKNAME_RESERVED: Nickname is reserved by a different account") }
    }

    @Test
    fun aServerErrorDoesntNotifyWithoutTheSetting() {
        val h = app()
        h.background()
        h.hear(failed)
        assertTrue(h.lines("*server*").any { "NICKNAME_RESERVED" in it })
        assertEquals(emptyList<String>(), h.errorNotifications())
    }

    @Test
    fun aTimeoutIsntNotifiedAsAnError() {
        val h = app(profile = { copy(notifyOnErrors = true) })
        h.background()
        h.vm.handleEvent(h.netId, IrcEvent.Error("Read timed out"))
        h.vm.handleEvent(h.netId, IrcEvent.Error("Nickname is reserved", transient = true))
        h.waitFor { h.lines("*server*").any { "Nickname is reserved" in it } }
        assertEquals(emptyList<String>(), h.errorNotifications())
    }

    @Test
    fun theServersErrorEndingTheConnectionNotifiesInPlaceOfConnectionLost() {
        val h = app(profile = { copy(notifyOnErrors = true) })
        h.background()
        h.server.send("ERROR :You are banned from this server")
        h.waitFor { h.errorNotifications() == listOf("Test: Disconnected: Server error: You are banned from this server") }
        assertFalse(h.notifications().toString(), h.notifications().any { h.ctx.getString(R.string.alert_connection_lost_title, "Test") in it })
    }

    @Test
    fun withoutTheSettingTheServersErrorIsConnectionLost() {
        val h = app()
        h.background()
        h.server.send("ERROR :You are banned from this server")
        h.waitFor { h.notifications().any { h.ctx.getString(R.string.alert_connection_lost_title, "Test") in it && "You are banned" in it } }
        assertEquals(emptyList<String>(), h.errorNotifications())
    }

    @Test
    fun theServersErrorWhileOpenNotifiesOnlyWhenAskedTo() {
        val h = app(profile = { copy(notifyOnErrors = true) }, settings = { copy(notifyWhileOpen = false) })
        h.server.send("ERROR :You are banned from this server")
        h.waitFor { h.lines("*server*").any { "You are banned" in it } }
        assertEquals(emptyList<String>(), h.errorNotifications())
    }

    // The connection notification.

    @Test
    fun theConnectionNotificationNamesTheServerAndItsState() {
        val h = app(settings = { copy(showConnectionStatusNotification = true, keepAliveInBackground = false) })
        val label = "Test, 127.0.0.1:${h.server.port}"
        h.waitFor { h.notifications().any { it.trim() == label + " " + h.ctx.getString(R.string.vm_status_connected) } }

        h.vm.updateSettings { copy(showConnectionStatusNotification = false) }
        h.waitFor { !h.vm.state.value.settings.showConnectionStatusNotification }
        h.vm.refreshConnectionNotification()
        h.waitFor { h.notifications().none { label in it } }
    }

    /** What the app last asked of the keep-alive service, once it has waited to coalesce. */
    private fun VmHarness.lastServiceRequest(): android.content.Intent? {
        idleFor(KEEPALIVE_SETTLE_MS)
        val app = shadowOf(ctx)
        var last: android.content.Intent? = null
        while (true) last = app.nextStartedService ?: return last
    }

    /** By Android's clock as well as ours: it falls behind on a busy machine, and what the app schedules goes by it. */
    private fun VmHarness.idleFor(ms: Long) {
        val until = System.currentTimeMillis() + ms
        val due = android.os.SystemClock.uptimeMillis() + ms
        waitFor(ms + TEST_TIMEOUT_MS) { System.currentTimeMillis() >= until && android.os.SystemClock.uptimeMillis() >= due }
    }

    /** What the keep-alive service, up, is last asked after [drop] ends the connection. */
    private fun keepAliveAfterADrop(settings: UiSettings.() -> UiSettings = { this }, drop: VmHarness.() -> Unit): android.content.Intent? {
        val h = app(settings = { copy(keepAliveInBackground = true).settings() })
        KeepAliveService.isRunning = true
        try {
            h.lastServiceRequest()
            h.drop()
            h.waitFor { h.vm.state.value.connections[h.netId]?.connected == false }
            return h.lastServiceRequest()
        } finally {
            KeepAliveService.isRunning = false
        }
    }

    @Test
    fun theServiceStopsWhenReconnectingIsOff() {
        val last = keepAliveAfterADrop({ copy(autoReconnectEnabled = false) }) { server.drop() }
        assertEquals(KeepAliveService.ACTION_STOP, last?.action)
    }

    @Test
    fun theServiceStopsWhenReconnectingIsHalted() {
        val last = keepAliveAfterADrop {
            server.send("ERROR :Closing Link: me (K-Lined: You are banned from this server)")
            server.drop()
            waitFor { netId in vm.authBlockedReconnect }
        }
        assertEquals(KeepAliveService.ACTION_STOP, last?.action)
    }

    @Test
    fun disconnectingTheLastNetworkStopsTheServiceWhicheverNetworkIsOnScreen() {
        // Another network on screen, as when this one is disconnected from the Networks screen,
        // or with the notification's Quit, which disconnects them all.
        val last = keepAliveAfterADrop {
            vm._state.update { it.copy(activeNetworkId = null) }
            vm.disconnectNetwork(netId)
        }
        assertEquals(KeepAliveService.ACTION_STOP, last?.action)
    }

    @Test
    fun theServiceSaysReconnectingWhileItWill() {
        // The server stays away: it would take the first retry, made at once, and be connected
        // again within moments, before a busy machine looks.
        val last = keepAliveAfterADrop { server.close(); server.drop() }
        assertEquals(KeepAliveService.ACTION_UPDATE, last?.action)
    }

    @Test
    fun turningKeepAliveOffStopsTheServiceAndKeepsTheStatus() {
        val h = app(settings = { copy(keepAliveInBackground = true, showConnectionStatusNotification = true) })
        KeepAliveService.isRunning = true
        try {
            assertEquals(KeepAliveService.ACTION_UPDATE, h.lastServiceRequest()?.action)
            h.vm.updateSettings { copy(keepAliveInBackground = false) }
            assertEquals(KeepAliveService.ACTION_STOP, h.lastServiceRequest()?.action)
            // The service is gone, and its notification with it: the plain one takes its place.
            KeepAliveService.isRunning = false
            val label = "Test, 127.0.0.1:${h.server.port}"
            h.waitFor { h.notifications().any { it.trim() == label + " " + h.ctx.getString(R.string.vm_status_connected) } }
        } finally {
            KeepAliveService.isRunning = false
        }
    }

    // Which network and conversation a pushed message is about.

    @Test
    fun onlyTheConversationOnScreenIsActivelyVisible() {
        val h = app()
        h.join("#Chan", "alice")
        h.look("#Chan")
        // A push names its target as the server spells it.
        assertTrue(h.vm.isBufferActivelyVisible("#chan"))
        assertFalse(h.vm.isBufferActivelyVisible("#other"))
        assertFalse(h.vm.isBufferActivelyVisible(""))
        h.background()
        assertFalse(h.vm.isBufferActivelyVisible("#chan"))
    }

    @Test
    fun theSameNameOnAnotherNetworkIsntOnScreen() {
        val h = app()
        h.join("#Chan", "alice")
        h.look("#Chan")
        val net = splitBufferKey(h.vm.state.value.selectedBuffer).first
        assertTrue(h.vm.isBufferActivelyVisible("#chan", net))
        assertFalse(h.vm.isBufferActivelyVisible("#chan", "elsewhere"))
        // Not known: taken by the name, as before.
        assertTrue(h.vm.isBufferActivelyVisible("#chan", ""))
    }

    @Test
    fun aPushedMessageBelongsToTheNetworkWithThatConversation() {
        val h = app()
        h.join("#c", "alice")
        assertEquals(h.netId to "Test", h.vm.networkForPushTarget("#C"))
        assertNull(h.vm.networkForPushTarget("#nowhere"))
        assertNull(h.vm.networkForPushTarget(""))
    }

    @Test
    fun aZncPushIsAboutTheNetworkZncNames() {
        val h = app()
        val base = h.vm.state.value.networks.single { it.id == h.netId }
        h.suspending { h.repo.upsertNetwork(base.copy(id = "libera", name = "Libera", bouncerNetworkName = "libera")) }
        h.waitFor { h.vm.state.value.networks.any { it.id == "libera" } }

        assertEquals("libera" to "Libera", h.vm.zncPushNetwork(h.netId, "Libera"))
        // ZNC's name for no network, or none given: the one it was set up from.
        assertEquals(h.netId to "Test", h.vm.zncPushNetwork(h.netId, "(No network)"))
        assertEquals(h.netId to "Test", h.vm.zncPushNetwork(h.netId, null))
        // One not imported: still told apart.
        assertEquals(h.netId to "Test – oftc", h.vm.zncPushNetwork(h.netId, "oftc"))
    }

    @Test
    fun aPersonsNoticeNotifiesAsTheirConversationSoAReplyGoesToThem() {
        val h = app()
        h.hear(":carol!c@h PRIVMSG me :hello")
        h.look("carol")
        h.background()
        h.hear(":bob!b@h NOTICE me :what's your address?")
        // Shown in the conversation that was open, carol's, but the notification, and so its
        // Reply, is bob's.
        assertTrue(h.lines("carol").toString(), h.lines("carol").any { "what's your address?" in it })
        h.waitFor { h.conversation("bob") != null }
        assertNull(h.conversation("carol"))
    }

    @Test
    fun readingAPersonsNoticeWhereItsShownClearsItsNotification() {
        val h = app()
        h.hear(":carol!c@h PRIVMSG me :hello")
        h.look("carol")
        h.background()
        h.hear(":bob!b@h NOTICE me :what's your address?")
        h.waitFor { h.conversation("bob") != null }
        // Back in Heidrun, read in carol's conversation, where it was shown.
        AppVisibility.isForeground = true
        AppVisibility.isActivityStarted = true
        h.look("*server*")
        h.look("carol")
        h.waitFor { h.conversation("bob") == null }
    }

    @Test
    fun aPrivateMessageAfterTheNoticeKeepsItsNotification() {
        val h = app()
        h.hear(":carol!c@h PRIVMSG me :hello")
        h.look("carol")
        h.background()
        h.hear(":bob!b@h NOTICE me :what's your address?")
        h.hear(":bob!b@h PRIVMSG me :and your phone?")
        h.waitFor { h.conversation("bob") != null }
        AppVisibility.isForeground = true
        AppVisibility.isActivityStarted = true
        h.look("*server*")
        h.look("carol")
        h.hear(":srv NOTICE me :settled")
        // bob's message isn't read yet: his conversation is.
        assertTrue(h.conversation("bob") != null)
    }

    @Test
    fun aLostConnectionSoundsOnceWhenHeidrunPlaysItsOwnSoundInTheBackground() {
        val h = app { copy(appSoundsEnabled = true, appSoundsInBackground = true, keepAliveInBackground = true) }
        KeepAliveService.isRunning = true
        try {
            h.background()
            h.clearSounds()
            h.server.drop()
            val title = h.ctx.getString(R.string.alert_connection_lost_title, "Test")
            val posted = { shadowOf(h.ctx.getSystemService(android.app.NotificationManager::class.java)).allNotifications
                .firstOrNull { it.extras.getCharSequence("android.title")?.toString() == title } }
            h.waitFor { posted() != null }
            // Heidrun's own Disconnected sound played, so the notification makes none.
            assertTrue(h.played(AppSound.DISCONNECTED))
            assertEquals(android.app.Notification.GROUP_ALERT_SUMMARY, posted()!!.groupAlertBehavior)
        } finally {
            KeepAliveService.isRunning = false
        }
    }

    /** A private message in the background with Heidrun playing its own sound, the ringer at [ringer]: whether the phone vibrated. */
    private fun vibratesWithOwnSound(ringer: Int): Boolean {
        val h = app { copy(appSoundsEnabled = true, appSoundsInBackground = true, keepAliveInBackground = true) }
        KeepAliveService.isRunning = true
        try {
            h.ctx.getSystemService(android.media.AudioManager::class.java).ringerMode = ringer
            val vibrator = shadowOf(h.ctx.getSystemService(android.os.Vibrator::class.java))
            h.background()
            h.hear(":alice!a@h PRIVMSG me :are you there")
            h.waitFor { h.conversation("alice") != null }
            assertTrue(h.played(AppSound.PRIVATE))
            return vibrator.vibrationAttributesFromLastVibration != null || vibrator.audioAttributesFromLastVibration != null
        } finally {
            KeepAliveService.isRunning = false
        }
    }

    @Test
    fun withHeidrunsOwnSoundAMessageStillVibratesOnVibrate() {
        // Posted without a sound, as Heidrun plays its own; the vibration Android gives it on
        // vibrate is Heidrun's to give too.
        assertTrue(vibratesWithOwnSound(android.media.AudioManager.RINGER_MODE_VIBRATE))
    }

    @Test
    fun withHeidrunsOwnSoundAMessageDoesntVibrateWhereItsCategoryWouldnt() {
        // Its category doesn't vibrate, and the phone isn't on vibrate.
        assertFalse(vibratesWithOwnSound(android.media.AudioManager.RINGER_MODE_NORMAL))
    }

    @Test
    fun aRepeatSoundsAsTheFirstAlertDid() {
        val h = app(settings = { copy(repeatAlerts = 1, appSoundsEnabled = true, appSoundsInBackground = true, keepAliveInBackground = true) })
        KeepAliveService.isRunning = true
        try {
            h.background()
            h.hear(":alice!a@h PRIVMSG me :are you there")
            h.waitFor { h.repeating("alice") }
            val first = h.conversation("alice")!!
            // Heidrun's own sound, with Play sounds in the background on, and none from Android.
            assertTrue(h.played(AppSound.PRIVATE))
            Thread.sleep(300)
            h.clearSounds()
            twoMinutesPass()
            h.waitFor { h.conversation("alice") !== first }
            h.waitFor { h.played(AppSound.PRIVATE) }
            assertEquals(Notification.GROUP_ALERT_SUMMARY, h.conversation("alice")!!.groupAlertBehavior)
        } finally {
            KeepAliveService.isRunning = false
        }
    }

    @Test
    fun aRepeatHasTheRemindersSoundWhenThatsOn() {
        val h = app(settings = { copy(repeatAlerts = 1, appSoundsEnabled = true, appSoundsOff = emptySet(), appSoundsInBackground = true, keepAliveInBackground = true) })
        KeepAliveService.isRunning = true
        try {
            h.background()
            h.hear(":alice!a@h PRIVMSG me :are you there")
            h.waitFor { h.repeating("alice") }
            assertTrue(h.played(AppSound.PRIVATE))
            assertFalse(h.played(AppSound.REMINDER))
            Thread.sleep(300)
            h.clearSounds()
            twoMinutesPass()
            h.waitFor { h.played(AppSound.REMINDER) }
            assertFalse(h.played(AppSound.PRIVATE))
        } finally {
            KeepAliveService.isRunning = false
        }
    }

    @Test
    fun repeatsDueTogetherSoundOnce() {
        val h = app(settings = { copy(repeatAlerts = 1, appSoundsEnabled = true, appSoundsInBackground = true, keepAliveInBackground = true) })
        KeepAliveService.isRunning = true
        try {
            h.background()
            h.server.send(":alice!a@h PRIVMSG me :are you there")
            h.hear(":bob!b@h PRIVMSG me :and you")
            h.waitFor { h.repeating("alice") && h.repeating("bob") }
            Thread.sleep(300)
            h.clearSounds()
            val before = synchronized(h.vm.soundNotes) { h.vm.soundNotes.toList() }
            twoMinutesPass()
            h.waitFor { !h.repeating("alice") && !h.repeating("bob") }
            // One of them sounds, and the other, due at the same moment, is held back.
            assertTrue(h.played(AppSound.PRIVATE))
            val notes = synchronized(h.vm.soundNotes) { h.vm.soundNotes.filter { n -> before.none { it === n } }.map { "${it.text}: ${it.how}" } }
            assertTrue(notes.toString(), "PRIVATE: not played: too soon after another" in notes)
        } finally {
            KeepAliveService.isRunning = false
        }
    }

    @Test
    fun theSameWordsFromSomeoneInTwoChannelsAtOnceNotifyInBoth() {
        val h = app(caps = "echo-message server-time message-tags")
        h.join("#a", "alice")
        h.join("#b", "alice")
        h.background()
        // In the same second, on a server that gives messages no ids.
        val now = java.time.Instant.now()
        h.hear("@time=$now :alice!a@h PRIVMSG #a :me: look")
        h.hear("@time=$now :alice!a@h PRIVMSG #b :me: look")
        h.waitFor { h.conversation("#a") != null }
        h.waitFor { h.conversation("#b") != null }
    }
}
