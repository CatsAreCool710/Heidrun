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

import androidx.lifecycle.viewModelScope
import fail.terrible.dev.heidrun.data.ChannelSpeech
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale

/*
 * Speech commands, for using Heidrun by ear:
 * turning reading aloud on and off, speaking, stopping, reading back, and quick facts read out.
 */

/**
 * The text-to-speech engine stops reading a buffer when you leave it, whether or not anything is
 * said in the next one, so the old one isn't read on in its place.
 */
internal fun IrcViewModel.launchSpeechFollowsBuffer() {
    viewModelScope.launch {
        _state.map { it.selectedBuffer }.distinctUntilChanged().collect { key ->
            if (key.isNotBlank()) ttsSpeaker.bufferChanged(key)
        }
    }
}

/**
 * Try voice, in Settings: a line in Heidrun's own voice, with its engine, voice, speed, pitch and
 * volume as they're set, said at once in place of anything it was reading. False when the engine
 * can't be used right now, so Settings can say so.
 */
internal fun IrcViewModel.tryVoice(): Boolean {
    val text = appContext.getString(R.string.tts_try_sample)
    ttsSpeaker.choices = _state.value.settings.speech
    val note = IrcViewModel.SpeechNote(System.currentTimeMillis(), "voice, tried", text)
    val ok = ttsSpeaker.speak(text, interrupt = true, onStart = { noteSaid(note) })
    if (ok) keepSpeechNote(note) else noteSpeech("voice tried, couldn't start", text)
    return ok
}

/**
 * Whether lines are read aloud now with Heidrun not open, by Read aloud when Heidrun isn't open:
 * it's on, Heidrun isn't in front, the phone isn't locked unless Also while the phone is locked
 * is on, and no call is ringing or on. Read with Heidrun's voice, whichever Speak with is, as a
 * screen reader only speaks for the app on screen.
 */
internal fun IrcViewModel.readsWhileAway(): Boolean {
    val s = _state.value.settings.speech
    return s.inBackground && !AppVisibility.isForeground && (s.whileLocked || !phoneLocked()) && !onACall()
}

/**
 * Whether a call is ringing or on, a phone call or one in another app, as the phone's audio mode
 * says: anything but normal. No permission is needed to ask.
 */
internal fun IrcViewModel.onACall(): Boolean =
    (runCatching { appContext.getSystemService(android.media.AudioManager::class.java)?.mode }.getOrNull()
        ?: android.media.AudioManager.MODE_NORMAL) > android.media.AudioManager.MODE_NORMAL

/** Whether the phone is locked, its lock screen showing. */
internal fun IrcViewModel.phoneLocked(): Boolean =
    runCatching { appContext.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked }.getOrNull() == true

/**
 * Says again the [n]th last thing read aloud, 1 the last, wherever it came from: any buffer, an
 * alert, a command's answer or a script. A repeat doesn't count as one itself. Null once it's
 * being said, or why there's nothing to say.
 */
internal fun IrcViewModel.sayAgain(n: Int = 1): String? {
    val said = synchronized(speechNotes) { speechNotes.filter { it.said } }
    val note = said.getOrNull(said.size - n)
        ?: return if (said.isEmpty()) appContext.getString(R.string.speech_again_none)
        else appContext.getString(R.string.speech_again_far, said.size)
    speakNow(note.text, interrupt = true, repeat = true)
    return null
}

/** Repeat last speech, the key and the message field's action: says it, or shows that there's nothing yet. */
fun IrcViewModel.repeatLastSpeech() {
    sayAgain()?.let { toastText(it) }
}

/** The commands handled here. */
internal val SPEECH_COMMANDS = setOf(
    "ftts", "tts", "ttsrate", "ttspitch", "speak", "stfu", "last", "again", "catchup", "unread",
    "speechignore", "speechunignore", "count", "lag", "typing", "spell",
)

/** Whether /speechignore's [entries] leave out a line from [from] in [bufferName]. Lines without a sender always read. */
internal fun speechIgnores(entries: Collection<String>, from: String?, bufferName: String): Boolean =
    from != null && entries.any { it.equals(from, ignoreCase = true) || it.equals(bufferName, ignoreCase = true) }

/** [word] one character at a time, for /spell. */
internal fun spellOut(word: String): String = word.toList().joinToString(" ")

/** "/last [#chan] [n]": the buffer named, if any, and which line back (1 is the newest). */
internal fun parseLastArgs(args: String): Pair<String?, Int> {
    var target: String? = null
    var n = 1
    for (w in args.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }) {
        val num = w.toIntOrNull()
        if (num != null) n = num.coerceIn(1, 100) else target = w
    }
    return target to n
}

/** The speed or pitch from [text], within [range], or null. */
internal fun parseVoiceValue(text: String, range: ClosedFloatingPointRange<Float>): Float? =
    text.trim().replace(',', '.').toFloatOrNull()?.takeIf { it in range }

/**
 * Runs the speech command [cmd] with [args] in [currentKey]. Returns a line to show there (read
 * aloud as a command's result), or null when it has already said what it had to.
 */
internal fun IrcViewModel.speechCommand(cmd: String, args: String, currentKey: String): String? {
    val st = _state.value
    val s = st.settings
    val a = args.trim()
    val netId = splitKey(currentKey).first
    fun str(id: Int, vararg f: Any) = appContext.getString(id, *f)
    return when (cmd) {
        "ftts" -> when (a.lowercase(Locale.ROOT)) {
            "here" -> {
                val p = channelPrefsFor(currentKey)
                val all = p.speech == ChannelSpeech.ALL
                setChannelPrefs(currentKey, p.copy(speech = if (all) null else ChannelSpeech.ALL))
                str(if (all) R.string.speech_ftts_here_default else R.string.speech_ftts_here_all)
            }
            "on", "off", "" -> {
                val on = when (a.lowercase(Locale.ROOT)) { "on" -> true; "off" -> false; else -> !s.readMessagesAloud }
                updateSettings { copy(readMessagesAloud = on) }
                str(if (on) R.string.speech_ftts_on else R.string.speech_ftts_off)
            }
            else -> str(R.string.cmd_ftts)
        }
        "tts" -> when (a.lowercase(Locale.ROOT)) {
            "voice" -> { updateSettings { copy(speechEngine = SpeechEngine.TEXT_TO_SPEECH) }; str(R.string.speech_engine_voice) }
            "reader" -> { updateSettings { copy(speechEngine = SpeechEngine.SCREEN_READER) }; str(R.string.speech_engine_reader) }
            // Read aloud when Heidrun isn't open: on or off, or with neither, which it is.
            "background", "background on", "background off" -> {
                val on = when (a.lowercase(Locale.ROOT).substringAfter(' ', "")) { "on" -> true; "off" -> false; else -> s.speech.inBackground }
                if (on != s.speech.inBackground) updateSettings { copy(speech = speech.copy(inBackground = on)) }
                str(if (on) R.string.speech_background_on else R.string.speech_background_off)
            }
            else -> commandProblem(R.string.speech_tts_usage)
        }
        "ttsrate" -> parseVoiceValue(a, 0.5f..3f)?.let { v ->
            updateSettings { copy(speech = speech.copy(rate = v)) }
            str(R.string.speech_rate_set, v.toString())
        } ?: commandProblem(R.string.speech_rate_usage)
        "ttspitch" -> parseVoiceValue(a, 0.5f..2f)?.let { v ->
            updateSettings { copy(speech = speech.copy(pitch = v)) }
            str(R.string.speech_pitch_set, v.toString())
        } ?: commandProblem(R.string.speech_pitch_usage)
        "speak" -> if (a.isEmpty()) commandProblem(R.string.speech_speak_usage) else { speakNow(a, interrupt = true); null }
        "stfu" -> { stopSpeaking(); null }
        "last" -> {
            val (target, n) = parseLastArgs(a)
            val key = target?.let { resolveBufferKey(netId, it) } ?: currentKey
            val lines = st.buffers[key]?.messages.orEmpty().filter { it.text.isNotBlank() }
            val m = lines.getOrNull(lines.size - n) ?: return str(R.string.speech_nothing)
            speakNow(reviewSpeech(m, key), interrupt = true)
            null
        }
        "again" -> {
            val n = if (a.isEmpty()) 1 else a.toIntOrNull()?.takeIf { it > 0 }
            // Said as a repeat too, so an answer isn't the last thing said next time.
            (if (n == null) str(R.string.cmd_again) else sayAgain(n))?.also { speakNow(it, interrupt = true, repeat = true) }
        }
        "catchup" -> {
            val n = a.toIntOrNull()?.coerceIn(1, 200) ?: 20
            val buf = st.buffers[currentKey] ?: return str(R.string.speech_no_unread)
            // Oldest first, from the first unread, up to n lines. The buffer on screen counts no
            // unread, so this goes by the unread divider, as the screen shows it.
            val from = firstUnreadAt(buf.messages, buf.lastReadTimestamp, buf.unread)
            if (from < 0) return str(R.string.speech_no_unread)
            val lines = buf.messages.drop(from).filter { it.text.isNotBlank() }.take(n)
            if (lines.isEmpty()) return str(R.string.speech_no_unread)
            // The first in place of what was being read; the rest after it.
            lines.forEachIndexed { i, m -> speakNow(reviewSpeech(m, currentKey), interrupt = i == 0) }
            null
        }
        "unread" -> { speakUnreadSummary(); null }
        // With no name, or one that isn't a nick or channel, what's left out now.
        "speechignore" -> if (a.isEmpty() || !isIrcName(a)) speechIgnoreList() else {
            updateSettings { copy(speechIgnore = speechIgnore.filterNot { it.equals(a, ignoreCase = true) } + a) }
            str(R.string.speech_ignored, a)
        }
        "speechunignore" -> if (a.isEmpty()) speechIgnoreList() else {
            updateSettings { copy(speechIgnore = speechIgnore.filterNot { it.equals(a, ignoreCase = true) }) }
            str(R.string.speech_unignored, a)
        }
        "count" -> {
            val nicks = st.nicklists[currentKey] ?: return str(R.string.speech_count_none)
            val ops = nicks.count { it.firstOrNull() in setOf('~', '&', '@', '%') }
            val voiced = nicks.count { it.firstOrNull() == '+' }
            str(R.string.speech_count, nicks.size, ops, voiced)
        }
        "lag" -> st.connections[netId]?.lagMs?.let { ms ->
            str(R.string.lag_spoken, String.format(Locale.getDefault(), "%.1f", ms / 1000f))
        } ?: str(R.string.lag_not_measured)
        "typing" -> st.buffers[currentKey]?.typingNicks.orEmpty().let {
            if (it.isEmpty()) str(R.string.speech_typing_none) else str(R.string.speech_typing, it.joinToString(", "))
        }
        "spell" -> {
            val word = a.ifEmpty {
                val me = st.connections[netId]?.myNick ?: st.myNick
                st.buffers[currentKey]?.messages?.lastOrNull { it.from != null && !it.from.equals(me, ignoreCase = true) }?.from.orEmpty()
            }
            if (word.isEmpty()) str(R.string.speech_nothing) else { speakNow(spellOut(word), interrupt = true); null }
        }
        else -> null
    }
}

/** What /speechignore leaves out, or that nothing is, with how to leave something out. */
private fun IrcViewModel.speechIgnoreList(): String {
    val list = _state.value.settings.speechIgnore
    return if (list.isEmpty()) appContext.getString(R.string.speech_ignore_none)
    else appContext.getString(R.string.speech_ignore_list, list.joinToString(", "))
}
