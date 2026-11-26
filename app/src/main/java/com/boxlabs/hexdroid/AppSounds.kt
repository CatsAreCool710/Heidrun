/*
* HexDroidIRC - An IRC Client for Android
* Copyright (C) 2026 boxlabs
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

package com.boxlabs.hexdroid

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.util.concurrent.ConcurrentHashMap

/**
 * Heydrun's sounds. Most are irssi-sound's, by Jeremiah Ticket and Storm Dragon, rendered from
 * its SoX commands; connected and disconnected are Heydrun's own. [toggle] is the setting that
 * turns the sound on or off, shared by sounds that go together, and [labelRes] names it.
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
    JOIN(R.raw.snd_join, "JOIN", R.string.setting_sound_joins),
    PART(R.raw.snd_part, "PART", R.string.setting_sound_parts),
    QUIT(R.raw.snd_quit, "QUIT", R.string.setting_sound_quits),
    CONNECTED(R.raw.snd_connected, "CONNECTION", R.string.setting_sound_connection),
    DISCONNECTED(R.raw.snd_disconnected, "CONNECTION", R.string.setting_sound_connection);

    companion object {
        /** One entry per setting, in the order Settings lists them. */
        val toggles: List<AppSound> get() = entries.distinctBy { it.toggle }
    }
}

/**
 * Plays [AppSound]s inside the app, at the notification volume. Sounds load once, in the
 * background; one asked for before it has loaded is skipped rather than played late.
 */
internal class AppSounds(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val loaded = ConcurrentHashMap.newKeySet<Int>()
    private val ids: Map<AppSound, Int>
    private val lastPlayed = ConcurrentHashMap<AppSound, Long>()

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) loaded.add(id) }
        ids = AppSound.entries.associateWith { pool.load(context.applicationContext, it.res, 1) }
    }

    /**
     * Plays [sound] at [volume] (0 to 1). Like irssi-sound's flood protection, the same sound
     * plays at most every 250 ms, so a busy channel or a netsplit doesn't become a din.
     */
    fun play(sound: AppSound, volume: Float) {
        val id = ids[sound] ?: return
        if (id !in loaded) return
        val now = System.currentTimeMillis()
        val prev = lastPlayed[sound]
        if (prev != null && now - prev < 250) return
        lastPlayed[sound] = now
        val v = volume.coerceIn(0f, 1f)
        runCatching { pool.play(id, v, v, 1, 0, 1f) }
    }

    fun release() {
        runCatching { pool.release() }
    }
}
