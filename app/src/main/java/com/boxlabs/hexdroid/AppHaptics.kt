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
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * A pulse in a vibration: how long, how strong (0 to 1, before the strength setting), and the
 * pause after it. [primitive] is the phone's own effect to use for it where it has one.
 */
private data class Pulse(val ms: Long, val level: Float, val gapAfter: Long = 0, val primitive: Int = -1)

/**
 * Plays a distinct vibration for each [AppSound], so events can be told apart by touch alone,
 * with or without the sounds. Mentions and private messages are the strongest; your own lines
 * and other people's comings and goings the lightest.
 */
internal class AppHaptics(context: Context) {
    private val appContext = context.applicationContext
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private fun patternFor(sound: AppSound): List<Pulse> {
        // The phone's own effects, from API 30; -1 where a plain pulse is right.
        val tick = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_TICK else -1
        val click = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_CLICK else -1
        val thud = if (Build.VERSION.SDK_INT >= 31) VibrationEffect.Composition.PRIMITIVE_THUD else -1
        val rise = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_QUICK_RISE else -1
        val fall = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_QUICK_FALL else -1
        return when (sound) {
            AppSound.MESSAGE -> listOf(Pulse(20, 0.6f, primitive = tick))
            AppSound.OWN_MESSAGE -> listOf(Pulse(12, 0.35f, primitive = tick))
            AppSound.ACTION -> listOf(Pulse(20, 0.6f, 70, tick), Pulse(20, 0.6f, primitive = tick))
            AppSound.OWN_ACTION -> listOf(Pulse(12, 0.35f, 70, tick), Pulse(12, 0.35f, primitive = tick))
            AppSound.NOTICE -> listOf(Pulse(40, 0.45f, primitive = thud))
            AppSound.OWN_NOTICE -> listOf(Pulse(25, 0.3f, primitive = thud))
            AppSound.PRIVATE -> listOf(Pulse(35, 0.85f, 80, click), Pulse(35, 0.85f, 80, click), Pulse(35, 0.85f, primitive = click))
            AppSound.OWN_PRIVATE -> listOf(Pulse(15, 0.4f, 70, tick), Pulse(15, 0.4f, 70, tick), Pulse(15, 0.4f, primitive = tick))
            AppSound.MENTION -> listOf(Pulse(50, 1f, 110, click), Pulse(50, 1f, primitive = click))
            AppSound.JOIN -> listOf(Pulse(30, 0.45f, primitive = rise))
            AppSound.PART -> listOf(Pulse(30, 0.45f, primitive = fall))
            AppSound.QUIT -> listOf(Pulse(70, 0.5f, primitive = thud))
            AppSound.TYPING -> listOf(Pulse(10, 0.3f, 60, tick), Pulse(10, 0.3f, primitive = tick))
            AppSound.CONNECTED -> listOf(Pulse(20, 0.5f, 90, tick), Pulse(80, 0.8f, primitive = click))
            AppSound.DISCONNECTED -> listOf(Pulse(80, 0.8f, 90, click), Pulse(20, 0.5f, primitive = tick))
        }
    }

    /** Vibrates for [sound], as [type] and at [strength]; [whenSilent] lets it through silent mode. */
    fun play(sound: AppSound, type: HapticType, strength: VibrateIntensity, whenSilent: Boolean) {
        val v = vibrator ?: return
        if (!v.hasVibrator() || Build.VERSION.SDK_INT < 26) return
        if (!whenSilent) {
            val am = appContext.getSystemService(AudioManager::class.java)
            if (am?.ringerMode == AudioManager.RINGER_MODE_SILENT) return
        }
        val scale = when (strength) {
            VibrateIntensity.LOW -> 0.45f
            VibrateIntensity.MEDIUM -> 0.75f
            VibrateIntensity.HIGH -> 1f
        }
        val pulses = patternFor(sound)
        val effect = runCatching {
            when {
                type == HapticType.EFFECTS && Build.VERSION.SDK_INT >= 30 &&
                    pulses.all { it.primitive >= 0 } &&
                    v.areAllPrimitivesSupported(*pulses.map { it.primitive }.distinct().toIntArray()) -> {
                    val c = VibrationEffect.startComposition()
                    var delay = 0
                    for (p in pulses) {
                        c.addPrimitive(p.primitive, (p.level * scale).coerceIn(0f, 1f), delay)
                        delay = p.gapAfter.toInt()
                    }
                    c.compose()
                }
                type == HapticType.ON_OFF || !v.hasAmplitudeControl() -> {
                    val timings = ArrayList<Long>().apply { add(0) }
                    pulses.forEach { p -> timings.add(p.ms); timings.add(p.gapAfter) }
                    VibrationEffect.createWaveform(timings.toLongArray(), -1)
                }
                else -> {
                    // Pulses, and haptic effects on phones without them.
                    val timings = ArrayList<Long>().apply { add(0) }
                    val amps = ArrayList<Int>().apply { add(0) }
                    pulses.forEach { p ->
                        timings.add(p.ms); amps.add((p.level * scale * 255).toInt().coerceIn(1, 255))
                        timings.add(p.gapAfter); amps.add(0)
                    }
                    VibrationEffect.createWaveform(timings.toLongArray(), amps.toIntArray(), -1)
                }
            }
        }.getOrNull() ?: return
        runCatching { v.vibrate(effect) }
    }
}
