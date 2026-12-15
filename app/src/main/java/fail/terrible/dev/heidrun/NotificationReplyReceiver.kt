/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import kotlinx.coroutines.launch

/**
 * Handles the inline reply on highlight and PM notifications, without bringing the app forward. If
 * the process was restarted and has no live connection, the send fails, and the notification is
 * updated to say so rather than dropping the reply silently.
 */
class NotificationReplyReceiver : BroadcastReceiver() {

    internal companion object {
        /**
         * Whether a reply waits for the terms of use to be agreed to. Not while the saved
         * settings are still being read, as when Heidrun was started for this reply: they
         * aren't known yet, and it isn't connected either, which is the reason then given.
         */
        fun termsBlockReply(settingsLoaded: Boolean, termsAccepted: Boolean): Boolean = settingsLoaded && !termsAccepted
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        // Outer guard: a throw here shows the system crash dialog. Expected cases (missing extras,
        // no live connection) are handled above; this catches the unexpected.
        try {
            when (intent.action) {
                NotificationHelper.ACTION_MARK_READ -> handleMarkRead(ctx, intent)
                NotificationHelper.ACTION_MUTE_FOR -> handleMute(ctx, intent)
                NotificationHelper.ACTION_DECLINE_DCC -> handleDeclineDcc(ctx, intent)
                NotificationHelper.ACTION_ACCEPT_CALLER -> handleAcceptCaller(ctx, intent)
                NotificationHelper.ACTION_IGNORE_INVITE -> handleIgnoreInvite(ctx, intent)
                else -> handleReply(ctx, intent)
            }
        } catch (t: Throwable) {
            android.util.Log.e("NotificationReplyReceiver", "Notification action handler crashed", t)
        }
    }

    /** Marks the conversation read, here and on the server, and clears its notification. */
    private fun handleMarkRead(ctx: Context, intent: Intent) {
        val netId = intent.getStringExtra(NotificationHelper.EXTRA_NETWORK_ID) ?: return
        val buffer = intent.getStringExtra(NotificationHelper.EXTRA_BUFFER) ?: return
        val vm = (ctx.applicationContext as? HeidrunApp)?.ircViewModelOrNull
        if (vm != null) vm.markReadFromNotification(netId, buffer)
        else NotificationHelper(ctx).cancelBuffer(netId, buffer)
    }

    /** Accepts someone caller ID blocked, and clears the notification. */
    private fun handleAcceptCaller(ctx: Context, intent: Intent) {
        val netId = intent.getStringExtra(NotificationHelper.EXTRA_NETWORK_ID) ?: return
        val nick = intent.getStringExtra(NotificationHelper.EXTRA_FROM)?.takeIf { it.isNotBlank() && ' ' !in it } ?: return
        androidx.core.app.NotificationManagerCompat.from(ctx).cancel(NotificationHelper.notifTagFor(netId, "callerid:" + nick.lowercase(java.util.Locale.ROOT)), NotificationHelper.NOTIF_ID_WATCHED)
        (ctx.applicationContext as? HeidrunApp)?.ircViewModelOrNull?.acceptCallerFromNotification(netId, nick)
    }

    /** Closes an invite's notification, and its prompt in the app. */
    private fun handleIgnoreInvite(ctx: Context, intent: Intent) {
        val netId = intent.getStringExtra(NotificationHelper.EXTRA_NETWORK_ID) ?: return
        val channel = intent.getStringExtra(NotificationHelper.EXTRA_JOIN_CHANNEL) ?: return
        NotificationHelper(ctx).cancelAlert(AlertEvent.INVITED, netId, channel)
        (ctx.applicationContext as? HeidrunApp)?.ircViewModelOrNull?.ignoreInviteFromNotification(netId, channel)
    }

    /** Rejects an incoming file offer from its notification, and clears the notification. */
    private fun handleDeclineDcc(ctx: Context, intent: Intent) {
        val notifId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIF_ID, -1)
        if (notifId >= 0) androidx.core.app.NotificationManagerCompat.from(ctx).cancel(notifId)
        val netId = intent.getStringExtra(NotificationHelper.EXTRA_NETWORK_ID) ?: return
        val from = intent.getStringExtra(NotificationHelper.EXTRA_DCC_FROM) ?: return
        val filename = intent.getStringExtra(NotificationHelper.EXTRA_DCC_FILENAME) ?: return
        (ctx.applicationContext as? HeidrunApp)?.ircViewModelOrNull?.declineDccFromNotification(netId, from, filename)
    }

    /** Silences the conversation for [NotificationHelper.MUTE_FOR_MS] and clears its notification. */
    private fun handleMute(ctx: Context, intent: Intent) {
        val netId = intent.getStringExtra(NotificationHelper.EXTRA_NETWORK_ID) ?: return
        val buffer = intent.getStringExtra(NotificationHelper.EXTRA_BUFFER) ?: return
        val until = System.currentTimeMillis() + NotificationHelper.MUTE_FOR_MS
        NotificationHelper(ctx).cancelBuffer(netId, buffer)
        val app = ctx.applicationContext as? HeidrunApp ?: return
        val vm = app.ircViewModelOrNull
        if (vm != null) {
            vm.muteBufferUntil(vm.bufferKeyFor(netId, buffer), until)
            return
        }
        // No ViewModel in this process: write the setting directly so it holds when one starts.
        val key = bufferKey(netId, buffer)
        fail.terrible.dev.heidrun.push.PushNotifyPolicy.setMutedUntil(ctx, key, until)
        val pending = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                runCatching { app.repo.updateChannelPrefs(key) { it.copy(mutedUntilMs = until) } }
            } finally {
                pending.finish()
            }
        }
    }

    private fun handleReply(ctx: Context, intent: Intent) {
        val netId        = intent.getStringExtra(NotificationHelper.EXTRA_NETWORK_ID)    ?: return
        val buffer       = intent.getStringExtra(NotificationHelper.EXTRA_BUFFER)         ?: return
        val notifId      = intent.getIntExtra(NotificationHelper.EXTRA_NOTIF_ID, -1)
        val from         = intent.getStringExtra(NotificationHelper.EXTRA_FROM)           ?: ""
        val originalText = intent.getStringExtra(NotificationHelper.EXTRA_ORIGINAL_TEXT) ?: ""
        val replyMsgId   = intent.getStringExtra(NotificationHelper.EXTRA_REPLY_MSGID)

        val bundle = RemoteInput.getResultsFromIntent(intent) ?: return
        val replyText = bundle.getCharSequence(NotificationHelper.EXTRA_REPLY_TEXT)
            ?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return

        val app = ctx.applicationContext as? HeidrunApp
        val vm  = app?.ircViewModel

        // Check whether there is actually a live connection for this network before
        // attempting to send. update the notification to prompt the user to
        // reconnect rather than leaving them thinking the reply was delivered.
        val hasLiveConnection = if (buffer.startsWith("DCCCHAT:")) {
            vm?.hasDccChatSession(netId, buffer) == true
        } else {
            vm?.hasLiveConnection(netId) == true
        }

        if (vm != null && termsBlockReply(vm.state.value.settingsLoaded, vm.state.value.settings.termsAccepted)) {
            // Nothing is sent before the terms of use are agreed to, which needs Heidrun open:
            // the reply waits in the conversation's message box.
            runCatching { vm.keepFailedReply(netId, buffer, replyText) }
            runCatching { NotificationHelper(ctx).notifyReplyNotSent(netId, buffer, ctx.getString(R.string.notif_reply_terms_text)) }
        } else if (hasLiveConnection && vm != null && !buffer.startsWith("DCCCHAT:") &&
            vm.otrState(netId, buffer) == fail.terrible.dev.heidrun.crypto.OtrBridge.State.FINISHED) {
            // They ended Off-the-Record: nothing goes. The conversation says why and keeps the
            // reply in its message box; the notification says it wasn't sent, not shows it as yours.
            vm.sendToBuffer(netId, buffer, replyText, from = from, originalText = originalText, msgId = replyMsgId)
            runCatching { NotificationHelper(ctx).notifyReplyNotSent(netId, buffer, ctx.getString(R.string.vm_otr_not_sent, buffer)) }
        } else if (hasLiveConnection && vm != null) {
            vm.sendToBuffer(netId, buffer, replyText, from = from, originalText = originalText, msgId = replyMsgId)
            // The conversation shows the reply, on one line as it's sent; anything else it
            // answered goes. Cancel by tag as well as id: message notifications are posted
            // under a per-buffer tag, and an untagged cancel matches nothing.
            val shown = notifId == NotificationHelper.NOTIF_ID_CONVERSATION &&
                runCatching { NotificationHelper(ctx).showOwnReply(netId, buffer, replyText.replace("\r", "").replace("\n", " ")) }.getOrDefault(false)
            if (!shown && notifId >= 0) runCatching {
                NotificationManagerCompat.from(ctx)
                    .cancel(NotificationHelper.notifTagFor(netId, buffer), notifId)
            }
        } else {
            // Not connected: keep the text in the conversation's message box and say so.
            runCatching { vm?.keepFailedReply(netId, buffer, replyText) }
            runCatching { NotificationHelper(ctx).notifyReplyNotSent(netId, buffer) }
        }
    }
}