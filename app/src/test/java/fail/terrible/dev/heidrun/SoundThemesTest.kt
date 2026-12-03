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
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Sound themes: what their files are named, what theme.txt must say, and adding and removing them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoundThemesTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @After
    fun clean() {
        installedThemes(ctx).forEach { removeTheme(ctx, it.id) }
    }

    /** A zip of [files], name to text, as a Uri Heidrun can read. */
    private fun zip(vararg files: Pair<String, String>): Uri {
        val f = File.createTempFile("theme", ".zip", ctx.cacheDir)
        ZipOutputStream(f.outputStream()).use { z ->
            for ((name, text) in files) {
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray())
                z.closeEntry()
            }
        }
        return Uri.fromFile(f)
    }

    @Test
    fun filesMatchHeidrunsAndOtherClientsNames() {
        assertEquals(AppSound.NETSPLIT, soundForThemeFile("netsplit.wav"))
        assertEquals(AppSound.NOTIFY_ONLINE, soundForThemeFile("Notify-Online.OGG"))
        assertEquals(AppSound.IDENTIFY_FAILED, soundForThemeFile("snd_identify_failed.wav"))
        assertEquals(AppSound.MENTION, soundForThemeFile("NickHighlight.wav"))
        assertEquals(AppSound.MESSAGE, soundForThemeFile("channel-message.wav"))
        assertNull(soundForThemeFile("join.txt"))
        assertNull(soundForThemeFile("Intro.mp3"))
    }

    @Test
    fun aHighlightIsAMentionAsInIrc() {
        assertEquals(AppSound.MENTION, soundForThemeFile("highlight.wav"))
        assertEquals(AppSound.MENTION, soundForThemeFile("hilight.ogg"))
        assertEquals(AppSound.HIGHLIGHT_WORD, soundForThemeFile("highlight_word.wav"))
    }

    @Test
    fun heidrunsOwnNameWins() {
        val m = themeSoundMatches(listOf("hilight.wav", "mention.wav", "join.wav", "readme.txt"))
        assertEquals("mention.wav", m["MENTION"])
        assertEquals("join.wav", m["JOIN"])
        assertEquals(2, m.size)
    }

    @Test
    fun aThemeNeedsANameAndAnAuthor() {
        assertEquals(ThemeInfo("Retro Beeps", "Jane Doe"), parseThemeInfo("Name: Retro Beeps\r\nAuthor: Jane Doe\r\n"))
        assertEquals(ThemeInfo("Retro", "Jane", "Short and bright."), parseThemeInfo("\uFEFFname = Retro\nAUTHOR=Jane\nDescription: Short and bright."))
        assertNull(parseThemeInfo("Name: Retro Beeps"))
        assertNull(parseThemeInfo("Author: Jane Doe"))
        assertNull(parseThemeInfo("Name:\nAuthor: Jane Doe"))
    }

    @Test
    fun aZipWithoutItsNameAndAuthorIsntAdded() {
        assertEquals(ThemeInstall.NoInfo, installThemeZip(ctx, zip("join.wav" to "x")))
        assertEquals(ThemeInstall.NoInfo, installThemeZip(ctx, zip("theme.txt" to "Name: Beeps", "join.wav" to "x")))
        assertEquals(ThemeInstall.NoSounds, installThemeZip(ctx, zip("theme.txt" to "Name: Beeps\nAuthor: Jane", "notes.txt" to "x")))
        assertTrue(installedThemes(ctx).isEmpty())
    }

    @Test
    fun anAddedThemeIsUsedWithChangesOverIt() {
        val r = installThemeZip(ctx, zip("Beeps/theme.txt" to "Name: Beeps\nAuthor: Jane", "Beeps/join.wav" to "j", "Beeps/mention.ogg" to "m"))
        val theme = (r as ThemeInstall.Added).theme
        assertEquals(ThemeInfo("Beeps", "Jane"), theme.info)
        assertEquals(setOf("JOIN", "MENTION"), theme.sounds.keys)
        assertEquals(listOf(theme.id), installedThemes(ctx).map { it.id })
        val s = UiSettings(soundTheme = theme.id, appSoundCustom = mapOf("JOIN" to "content://mine"))
        val inUse = soundsInUse(ctx, s)
        assertEquals("content://mine", inUse["JOIN"])
        // Windows test machines spell the path with backslashes.
        assertTrue(Uri.decode(inUse.getValue("MENTION")).replace('\\', '/').endsWith("/mention.ogg"))
        // Heidrun's own theme, or one not installed, leaves only the changes.
        assertEquals(mapOf("JOIN" to "content://mine"), soundsInUse(ctx, s.copy(soundTheme = HEIDRUN_THEME)))
        assertEquals(mapOf("JOIN" to "content://mine"), soundsInUse(ctx, s.copy(soundTheme = "gone")))
    }

    @Test
    fun addingTheSameThemeAgainReplacesIt() {
        installThemeZip(ctx, zip("theme.txt" to "Name: Beeps\nAuthor: Jane", "join.wav" to "1"))
        val again = installThemeZip(ctx, zip("theme.txt" to "Name: Beeps\nAuthor: Jane", "join.wav" to "2", "part.wav" to "2"))
        val themes = installedThemes(ctx)
        assertEquals(1, themes.size)
        assertEquals((again as ThemeInstall.Added).theme.id, themes.single().id)
        assertEquals(2, themes.single().sounds.size)
        // Another author's theme of the same name is another theme.
        installThemeZip(ctx, zip("theme.txt" to "Name: Beeps\nAuthor: Sam", "join.wav" to "3"))
        assertEquals(2, installedThemes(ctx).size)
    }

    @Test
    fun aRemovedThemeIsGone() {
        val id = (installThemeZip(ctx, zip("theme.txt" to "Name: Beeps\nAuthor: Jane", "join.wav" to "1")) as ThemeInstall.Added).theme.id
        removeTheme(ctx, id)
        assertTrue(installedThemes(ctx).isEmpty())
        assertTrue(themeSounds(ctx, id).isEmpty())
    }
}
