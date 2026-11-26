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
import android.speech.tts.TextToSpeech
import java.util.concurrent.atomic.AtomicInteger

/**
 * Reads lines aloud with Android's text-to-speech engine, in order, at the accessibility
 * volume, for those who choose it over screen reader announcements. The engine starts on first
 * use; lines that come before it's ready wait for it.
 */
internal class TtsSpeaker(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val waiting = ArrayList<String>()
    private val ids = AtomicInteger()

    @Synchronized
    fun speak(text: String) {
        if (text.isBlank()) return
        if (ready) {
            say(text)
            return
        }
        if (waiting.size < 20) waiting.add(text)
        if (tts == null) {
            tts = TextToSpeech(context.applicationContext) { status -> onInit(status) }
        }
    }

    @Synchronized
    private fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            waiting.clear()
            return
        }
        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        ready = true
        waiting.forEach { say(it) }
        waiting.clear()
    }

    private fun say(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "line" + ids.incrementAndGet())
    }

    @Synchronized
    fun shutdown() {
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
        waiting.clear()
    }
}
