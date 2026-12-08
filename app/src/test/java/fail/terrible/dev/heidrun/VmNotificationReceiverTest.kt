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
import android.content.Intent
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/**
 * A notification's own buttons, pressed: Reply typed into it, Accept on someone caller ID blocked,
 * and Ignore on an invite. Each is taken from the notification as posted and its intent delivered
 * to [NotificationReplyReceiver], as Android would.
 */
class VmNotificationReceiverTest : VmTest() {
    /** The app's view model is [VmHarness.vm], as the receiver finds it through [HeidrunApp]. */
    private fun VmHarness.asTheApps(): VmHarness {
        val f = HeidrunApp::class.java.getDeclaredField("ircViewModelDelegate")
        f.isAccessible = true
        f.set(ctx as HeidrunApp, lazyOf(vm))
        return this
    }

    private fun VmHarness.posted(): List<Notification> =
        shadowOf(ctx.getSystemService(NotificationManager::class.java)).allNotifications

    /** The notification whose text has [text], once it's posted. */
    private fun VmHarness.notificationWith(text: String): Notification {
        waitFor { notifications().any { text in it } }
        return posted().first { n ->
            val e = n.extras
            listOfNotNull(e.getCharSequence("android.title"), e.getCharSequence("android.text"), e.getCharSequence("android.bigText"))
                .any { text in it } ||
                (e.getParcelableArray("android.messages")?.any { (it as Bundle).getCharSequence("text")?.contains(text) == true } == true)
        }
    }

    /** [n]'s button named [title], its intent as it would be delivered. */
    private fun VmHarness.button(n: Notification, title: String): Intent {
        val a = n.actions.orEmpty().firstOrNull { it.title.toString() == title }
            ?: error("no $title on the notification: " + n.actions.orEmpty().map { it.title })
        return shadowOf(a.actionIntent).savedIntent
    }

    /** Delivers [intent] to the receiver, with [typed] as what was typed into it. */
    private fun VmHarness.deliver(intent: Intent, typed: String? = null) {
        val i = Intent(intent)
        if (typed != null) {
            val input = RemoteInput.Builder(NotificationHelper.EXTRA_REPLY_TEXT).build()
            RemoteInput.addResultsToIntent(arrayOf(input), i, Bundle().apply { putCharSequence(NotificationHelper.EXTRA_REPLY_TEXT, typed) })
        }
        NotificationReplyReceiver().onReceive(ctx, i)
    }

    private fun VmHarness.reply(n: Notification) = button(n, ctx.getString(R.string.notif_reply))
    private fun VmHarness.settled() = hear(":srv NOTICE me :settled-${System.nanoTime()}")

    /** A private message from alice, notified with the app in the background. */
    private fun VmHarness.messaged(): Notification {
        background()
        hear(":alice!a@h PRIVMSG me :are you there")
        return notificationWith("are you there")
    }

    /** [buffer]'s conversation notification, while it's showing. */
    private fun VmHarness.conversation(buffer: String): Notification? =
        ctx.getSystemService(NotificationManager::class.java).activeNotifications
            .firstOrNull { it.tag == NotificationHelper.notifTagFor(netId, buffer) && it.id == NotificationHelper.NOTIF_ID_CONVERSATION }
            ?.notification

    private fun Notification.said() =
        NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(this)?.messages.orEmpty()

    @Test
    fun aReplyIsSentAndShownInItsConversation() {
        val h = app().asTheApps()
        val n = h.messaged()
        h.deliver(h.reply(n), typed = "  yes, here  ")
        h.sent { it == "PRIVMSG alice :yes, here" }
        h.waitFor { h.conversation("alice")?.said()?.lastOrNull()?.text?.toString() == "yes, here" }
        val shown = h.conversation("alice")!!
        assertEquals(listOf("are you there", "yes, here"), shown.said().map { it.text.toString() })
        // Yours: no one else's name on it.
        assertEquals(null, shown.said().last().person)
        // Shown again without sounding again.
        assertTrue(shown.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
    }

    @Test
    fun itsButtonsHaveIcons() {
        val h = app().asTheApps()
        val n = h.messaged()
        val icons = n.actions.orEmpty().associate { it.title.toString() to it.getIcon()?.resId }
        assertEquals(
            mapOf(
                h.ctx.getString(R.string.notif_reply) to R.drawable.ic_notif_reply,
                h.ctx.getString(R.string.notif_mark_read) to R.drawable.ic_notif_mark_read,
                h.ctx.getString(R.string.notif_mute_hour) to R.drawable.ic_notif_mute,
            ),
            icons,
        )
    }

    @Test
    fun dismissingItOnAWatchDismissesItHereToo() {
        val h = app().asTheApps()
        h.join("#c", "alice")
        val pm = h.messaged()
        h.hear(":alice!a@h PRIVMSG #c :me: lunch?")
        val chan = h.notificationWith("lunch?")
        // One per conversation, the same however often it's posted again.
        assertEquals(NotificationHelper.notifTagFor(h.netId, "alice"), NotificationCompat.WearableExtender(pm).dismissalId)
        assertEquals(NotificationHelper.notifTagFor(h.netId, "#c"), NotificationCompat.WearableExtender(chan).dismissalId)
    }

    @Test
    fun onAWatchReplyIsOnTheNotificationItself() {
        val h = app().asTheApps()
        val n = h.messaged()
        val reply = NotificationCompat.getAction(n, n.actions.indexOfFirst { it.title.toString() == h.ctx.getString(R.string.notif_reply) })!!
        assertTrue(NotificationCompat.Action.WearableExtender(reply).hintDisplayActionInline)
        // Not on the others: only Reply takes text.
        val read = NotificationCompat.getAction(n, n.actions.indexOfFirst { it.title.toString() == h.ctx.getString(R.string.notif_mark_read) })!!
        assertFalse(NotificationCompat.Action.WearableExtender(read).hintDisplayActionInline)
    }

    @Test
    fun inAChannelTheReplyNamesWhoItAnswers() {
        val h = app().asTheApps()
        h.join("#c", "alice")
        h.background()
        h.hear(":alice!a@h PRIVMSG #c :me: lunch?")
        h.deliver(h.reply(h.notificationWith("lunch?")), typed = "sure")
        h.sent { it == "PRIVMSG #c :alice: sure" }
    }

    @Test
    fun aBlankReplySendsNothing() {
        val h = app().asTheApps()
        val n = h.messaged()
        h.deliver(h.reply(n), typed = "   ")
        h.deliver(h.reply(n))
        h.settled()
        assertTrue(h.server.pending().none { it.startsWith("PRIVMSG") })
        assertTrue(h.notifications().any { "are you there" in it })
    }

    @Test
    fun notConnectedTheReplyWaitsInTheMessageBox() {
        val h = app().asTheApps()
        val n = h.messaged()
        h.suspending { h.vm.disconnectNetwork(h.netId).join() }
        h.waitFor { !h.vm.hasLiveConnection(h.netId) }
        h.deliver(h.reply(n), typed = "yes")
        val said = h.notificationWith(h.ctx.getString(R.string.notif_reply_not_sent_title))
        assertEquals(h.ctx.getString(R.string.notif_reply_not_sent_text, "alice"), said.extras.getCharSequence("android.text").toString())
        assertEquals("yes", h.vm.draftStore.get(h.vm.bufKey(h.netId, "alice")).text)
        assertTrue(h.server.pending().none { it.startsWith("PRIVMSG alice") })
    }

    @Test
    fun beforeTheTermsAreAgreedToNothingIsSent() {
        val h = app().asTheApps()
        val n = h.messaged()
        h.vm.updateSettings { copy(termsAccepted = false) }
        h.waitFor { !h.vm.state.value.settings.termsAccepted }
        h.deliver(h.reply(n), typed = "yes")
        val said = h.notificationWith(h.ctx.getString(R.string.notif_reply_terms_text))
        // Connected all along: it isn't the connection that stopped it.
        assertTrue(h.vm.hasLiveConnection(h.netId))
        val title = said.extras.getCharSequence("android.title").toString()
        assertFalse(title, "not connected" in title)
        assertEquals("yes", h.vm.draftStore.get(h.vm.bufKey(h.netId, "alice")).text)
        h.settled()
        assertTrue(h.server.pending().none { it.startsWith("PRIVMSG alice") })
    }

    @Test
    fun acceptOnACallerIdNotificationAcceptsThem() {
        val h = app().asTheApps()
        h.background()
        h.hear(":srv 718 me spammer s@host.example :is messaging you, and you have umode +g.")
        val n = h.notificationWith("spammer")
        h.deliver(h.button(n, h.ctx.getString(R.string.notif_callerid_accept)))
        h.sent { it == "ACCEPT spammer" }
        h.waitFor { h.notifications().none { "spammer" in it } }
    }

    @Test
    fun acceptWithACraftedNickSendsNothing() {
        val h = app().asTheApps()
        for (nick in listOf("a b", "", " ")) {
            h.deliver(Intent(h.ctx, NotificationReplyReceiver::class.java)
                .setAction(NotificationHelper.ACTION_ACCEPT_CALLER)
                .putExtra(NotificationHelper.EXTRA_NETWORK_ID, h.netId)
                .putExtra(NotificationHelper.EXTRA_FROM, nick))
        }
        h.settled()
        assertTrue(h.server.pending().none { it.startsWith("ACCEPT") })
    }

    @Test
    fun ignoreOnAnInviteClosesItAndItsPrompt() {
        // Open, as it only asks then; an invite notifies either way.
        val h = app(settings = { copy(askInvites = true) }).asTheApps()
        h.hear(":alice!a@h INVITE me #secret")
        h.waitFor { h.vm.state.value.invitePrompts.any { it.channel == "#secret" } }
        val n = h.notificationWith("#secret")
        h.deliver(h.button(n, h.ctx.getString(R.string.invite_ignore)))
        h.waitFor { h.vm.state.value.invitePrompts.isEmpty() }
        h.waitFor { h.notifications().none { "#secret" in it } }
        h.settled()
        assertTrue(h.server.pending().none { it.startsWith("JOIN") })
    }

    @Test
    fun anIntentMissingWhatItNeedsDoesNothing() {
        val h = app().asTheApps()
        val n = h.messaged()
        val noBuffer = h.reply(n).apply { removeExtra(NotificationHelper.EXTRA_BUFFER) }
        h.deliver(noBuffer, typed = "yes")
        h.deliver(Intent(h.ctx, NotificationReplyReceiver::class.java).setAction(NotificationHelper.ACTION_IGNORE_INVITE))
        h.deliver(Intent(h.ctx, NotificationReplyReceiver::class.java).setAction(NotificationHelper.ACTION_ACCEPT_CALLER)
            .putExtra(NotificationHelper.EXTRA_FROM, "bob"))
        h.settled()
        assertTrue(h.server.pending().none { it.startsWith("PRIVMSG") || it.startsWith("ACCEPT") })
    }
}
