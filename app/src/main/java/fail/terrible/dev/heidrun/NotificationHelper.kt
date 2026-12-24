/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heidrun contributors
*
* This program is free software: you can redistribute it and/or modify
* it under the terms of the GNU General Public License as published by
* the Free Software Foundation, either version 3 of the License, or
* (at your option) any later version.
*/

package fail.terrible.dev.heidrun

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.LocusIdCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

class NotificationHelper(private val ctx: Context) {

    /**
     * Posts a notification when notifications are allowed. Without the permission (Android 13+)
     * or with them turned off, the system drops it silently, so there's nothing to do.
     */
    @SuppressLint("MissingPermission")
    private fun post(tag: String?, id: Int, notification: Notification) {
        val mgr = NotificationManagerCompat.from(ctx)
        if (!mgr.areNotificationsEnabled()) return
        runCatching { mgr.notify(tag, id, notification) }
        posted?.invoke(notification)
    }

    private fun post(id: Int, notification: Notification) = post(null, id, notification)

    companion object {
        /** Told of each notification posted, for a test that counts those that sounded. */
        @androidx.annotation.VisibleForTesting
        @Volatile
        internal var posted: ((Notification) -> Unit)? = null
        /** Told of each category's sound Heidrun plays itself for a notification posted silently, for a test. */
        @androidx.annotation.VisibleForTesting
        @Volatile
        internal var channelSoundPlayed: ((channelId: String) -> Unit)? = null
        /** Each sound's length, by its Uri, once read: see alertSoundMs. */
        private val soundLengths = java.util.concurrent.ConcurrentHashMap<String, Long>()
        /** A sound whose length can't be read is taken to be this long; none is taken to be longer than the most. */
        private const val SOUND_LENGTH_UNKNOWN_MS = 1_500L
        private const val SOUND_LENGTH_MAX_MS = 5_000L
        /** How long after a notification is posted its sound starts, about. */
        private const val SOUND_START_MS = 300L
        /**
         * The people whose notice is shown in another buffer, by that buffer's tag: their
         * notification is their own conversation's, and goes when the notice is read where it is.
         */
        private val noticesShownIn = java.util.concurrent.ConcurrentHashMap<String, MutableSet<String>>()

        /** Android's own vibration for a notification, as its category gives when none is set. */
        private val DEFAULT_VIBRATION = longArrayOf(0, 250, 250, 250)

        /**
         * Nicks let through Do not disturb. Their conversation notifications mark the sender
         * important, which Android uses for priority conversations.
         */
        @Volatile var importantNicks: Set<String> = emptySet()

        /** Set once the channels exist; they persist, so later calls can skip creating them. */
        @Volatile private var channelsReady = false

        const val CH_CONNECTION      = "heidrun_connection"
        const val CH_HIGHLIGHT_SILENT = "heidrun_highlight_silent"
        // "_v2": the first channels with sounds named theirs by resource number, which moves
        // when a sound is added, and a channel's sound can't be changed once made.
        const val CH_HIGHLIGHT_SOUND  = "heidrun_highlight_sound_v2"
        const val CH_PM  = "heidrun_pm_v2"
        /** Highlight words, apart from mentions of your nick, with Heidrun's own sound. */
        const val CH_HIGHLIGHT_WORD = "heidrun_highlight_word_v1"
        const val CH_DCC = "heidrun_dcc"
        const val CH_ERROR = "heidrun_error"
        const val CH_SCRIPT = "heidrun_script"
        /** Every message in a channel set to notify for all of them, apart from mentions. */
        const val CH_CHANNEL_MESSAGES = "heidrun_channel_messages"

        /** Per-network highlight channel ID. Each network gets its own channel so the user
         *  can set a distinct sound in Android system settings. Falls back to the global
         *  channel on API < 26 where channels don't exist. */
        fun networkHighlightChannelId(networkName: String, sound: Boolean): String {
            val safe = channelSafeName(networkName)
            return if (sound) "heidrun_net_${safe}_sound_v2" else "heidrun_net_${safe}_silent"
        }
        fun networkPmChannelId(networkName: String): String =
            "heidrun_net_${channelSafeName(networkName)}_pm_v2"
        fun networkHighlightWordChannelId(networkName: String): String =
            "heidrun_net_${channelSafeName(networkName)}_word_v1"

        /** Channels with sounds from before "_v2", whose sound now points at the wrong file. */
        private fun isOldSoundChannel(id: String): Boolean =
            id == "heidrun_highlight_sound" || id == "heidrun_pm" ||
                (id.startsWith("heidrun_net_") && (id.endsWith("_sound") || id.endsWith("_pm")))

        /**
         * [networkName] reduced to channel-id characters. A name with non-ASCII characters also
         * gets a hash of the original, so names in other scripts don't all reduce to underscores
         * and share one channel.
         */
        private fun channelSafeName(networkName: String): String {
            val safe = networkName.replace(Regex("[^A-Za-z0-9_]"), "_").take(40)
            return if (networkName.all { it.code < 0x80 }) safe
            else safe + "_" + Integer.toHexString(networkName.hashCode())
        }

        const val NOTIF_ID_CONNECTION = 1001
        /** Id of a conversation's notification. The buffer tag tells conversations apart. */
        const val NOTIF_ID_CONVERSATION = 1002
        /** Id of a notify list alert. The buffer tag tells people apart, so a newer alert replaces an older one. */
        const val NOTIF_ID_WATCHED = 1003
        /** Event alerts (see AlertEvent), each kept apart by its tag. */
        const val NOTIF_ID_ALERT = 1004
        /** Read aloud when Heidrun isn't open couldn't start text-to-speech: one, replaced, never stacked. */
        const val NOTIF_ID_SPEECH = 1005
        private const val MAX_CONVERSATION_MESSAGES = 12
        private const val SHORTCUT_CATEGORY_CONVERSATION = "android.shortcut.conversation"
        /** Category of the share target declared in res/xml/shortcuts.xml. */
        const val SHORTCUT_CATEGORY_SHARE = "fail.terrible.dev.heidrun.category.SHARE_TARGET"

        /** Shortcut ids pushed by this process, with the key of the icon each was pushed with. */
        private val publishedShortcuts = java.util.concurrent.ConcurrentHashMap<String, String>()

        /** What each conversation notification was last posted with, by tag. */
        private val lastPosts = java.util.concurrent.ConcurrentHashMap<String, ConversationPost>()

        /** Serialises conversation posts, so a refresh cannot overwrite a newer message. */
        private val postLock = Any()

        /** When each avatar was last fetched for a conversation, by tag and URL. */
        private val avatarFetches = java.util.concurrent.ConcurrentHashMap<String, Long>()
        private const val AVATAR_FETCH_GAP_MS = 60_000L

        /** The id of a conversation's shortcut, also used as its locus id. */
        fun conversationShortcutId(networkId: String, buffer: String): String =
            "conv:" + notifTagFor(networkId, buffer).lowercase(java.util.Locale.ROOT)

        const val EXTRA_NETWORK_ID = "extra_network_id"
        const val EXTRA_BUFFER     = "extra_buffer"
        const val EXTRA_ACTION     = "extra_action"
        const val EXTRA_MSG_ID     = "extra_msg_id"   // kept for compat; unused for scroll
        /** Stable cross-session anchor for scrolling to the notified message.
         *  Format: "msgid:<ircMsgId>" when the server provides one,
         *  otherwise "ts:<epochMs>|<nick>|<textPrefix80>". */
        const val EXTRA_MSG_ANCHOR = "extra_msg_anchor"
        /** Server msgid of the message a notification is for, so an inline reply can quote it. */
        const val EXTRA_REPLY_MSGID = "extra_reply_msgid"
        /** The notification's own ID, included so the reply receiver can cancel it. */
        const val EXTRA_NOTIF_ID   = "extra_notif_id"
        /** RemoteInput key for the inline-reply text typed in the notification drawer. */
        const val EXTRA_REPLY_TEXT    = "extra_reply_text"
        /** Nick of the message sender being replied to. */
        const val EXTRA_FROM          = "extra_from"
        /** Short snippet of the original message for quote-fallback. Max 100 chars. */
        const val EXTRA_ORIGINAL_TEXT = "extra_original_text"

        const val ACTION_QUIT             = "action_quit"
        const val ACTION_EXIT             = "action_exit"
        const val ACTION_OPEN_TRANSFERS   = "action_open_transfers"
        /** An invite's Join button: joins [EXTRA_JOIN_CHANNEL] on [EXTRA_NETWORK_ID]. */
        const val ACTION_JOIN             = "action_join"
        const val EXTRA_JOIN_CHANNEL      = "extra_join_channel"
        const val ACTION_OPEN_DCC_CHAT    = "action_open_dcc_chat"
        const val ACTION_INLINE_REPLY     = "action_inline_reply"
        /** Mark a conversation read from its notification. */
        const val ACTION_MARK_READ        = "fail.terrible.dev.heidrun.MARK_READ"
        /** Silence a conversation's notifications for [MUTE_FOR_MS]. */
        const val ACTION_MUTE_FOR         = "fail.terrible.dev.heidrun.MUTE_FOR"
        const val MUTE_FOR_MS             = 60 * 60_000L
        /** Intent action of a conversation shortcut. */
        const val ACTION_OPEN_CONVERSATION = "fail.terrible.dev.heidrun.OPEN_CONVERSATION"
        /** Accept the DCC file offer identified by [EXTRA_DCC_FROM] + [EXTRA_DCC_FILENAME]. */
        const val ACTION_ACCEPT_DCC       = "action_accept_dcc"
        const val ACTION_DECLINE_DCC      = "fail.terrible.dev.heidrun.DECLINE_DCC"
        const val ACTION_ACCEPT_CALLER    = "fail.terrible.dev.heidrun.ACCEPT_CALLER"
        const val ACTION_IGNORE_INVITE    = "fail.terrible.dev.heidrun.IGNORE_INVITE"
        const val EXTRA_DCC_FROM          = "extra_dcc_from"
        const val EXTRA_DCC_FILENAME      = "extra_dcc_filename"

        /**
         * Carried by the quit, exit and accept-DCC intents. MainActivity is exported, so an
         * action is honoured only with this process's token.
         */
        const val EXTRA_ACTION_TOKEN = "extra_action_token"
        /**
         * The secret Heidrun's notification actions carry, so another app can't send them. Kept
         * in Heidrun's own storage: a notification outlives the process that posted it.
         */
        internal fun actionToken(ctx: Context): String = synchronized(this) {
            val prefs = ctx.getSharedPreferences("notification_action_token", Context.MODE_PRIVATE)
            prefs.getString("token", null) ?: java.util.UUID.randomUUID().toString().also {
                prefs.edit().putString("token", it).commit()
            }
        }

        /** True when [intent] came from one of Heidrun's notifications. */
        fun hasActionToken(ctx: Context, intent: Intent): Boolean =
            runCatching { intent.getStringExtra(EXTRA_ACTION_TOKEN) }.getOrNull() == actionToken(ctx)

        fun cancelAll(ctx: Context) {
            lastPosts.clear()
            NotificationManagerCompat.from(ctx).cancelAll()
        }

        /**
         * Tag identifying every notification raised for one buffer, so they can be taken
         * down together once the user has seen the conversation.
         */
        fun notifTagFor(networkId: String, buffer: String): String = bufferKey(networkId, buffer)

        // Monotonically-increasing notification ID counter.
        // Using System.currentTimeMillis() % 100000 causes two problems:
        //   1. Two notifications within the same millisecond silently replace each other.
        //   2. Notifications 100 000 ms (~100 s) apart share the same ID and also collide.
        // An AtomicInteger counter avoids both and is safe across concurrent notify() calls.
        // Start at 2000 to leave room below for named constants like NOTIF_ID_CONNECTION.
        private val notifIdCounter = java.util.concurrent.atomic.AtomicInteger(2000)
        fun nextNotifId(): Int = notifIdCounter.incrementAndGet()

        // Request codes for notifications that must stay individually addressable (highlights, PMs,
        // inline replies). A counter rather than hashCode(), whose collisions let one buffer's tap
        // intent overwrite another's. The connection notification uses a stable code instead, and
        // the counter starts well clear of those codes. Its random start keeps a new process from
        // reusing the codes of notifications an earlier one left in the tray.
        private val piRequestCounter = java.util.concurrent.atomic.AtomicInteger(
            PI_COUNTER_BASE + kotlin.random.Random.nextInt(1_000_000_000)
        )
        fun nextPiRequestCode(): Int = piRequestCounter.incrementAndGet()

        /**
         * Stable request code for the connection notification's tap intent. The notification is
         * rebuilt on every status change, and some Samsung firmware rate-limits PendingIntent
         * creation per UID and throws; a stable code with FLAG_UPDATE_CURRENT updates the existing
         * PendingIntent instead of creating one.
         */
        const val CONNECTION_PI_REQUEST_CODE = 100
        const val CONNECTION_TRANSFERS_PI_REQUEST_CODE = 101
        const val CONNECTION_QUIT_PI_REQUEST_CODE = 102
        const val CONNECTION_EXIT_PI_REQUEST_CODE = 103
        const val SPEECH_PI_REQUEST_CODE = 104

        private const val ALERT_GROUP = "heidrun_alerts"
        @Volatile private var alertChannelsReady = false

        /** The alert last played at the accessibility volume, kept until the next. */
        @Volatile private var a11yRingtone: android.media.Ringtone? = null

        /** Lowest request code [nextPiRequestCode] hands out. */
        private const val PI_COUNTER_BASE = 1000

        /**
         * Create a PendingIntent, returning null instead of throwing when some Samsung firmware's
         * per-UID rate limit refuses it.
         */
        internal inline fun safePi(block: () -> PendingIntent): PendingIntent? =
            runCatching(block).getOrNull()
    }

    /**
     * Plays the notification's sound as it will sound while Heidrun isn't open: at the
     * accessibility volume with that switch on, otherwise as the category plays. Returns false,
     * playing nothing, when silent mode or Do Not Disturb would keep it quiet, so the caller can
     * say why rather than seem broken.
     */
    fun previewChannelSound(pm: Boolean, word: Boolean = false, stream: AppSoundStream = AppSoundStream.NOTIFICATION, networkName: String = ""): Boolean {
        ensureChannels()
        // On the notification channel it's Android's to silence, as the real one would be.
        if (stream == AppSoundStream.NOTIFICATION && quietNow()) return false
        val fallback = rawSoundUri(when { pm -> R.raw.snd_private; word -> R.raw.snd_highlight; else -> R.raw.snd_mention })
        val (uri, attrs) = run {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            // [networkName]'s own category, as its notifications use, or the shared one without a network.
            val id = if (pm) pmChannelFor(networkName) else highlightChannelFor(networkName, sound = true, word = word)
            val ch = nm?.getNotificationChannel(id)
            (ch?.sound ?: fallback) to (ch?.audioAttributes ?: messageSoundAttributes())
        }
        runCatching {
            android.media.RingtoneManager.getRingtone(ctx, uri)
                ?.apply { audioAttributes = if (stream == AppSoundStream.NOTIFICATION) attrs else streamAttributes(stream) }
                ?.also { a11yRingtone = it }?.play()
        }
        return true
    }

    /** True when the phone is on silent or vibrate, or Do Not Disturb holds back notifications. */
    private fun quietNow(): Boolean {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val silent = am != null && am.ringerMode != android.media.AudioManager.RINGER_MODE_NORMAL
        val dnd = nm != null && nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        return silent || dnd
    }

    /** Plays on [stream], as the app's own sounds do (see AppSounds). */
    private fun streamAttributes(stream: AppSoundStream): AudioAttributes = AudioAttributes.Builder()
        .setUsage(
            when (stream) {
                AppSoundStream.NOTIFICATION -> AudioAttributes.USAGE_NOTIFICATION_EVENT
                AppSoundStream.MEDIA -> AudioAttributes.USAGE_MEDIA
                AppSoundStream.ACCESSIBILITY -> AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY
                AppSoundStream.ALARM -> AudioAttributes.USAGE_ALARM
            }
        )
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** The channel alerts sound on while Heidrun isn't open, or null to leave them to Android. */
    private fun backgroundStream(): AppSoundStream? =
        if (AppVisibility.isForeground) null else fail.terrible.dev.heidrun.push.PushNotifyPolicy.backgroundStream(ctx)

    /**
     * Plays [channelId]'s sound, as Android has it set for the category, on [stream], as the
     * app's own sounds play. The notification itself is posted silently. A category turned off
     * or set to no sound stays quiet.
     */
    private fun playOnStream(channelId: String, stream: AppSoundStream) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (!nm.areNotificationsEnabled()) return
        val ch = nm.getNotificationChannel(channelId) ?: return
        if (ch.importance == NotificationManager.IMPORTANCE_NONE) return
        val uri = ch.sound ?: return
        channelSoundPlayed?.invoke(channelId)
        runCatching {
            android.media.RingtoneManager.getRingtone(ctx, uri)?.apply { audioAttributes = streamAttributes(stream) }
                // Held, so it isn't collected while it plays.
                ?.also { a11yRingtone = it }?.play()
        }
    }

    /**
     * Whether Android would play [channelId]'s sound for a notification in it now: not on vibrate
     * or silent, nor in Do Not Disturb unless the category may break through it, nor for a
     * category turned off, quieter than default or with no sound.
     */
    private fun soundsAsCategory(channelId: String): Boolean {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        if (!nm.areNotificationsEnabled()) return false
        val ch = nm.getNotificationChannel(channelId) ?: return false
        if (ch.importance < NotificationManager.IMPORTANCE_DEFAULT || ch.sound == null) return false
        val ringer = ctx.getSystemService(android.media.AudioManager::class.java)?.ringerMode ?: return false
        if (ringer != android.media.AudioManager.RINGER_MODE_NORMAL) return false
        val filter = nm.currentInterruptionFilter
        return filter == NotificationManager.INTERRUPTION_FILTER_ALL || filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN || ch.canBypassDnd()
    }

    /**
     * The volume a notification's own sound plays on, when Heidrun plays it for a notification
     * posted silently: the one chosen for while Heidrun isn't open, or, as Heidrun vibrates for it
     * itself ([ownVibration]), the notification volume, where Android would have played it. Null
     * leaves it to Android.
     */
    private fun ownStream(channelId: String, ownVibration: Boolean): AppSoundStream? =
        backgroundStream() ?: AppSoundStream.NOTIFICATION.takeIf { ownVibration && soundsAsCategory(channelId) }

    /**
     * For a notification in [channelId] posted silently as Heidrun vibrates for it itself
     * ([ownVibration]), and not [silent] otherwise: its category's sound, as Android would have played it.
     */
    private fun soundWithOwnVibration(channelId: String, silent: Boolean, ownVibration: Boolean) {
        if (ownVibration && !silent && soundsAsCategory(channelId)) playOnStream(channelId, AppSoundStream.NOTIFICATION)
    }

    /**
     * Vibrates as Android would have for a notification in [channelId], posted silently as Heidrun
     * plays the sound itself: as the category is set, or, on vibrate, as any category with a
     * sound does. Nothing with the phone silent, the category off or quieter than default.
     */
    private fun vibrateAsCategory(channelId: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (!nm.areNotificationsEnabled()) return
        val ch = nm.getNotificationChannel(channelId) ?: return
        if (ch.importance < NotificationManager.IMPORTANCE_DEFAULT) return
        val ringer = ctx.getSystemService(android.media.AudioManager::class.java)?.ringerMode ?: return
        val pattern = when {
            ringer == android.media.AudioManager.RINGER_MODE_SILENT -> return
            ch.shouldVibrate() -> ch.vibrationPattern?.takeIf { it.isNotEmpty() } ?: DEFAULT_VIBRATION
            ringer == android.media.AudioManager.RINGER_MODE_VIBRATE && ch.sound != null -> DEFAULT_VIBRATION
            else -> return
        }
        runCatching {
            vibrationStarted?.invoke("category")
            val effect = android.os.VibrationEffect.createWaveform(pattern, -1)
            if (Build.VERSION.SDK_INT >= 33) {
                val v = ctx.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator ?: return
                v.vibrate(effect, android.os.VibrationAttributes.Builder().setUsage(android.os.VibrationAttributes.USAGE_NOTIFICATION).build())
            } else {
                @Suppress("DEPRECATION")
                val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator ?: return
                @Suppress("DEPRECATION")
                v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).build())
            }
        }
    }

    /** Makes the event alerts' categories (see AlertEvent), each with its own sound. */
    private fun ensureAlertChannels() {
        if (alertChannelsReady) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            nm.createNotificationChannelGroup(android.app.NotificationChannelGroup(ALERT_GROUP, ctx.getString(R.string.notif_channel_group_alerts)))
            for (e in AlertEvent.entries) {
                nm.createNotificationChannel(
                    NotificationChannel(versioned(e.channelId), ctx.getString(e.channelName), NotificationManager.IMPORTANCE_DEFAULT).apply {
                        group = ALERT_GROUP
                        setSound(rawSoundUri(e.raw), AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    }
                )
            }
            alertChannelsReady = true
        }
    }

    /** One tag per network for its connection, so Reconnected or Login failed replaces Connection lost. */
    private fun alertTag(event: AlertEvent, networkId: String, key: String): String = when (event) {
        AlertEvent.CONNECTION_LOST, AlertEvent.CONNECTION_BACK, AlertEvent.LOGIN_FAILED -> "alert:conn:$networkId"
        else -> "alert:${event.name}:$networkId:${key.lowercase(java.util.Locale.ROOT)}"
    }

    /** Posts an event alert; see IrcViewModel.alert. */
    /**
     * [silent]: posted without its category's sound, when Heidrun plays its own (Play sounds in
     * the background); [vibrate] then still vibrates as the category would. [ownVibration]: posted
     * without the category's vibration, as Heidrun vibrates itself (Vibrate in the background), its
     * sound, unless [silent], played as Android would have.
     */
    internal fun notifyAlert(event: AlertEvent, networkId: String, buffer: String?, title: String, text: String, key: String, join: String?, silent: Boolean = false, vibrate: Boolean = false, ownVibration: Boolean = false) {
        ensureChannels()
        ensureAlertChannels()
        val channelId = versioned(event.channelId)
        val builder = NotificationCompat.Builder(ctx, channelId)
            .setSmallIcon(if (event.category == NotificationCompat.CATEGORY_ERROR) android.R.drawable.stat_notify_error else android.R.drawable.stat_notify_chat)
            .setContentTitle(title)
            .setAutoCancel(true)
            .setCategory(event.category)
            .setSilent(silent || ownVibration)
        if (text.isNotBlank()) builder.setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
        openBufferPendingIntent(networkId, buffer ?: "*server*")?.let { builder.setContentIntent(it) }
        if (join != null) {
            val i = Intent(ctx, MainActivity::class.java)
                .putExtra(EXTRA_NETWORK_ID, networkId)
                .putExtra(EXTRA_ACTION, ACTION_JOIN)
                .putExtra(EXTRA_ACTION_TOKEN, actionToken(ctx))
                .putExtra(EXTRA_JOIN_CHANNEL, join)
            safePi { PendingIntent.getActivity(ctx, nextPiRequestCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
                ?.let { builder.addAction(0, ctx.getString(R.string.list_join_button), it) }
            // Only closes it, without opening the app: IRC has no way to decline.
            val ignore = Intent(ctx, NotificationReplyReceiver::class.java)
                .setAction(ACTION_IGNORE_INVITE)
                .putExtra(EXTRA_NETWORK_ID, networkId)
                .putExtra(EXTRA_JOIN_CHANNEL, join)
            safePi { PendingIntent.getBroadcast(ctx, nextPiRequestCode(), ignore, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
                ?.let {
                    builder.addAction(
                        NotificationCompat.Action.Builder(0, ctx.getString(R.string.invite_ignore), it)
                            .setShowsUserInterface(false)
                            .build()
                    )
                }
        }
        post(alertTag(event, networkId, key), NOTIF_ID_ALERT, builder.build())
        soundWithOwnVibration(channelId, silent, ownVibration)
        if (vibrate && !ownVibration) vibrateAsCategory(channelId)
    }

    /** Removes an event alert, such as an invite once joined. */
    internal fun cancelAlert(event: AlertEvent, networkId: String, key: String = "") {
        runCatching { NotificationManagerCompat.from(ctx).cancel(alertTag(event, networkId, key), NOTIF_ID_ALERT) }
    }

    // ── Category versions ─────────────────────────────────────────────────────────────────────
    // A category's sound can't change once it's made, so applying the in-app sounds makes the next
    // version of each category, as Signal does: base id, then _s1, _s2 and so on.

    private val versions get() = ctx.getSharedPreferences("notification_channel_versions", Context.MODE_PRIVATE)
    /** The sounds last applied to the categories: setting name to file, for those changed. */
    private val applied get() = ctx.getSharedPreferences("notification_sounds_applied", Context.MODE_PRIVATE)

    /** [sound] as last applied to the categories, as a network's new ones are made. */
    private fun appliedSoundUri(sound: AppSound): android.net.Uri =
        categorySoundUri(sound, applied.getString(sound.toggle, null))

    /** [base]'s current id: [base] itself, or [base]_s<version> once its sound has been replaced. */
    internal fun versioned(base: String): String {
        val v = versions.getInt(base, 0)
        return if (v == 0) base else base + "_s" + v
    }

    /** The in-app sound each category with a sound stands for, by base id, for those that exist now. */
    private fun soundCategories(nm: NotificationManager): Map<String, AppSound> {
        val out = LinkedHashMap<String, AppSound>()
        out[CH_HIGHLIGHT_SOUND] = AppSound.MENTION
        out[CH_PM] = AppSound.PRIVATE
        out[CH_HIGHLIGHT_WORD] = AppSound.HIGHLIGHT_WORD
        out[CH_CHANNEL_MESSAGES] = AppSound.MESSAGE
        for (e in AlertEvent.entries) {
            out[e.channelId] = e.sound ?: AppSound.entries.firstOrNull { it.res == e.raw } ?: continue
        }
        // Each network's, from the categories Android has; their base is the id without _s<n>.
        for (ch in runCatching { nm.notificationChannels }.getOrDefault(emptyList())) {
            val base = ch.id.replace(Regex("_s\\d+$"), "")
            if (!base.startsWith("heidrun_net_")) continue
            when {
                base.endsWith("_sound_v2") -> out[base] = AppSound.MENTION
                base.endsWith("_pm_v2") -> out[base] = AppSound.PRIVATE
                base.endsWith("_word_v1") -> out[base] = AppSound.HIGHLIGHT_WORD
            }
        }
        return out
    }

    /**
     * A sound, as the system can play it from a category: Heidrun's own as a resource, a chosen
     * file by its content Uri, a zip pack's through the FileProvider. The system's player is
     * granted read access; some phones' don't take it, so a chosen file may not play everywhere.
     */
    private fun categorySoundUri(sound: AppSound, chosen: String?): android.net.Uri {
        if (chosen == null) return rawSoundUri(sound.res)
        val parsed = android.net.Uri.parse(chosen)
        val uri = if (parsed.scheme == "file") runCatching {
            androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", java.io.File(parsed.path!!))
        }.getOrNull() ?: return rawSoundUri(sound.res) else parsed
        runCatching { ctx.grantUriPermission("com.android.systemui", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        return uri
    }

    /**
     * Gives each of Heidrun's notification categories with a sound the in-app sound it stands
     * for, as set ([chosen]: setting name to file, for those changed). Each is replaced by its
     * next version, keeping what Android lets an app copy: importance, vibration, lights,
     * badge, lock screen and Do Not Disturb. Returns how many were replaced.
     */
    fun applyAppSounds(chosen: Map<String, String>): Int {
        ensureChannels()
        ensureAlertChannels()
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return 0
        // Kept, for a network's categories made later.
        applied.edit().clear().apply { chosen.forEach { (k, v) -> putString(k, v) } }.apply()
        var done = 0
        for ((base, sound) in soundCategories(nm)) {
            val oldId = versioned(base)
            val old = nm.getNotificationChannel(oldId) ?: continue
            val next = versions.getInt(base, 0) + 1
            val newId = base + "_s" + next
            val fresh = NotificationChannel(newId, old.name, old.importance).apply {
                description = old.description
                group = old.group
                setSound(categorySoundUri(sound, chosen[sound.toggle]), old.audioAttributes ?: messageSoundAttributes())
                enableVibration(old.shouldVibrate())
                vibrationPattern = old.vibrationPattern
                enableLights(old.shouldShowLights())
                lightColor = old.lightColor
                setShowBadge(old.canShowBadge())
                lockscreenVisibility = old.lockscreenVisibility
                setBypassDnd(old.canBypassDnd())
            }
            runCatching {
                nm.createNotificationChannel(fresh)
                nm.deleteNotificationChannel(oldId)
                versions.edit().putInt(base, next).apply()
                done++
            }
        }
        return done
    }

    /**
     * How long the sound of a notification about to be posted for [networkName] goes on, so what's
     * read aloud can wait for it: a private message's, a highlight word's or mention's, or with
     * [everyMessage] a channel's other messages'; with [ownSound], Heidrun's own sound played in
     * its place. 0 when it has none; when its length can't be read, [SOUND_LENGTH_UNKNOWN_MS].
     * A moment is added, as the sound starts a little after the notification is posted.
     */
    fun alertSoundMs(networkName: String, private: Boolean, word: Boolean, everyMessage: Boolean = false, ownSound: Boolean = false): Long {
        val sound = when { private -> AppSound.PRIVATE; everyMessage -> AppSound.MESSAGE; word -> AppSound.HIGHLIGHT_WORD; else -> AppSound.MENTION }
        val uri = if (ownSound) appliedSoundUri(sound) else {
            ensureChannels()
            val id = when {
                private -> pmChannelFor(networkName)
                everyMessage -> versioned(CH_CHANNEL_MESSAGES)
                else -> highlightChannelFor(networkName, sound = true, word = word)
            }
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return 0L
            val ch = nm.getNotificationChannel(id) ?: return SOUND_START_MS + SOUND_LENGTH_UNKNOWN_MS
            if (ch.importance < NotificationManager.IMPORTANCE_DEFAULT) return 0L
            ch.sound ?: return 0L
        }
        return SOUND_START_MS + soundLengthMs(uri)
    }

    /** How long the sound at [uri] plays, once read, up to [SOUND_LENGTH_MAX_MS]. */
    private fun soundLengthMs(uri: android.net.Uri): Long = soundLengths.getOrPut(uri.toString()) {
        runCatching {
            val r = android.media.MediaMetadataRetriever()
            try {
                r.setDataSource(ctx, uri)
                r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            } finally {
                runCatching { r.release() }
            }
        }.getOrNull()?.takeIf { it > 0 }?.coerceAtMost(SOUND_LENGTH_MAX_MS) ?: SOUND_LENGTH_UNKNOWN_MS
    }

    /** One of Heidrun's sounds in res/raw, as a channel sound. */
    private fun rawSoundUri(res: Int): android.net.Uri =
        // By name, not number: resource numbers change as sounds are added, and a channel
        // keeps whatever link it was made with.
        android.net.Uri.parse("android.resource://${ctx.packageName}/raw/${ctx.resources.getResourceEntryName(res)}")

    /** Channel sounds for messages, played as instant communication. */
    private fun messageSoundAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** Create (or no-op if already exists) per-network notification channels for [networkName].
     *  Called lazily when the first notification for that network fires.
     *  Android deduplicates channel creation so repeated calls are cheap. */
    fun ensureNetworkChannels(networkName: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val silentId = networkHighlightChannelId(networkName, sound = false)
        val soundId  = versioned(networkHighlightChannelId(networkName, sound = true))
        val pmId     = versioned(networkPmChannelId(networkName))
        val wordId   = versioned(networkHighlightWordChannelId(networkName))
        // The newest channel, so a network made before it was added gets it too.
        if (nm.getNotificationChannel(wordId) != null) return  // already created
        val silent = NotificationChannel(silentId, ctx.getString(R.string.notif_channel_net_highlight_silent, networkName), NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null, android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(false)
            group = "heidrun_networks"
        }
        val sound = NotificationChannel(soundId, ctx.getString(R.string.notif_channel_net_highlight_sound, networkName), NotificationManager.IMPORTANCE_DEFAULT).apply {
            group = "heidrun_networks"
            setSound(appliedSoundUri(AppSound.MENTION), messageSoundAttributes())
        }
        val pm = NotificationChannel(pmId, ctx.getString(R.string.notif_channel_net_pm, networkName), NotificationManager.IMPORTANCE_DEFAULT).apply {
            group = "heidrun_networks"
            setSound(appliedSoundUri(AppSound.PRIVATE), messageSoundAttributes())
        }
        val word = NotificationChannel(wordId, ctx.getString(R.string.notif_channel_net_highlight_word, networkName), NotificationManager.IMPORTANCE_DEFAULT).apply {
            group = "heidrun_networks"
            setSound(appliedSoundUri(AppSound.HIGHLIGHT_WORD), messageSoundAttributes())
        }
        runCatching {
            nm.createNotificationChannelGroup(android.app.NotificationChannelGroup("heidrun_networks", ctx.getString(R.string.notif_channel_group_networks)))
            nm.createNotificationChannel(silent)
            nm.createNotificationChannel(sound)
            nm.createNotificationChannel(pm)
            nm.createNotificationChannel(word)
        }
    }

    /**
     * Removes [networkName]'s channels, after the network is renamed: they're named after it, and
     * its next notification makes them again under the new name.
     */
    fun deleteNetworkChannels(networkName: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            nm.deleteNotificationChannel(versioned(networkHighlightChannelId(networkName, sound = true)))
            nm.deleteNotificationChannel(networkHighlightChannelId(networkName, sound = false))
            nm.deleteNotificationChannel(versioned(networkPmChannelId(networkName)))
            nm.deleteNotificationChannel(versioned(networkHighlightWordChannelId(networkName)))
        }
    }

    /**
     * Create the app's channels, once per process. Every notification path calls this, and each
     * creation is a call into the system; on some ROMs (HyperOS) those are slow enough that
     * repeating them on every status update starves the main thread.
     */
    fun ensureChannels() {
        if (channelsReady) return
        val nm = try {
            ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        } catch (_: Throwable) { return }

        val conn = NotificationChannel(CH_CONNECTION, ctx.getString(R.string.notif_channel_connection), NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false)
            description = ctx.getString(R.string.notif_channel_connection_desc)
        }
        val highlightSilent = NotificationChannel(CH_HIGHLIGHT_SILENT, ctx.getString(R.string.notif_channel_highlight_silent), NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null, AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build())
            enableVibration(false)
        }
        val highlightSound = NotificationChannel(versioned(CH_HIGHLIGHT_SOUND), ctx.getString(R.string.notif_channel_highlight_sound), NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(rawSoundUri(R.raw.snd_mention), messageSoundAttributes())
        }
        val pm  = NotificationChannel(versioned(CH_PM), ctx.getString(R.string.notif_channel_pm), NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(rawSoundUri(R.raw.snd_private), messageSoundAttributes())
        }
        val highlightWord = NotificationChannel(versioned(CH_HIGHLIGHT_WORD), ctx.getString(R.string.notif_channel_highlight_word), NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(rawSoundUri(R.raw.snd_highlight), messageSoundAttributes())
        }
        val dcc = NotificationChannel(CH_DCC, ctx.getString(R.string.notif_channel_dcc), NotificationManager.IMPORTANCE_HIGH)
        val error = NotificationChannel(CH_ERROR, ctx.getString(R.string.notif_channel_errors), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = ctx.getString(R.string.notif_channel_errors_desc)
        }
        val channelMessages = NotificationChannel(versioned(CH_CHANNEL_MESSAGES), ctx.getString(R.string.notif_channel_channel_messages), NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(rawSoundUri(R.raw.snd_message), messageSoundAttributes())
        }
        val script = NotificationChannel(CH_SCRIPT, ctx.getString(R.string.notif_channel_scripts), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = ctx.getString(R.string.notif_channel_scripts_desc)
        }

        // Remove the channels whose sound links went stale (see CH_HIGHLIGHT_SOUND).
        runCatching {
            nm.notificationChannels.filter { isOldSoundChannel(it.id) }.forEach { nm.deleteNotificationChannel(it.id) }
        }
        try {
            nm.createNotificationChannel(conn)
            nm.createNotificationChannel(highlightSilent)
            nm.createNotificationChannel(highlightSound)
            nm.createNotificationChannel(pm)
            nm.createNotificationChannel(highlightWord)
            nm.createNotificationChannel(dcc)
            nm.createNotificationChannel(error)
            nm.createNotificationChannel(script)
            nm.createNotificationChannel(channelMessages)
            channelsReady = true
        } catch (_: Throwable) {}
    }

    /**
     * The highlight channel to post on for [networkName].
     *
     * A blank name means the network is not known, which happens for a Web Push
     * notification: the push carries no network and the process may hold no state at all.
     * Those fall back to the shared channel rather than the per-network one.
     */
    private fun highlightChannelFor(networkName: String, sound: Boolean, word: Boolean = false): String {
        if (networkName.isBlank()) return when { !sound -> CH_HIGHLIGHT_SILENT; word -> versioned(CH_HIGHLIGHT_WORD); else -> versioned(CH_HIGHLIGHT_SOUND) }
        ensureNetworkChannels(networkName)
        return when {
            sound && word -> versioned(networkHighlightWordChannelId(networkName))
            sound -> versioned(networkHighlightChannelId(networkName, sound = true))
            else -> networkHighlightChannelId(networkName, sound = false)
        }
    }

    /** The private-message channel for [networkName]. See [highlightChannelFor]. */
    private fun pmChannelFor(networkName: String): String {
        if (networkName.isBlank()) return versioned(CH_PM)
        ensureNetworkChannels(networkName)
        return versioned(networkPmChannelId(networkName))
    }

    private fun actionPendingIntent(networkId: String, action: String, stableRequestCode: Int = -1): PendingIntent? {
        val i = Intent(ctx, MainActivity::class.java)
            .putExtra(EXTRA_NETWORK_ID, networkId)
            .putExtra(EXTRA_ACTION, action)
            .putExtra(EXTRA_ACTION_TOKEN, actionToken(ctx))
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE
        val rc = if (stableRequestCode >= 0) stableRequestCode else nextPiRequestCode()
        return safePi { PendingIntent.getActivity(ctx, rc, i, flags) }
    }

    private fun openBufferPendingIntent(networkId: String, buffer: String, msgId: Long = -1L, msgAnchor: String? = null, stableRequestCode: Int = -1): PendingIntent? {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NETWORK_ID, networkId)
            putExtra(EXTRA_BUFFER, buffer)
            if (msgId >= 0L) putExtra(EXTRA_MSG_ID, msgId)
            if (msgAnchor != null) putExtra(EXTRA_MSG_ANCHOR, msgAnchor)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE
        val rc = if (stableRequestCode >= 0) stableRequestCode else nextPiRequestCode()
        return safePi { PendingIntent.getActivity(ctx, rc, i, flags) }
    }

    private fun openTransfersPendingIntent(networkId: String, stableRequestCode: Int = -1): PendingIntent? {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NETWORK_ID, networkId)
            putExtra(EXTRA_ACTION, ACTION_OPEN_TRANSFERS)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE
        val rc = if (stableRequestCode >= 0) stableRequestCode else nextPiRequestCode()
        return safePi { PendingIntent.getActivity(ctx, rc, i, flags) }
    }

    /**
     * A mutable PendingIntent for [NotificationReplyReceiver] carrying [networkId], [buffer] and
     * [notifId]. Must be FLAG_MUTABLE so the system can attach the RemoteInput results.
     */
    private fun replyPendingIntent(networkId: String, buffer: String, notifId: Int, from: String = "", originalText: String = "", replyMsgId: String? = null): PendingIntent? {
        val i = Intent(ctx, NotificationReplyReceiver::class.java).apply {
            action = ACTION_INLINE_REPLY
            putExtra(EXTRA_NETWORK_ID, networkId)
            putExtra(EXTRA_BUFFER, buffer)
            putExtra(EXTRA_NOTIF_ID, notifId)
            if (from.isNotBlank()) putExtra(EXTRA_FROM, from)
            if (originalText.isNotBlank()) putExtra(EXTRA_ORIGINAL_TEXT, originalText)
            if (!replyMsgId.isNullOrBlank()) putExtra(EXTRA_REPLY_MSGID, replyMsgId)
        }
        // FLAG_MUTABLE is required: Android needs to attach the RemoteInput results bundle
        // to the intent before delivery. Do NOT add FLAG_IMMUTABLE here; that would prevent
        // the system from mutating it.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        // Use a unique request code so different buffers get independent pending intents.
        return safePi { PendingIntent.getBroadcast(ctx, nextPiRequestCode(), i, flags) }
    }

    private fun buildReplyAction(networkId: String, buffer: String, notifId: Int, from: String = "", originalText: String = "", msgAnchor: String? = null): NotificationCompat.Action? {
        return runCatching {
            val remoteInput = RemoteInput.Builder(EXTRA_REPLY_TEXT)
                .setLabel(ctx.getString(R.string.notif_reply_hint))
                .build()
            val replyMsgId = msgAnchor?.takeIf { it.startsWith("msgid:") }?.removePrefix("msgid:")
            NotificationCompat.Action.Builder(
                R.drawable.ic_notif_reply,
                ctx.getString(R.string.notif_reply),
                replyPendingIntent(networkId, buffer, notifId, from, originalText, replyMsgId),
            )
                .addRemoteInput(remoteInput)
                .setAllowGeneratedReplies(true)
                // Lets the system, watches and car screens offer it as the conversation's reply.
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                .setShowsUserInterface(false)
                // On a watch, offered on the notification itself rather than among its actions.
                .extend(NotificationCompat.Action.WearableExtender().setHintDisplayActionInline(true))
                .build()
        }.getOrNull()
    }

    fun buildConnectionNotification(networkId: String, serverLabel: String, status: String): Notification {
        ensureChannels()
        val b = NotificationCompat.Builder(ctx, CH_CONNECTION)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(serverLabel)
            .setContentText(status)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
        // Stable request codes, since this notification is rebuilt on every status change (see
        // [CONNECTION_PI_REQUEST_CODE]). If PendingIntent creation still fails, the notification
        // shows without its tap targets.
        openBufferPendingIntent(networkId, "*server*", stableRequestCode = CONNECTION_PI_REQUEST_CODE)
            ?.let { b.setContentIntent(it) }
        actionPendingIntent(networkId, ACTION_QUIT, stableRequestCode = CONNECTION_QUIT_PI_REQUEST_CODE)
            ?.let { b.addAction(0, ctx.getString(R.string.notif_quit), it) }
        actionPendingIntent(networkId, ACTION_EXIT, stableRequestCode = CONNECTION_EXIT_PI_REQUEST_CODE)
            ?.let { b.addAction(0, ctx.getString(R.string.menu_exit), it) }
        return b.build()
    }

    fun showConnection(networkId: String, serverLabel: String, status: String) {
        post(NOTIF_ID_CONNECTION, buildConnectionNotification(networkId, serverLabel, status))
    }

    fun cancelConnection() { NotificationManagerCompat.from(ctx).cancel(NOTIF_ID_CONNECTION) }

    /**
     * Read aloud when Heidrun isn't open: text-to-speech couldn't start, even on trying again, so
     * messages aren't read. In the Errors category; tapping it opens Heidrun.
     */
    fun notifySpeechCouldntStart() {
        ensureChannels()
        val text = ctx.getString(R.string.tts_background_failed)
        val builder = NotificationCompat.Builder(ctx, CH_ERROR)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(ctx.getString(R.string.setting_tts_background))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
        val open = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        safePi { PendingIntent.getActivity(ctx, SPEECH_PI_REQUEST_CODE, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
            ?.let { builder.setContentIntent(it) }
        post(NOTIF_ID_SPEECH, builder.build())
    }

    /** Text-to-speech has started since: the notification saying it couldn't goes. */
    fun cancelSpeechCouldntStart() { NotificationManagerCompat.from(ctx).cancel(NOTIF_ID_SPEECH) }

    /**
     * Cancel every notification for one buffer. Ids come from a counter so messages stack, so the
     * per-buffer tag and the active list are used to find them.
     */
    fun cancelBuffer(networkId: String, buffer: String) {
        val tag = notifTagFor(networkId, buffer)
        // Notices read here, whose notifications are their senders'.
        noticesShownIn.remove(tag)?.forEach { cancelBuffer(networkId, it) }
        // A pushed message whose network was not known is tagged with an empty network id.
        val pushTag = notifTagFor("", buffer)
        lastPosts.remove(tag)
        lastPosts.remove(pushTag)
        val mgr = NotificationManagerCompat.from(ctx)
        runCatching {
            for (sbn in mgr.activeNotifications) {
                val t = sbn.tag ?: continue
                if (t == tag || t.equals(pushTag, ignoreCase = true)) mgr.cancel(t, sbn.id)
            }
        }
    }

    /**
     * [sender]'s notice, notified as their conversation, is shown in [shownIn]: reading that
     * clears their notification, unless they've written to you since ([sentDirectly]).
     */
    fun noticeShownIn(networkId: String, shownIn: String, sender: String) {
        noticesShownIn.computeIfAbsent(notifTagFor(networkId, shownIn)) { java.util.concurrent.ConcurrentHashMap.newKeySet() }.add(sender)
    }

    /** [sender]'s notification now has a message of their own, read in their conversation. */
    fun sentDirectly(sender: String) {
        for (senders in noticesShownIn.values) senders.remove(sender)
    }

    /** A broadcast to [NotificationReplyReceiver] that runs [action] on [buffer]. */
    private fun conversationActionIntent(action: String, networkId: String, buffer: String): PendingIntent? {
        val i = Intent(ctx, NotificationReplyReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_NETWORK_ID, networkId)
            putExtra(EXTRA_BUFFER, buffer)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE
        return safePi { PendingIntent.getBroadcast(ctx, nextPiRequestCode(), i, flags) }
    }

    /** [nick] was blocked by caller ID: an Accept action sends ACCEPT without opening the app. */
    fun notifyCallerIdBlocked(networkId: String, nick: String, networkName: String) {
        ensureChannels()
        val builder = NotificationCompat.Builder(ctx, versioned(CH_PM))
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(ctx.getString(R.string.notif_callerid_title, nick))
            .setContentText(ctx.getString(R.string.notif_callerid_text, networkName))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
        openBufferPendingIntent(networkId, "*server*")?.let { builder.setContentIntent(it) }
        val accept = Intent(ctx, NotificationReplyReceiver::class.java).apply {
            action = ACTION_ACCEPT_CALLER
            putExtra(EXTRA_NETWORK_ID, networkId)
            putExtra(EXTRA_FROM, nick)
        }
        safePi { PendingIntent.getBroadcast(ctx, nextPiRequestCode(), accept, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }?.let {
            builder.addAction(
                NotificationCompat.Action.Builder(0, ctx.getString(R.string.notif_callerid_accept), it)
                    .setShowsUserInterface(false)
                    .build()
            )
        }
        post(notifTagFor(networkId, "callerid:" + nick.lowercase(java.util.Locale.ROOT)), NOTIF_ID_WATCHED, builder.build())
    }

    /**
     * What marks a message as notified already: its id, the same from a push and from the
     * connection. Without one the key is the second, the nick and the words, which are the same
     * for a line someone says in two channels at once, so where it was said is part of it.
     */
    private fun notifiedKey(networkId: String, buffer: String, msgAnchor: String?): String? =
        if (msgAnchor?.startsWith("ts:") == true) "$networkId|$buffer|$msgAnchor" else msgAnchor

    /**
     * Post a highlight notification. Returns false when this message has already been notified.
     * [body] is the message without the sender, for the conversation view; [text] is the one-line
     * fallback. A channel highlight is shown as a group conversation. [vibrate], with [silent] as
     * Heidrun plays its own sound, still vibrates as its category would. [gate] is asked once the
     * message is known to be new, when it would sound or vibrate: the sound gate's answer, which
     * may post it silently and without vibrating. [ownVibration]: posted without its category's
     * vibration, as Heidrun vibrates itself (Vibrate in the background), and its sound, unless
     * [silent], played by Heidrun as Android would have.
     */
    fun notifyHighlight(networkId: String, buffer: String, text: String, playSound: Boolean, msgId: Long = -1L, displayTitle: String = buffer, from: String = "", originalText: String = "", msgAnchor: String? = null, networkName: String = "", body: String? = null, timeMs: Long = System.currentTimeMillis(), selfName: String? = null, silent: Boolean = false, word: Boolean = false, channelId: String? = null, vibrate: Boolean = false, ownVibration: Boolean = false, gate: () -> SoundGate.Verdict = { SoundGate.PLAY }): Boolean {
        // One message, one ping: a Web Push and the live connection can both surface the
        // same message, and which of them fires depends on the bouncer's configuration.
        if (!fail.terrible.dev.heidrun.data.NotifiedMessages.claim(ctx, notifiedKey(networkId, buffer, msgAnchor))) return false
        ensureChannels()
        // A channel's other messages have their own category, so their sound is set apart from mentions'.
        val channelId = channelId?.let { versioned(it) } ?: highlightChannelFor(networkName, playSound, word)
        val verdict = if (silent && !vibrate) SoundGate.PLAY else gate()
        val quiet = silent || !verdict.sound
        val buzz = vibrate && verdict.vibrate
        val loud = if (!quiet && playSound) ownStream(channelId, ownVibration) else null
        postConversation(
            channelId = channelId,
            networkId = networkId,
            buffer = buffer,
            title = displayTitle,
            from = from,
            text = text,
            body = body ?: text,
            timeMs = timeMs,
            isGroup = true,
            msgId = msgId,
            originalText = originalText,
            msgAnchor = msgAnchor,
            selfName = selfName,
            silent = quiet || loud != null || ownVibration,
        )
        if (loud != null) playOnStream(channelId, loud)
        if ((loud != null || buzz) && !ownVibration) vibrateAsCategory(channelId)
        return true
    }

    /** A script's notification, in the Scripts category, opening [buffer]. */
    fun notifyScript(networkId: String, buffer: String, text: String, silent: Boolean = false) {
        ensureChannels()
        val builder = NotificationCompat.Builder(ctx, CH_SCRIPT)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(buffer.ifBlank { ctx.getString(R.string.notif_channel_scripts) })
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setSilent(silent)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        if (buffer.isNotBlank()) openBufferPendingIntent(networkId, buffer)?.let { builder.setContentIntent(it) }
        post(nextNotifId(), builder.build())
    }

    /** Post a server/connection error notification. Opt-in per network (NetworkProfile.notifyOnErrors).
     *  Uses a dedicated low-key channel and has no inline-reply action (you can't reply to an error). */
    fun notifyError(networkId: String, buffer: String, text: String, displayTitle: String = buffer, msgAnchor: String? = null) {
        ensureChannels()
        val builder = NotificationCompat.Builder(ctx, CH_ERROR)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(displayTitle)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
        openBufferPendingIntent(networkId, buffer, msgAnchor = msgAnchor)?.let { builder.setContentIntent(it) }
        post(nextNotifId(), builder.build())
    }

    /**
     * Post a private-message notification. Returns false when this message has already been
     * notified. [vibrate], with [silent] as Heidrun plays its own sound, still vibrates as its
     * category would. [gate] and [ownVibration] are as for [notifyHighlight].
     */
    fun notifyPm(networkId: String, buffer: String, text: String, msgId: Long = -1L, displayTitle: String = buffer, from: String = "", originalText: String = "", msgAnchor: String? = null, networkName: String = "", body: String? = null, timeMs: Long = System.currentTimeMillis(), selfName: String? = null, silent: Boolean = false, vibrate: Boolean = false, ownVibration: Boolean = false, gate: () -> SoundGate.Verdict = { SoundGate.PLAY }): Boolean {
        // See notifyHighlight: the same message can arrive by push and by connection.
        if (!fail.terrible.dev.heidrun.data.NotifiedMessages.claim(ctx, notifiedKey(networkId, buffer, msgAnchor))) return false
        ensureChannels()
        val channelId = pmChannelFor(networkName)
        val verdict = if (silent && !vibrate) SoundGate.PLAY else gate()
        val quiet = silent || !verdict.sound
        val buzz = vibrate && verdict.vibrate
        val loud = if (!quiet) ownStream(channelId, ownVibration) else null
        postConversation(
            channelId = channelId,
            networkId = networkId,
            buffer = buffer,
            title = displayTitle,
            from = from,
            text = text,
            body = body ?: text,
            timeMs = timeMs,
            isGroup = false,
            msgId = msgId,
            originalText = originalText,
            msgAnchor = msgAnchor,
            selfName = selfName,
            silent = quiet || loud != null || ownVibration,
        )
        if (loud != null) playOnStream(channelId, loud)
        if ((loud != null || buzz) && !ownVibration) vibrateAsCategory(channelId)
        return true
    }

    /** A notification that is not part of a conversation, such as an invite. */
    fun notifySimple(networkId: String, buffer: String, title: String, text: String) {
        ensureChannels()
        val builder = NotificationCompat.Builder(ctx, CH_HIGHLIGHT_SILENT)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
        openBufferPendingIntent(networkId, buffer)?.let { builder.setContentIntent(it) }
        post(notifTagFor(networkId, buffer), nextNotifId(), builder.build())
    }

    /** A conversation notification as last posted. */
    private data class ConversationPost(
        val channelId: String,
        val networkId: String,
        val buffer: String,
        val title: String,
        val from: String,
        val text: String,
        val timeMs: Long,
        val isGroup: Boolean,
        val msgId: Long,
        val originalText: String,
        val msgAnchor: String?,
        val selfName: String?,
        val messages: List<PostedMessage>,
    )

    /** One message of a conversation notification, without its sender's picture. */
    private data class PostedMessage(
        val text: CharSequence?,
        val timeMs: Long,
        val sender: String?,
        val dataMimeType: String? = null,
        val dataUri: android.net.Uri? = null,
    )

    /** A conversation's icon, with a key that changes when the picture does. */
    private class ConversationIcon(val key: String, val icon: IconCompat)

    /**
     * One notification per conversation, in MessagingStyle, carrying the messages still in the
     * shade for it. With a network to open it on, it is tied to a long-lived conversation
     * shortcut, so Android lists it with conversations, allows it to be made a priority
     * conversation, and can show it as a bubble.
     */
    private fun postConversation(
        channelId: String,
        networkId: String,
        buffer: String,
        title: String,
        from: String,
        text: String,
        body: String,
        timeMs: Long,
        isGroup: Boolean,
        msgId: Long,
        originalText: String,
        msgAnchor: String?,
        selfName: String?,
        /** Post without the channel's sound or vibration, for when the app plays its own. */
        silent: Boolean = false,
    ) {
        val tag = notifTagFor(networkId, buffer)
        val missing = HashSet<String>()
        synchronized(postLock) {
            // Messages already in the shade for this conversation stay in it.
            val previous = runCatching {
                NotificationManagerCompat.from(ctx).activeNotifications
                    .firstOrNull { it.tag == tag && it.id == NOTIF_ID_CONVERSATION }
                    ?.let { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it.notification) }
            }.getOrNull()
            val messages = previous?.messages.orEmpty()
                .takeLast(MAX_CONVERSATION_MESSAGES - 1)
                .map { m ->
                    PostedMessage(m.text, m.timestamp, m.person?.name?.toString(), m.dataMimeType, m.dataUri)
                } +
                // A message with no sender would read as one of ours.
                PostedMessage(body, timeMs, from.ifBlank { title })
            show(
                ConversationPost(
                    channelId, networkId, buffer, title, from, text, timeMs, isGroup,
                    msgId, originalText, msgAnchor, selfName, messages,
                ),
                alertOnce = false,
                missing = missing,
                silent = silent,
            )
        }
        fetchAvatars(tag, missing)
    }

    /** Whether [buffer]'s conversation on [networkId] is still in the shade: not read, nor dismissed. */
    fun isShowing(networkId: String, buffer: String): Boolean {
        val tag = notifTagFor(networkId, buffer)
        synchronized(postLock) {
            if (!lastPosts.containsKey(tag)) return false
            val showing = runCatching {
                NotificationManagerCompat.from(ctx).activeNotifications
                    .any { it.tag == tag && it.id == NOTIF_ID_CONVERSATION }
            }.getOrDefault(false)
            if (!showing) lastPosts.remove(tag)
            return showing
        }
    }

    /**
     * Alert again for [buffer]'s conversation on [networkId], if it's still in the shade, as
     * the first alert sounded: with its category's sound and vibration, on Heidrun's volume
     * where that's chosen, or with none when [silent], as Heidrun plays its own, but still
     * vibrating as the category would. Returns false when it isn't in the shade, which ends the
     * repeats. [ownVibration]: without the category's vibration, as for [notifyHighlight].
     */
    fun realert(networkId: String, buffer: String, silent: Boolean = false, ownVibration: Boolean = false): Boolean {
        val tag = notifTagFor(networkId, buffer)
        val missing = HashSet<String>()
        val loud = if (!silent) backgroundStream() else null
        val channelId: String
        synchronized(postLock) {
            if (!isShowing(networkId, buffer)) return false
            val post = lastPosts[tag] ?: return false
            show(post, alertOnce = false, missing, silent = silent || loud != null || ownVibration)
            channelId = post.channelId
        }
        // Heidrun vibrating itself, the category's sound as Android would have played it.
        val stream = loud ?: AppSoundStream.NOTIFICATION.takeIf { !silent && ownVibration && soundsAsCategory(channelId) }
        if (stream != null) playOnStream(channelId, stream)
        if ((silent || loud != null) && !ownVibration) vibrateAsCategory(channelId)
        fetchAvatars(tag, missing)
        return true
    }

    /**
     * Add [text], a reply you sent from it, to [buffer]'s conversation as yours, and repost it
     * without alerting again. Returns false when it isn't showing.
     */
    fun showOwnReply(networkId: String, buffer: String, text: String): Boolean {
        val tag = notifTagFor(networkId, buffer)
        val missing = HashSet<String>()
        synchronized(postLock) {
            val post = lastPosts[tag] ?: return false
            val showing = runCatching {
                NotificationManagerCompat.from(ctx).activeNotifications
                    .any { it.tag == tag && it.id == NOTIF_ID_CONVERSATION }
            }.getOrDefault(false)
            if (!showing) {
                lastPosts.remove(tag)
                return false
            }
            // No sender: yours.
            val messages = (post.messages + PostedMessage(text, System.currentTimeMillis(), null))
                .takeLast(MAX_CONVERSATION_MESSAGES)
            val next = post.copy(messages = messages)
            show(next, alertOnce = true, missing, silent = true)
        }
        fetchAvatars(tag, missing)
        return true
    }

    /** Silently reposts every conversation still in the shade, so a changed bubble setting applies to it. */
    fun refreshConversations() {
        for (tag in lastPosts.keys.toList()) refreshConversation(tag)
    }

    /**
     * Repost [tag]'s conversation silently with the avatars fetched since, if it is still in the
     * shade. Returns false when there was nothing to repost.
     */
    private fun refreshConversation(tag: String): Boolean {
        val missing = HashSet<String>()
        synchronized(postLock) {
            val post = lastPosts[tag] ?: return false
            val showing = runCatching {
                NotificationManagerCompat.from(ctx).activeNotifications
                    .any { it.tag == tag && it.id == NOTIF_ID_CONVERSATION }
            }.getOrDefault(false)
            if (!showing) {
                lastPosts.remove(tag)
                return false
            }
            show(post, alertOnce = true, missing)
        }
        fetchAvatars(tag, missing)
        return true
    }

    /**
     * Report an inline reply to [buffer] that could not be sent: [text] says why, by default that
     * it wasn't connected, and the title says not connected only then. The conversation is
     * reposted so it stops showing the reply as sending, or removed when this process never
     * posted it.
     */
    fun notifyReplyNotSent(networkId: String, buffer: String, text: String? = null) {
        ensureChannels()
        val tag = notifTagFor(networkId, buffer)
        val mgr = NotificationManagerCompat.from(ctx)
        if (!refreshConversation(tag)) runCatching { mgr.cancel(tag, NOTIF_ID_CONVERSATION) }
        val builder = NotificationCompat.Builder(ctx, CH_HIGHLIGHT_SILENT)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(ctx.getString(if (text == null) R.string.notif_reply_not_sent_title else R.string.notif_reply_not_sent_only_title))
            .setContentText(text ?: ctx.getString(R.string.notif_reply_not_sent_text, buffer))
            .setAutoCancel(true)
        openBufferPendingIntent(networkId, buffer)?.let { builder.setContentIntent(it) }
        post(tag, nextNotifId(), builder.build())
    }

    private fun show(post: ConversationPost, alertOnce: Boolean, missing: MutableSet<String>, silent: Boolean = false) {
        val tag = notifTagFor(post.networkId, post.buffer)
        val self = Person.Builder()
            .setName(post.selfName?.takeIf { it.isNotBlank() } ?: ctx.getString(R.string.notif_self_name))
            .setKey("self")
            .build()
        val style = NotificationCompat.MessagingStyle(self)
            .setConversationTitle(if (post.isGroup) post.title else null)
            .setGroupConversation(post.isGroup)
        for (m in post.messages) {
            val sender = m.sender?.let { personFor(post.networkId, it, missing) }
            val message = NotificationCompat.MessagingStyle.Message(m.text, m.timeMs, sender)
            m.dataMimeType?.let { message.setData(it, m.dataUri) }
            style.addMessage(message)
        }

        val builder = NotificationCompat.Builder(ctx, post.channelId)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(post.title)
            .setContentText(post.text)
            .setStyle(style)
            .setWhen(post.timeMs)
            .setAutoCancel(true)
            .setOnlyAlertOnce(alertOnce)
            .setSilent(silent)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            // Dismissed on a watch, it's dismissed here too, and the other way round.
            .extend(NotificationCompat.WearableExtender().setDismissalId(tag))
        openBufferPendingIntent(post.networkId, post.buffer, post.msgId, post.msgAnchor)?.let { builder.setContentIntent(it) }
        // Without a network the reply has nowhere to go: the receiver looks the connection
        // up by id and would report the reply as undeliverable however well connected the
        // user actually is. Offering no Reply button is better than offering one that always fails.
        if (post.networkId.isNotBlank()) {
            buildReplyAction(post.networkId, post.buffer, NOTIF_ID_CONVERSATION, post.from, post.originalText, post.msgAnchor)
                ?.let { builder.addAction(it) }
            conversationActionIntent(ACTION_MARK_READ, post.networkId, post.buffer)?.let {
                builder.addAction(
                    NotificationCompat.Action.Builder(R.drawable.ic_notif_mark_read, ctx.getString(R.string.notif_mark_read), it)
                        .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
                        .setShowsUserInterface(false)
                        .build()
                )
            }
            conversationActionIntent(ACTION_MUTE_FOR, post.networkId, post.buffer)?.let {
                builder.addAction(
                    NotificationCompat.Action.Builder(R.drawable.ic_notif_mute, ctx.getString(R.string.notif_mute_hour), it)
                        .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MUTE)
                        .setShowsUserInterface(false)
                        .build()
                )
            }
            // The latest sender's face, so a channel highlight shows who it is from.
            val icon = conversationIcon(post.networkId, post.from.ifBlank { post.title }, missing)
            val person = if (post.isGroup) null else post.from.takeIf { it.isNotBlank() }?.let { personFor(post.networkId, it, missing) }
            val shortcutId = publishConversationShortcut(post.networkId, post.buffer, post.title, person, icon)
            if (shortcutId != null) {
                builder.setShortcutId(shortcutId)
                builder.setLocusId(LocusIdCompat(shortcutId))
                if (fail.terrible.dev.heidrun.push.PushNotifyPolicy.bubblesEnabled(ctx)) {
                    bubbleFor(post.networkId, post.buffer, shortcutId, icon.icon)?.let { builder.setBubbleMetadata(it) }
                }
            }
        }
        post(tag, NOTIF_ID_CONVERSATION, builder.build())
        lastPosts[tag] = post
    }

    /** Fetch the avatars [urls] in the background, reposting [tag]'s conversation as each arrives. */
    private fun fetchAvatars(tag: String, urls: Set<String>) {
        val now = System.currentTimeMillis()
        if (avatarFetches.size > 256) avatarFetches.clear()
        for (url in urls) {
            val last = avatarFetches.put("$tag\u0000$url", now)
            if (last != null && now - last < AVATAR_FETCH_GAP_MS) continue
            RemoteBitmaps.load(url) { refreshConversation(tag) }
        }
    }

    private fun personKey(networkId: String, nick: String): String =
        "$networkId::${nick.lowercase(java.util.Locale.ROOT)}"

    /** The person behind [nick] on [networkId]. */
    private fun personFor(networkId: String, nick: String, missing: MutableSet<String>): Person =
        Person.Builder()
            .setName(nick)
            .setKey(personKey(networkId, nick))
            .setImportant(importantNicks.any { it.equals(nick, ignoreCase = true) })
            .setIcon(IconCompat.createWithBitmap(avatarFor(networkId, nick, missing)))
            .build()

    /**
     * [nick]'s metadata avatar once fetched, else a lettered one. A URL not fetched yet is
     * added to [missing].
     */
    private fun avatarFor(networkId: String, nick: String, missing: MutableSet<String>): android.graphics.Bitmap {
        val url = Avatars.urlFor(networkId, nick) ?: return Avatars.letterAvatar(nick)
        val photo = RemoteBitmaps.cached(url)
        if (photo == null) {
            missing += url
            return Avatars.letterAvatar(nick)
        }
        return Avatars.circlePhoto(url, photo)
    }

    /** The conversation icon for [name]: its metadata avatar once fetched, else a lettered one. */
    private fun conversationIcon(networkId: String, name: String, missing: MutableSet<String>): ConversationIcon {
        val url = Avatars.urlFor(networkId, name)
        val photo = url?.let { RemoteBitmaps.cached(it) }
        if (url != null && photo != null) {
            return ConversationIcon("url:$url", IconCompat.createWithAdaptiveBitmap(Avatars.adaptivePhoto(url, photo)))
        }
        if (url != null) missing += url
        return ConversationIcon(
            "letter:" + name.lowercase(java.util.Locale.ROOT),
            IconCompat.createWithAdaptiveBitmap(Avatars.letterAvatar(name, adaptive = true)),
        )
    }

    /**
     * Publish the long-lived shortcut for a conversation and return its id. It is pushed again
     * when its icon changes, on Android 11 and later only, since older releases rate-limit
     * shortcut updates. Returns null when the launcher refuses a new shortcut, in which case
     * the notification is posted without one.
     */
    private fun publishConversationShortcut(
        networkId: String,
        buffer: String,
        title: String,
        person: Person?,
        icon: ConversationIcon,
    ): String? {
        val id = conversationShortcutId(networkId, buffer)
        val published = publishedShortcuts[id]
        if (published == icon.key) return id
        if (published != null && Build.VERSION.SDK_INT < 30) return id
        return runCatching {
            val intent = Intent(ctx, MainActivity::class.java).apply {
                action = ACTION_OPEN_CONVERSATION
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_NETWORK_ID, networkId)
                putExtra(EXTRA_BUFFER, buffer)
            }
            val shortcut = ShortcutInfoCompat.Builder(ctx, id)
                .setShortLabel(title)
                .setLongLabel(title)
                .setIntent(intent)
                .setLongLived(true)
                .setCategories(setOf(SHORTCUT_CATEGORY_CONVERSATION, SHORTCUT_CATEGORY_SHARE))
                .setLocusId(LocusIdCompat(id))
                .setIcon(icon.icon)
                .apply { if (person != null) setPerson(person) }
                .build()
            if (!ShortcutManagerCompat.pushDynamicShortcut(ctx, shortcut)) return if (published != null) id else null
            publishedShortcuts[id] = icon.key
            id
        }.getOrElse { if (published != null) id else null }
    }

    /** Bubble metadata opening [BubbleActivity] on the conversation, or null below Android 11. */
    private fun bubbleFor(networkId: String, buffer: String, shortcutId: String, icon: IconCompat): NotificationCompat.BubbleMetadata? {
        if (Build.VERSION.SDK_INT < 30) return null
        return runCatching {
            val intent = Intent(ctx, BubbleActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = android.net.Uri.parse("heidrun-bubble://" + android.net.Uri.encode(shortcutId))
                putExtra(EXTRA_NETWORK_ID, networkId)
                putExtra(EXTRA_BUFFER, buffer)
            }
            // A bubble's intent must be mutable.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pi = safePi { PendingIntent.getActivity(ctx, shortcutId.hashCode(), intent, flags) } ?: return null
            NotificationCompat.BubbleMetadata.Builder(pi, icon)
                .setDesiredHeight(600)
                .setAutoExpandBubble(false)
                .setSuppressNotification(false)
                .build()
        }.getOrNull()
    }

    /** Remove a closed conversation's shortcut and anything in the shade for it. */
    fun removeConversation(networkId: String, buffer: String) {
        cancelBuffer(networkId, buffer)
        val id = conversationShortcutId(networkId, buffer)
        publishedShortcuts.remove(id)
        runCatching { ShortcutManagerCompat.removeLongLivedShortcuts(ctx, listOf(id)) }
    }

    /** [silent]: posted without the category's sound, when Heidrun plays its own or Do not disturb is on. */
    /** [ownVibration], here and for the offers below: as for [notifyAlert]. */
    fun notifyFileDone(networkId: String, filename: String, where: String, silent: Boolean = false, ownVibration: Boolean = false) {
        ensureChannels()
        val builder = NotificationCompat.Builder(ctx, CH_DCC)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(ctx.getString(R.string.notif_dcc_file_done_title))
            .setContentText(ctx.getString(R.string.notif_dcc_file_done_text, filename, where))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setSilent(silent || ownVibration)
        openTransfersPendingIntent(networkId)?.let { builder.setContentIntent(it) }
        post(nextNotifId(), builder.build())
        soundWithOwnVibration(CH_DCC, silent, ownVibration)
    }

    fun notifyDccIncomingFile(networkId: String, from: String, filename: String, silent: Boolean = false, ownVibration: Boolean = false) {
        ensureChannels()
        val notifId = nextNotifId()
        val acceptIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NETWORK_ID, networkId)
            putExtra(EXTRA_ACTION, ACTION_ACCEPT_DCC)
            putExtra(EXTRA_ACTION_TOKEN, actionToken(ctx))
            putExtra(EXTRA_DCC_FROM, from)
            putExtra(EXTRA_DCC_FILENAME, filename)
            putExtra(EXTRA_NOTIF_ID, notifId)
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE
        val acceptPi = safePi { PendingIntent.getActivity(ctx, nextPiRequestCode(), acceptIntent, piFlags) }
        val builder = NotificationCompat.Builder(ctx, CH_DCC)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(ctx.getString(R.string.notif_dcc_incoming_file_title, from))
            .setContentText(filename)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setAutoCancel(true)
            .setSilent(silent || ownVibration)
        openTransfersPendingIntent(networkId)?.let { builder.setContentIntent(it) }
        if (acceptPi != null) builder.addAction(0, ctx.getString(R.string.transfers_accept), acceptPi)
        // Reject without opening the app.
        val declineIntent = Intent(ctx, NotificationReplyReceiver::class.java).apply {
            action = ACTION_DECLINE_DCC
            putExtra(EXTRA_NETWORK_ID, networkId)
            putExtra(EXTRA_DCC_FROM, from)
            putExtra(EXTRA_DCC_FILENAME, filename)
            putExtra(EXTRA_NOTIF_ID, notifId)
        }
        safePi { PendingIntent.getBroadcast(ctx, nextPiRequestCode(), declineIntent, piFlags) }?.let {
            builder.addAction(
                NotificationCompat.Action.Builder(0, ctx.getString(R.string.transfers_reject), it)
                    .setShowsUserInterface(false)
                    .build()
            )
        }
        post(notifId, builder.build())
        soundWithOwnVibration(CH_DCC, silent, ownVibration)
    }

    /** Incoming DCC chat offer; tapping opens [dccBuffer] (a buffer name such as DCCCHAT:nick). */
    fun notifyDccIncomingChat(networkId: String, from: String, dccBuffer: String? = null, silent: Boolean = false, ownVibration: Boolean = false) {
        ensureChannels()
        val contentIntent = if (dccBuffer != null)
            openBufferPendingIntent(networkId, dccBuffer)
        else
            openTransfersPendingIntent(networkId)

        val builder = NotificationCompat.Builder(ctx, CH_DCC)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(ctx.getString(R.string.notif_dcc_incoming_chat_title, from))
            .setContentText(ctx.getString(R.string.notif_dcc_incoming_chat_text))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setSilent(silent || ownVibration)
        contentIntent?.let { builder.setContentIntent(it) }
        openTransfersPendingIntent(networkId)?.let { builder.addAction(0, ctx.getString(R.string.notif_open_transfers), it) }
        post(nextNotifId(), builder.build())
        soundWithOwnVibration(CH_DCC, silent, ownVibration)
    }
}
