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

package fail.terrible.dev.heidrun.ui

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.SpeechStream
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.showToast
import fail.terrible.dev.heidrun.voiceChoices
import kotlin.math.roundToInt

/** What text-to-speech offers: the engines installed, by package and name, and one engine's voices. */
internal class TtsCatalog(
    val engines: List<Pair<String, String>>,
    val defaultEngine: String?,
    val voices: List<Voice>,
    val defaultVoice: Voice?,
)

/**
 * The engines installed and [engine]'s voices, blank for the phone's default engine, or null
 * until that engine has started. It's started for this alone, and let go once they're read.
 */
@Composable
internal fun rememberTtsCatalog(engine: String): TtsCatalog? {
    val ctx = LocalContext.current.applicationContext
    var catalog by remember(engine) { mutableStateOf<TtsCatalog?>(null) }
    DisposableEffect(engine) {
        var tts: TextToSpeech? = null
        var early: Int? = null
        fun read(t: TextToSpeech, status: Int) {
            val ok = status == TextToSpeech.SUCCESS
            catalog = TtsCatalog(
                engines = runCatching { t.engines.map { it.name to it.label } }.getOrDefault(emptyList()),
                defaultEngine = runCatching { t.defaultEngine }.getOrNull(),
                voices = if (ok) runCatching { t.voices?.toList() }.getOrNull().orEmpty() else emptyList(),
                defaultVoice = if (ok) runCatching { t.defaultVoice }.getOrNull() else null,
            )
            runCatching { t.shutdown() }
            tts = null
        }
        // With no engine to bind, Android says so before the engine is returned.
        val started = runCatching {
            TextToSpeech(ctx, { status -> val t = tts; if (t == null) early = status else read(t, status) }, engine.ifEmpty { null })
        }.getOrNull()
        tts = started
        if (started != null) early?.let { read(started, it) }
        else catalog = TtsCatalog(emptyList(), null, emptyList(), null)
        onDispose { runCatching { tts?.shutdown() } }
    }
    return catalog
}

/**
 * Text-to-speech's engine and voice, for Heidrun's own voice: the phone's default or another
 * engine installed, and that engine's default voice or one of its others. Choosing another
 * engine goes back to its default voice, as the voices are each engine's own.
 */
@Composable
internal fun TtsEngineAndVoice(s: UiSettings, onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    val catalog = rememberTtsCatalog(s.speech.engine)
    val appLocale = LocalConfiguration.current.locales[0]
    val engines = catalog?.engines.orEmpty()
    val defaultEngineName = engines.firstOrNull { it.first == catalog?.defaultEngine }?.second
    val phoneDefault = if (defaultEngineName != null) stringResource(R.string.tts_engine_phone_default_named, defaultEngineName)
        else stringResource(R.string.tts_engine_phone_default)
    val engineChoices = listOf("" to phoneDefault) + engines
        .sortedBy { it.second.lowercase(appLocale) }
        // One not listed, before they're read or since it's uninstalled, shows by its package.
        .let { list -> if (s.speech.engine.isNotEmpty() && list.none { it.first == s.speech.engine }) list + (s.speech.engine to s.speech.engine) else list }

    val withInternet = stringResource(R.string.tts_voice_label_online)
    val plain = stringResource(R.string.tts_voice_label)
    val label = { language: String, own: String, online: Boolean ->
        String.format(appLocale, if (online) withInternet else plain, language, own)
    }
    val voices = voiceChoices(catalog?.voices.orEmpty(), appLocale, label)
    val defaultVoiceLabel = catalog?.defaultVoice?.let { d -> voiceChoices(listOf(d), appLocale, label).firstOrNull()?.second }
    val engineDefault = if (defaultVoiceLabel != null) stringResource(R.string.tts_voice_engine_default_named, defaultVoiceLabel)
        else stringResource(R.string.tts_voice_engine_default)
    val voicePicks = listOf("" to engineDefault) + voices
        // A voice not listed, before they're read or since it's gone, shows by its name.
        .let { list -> if (s.speech.voice.isNotEmpty() && list.none { it.first == s.speech.voice }) list + (s.speech.voice to s.speech.voice) else list }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_tts_engine),
            choices = engineChoices,
            current = s.speech.engine,
        ) { v -> onUpdate { copy(speech = speech.copy(engine = v, voice = if (v == speech.engine) speech.voice else "")) } }
        Text(stringResource(R.string.setting_tts_engine_desc), style = MaterialTheme.typography.bodySmall)
    }
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_tts_voice),
            choices = voicePicks,
            current = s.speech.voice,
        ) { v -> onUpdate { copy(speech = speech.copy(voice = v)) } }
        Text(stringResource(R.string.setting_tts_voice_desc), style = MaterialTheme.typography.bodySmall)
    }
    }
}

/**
 * Try voice: a line said at once in Heidrun's own voice, with these settings. [onTry] is false
 * when the engine can't start, which is said where you are.
 */
@Composable
internal fun TryVoiceButton(onTry: () -> Boolean) {
    val ctx = LocalContext.current
    val failed = stringResource(R.string.tts_try_failed)
    Column(Modifier.fillMaxWidth()) {
        KitButton(label = stringResource(R.string.setting_try_voice), onClick = { if (!onTry()) showToast(ctx, failed) })
        Text(stringResource(R.string.setting_try_voice_desc), style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * How loud Heidrun's own voice is, and the volume it follows: the accessibility volume, as the
 * screen reader's, or the media volume.
 */
@Composable
internal fun VoiceVolume(s: UiSettings, onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    val volumeName = stringResource(R.string.setting_voice_volume)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_voice_volume_follows),
            choices = listOf(
                SpeechStream.ACCESSIBILITY to stringResource(R.string.sound_stream_accessibility),
                SpeechStream.MEDIA to stringResource(R.string.sound_stream_media),
            ),
            current = s.speech.stream,
        ) { v -> onUpdate { copy(speech = speech.copy(stream = v)) } }
        Text(
            stringResource(if (s.speech.stream == SpeechStream.MEDIA) R.string.sound_stream_media_desc else R.string.sound_stream_accessibility_desc),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    Column(Modifier.fillMaxWidth()) {
        Text(volumeName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics {})
        RemoteSafeSlider(s.speech.volume, { v -> onUpdate { copy(speech = speech.copy(volume = ((v * 10).roundToInt() / 10f).coerceIn(0.1f, 1f))) } },
            0.1f..1f, 0.1f, volumeName, "${(s.speech.volume * 100).roundToInt()}%", steps = 8)
        Text(stringResource(R.string.setting_voice_volume_desc), style = MaterialTheme.typography.bodySmall)
    }
    }
}
