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

    @Test
    fun npFillsTheNewPlaceholdersAndTidiesEmptyOnes() {
        val np = NowPlaying("Song", "Band", "Album", "Spotify", genre = "Rock", trackNumber = "3/12",
            lengthMs = 225_000, positionMs = 83_000, output = "Galaxy Buds", link = "https://open.spotify.com/track/abc")
        assertEquals("/me is listening to Band - Song (1:23/3:45) on Galaxy Buds https://open.spotify.com/track/abc",
            NowPlayingReader.line("/me is listening to {track} ({progress}) on {output} {link}", np))
        assertEquals("Rock, track 3/12, 2:22 left", NowPlayingReader.line("{genre}, track {tracknumber}, {remaining} left", np))
        // Nothing to fill: no empty brackets or dangling dash.
        val bare = NowPlaying("Song", "", "", "Player")
        assertEquals("/me is listening to Song", NowPlayingReader.line("/me is listening to {title} - {artist} ({progress}) [{genre}]", bare))
    }

    @Test
    fun npMakesLinksFromWhatThePlayerGives() {
        assertEquals("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC",
            NowPlayingReader.link("com.spotify.music", "spotify:track:4uLU6hMCjMI75M1A2tKUQC", ""))
        assertEquals("https://youtu.be/dQw4w9WgXcQ", NowPlayingReader.link("com.google.android.youtube", "dQw4w9WgXcQ", ""))
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", NowPlayingReader.link("com.google.android.apps.youtube.music", "dQw4w9WgXcQ", ""))
        assertEquals("", NowPlayingReader.link("some.player", "12345", "content://x"))
    }

    @Test
    fun sysinfoPutsTheAppFirstThenTheRest() {
        assertEquals(
            "Heydrun 1 | Device: Maker Phone, CPU: 8 cores",
            sysInfoLine(listOf("app" to "Heydrun 1", "device" to "Device: Maker Phone", "cpu" to "CPU: 8 cores")),
        )
    }

    @Test
    fun sysinfoWithoutTheAppIsJustTheParts() {
        assertEquals("Device: Maker Phone, Battery: 50%", sysInfoLine(listOf("device" to "Device: Maker Phone", "battery" to "Battery: 50%")))
    }

    @Test
    fun sysinfoIsOneLine() {
        assertEquals("Heydrun 1 | Carrier: a b", sysInfoLine(listOf("app" to "Heydrun 1", "carrier" to "Carrier: a\nb")))
    }

    @Test
    fun sysinfoPartsAreSeparatedAsChosen() {
        assertEquals("Heydrun 1 | CPU: 8 • GPU: x", sysInfoLine(listOf("app" to "Heydrun 1", "cpu" to "CPU: 8", "gpu" to "GPU: x"), SysinfoSeparator.BULLETS.sep))
    }

    @Test
    fun timesAreWrittenAsChosen() {
        // 2 days, 3 hours, 4 minutes and 5 seconds.
        val ms = ((2 * 86400 + 3 * 3600 + 4 * 60 + 5) * 1000).toLong()
        assertEquals("2d 3h 4m 5s", fmtDuration(ms, SysinfoUptime.SHORT))
        assertEquals("2d 3h 4m", fmtDuration(ms, SysinfoUptime.NO_SECONDS))
        assertEquals("2 days, 3 hours, 4 minutes", fmtDuration(ms, SysinfoUptime.LONG))
        assertEquals("1 hour, 1 minute", fmtDuration(3_660_000L, SysinfoUptime.LONG))
        assertEquals("0h 0m 5s", fmtDuration(5_000L, SysinfoUptime.SHORT))
    }

    @Test
    fun servicesAreSortedByWhatTheyreFor() {
        assertEquals(ServiceKind.SCREEN_READER, serviceKindByPackage("io.github.aaron_gh.sandfly"))
        assertEquals(ServiceKind.AID, serviceKindByPackage("com.google.android.apps.accessibility.voiceaccess"))
        assertEquals(ServiceKind.AUTOMATION, serviceKindByPackage("net.dinglisch.android.taskerm"))
        assertEquals(ServiceKind.AUTOMATION, serviceKindByPackage("com.joaomgcd.autoinput"))
        assertEquals(ServiceKind.OTHER, serviceKindByPackage("com.microsoft.appmanager"))
    }

    @Test
    fun sysinfoPartsAreUniqueAndRevealingOnesStartOff() {
        assertEquals(SYSINFO_PARTS.size, SYSINFO_PARTS.toSet().size)
        assertTrue(SYSINFO_PART_LIST.none { it.revealing && it.key in SYSINFO_USUAL })
        // Every part is a variable too.
        for (k in SYSINFO_PARTS.filter { it != "app" }) assertTrue(k, k in CLIENT_VAR_NAMES)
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
