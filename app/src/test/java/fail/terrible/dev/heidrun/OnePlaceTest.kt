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

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * What's done one way in one place stays there: copying (copyText, which marks secrets
 * sensitive), telling the user (feedback and LocalFeedback, not toasts), and background work
 * (launchLogged, which logs a failure rather than dropping it).
 */
class OnePlaceTest {

    private val src = File("src/main/java/fail/terrible/dev/heidrun")

    private fun count(pattern: Regex): Map<String, Int> =
        src.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .associate { it.relativeTo(src).invariantSeparatorsPath to pattern.findAll(it.readText()).count() }
            .filterValues { it > 0 }

    @Test
    fun clipboardIsWrittenByCopyText() {
        assertEquals(mapOf("ui/kit/KitFeedback.kt" to 1), count(Regex("""setPrimaryClip|setClipEntry""")))
    }

    /** Feedback in the background and copyText's confirmation before Android 13, a launch with no app to open, and the floating window refused. */
    @Test
    fun toastsOnlyWhereNoScreenCanSpeak() {
        assertEquals(
            mapOf("MainActivity.kt" to 1, "ui/kit/KitFeedback.kt" to 1, "ui/SafeLaunch.kt" to 2),
            count(Regex("""Toast\.makeText""")),
        )
    }

    /**
     * Control and direction characters are written as escapes, as AGENTS.md asks: raw, they can't
     * be seen or heard, a direction one can make the code read as something it isn't, and an
     * editor or a script may drop them. In the tests too.
     */
    @Test
    fun noRawControlOrDirectionCharacters() {
        val raw = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F\\u061C\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]")
        val found = listOf(src, File("src/test/java/fail/terrible/dev/heidrun")).flatMap { dir ->
            dir.walkTopDown().filter { it.isFile && it.extension == "kt" }
                .filter { raw.containsMatchIn(it.readText()) }.map { it.relativeTo(dir).invariantSeparatorsPath }
        }
        assertEquals(emptyList<String>(), found)
    }

    /**
     * A launch whose whole body is a bare runCatching, on any dispatcher and on one line or
     * several, drops a failure without a trace; launchLogged takes the dispatcher too.
     */
    @Test
    fun backgroundWorkIsLaunchedLogged() {
        assertEquals(
            emptyMap<String, Int>(),
            count(Regex("""viewModelScope\.launch(\([^)\n]*\))? \{\s*runCatching \{(?:(?!\}\.)[^\n])*\}\s*\}(?!\s*\.)""")),
        )
    }
}
