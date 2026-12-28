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

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Plays [sound], and its vibration, as far as the app's sounds and vibrations and that kind of
 * event are on, while the app is in the foreground: in the background, notifications do it.
 */
/**
 * Whether Heidrun's own sounds play while it isn't on screen: Play sounds in the background is on,
 * Keep the connection alive is running (Android 17 lets an app in the background play sound only
 * from a foreground service), and Android's Do Not Disturb isn't on.
 */
internal fun IrcViewModel.backgroundSoundsOn(): Boolean = backgroundSoundsOffWhy() == null

/**
 * Whether Heidrun plays [sound] itself now, while it isn't open: Play sounds in the background
 * on, and the sound's own switch. An alert for the same event is then posted without a sound,
 * so one event doesn't sound twice.
 */
internal fun IrcViewModel.playsInBackground(sound: AppSound): Boolean {
    val s = _state.value.settings
    return !AppVisibility.isForeground && backgroundSoundsOn() && s.appSoundsEnabled && sound.toggle !in s.appSoundsOff
}

/**
 * Whether a notification for what [sound] plays for, from [from], is posted without a sound of
 * its own: Heidrun's sound for it plays, here or in the background, or Do not disturb holds it.
 */
internal fun IrcViewModel.notifiesSilently(sound: AppSound, from: String?): Boolean {
    val s = _state.value.settings
    if (dndHoldsSound(sound, from)) return true
    return if (AppVisibility.isForeground) s.appSoundsEnabled && sound.toggle !in s.appSoundsOff else playsInBackground(sound)
}

/**
 * Why Heidrun's own sounds don't play in the background now, for the sound report, or null when
 * they do: one of the settings, the keep-alive service not running, or Android's Do Not Disturb,
 * or a mode such as Sleep or Driving, with the filter Android reports.
 */
internal fun IrcViewModel.backgroundSoundsOffWhy(): String? {
    if (!_state.value.settings.appSoundsInBackground) return "Play sounds in the background is off"
    return backgroundAlertsOffWhy()
}

/** Why Heidrun doesn't vibrate in the background now, as [backgroundSoundsOffWhy] says for its sounds. */
internal fun IrcViewModel.backgroundVibrationOffWhy(): String? {
    if (!_state.value.settings.sounds.vibrateInBackground) return "Vibrate in the background is off"
    return backgroundAlertsOffWhy()
}

/**
 * Whether Heidrun gives [sound]'s vibration itself now, while it isn't open: Vibrate in the
 * background on, and the event's own vibration in In-app vibration, or for an [alert], a mention
 * or private message, Vibrate for mentions and private messages with In-app vibration off, as
 * [playAlertSound] has it. Its notification is then posted without vibrating, and Vibrate for
 * mentions and private messages left out, so one event isn't felt twice.
 */
internal fun IrcViewModel.vibratesInBackground(sound: AppSound, alert: Boolean = false): Boolean {
    if (AppVisibility.isForeground || backgroundVibrationOffWhy() != null) return false
    val s = _state.value.settings
    return if (s.appHapticsEnabled) sound.toggle !in s.appHapticsOff else alert && s.vibrateOnHighlight
}

/**
 * What keeps both Heidrun's sounds and its vibration in the background quiet, each switched on:
 * Keep the connection alive not running, or Android's Do Not Disturb.
 */
private fun IrcViewModel.backgroundAlertsOffWhy(): String? {
    val s = _state.value.settings
    if (!s.keepAliveInBackground) return "Keep the connection alive is off"
    if (!KeepAliveService.isRunning) return "the keep-alive service isn't running"
    val nm = appContext.getSystemService(android.app.NotificationManager::class.java) ?: return null
    val filter = nm.currentInterruptionFilter
    if (filter == android.app.NotificationManager.INTERRUPTION_FILTER_ALL || filter == android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN) return null
    // Chosen to play through it, or let through it in Android's settings, where a phone lets an
    // app override Do Not Disturb.
    if (s.appSoundsAndroidDnd == AndroidDndSounds.PLAY) return null
    if (runCatching { nm.notificationChannels.any { it.canBypassDnd() } }.getOrDefault(false)) return null
    return when (filter) {
        android.app.NotificationManager.INTERRUPTION_FILTER_ALL, android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN -> null
        android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "Android's Do Not Disturb or a mode is on (priority only)"
        android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS -> "Android's Do Not Disturb or a mode is on (alarms only)"
        android.app.NotificationManager.INTERRUPTION_FILTER_NONE -> "Android's Do Not Disturb or a mode is on (total silence)"
        else -> "Android's Do Not Disturb or a mode is on"
    }
}

/**
 * The sound gate's answer for [sound], an alert [ageMs] old if known (see [SoundGate]), noted
 * when it's held back; with [peek], only what it would be, noting nothing.
 */
internal fun IrcViewModel.askSoundGate(sound: AppSound, ageMs: Long? = null, peek: Boolean = false): SoundGate.Verdict {
    val v = SoundGate.shared.forSound(sound, ageMs, peek)
    if (!peek && !v.sound) noteSound(sound.name, "not played: ${v.why}")
    return v
}

/**
 * [gate] is asked only when the sound would play: by default the sound gate, or a line's own
 * answer when it sounds in more than one place, so it's asked once.
 */
internal fun IrcViewModel.playAppSound(sound: AppSound, detail: String? = null, inBubble: Boolean = false, gate: () -> SoundGate.Verdict = { askSoundGate(sound) }) {
    val s = _state.value.settings
    // In the background, sound only with Play sounds in the background on, and vibration only
    // with Vibrate in the background on; without it, notifications vibrate as Android has them
    // set. A buffer open as a bubble is in view though Heidrun isn't in front, and its lines
    // sound as they do in the app.
    val inApp = AppVisibility.isForeground || inBubble
    val soundOff = if (inApp) null else backgroundSoundsOffWhy()
    val hapticOff = if (inApp) null else backgroundVibrationOffWhy()
    if (soundOff != null && hapticOff != null) return noteSound(sound.name, "not played in the background: $soundOff")
    captionSound(sound, detail)
    // Do not disturb: shown as a caption, but not sounded or felt.
    if (dndHoldsSound(sound, detail)) return noteSound(sound.name, "not played: Do not disturb")
    // Sound and vibration each have their own switch per event.
    val withSound = soundOff == null && s.appSoundsEnabled && sound.toggle !in s.appSoundsOff
    val withHaptic = hapticOff == null && s.appHapticsEnabled && sound.toggle !in s.appHapticsOff
    if (!withSound && !withHaptic) return noteSound(sound.name,
        if (soundOff != null) "not played in the background: $soundOff" else "not played: its sound and vibration are off")
    // Too soon after another, or a flood: noted as it's asked.
    val verdict = gate()
    if (!verdict.sound && !verdict.vibrate) return
    noteSound(sound.name, (if (withSound) "played" else "vibrated only") + (if (inApp) "" else " in the background"))
    if (monotonicMs() < ownSoundQuietUntilMs && sound == AppSound.OWN_MESSAGE) return
    if (withSound && verdict.sound) {
        val player = appSoundsFor(s.appSoundStream)
        player.applyCustom(soundsInUse(appContext, s))
        player.play(sound, s.appSoundVolume)
    }
    if (withHaptic && verdict.vibrate) appHaptics.play(sound, s.appHapticType, s.appHapticStrength, s.appHapticWhenSilent)
}

/**
 * Plays [sound] for a line from a conversation not on screen, as Announce mentions from other
 * conversations does: [playAppSound] is otherwise only for the conversation in view.
 */
internal fun IrcViewModel.appSoundForOther(sound: AppSound, detail: String? = null, gate: () -> SoundGate.Verdict = { askSoundGate(sound) }) =
    playAppSound(sound, detail, gate = gate)

/** Whether [sound] is on: its sound, or its vibration when only In-app vibration is. */
internal fun IrcViewModel.appSoundOn(sound: AppSound): Boolean {
    val s = _state.value.settings
    return if (s.appSoundsEnabled) sound.toggle !in s.appSoundsOff else s.appHapticsEnabled && sound.toggle !in s.appHapticsOff
}

/** [own] when it's on, and otherwise [other], which sounds for the same event without it. */
internal fun IrcViewModel.ownSoundOr(own: AppSound, other: AppSound): AppSound = if (appSoundOn(own)) own else other

/** [id]'s text, for a command that didn't work as typed, with that sound. */
internal fun IrcViewModel.commandProblem(id: Int, vararg args: Any): String {
    playAppSound(AppSound.COMMAND_FAILED)
    return appContext.getString(id, *args)
}

/** Reviewing messages, there are no more that way: the sound for it, and [text]. */
fun IrcViewModel.reviewEdge(text: String) {
    playAppSound(AppSound.EDGE)
    speakNow(text, interrupt = true)
}

/** Events whose caption says something the screen doesn't already show. */
private val CAPTIONED = setOf(
    AppSound.MENTION, AppSound.HIGHLIGHT_WORD, AppSound.PRIVATE, AppSound.JOIN, AppSound.PART, AppSound.KICK, AppSound.QUIT, AppSound.TYPING,
    AppSound.NOTIFY_ONLINE, AppSound.NOTIFY_OFFLINE, AppSound.INVITE, AppSound.KICKED, AppSound.DCC_OFFER,
    AppSound.NICK, AppSound.TOPIC, AppSound.CONNECTED, AppSound.DISCONNECTED, AppSound.REACTED,
    AppSound.OP, AppSound.DEOP, AppSound.VOICE, AppSound.DEVOICE, AppSound.BANNED, AppSound.LOCKED,
    AppSound.NETSPLIT, AppSound.KNOCK, AppSound.IDENTIFY, AppSound.IDENTIFIED, AppSound.IDENTIFY_FAILED, AppSound.MEMO,
    AppSound.WALLOPS,
    AppSound.CONNECT_FAILED,
    AppSound.SEND_FAILED,
    AppSound.AWAY,
    AppSound.GONE_AWAY,
    AppSound.BACK,
    AppSound.OWN_AWAY,
    AppSound.OWN_BACK,
    AppSound.OWN_VOICE,
    AppSound.OWN_DEVOICE,
    AppSound.OWN_OP,
    AppSound.OWN_DEOP,
    AppSound.OWN_BAN,
    AppSound.OWN_UNBAN,
    AppSound.OWN_TOPIC,
    AppSound.OWN_INVITE,
    AppSound.OWN_NICK,
    AppSound.CTCP,
    AppSound.DCC_DONE,
    AppSound.DCC_FAILED,
    AppSound.ENCRYPTED,
    AppSound.UNENCRYPTED,
    AppSound.LAG_HIGH,
    AppSound.LAG_OK,
    AppSound.COMMAND_FAILED,
    AppSound.OWN_JOIN,
    AppSound.OWN_PART,
    AppSound.UPLOAD_DONE,
)

/**
 * Captions for sounds: "Joins: alice", for those who can't hear them. Shown whether or not
 * sounds are on, since that's who it's for, but not for an event switched off.
 */
internal fun IrcViewModel.captionSound(sound: AppSound, detail: String?) {
    val s = _state.value.settings
    if (!s.soundCaptions || !AppVisibility.isForeground || sound !in CAPTIONED) return
    if (s.appSoundsEnabled && sound.toggle in s.appSoundsOff) return
    val label = appContext.getString(sound.labelRes)
    soundCaption.tryEmit(if (detail.isNullOrBlank()) label else "$label: $detail")
}

/**
 * Plays a mention or private message's sound where no notification will: in the conversation on
 * screen, or elsewhere with Notify while open off. Plays even with in-app sounds off, unless they're
 * on and this one is switched off; vibrates as in-app vibration, or Vibrate on highlight, say.
 * In the background, its sound with Play sounds in the background on, and its vibration with
 * Vibrate in the background on; without that, the alert's own vibration is played where it's
 * posted. [gate] is asked as for [playAppSound].
 */
internal fun IrcViewModel.playAlertSound(sound: AppSound, detail: String? = null, inBubble: Boolean = false, gate: () -> SoundGate.Verdict = { askSoundGate(sound) }) {
    val s = _state.value.settings
    val inApp = AppVisibility.isForeground || inBubble
    val withSound = inApp || backgroundSoundsOn()
    val felt = inApp || backgroundVibrationOffWhy() == null
    if (!withSound && !felt) return
    captionSound(sound, detail)
    if (dndHoldsSound(sound, detail)) return
    val haptic = if (s.appHapticsEnabled) sound.toggle !in s.appHapticsOff else s.vibrateOnHighlight
    // Only to vibrate, and it has no vibration.
    if (!withSound && !haptic) return
    val verdict = gate()
    if (withSound && verdict.sound && !(s.appSoundsEnabled && sound.toggle in s.appSoundsOff)) {
        val player = appSoundsFor(s.appSoundStream)
        player.applyCustom(soundsInUse(appContext, s))
        player.play(sound, s.appSoundVolume)
    }
    if (haptic && felt && verdict.vibrate) appHaptics.play(sound, s.appHapticType, s.appHapticStrength, s.appHapticWhenSilent)
}

/** "Unread: 3 buffers, 1 with mentions", for Ctrl+Alt+S. */
fun IrcViewModel.speakUnreadSummary() {
    val bufs = _state.value.buffers
    val unread = bufs.count { it.value.unread > 0 }
    val mentions = bufs.count { it.value.highlights > 0 }
    speakNow(
        if (unread == 0) appContext.getString(R.string.unread_summary_none)
        else appContext.resources.getQuantityString(R.plurals.unread_summary, unread, unread, mentions),
        interrupt = true,
    )
}

/**
 * How long a preview waits: a screen reader vibrates as the button is activated, and a new
 * vibration cuts off the one playing; so wait for its tap to finish, or the preview is lost under
 * it. The sound waits too, so the two play together.
 */
private fun IrcViewModel.previewWaitMs(): Long {
    val a11y = appContext.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
    return if (a11y?.isTouchExplorationEnabled == true) 350L else 0L
}

/** Plays [sound] as it's set now, for an event's Preview in Settings, whatever the switches say. */
fun IrcViewModel.previewAppSound(sound: AppSound) {
    val s = _state.value.settings
    val player = appSoundsFor(s.appSoundStream)
    player.applyCustom(soundsInUse(appContext, s))
    viewModelScope.launch {
        kotlinx.coroutines.delay(previewWaitMs())
        player.preview(sound, s.appSoundVolume)
    }
}

/** Vibrates for [sound] as it's set now, for an event's Preview in Settings, whatever the switches say. */
fun IrcViewModel.previewAppHaptic(sound: AppSound) {
    val s = _state.value.settings
    viewModelScope.launch {
        kotlinx.coroutines.delay(previewWaitMs())
        appHaptics.play(sound, s.appHapticType, s.appHapticStrength, whenSilent = true)
    }
}

/** Whether [bufferKey] is the conversation on screen, with the app in the foreground. */
/**
 * Plays [sound] for [netId] at most once in [windowMs], for what can arrive twice or in a burst:
 * a login said by both the server and NickServ, or a netsplit's many quits.
 */
internal fun IrcViewModel.playAppSoundOnce(netId: String, sound: AppSound, detail: String? = null, windowMs: Long = 5_000L) {
    val now = monotonicMs()
    val key = "$netId|${sound.name}"
    val last = soundOnceAtMs[key]
    if (last != null && now - last < windowMs) return
    soundOnceAtMs[key] = now
    playAppSound(sound, detail)
}

/**
 * Whether [bufferKey]'s messages and events make their sound, by Sounds for messages and events:
 * the buffer on screen, the buffer you're in even while Heidrun isn't on screen, or every buffer.
 * A muted buffer is quiet unless it's on screen. While Heidrun isn't on
 * screen they play only with Play sounds in the background on (see [playAppSound]).
 */
internal fun IrcViewModel.bufferSoundsFor(bufferKey: String): Boolean {
    if (isBufferInView(bufferKey)) return true
    return when (_state.value.settings.bufferSounds) {
        BufferSounds.ON_SCREEN -> false
        BufferSounds.CURRENT -> _state.value.selectedBuffer == bufferKey && !isBufferMuted(bufferKey)
        BufferSounds.ALL -> !isBufferMuted(bufferKey)
    }
}

internal fun IrcViewModel.isBufferInView(bufferKey: String): Boolean {
    val st = _state.value
    return st.selectedBuffer == bufferKey && st.screen == AppScreen.CHAT && AppVisibility.isForeground
}

/**
 * Loads the sounds as soon as Settings are read, in the volume they follow. Made on the first sound
 * wanted, they were still loading as networks connected on start, and a sound more than a moment
 * late is skipped, so the first ones, connected among them, were never heard. Loaded with in-app
 * sounds off too, as a mention or private message sounds either way. Not before Settings are
 * read, which would load them for the default volume and then again for the chosen one.
 */
internal fun IrcViewModel.launchSoundLoading() {
    viewModelScope.launch {
        _state
            .filter { it.settingsLoaded }
            .map { it.settings.appSoundStream to soundsInUse(appContext, it.settings) }
            .distinctUntilChanged()
            .collect { (stream, custom) -> appSoundsFor(stream).applyCustom(custom) }
    }
}

/**
 * Gives the sound gate the spacing Settings have, once they're read and at each change. Pushes
 * that come with no view model read the same from what [syncPushNotifyPolicy] keeps.
 */
internal fun IrcViewModel.launchSoundGateSettings() {
    viewModelScope.launch {
        _state
            .filter { it.settingsLoaded }
            .map { it.settings.sounds.gate }
            .distinctUntilChanged()
            .collect { SoundGate.shared.settings = it }
    }
}

/**
 * Plays the connected and disconnected sounds as networks come and go. Watches the
 * connection state rather than each place that changes it. A network counts as up once the
 * server has welcomed it, so one turned away before that sounds as a failed connect instead.
 */
internal fun IrcViewModel.launchConnectionSounds() {
    viewModelScope.launch {
        var previous: Map<String, Boolean>? = null
        _state
            .map { st -> st.connections.mapValues { it.value.connected && it.value.registered } }
            .distinctUntilChanged()
            .collect { now ->
                val before = previous
                previous = now
                if (before == null) return@collect
                when {
                    now.any { (id, up) -> up && before[id] != true } -> playAppSound(AppSound.CONNECTED)
                    now.any { (id, up) -> !up && before[id] == true } -> playAppSound(AppSound.DISCONNECTED)
                }
            }
    }
}
