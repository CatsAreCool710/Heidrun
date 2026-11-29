/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun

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
private data class Pulse(val ms: Long, val level: Float, val gapAfter: Long = 0, val primitive: Int = -1)

/**
 * Plays a distinct vibration for each [AppSound], so events can be told apart by touch alone,
 * with or without the sounds.
 *
 * Built to be felt over a screen reader: TalkBack taps with ticks and clicks on every move, so
 * these use the textures it doesn't (thud, spin, rise and fall), at the three levels Android's
 * guidance suggests (0.5, 0.7, 1.0, each at least 1.4 times the last) rather than faint ones.
 * Mentions and private messages are the strongest and longest; frequent events are short.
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
        // The phone's own effects, from API 30 (thud and low tick from 31); -1 where a plain
        // pulse is right. Each pulse's gap is the pause before the next.
        val tick = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_TICK else -1
        val click = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_CLICK else -1
        val thud = if (Build.VERSION.SDK_INT >= 31) VibrationEffect.Composition.PRIMITIVE_THUD else -1
        val spin = if (Build.VERSION.SDK_INT >= 31) VibrationEffect.Composition.PRIMITIVE_SPIN else -1
        val rise = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_QUICK_RISE else -1
        val slowRise = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_SLOW_RISE else -1
        val fall = if (Build.VERSION.SDK_INT >= 30) VibrationEffect.Composition.PRIMITIVE_QUICK_FALL else -1
        val lowTick = if (Build.VERSION.SDK_INT >= 31) VibrationEffect.Composition.PRIMITIVE_LOW_TICK else -1
        return when (sound) {
            // A knock: a quick swell into a click. Frequent, so short.
            AppSound.MESSAGE -> listOf(Pulse(40, 0.5f, 0, rise), Pulse(30, 1f, primitive = click))
            // Yours go out: a falling sweep.
            AppSound.OWN_MESSAGE -> listOf(Pulse(40, 0.7f, primitive = fall))
            // Actions swirl.
            AppSound.ACTION -> listOf(Pulse(60, 0.7f, 0, spin), Pulse(30, 1f, primitive = click))
            AppSound.OWN_ACTION -> listOf(Pulse(60, 0.5f, primitive = spin))
            // Notices are a dull thud.
            AppSound.NOTICE -> listOf(Pulse(80, 0.7f, primitive = thud))
            AppSound.OWN_NOTICE -> listOf(Pulse(60, 0.5f, primitive = thud))
            // A private message: a swirl, then two firm knocks.
            AppSound.PRIVATE -> listOf(Pulse(60, 0.7f, 60, spin), Pulse(40, 1f, 90, click), Pulse(40, 1f, primitive = click))
            AppSound.OWN_PRIVATE -> listOf(Pulse(40, 0.7f, 60, fall), Pulse(30, 0.7f, primitive = click))
            // A mention: two full knocks and a thud, the strongest.
            AppSound.MENTION -> listOf(Pulse(50, 1f, 100, click), Pulse(50, 1f, 100, click), Pulse(90, 1f, primitive = thud))
            // A highlight word: the same two knocks, ending in a rise rather than a thud.
            AppSound.HIGHLIGHT -> listOf(Pulse(50, 1f, 100, click), Pulse(50, 1f, 100, click), Pulse(60, 1f, primitive = rise))
            // Built on the thud, the heaviest effect, as clicks are too brief to feel here.
            // A join lands with a thud and settles; a part (or kick) builds up and thuds out
            // the door; a quit, which leaves the whole network, falls between two thuds.
            AppSound.JOIN -> listOf(Pulse(100, 1f, 0, thud), Pulse(50, 1f, primitive = fall))
            AppSound.PART -> listOf(Pulse(50, 1f, 0, rise), Pulse(100, 1f, primitive = thud))
            AppSound.QUIT -> listOf(Pulse(100, 1f, 0, thud), Pulse(50, 1f, 60, fall), Pulse(100, 1f, primitive = thud))
            // Someone on your notify list: two rises coming online, two falls going offline.
            AppSound.NOTIFY_ONLINE -> listOf(Pulse(50, 1f, 80, rise), Pulse(50, 1f, primitive = rise))
            AppSound.NOTIFY_OFFLINE -> listOf(Pulse(50, 1f, 80, fall), Pulse(50, 1f, primitive = fall))
            // An invite beckons: two swirls and a knock.
            AppSound.INVITE -> listOf(Pulse(60, 1f, 60, spin), Pulse(60, 1f, 60, spin), Pulse(40, 1f, primitive = click))
            // Kicked yourself: three heavy thuds, the most insistent.
            AppSound.KICKED -> listOf(Pulse(100, 1f, 80, thud), Pulse(100, 1f, 80, thud), Pulse(100, 1f, primitive = thud))
            // Someone reacting to yours: a knock, then a quick rise, as the sound's rising pair.
            AppSound.REACTED -> listOf(Pulse(40, 0.8f, 60, click), Pulse(50, 1f, primitive = rise))
            // Your own reaction: one light knock.
            AppSound.OWN_REACTION -> listOf(Pulse(30, 0.6f, primitive = click))
            // A file or chat offer: a knock, a swirl, a knock.
            AppSound.DCC_OFFER -> listOf(Pulse(40, 1f, 80, click), Pulse(60, 0.7f, 80, spin), Pulse(40, 1f, primitive = click))
            // Frequent, so light: a nick change swirls, a topic change swells.
            AppSound.NICK -> listOf(Pulse(60, 0.5f, primitive = spin))
            AppSound.TOPIC -> listOf(Pulse(120, 0.5f, primitive = slowRise))
            // Someone typing: a light patter.
            AppSound.TYPING -> listOf(Pulse(15, 1f, 70, lowTick), Pulse(15, 1f, primitive = lowTick))
            // Connecting swells up and lands; disconnecting drops away.
            AppSound.CONNECTED -> listOf(Pulse(120, 0.7f, 0, slowRise), Pulse(40, 1f, primitive = click))
            AppSound.DISCONNECTED -> listOf(Pulse(60, 1f, 40, fall), Pulse(100, 1f, primitive = thud))
            // Your status: rising when given, falling when taken.
            AppSound.OP -> listOf(Pulse(50, 1f, 60, rise), Pulse(40, 1f, primitive = click))
            AppSound.DEOP -> listOf(Pulse(50, 1f, 60, fall), Pulse(40, 1f, primitive = click))
            AppSound.VOICE -> listOf(Pulse(50, 0.7f, primitive = rise))
            AppSound.DEVOICE -> listOf(Pulse(50, 0.7f, primitive = fall))
            // Turned away at the door: heavy thuds.
            AppSound.BANNED -> listOf(Pulse(100, 1f, 80, thud), Pulse(100, 1f, primitive = thud))
            AppSound.LOCKED -> listOf(Pulse(100, 1f, 60, thud), Pulse(40, 1f, primitive = click))
            // Servers splitting apart: two quick falls.
            AppSound.NETSPLIT -> listOf(Pulse(50, 1f, 60, fall), Pulse(50, 1f, primitive = fall))
            // A knock, as it sounds: three knocks.
            AppSound.KNOCK -> listOf(Pulse(30, 1f, 80, click), Pulse(30, 1f, 80, click), Pulse(30, 1f, primitive = click))
            // Your account: asked, a swirl; logged in, a rise and a click; refused, two thuds.
            AppSound.IDENTIFY -> listOf(Pulse(60, 0.7f, primitive = spin))
            AppSound.IDENTIFIED -> listOf(Pulse(60, 1f, 40, rise), Pulse(40, 1f, primitive = click))
            AppSound.IDENTIFY_FAILED -> listOf(Pulse(80, 1f, 80, thud), Pulse(80, 1f, primitive = thud))
            // A memo: a knock and a swirl.
            AppSound.MEMO -> listOf(Pulse(40, 1f, 60, click), Pulse(60, 0.7f, primitive = spin))
        }
    }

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
        // Named as notification vibrations, so the phone's notification vibration strength
        // applies; as alarm ones when the phone is silent and they're asked to come through.
        runCatching {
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
