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

import kotlinx.coroutines.channels.ProducerScope
import java.util.Locale

// Ergo: draft/persistence, the server keeping you connected while no client is (always-on).

/** A PERSISTENCE reply, in words; after a push registration, also whether pushes can come. */
internal suspend fun ProducerScope<IrcEvent>.onPersistence(core: IrcClient, msg: IrcMessage) {
    with(core) {
        // PERSISTENCE STATUS <what you asked> <what's in effect>: whether the server keeps
        // you connected while no client is (Ergo's always-on).
        if (msg.params.getOrNull(0).equals("STATUS", ignoreCase = true)) {
            fun word(v: String?) = when (v?.uppercase(Locale.ROOT)) {
                "ON" -> tr(R.string.core_persistence_on)
                "OFF" -> tr(R.string.core_persistence_off)
                else -> tr(R.string.core_persistence_default)
            }
            val effective = msg.params.getOrNull(2)?.uppercase(Locale.ROOT)
            send(IrcEvent.PersistenceStatus(when (effective) { "ON" -> true; "OFF" -> false; else -> null }))
            // Heydrun's own GET, made to fill in the network editor, says nothing.
            if (persistenceQuiet) persistenceQuiet = false
            else send(IrcEvent.ServerText("*** " + tr(R.string.core_persistence_status,
                word(msg.params.getOrNull(1)), word(msg.params.getOrNull(2)))))
            // Asked after registering for push: the server pushes only while it keeps us
            // connected, so say how to turn that on.
            if (persistenceHintPending) {
                persistenceHintPending = false
                if (msg.params.getOrNull(2).equals("OFF", ignoreCase = true)) {
                    send(IrcEvent.ServerText("*** " + tr(R.string.core_persistence_push_hint)))
                }
            }
        }
    }
}
