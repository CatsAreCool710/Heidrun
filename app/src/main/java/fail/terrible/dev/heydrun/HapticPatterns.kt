/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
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

// Written by tools/sounds/render_heydrun_sounds.py from each sound's notes. Run it again
// rather than editing this by hand.

/** The vibration for [sound], from the notes its sound is made of. */
internal fun hapticPattern(sound: AppSound, p: HapticPrimitives): List<Pulse> = when (sound) {
    AppSound.MESSAGE -> listOf(Pulse(40, 0.5f, 0, p.rise), Pulse(30, 1f, 0, p.click))
    AppSound.OWN_MESSAGE -> listOf(Pulse(40, 0.7f, 0, p.fall))
    AppSound.ACTION -> listOf(Pulse(60, 0.7f, 0, p.spin), Pulse(30, 1f, 0, p.click))
    AppSound.OWN_ACTION -> listOf(Pulse(60, 0.5f, 0, p.spin))
    AppSound.NOTICE -> listOf(Pulse(80, 0.7f, 0, p.thud))
    AppSound.OWN_NOTICE -> listOf(Pulse(60, 0.5f, 0, p.thud))
    AppSound.PRIVATE -> listOf(Pulse(60, 0.7f, 60, p.spin), Pulse(40, 1f, 90, p.click), Pulse(40, 1f, 0, p.click))
    AppSound.OWN_PRIVATE -> listOf(Pulse(40, 0.7f, 60, p.fall), Pulse(30, 0.7f, 0, p.click))
    AppSound.MENTION -> listOf(Pulse(50, 1f, 100, p.click), Pulse(50, 1f, 100, p.click), Pulse(90, 1f, 0, p.thud))
    AppSound.JOIN -> listOf(Pulse(100, 1f, 0, p.thud), Pulse(50, 1f, 0, p.fall))
    AppSound.PART -> listOf(Pulse(50, 1f, 0, p.rise), Pulse(100, 1f, 0, p.thud))
    AppSound.QUIT -> listOf(Pulse(100, 1f, 0, p.thud), Pulse(50, 1f, 60, p.fall), Pulse(100, 1f, 0, p.thud))
    AppSound.CONNECTED -> listOf(Pulse(90, 0.7f, 40, p.thud), Pulse(50, 0.7f, 50, p.rise), Pulse(50, 0.7f, 0, p.rise))
    AppSound.DISCONNECTED -> listOf(Pulse(90, 1f, 40, p.thud), Pulse(50, 1f, 50, p.fall), Pulse(50, 1f, 0, p.fall))
    AppSound.DCC_OFFER -> listOf(Pulse(90, 1f, 40, p.thud), Pulse(50, 1f, 150, p.rise), Pulse(50, 1f, 50, p.fall), Pulse(50, 1f, 0, p.rise))
    AppSound.NICK -> listOf(Pulse(50, 0.5f, 40, p.rise), Pulse(50, 0.5f, 0, p.fall))
    AppSound.TOPIC -> listOf(Pulse(120, 0.5f, 80, p.slowRise), Pulse(50, 0.5f, 0, p.rise))
    AppSound.HIGHLIGHT -> listOf(Pulse(40, 1f, 80, p.click), Pulse(40, 1f, 40, p.click), Pulse(50, 1f, 0, p.rise))
    AppSound.TYPING -> listOf(Pulse(15, 1f, 85, p.lowTick), Pulse(15, 1f, 0, p.lowTick))
    AppSound.OP -> listOf(Pulse(50, 1f, 90, p.rise), Pulse(50, 1f, 0, p.rise))
    AppSound.DEOP -> listOf(Pulse(50, 1f, 90, p.fall), Pulse(50, 1f, 0, p.fall))
    AppSound.VOICE -> listOf(Pulse(50, 0.7f, 60, p.rise), Pulse(50, 0.7f, 0, p.rise))
    AppSound.DEVOICE -> listOf(Pulse(50, 0.7f, 60, p.fall), Pulse(50, 0.7f, 0, p.fall))
    AppSound.NOTIFY_ONLINE -> listOf(Pulse(40, 1f, 60, p.click), Pulse(50, 1f, 0, p.rise))
    AppSound.NOTIFY_OFFLINE -> listOf(Pulse(40, 1f, 60, p.click), Pulse(50, 1f, 0, p.fall))
    AppSound.INVITE -> listOf(Pulse(40, 1f, 40, p.click), Pulse(50, 1f, 40, p.rise), Pulse(50, 1f, 40, p.rise), Pulse(50, 1f, 0, p.rise))
    AppSound.REACTED -> listOf(Pulse(40, 0.7f, 40, p.click), Pulse(50, 0.7f, 0, p.rise))
    AppSound.OWN_REACTION -> listOf(Pulse(40, 0.5f, 0, p.click))
    AppSound.IDENTIFY -> listOf(Pulse(40, 0.7f, 80, p.click), Pulse(50, 0.7f, 70, p.rise), Pulse(50, 0.7f, 0, p.rise))
    AppSound.IDENTIFIED -> listOf(Pulse(60, 1f, 140, p.spin), Pulse(40, 1f, 0, p.click))
    AppSound.IDENTIFY_FAILED -> listOf(Pulse(40, 1f, 110, p.click), Pulse(50, 1f, 100, p.fall), Pulse(90, 1f, 0, p.thud))
    AppSound.MEMO -> listOf(Pulse(40, 0.7f, 80, p.click), Pulse(50, 0.7f, 180, p.rise), Pulse(50, 0.7f, 70, p.fall), Pulse(50, 0.7f, 0, p.rise))
    AppSound.KICKED -> listOf(Pulse(90, 1f, 60, p.thud), Pulse(90, 1f, 40, p.thud), Pulse(50, 1f, 0, p.fall))
    AppSound.BANNED -> listOf(Pulse(90, 1f, 210, p.thud), Pulse(90, 1f, 0, p.thud))
    AppSound.LOCKED -> listOf(Pulse(90, 1f, 160, p.thud), Pulse(40, 1f, 0, p.click))
    AppSound.NETSPLIT -> listOf(Pulse(90, 1f, 40, p.thud), Pulse(50, 1f, 50, p.fall), Pulse(50, 1f, 70, p.fall), Pulse(90, 1f, 0, p.thud))
    AppSound.KNOCK -> listOf(Pulse(90, 0.7f, 70, p.thud), Pulse(90, 0.7f, 70, p.thud), Pulse(90, 0.7f, 0, p.thud))
}
