/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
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

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.util.Locale
import java.util.zip.ZipInputStream

// Sound packs: a folder or zip of sounds named after events, as mIRC With Speech's packs are, set
// on Heydrun's sounds all at once. A sound the pack leaves out keeps what it had.

/** The audio files a pack may hold. */
private val PACK_EXTENSIONS = setOf("wav", "ogg", "mp3", "flac", "m4a", "opus")

/**
 * A pack name with case, punctuation, the extension and Heydrun's snd_ prefix gone:
 * "Notify-Online.WAV" is "notifyonline", and so is "snd_notify_online.wav".
 */
private fun packKey(fileName: String): String =
    fileName.substringBeforeLast('.').lowercase(Locale.ROOT).removePrefix("snd_").filter { it.isLetterOrDigit() }

/**
 * Other clients' names for Heydrun's sounds, so their packs work too: mIRC With Speech's, AdiIRC's
 * and irssi-sound's. Heydrun's own names (the sound's setting name, or its file name without
 * snd_) always match.
 */
private val PACK_ALIASES: Map<String, AppSound> = mapOf(
    // mIRC With Speech.
    "nickhighlight" to AppSound.MENTION, "bann" to AppSound.BANNED, "kick" to AppSound.KICKED,
    "inputpassword" to AppSound.IDENTIFY, "passwordaccepted" to AppSound.IDENTIFIED,
    "incorrectpassword" to AppSound.IDENTIFY_FAILED, "connecting" to AppSound.CONNECTED,
    "open" to AppSound.PRIVATE,
    // AdiIRC.
    "connect" to AppSound.CONNECTED, "disconnect" to AppSound.DISCONNECTED,
    "privmsg" to AppSound.PRIVATE, "privatemessage" to AppSound.PRIVATE,
    "chanmsg" to AppSound.MESSAGE, "channelmessage" to AppSound.MESSAGE,
    "dccsend" to AppSound.DCC_OFFER, "dccchat" to AppSound.DCC_OFFER, "highlight" to AppSound.MENTION,
    // irssi-sound.
    "pub" to AppSound.MESSAGE, "priv" to AppSound.PRIVATE, "hilight" to AppSound.MENTION,
    "ownmsg" to AppSound.OWN_MESSAGE, "ownact" to AppSound.OWN_ACTION, "act" to AppSound.ACTION,
    "ownprivmsg" to AppSound.OWN_PRIVATE,
)

/** The sound [fileName] stands for in a pack, or null when it's none of Heydrun's. */
internal fun soundForPackFile(fileName: String): AppSound? {
    if (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT) !in PACK_EXTENSIONS) return null
    val key = packKey(fileName)
    AppSound.entries.firstOrNull { s ->
        key == s.toggle.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() } ||
            key == s.name.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    }?.let { return it }
    return PACK_ALIASES[key]
}

/**
 * Which of [fileNames] a pack sets each sound to, by setting name; Heydrun's own name wins over
 * another client's when a pack has both.
 */
internal fun soundPackMatches(fileNames: List<String>): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    // Heydrun's own names first, so they win.
    val (own, other) = fileNames.partition { n -> soundForPackFile(n)?.let { PACK_ALIASES[packKey(n)] == null } == true }
    for (name in own + other) {
        val sound = soundForPackFile(name) ?: continue
        out.putIfAbsent(sound.toggle, name)
    }
    return out
}

/**
 * The sounds a pack folder (a tree Uri from the system's folder picker, with read access kept) sets:
 * setting name to each file's Uri.
 */
internal fun soundPackFromFolder(context: Context, tree: Uri): Map<String, String> {
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    val files = mutableListOf<Pair<String, String>>()
    context.contentResolver.query(
        children,
        arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null, null, null,
    )?.use { c ->
        while (c.moveToNext()) files += c.getString(1) to c.getString(0)
    }
    val byName = files.toMap()
    return soundPackMatches(files.map { it.first }).mapValues { (_, name) ->
        DocumentsContract.buildDocumentUriUsingTree(tree, byName.getValue(name)).toString()
    }
}

/** Largest sound taken from a zip, and largest pack. */
private const val ZIP_SOUND_MAX_BYTES = 5L * 1024 * 1024
private const val ZIP_PACK_MAX_BYTES = 50L * 1024 * 1024

/**
 * Copies the sounds a pack zip holds into Heydrun's own storage, replacing the last zip pack, and
 * returns setting name to each copy's Uri. Only the file names are used, never the zip's paths.
 */
internal fun soundPackFromZip(context: Context, zip: Uri): Map<String, String> {
    val dir = File(context.filesDir, "soundpack")
    dir.deleteRecursively()
    dir.mkdirs()
    val written = mutableListOf<String>()
    var total = 0L
    context.contentResolver.openInputStream(zip)?.use { input ->
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val name = e.name.substringAfterLast('/').substringAfterLast('\\')
                if (e.isDirectory || soundForPackFile(name) == null || name in written) continue
                val out = File(dir, name)
                var size = 0L
                out.outputStream().use { o ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = z.read(buf)
                        if (n < 0) break
                        size += n
                        if (size > ZIP_SOUND_MAX_BYTES || total + size > ZIP_PACK_MAX_BYTES) break
                        o.write(buf, 0, n)
                    }
                }
                if (size > ZIP_SOUND_MAX_BYTES || total + size > ZIP_PACK_MAX_BYTES) { out.delete(); continue }
                total += size
                written += name
            }
        }
    }
    return soundPackMatches(written).mapValues { (_, name) -> Uri.fromFile(File(dir, name)).toString() }
}
