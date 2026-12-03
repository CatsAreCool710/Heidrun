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

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * The project's own chat, push and IRC pages are never linked or named, in the app, its docs and
 * site, the store listing, or the changelog.
 */
class OwnServiceLinksTest {
    private val unmentioned = Regex("""chat\.terrible\.fail|ntfy\.terrible\.fail|terrible\.fail/irc""", RegexOption.IGNORE_CASE)

    @Test
    fun theyAppearNowhere() {
        val root = File("..")
        val places = listOf("app/src/main", "docs", "fastlane", "README.md", "CHANGELOG.md").map { File(root, it) }
        val texts = setOf("kt", "kts", "java", "xml", "md", "txt", "html", "json", "hex", "js", "css")
        val found = places.flatMap { p -> p.walkTopDown().filter { it.isFile && it.extension in texts }.toList() }
            .filter { unmentioned.containsMatchIn(it.readText()) }
            .map { it.relativeTo(root).path }
        assertEquals(emptyList<String>(), found)
    }
}
