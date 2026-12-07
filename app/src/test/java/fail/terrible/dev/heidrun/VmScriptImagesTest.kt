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

import fail.terrible.dev.heidrun.ui.script.fetchScriptImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A script's pictures: none until Let scripts load images is on, and then only from where a
 * script may reach, never your phone or home network, and not by a redirect.
 */
class VmScriptImagesTest : VmTest() {
    @Test
    fun noneUntilTurnedOn() {
        assertFalse(app().vm.scriptImageAllowed("https://8.8.8.8/cat.png"))
    }

    @Test
    fun aLocalAddressIsNeverReached() = localWebServer { port, reached ->
        val h = app(settings = { copy(scriptImagesEnabled = true) })
        assertTrue(h.vm.scriptImageAllowed("https://8.8.8.8/cat.png"))
        for (host in listOf("127.0.0.1", "localhost")) fetchScriptImage("http://$host:$port/cat.png") { h.vm.scriptImageAllowed(it) }
        assertEquals(0, reached.size)
    }

    @Test
    fun aRedirectIsntFollowed() = localWebServer({ path, port ->
        if (path == "/cat.png") redirectTo("http://localhost:$port/router.png") else OK_EMPTY
    }) { port, reached ->
        // Only the first address is checked, so where it sends the script isn't gone to.
        fetchScriptImage("http://127.0.0.1:$port/cat.png") { true }
        assertEquals(listOf("/cat.png"), reached.toList())
    }
}
