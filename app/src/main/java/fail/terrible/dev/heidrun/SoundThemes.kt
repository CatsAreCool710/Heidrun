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
import java.io.File
import java.util.Locale
import java.util.zip.ZipInputStream

// Sound themes: a zip of sounds named for Heidrun's events, with a theme.txt saying its name and who made
// it. Heidrun's own sounds are the built-in theme, and a sound a theme has no file for plays
// Heidrun's. A sound set with Change plays over the theme's.

/** The built-in theme, Heidrun's own sounds: the setting's value for it. */
const val HEIDRUN_THEME = ""

/** The audio files a theme may hold. */
private val THEME_EXTENSIONS = setOf("wav", "ogg", "mp3", "flac", "m4a", "opus")

/** The file in a theme's zip that names it. */
private const val THEME_INFO = "theme.txt"

/**
 * The file name, without its extension, of each sound in a theme. These are fixed: a theme's files
 * must be named exactly so, as the user guide's Making a sound theme page lists them.
 */
internal val THEME_FILE_NAMES: Map<String, AppSound> = mapOf(
    "message" to AppSound.MESSAGE, "own_message" to AppSound.OWN_MESSAGE,
    "action" to AppSound.ACTION, "own_action" to AppSound.OWN_ACTION,
    "notice" to AppSound.NOTICE, "own_notice" to AppSound.OWN_NOTICE,
    "private" to AppSound.PRIVATE, "own_private" to AppSound.OWN_PRIVATE,
    "mention" to AppSound.MENTION, "highlight_word" to AppSound.HIGHLIGHT_WORD,
    "join" to AppSound.JOIN, "part" to AppSound.PART,
    "kick" to AppSound.KICK, "own_kick" to AppSound.OWN_KICK,
    "quit" to AppSound.QUIT, "typing" to AppSound.TYPING,
    "notify_online" to AppSound.NOTIFY_ONLINE, "notify_offline" to AppSound.NOTIFY_OFFLINE,
    "invite" to AppSound.INVITE, "kicked" to AppSound.KICKED,
    "dcc_offer" to AppSound.DCC_OFFER,
    "reacted" to AppSound.REACTED, "own_reaction" to AppSound.OWN_REACTION,
    "nick" to AppSound.NICK, "topic" to AppSound.TOPIC,
    "connected" to AppSound.CONNECTED, "disconnected" to AppSound.DISCONNECTED,
    "op" to AppSound.OP, "deop" to AppSound.DEOP,
    "voice" to AppSound.VOICE, "devoice" to AppSound.DEVOICE,
    "banned" to AppSound.BANNED, "locked" to AppSound.LOCKED,
    "netsplit" to AppSound.NETSPLIT, "knock" to AppSound.KNOCK,
    "identify" to AppSound.IDENTIFY, "identified" to AppSound.IDENTIFIED,
    "identify_failed" to AppSound.IDENTIFY_FAILED, "memo" to AppSound.MEMO,
    "snote_connect" to AppSound.SNOTE_CONNECT, "snote_exit" to AppSound.SNOTE_EXIT,
    "snote_alert" to AppSound.SNOTE_ALERT, "snote" to AppSound.SNOTE,
    "wallops" to AppSound.WALLOPS,
    "connect_failed" to AppSound.CONNECT_FAILED,
    "send_failed" to AppSound.SEND_FAILED,
    "away" to AppSound.AWAY,
    "gone_away" to AppSound.GONE_AWAY, "back" to AppSound.BACK,
    "own_away" to AppSound.OWN_AWAY, "own_back" to AppSound.OWN_BACK,
    "own_voice" to AppSound.OWN_VOICE, "own_devoice" to AppSound.OWN_DEVOICE,
    "own_op" to AppSound.OWN_OP, "own_deop" to AppSound.OWN_DEOP,
    "own_ban" to AppSound.OWN_BAN, "own_unban" to AppSound.OWN_UNBAN,
    "own_topic" to AppSound.OWN_TOPIC, "own_invite" to AppSound.OWN_INVITE, "own_nick" to AppSound.OWN_NICK,
    "ctcp" to AppSound.CTCP,
    "dcc_done" to AppSound.DCC_DONE,
    "dcc_failed" to AppSound.DCC_FAILED,
    "encrypted" to AppSound.ENCRYPTED,
    "unencrypted" to AppSound.UNENCRYPTED,
    "lag_high" to AppSound.LAG_HIGH,
    "lag_ok" to AppSound.LAG_OK,
    "buffer_opened" to AppSound.BUFFER_OPENED,
    "buffer_closed" to AppSound.BUFFER_CLOSED,
    "switched" to AppSound.SWITCHED,
    "copied" to AppSound.COPIED,
    "edge" to AppSound.EDGE,
    "command_failed" to AppSound.COMMAND_FAILED,
    "own_join" to AppSound.OWN_JOIN,
    "own_part" to AppSound.OWN_PART,
    "upload_done" to AppSound.UPLOAD_DONE,
    "reminder" to AppSound.REMINDER,
)

/** The sound [fileName] is for in a theme, or null when it isn't one of [THEME_FILE_NAMES]. */
internal fun soundForThemeFile(fileName: String): AppSound? {
    // The extension in any case, as some recorders write .WAV.
    if (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT) !in THEME_EXTENSIONS) return null
    return THEME_FILE_NAMES[fileName.substringBeforeLast('.')]
}

/** Which of [fileNames] a theme sets each sound to, by setting name; the first wins for a sound named twice. */
internal fun themeSoundMatches(fileNames: List<String>): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    for (name in fileNames) {
        val sound = soundForThemeFile(name) ?: continue
        out.putIfAbsent(sound.toggle, name)
    }
    return out
}

/** What a theme.txt says. Name and Author are required, so every theme says whose it is; Description is a short line. */
data class ThemeInfo(val name: String, val author: String, val description: String? = null)

/**
 * Reads a theme.txt: "Name: Retro Beeps" and "Author: Jane Doe" lines, and an optional
 * "Description:", in any case, with = for : too. Null without both a name and an author.
 */
internal fun parseThemeInfo(text: String): ThemeInfo? {
    val fields = HashMap<String, String>()
    for (line in text.removePrefix("\uFEFF").lineSequence()) {
        val at = line.indexOfFirst { it == ':' || it == '=' }
        if (at <= 0) continue
        val value = line.substring(at + 1).trim()
        if (value.isNotEmpty()) fields.putIfAbsent(line.substring(0, at).trim().lowercase(Locale.ROOT), value)
    }
    val name = fields["name"] ?: return null
    val author = fields["author"] ?: return null
    return ThemeInfo(name.take(80), author.take(80), fields["description"]?.take(200))
}

/** An installed theme: its folder, as its id; what its theme.txt says; and its sounds, setting name to file name. */
data class SoundTheme(val id: String, val info: ThemeInfo, val sounds: Map<String, String>)

/** What adding a theme came to. */
sealed interface ThemeInstall {
    data class Added(val theme: SoundTheme) : ThemeInstall
    /** No theme.txt with both a name and an author. */
    data object NoInfo : ThemeInstall
    /** No sound named as one of Heidrun's. */
    data object NoSounds : ThemeInstall
}

private fun themesDir(context: Context) = File(context.filesDir, "sounds/themes")

/** The installed themes, read once and kept until one is added or removed. */
@Volatile private var themeCache: List<SoundTheme>? = null

/** The themes added, by name, read from their folders. */
internal fun installedThemes(context: Context): List<SoundTheme> = themeCache ?: run {
    val dirs = themesDir(context).listFiles { f -> f.isDirectory }.orEmpty()
    dirs.mapNotNull { dir ->
        val info = runCatching { parseThemeInfo(File(dir, THEME_INFO).readText()) }.getOrNull() ?: return@mapNotNull null
        SoundTheme(dir.name, info, themeSoundMatches(dir.list().orEmpty().sorted()))
    }.sortedBy { it.info.name.lowercase(Locale.ROOT) }.also { themeCache = it }
}

/** The sounds theme [id] has, setting name to each file's Uri; none for Heidrun's or a theme not installed. */
internal fun themeSounds(context: Context, id: String): Map<String, String> {
    if (id == HEIDRUN_THEME) return emptyMap()
    val theme = installedThemes(context).firstOrNull { it.id == id } ?: return emptyMap()
    val dir = File(themesDir(context), id)
    return theme.sounds.mapValues { (_, file) -> Uri.fromFile(File(dir, file)).toString() }
}

/** Every sound in place of Heidrun's own: the theme's, then those set with Change over them. */
internal fun soundsInUse(context: Context, s: UiSettings): Map<String, String> =
    themeSounds(context, s.soundTheme) + s.appSoundCustom

/** Largest sound taken from a zip, and largest theme. */
private const val ZIP_SOUND_MAX_BYTES = 5L * 1024 * 1024
private const val ZIP_THEME_MAX_BYTES = 50L * 1024 * 1024

/**
 * Adds the theme a zip holds, copying its sounds and theme.txt into Heidrun's own storage. Only
 * the file names are used, never the zip's paths. A theme with the same name and author as one
 * added before replaces it, as an update; each is given a new folder, so sounds loaded from the
 * old one aren't taken for the new.
 */
internal fun installThemeZip(context: Context, zip: Uri): ThemeInstall {
    val root = themesDir(context).also { it.mkdirs() }
    val incoming = File(root.parentFile, "incoming")
    incoming.deleteRecursively()
    incoming.mkdirs()
    val written = mutableListOf<String>()
    var infoText: String? = null
    var total = 0L
    context.contentResolver.openInputStream(zip)?.use { input ->
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val name = e.name.substringAfterLast('/').substringAfterLast('\\')
                if (e.isDirectory) continue
                if (name.equals(THEME_INFO, ignoreCase = true)) {
                    if (infoText == null) infoText = String(z.readNBytesCompat(64 * 1024), Charsets.UTF_8)
                    continue
                }
                if (soundForThemeFile(name) == null || name in written) continue
                val out = File(incoming, name)
                var size = 0L
                out.outputStream().use { o ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = z.read(buf)
                        if (n < 0) break
                        size += n
                        if (size > ZIP_SOUND_MAX_BYTES || total + size > ZIP_THEME_MAX_BYTES) break
                        o.write(buf, 0, n)
                    }
                }
                if (size > ZIP_SOUND_MAX_BYTES || total + size > ZIP_THEME_MAX_BYTES) { out.delete(); continue }
                total += size
                written += name
            }
        }
    }
    val info = infoText?.let(::parseThemeInfo)
    val sounds = themeSoundMatches(written)
    if (info == null || sounds.isEmpty()) {
        incoming.deleteRecursively()
        return if (info == null) ThemeInstall.NoInfo else ThemeInstall.NoSounds
    }
    File(incoming, THEME_INFO).writeText(infoText!!)
    // The same theme added again replaces the one before.
    installedThemes(context).filter { it.info.name == info.name && it.info.author == info.author }
        .forEach { File(root, it.id).deleteRecursively() }
    val slug = (info.name + "-" + info.author).lowercase(Locale.ROOT)
        .map { if (it in 'a'..'z' || it in '0'..'9') it else '-' }.joinToString("")
        .split('-').filter { it.isNotEmpty() }.joinToString("-").take(40).ifEmpty { "theme" }
    val id = slug + "-" + java.lang.Long.toString(System.currentTimeMillis(), 36)
    val dest = File(root, id)
    if (!incoming.renameTo(dest)) { incoming.deleteRecursively(); return ThemeInstall.NoSounds }
    // The sound packs before themes kept their sounds here.
    File(context.filesDir, "soundpack").deleteRecursively()
    themeCache = null
    return ThemeInstall.Added(SoundTheme(id, info, sounds))
}

/** Removes theme [id] and its sounds. Heidrun's own can't be removed. */
internal fun removeTheme(context: Context, id: String) {
    if (id == HEIDRUN_THEME || id.contains('/') || id.contains('\\') || id.startsWith(".")) return
    File(themesDir(context), id).deleteRecursively()
    themeCache = null
}

/** Reads at most [limit] bytes of the entry, the rest skipped. */
private fun ZipInputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8 * 1024)
    while (true) {
        val n = read(buf)
        if (n < 0) break
        if (out.size() < limit) out.write(buf, 0, minOf(n, limit - out.size()))
    }
    return out.toByteArray()
}

/** A short fingerprint of [sounds], to tell whether notification categories still have them. */
internal fun soundsFingerprint(sounds: Map<String, String>): String =
    "s" + java.lang.Integer.toString(sounds.toSortedMap().toString().hashCode(), 36)
