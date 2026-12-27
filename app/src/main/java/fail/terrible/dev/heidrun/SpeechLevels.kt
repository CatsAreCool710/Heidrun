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

/**
 * What a line is, for reading it aloud. Each kind is read or not on its own; mentions always
 * are. Named after irssi's message levels, so /set speech_levels takes the names irssi users
 * know, along with irssi's other spellings in [aliases]. [readByDefault] is a fresh install's.
 */
enum class SpeechLevel(val readByDefault: Boolean, vararg val aliases: String) {
    PUBLIC(true, "CHANNEL"),
    MSGS(true, "PRIVATE", "QUERY"),
    ACTIONS(true),
    NOTICES(true),
    PUBNOTICES(true),
    SNOTES(true, "SNOTICES"),
    CTCPS(true),
    WALLOPS(true),
    INVITES(true),
    DCC(true, "DCCMSGS"),
    /** The server's replies: WHOIS, the message of the day, and the rest of what it sends. */
    CRAP(true, "SERVER"),
    /** Heidrun's own notices and errors, such as connecting and what went wrong. */
    CLIENTNOTICES(true, "CLIENTNOTICE", "CLIENTERROR", "CLIENTERRORS"),
    /** Heidrun's minor notes about people, such as going away or changing host. */
    CLIENTCRAP(false),
    JOINS(false),
    PARTS(false),
    QUITS(false),
    NICKS(false),
    KICKS(false),
    MODES(false),
    TOPICS(false),
}

/** The levels a fresh install reads aloud. */
val DEFAULT_SPEECH_LEVELS: Set<SpeechLevel> = SpeechLevel.entries.filter { it.readByDefault }.toSet()

/** The channel events, the kinds most often kept quiet. */
val EVENT_SPEECH_LEVELS: Set<SpeechLevel> = setOf(
    SpeechLevel.JOINS, SpeechLevel.PARTS, SpeechLevel.QUITS, SpeechLevel.NICKS,
    SpeechLevel.KICKS, SpeechLevel.MODES, SpeechLevel.TOPICS,
)

/** The level [word] names, in any case: its own name, irssi's, or the name without its last S (JOIN). */
internal fun speechLevelNamed(word: String): SpeechLevel? {
    val w = word.trim().uppercase()
    if (w.isEmpty()) return null
    return SpeechLevel.entries.firstOrNull { l ->
        l.name == w || l.name == w + "S" || w in l.aliases
    }
}

/**
 * [current] changed by a level setting in irssi's form: `+JOINS -QUITS` adds and removes, plain
 * names replace the whole set, and ALL, NONE and DEFAULT stand for those sets. Null when a word
 * names no level.
 */
internal fun changeSpeechLevels(current: Set<SpeechLevel>, words: String): Set<SpeechLevel>? {
    val parts = words.split(Regex("[\\s,]+")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return null
    // Plain names say what is read; with any + or - they change what is read now.
    var out = if (parts.any { it.startsWith("+") || it.startsWith("-") }) current else emptySet()
    for (p in parts) {
        val sign = p.firstOrNull()?.takeIf { it == '+' || it == '-' }
        val name = if (sign != null) p.drop(1) else p
        val named: Set<SpeechLevel> = when (name.uppercase()) {
            "ALL" -> SpeechLevel.entries.toSet()
            "NONE" -> emptySet()
            "DEFAULT" -> DEFAULT_SPEECH_LEVELS
            "EVENTS" -> EVENT_SPEECH_LEVELS
            else -> setOf(speechLevelNamed(name) ?: return null)
        }
        out = when {
            sign == '-' -> out - named
            name.equals("NONE", ignoreCase = true) -> emptySet()
            else -> out + named
        }
    }
    return out
}

/** [levels] as saved and shown: their names in order, or NONE. */
internal fun speechLevelsText(levels: Set<SpeechLevel>): String =
    SpeechLevel.entries.filter { it in levels }.joinToString(" ") { it.name }.ifEmpty { "NONE" }

/** The saved form back as levels, leaving out any name a later version no longer has. */
internal fun parseSpeechLevels(text: String): Set<SpeechLevel> =
    text.split(Regex("[\\s,]+")).mapNotNull { speechLevelNamed(it) }.toSet()

/**
 * The levels matching the switches before there were levels: events read or not, with some
 * kinds left out, and notices and server notices each on or off.
 */
internal fun legacySpeechLevels(
    readEvents: Boolean,
    eventsOff: Set<String>,
    readNotices: Boolean,
    readServerNotices: Boolean,
): Set<SpeechLevel> {
    val byKind = mapOf(
        "join" to SpeechLevel.JOINS, "part" to SpeechLevel.PARTS, "quit" to SpeechLevel.QUITS,
        "nick" to SpeechLevel.NICKS, "topic" to SpeechLevel.TOPICS, "kick" to SpeechLevel.KICKS,
        "mode" to SpeechLevel.MODES,
    )
    var out = DEFAULT_SPEECH_LEVELS
    // Events read also read Heidrun's notes about people.
    if (readEvents) out = out + SpeechLevel.CLIENTCRAP + byKind.filterKeys { it !in eventsOff }.values
    if (!readNotices) out = out - SpeechLevel.NOTICES - SpeechLevel.PUBNOTICES
    if (!readServerNotices) out = out - SpeechLevel.SNOTES
    return out
}

/**
 * The level of a line in [buffer]. [kind] is what its handler says it is; a line without one is
 * placed by its sender and where it lands: a person's message, the server's text, or one of
 * Heidrun's notices (in the server buffer) or notes (elsewhere).
 */
internal fun speechLevelOf(
    kind: String?,
    from: String?,
    isAction: Boolean,
    buffer: String,
    isChannel: Boolean,
    isLocal: Boolean,
): SpeechLevel = when (kind) {
    "join", "ownjoin" -> SpeechLevel.JOINS
    "part" -> SpeechLevel.PARTS
    "quit" -> SpeechLevel.QUITS
    "nick" -> SpeechLevel.NICKS
    "topic", "topicjoin", "topicauto" -> SpeechLevel.TOPICS
    "kick" -> SpeechLevel.KICKS
    "mode" -> SpeechLevel.MODES
    "notice" -> SpeechLevel.NOTICES
    "pubnotice" -> SpeechLevel.PUBNOTICES
    "snotice" -> SpeechLevel.SNOTES
    "ctcp" -> SpeechLevel.CTCPS
    "wallops" -> SpeechLevel.WALLOPS
    "invite" -> SpeechLevel.INVITES
    "dcc" -> SpeechLevel.DCC
    // The server's reply shown in a channel too, such as an error: read as it is in the server buffer.
    // So is the topic /topic asks for.
    "server", "topicreply" -> SpeechLevel.CRAP
    else -> when {
        from == "DCC" || buffer.startsWith("DCCCHAT:") -> SpeechLevel.DCC
        from == "CLIENT" || from == "ERROR" || from == "AUTH" -> SpeechLevel.CLIENTNOTICES
        from != null -> when {
            isAction -> SpeechLevel.ACTIONS
            isChannel -> SpeechLevel.PUBLIC
            else -> SpeechLevel.MSGS
        }
        buffer == "*server*" -> if (isLocal) SpeechLevel.CLIENTNOTICES else SpeechLevel.CRAP
        isLocal -> SpeechLevel.CLIENTCRAP
        else -> SpeechLevel.CRAP
    }
}
