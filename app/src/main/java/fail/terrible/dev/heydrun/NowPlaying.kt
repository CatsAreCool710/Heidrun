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

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat

/**
 * Android lets an app see which media is playing only if it has a notification listener the
 * user has allowed. This one exists for that alone: it keeps nothing from the notifications
 * Android hands it, and /np asks for what's playing only when the user types it.
 */
class NowPlayingListener : NotificationListenerService()

/** What /np sends: the track and the app playing it. */
internal data class NowPlaying(val title: String, val artist: String, val album: String, val player: String)

internal object NowPlayingReader {
    /** The default /np template: an action, such as "is listening to Artist - Title". */
    const val DEFAULT_FORMAT = "/me is listening to {track}"

    /** The template's placeholders. */
    val PLACEHOLDERS = listOf("track", "title", "artist", "album", "player")

    private val PLACEHOLDER = Regex("""\{(track|title|artist|album|player)\}""")

    fun hasAccess(ctx: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    /**
     * The playing track, preferring a session that's playing over a paused one, or null when
     * there's none or access isn't allowed.
     */
    fun current(ctx: Context): NowPlaying? {
        if (!hasAccess(ctx)) return null
        val msm = ctx.getSystemService(MediaSessionManager::class.java) ?: return null
        val sessions = runCatching {
            msm.getActiveSessions(ComponentName(ctx, NowPlayingListener::class.java))
        }.getOrNull().orEmpty()
        val withTitle = sessions.filter { !it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() }
        val c = withTitle.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: withTitle.firstOrNull() ?: return null
        val md = c.metadata ?: return null
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
        val player = runCatching {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(c.packageName, 0)).toString()
        }.getOrDefault(c.packageName)
        return NowPlaying(
            title = md.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().trim(),
            artist = artist.orEmpty().trim(),
            album = md.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty().trim(),
            player = player,
        )
    }

    /**
     * [format] (or the default when blank) with the placeholders filled in, in one pass, so a
     * title that contains one is sent as written.
     */
    fun line(format: String, np: NowPlaying): String {
        // What a media app supplies is never trusted: control characters, which include IRC
        // formatting and the CTCP marker, and direction marks become spaces, so a title can't hide
        // a slash behind formatting, send a CTCP or reorder the line. The template keeps its own.
        fun clean(v: String) = v.map { if (it.isISOControl() || isBidiControl(it)) ' ' else it }.joinToString("")
        val title = clean(np.title); val artist = clean(np.artist)
        val track = if (artist.isNotBlank()) "$artist - $title" else title
        val values = mapOf("track" to track, "title" to title, "artist" to artist, "album" to clean(np.album), "player" to clean(np.player))
        val s = PLACEHOLDER.replace(format.ifBlank { DEFAULT_FORMAT }) { values.getValue(it.groupValues[1]) }
        // One line only: a title can't carry a newline into another command.
        return s.replace('\r', ' ').replace('\n', ' ').trim()
    }

    /**
     * Whether [format] is a command, which /np runs. It's the template that decides, never what
     * fills it, so a title starting with / is sent as text.
     */
    fun isCommand(format: String): Boolean = format.ifBlank { DEFAULT_FORMAT }.trimStart().startsWith("/")
}
