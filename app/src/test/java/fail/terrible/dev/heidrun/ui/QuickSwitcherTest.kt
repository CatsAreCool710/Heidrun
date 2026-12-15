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

import org.junit.Assert.assertEquals
import org.junit.Test

/** Go to conversation: Enter goes to the first match, which is the closest one. */
class QuickSwitcherTest {
    private fun e(name: String, network: String = "Libera") = SwitcherEntry("$network::$name", name, network, null)

    private val entries = listOf(
        e("#linux-offtopic"), e("#linux"), e("#debian"), e("#linux", "OFTC"), e("Libera", "Libera"), e("#libera"),
    )

    private fun first(query: String) = switcherMatches(entries, query).first().key

    @Test
    fun theExactNameComesFirst() {
        assertEquals("Libera::#linux", first("#linux"))
    }

    @Test
    fun aNameThatStartsSoComesBeforeOneThatHasItInside() {
        assertEquals("Libera::#debian", first("#deb"))
        assertEquals(listOf("Libera::#linux", "OFTC::#linux", "Libera::#linux-offtopic"), switcherMatches(entries, "linux").map { it.key })
    }

    @Test
    fun aNamesMatchComesBeforeItsNetworks() {
        // Every conversation on Libera matches by its network; the one named for it comes first.
        assertEquals("Libera::#libera", first("#libera"))
        assertEquals("Libera::Libera", first("libera"))
    }

    @Test
    fun spacesAroundAreIgnored() {
        assertEquals("Libera::#debian", first("#debian "))
    }
}
