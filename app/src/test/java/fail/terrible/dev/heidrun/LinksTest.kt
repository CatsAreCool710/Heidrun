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
import org.junit.Assert.assertNull
import org.junit.Test

/** The Links list's rules. */
class LinksTest {
    private fun link(url: String, t: Long) = LinkEntry("net", "net::#a", "alice", url, "see $url", t)

    @Test
    fun aRepeatMovesToTheTop() {
        val list = withLink(withLink(withLink(emptyList(), link("https://a", 1)), link("https://b", 2)), link("https://a", 3))
        assertEquals(listOf("https://b", "https://a"), list.map { it.url })
        assertEquals(3L, list.last().timeMs)
    }

    @Test
    fun onlyTheNewestAreKept() {
        var list = emptyList<LinkEntry>()
        for (i in 1..5) list = withLink(list, link("https://$i", i.toLong()), max = 3)
        assertEquals(listOf("https://3", "https://4", "https://5"), list.map { it.url })
    }

    @Test
    fun theNthNewest() {
        val list = listOf(link("https://old", 1), link("https://new", 2))
        assertEquals("https://new", nthNewestLink(list, 1)?.url)
        assertEquals("https://old", nthNewestLink(list, 2)?.url)
        assertNull(nthNewestLink(list, 3))
    }
}
