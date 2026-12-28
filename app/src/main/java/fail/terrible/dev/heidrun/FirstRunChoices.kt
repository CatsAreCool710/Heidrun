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

/*
 * The choices on the setup screens after the welcome. Each sets only settings that exist
 * anyway, so everything chosen there can be changed again in Settings.
 */

/** The setup steps after the welcome screen, as kept in [UiSettings.setupStepsDone]. */
object SetupStep {
    const val LOOK = "LOOK"
    const val SOUNDS = "SOUNDS"
    val ALL = setOf(LOOK, SOUNDS)
}

/** How joins, parts and quits show, on the Look and feel screen. */
enum class PresenceChoice { EACH, GROUP, RECENT, HIDE }

/** [p]'s settings: grouping, the smart filter and the three Hide switches. */
fun UiSettings.withPresence(p: PresenceChoice): UiSettings = copy(
    groupPresence = p == PresenceChoice.GROUP,
    smartFilter = p == PresenceChoice.RECENT,
    hideJoins = p == PresenceChoice.HIDE,
    hideParts = p == PresenceChoice.HIDE,
    hideQuits = p == PresenceChoice.HIDE,
)

/** The choice these settings are, or null when they're a mix none of them makes. */
fun UiSettings.presence(): PresenceChoice? = PresenceChoice.entries.firstOrNull { withPresence(it) == this }

/**
 * The sets of sounds on the Sounds and speech screen. Each has every sound of the one before it
 * and [adds] its own, so every sound is first turned on by exactly one set.
 */
enum class SoundSet(val adds: List<AppSound>) {
    NONE(emptyList()),
    ESSENTIALS(listOf(
        AppSound.CONNECTED, AppSound.DISCONNECTED, AppSound.CONNECT_FAILED, AppSound.SEND_FAILED,
        AppSound.IDENTIFY_FAILED, AppSound.DCC_FAILED, AppSound.MENTION, AppSound.HIGHLIGHT_WORD,
        AppSound.PRIVATE, AppSound.KICKED,
    )),
    CONVERSATIONS(listOf(
        AppSound.MESSAGE, AppSound.ACTION, AppSound.NOTICE, AppSound.REACTED, AppSound.INVITE,
        AppSound.BANNED, AppSound.LOCKED, AppSound.MEMO, AppSound.DCC_OFFER, AppSound.DCC_DONE,
        AppSound.NOTIFY_ONLINE, AppSound.NOTIFY_OFFLINE, AppSound.IDENTIFIED, AppSound.ENCRYPTED,
        AppSound.UNENCRYPTED,
    )),
    CHANNELS(listOf(
        AppSound.OP, AppSound.DEOP, AppSound.VOICE, AppSound.DEVOICE, AppSound.TOPIC, AppSound.KNOCK,
        AppSound.OWN_MESSAGE, AppSound.OWN_ACTION, AppSound.OWN_NOTICE, AppSound.OWN_PRIVATE,
        AppSound.OWN_REACTION, AppSound.OWN_KICK, AppSound.IDENTIFY,
    )),
    COMINGS_AND_GOINGS(listOf(
        AppSound.JOIN, AppSound.PART, AppSound.QUIT, AppSound.KICK, AppSound.NICK, AppSound.NETSPLIT,
    )),
    EVERY(listOf(
        AppSound.TYPING, AppSound.AWAY, AppSound.GONE_AWAY, AppSound.BACK, AppSound.OWN_AWAY, AppSound.OWN_BACK,
        AppSound.OWN_VOICE, AppSound.OWN_DEVOICE, AppSound.OWN_OP, AppSound.OWN_DEOP, AppSound.OWN_BAN, AppSound.OWN_UNBAN,
        AppSound.OWN_TOPIC, AppSound.OWN_INVITE, AppSound.OWN_NICK,
        AppSound.CTCP, AppSound.LAG_HIGH, AppSound.LAG_OK,
        AppSound.BUFFER_OPENED, AppSound.BUFFER_CLOSED, AppSound.SWITCHED, AppSound.COPIED, AppSound.EDGE,
        AppSound.COMMAND_FAILED, AppSound.OWN_JOIN, AppSound.OWN_PART, AppSound.UPLOAD_DONE, AppSound.REMINDER,
        AppSound.SNOTE_CONNECT, AppSound.SNOTE_EXIT, AppSound.SNOTE_ALERT, AppSound.SNOTE, AppSound.WALLOPS,
    ));

    /** Every sound this set has on. */
    val sounds: Set<AppSound> get() = entries.take(ordinal + 1).flatMap { it.adds }.toSet()
}

/**
 * [set]'s settings: In-app sounds on with its sounds and no others, or off for [SoundSet.NONE],
 * which turns off In-app vibration too. Vibrations, when on, follow the sounds.
 */
fun UiSettings.withSoundSet(set: SoundSet): UiSettings {
    if (set == SoundSet.NONE) return copy(appSoundsEnabled = false, appHapticsEnabled = false)
    val off = AppSound.entries.filter { it !in set.sounds }.map { it.toggle }.toSet()
    val keys = AppSound.entries.map { it.toggle }.toSet()
    return copy(
        appSoundsEnabled = true,
        appSoundsOff = appSoundsOff - keys + off,
        appHapticsOff = if (appHapticsEnabled) appHapticsOff - keys + off else appHapticsOff,
    )
}

/** The set these settings are, or null when the sounds on are a mix none of them makes. */
fun UiSettings.soundSet(): SoundSet? =
    if (!appSoundsEnabled) SoundSet.NONE
    else SoundSet.entries.drop(1).firstOrNull { set -> AppSound.entries.all { (it.toggle !in appSoundsOff) == (it in set.sounds) } }

/** In-app vibration on, a vibration for each sound that's on, or off. */
fun UiSettings.withVibration(on: Boolean): UiSettings =
    copy(appHapticsEnabled = on, appHapticsOff = if (on) appSoundsOff else appHapticsOff)
