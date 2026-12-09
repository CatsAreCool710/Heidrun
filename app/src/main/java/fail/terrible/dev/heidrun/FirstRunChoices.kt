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
