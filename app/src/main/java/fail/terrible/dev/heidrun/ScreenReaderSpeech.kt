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
 * The words for an encrypted message's badge, also spoken before it when read aloud. +AGE is
 * forward secret only in a query: [inChannel], it shares one group key until someone leaves.
 */
internal fun encryptionPrefixRes(scheme: fail.terrible.dev.heidrun.crypto.E2eScheme, inChannel: Boolean = false): Int = when (scheme) {
    fail.terrible.dev.heidrun.crypto.E2eScheme.AGM -> R.string.chat_enc_agm_prefix
    fail.terrible.dev.heidrun.crypto.E2eScheme.AGE -> if (inChannel) R.string.chat_enc_agm_prefix else R.string.chat_enc_age_prefix
    fail.terrible.dev.heidrun.crypto.E2eScheme.BLOWFISH -> R.string.chat_enc_fish_prefix
    fail.terrible.dev.heidrun.crypto.E2eScheme.OTR -> R.string.chat_enc_otr_prefix
}

private val SPEECH_PLACEHOLDER = Regex("""\{(time|nick|message)\}""")

/** A notice's sender at the start of its line, "<NickServ> ", after the "* " some lines start with. */
private val NOTICE_SENDER = Regex("""^(\* )?<([^<>\s]+)> """)

/**
 * The line the screen reader reads aloud for a chat line. [from] is null for an event line,
 * [text] has its IRC formatting stripped already, and [time] is formatted the way the chat
 * shows it. A non-blank [template] lays out messages from people, filling {time}, {nick} and
 * {message} in one pass so a message that contains them is read as written. Actions and event
 * lines always follow [order] and [timePlace]. [nickStyle] and [timeStyle] are the chat's
 * brackets, kept around the nick and time, or null to leave them out.
 */
/**
 * Whether [cp], followed by [next], is an emoji: anything in the emoji planes, and an older symbol
 * (such as ⌚ or ❤) only when it's drawn as one, by default or with the emoji selector after it.
 * Symbols such as ✓, ★, ⌘ or ⬅ are left as text.
 */
private fun isEmojiPart(cp: Int, next: Int = -1): Boolean =
    cp in 0x1F000..0x1FAFF ||
        ((cp in 0x2300..0x23FF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF) &&
            (next == 0xFE0F || drawnAsEmoji(cp)))

/** Whether [cp] is drawn as an emoji by default; false where Android's ICU isn't there to say. */
private fun drawnAsEmoji(cp: Int): Boolean =
    runCatching { android.icu.lang.UCharacter.hasBinaryProperty(cp, android.icu.lang.UProperty.EMOJI_PRESENTATION) }.getOrDefault(false)

/** Joiners, variation selectors, skin tones and keycap marks, which say nothing on their own. */
private fun isEmojiModifier(cp: Int): Boolean =
    cp == 0x200D || cp == 0xFE0F || cp == 0xFE0E || cp == 0x20E3 || cp in 0x1F3FB..0x1F3FF

/**
 * [text] with each run of the same emoji said once and counted ("3 😂", which the screen reader
 * reads as "3 face with tears of joy" in its own language), or with emoji left out, for
 * [SpeechSymbols.COUNT] and [SpeechSymbols.DROP]. Screen readers read every one of a run.
 */
internal fun speakableSymbols(text: String, mode: SpeechSymbols): String {
    if (mode == SpeechSymbols.SCREEN_READER) return text
    val out = StringBuilder(text.length)
    // The emoji being gathered, with its skin tone and joined parts, and the run before it.
    val cluster = StringBuilder()
    var last: String? = null
    var repeat = 0
    var changed = false
    // Left out, an emoji takes one space beside it with it, and nothing else.
    var justDropped = false
    fun flushRun() {
        val c = last ?: return
        if (mode == SpeechSymbols.COUNT) out.append(if (repeat > 1) "$repeat $c" else c)
        else { changed = true; justDropped = true }
        last = null
        repeat = 0
    }
    fun endCluster() {
        if (cluster.isEmpty()) return
        val c = cluster.toString()
        cluster.setLength(0)
        if (c == last) { repeat++; changed = true } else { flushRun(); last = c; repeat = 1 }
    }
    var i = 0
    var joining = false
    fun nextAt(at: Int) = if (at < text.length) text.codePointAt(at) else -1
    fun emojiAt(at: Int): Boolean {
        if (at >= text.length) return false
        val c = text.codePointAt(at)
        return isEmojiPart(c, nextAt(at + Character.charCount(c)))
    }
    while (i < text.length) {
        val cp = text.codePointAt(i)
        i += Character.charCount(cp)
        when {
            cp == 0x200D -> { cluster.appendCodePoint(cp); joining = true }
            isEmojiModifier(cp) && cluster.isNotEmpty() -> cluster.appendCodePoint(cp)
            isEmojiPart(cp, nextAt(i)) -> {
                if (!joining) endCluster()
                cluster.appendCodePoint(cp)
                joining = false
            }
            else -> {
                endCluster()
                // A space between repeats doesn't break the run.
                if (cp == ' '.code && last != null && emojiAt(i)) continue
                flushRun()
                joining = false
                if (mode == SpeechSymbols.DROP && justDropped && cp == ' '.code && (out.isEmpty() || out.endsWith(' '))) {
                    justDropped = false
                    continue
                }
                justDropped = false
                out.appendCodePoint(cp)
            }
        }
    }
    endCluster()
    flushRun()
    if (!changed) return text
    // "done ✓"-style endings: no space left where the emoji was, unless the line ended in one.
    return if (mode == SpeechSymbols.DROP && text.lastOrNull()?.isWhitespace() != true) out.trimEnd().toString() else out.toString()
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
        // An event or notice line read as shown, "* bob has joined"; with brackets stripped, a
        // notice's sender as a nick is, "NickServ: hi".
        from == null -> if (nickStyle == null) NOTICE_SENDER.replace(text) { "${it.groupValues[1]}${it.groupValues[2]}: " } else text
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
 * A message's [reactions] in words, for what's said of it: the most used first, and you first
 * among those who reacted, as "you". Null with none.
 */
internal fun reactionsInWords(res: android.content.res.Resources, reactions: Map<String, Set<String>>, myNick: String?): String? {
    if (reactions.isEmpty()) return null
    val you = res.getString(R.string.chat_reaction_you)
    fun isMe(nick: String) = myNick != null && nick.equals(myNick, ignoreCase = true)
    val each = reactions.entries
        .sortedWith(compareByDescending<Map.Entry<String, Set<String>>> { it.value.size }.thenBy { it.key })
        .joinToString("; ") { (text, nicks) ->
            val names = nicks.sortedBy { !isMe(it) }.map { if (isMe(it)) you else it }
            res.getString(R.string.chat_reaction_cd, text, names.joinToString(", "))
        }
    return res.getString(R.string.chat_reactions_summary, each)
}

/**
 * [line] with what's said around it, as a message in the list says it: [before], such as
 * "[bot]", first, then the line, then each of [after], such as the display name, after a comma.
 */
internal fun saidAround(before: List<String>, line: String, after: List<String>): String =
    before.joinToString("") { it.trim() + " " } + line + after.joinToString("") { ", $it" }

/**
 * Whether a live line in the buffer in view is read aloud. [levelRead] is whether its kind is
 * read, by [UiSettings.speechLevels], or it mentions you. A connection alert, a drop or return
 * copied into every buffer, is read whatever the settings, as nothing else tells a blind user
 * the connection has gone.
 */
internal fun readsAloud(
    settings: UiSettings,
    isFromMe: Boolean,
    isConnAlert: Boolean,
    levelRead: Boolean,
): Boolean =
    isConnAlert || (settings.readMessagesAloud &&
        (!isFromMe || settings.readOwnMessagesAloud) && levelRead)
