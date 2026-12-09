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

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TtsSpeakerTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun anEngineThatCantStartHandsSpeechToTheScreenReader() {
        // With no engine to bind, Android says so before the engine is even returned.
        val speaker = TtsSpeaker(ctx)
        speaker.newEngine = { c, listener ->
            listener.onInit(TextToSpeech.ERROR)
            TextToSpeech(c) { }
        }
        speaker.speak("first")
        assertFalse(speaker.speak("second"))
    }
}
