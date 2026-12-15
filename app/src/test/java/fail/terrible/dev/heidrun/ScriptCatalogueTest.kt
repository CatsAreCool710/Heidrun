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

import fail.terrible.dev.heidrun.script.ScriptInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reading a script repository's index.json, and what's installed from it. */
class ScriptCatalogueTest : VmTest() {
    private val repo = ScriptRepo("https://example.org/scripts/index.json", "Example")
    private val sha = "a".repeat(64)

    private fun index(scripts: String, removed: String = "[]", format: Int = 1) =
        """{"format":$format,"scripts":[$scripts],"removed":$removed}"""

    private fun script(name: String, path: String = "scripts/$name.hex", hash: String = sha, uses: String = "\"http\"") =
        """{"name":"$name","version":"1.2.0","summary":"Do $name","description":"Does $name.","authors":["A","B"],"license":"MIT",
            "commands":["$name"],"uses":[$uses],"categories":["Tools","fun"],"help":{"$name":"Says $name","other":""},"path":"$path","sha256":"$hash","size":10}"""

    @Test
    fun scriptsAreReadWithTheirAddressMadeWhole() {
        val (scripts, removed) = parseCatalogue(index(script("hello"), """[{"name":"old","reason":"Replaced.","critical":true}]"""), repo)!!
        val s = scripts.single()
        assertEquals(listOf("hello", "1.2.0", "Does hello.", "MIT"), listOf(s.name, s.version, s.description, s.license))
        assertEquals(listOf("A", "B"), s.authors)
        assertEquals(listOf("http"), s.uses)
        assertEquals("Do hello", s.summary)
        // Categories in lower case, and help without an empty entry.
        assertEquals(listOf("tools", "fun"), s.categories)
        assertEquals(mapOf("hello" to "Says hello"), s.help)
        assertEquals("https://example.org/scripts/scripts/hello.hex", s.url)
        assertEquals(CatalogueRemoved(repo, "old", "Replaced.", true), removed.single())
    }

    @Test
    fun aScriptHeidrunCantInstallSafelyIsLeftOut() {
        val (scripts, _) = parseCatalogue(index(listOf(
            script("nohash", hash = "nothex"),
            script("Bad Name"),
            script("plain", path = "http://elsewhere.example/plain.hex"),
            script("fine"),
        ).joinToString(",")), repo)!!
        assertEquals(listOf("fine"), scripts.map { it.name })
    }

    @Test
    fun aScriptThatUsesWhatHeidrunNoLongerHasIsStillListed() {
        // +AGE's "age", removed in 1.9.9, is no longer a kind Heidrun knows; nor is one yet to come.
        val (scripts, _) = parseCatalogue(index(script("poker", uses = "\"age\",\"http\",\"later\"")), repo)!!
        assertEquals(listOf("age", "http", "later"), scripts.single().uses)
    }

    @Test
    fun anUnknownFormatIsRefused() {
        assertNull(parseCatalogue(index(script("hello"), format = 2), repo))
    }

    @Test
    fun versionsCompareByNumber() {
        assertTrue(versionHigher("1.10.0", "1.9.9"))
        assertTrue(versionHigher("2.0.0", "1.99.99"))
        assertFalse(versionHigher("1.0.0", "1.0.0"))
        assertFalse(versionHigher("0.9", "1.0.0"))
    }

    @Test
    fun whatsInstalledStartsOffAndAnEditIsNoticed() {
        val h = app()
        val m = h.vm.scriptManager
        m.installFromCatalogue("hello", "alias hello { echo -a hi }", "1.0.0")
        var info = m.list().first { it.name == "hello.hex" }
        assertFalse(info.enabled)
        assertEquals("1.0.0", info.catalogueVersion)
        assertFalse(info.edited)

        m.install("hello.hex", "alias hello { echo -a hello there }")
        info = m.list().first { it.name == "hello.hex" }
        assertTrue(info.edited)
        assertFalse("an edit keeps it off as it was", info.enabled)

        // Someone's own, pasted, starts off too, and isn't from a catalogue.
        m.install("mine.hex", "alias mine { }")
        info = m.list().first { it.name == "mine.hex" }
        assertFalse(info.enabled)
        assertNull(info.catalogueVersion)
    }

    @Test
    fun aScriptIsUpdatedOnlyFromTheRepositoryItCameFrom() {
        val official = ScriptRepo("https://heidrun.example/index.json", "Heidrun scripts", official = true)
        val added = ScriptRepo("https://added.example/index.json", "added")
        val third = ScriptRepo("https://third.example/index.json", "third")
        fun listed(vararg repos: ScriptRepo) = repos.map { r ->
            parseCatalogue(index(script("weather")), r)!!.first.single()
        }
        val h = app()
        val m = h.vm.scriptManager
        m.installFromCatalogue("weather", "alias weather { }", "1.0.0", added.url)
        val mine = m.list().single { it.name == "weather.hex" }
        assertEquals(added.url, mine.catalogueRepo)
        assertEquals(added.url, updateSourceOf(mine, listed(official, added)))

        // Installed before the repository was kept: Heidrun's own when it lists it, else the only
        // one that does, else none.
        val old = ScriptInfo("weather.hex", "hex", enabled = true, error = null, catalogueVersion = "1.0.0")
        assertEquals(official.url, updateSourceOf(old, listed(added, official)))
        assertEquals(added.url, updateSourceOf(old, listed(added)))
        assertNull(updateSourceOf(old, listed(added, third)))
    }

    @Test
    fun aNameThatHadToBeCleanedStillStartsOff() {
        val h = app()
        val m = h.vm.scriptManager
        // Saved as ab.hex: a name can't reach outside the scripts folder.
        val info = m.install("a..b.hex", "alias ab { }")
        assertEquals("ab.hex", info.name)
        assertFalse(m.list().first { it.name == "ab.hex" }.enabled)
    }

    @Test
    fun repositoriesAreKeptAndRemoved() {
        val h = app()
        val m = h.vm.scriptManager
        m.addRepo("https://a.example/index.json", "a.example")
        m.addRepo("https://a.example/index.json", "a.example")
        m.addRepo("https://b.example/index.json", "b.example")
        assertEquals(listOf("https://a.example/index.json", "https://b.example/index.json"), m.repos().map { it.first })
        m.removeRepo("https://a.example/index.json")
        assertEquals(listOf("https://b.example/index.json"), m.repos().map { it.first })
    }
}
