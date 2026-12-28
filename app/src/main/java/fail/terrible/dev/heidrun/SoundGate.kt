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

import java.util.concurrent.atomic.AtomicInteger

/** What catching up on missed messages sounds like: its first message, nothing, or every message. */
enum class CatchUpSound { ONE, NONE, EVERY }

/**
 * How the [SoundGate] spaces sounds out: [soundGapMs] between message and event sounds and
 * [alertGapMs] between mentions and private messages, 0 for no gap; with [quietFloods], quiet
 * after [floodCount] mentions and private messages in [floodWindowMs], until none has come for
 * [floodLullMs]; and what [catchUp] sounds, for one more than [catchUpAgeMs] old. With
 * [importantAlways], important events aren't held back by the gap. Not [enabled], it holds
 * nothing back.
 */
data class SoundGateSettings(
    val soundGapMs: Long = 250L,
    val alertGapMs: Long = 250L,
    val quietFloods: Boolean = true,
    val floodCount: Int = 8,
    val catchUp: CatchUpSound = CatchUpSound.ONE,
    val enabled: Boolean = true,
    val catchUpAgeMs: Long = 2 * 60_000L,
    val floodWindowMs: Long = 10_000L,
    val floodLullMs: Long = 3_000L,
    val importantAlways: Boolean = true,
)

/**
 * Keeps sounds and vibrations from piling up: one gate for the connection and for pushes, so a
 * phone that comes back after missing a lot sounds once, not once for every message.
 *
 * - Message and event sounds: after one plays, others are held back for the gap.
 * - Mentions and private messages have a gap of their own, so a join can't hold one back.
 * - After [SoundGateSettings.floodCount] of them in [SoundGateSettings.floodWindowMs], the rest
 *   are quiet until none has come for [SoundGateSettings.floodLullMs].
 * - One more than [SoundGateSettings.catchUpAgeMs] old when it arrives is catching up: the first
 *   of a catch-up sounds, the rest of it, on every network, are quiet. A catch-up ends once none
 *   has come for [CATCH_UP_END_MS]. One said just now still sounds meanwhile.
 * - Important events, such as logging in or being kicked, play however soon they come, with
 *   [SoundGateSettings.importantAlways]; a message or event sound just after one waits the gap.
 * - With [SoundGateSettings.enabled] off, nothing is held back.
 *
 * Each answer is for one event's sound and vibration together, asked once. The clock is the one
 * that counts the phone's sleep and never goes back, so a clock set back can't hold sounds.
 */
class SoundGate(private val clock: () -> Long) {
    /** What it's set to; Settings fill it in. */
    @Volatile
    var settings = SoundGateSettings()

    /** Whether an event sounds and vibrates; when it doesn't, [why], for the sound notes. */
    data class Verdict(val sound: Boolean, val vibrate: Boolean, val why: String? = null)

    /** What a sound is to the gate: an alert, a mention or private message; an important event; or another. */
    enum class Kind { SOUND, ALERT, IMPORTANT }

    private var lastSoundAt: Long? = null
    private var lastAlertAt: Long? = null
    /** When each mention or private message that sounded did, in the last [SoundGateSettings.floodWindowMs]. */
    private val alertsPlayed = ArrayDeque<Long>()
    private var flooding = false
    /** When the last mention or private message came, whether it sounded or not. */
    private var lastAlertSeenAt: Long? = null
    private var lastCatchUpAt: Long? = null
    private var lastNow: Long? = null
    private val held = AtomicInteger()

    /** How many sounds and alerts it has held back, for the debug report. */
    val heldBack: Int get() = held.get()

    /** The answer for a message or event sound. With [peek], only what it would be. */
    @Synchronized
    fun sound(peek: Boolean = false): Verdict {
        val now = now()
        if (!settings.enabled) return PLAY
        val gap = settings.soundGapMs
        if (gap > 0 && lastSoundAt?.let { now - it < gap } == true) return held(TOO_SOON, peek)
        if (!peek) lastSoundAt = now
        return PLAY
    }

    /**
     * The answer for an important event's sound: it plays however soon it comes after another,
     * and the next message or event sound waits the gap after it, so it isn't played over. With
     * Always play important events off, it waits its turn as [sound] does.
     */
    @Synchronized
    fun important(peek: Boolean = false): Verdict {
        if (!settings.importantAlways) return sound(peek)
        val now = now()
        if (!settings.enabled) return PLAY
        if (!peek) lastSoundAt = now
        return PLAY
    }

    /**
     * The answer for a mention or private message, [ageMs] old when it arrived by the server's
     * word, or null when that isn't known. With [peek], only what it would be.
     */
    @Synchronized
    fun alert(ageMs: Long? = null, peek: Boolean = false): Verdict {
        val now = now()
        val s = settings
        if (!s.enabled) return PLAY
        // A flood ends with a lull: none, sounded or not, for a while. Then they count afresh.
        val lull = lastAlertSeenAt?.let { now - it >= s.floodLullMs } ?: true
        val floodEnds = flooding && lull
        val floodingNow = flooding && !lull
        if (!peek) {
            lastAlertSeenAt = now
            flooding = floodingNow
            if (floodEnds) alertsPlayed.clear()
        }
        if (ageMs != null && ageMs > s.catchUpAgeMs && s.catchUp != CatchUpSound.EVERY) {
            val first = lastCatchUpAt?.let { now - it >= CATCH_UP_END_MS } ?: true
            if (!peek) lastCatchUpAt = now
            if (!first || s.catchUp == CatchUpSound.NONE) return held(CATCHING_UP, peek)
        }
        if (s.quietFloods && floodingNow) return held(FLOOD, peek)
        val gap = s.alertGapMs
        if (gap > 0 && lastAlertAt?.let { now - it < gap } == true) return held(TOO_SOON, peek)
        if (!peek) while (alertsPlayed.isNotEmpty() && now - alertsPlayed.first() >= s.floodWindowMs) alertsPlayed.removeFirst()
        val recent = if (floodEnds) 0 else alertsPlayed.count { now - it < s.floodWindowMs }
        if (s.quietFloods && recent >= s.floodCount.coerceAtLeast(1)) {
            if (!peek) flooding = true
            return held(FLOOD, peek)
        }
        if (!peek) {
            lastAlertAt = now
            alertsPlayed.addLast(now)
        }
        return PLAY
    }

    /** The answer for [sound], by its [kind], [ageMs] old if it's an alert. Not one the gate keeps: always. */
    fun forSound(sound: AppSound, ageMs: Long? = null, peek: Boolean = false): Verdict = when (kindOf(sound)) {
        Kind.ALERT -> alert(ageMs, peek)
        Kind.SOUND -> sound(peek)
        Kind.IMPORTANT -> important(peek)
        null -> PLAY
    }

    /** Back to how it starts, as in a new process, with [settings] as they come. */
    @Synchronized
    fun reset() {
        clear()
        settings = SoundGateSettings()
        held.set(0)
    }

    private fun clear() {
        lastSoundAt = null
        lastAlertAt = null
        alertsPlayed.clear()
        flooding = false
        lastAlertSeenAt = null
        lastCatchUpAt = null
    }

    private fun now(): Long {
        val now = clock()
        // Never on a phone, whose clock here only goes forward; a test's may start again.
        if (lastNow?.let { now < it } == true) clear()
        lastNow = now
        return now
    }

    private fun held(why: String, peek: Boolean): Verdict {
        if (!peek) held.incrementAndGet()
        return Verdict(sound = false, vibrate = false, why = why)
    }

    companion object {
        /**
         * A catch-up ends when none has come for this long. Long enough to take in a bouncer's
         * playback that starts some seconds after the pushes held while the phone was off, as
         * connecting and logging in take a while; short enough that the next catch-up sounds.
         */
        const val CATCH_UP_END_MS = 30_000L

        const val TOO_SOON = "too soon after another"
        const val CATCHING_UP = "catching up"
        const val FLOOD = "a flood of alerts"

        val PLAY = Verdict(sound = true, vibrate = true)

        /**
         * The gate for the whole app, for the connection and for pushes, which may come with no
         * view model running. On the clock that counts sleep and never goes back.
         */
        val shared = SoundGate { android.os.SystemClock.elapsedRealtime() }

        /**
         * Important events, which Time between sounds doesn't hold back: logged in or not, encryption
         * on and off, a file transfer done or failed, being kicked or banned, a channel that won't
         * let you join, a connection that failed and a message not sent.
         */
        val IMPORTANT: Set<AppSound> = setOf(
            AppSound.IDENTIFIED, AppSound.IDENTIFY_FAILED, AppSound.ENCRYPTED, AppSound.UNENCRYPTED,
            AppSound.DCC_DONE, AppSound.DCC_FAILED, AppSound.KICKED, AppSound.BANNED, AppSound.LOCKED,
            AppSound.CONNECT_FAILED, AppSound.SEND_FAILED,
        )

        /**
         * What [sound] is to the gate, or null for one it leaves alone: your own messages' sounds,
         * which answer what you did, and connected and disconnected, which say each network's state.
         */
        fun kindOf(sound: AppSound): Kind? = when (sound) {
            AppSound.MENTION, AppSound.HIGHLIGHT_WORD, AppSound.PRIVATE, AppSound.REMINDER -> Kind.ALERT
            in IMPORTANT -> Kind.IMPORTANT
            AppSound.OWN_MESSAGE, AppSound.OWN_ACTION, AppSound.OWN_NOTICE, AppSound.OWN_PRIVATE,
            AppSound.OWN_KICK, AppSound.OWN_REACTION, AppSound.CONNECTED, AppSound.DISCONNECTED,
            AppSound.BUFFER_OPENED, AppSound.BUFFER_CLOSED, AppSound.SWITCHED, AppSound.COPIED, AppSound.EDGE,
            AppSound.COMMAND_FAILED, AppSound.UPLOAD_DONE,
            // Someone reacting to your message is news, as a message to you is, and has its own
            // switch and notification category.
            AppSound.REACTED -> null
            else -> Kind.SOUND
        }
    }
}
