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

import android.annotation.SuppressLint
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
internal data class Pulse(val ms: Long, val level: Float, val gapAfter: Long = 0, val primitive: Int = -1)

/**
 * The phone's own effects, from API 30 (thud, spin and low tick from 31); -1 where a plain pulse
 * is right instead.
 */
/** The shortest pulse and pause a buzzing motor makes felt, for On and off. */
private const val ON_OFF_MIN_PULSE_MS = 40L
private const val ON_OFF_MIN_GAP_MS = 60L
/** The shortest pause between Pulses, as Android's haptics guidance gives it. */
private const val PULSES_MIN_GAP_MS = 50L

internal class HapticPrimitives {
    val click = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_CLICK else -1
    val tick = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_TICK else -1
    val thud = if (Build.VERSION.SDK_INT >= 31) VibrationEffect.Composition.PRIMITIVE_THUD else -1
    val spin = if (Build.VERSION.SDK_INT >= 31) VibrationEffect.Composition.PRIMITIVE_SPIN else -1
    val rise = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_QUICK_RISE else -1
    val slowRise = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_SLOW_RISE else -1
    val fall = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_QUICK_FALL else -1
    val lowTick = if (Build.VERSION.SDK_INT >= 31) VibrationEffect.Composition.PRIMITIVE_LOW_TICK else -1
}

/**
 * Plays a distinct vibration for each [AppSound], so events can be told apart by touch alone,
 * with or without the sounds.
 *
 * Built to be felt over a screen reader: TalkBack taps with ticks and clicks on every move, so
 * these use the textures it doesn't (thud, spin, rise and fall), at the three levels Android's
 * guidance suggests (0.5, 0.7, 1.0, each at least 1.4 times the last) rather than faint ones.
 * Mentions and private messages are the strongest and longest; frequent events are short.
 * The patterns are in HapticPatterns.kt, written from each sound's notes by
 * tools/sounds/render_heidrun_sounds.py, so a vibration follows its sound.
 */
internal class AppHaptics(context: Context) {
    private val appContext = context.applicationContext
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private fun patternFor(sound: AppSound): List<Pulse> = hapticPattern(sound, HapticPrimitives())

    /** Vibrates for [sound], as [type] and at [strength]; [whenSilent] lets it through silent mode. */
    @SuppressLint("WrongConstant") // Pulse.primitive holds VibrationEffect.Composition constants
    fun play(sound: AppSound, type: HapticType, strength: VibrateIntensity, whenSilent: Boolean) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val am = appContext.getSystemService(AudioManager::class.java)
        val silent = am?.ringerMode == AudioManager.RINGER_MODE_SILENT
        if (silent && !whenSilent) return
        // Strength moves every pattern down a step at a time, keeping their differences.
        val scale = when (strength) {
            VibrateIntensity.LOW -> 0.7f
            VibrateIntensity.MEDIUM -> 0.85f
            VibrateIntensity.HIGH -> 1f
        }
        val pulses = patternFor(sound)
        val effect = runCatching {
            when {
                // Android 11 brought composed effects; below it every primitive is -1 anyway.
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
                    // A motor that can only buzz rings on after it stops, so a short pulse or
                    // pause is lost: each pulse at least 40 ms and each pause 60, longer than
                    // the 20 to 50 ms Android's guidance says a motor rings on for.
                    val timings = ArrayList<Long>().apply { add(0) }
                    pulses.forEachIndexed { i, p ->
                        timings.add(maxOf(p.ms, ON_OFF_MIN_PULSE_MS))
                        timings.add(if (i == pulses.lastIndex) 0 else maxOf(p.gapAfter, ON_OFF_MIN_GAP_MS))
                    }
                    VibrationEffect.createWaveform(timings.toLongArray(), -1)
                }
                else -> {
                    // Pulses, and haptic effects on phones without them.
                    val timings = ArrayList<Long>().apply { add(0) }
                    val amps = ArrayList<Int>().apply { add(0) }
                    // Pauses of 50 ms or more between pulses, as Android's guidance asks, so they're felt apart.
                    pulses.forEachIndexed { i, p ->
                        timings.add(p.ms); amps.add((p.level * scale * 255).toInt().coerceIn(1, 255))
                        timings.add(if (i == pulses.lastIndex) 0 else maxOf(p.gapAfter, PULSES_MIN_GAP_MS)); amps.add(0)
                    }
                    VibrationEffect.createWaveform(timings.toLongArray(), amps.toIntArray(), -1)
                }
            }
        }.getOrNull() ?: return
        // Named as notification vibrations, so the phone's notification vibration strength
        // applies; as alarm ones when the phone is silent and they're asked to come through.
        runCatching {
            vibrationStarted?.invoke(sound.name)
            if (Build.VERSION.SDK_INT >= 33) {
                val usage = if (silent) android.os.VibrationAttributes.USAGE_ALARM else android.os.VibrationAttributes.USAGE_NOTIFICATION
                v.vibrate(effect, android.os.VibrationAttributes.Builder().setUsage(usage).build())
            } else {
                val usage = if (silent) android.media.AudioAttributes.USAGE_ALARM else android.media.AudioAttributes.USAGE_NOTIFICATION_EVENT
                @Suppress("DEPRECATION")
                v.vibrate(effect, android.media.AudioAttributes.Builder().setUsage(usage).build())
            }
        }
    }
}
