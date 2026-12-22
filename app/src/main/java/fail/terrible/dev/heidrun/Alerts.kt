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

import androidx.core.app.NotificationCompat
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Events that alert apart from a conversation's own messages, each described once: the sound it
 * plays while Heidrun is open, and the notification category it posts to while it isn't.
 *
 * While Heidrun is open, an event plays its sound, with its vibration and caption, on the Sound
 * channel and as set under Play sounds in the app; nothing is posted, as the event is already in
 * its conversation or the server buffer. While Heidrun isn't open, it posts a notification in its
 * own category, which starts with the same sound and can be changed or turned off in Android's
 * settings for that category.
 *
 * Mentions, highlight words and private messages are conversation notifications, posted where
 * messages are added (see append), and aren't listed here.
 */
internal enum class AlertEvent(
    /** Played while Heidrun is open; null where something else already sounds for it. */
    val sound: AppSound?,
    val channelId: String,
    val channelName: Int,
    /** The category's sound, one of Heidrun's in res/raw. */
    val raw: Int,
    val category: String,
) {
    // Connecting and disconnecting already sound in the app, as the connection state changes.
    CONNECTION_LOST(null, "heidrun_alert_conn_lost", R.string.notif_channel_connection_lost, R.raw.snd_disconnected, NotificationCompat.CATEGORY_ERROR),
    CONNECTION_BACK(null, "heidrun_alert_conn_back", R.string.notif_channel_connection_back, R.raw.snd_connected, NotificationCompat.CATEGORY_STATUS),
    LOGIN_FAILED(null, "heidrun_alert_login_failed", R.string.notif_channel_login_failed, R.raw.snd_disconnected, NotificationCompat.CATEGORY_ERROR),
    KICKED(AppSound.KICKED, "heidrun_alert_kicked", R.string.notif_channel_kicked, R.raw.snd_kicked, NotificationCompat.CATEGORY_SOCIAL),
    INVITED(AppSound.INVITE, "heidrun_alert_invited", R.string.notif_channel_invites, R.raw.snd_invite, NotificationCompat.CATEGORY_SOCIAL),
    NOTIFY_ONLINE(AppSound.NOTIFY_ONLINE, "heidrun_alert_notify_online", R.string.notif_channel_notify_online, R.raw.snd_notify_online, NotificationCompat.CATEGORY_SOCIAL),
    NOTIFY_OFFLINE(AppSound.NOTIFY_OFFLINE, "heidrun_alert_notify_offline", R.string.notif_channel_notify_offline, R.raw.snd_notify_offline, NotificationCompat.CATEGORY_SOCIAL),
    // Someone reacting to your message, with its own sound.
    REACTED(AppSound.REACTED, "heidrun_alert_reactions", R.string.notif_channel_reactions, R.raw.snd_reacted, NotificationCompat.CATEGORY_SOCIAL),
    // The Transfers screen shows a failure in the app; in the background it notifies.
    TRANSFER_FAILED(null, "heidrun_alert_transfer_failed", R.string.notif_channel_transfer_failed, R.raw.snd_disconnected, NotificationCompat.CATEGORY_ERROR),
    // An operator's server notice of a kind chosen to notify; its in-app sound is by kind.
    SERVER_NOTICE(null, "heidrun_alert_server_notices", R.string.snote_title, R.raw.snd_snote_alert, NotificationCompat.CATEGORY_STATUS),
}

/**
 * Alerts for [event] on [netId]: its sound while Heidrun is open, otherwise a notification titled
 * [title]. [key] tells one notification of a kind from another (a channel, a nick, a file); a
 * later alert with the same key replaces it. [buffer] is opened by a tap and, when muted, keeps
 * the notification back; [join] adds a Join button for that channel. [inAppSound] false leaves
 * the sound to the caller, where it sounds for more than this alert; [sounded] says the caller's
 * has just played, so the notification is silent, and [buzzed] that it has vibrated, so the
 * notification doesn't (see [vibratesInBackground]). [notify] false posts no notification, as one
 * was posted for it already, by a push. [gate] is the sound gate's one answer for the event, for
 * Heidrun's sound and vibration and the notification's alike, so they're held back together; a
 * caller that plays the sound itself passes the answer it plays by. A notification held back is
 * still posted, silently. Returns whether it was said aloud, so its line in a buffer isn't read too.
 */
internal fun IrcViewModel.alert(
    event: AlertEvent,
    netId: String,
    title: String,
    text: String = "",
    key: String = "",
    detail: String? = null,
    buffer: String? = null,
    join: String? = null,
    inAppSound: Boolean = true,
    sounded: Boolean = false,
    buzzed: Boolean = false,
    notify: Boolean = true,
    gate: () -> SoundGate.Verdict = { event.sound?.let { askSoundGate(it) } ?: SoundGate.PLAY },
): Boolean {
    var said = false
    // Asked once, and only when something would sound or vibrate.
    val verdict = lazy(gate)
    if (AppVisibility.isForeground) {
        if (inAppSound) event.sound?.let { playAppSound(it, detail, gate = { verdict.value }) }
        // The sound alone doesn't say who or where. With Announce mentions from other buffers on,
        // the screen reader says it too, as it does mentions, when its buffer isn't on screen;
        // being kicked always, as that line is otherwise read only with event lines read aloud.
        val s = _state.value.settings
        if (event in ANNOUNCED_ALERTS && s.announceOtherConversations && !dndOn(s.dndUntilMs) &&
            (event == AlertEvent.KICKED || buffer == null || !isBufferInView(bufKey(netId, buffer)))
        ) {
            speakNow(if (text.isBlank()) title else "$title. $text")
            said = true
        }
        // An invite while Heidrun is open has nothing to show it but a line in the server buffer
        // and a sound that's off by default, so it notifies as mentions do with While you're
        // using Heidrun on, its Join button there; silent when the in-app sound just played.
        if (notify && event in NOTIFIED_WHILE_OPEN && s.notifyWhileOpen && s.notificationsEnabled && !dndOn(s.dndUntilMs) &&
            (buffer == null || !isBufferMuted(bufKey(netId, buffer)))
        ) {
            val played = sounded || inAppSound && s.appSoundsEnabled && event.sound?.let { it.toggle !in s.appSoundsOff } == true
            // Its own sound otherwise, held back with the gate's answer as Heidrun's would be.
            val held = !played && !verdict.value.sound
            runCatching { notifier.notifyAlert(event, netId, buffer, title, text, key, join, silent = played || held) }
        }
        return said
    }
    if (!_state.value.settings.notificationsEnabled) return false
    if (buffer != null && isBufferMuted(bufKey(netId, buffer))) return false
    // With Play sounds in the background on, the in-app sound, as you've set it, rather than the
    // category's; with Vibrate in the background on, the in-app vibration, rather than its.
    val sound = event.sound
    val ownSound = inAppSound && sound != null && backgroundSoundsOn()
    val ownHaptic = inAppSound && sound != null && vibratesInBackground(sound) && !dndHoldsSound(sound, detail)
    if (ownSound || ownHaptic) playAppSound(sound!!, detail, gate = { verdict.value })
    val felt = buzzed || ownHaptic
    // Silent for Heidrun's sound, but vibrating as Android would have for it, unless Heidrun
    // vibrated itself. Its sound still plays without Heidrun's, by Android or as Heidrun vibrates.
    // Whatever of it sounds or vibrates is held back with Heidrun's, by the same answer.
    val heard = ownSound || sounded
    if (notify) runCatching {
        val held = (!heard || !felt) && !verdict.value.sound
        notifier.notifyAlert(event, netId, buffer, title, text, key, join, silent = heard || held, vibrate = heard && !felt && !held, ownVibration = felt)
    }
    return false
}

/** Alerts that notify while Heidrun is open too, with While you're using Heidrun on. */
private val NOTIFIED_WHILE_OPEN = setOf(AlertEvent.INVITED, AlertEvent.SERVER_NOTICE)

/** Alerts said aloud while Heidrun is open; connection, login and reaction alerts say themselves. */
private val ANNOUNCED_ALERTS = setOf(
    AlertEvent.KICKED, AlertEvent.INVITED, AlertEvent.NOTIFY_ONLINE, AlertEvent.NOTIFY_OFFLINE,
    AlertEvent.TRANSFER_FAILED,
)

/** The name a network is shown by, for alert titles. */
internal fun IrcViewModel.networkDisplayName(netId: String): String =
    _state.value.networks.firstOrNull { it.id == netId }?.name?.takeIf { it.isNotBlank() } ?: netId

/** Ergo's always-on, from the network editor: the server answers with its new status. */
fun IrcViewModel.setAlwaysOn(netId: String, on: Boolean) {
    val c = runtimes[netId]?.client ?: return
    launchLogged { c.sendRaw("PERSISTENCE SET " + if (on) "ON" else "OFF") }
}

/**
 * Ask soju to pin the certificate this connection presents, so it can log in with SASL EXTERNAL
 * (soju.im/client-cert). Named by app and phone model, never the user's own name for the phone.
 */
fun IrcViewModel.pinSojuClientCert(netId: String) {
    val c = runtimes[netId]?.client ?: return
    if (!c.hasCap("soju.im/client-cert")) return
    val name = "Heidrun on ${android.os.Build.MODEL}".take(64)
    launchLogged { c.sendRaw("CLIENTCERT CREATE :$name") }
    toastText(appContext.getString(R.string.soju_cert_asked))
}

/** soju's pinned certificates, from the network editor: [arg] is list, or delete for this phone's. */
fun IrcViewModel.sojuClientCertCommand(netId: String, arg: String) {
    sendInput("/clientcert $arg", serverKey(netId))
    // soju's answer is a CLIENTCERT line, shown in the server buffer; say that it was asked.
    feedback(appContext.getString(R.string.bouncer_serv_sent), Feedback.RESULT)
}

/** Join from an invite notification's Join button. */
fun IrcViewModel.joinFromNotification(netId: String, channel: String) {
    // A channel name only: one word, starting with a channel prefix.
    if (channel.isBlank() || channel.any { it.isWhitespace() || it == ',' } || channel.first() !in LIKELY_CHANNEL_PREFIXES) return
    dropInvitePrompt(netId, channel)
    runCatching { notifier.cancelAlert(AlertEvent.INVITED, netId, channel) }
    sendInput("/join $channel", serverKey(netId))
}

/**
 * The invite prompt's answer: join, or ignore it, which only closes it, as IRC has no way to
 * decline. With [ignoreMore], the inviter's further invites are ignored too.
 */
fun IrcViewModel.answerInvite(join: Boolean, ignoreMore: Boolean = false) {
    val p = _state.value.invitePrompts.firstOrNull() ?: return
    dropInvitePrompt(p.netId, p.channel)
    if (ignoreMore) ignoreInvitesFrom(p.netId, p.from)
    if (join) joinFromNotification(p.netId, p.channel)
    else runCatching { notifier.cancelAlert(AlertEvent.INVITED, p.netId, p.channel) }
}

/** Ignored from its notification, so it doesn't ask again in the app. */
fun IrcViewModel.ignoreInviteFromNotification(netId: String, channel: String) = dropInvitePrompt(netId, channel)

private fun IrcViewModel.dropInvitePrompt(netId: String, channel: String) {
    _state.update { s -> s.copy(invitePrompts = s.invitePrompts.filterNot { it.netId == netId && it.channel.equals(channel, ignoreCase = true) }) }
}

/** How old an invite may be and still ask to join: older, it was played back. */
internal const val INVITE_PROMPT_WINDOW_MS = 60_000L

