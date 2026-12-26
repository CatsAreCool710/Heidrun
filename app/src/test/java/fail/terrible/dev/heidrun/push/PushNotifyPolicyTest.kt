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

package fail.terrible.dev.heidrun.push

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.AppSoundStream
import fail.terrible.dev.heidrun.BackgroundSoundRoute
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.VibrateIntensity
import fail.terrible.dev.heidrun.data.ChannelPrefs
import fail.terrible.dev.heidrun.data.SettingsJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The settings a pushed message is checked against while Heidrun isn't running: kept for the
 * push service, and what they let through.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PushNotifyPolicyTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val hour = 60L * 60 * 1000

    private fun net(id: String, vararg masks: String) =
        SettingsJson.defaultNetworks().first().copy(id = id, name = id, highlightIgnoreMasks = masks.toList())

    @Test
    fun beforeAnythingIsKeptItsTheAppsDefaults() {
        val p = PushNotifyPolicy.read(ctx)
        val d = UiSettings()
        assertEquals(d.notificationsEnabled, p.notificationsEnabled)
        assertEquals(d.notifyOnHighlights, p.notifyHighlights)
        assertEquals(d.notifyOnPrivateMessages, p.notifyPrivateMessages)
        assertEquals(d.vibrateIntensity, p.vibrateIntensity)
        assertTrue(p.muteMasks.isEmpty() && p.mutedBuffers.isEmpty())
        assertTrue(PushNotifyPolicy.bubblesEnabled(ctx))
        assertNull(PushNotifyPolicy.backgroundStream(ctx))
        assertEquals(fail.terrible.dev.heidrun.SoundGateSettings(), p.soundGate)
    }

    @Test
    fun theSoundSpacingIsKeptForPushes() {
        val sounds = fail.terrible.dev.heidrun.SoundChoices(
            soundGapMs = 1_000, alertGapMs = 0, quietFloods = false, floodCount = 7, catchUp = fail.terrible.dev.heidrun.CatchUpSound.NONE,
            limitFloods = false, catchUpMinutes = 5, floodWindowSeconds = 20, floodLullSeconds = 3, importantAlways = false,
        )
        PushNotifyPolicy.store(ctx, UiSettings(sounds = sounds), emptyList())
        assertEquals(sounds.gate, PushNotifyPolicy.read(ctx).soundGate)
        // Damaged: as the gate starts.
        ctx.getSharedPreferences("heidrun_push_policy", Context.MODE_PRIVATE).edit().putString("sound_gate", "{ broken").commit()
        assertEquals(fail.terrible.dev.heidrun.SoundGateSettings(), PushNotifyPolicy.read(ctx).soundGate)
    }

    @Test
    fun whatIsKeptIsReadBack() {
        val s = UiSettings().copy(
            notificationsEnabled = false, notifyOnHighlights = false, notifyOnPrivateMessages = false,
            playSoundOnHighlight = false, vibrateOnHighlight = false, vibrateIntensity = VibrateIntensity.entries.last(),
            bubblesEnabled = false, dndUntilMs = 12345L, dndAllowPrivate = true, dndAllowNicks = listOf("alice"),
            zncPushText = true,
        )
        PushNotifyPolicy.store(ctx, s, listOf(net("a", "bot*", " "), net("b")))
        val p = PushNotifyPolicy.read(ctx)
        assertFalse(p.notificationsEnabled || p.notifyHighlights || p.notifyPrivateMessages || p.playSound || p.vibrate)
        assertEquals(VibrateIntensity.entries.last(), p.vibrateIntensity)
        assertEquals(mapOf("a" to listOf("bot*")), p.muteMasks)
        assertEquals(12345L, p.dndUntilMs)
        assertTrue(p.dndAllowPrivate && p.zncPushText)
        assertEquals(setOf("alice"), p.dndAllowNicks)
        assertFalse(PushNotifyPolicy.bubblesEnabled(ctx))
    }

    @Test
    fun theBackgroundSoundFollowsTheAppsOwnUnlessThatsNotifications() {
        val same = UiSettings().copy(backgroundSoundRoute = BackgroundSoundRoute.SAME_AS_APP)
        PushNotifyPolicy.store(ctx, same.copy(appSoundStream = AppSoundStream.entries.first { it != AppSoundStream.NOTIFICATION }), emptyList())
        assertEquals(AppSoundStream.entries.first { it != AppSoundStream.NOTIFICATION }, PushNotifyPolicy.backgroundStream(ctx))
        PushNotifyPolicy.store(ctx, same.copy(appSoundStream = AppSoundStream.NOTIFICATION), emptyList())
        assertNull(PushNotifyPolicy.backgroundStream(ctx))
    }

    @Test
    fun aMutedChannelIsMutedOnItsNetworkOnly() {
        // Kept under its lower-cased key, as the app keeps it.
        PushNotifyPolicy.store(ctx, UiSettings(), emptyList(), mapOf("a::#quiet" to ChannelPrefs(muted = true)))
        val p = PushNotifyPolicy.read(ctx)
        assertTrue(p.mutesBuffer("a", "#quiet"))
        assertTrue(p.mutesBuffer("a", "#QUIET"))
        assertFalse(p.mutesBuffer("b", "#quiet"))
        assertFalse(p.mutesBuffer("a", "#loud"))
        // A push that doesn't say its network matches the name on any.
        assertTrue(p.mutesBuffer("", "#quiet"))
        assertFalse(p.mutesBuffer("", "#uiet"))
        assertFalse(p.mutesBuffer("a", ""))
    }

    @Test
    fun aChannelsFilterHidesWhatDoesntMentionYou() {
        val nets = listOf(net("a").copy(nick = "me", altNick = "me_"), net("b").copy(nick = "other", altNick = null))
        val prefs = mapOf("a::#ads" to ChannelPrefs(lineFilters = listOf("*pack*"), highlightWords = listOf("comet")))
        val s = UiSettings(extraHighlightWords = listOf("pizza"), highlightOnNick = true)
        PushNotifyPolicy.store(ctx, s, nets, prefs, nicks = mapOf("a" to "guest1"))
        val p = PushNotifyPolicy.read(ctx)
        assertTrue(p.hidesLine("a", "#ADS", "get \u0002PACK\u0002 1"))
        assertFalse(p.hidesLine("a", "#ads", "hello"))
        assertFalse(p.hidesLine("b", "#ads", "pack"))
        assertFalse(p.hidesLine("a", "#other", "pack"))
        for (m in listOf("Me", "me_", "guest1", "pizza", "comet")) assertFalse(m, p.hidesLine("a", "#ads", "$m: pack"))
        // Another network's nick isn't yours here, and a word within another is no mention.
        assertTrue(p.hidesLine("a", "#ads", "other pack, some comets"))
        // A push that doesn't say its network: the name on any, and your nick on any.
        assertTrue(p.hidesLine("", "#ads", "pack"))
        assertFalse(p.hidesLine("", "#ads", "other: pack"))
        // Your nick no longer highlights: it's no mention then, as over the connection.
        PushNotifyPolicy.store(ctx, s.copy(highlightOnNick = false), nets, prefs)
        assertTrue(PushNotifyPolicy.read(ctx).hidesLine("a", "#ads", "me: pack"))
        // None any more, or kept from before there were any, or damaged.
        PushNotifyPolicy.store(ctx, s, nets)
        assertFalse(PushNotifyPolicy.read(ctx).hidesLine("a", "#ads", "pack"))
        val kept = ctx.getSharedPreferences("heidrun_push_policy", Context.MODE_PRIVATE)
        kept.edit().remove("line_filters").commit()
        assertFalse(PushNotifyPolicy.read(ctx).hidesLine("a", "#ads", "pack"))
        kept.edit().putString("line_filters", "{ broken").commit()
        assertFalse(PushNotifyPolicy.read(ctx).hidesLine("a", "#ads", "pack"))
    }

    @Test
    fun aMuteForAWhileEnds() {
        val now = System.currentTimeMillis()
        PushNotifyPolicy.store(ctx, UiSettings(), emptyList(), mapOf(
            "a::#soon" to ChannelPrefs(mutedUntilMs = now + hour),
            "a::#over" to ChannelPrefs(mutedUntilMs = now - hour),
        ))
        val p = PushNotifyPolicy.read(ctx)
        assertTrue(p.mutesBuffer("a", "#soon", now))
        assertFalse(p.mutesBuffer("a", "#soon", now + 2 * hour))
        assertFalse(p.mutesBuffer("a", "#over", now))
    }

    @Test
    fun aMuteFromANotificationIsAddedToThoseKept() {
        val now = System.currentTimeMillis()
        PushNotifyPolicy.store(ctx, UiSettings(), emptyList(), mapOf("a::#one" to ChannelPrefs(mutedUntilMs = now + hour)))
        PushNotifyPolicy.setMutedUntil(ctx, "a::#Two", now + hour)
        val p = PushNotifyPolicy.read(ctx)
        assertTrue(p.mutesBuffer("a", "#one", now))
        assertTrue(p.mutesBuffer("a", "#two", now))
    }

    @Test
    fun ignoreMasksApplyOnTheirNetworkOrAnyWhenItsUnknown() {
        PushNotifyPolicy.store(ctx, UiSettings(), listOf(net("a", "bot*"), net("b", "/^spam\\d+$/")))
        val p = PushNotifyPolicy.read(ctx)
        assertTrue(p.mutesNick("a", "botty"))
        assertFalse(p.mutesNick("b", "botty"))
        assertTrue(p.mutesNick("b", "spam42"))
        assertTrue(p.mutesNick("", "botty"))
        assertTrue(p.mutesNick("", "spam42"))
        assertFalse(p.mutesNick("a", "alice"))
        assertFalse(p.mutesNick("a", null))
    }

    @Test
    fun doNotDisturbHoldsAllButWhoItLetsThrough() {
        val now = System.currentTimeMillis()
        val on = PushNotifyPolicy.Policy(
            notificationsEnabled = true, notifyHighlights = true, notifyPrivateMessages = true, playSound = true,
            vibrate = true, vibrateIntensity = VibrateIntensity.entries.first(), muteMasks = emptyMap(),
            dndUntilMs = now + hour, dndAllowPrivate = true, dndAllowNicks = setOf("Alice"),
        )
        assertTrue(on.dndHolds("bob", isPrivate = false, nowMs = now))
        assertFalse(on.dndHolds("bob", isPrivate = true, nowMs = now))
        assertFalse(on.dndHolds("alice", isPrivate = false, nowMs = now))
        assertFalse(on.dndHolds("bob", isPrivate = false, nowMs = now + 2 * hour))
    }

    @Test
    fun damagedStoredValuesReadAsNothing() {
        ctx.getSharedPreferences("heidrun_push_policy", Context.MODE_PRIVATE).edit()
            .putString("mute_masks", "{ broken").putString("muted_until", "nope").putString("vibrate_intensity", "LOUDEST")
            .putString("background_stream", "NOT_A_STREAM").commit()
        val p = PushNotifyPolicy.read(ctx)
        assertTrue(p.muteMasks.isEmpty() && p.mutedUntil.isEmpty())
        assertEquals(UiSettings().vibrateIntensity, p.vibrateIntensity)
        assertNull(PushNotifyPolicy.backgroundStream(ctx))
    }
}
