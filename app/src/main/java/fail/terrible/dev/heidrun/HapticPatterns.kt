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

// Written by tools/sounds/render_heidrun_sounds.py from each sound's notes. Run it again
// rather than editing this by hand.

/** The vibration for [sound], from the notes its sound is made of. */
internal fun hapticPattern(sound: AppSound, p: HapticPrimitives): List<Pulse> = when (sound) {
    AppSound.MESSAGE -> listOf(Pulse(50, 0.5f, 0, p.rise))
    AppSound.OWN_MESSAGE -> listOf(Pulse(50, 0.5f, 0, p.fall))
    AppSound.ACTION -> listOf(Pulse(120, 0.7f, 0, p.slowRise))
    AppSound.OWN_ACTION -> listOf(Pulse(50, 0.5f, 50, p.fall), Pulse(50, 0.5f, 50, p.fall), Pulse(50, 0.5f, 0, p.fall))
    AppSound.NOTICE -> listOf(Pulse(20, 0.7f, 50, p.click), Pulse(20, 0.7f, 50, p.click), Pulse(20, 0.7f, 50, p.click), Pulse(20, 0.7f, 0, p.click))
    AppSound.OWN_NOTICE -> listOf(Pulse(20, 1f, 50, p.tick), Pulse(20, 1f, 50, p.tick), Pulse(20, 1f, 50, p.tick), Pulse(20, 1f, 0, p.tick))
    AppSound.PRIVATE -> listOf(Pulse(60, 1f, 60, p.spin), Pulse(50, 1f, 0, p.fall))
    AppSound.OWN_PRIVATE -> listOf(Pulse(60, 0.5f, 60, p.spin), Pulse(50, 0.5f, 0, p.rise))
    AppSound.MENTION -> listOf(Pulse(90, 1f, 60, p.thud), Pulse(50, 1f, 60, p.rise), Pulse(50, 1f, 0, p.fall))
    AppSound.JOIN -> listOf(Pulse(40, 0.7f, 80, p.click), Pulse(50, 0.7f, 0, p.rise))
    AppSound.PART -> listOf(Pulse(40, 0.7f, 80, p.click), Pulse(50, 0.7f, 0, p.fall))
    AppSound.QUIT -> listOf(Pulse(100, 1f, 120, p.thud), Pulse(100, 1f, 200, p.thud), Pulse(50, 1f, 0, p.fall))
    AppSound.CONNECTED -> listOf(Pulse(90, 0.7f, 40, p.thud), Pulse(50, 0.7f, 50, p.rise), Pulse(50, 0.7f, 0, p.rise))
    AppSound.DISCONNECTED -> listOf(Pulse(90, 1f, 40, p.thud), Pulse(50, 1f, 50, p.fall), Pulse(50, 1f, 0, p.fall))
    AppSound.NICK -> listOf(Pulse(50, 0.5f, 40, p.rise), Pulse(50, 0.5f, 0, p.fall))
    AppSound.TOPIC -> listOf(Pulse(120, 0.5f, 80, p.slowRise), Pulse(50, 0.5f, 0, p.rise))
    AppSound.HIGHLIGHT_WORD -> listOf(Pulse(40, 1f, 80, p.click), Pulse(40, 1f, 40, p.click), Pulse(50, 1f, 0, p.rise))
    AppSound.TYPING -> listOf(Pulse(15, 1f, 85, p.lowTick), Pulse(15, 1f, 0, p.lowTick))
    AppSound.OP -> listOf(Pulse(50, 1f, 60, p.rise), Pulse(50, 1f, 60, p.rise), Pulse(40, 1f, 0, p.click))
    AppSound.DEOP -> listOf(Pulse(50, 1f, 60, p.fall), Pulse(50, 1f, 60, p.fall), Pulse(40, 1f, 0, p.click))
    AppSound.VOICE -> listOf(Pulse(50, 0.7f, 60, p.rise), Pulse(50, 0.7f, 0, p.rise))
    AppSound.DEVOICE -> listOf(Pulse(50, 0.7f, 60, p.fall), Pulse(50, 0.7f, 0, p.fall))
    AppSound.NOTIFY_ONLINE -> listOf(Pulse(50, 1f, 70, p.rise), Pulse(40, 1f, 0, p.click))
    AppSound.NOTIFY_OFFLINE -> listOf(Pulse(50, 1f, 70, p.fall), Pulse(40, 1f, 0, p.click))
    AppSound.DCC_OFFER -> listOf(Pulse(60, 1f, 190, p.spin), Pulse(40, 1f, 110, p.click), Pulse(40, 1f, 0, p.click))
    AppSound.INVITE -> listOf(Pulse(40, 1f, 40, p.click), Pulse(50, 1f, 40, p.rise), Pulse(50, 1f, 40, p.rise), Pulse(50, 1f, 0, p.rise))
    AppSound.REACTED -> listOf(Pulse(40, 0.7f, 50, p.click), Pulse(40, 0.7f, 0, p.click))
    AppSound.OWN_REACTION -> listOf(Pulse(40, 0.5f, 0, p.click))
    AppSound.IDENTIFY -> listOf(Pulse(40, 0.7f, 80, p.click), Pulse(50, 0.7f, 70, p.rise), Pulse(50, 0.7f, 0, p.rise))
    AppSound.IDENTIFIED -> listOf(Pulse(60, 1f, 140, p.spin), Pulse(50, 1f, 100, p.rise), Pulse(40, 1f, 0, p.click))
    AppSound.IDENTIFY_FAILED -> listOf(Pulse(40, 1f, 110, p.click), Pulse(50, 1f, 100, p.fall), Pulse(90, 1f, 0, p.thud))
    AppSound.MEMO -> listOf(Pulse(40, 0.7f, 80, p.click), Pulse(50, 0.7f, 180, p.rise), Pulse(50, 0.7f, 70, p.fall), Pulse(50, 0.7f, 0, p.rise))
    AppSound.KICKED -> listOf(Pulse(90, 1f, 40, p.thud), Pulse(50, 1f, 230, p.fall), Pulse(90, 1f, 0, p.thud))
    AppSound.KICK -> listOf(Pulse(50, 0.7f, 80, p.fall), Pulse(90, 0.7f, 140, p.thud), Pulse(90, 0.7f, 0, p.thud))
    AppSound.OWN_KICK -> listOf(Pulse(90, 0.5f, 40, p.thud), Pulse(120, 0.5f, 50, p.slowRise), Pulse(50, 0.5f, 0, p.fall))
    AppSound.BANNED -> listOf(Pulse(90, 1f, 210, p.thud), Pulse(90, 1f, 0, p.thud))
    AppSound.LOCKED -> listOf(Pulse(90, 1f, 160, p.thud), Pulse(40, 1f, 0, p.click))
    AppSound.NETSPLIT -> listOf(Pulse(90, 1f, 40, p.thud), Pulse(50, 1f, 50, p.fall), Pulse(50, 1f, 70, p.fall), Pulse(90, 1f, 0, p.thud))
    AppSound.KNOCK -> listOf(Pulse(90, 0.7f, 70, p.thud), Pulse(90, 0.7f, 70, p.thud), Pulse(90, 0.7f, 0, p.thud))
    AppSound.SNOTE_CONNECT -> listOf(Pulse(40, 0.5f, 40, p.click), Pulse(90, 0.5f, 40, p.thud), Pulse(50, 0.5f, 0, p.rise))
    AppSound.SNOTE_EXIT -> listOf(Pulse(40, 0.5f, 40, p.click), Pulse(90, 0.5f, 40, p.thud), Pulse(50, 0.5f, 0, p.fall))
    AppSound.SNOTE_ALERT -> listOf(Pulse(90, 1f, 40, p.thud), Pulse(90, 1f, 40, p.thud), Pulse(90, 1f, 40, p.thud), Pulse(90, 1f, 0, p.thud))
    AppSound.SNOTE -> listOf(Pulse(90, 0.7f, 40, p.thud), Pulse(90, 0.7f, 40, p.thud), Pulse(50, 0.7f, 0, p.rise))
    AppSound.WALLOPS -> listOf(Pulse(90, 0.7f, 40, p.thud), Pulse(90, 0.7f, 40, p.thud), Pulse(50, 0.7f, 40, p.rise), Pulse(50, 0.7f, 0, p.rise))
    AppSound.CONNECT_FAILED -> listOf(Pulse(90, 1f, 40, p.thud), Pulse(50, 1f, 70, p.rise), Pulse(90, 1f, 0, p.thud))
    AppSound.SEND_FAILED -> listOf(Pulse(50, 1f, 50, p.fall), Pulse(90, 1f, 0, p.thud))
    AppSound.AWAY -> listOf(Pulse(40, 0.5f, 110, p.click), Pulse(50, 0.5f, 100, p.fall), Pulse(40, 0.5f, 0, p.click))
    AppSound.GONE_AWAY -> listOf(Pulse(50, 0.5f, 90, p.fall), Pulse(40, 0.5f, 100, p.click), Pulse(40, 0.5f, 0, p.click))
    AppSound.BACK -> listOf(Pulse(50, 0.5f, 90, p.rise), Pulse(40, 0.5f, 100, p.click), Pulse(40, 0.5f, 0, p.click))
    AppSound.OWN_AWAY -> listOf(Pulse(90, 0.5f, 40, p.thud), Pulse(50, 0.5f, 70, p.fall), Pulse(40, 0.5f, 0, p.click))
    AppSound.OWN_BACK -> listOf(Pulse(90, 0.5f, 40, p.thud), Pulse(50, 0.5f, 70, p.rise), Pulse(40, 0.5f, 0, p.click))
    AppSound.OWN_VOICE -> listOf(Pulse(50, 0.5f, 40, p.rise), Pulse(40, 0.5f, 70, p.click), Pulse(50, 0.5f, 0, p.rise))
    AppSound.OWN_DEVOICE -> listOf(Pulse(50, 0.5f, 40, p.fall), Pulse(40, 0.5f, 70, p.click), Pulse(50, 0.5f, 0, p.fall))
    AppSound.OWN_OP -> listOf(Pulse(90, 0.5f, 40, p.thud), Pulse(50, 0.5f, 50, p.rise), Pulse(50, 0.5f, 50, p.rise), Pulse(50, 0.5f, 0, p.rise))
    AppSound.OWN_DEOP -> listOf(Pulse(90, 0.5f, 40, p.thud), Pulse(50, 0.5f, 50, p.fall), Pulse(50, 0.5f, 50, p.fall), Pulse(50, 0.5f, 0, p.fall))
    AppSound.OWN_BAN -> listOf(Pulse(50, 0.5f, 50, p.fall), Pulse(40, 0.5f, 60, p.click), Pulse(90, 0.5f, 0, p.thud))
    AppSound.OWN_UNBAN -> listOf(Pulse(90, 0.5f, 40, p.thud), Pulse(40, 0.5f, 90, p.click), Pulse(50, 0.5f, 0, p.rise))
    AppSound.OWN_TOPIC -> listOf(Pulse(40, 0.5f, 60, p.click), Pulse(40, 0.5f, 60, p.click), Pulse(120, 0.5f, 0, p.slowRise))
    AppSound.OWN_INVITE -> listOf(Pulse(50, 0.5f, 90, p.rise), Pulse(90, 0.5f, 0, p.thud))
    AppSound.OWN_NICK -> listOf(Pulse(40, 0.5f, 60, p.click), Pulse(50, 0.5f, 40, p.fall), Pulse(50, 0.5f, 0, p.rise))
    AppSound.CTCP -> listOf(Pulse(90, 0.5f, 40, p.thud), Pulse(90, 0.5f, 40, p.thud), Pulse(40, 0.5f, 0, p.click))
    AppSound.DCC_DONE -> listOf(Pulse(60, 1f, 140, p.spin), Pulse(50, 1f, 70, p.rise), Pulse(50, 1f, 0, p.rise))
    AppSound.DCC_FAILED -> listOf(Pulse(40, 1f, 90, p.click), Pulse(50, 1f, 80, p.fall), Pulse(50, 1f, 90, p.fall), Pulse(90, 1f, 0, p.thud))
    AppSound.ENCRYPTED -> listOf(Pulse(40, 0.7f, 50, p.click), Pulse(50, 0.7f, 60, p.rise), Pulse(90, 0.7f, 0, p.thud))
    AppSound.UNENCRYPTED -> listOf(Pulse(40, 0.7f, 50, p.click), Pulse(50, 0.7f, 40, p.fall), Pulse(50, 0.7f, 0, p.fall))
    AppSound.LAG_HIGH -> listOf(Pulse(90, 0.7f, 60, p.thud), Pulse(90, 0.7f, 60, p.thud), Pulse(50, 0.7f, 100, p.fall), Pulse(90, 0.7f, 0, p.thud))
    AppSound.LAG_OK -> listOf(Pulse(90, 0.7f, 60, p.thud), Pulse(90, 0.7f, 60, p.thud), Pulse(50, 0.7f, 100, p.rise), Pulse(90, 0.7f, 0, p.thud))
    AppSound.BUFFER_OPENED -> listOf(Pulse(15, 1f, 40, p.lowTick), Pulse(50, 0.5f, 0, p.rise))
    AppSound.BUFFER_CLOSED -> listOf(Pulse(50, 0.5f, 65, p.fall), Pulse(15, 1f, 0, p.lowTick))
    AppSound.SWITCHED -> listOf(Pulse(15, 1f, 0, p.lowTick))
    AppSound.COPIED -> listOf(Pulse(15, 1f, 45, p.lowTick), Pulse(40, 0.5f, 0, p.click))
    AppSound.EDGE -> listOf(Pulse(90, 0.5f, 0, p.thud))
    AppSound.COMMAND_FAILED -> listOf(Pulse(90, 0.5f, 40, p.thud), Pulse(50, 0.5f, 0, p.fall))
    AppSound.OWN_JOIN -> listOf(Pulse(15, 1f, 85, p.lowTick), Pulse(40, 0.5f, 50, p.click), Pulse(50, 0.5f, 0, p.rise))
    AppSound.OWN_PART -> listOf(Pulse(15, 1f, 85, p.lowTick), Pulse(40, 0.5f, 50, p.click), Pulse(50, 0.5f, 0, p.fall))
    AppSound.UPLOAD_DONE -> listOf(Pulse(60, 0.7f, 100, p.spin), Pulse(120, 0.7f, 0, p.slowRise))
    AppSound.REMINDER -> listOf(Pulse(120, 0.7f, 120, p.slowRise), Pulse(40, 0.7f, 120, p.click), Pulse(40, 0.7f, 0, p.click))
}
