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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** The voices offered in Settings, named so a screen reader can tell them apart. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TtsVoicesTest {
    private fun voice(name: String, locale: Locale, network: Boolean = false, features: Set<String> = emptySet()) =
        Voice(name, locale, Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, network, features)

    private val label = { language: String, own: String, online: Boolean -> "$language, $own" + if (online) ", needs internet" else "" }

    @Test
    fun aVoiceIsNamedByItsLanguageAndItsOwnPart() {
        assertEquals("iob", voiceOwnName(voice("en-us-x-iob-local", Locale.US)))
        assertEquals("iob", voiceOwnName(voice("en-us-x-iob-network", Locale.US)))
        assertEquals("SMTf00", voiceOwnName(voice("en-US-SMTf00", Locale.US)))
        assertEquals("rjs", voiceOwnName(voice("en_GB-x-rjs-local", Locale.UK)))
        // Nothing past the language: the whole name, rather than nothing.
        assertEquals("de-DE", voiceOwnName(voice("de-DE", Locale.GERMANY)))
        assertEquals("Alex", voiceOwnName(voice("Alex", Locale.US)))
    }

    @Test
    fun voicesReadApartInTheAppsLanguageFirst() {
        val choices = voiceChoices(
            listOf(
                voice("fr-fr-x-frd-local", Locale.FRANCE),
                voice("en-us-x-iob-network", Locale.US, network = true),
                voice("en-us-x-iob-local", Locale.US),
                voice("en-gb-x-rjs-local", Locale.UK),
                // Listed by the engine, not yet downloaded: it can't speak until it is.
                voice("en-us-x-tpd-local", Locale.US, features = setOf(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)),
            ),
            Locale.UK, label,
        )
        assertEquals(
            listOf(
                "en-gb-x-rjs-local" to "English (United Kingdom), rjs",
                "en-us-x-iob-local" to "English (United States), iob",
                "en-us-x-iob-network" to "English (United States), iob, needs internet",
                "fr-fr-x-frd-local" to "French (France), frd",
            ),
            choices,
        )
        // And in the app's language: French first, its name in French.
        val inFrench = voiceChoices(listOf(voice("en-gb-x-rjs-local", Locale.UK), voice("fr-fr-x-frd-local", Locale.FRANCE)), Locale.FRANCE, label)
        assertEquals("fr-fr-x-frd-local" to "français (France), frd", inFrench.first())
    }

    @Test
    fun twoVoicesThatWouldReadTheSameAreToldApart() {
        val choices = voiceChoices(
            listOf(voice("en-US-language", Locale.US), voice("en_US-language", Locale.US)),
            Locale.US, label,
        )
        assertEquals(2, choices.map { it.second }.distinct().size)
        assertTrue(choices.all { (name, l) -> name in l })
    }

    @Test
    fun theVoiceSettingsShowWithTextToSpeech() {
        assertFalse(showsTtsVoiceSettings(UiSettings()))
        assertTrue(showsTtsVoiceSettings(UiSettings(speechEngine = SpeechEngine.TEXT_TO_SPEECH)))
        // And with Read aloud when Heidrun isn't open, which speaks with it whichever Speak with is.
        assertTrue(showsTtsVoiceSettings(UiSettings(speech = SpeechChoices(inBackground = true))))
    }
}
