/*
* HexDroidIRC - An IRC Client for Android
* Copyright (C) 2026 boxlabs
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

package com.boxlabs.hexdroid

/** The words for an encrypted message's badge, also spoken before it when read aloud. */
internal fun encryptionPrefixRes(scheme: com.boxlabs.hexdroid.crypto.E2eScheme): Int = when (scheme) {
    com.boxlabs.hexdroid.crypto.E2eScheme.AGM -> R.string.chat_enc_agm_prefix
    com.boxlabs.hexdroid.crypto.E2eScheme.AGE -> R.string.chat_enc_age_prefix
    com.boxlabs.hexdroid.crypto.E2eScheme.BLOWFISH -> R.string.chat_enc_fish_prefix
}

private val SPEECH_PLACEHOLDER = Regex("""\{(time|nick|message)\}""")

/**
 * The line the screen reader reads aloud for a chat line. [from] is null for an event line,
 * [text] has its IRC formatting stripped already, and [time] is formatted the way the chat
 * shows it. A non-blank [template] lays out messages from people, filling {time}, {nick} and
 * {message} in one pass so a message that contains them is read as written. Actions and event
 * lines always follow [order] and [timePlace]. [nickStyle] and [timeStyle] are the chat's
 * brackets, kept around the nick and time, or null to leave them out.
 */
private fun isEmojiPart(cp: Int): Boolean =
    cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp in 0x2300..0x23FF

/** Joiners, variation selectors, skin tones and keycap marks, which say nothing on their own. */
private fun isEmojiModifier(cp: Int): Boolean =
    cp == 0x200D || cp == 0xFE0F || cp == 0xFE0E || cp == 0x20E3 || cp in 0x1F3FB..0x1F3FF

/**
 * [text] with its emoji as short names ("face with tears of joy"), a run of the same one counted
 * ("3 face with tears of joy"), or left out, for [SpeechSymbols.NAMES] and [SpeechSymbols.DROP].
 * Screen readers' own emoji names are long and a braille display shows them in full.
 */
internal fun speakableSymbols(text: String, mode: SpeechSymbols): String {
    if (mode == SpeechSymbols.SCREEN_READER) return text
    val out = StringBuilder(text.length)
    var lastName: String? = null
    var repeat = 0
    fun flush() {
        val name = lastName ?: return
        if (mode == SpeechSymbols.NAMES) out.append(' ').append(if (repeat > 1) "$repeat $name" else name).append(' ')
        lastName = null
        repeat = 0
    }
    var i = 0
    var changed = false
    while (i < text.length) {
        val cp = text.codePointAt(i)
        i += Character.charCount(cp)
        when {
            isEmojiModifier(cp) -> changed = true
            isEmojiPart(cp) -> {
                changed = true
                val name = (Character.getName(cp) ?: "").lowercase()
                if (name == lastName) repeat++ else { flush(); lastName = name; repeat = 1 }
            }
            else -> { flush(); out.appendCodePoint(cp) }
        }
    }
    flush()
    if (!changed) return text
    return out.toString().replace(Regex(" {2,}"), " ").replace(Regex(" ([,.!?;:])"), "$1").trim()
}

internal fun spokenLine(
    from: String?,
    text: String,
    isAction: Boolean,
    time: String,
    order: SpeechOrder,
    timePlace: SpeechTime,
    template: String,
    nickStyle: NickStyle? = null,
    timeStyle: TimestampStyle? = null,
): String {
    val body = when {
        from == null -> text.trimStart('*', ' ')
        isAction -> "$from $text"
        template.isNotBlank() -> return SPEECH_PLACEHOLDER.replace(template) { match ->
            when (match.groupValues[1]) {
                "time" -> time
                "nick" -> from
                else -> text
            }
        }.trim()
        order == SpeechOrder.MESSAGE_FIRST -> "$text, ${nickStyle?.let { it.open + from + it.close } ?: from}"
        nickStyle != null -> "${nickStyle.open}$from${nickStyle.close} $text"
        else -> "$from: $text"
    }
    // Kept brackets read like the chat line, "[14:05:12] <alice> hi"; without them a comma
    // gives the screen reader a pause instead.
    val spokenTime = timeStyle?.let { it.open + time + it.close } ?: time
    val gap = if (timeStyle != null) " " else ", "
    return when (timePlace) {
        SpeechTime.OFF -> body
        SpeechTime.BEFORE -> "$spokenTime$gap$body"
        SpeechTime.AFTER -> "$body$gap$spokenTime"
    }
}

/**
 * Whether a live line in the buffer in view is read aloud. [from] is null for an event line.
 * A connection alert, a drop or return copied into every buffer, is read whatever the
 * settings, as nothing else tells a blind user the connection has gone.
 */
internal fun readsAloud(settings: UiSettings, from: String?, isFromMe: Boolean, isConnAlert: Boolean): Boolean =
    isConnAlert || (settings.readMessagesAloud &&
        (!isFromMe || settings.readOwnMessagesAloud) &&
        (from != null || settings.readEventsAloud))
