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

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.annotation.VisibleForTesting
import java.util.concurrent.ConcurrentHashMap

/**
 * Heidrun's sounds. Most are irssi-sound's, by Jeremiah Ticket and Storm Dragon, rendered from
 * its SoX commands; the rest are Heidrun's own, made in its style by
 * tools/sounds/render_heidrun_sounds.py. [toggle] is the setting that turns the
 * sound on or off, shared by sounds that go together, and [labelRes] names it.
 */
enum class AppSound(val res: Int, val toggle: String, val labelRes: Int) {
    MESSAGE(R.raw.snd_message, "MESSAGE", R.string.setting_sound_messages),
    OWN_MESSAGE(R.raw.snd_own_message, "OWN_MESSAGE", R.string.setting_sound_sent),
    ACTION(R.raw.snd_action, "ACTION", R.string.setting_sound_actions),
    OWN_ACTION(R.raw.snd_own_action, "OWN_ACTION", R.string.setting_sound_own_actions),
    NOTICE(R.raw.snd_notice, "NOTICE", R.string.setting_sound_notices),
    OWN_NOTICE(R.raw.snd_own_notice, "OWN_NOTICE", R.string.setting_sound_own_notices),
    PRIVATE(R.raw.snd_private, "PRIVATE", R.string.setting_sound_private),
    OWN_PRIVATE(R.raw.snd_own_private, "OWN_PRIVATE", R.string.setting_sound_own_private),
    MENTION(R.raw.snd_mention, "MENTION", R.string.setting_sound_mentions),
    // A highlight word: Heidrun's own relative of irssi-sound's hilight, which is kept for your nick.
    // A highlight, in IRC, is your nick, so a theme's highlight sound is a mention's, and this is
    // highlight_word. Its file keeps its name, as notification categories made with it link to it.
    HIGHLIGHT_WORD(R.raw.snd_highlight, "HIGHLIGHT_WORD", R.string.setting_sound_highlight_words),
    JOIN(R.raw.snd_join, "JOIN", R.string.setting_sound_joins),
    PART(R.raw.snd_part, "PART", R.string.setting_sound_parts),
    // Someone else kicked, and you kicking someone; being kicked yourself is KICKED.
    KICK(R.raw.snd_kick, "KICK", R.string.setting_sound_kick),
    OWN_KICK(R.raw.snd_own_kick, "OWN_KICK", R.string.setting_sound_own_kick),
    QUIT(R.raw.snd_quit, "QUIT", R.string.setting_sound_quits),
    TYPING(R.raw.snd_typing, "TYPING", R.string.setting_sound_typing),
    NOTIFY_ONLINE(R.raw.snd_notify_online, "NOTIFY_ONLINE", R.string.setting_sound_notify_online),
    NOTIFY_OFFLINE(R.raw.snd_notify_offline, "NOTIFY_OFFLINE", R.string.setting_sound_notify_offline),
    INVITE(R.raw.snd_invite, "INVITE", R.string.setting_sound_invite),
    KICKED(R.raw.snd_kicked, "KICKED", R.string.setting_sound_kicked),
    DCC_OFFER(R.raw.snd_dcc_offer, "DCC_OFFER", R.string.setting_sound_dcc_offer),
    REACTED(R.raw.snd_reacted, "REACTED", R.string.setting_sound_reacted),
    OWN_REACTION(R.raw.snd_own_reaction, "OWN_REACTION", R.string.setting_sound_own_reaction),
    NICK(R.raw.snd_nick, "NICK", R.string.setting_sound_nick),
    TOPIC(R.raw.snd_topic, "TOPIC", R.string.setting_sound_topic),
    CONNECTED(R.raw.snd_connected, "CONNECTED", R.string.setting_sound_connected),
    DISCONNECTED(R.raw.snd_disconnected, "DISCONNECTED", R.string.setting_sound_disconnected),
    // Your status in a channel, joining refused, the network, services.
    OP(R.raw.snd_op, "OP", R.string.setting_sound_op),
    DEOP(R.raw.snd_deop, "DEOP", R.string.setting_sound_deop),
    VOICE(R.raw.snd_voice, "VOICE", R.string.setting_sound_voice),
    DEVOICE(R.raw.snd_devoice, "DEVOICE", R.string.setting_sound_devoice),
    BANNED(R.raw.snd_banned, "BANNED", R.string.setting_sound_banned),
    LOCKED(R.raw.snd_locked, "LOCKED", R.string.setting_sound_locked),
    NETSPLIT(R.raw.snd_netsplit, "NETSPLIT", R.string.setting_sound_netsplit),
    KNOCK(R.raw.snd_knock, "KNOCK", R.string.setting_sound_knock),
    IDENTIFY(R.raw.snd_identify, "IDENTIFY", R.string.setting_sound_identify),
    IDENTIFIED(R.raw.snd_identified, "IDENTIFIED", R.string.setting_sound_identified),
    IDENTIFY_FAILED(R.raw.snd_identify_failed, "IDENTIFY_FAILED", R.string.setting_sound_identify_failed),
    MEMO(R.raw.snd_memo, "MEMO", R.string.setting_sound_memo),
    // An operator's server notices: people connecting and leaving, trouble, and the rest.
    SNOTE_CONNECT(R.raw.snd_snote_connect, "SNOTE_CONNECT", R.string.setting_sound_snote_connect),
    SNOTE_EXIT(R.raw.snd_snote_exit, "SNOTE_EXIT", R.string.setting_sound_snote_exit),
    SNOTE_ALERT(R.raw.snd_snote_alert, "SNOTE_ALERT", R.string.setting_sound_snote_alert),
    SNOTE(R.raw.snd_snote, "SNOTE", R.string.setting_sound_snote),
    // Added since 1.9.7, off until switched on, as OFF_AT_FIRST says.
    WALLOPS(R.raw.snd_wallops, "WALLOPS", R.string.setting_sound_wallops),
    CONNECT_FAILED(R.raw.snd_connect_failed, "CONNECT_FAILED", R.string.setting_sound_connect_failed),
    SEND_FAILED(R.raw.snd_send_failed, "SEND_FAILED", R.string.setting_sound_send_failed),
    AWAY(R.raw.snd_away, "AWAY", R.string.setting_sound_away),
    // Someone going away and coming back, as its line shows, and you; AWAY is someone you write to.
    GONE_AWAY(R.raw.snd_gone_away, "GONE_AWAY", R.string.setting_sound_gone_away),
    BACK(R.raw.snd_back, "BACK", R.string.setting_sound_back),
    OWN_AWAY(R.raw.snd_own_away, "OWN_AWAY", R.string.setting_sound_own_away),
    OWN_BACK(R.raw.snd_own_back, "OWN_BACK", R.string.setting_sound_own_back),
    // What you do to others and to channels; VOICE and OP and the like are what's done to you.
    OWN_VOICE(R.raw.snd_own_voice, "OWN_VOICE", R.string.setting_sound_own_voice),
    OWN_DEVOICE(R.raw.snd_own_devoice, "OWN_DEVOICE", R.string.setting_sound_own_devoice),
    OWN_OP(R.raw.snd_own_op, "OWN_OP", R.string.setting_sound_own_op),
    OWN_DEOP(R.raw.snd_own_deop, "OWN_DEOP", R.string.setting_sound_own_deop),
    OWN_BAN(R.raw.snd_own_ban, "OWN_BAN", R.string.setting_sound_own_ban),
    OWN_UNBAN(R.raw.snd_own_unban, "OWN_UNBAN", R.string.setting_sound_own_unban),
    OWN_TOPIC(R.raw.snd_own_topic, "OWN_TOPIC", R.string.setting_sound_own_topic),
    OWN_INVITE(R.raw.snd_own_invite, "OWN_INVITE", R.string.setting_sound_own_invite),
    OWN_NICK(R.raw.snd_own_nick, "OWN_NICK", R.string.setting_sound_own_nick),
    CTCP(R.raw.snd_ctcp, "CTCP", R.string.setting_sound_ctcp),
    DCC_DONE(R.raw.snd_dcc_done, "DCC_DONE", R.string.setting_sound_dcc_done),
    DCC_FAILED(R.raw.snd_dcc_failed, "DCC_FAILED", R.string.setting_sound_dcc_failed),
    ENCRYPTED(R.raw.snd_encrypted, "ENCRYPTED", R.string.setting_sound_encrypted),
    UNENCRYPTED(R.raw.snd_unencrypted, "UNENCRYPTED", R.string.setting_sound_unencrypted),
    LAG_HIGH(R.raw.snd_lag_high, "LAG_HIGH", R.string.setting_sound_lag_high),
    LAG_OK(R.raw.snd_lag_ok, "LAG_OK", R.string.setting_sound_lag_ok),
    // Getting around Heidrun, and what you do there.
    BUFFER_OPENED(R.raw.snd_buffer_opened, "BUFFER_OPENED", R.string.setting_sound_buffer_opened),
    BUFFER_CLOSED(R.raw.snd_buffer_closed, "BUFFER_CLOSED", R.string.setting_sound_buffer_closed),
    SWITCHED(R.raw.snd_switched, "SWITCHED", R.string.setting_sound_switched),
    COPIED(R.raw.snd_copied, "COPIED", R.string.setting_sound_copied),
    EDGE(R.raw.snd_edge, "EDGE", R.string.setting_sound_edge),
    COMMAND_FAILED(R.raw.snd_command_failed, "COMMAND_FAILED", R.string.setting_sound_command_failed),
    // Your own join and part, in place of JOIN and PART with these on.
    OWN_JOIN(R.raw.snd_own_join, "OWN_JOIN", R.string.setting_sound_own_join),
    OWN_PART(R.raw.snd_own_part, "OWN_PART", R.string.setting_sound_own_part),
    UPLOAD_DONE(R.raw.snd_upload_done, "UPLOAD_DONE", R.string.setting_sound_upload_done),
    // A repeat alert, in place of the mention's or private message's own sound with this on.
    REMINDER(R.raw.snd_reminder, "REMINDER", R.string.setting_sound_reminder);

    companion object {
        /** One entry per setting, in the order Settings lists them. */
        val toggles: List<AppSound> get() = entries.distinctBy { it.toggle }

        /**
         * Sounds added since 1.9.7, by [toggle]: off to start with, and off for settings saved before
         * they were added too, so an update doesn't start a new sound playing.
         */
        val OFF_AT_FIRST: Set<String> = setOf("WALLOPS", "CONNECT_FAILED", "SEND_FAILED", "AWAY", "GONE_AWAY", "BACK", "OWN_AWAY", "OWN_BACK", "OWN_VOICE", "OWN_DEVOICE", "OWN_OP", "OWN_DEOP", "OWN_BAN", "OWN_UNBAN", "OWN_TOPIC", "OWN_INVITE", "OWN_NICK", "CTCP", "DCC_DONE", "DCC_FAILED", "ENCRYPTED", "UNENCRYPTED", "LAG_HIGH", "LAG_OK", "BUFFER_OPENED", "BUFFER_CLOSED", "SWITCHED", "COPIED", "EDGE", "COMMAND_FAILED", "OWN_JOIN", "OWN_PART", "UPLOAD_DONE", "REMINDER")
    }
}

/**
 * Plays [AppSound]s inside the app, on the [AppSoundStream] chosen.
 * The sounds are all normalised to the same loudness (-12 dBFS RMS, peaks at most -1 dBFS). Sounds load once, in the
 * background; one asked for before it has loaded plays when it does, if that's within [LATE_MS], and is skipped
 * rather than played later than that.
 */
internal class AppSounds(context: Context, stream: AppSoundStream) {
    /** Visible to tests, which hear what was played through it. */
    @VisibleForTesting
    internal val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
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
        )
        .build()
    private val appContext = context.applicationContext
    private val loaded = ConcurrentHashMap.newKeySet<Int>()

    /** How many of its sounds have loaded, "31 of 32", for the debug report. */
    fun loadedSummary(): String = "${loaded.size} of ${ids.size + custom.size}"
    private val ids: Map<AppSound, Int>
    private val lastPlayed = ConcurrentHashMap<AppSound, Long>()
    /** Sounds the user chose instead, loaded from their URIs. */
    private val custom = ConcurrentHashMap<AppSound, Int>()
    private var appliedCustom: Map<String, String> = emptyMap()
    /** A preview asked for before its sound had loaded, played when it does. */
    @Volatile private var pendingPreview: Pair<Int, Float>? = null
    /**
     * Sounds asked for before they had loaded, by sound id: the volume, and when. The player is
     * made as settings are read, so this is mostly a sound wanted in the moments after.
     */
    private val pendingPlays = ConcurrentHashMap<Int, Pair<Float, Long>>()

    init {
        pool.setOnLoadCompleteListener { p, id, status ->
            if (status != 0) return@setOnLoadCompleteListener
            loaded.add(id)
            pendingPreview?.takeIf { it.first == id }?.let { (_, v) ->
                pendingPreview = null
                p.play(id, v, v, 1, 0, 1f)
            }
            pendingPlays.remove(id)?.let { (v, at) ->
                if (monotonicMs() - at <= LATE_MS) p.play(id, v, v, 1, 0, 1f)
            }
        }
        ids = AppSound.entries.associateWith { pool.load(appContext, it.res, 1) }
    }

    /**
     * Loads the user's chosen sounds, from [chosen] by [AppSound.toggle], in place of Heidrun's.
     * A sound that can't be opened, such as a file since deleted, falls back to Heidrun's.
     */
    @Synchronized
    fun applyCustom(chosen: Map<String, String>) {
        if (chosen == appliedCustom) return
        appliedCustom = chosen
        custom.values.toSet().forEach { runCatching { pool.unload(it) }; loaded.remove(it) }
        custom.clear()
        val byUri = HashMap<String, Int>()
        for (sound in AppSound.entries) {
            val uri = chosen[sound.toggle] ?: continue
            val id = byUri[uri] ?: runCatching {
                appContext.contentResolver.openAssetFileDescriptor(android.net.Uri.parse(uri), "r")?.use { afd ->
                    pool.load(afd, 1)
                }
            }.getOrNull()?.takeIf { it > 0 } ?: continue
            byUri[uri] = id
            custom[sound] = id
        }
    }

    private fun idFor(sound: AppSound): Int? = custom[sound] ?: ids[sound]

    /** Plays [sound] now, for a preview in Settings, waiting for it to load if need be. */
    fun preview(sound: AppSound, volume: Float) {
        val id = idFor(sound) ?: return
        val v = volume.coerceIn(0f, 1f)
        if (id in loaded) runCatching { pool.play(id, v, v, 1, 0, 1f) }
        else pendingPreview = id to v
    }

    /**
     * Plays [sound] at [volume] (0 to 1). To protect against floods, the same sound
     * plays at most every 250 ms, so a busy channel or a netsplit doesn't become a din.
     */
    fun play(sound: AppSound, volume: Float) {
        val id = idFor(sound) ?: return
        // Not the phone's clock: set back, it kept this sound quiet until it caught up.
        val now = monotonicMs()
        val prev = lastPlayed[sound]
        if (prev != null && now - prev < 250) return
        lastPlayed[sound] = now
        val v = volume.coerceIn(0f, 1f)
        if (id !in loaded) {
            pendingPlays[id] = v to now
            // It may have loaded in between; then nothing else will play it.
            if (id !in loaded || pendingPlays.remove(id) == null) return
        }
        runCatching { pool.play(id, v, v, 1, 0, 1f) }
    }

    fun release() {
        runCatching { pool.release() }
    }

    private companion object {
        /** How late a sound that was still loading may play: after this it no longer fits what happened. */
        const val LATE_MS = 2_000L
    }
}
