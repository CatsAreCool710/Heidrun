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

import fail.terrible.dev.heydrun.data.NetworkProfile

/**
 * The bouncer a network is, the one answer every feature asks: as its Server type sets it, or,
 * left at IRC server, as detection found once connected ([detected], "ZNC" or "soju"). Never a
 * bouncer is null whatever was detected; Other bouncer is GENERIC. Null for an IRC server.
 */
fun effectiveBouncer(profile: NetworkProfile?, detected: String?): BouncerKind? = when {
    profile != null && profile.isBouncer -> when (profile.bouncerKind) {
        BouncerKind.ZNC, BouncerKind.SOJU -> profile.bouncerKind
        else -> BouncerKind.GENERIC
    }
    profile != null && profile.bouncerKind == BouncerKind.PLAIN -> null
    detected == "ZNC" -> BouncerKind.ZNC
    detected == "soju" -> BouncerKind.SOJU
    else -> null
}

/** [effectiveBouncer] for [netId], from what's saved and what its connection showed. */
fun UiState.bouncerOf(netId: String): BouncerKind? =
    effectiveBouncer(networks.firstOrNull { it.id == netId }, connections[netId]?.detectedBouncer)

/** [effectiveBouncer] for [netId], from the view model's state. */
internal fun IrcViewModel.bouncerOf(netId: String): BouncerKind? = _state.value.bouncerOf(netId)

/** The same for a connection, from its config and what it has seen (see [IrcClient.detectedBouncer]). */
val IrcClient.effectiveBouncer: BouncerKind?
    get() = when {
        config.isBouncer -> when (config.bouncerKind) {
            BouncerKind.ZNC, BouncerKind.SOJU -> config.bouncerKind
            else -> BouncerKind.GENERIC
        }
        config.bouncerKind == BouncerKind.PLAIN -> null
        else -> detectedBouncer
    }
