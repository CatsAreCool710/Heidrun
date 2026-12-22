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

// What a recognised server notice does beyond its line: its sound and notification, as Server
// notices has them for its kind, and the short wording it's read with.

/** Each kind's name, as Server notices lists it and as its line is read. */
internal val ServerNoteKind.labelRes: Int
    get() = when (this) {
        ServerNoteKind.CONNECT -> R.string.snote_kind_connect
        ServerNoteKind.EXIT -> R.string.snote_kind_exit
        ServerNoteKind.NICK -> R.string.snote_kind_nick
        ServerNoteKind.OPER -> R.string.snote_kind_oper
        ServerNoteKind.OPER_FAILED -> R.string.snote_kind_oper_failed
        ServerNoteKind.KILL -> R.string.snote_kind_kill
        ServerNoteKind.BAN -> R.string.snote_kind_ban
        ServerNoteKind.UNBAN -> R.string.snote_kind_unban
        ServerNoteKind.NETSPLIT -> R.string.snote_kind_netsplit
        ServerNoteKind.LINK -> R.string.snote_kind_link
        ServerNoteKind.FLOOD -> R.string.snote_kind_flood
        ServerNoteKind.OVERRIDE -> R.string.snote_kind_override
        ServerNoteKind.WHOIS -> R.string.snote_kind_whois
        ServerNoteKind.REHASH -> R.string.snote_kind_rehash
        ServerNoteKind.OTHER -> R.string.snote_title
    }

/** Its sound: people arriving and leaving, trouble, a netsplit as in a channel, or the rest. */
internal val ServerNoteKind.sound: AppSound
    get() = when (this) {
        ServerNoteKind.CONNECT -> AppSound.SNOTE_CONNECT
        ServerNoteKind.EXIT -> AppSound.SNOTE_EXIT
        ServerNoteKind.NETSPLIT -> AppSound.NETSPLIT
        ServerNoteKind.KILL, ServerNoteKind.BAN, ServerNoteKind.OPER_FAILED, ServerNoteKind.FLOOD,
        ServerNoteKind.OVERRIDE -> AppSound.SNOTE_ALERT
        else -> AppSound.SNOTE
    }

/**
 * How [note] is read: its kind, then who or what and why, such as "Kill: spammer, by alice,
 * Spamming"; a nick change as "alice is now bob". The notice's own words where it gives no more.
 */
internal fun IrcViewModel.serverNoteSpoken(note: ServerNote): String {
    if (note.kind == ServerNoteKind.NICK && note.nick != null && note.target != null) {
        return appContext.getString(R.string.snote_said_nick, note.nick, note.target)
    }
    val label = appContext.getString(note.kind.labelRes)
    val subject = note.nick
        ?: listOfNotNull(note.banType, note.mask).joinToString(" ").ifBlank { null }
        ?: note.target
        ?: return "$label: ${note.text}"
    val parts = listOfNotNull(subject, note.by?.let { appContext.getString(R.string.snote_said_by, it) }, note.reason)
    return "$label: " + parts.joinToString(", ")
}

/**
 * A live server notice of a kind Server notices lists: its sound and notification, as set. Muting
 * the server buffer keeps both quiet, as it does its other lines.
 */
internal fun IrcViewModel.onServerNote(netId: String, note: ServerNote) {
    val s = _state.value.settings
    val key = note.kind.key
    val sound = note.kind.sound
    val label = appContext.getString(note.kind.labelRes)
    val wantSound = key in s.snoteSound && !isBufferMuted(serverKey(netId))
    // One answer from the sound gate, for the sound and the notification alike.
    val verdict = lazy { askSoundGate(sound) }
    if (wantSound) playAppSound(sound, label, gate = { verdict.value })
    else noteSound(sound.name, if (key !in s.snoteSound) "not played: $key's sound is off in Server notices" else "not played: the server buffer is muted")
    if (key in s.snoteNotify) {
        // Whether the sound just played, so the notification needn't sound too, and whether it
        // vibrated in the background, so the notification needn't vibrate.
        val sounded = wantSound && s.appSoundsEnabled && sound.toggle !in s.appSoundsOff &&
            (AppVisibility.isForeground || backgroundSoundsOn()) && !dndHoldsSound(sound, label)
        val buzzed = wantSound && vibratesInBackground(sound) && !dndHoldsSound(sound, label)
        alert(
            AlertEvent.SERVER_NOTICE, netId,
            title = appContext.getString(R.string.alert_snote_title, label, networkDisplayName(netId)),
            text = serverNoteSpoken(note),
            key = key + "|" + (note.nick ?: note.mask ?: note.target ?: ""),
            buffer = "*server*",
            inAppSound = false,
            sounded = sounded,
            buzzed = buzzed,
            gate = { verdict.value },
        )
    }
}
