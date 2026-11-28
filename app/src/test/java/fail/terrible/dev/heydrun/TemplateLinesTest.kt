/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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

package fail.terrible.dev.heydrun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The /np and /sysinfo templates. */
class TemplateLinesTest {

    private val song = NowPlaying(title = "Song", artist = "Band", album = "Record", player = "Music")

    @Test
    fun npDefaultIsAnAction() {
        assertEquals("/me is listening to Band - Song", NowPlayingReader.line("", song))
        assertTrue(NowPlayingReader.isCommand(""))
    }

    @Test
    fun npFillsEveryPlaceholder() {
        assertEquals("Song by Band on Record (Music)", NowPlayingReader.line("{title} by {artist} on {album} ({player})", song))
    }

    @Test
    fun npTrackWithoutArtistIsTheTitle() {
        assertEquals("np: Song", NowPlayingReader.line("np: {track}", song.copy(artist = "")))
    }

    @Test
    fun npTitleIsSentAsWritten() {
        val odd = song.copy(title = "{artist}", artist = "")
        assertEquals("np: {artist}", NowPlayingReader.line("np: {track}", odd))
    }

    @Test
    fun npTitleCannotMakeACommand() {
        val evil = song.copy(title = "/quit", artist = "")
        assertEquals("/quit", NowPlayingReader.line("{track}", evil))
        // The template decides, so this goes through /say.
        assertFalse(NowPlayingReader.isCommand("{track}"))
        assertTrue(NowPlayingReader.isCommand("  /me plays {track}"))
    }

    @Test
    fun npStaysOneLine() {
        val multi = song.copy(title = "a\r\n/quit", artist = "")
        assertEquals("np: a  /quit", NowPlayingReader.line("np: {track}", multi))
    }

    private val parts = mapOf(
        "app" to "Heydrun 1", "device" to "Maker Phone", "cpu" to "8 cores", "memory" to "4 GB",
        "storage" to "64 GB", "graphics" to "GPU", "uptime" to "up 1h", "battery" to "50%",
    )

    @Test
    fun sysinfoBlankIsTheUsualLine() {
        assertEquals("Heydrun 1 | Maker Phone, 8 cores, 4 GB, 64 GB, GPU, up 1h", sysInfoLine("", parts))
    }

    @Test
    fun sysinfoFormatPicksParts() {
        assertEquals("Maker Phone, battery 50%", sysInfoLine("{device}, battery {battery}", parts))
    }

    @Test
    fun sysinfoLeavesUnknownPlaceholders() {
        assertEquals("{gpu} GPU", sysInfoLine("{gpu} {graphics}", parts))
    }

    @Test
    fun sysinfoValuesAreNotFilledAgain() {
        assertEquals("{uptime}", sysInfoLine("{device}", parts + ("device" to "{uptime}")))
    }

    @Test
    fun npTitleCannotHideACommandOrCtcp() {
        // Formatting in front of a slash, and a CTCP marker, become spaces.
        val bold = song.copy(title = "\u000F/msg NickServ SET PASSWORD x", artist = "")
        assertEquals("/msg NickServ SET PASSWORD x", NowPlayingReader.line("{track}", bold))
        val ctcp = song.copy(title = "\u0001PING 1\u0001", artist = "")
        assertEquals("np:  PING 1", NowPlayingReader.line("np: {track}", ctcp))
        // The template's own formatting is kept.
        assertEquals("\u0002np\u0002 Song", NowPlayingReader.line("\u0002np\u0002 {title}", song))
    }
}
