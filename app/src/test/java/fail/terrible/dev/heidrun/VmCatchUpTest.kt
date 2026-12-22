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
import fail.terrible.dev.heidrun.push.HexPushService
import fail.terrible.dev.heidrun.push.PushNotifyPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.unifiedpush.android.connector.data.PushMessage
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Catching up after the phone was off: the pushes held for it and the bouncer's playback of what
 * was missed sound once between them, on every network, while what's said now still sounds.
 */
class VmCatchUpTest : VmTest() {
    private val caps = "server-time message-tags"
    private val iso = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC)
    private fun stamp(ms: Long) = iso.format(java.time.Instant.ofEpochMilli(ms))

    /** A second network, Other, on a server of its own, connected. */
    private fun VmHarness.otherNetwork(): FakeIrcServer {
        val other = FakeIrcServer(caps)
        val net = vm.state.value.networks.first { it.id == netId }.copy(id = "other", name = "Other", port = other.port)
        suspending { repo.upsertNetwork(net) }
        waitFor { vm.state.value.networks.any { it.id == "other" } }
        vm.connectNetwork("other")
        waitFor { vm.state.value.connections["other"]?.let { it.connected && it.registered } == true }
        return other
    }

    /** [line] from [server], then everything it set off. */
    private fun VmHarness.hearFrom(server: FakeIrcServer, line: String) {
        server.send(line)
        val marker = "sync-${System.nanoTime()}"
        server.send(":srv NOTICE me :$marker")
        waitFor { vm.state.value.buffers.values.any { b -> b.messages.any { marker in it.text } } }
    }

    /** Each message in the notifications now, with the time it says it was sent. */
    private fun VmHarness.notifiedTimes(): Map<String, Long> =
        shadowOf(ctx.getSystemService(android.app.NotificationManager::class.java)).allNotifications.flatMap { n ->
            n.extras.getParcelableArray("android.messages").orEmpty().map { it as android.os.Bundle }
                .map { it.getCharSequence("text").toString() to it.getLong("time") }
        }.toMap()

    @Test
    fun afterARebootWhatWasMissedSoundsOnceAndWhatsSaidNowStillSounds() {
        val h = app(caps = caps) { copy(vibrateOnHighlight = true) }
        val other = h.otherNetwork()
        // Each line's server's clock is known, as soju stamps its own lines.
        val sounded = CopyOnWriteArrayList<String>()
        val vibrated = CopyOnWriteArrayList<Boolean>()
        try {
            h.join("#a", "alice")
            h.hearFrom(other, ":me!u@h JOIN #b")
            h.hear("@time=${stamp(System.currentTimeMillis())} PING :clock")
            h.hearFrom(other, "@time=${stamp(System.currentTimeMillis())} PING :clock")
            h.background()
            h.waitFor { PushNotifyPolicy.read(h.ctx).let { it.notificationsEnabled && it.vibrate } }
            // The phone has just started: nothing has sounded yet.
            SoundGate.shared.reset()
            NotificationHelper.posted = { n ->
                // A conversation's notification posted with its sound.
                if (n.category == Notification.CATEGORY_MESSAGE && n.groupAlertBehavior != Notification.GROUP_ALERT_SUMMARY) {
                    sounded += n.extras.getCharSequence("android.title").toString()
                }
            }
            highlightVibrated = { vibrated += it }
            val t0 = System.currentTimeMillis()
            val min = 60_000L
            // The pushes held while the phone was off, arriving as it comes back, before Heidrun
            // has a view model for the push service to find.
            val pushes = listOf(
                "@time=${stamp(t0 - 9 * min)};msgid=p1 :bob!b@h PRIVMSG me :pushed one",
                "@time=${stamp(t0 - 8 * min)};msgid=p2 :carol!c@h PRIVMSG me :pushed two",
                "@time=${stamp(t0 - 7 * min)};msgid=p3 :dave!d@h PRIVMSG #a :me: pushed three",
            )
            val service = Robolectric.buildService(HexPushService::class.java).create().get()
            for (p in pushes) service.onMessage(PushMessage(p.toByteArray(), true), "default")
            // Then the bouncers' playback on both networks, oldest first, without a batch: one of
            // them a message pushed already.
            h.server.send("@time=${stamp(t0 - 9 * min)};msgid=p1 :bob!b@h PRIVMSG me :pushed one")
            h.server.send("@time=${stamp(t0 - 6 * min)};msgid=r1 :alice!a@h PRIVMSG #a :me: replayed one")
            other.send("@time=${stamp(t0 - 5 * min)};msgid=r2 :erin!e@h PRIVMSG me :replayed two")
            other.send("@time=${stamp(t0 - 4 * min)};msgid=r3 :frank!f@h PRIVMSG #b :me: replayed three")
            h.hear(":srv NOTICE me :replayed")
            h.hearFrom(other, ":srv NOTICE me :replayed")
            h.waitFor { h.notifiedTimes().keys.containsAll(listOf("me: replayed one", "replayed two", "me: replayed three")) }
            assertEquals("sounded $sounded", 1, sounded.size)
            assertEquals("vibrated $vibrated", 1, vibrated.size)

            // Said just now, meanwhile: it sounds.
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))
            h.hear("@time=${stamp(System.currentTimeMillis())};msgid=n1 :alice!a@h PRIVMSG #a :me: are you back")
            assertEquals("sounded $sounded", 2, sounded.size)
            assertEquals("vibrated $vibrated", 2, vibrated.size)
            // More of the playback after it is still caught up quietly.
            h.hearFrom(other, "@time=${stamp(t0 - 3 * min)};msgid=r4 :gina!g@h PRIVMSG me :replayed four")
            assertEquals("sounded $sounded", 2, sounded.size)
            assertEquals("vibrated $vibrated", 2, vibrated.size)

            // Every one of them notified, each at the time it was sent.
            val times = h.notifiedTimes()
            val sent = mapOf(
                "pushed one" to t0 - 9 * min, "pushed two" to t0 - 8 * min, "me: pushed three" to t0 - 7 * min,
                "me: replayed one" to t0 - 6 * min, "replayed two" to t0 - 5 * min, "me: replayed three" to t0 - 4 * min,
                "replayed four" to t0 - 3 * min,
            )
            for ((text, at) in sent) assertEquals("$text in $times", at, times[text])
            // The one pushed and played back is notified once.
            assertEquals(1, h.notifications().count { "pushed one" in it })
            assertTrue(times.toString(), "me: are you back" in times)
        } finally {
            NotificationHelper.posted = null
            highlightVibrated = null
            runCatching { h.vm.disconnectNetwork("other") }
            other.close()
        }
    }
}
