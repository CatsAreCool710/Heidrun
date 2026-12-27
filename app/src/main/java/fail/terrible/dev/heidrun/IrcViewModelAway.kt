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

/**
 * You're about to talk in [bufferName]: marks you back first, with Mark me back when I talk on.
 * Away for Do not disturb lasts as long as it does, and a service or a bouncer isn't someone to
 * talk to.
 */
internal suspend fun IrcViewModel.backByTalking(netId: String, bufferName: String, client: IrcClient) {
    if (!_state.value.settings.away.backWhenTalking || isServiceNick(bufferName)) return
    // Auto-away's, as when a reply is sent from its notification: over everywhere, as you're here.
    if (netId in autoAwayNets) onAutoAwayInteraction()
    else if (awayByCommand.remove(netId)) client.handleSlashCommand("back", "*server*")
}
