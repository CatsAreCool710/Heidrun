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

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.text.Collator
import java.util.Locale

/**
 * Whether Settings shows Heidrun's own voice: its engine, voice, speed, pitch and volume. They're
 * used only while it speaks, so they're shown only then: with Speak with Text-to-speech, or with
 * Read aloud when Heidrun isn't open, which speaks with it either way. The screen reader keeps
 * its own.
 */
internal fun showsTtsVoiceSettings(s: UiSettings): Boolean =
    s.speechEngine == SpeechEngine.TEXT_TO_SPEECH || s.speech.inBackground

/**
 * [voice]'s own part of its name, past its language: "iob" of Google's "en-us-x-iob-local", or
 * "SMTf00" of Samsung's "en-US-SMTf00". The whole name when it has no such part.
 */
internal fun voiceOwnName(voice: Voice): String {
    val locale = voice.locale
    var n = voice.name
    val prefix = listOfNotNull(locale?.toLanguageTag(), locale?.toString())
        .filter { it.isNotEmpty() }
        .flatMap { listOf(it, it.replace('-', '_'), it.replace('_', '-')) }
        .firstOrNull { n.startsWith(it, ignoreCase = true) }
    if (prefix != null) n = n.substring(prefix.length)
    n = n.trimStart('-', '_')
    if (n.startsWith("x-", ignoreCase = true)) n = n.substring(2)
    for (end in listOf("-local", "-network", "_local", "_network")) {
        if (n.endsWith(end, ignoreCase = true)) { n = n.dropLast(end.length); break }
    }
    return n.trim('-', '_').ifBlank { voice.name }
}

/**
 * [voices] to choose from, as each voice's name and a label a screen reader can tell from the
 * others: its language in [inLanguage], its own part of its name, and whether it needs the
 * internet, put together by [label]. Voices not yet downloaded are left out. Those in
 * [inLanguage]'s language come first, then the rest by label; two that would read the same are
 * told apart by their whole names.
 */
internal fun voiceChoices(
    voices: Collection<Voice>,
    inLanguage: Locale,
    label: (language: String, own: String, needsInternet: Boolean) -> String,
): List<Pair<String, String>> {
    val usable = voices.filter { v ->
        TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in runCatching { v.features.orEmpty() }.getOrDefault(emptySet())
    }
    val named = usable.map { v ->
        val language = v.locale?.getDisplayName(inLanguage)?.takeIf { it.isNotBlank() } ?: v.name
        v to label(language, voiceOwnName(v), v.isNetworkConnectionRequired)
    }
    val same = named.groupingBy { it.second }.eachCount()
    val collator = Collator.getInstance(inLanguage)
    return named
        .map { (v, l) -> v to (if ((same[l] ?: 0) > 1) "$l (${v.name})" else l) }
        .sortedWith(
            compareBy<Pair<Voice, String>> { it.first.locale?.language != inLanguage.language }
                .thenComparator { a, b -> collator.compare(a.second, b.second) }
        )
        .map { (v, l) -> v.name to l }
}
