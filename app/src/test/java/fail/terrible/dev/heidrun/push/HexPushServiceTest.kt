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

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.data.SettingsJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.unifiedpush.android.connector.data.PublicKeySet
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage

/**
 * A pushed message while Heidrun isn't running: the notification it makes, what it shows, and
 * what never makes one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HexPushServiceTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val service = Robolectric.buildService(HexPushService::class.java).create().get()

    // A new process's sound gate, as each test's clock starts again.
    init { fail.terrible.dev.heidrun.SoundGate.shared.reset() }

    /** Past the gap between alerts, by the clock the sound gate keeps. */
    private fun pastTheGap() = shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))

    private fun push(line: String, decrypted: Boolean = true, instance: String = "default") =
        service.onMessage(PushMessage(line.toByteArray(), decrypted), instance)

    private fun settings(change: UiSettings.() -> UiSettings = { this }, masks: List<String> = emptyList()) =
        PushNotifyPolicy.store(ctx, UiSettings().change(), listOf(SettingsJson.defaultNetworks().first().copy(id = "", highlightIgnoreMasks = masks)))

    /** Each notification posted, as its title and text. */
    private fun shown(): List<String> =
        shadowOf(ctx.getSystemService(NotificationManager::class.java)).allNotifications.map { n ->
            val e = n.extras
            listOfNotNull(e.getCharSequence("android.title"), e.getCharSequence("android.text"), e.getCharSequence("android.bigText"))
                .joinToString(" ") + " " + (e.getParcelableArray("android.messages")?.joinToString(" ") { (it as android.os.Bundle).getCharSequence("text").toString() } ?: "")
        }

    private fun assertShows(vararg text: String) {
        val all = shown().joinToString("\n")
        for (t in text) assertTrue("\"$t\" in:\n$all", t in all)
    }

    private fun assertNothing() = assertEquals(emptyList<String>(), shown())

    /** When the notification showing [text] says it was sent, and when its message was. */
    private fun timesOf(text: String): Pair<Long, Long> {
        val n = shadowOf(ctx.getSystemService(NotificationManager::class.java)).allNotifications.first { n ->
            n.extras.getParcelableArray("android.messages")?.any { (it as android.os.Bundle).getCharSequence("text").toString() == text } == true
        }
        val message = n.extras.getParcelableArray("android.messages")!!.map { it as android.os.Bundle }
            .first { it.getCharSequence("text").toString() == text }
        return n.`when` to message.getLong("time")
    }

    @Test
    fun aPushIsShownAtTheTimeItWasSent() {
        val sent = System.currentTimeMillis() - 30 * 60_000L
        push("@time=${java.time.Instant.ofEpochMilli(sent)} :bob!b@host PRIVMSG me :from a while ago")
        assertEquals(sent to sent, timesOf("from a while ago"))
    }

    @Test
    fun aPushWithoutATimeOrWithABadOneIsShownAtNow() {
        val before = System.currentTimeMillis()
        push(":bob!b@host PRIVMSG me :no time")
        push("@time=yesterday :carol!c@host PRIVMSG me :bad time")
        // Stamped ahead of the phone's clock: shown at now, not later.
        push("@time=${java.time.Instant.ofEpochMilli(before + 3_600_000L)} :dave!d@host PRIVMSG me :ahead")
        val after = System.currentTimeMillis()
        for (t in listOf("no time", "bad time", "ahead")) {
            val (posted, said) = timesOf(t)
            assertTrue("$t $posted", posted in before..after && said in before..after)
        }
    }

    @Test
    fun aPrivateMessageIsShownFromItsSender() {
        push("@msgid=a1 :bob!b@host PRIVMSG me :hello there\r\n")
        assertShows("bob", "hello there")
    }

    @Test
    fun aHighlightIsShownInItsChannel() {
        push(":bob!b@host PRIVMSG #chan :me: look")
        assertShows("#chan", "look")
    }

    @Test
    fun aOneWordMessageWithoutTheColonStillCounts() {
        push(":bob!b@host PRIVMSG me hi")
        assertShows("hi")
    }

    @Test
    fun anActionReadsAsOne() {
        push(":bob!b@host PRIVMSG me :\u0001ACTION waves\u0001")
        assertShows("* bob waves")
    }

    @Test
    fun formattingIsTakenOut() {
        push(":bob!b@host PRIVMSG me :\u0002bold\u0002 \u000304red")
        assertShows("bold red")
    }

    @Test
    fun otherCtcpAndProtocolLinesMakeNothing() {
        push(":bob!b@host PRIVMSG me :\u0001VERSION\u0001")
        push(":bob!b@host NOTICE me :from a service")
        push(":bob!b@host PRIVMSG me :")
        assertNothing()
    }

    @Test
    fun anEncryptedMessageSaysItIsOneAndShowsNoCiphertext() {
        push(":bob!b@host PRIVMSG me :+OK *c2VjcmV0c2VjcmV0")
        val all = shown().joinToString()
        assertTrue(all, shown().isNotEmpty() && "c2VjcmV0" !in all)
    }

    @Test
    fun aLineInAgesFormIsShownAsSent() {
        // +AGE was removed: a line from someone still using it is ordinary text.
        push(":bob!b@host PRIVMSG me :AGE PM c2VjcmV0")
        assertShows("AGE PM c2VjcmV0")
    }

    @Test
    fun aLineInAgmsFormIsShownAsSent() {
        // +AGM was removed: a line from someone still using it is ordinary text.
        push(":bob!b@host PRIVMSG me :+AGM c2VjcmV0c2VjcmV0")
        assertShows("+AGM c2VjcmV0c2VjcmV0")
    }

    @Test
    fun anOtrMessageSaysItIsOneAndItsProtocolLinesMakeNothing() {
        // Each form OTR's protocol (version 3) gives a line: a message, its pieces, a query, an error.
        push(":bob!b@host PRIVMSG me :?OTR:AAMDc2VjcmV0.")
        assertEquals(1, shown().size)
        push(":carol!c@host PRIVMSG me :?OTR|5a73a599|27e31597,00001,00003,?OTR:AAMDcGFydA,")
        push(":carol!c@host PRIVMSG me :?OTR|5a73a599|27e31597,00002,00003,cGFydHR3bw,")
        push(":carol!c@host PRIVMSG me :?OTR,3,3,dGhyZWU,")
        push(":dave!d@host PRIVMSG me :?OTRv23?")
        push(":erin!e@host PRIVMSG me :?OTR Error: You sent encrypted data I didn't expect")
        val all = shown().joinToString()
        assertEquals(all, 2, shown().size)
        assertTrue(all, "AAMD" !in all && "Error" !in all)
    }

    @Test
    fun otrKeyExchangeMakesNothing() {
        // Starting a session: DH-Commit, DH-Key, Reveal-Signature and Signature, whole or in pieces.
        push(":bob!b@host PRIVMSG me :?OTR:AAMCc2VjcmV0.")
        push(":bob!b@host PRIVMSG me :?OTR:AAMKc2VjcmV0.")
        push(":bob!b@host PRIVMSG me :?OTR:AAMRc2VjcmV0.")
        push(":bob!b@host PRIVMSG me :?OTR:AAMSc2VjcmV0.")
        push(":bob!b@host PRIVMSG me :?OTR|5a73a599|27e31597,00001,00002,?OTR:AAMRcGFydA,")
        assertNothing()
        // Version 2's messages are still messages.
        push(":carol!c@host PRIVMSG me :?OTR:AAIDc2VjcmV0.")
        assertEquals(1, shown().size)
    }

    @Test
    fun whatFailedToDecryptMakesNothing() {
        push(":bob!b@host PRIVMSG me :hello", decrypted = false)
        assertNothing()
    }

    @Test
    fun theSameMessageIsNotShownTwice() {
        push("@msgid=same :bob!b@host PRIVMSG me :once")
        val first = shown()
        push("@msgid=same :bob!b@host PRIVMSG me :once")
        assertEquals(first, shown())
    }

    @Test
    fun anInviteNamesWhoAndWhere() {
        push(":bob!b@host INVITE me #secret")
        assertShows("#secret", "bob")
    }

    @Test
    fun theSettingsAreFollowed() {
        settings({ copy(notificationsEnabled = false) })
        push(":bob!b@host PRIVMSG me :off")
        push(":bob!b@host INVITE me #x")
        assertNothing()

        settings({ copy(notifyOnPrivateMessages = false) })
        push(":bob!b@host PRIVMSG me :private")
        assertNothing()
        push(":bob!b@host PRIVMSG #c :me: still highlights")
        assertShows("still highlights")
    }

    @Test
    fun highlightsCanBeTurnedOff() {
        settings({ copy(notifyOnHighlights = false) })
        push(":bob!b@host PRIVMSG #c :me: hi")
        assertNothing()
    }

    @Test
    fun aMutedSenderMakesNothing() {
        settings(masks = listOf("b?b"))
        push(":bob!b@host PRIVMSG me :hi")
        assertNothing()
        push(":carol!c@host PRIVMSG me :hi from carol")
        assertShows("hi from carol")
    }

    private fun znc(form: String) = push(form, decrypted = false, instance = WebPushManager.ZNC_INSTANCE)

    @Test
    fun aZncPushWithTheKeyNamesWhoButNotWhatUnlessAsked() {
        val key = WebPushManager.zncSecret(ctx)
        znc("hxk=$key&n=bob&c=bob&m=secret+words")
        assertShows("bob")
        assertTrue(shown().joinToString(), shown().none { "secret words" in it })
    }

    @Test
    fun aZncPushShowsTheTextWhenAskedTo() {
        settings({ copy(zncPushText = true) })
        val key = WebPushManager.zncSecret(ctx)
        znc("hxk=$key&n=bob&c=%23chan&m=look+%02here")
        assertShows("#chan", "look here")
    }

    @Test
    fun aZncPushWithoutTheRightKeyMakesNothing() {
        WebPushManager.zncSecret(ctx)
        znc("hxk=wrong&n=bob&c=bob&m=hi")
        znc("n=bob&c=bob&m=hi")
        assertNothing()
    }

    @Test
    fun onlyZncsInstanceTakesItsFormAndOnlyUnencrypted() {
        val key = WebPushManager.zncSecret(ctx)
        // Form data on another instance is just an undecrypted push.
        push("hxk=$key&n=bob&c=bob", decrypted = false)
        // And something decrypted on ZNC's is not ZNC's.
        push("hxk=$key&n=bob&c=bob", decrypted = true, instance = WebPushManager.ZNC_INSTANCE)
        assertNothing()
    }

    @Test
    fun aNewEndpointIsKeptOnlyWithKeys() {
        service.onNewEndpoint(PushEndpoint("https://push.example/a", null), "default")
        assertNull(WebPushManager.subscription(ctx))
        service.onNewEndpoint(PushEndpoint("https://push.example/b", PublicKeySet("pub", "auth")), "default")
        assertEquals(WebPushManager.Subscription("https://push.example/b", "auth", "pub"), WebPushManager.subscription(ctx))
        service.onUnregistered("default")
        assertNull(WebPushManager.subscription(ctx))
    }

    @Test
    fun theZncFormIsDecoded() {
        assertEquals(mapOf("a" to "b c", "n" to "#x", "e" to ""), parseZncPushForm("a=b+c&n=%23x&e=&=nameless&bad=%zz\n"))
    }

    @Test
    fun aPrivateMessageVibratesAsOneAndAMentionAsAMention() {
        settings({ copy(vibrateOnHighlight = true) })
        val asPrivate = ArrayList<Boolean>()
        service.vibrate = { _, private -> asPrivate += private }
        push("@msgid=v1 :bob!b@host PRIVMSG me :hello there")
        pastTheGap()
        push("@msgid=v2 :bob!b@host PRIVMSG #chan :me: look")
        assertEquals(listOf(true, false), asPrivate)
    }

    @Test
    fun pushesHeldWhileThePhoneWasOffSoundOnceAndWhatsNewStillSounds() {
        settings({ copy(vibrateOnHighlight = true) })
        var vibrations = 0
        service.vibrate = { _, _ -> vibrations++ }
        val sounded = ArrayList<String>()
        fail.terrible.dev.heidrun.NotificationHelper.posted = { n ->
            if (n.category == android.app.Notification.CATEGORY_MESSAGE && n.groupAlertBehavior != android.app.Notification.GROUP_ALERT_SUMMARY) {
                sounded += n.extras.getCharSequence("android.title").toString()
            }
        }
        try {
            val t0 = System.currentTimeMillis()
            for ((i, who) in listOf("bob", "carol", "dave").withIndex()) {
                push("@time=${java.time.Instant.ofEpochMilli(t0 - (9 - i) * 60_000L)};msgid=c$i :$who!x@host PRIVMSG me :missed $i")
                pastTheGap()
            }
            assertShows("missed 0", "missed 1", "missed 2")
            assertEquals(listOf("bob"), sounded)
            assertEquals(1, vibrations)
            // Said just now: it sounds, catching up or not.
            push("@time=${java.time.Instant.ofEpochMilli(System.currentTimeMillis())};msgid=c3 :erin!e@host PRIVMSG me :just now")
            assertEquals(listOf("bob", "erin"), sounded)
            assertEquals(2, vibrations)
        } finally {
            fail.terrible.dev.heidrun.NotificationHelper.posted = null
        }
    }

    @Test
    fun aFloodOfPushesGoesQuiet() {
        settings({ copy(vibrateOnHighlight = true) })
        var vibrations = 0
        service.vibrate = { _, _ -> vibrations++ }
        for (i in 1..10) {
            push("@msgid=f$i :bob!b@host PRIVMSG #chan$i :me: look $i")
            pastTheGap()
        }
        assertShows("look 1", "look 10")
        assertEquals(8, vibrations)
    }

    @Test
    fun pushesFollowTheSoundSettingsWithHeidrunNotRunning() {
        // Kept for the push service as Settings keep them: floods aren't quieted.
        settings({ copy(vibrateOnHighlight = true, sounds = sounds.copy(quietFloods = false)) })
        var vibrations = 0
        service.vibrate = { _, _ -> vibrations++ }
        for (i in 1..10) {
            push("@msgid=s$i :bob!b@host PRIVMSG #chan$i :me: look $i")
            pastTheGap()
        }
        assertEquals(10, vibrations)
    }

    /** Ignoring [masks] on the network, with their types as /ignore would keep them. */
    private fun ignoring(vararg masks: String, levels: Map<String, Set<fail.terrible.dev.heidrun.data.IgnoreType>> = emptyMap()) =
        PushNotifyPolicy.store(ctx, UiSettings(), listOf(SettingsJson.defaultNetworks().first().copy(
            id = "", ignoredNicks = masks.toList(), ignoreLevels = levels,
        )))

    @Test
    fun someoneIgnoredMakesNoNotification() {
        ignoring("bob", "*!*@spam.example")
        push("@msgid=i1 :bob!b@host PRIVMSG me :hello there")
        push("@msgid=i2 :bob!b@host PRIVMSG #chan :me: look")
        push(":bob!b@host INVITE me #secret")
        val key = WebPushManager.zncSecret(ctx)
        znc("hxk=$key&n=bob&c=bob&m=hi")
        assertNothing()
    }

    @Test
    fun ignoringOnlySomeoneInvitesLeavesTheirMessages() {
        ignoring("bob", levels = mapOf("bob" to setOf(fail.terrible.dev.heidrun.data.IgnoreType.INVITES)))
        push(":bob!b@host INVITE me #secret")
        assertNothing()
        push("@msgid=i3 :bob!b@host PRIVMSG me :hello there")
        assertShows("hello there")
    }
}
