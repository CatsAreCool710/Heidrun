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

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import java.util.Locale

/**
 * Android lets an app see which media is playing only if it has a notification listener the
 * user has allowed. This one exists for that alone: it keeps nothing from the notifications
 * Android hands it, and what's playing is read when /np asks, or, for a buffer set to announce
 * it, when the track changes.
 */
class NowPlayingListener : NotificationListenerService() {
    // Android binds it once access is given, and as Heidrun starts with it: the sessions can be followed.
    override fun onListenerConnected() = NowPlayingChanges.poke()
}

/**
 * What /np sends: the track, as the player describes it, the app playing it, and where it's
 * heard. Any the player doesn't give is empty; [lengthMs] and [positionMs] are -1 when unknown.
 */
internal data class NowPlaying(
    val title: String,
    val artist: String,
    val album: String,
    val player: String,
    val albumArtist: String = "",
    val genre: String = "",
    val year: String = "",
    val trackNumber: String = "",
    val disc: String = "",
    val composer: String = "",
    val show: String = "",
    val lengthMs: Long = -1,
    val positionMs: Long = -1,
    val playing: Boolean = true,
    val speed: Float = 1f,
    val output: String = "",
    val volume: String = "",
    val link: String = "",
) {
    /** The track as one thing, to tell when it changes: the same title by the same artist. */
    val key: String get() = "$artist\u0000$title\u0000$album"
}

internal object NowPlayingReader {
    /** The default /np template: an action, such as "is listening to Artist - Title". */
    const val DEFAULT_FORMAT = "/me is listening to {track}"

    /** The template's placeholders. */
    val PLACEHOLDERS = listOf(
        "track", "title", "artist", "album", "player", "albumartist", "genre", "year", "tracknumber", "disc",
        "composer", "show", "length", "position", "remaining", "progress", "state", "speed", "output", "volume", "link",
    )

    private val PLACEHOLDER = Regex("""\{(""" + PLACEHOLDERS.joinToString("|") + """)\}""")

    fun hasAccess(ctx: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    /** The media sessions there are, or none without access. */
    fun sessions(ctx: Context): List<MediaController> {
        if (!hasAccess(ctx)) return emptyList()
        val msm = ctx.getSystemService(MediaSessionManager::class.java) ?: return emptyList()
        return runCatching { msm.getActiveSessions(ComponentName(ctx, NowPlayingListener::class.java)) }.getOrNull().orEmpty()
    }

    /**
     * The playing track, preferring a session that's playing over a paused one, or null when
     * there's none or access isn't allowed.
     */
    fun current(ctx: Context): NowPlaying? {
        val withTitle = sessions(ctx).filter { !it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() }
        val c = withTitle.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: withTitle.firstOrNull() ?: return null
        return of(ctx, c)
    }

    /** What [c] is playing, or null when it has no title. */
    fun of(ctx: Context, c: MediaController): NowPlaying? {
        val md = c.metadata ?: return null
        fun str(key: String) = runCatching { md.getString(key) }.getOrNull().orEmpty().trim()
        fun num(key: String) = runCatching { md.getLong(key) }.getOrDefault(0L)
        val title = str(MediaMetadata.METADATA_KEY_TITLE).ifBlank { return null }
        val artist = str(MediaMetadata.METADATA_KEY_ARTIST).ifBlank { str(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) }
        val player = runCatching {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(c.packageName, 0)).toString()
        }.getOrDefault(c.packageName)
        val track = num(MediaMetadata.METADATA_KEY_TRACK_NUMBER)
        val tracks = num(MediaMetadata.METADATA_KEY_NUM_TRACKS)
        val state = c.playbackState
        val playing = state?.state == PlaybackState.STATE_PLAYING
        val speed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f
        // The position as of now: the player says where it was when it last said, and how fast.
        val position = state?.position?.takeIf { it >= 0 }?.let { p ->
            if (playing && state.lastPositionUpdateTime > 0) p + ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * speed).toLong() else p
        } ?: -1
        // A show or podcast is often the subtitle, where it isn't just the artist again.
        val show = str(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE).takeIf { it != artist && it != title }.orEmpty()
        return NowPlaying(
            title = title,
            artist = artist,
            album = str(MediaMetadata.METADATA_KEY_ALBUM),
            player = player,
            albumArtist = str(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).takeIf { it != artist }.orEmpty(),
            genre = str(MediaMetadata.METADATA_KEY_GENRE),
            year = num(MediaMetadata.METADATA_KEY_YEAR).takeIf { it > 0 }?.toString().orEmpty(),
            trackNumber = when {
                track > 0 && tracks > 0 -> "$track/$tracks"
                track > 0 -> "$track"
                else -> ""
            },
            disc = num(MediaMetadata.METADATA_KEY_DISC_NUMBER).takeIf { it > 0 }?.toString().orEmpty(),
            composer = str(MediaMetadata.METADATA_KEY_COMPOSER).ifBlank { str(MediaMetadata.METADATA_KEY_WRITER) },
            show = show,
            lengthMs = num(MediaMetadata.METADATA_KEY_DURATION).takeIf { it > 0 } ?: -1,
            positionMs = position,
            playing = playing,
            speed = speed,
            output = outputName(ctx),
            volume = volume(ctx),
            link = link(c.packageName, str(MediaMetadata.METADATA_KEY_MEDIA_ID), str(MediaMetadata.METADATA_KEY_MEDIA_URI)),
        )
    }

    /** Where media is heard: the phone, headphones by name, a speaker, a cast device. */
    @Suppress("DEPRECATION")
    private fun outputName(ctx: Context): String = runCatching {
        val router = ctx.getSystemService(android.media.MediaRouter::class.java)
        router?.getSelectedRoute(android.media.MediaRouter.ROUTE_TYPE_LIVE_AUDIO)?.getName(ctx)?.toString()
    }.getOrNull().orEmpty().trim()

    /** The media volume, as a percentage of its range. */
    private fun volume(ctx: Context): String = runCatching {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return@runCatching ""
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).takeIf { it > 0 } ?: return@runCatching ""
        "${am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max}%"
    }.getOrDefault("")

    /**
     * A link to the track where the player gives one that makes one: a web address as it is, a
     * Spotify track as its share link, and a YouTube or YouTube Music video by its id.
     */
    internal fun link(pkg: String, mediaId: String, mediaUri: String): String {
        listOf(mediaUri, mediaId).firstOrNull { it.startsWith("https://") || it.startsWith("http://") }?.let { return it }
        Regex("""^spotify:(track|episode):([A-Za-z0-9]+)""").find(mediaId.ifBlank { mediaUri })?.let {
            return "https://open.spotify.com/${it.groupValues[1]}/${it.groupValues[2]}"
        }
        val video = Regex("""^[A-Za-z0-9_-]{11}$""").find(mediaId)?.value
        if (video != null) when (pkg) {
            "com.google.android.youtube", "app.revanced.android.youtube", "org.schabi.newpipe" -> return "https://youtu.be/$video"
            "com.google.android.apps.youtube.music", "app.revanced.android.apps.youtube.music" -> return "https://music.youtube.com/watch?v=$video"
        }
        return ""
    }

    /** [ms] as m:ss, or h:mm:ss for an hour or more. */
    internal fun clock(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%d:%02d", m, sec)
    }

    /** Each placeholder's value for [np], cleaned of what a media app could hide in it. */
    internal fun values(np: NowPlaying): Map<String, String> {
        // What a media app supplies is never trusted: control characters, which include IRC
        // formatting and the CTCP marker, and direction marks become spaces, so a title can't hide
        // a slash behind formatting, send a CTCP or reorder the line. The template keeps its own.
        fun clean(v: String) = v.map { if (it.isISOControl() || isBidiControl(it)) ' ' else it }.joinToString("")
        val title = clean(np.title)
        val artist = clean(np.artist)
        val length = if (np.lengthMs > 0) clock(np.lengthMs) else ""
        val position = if (np.positionMs >= 0) clock(np.positionMs.coerceAtMost(if (np.lengthMs > 0) np.lengthMs else Long.MAX_VALUE)) else ""
        return mapOf(
            "track" to if (artist.isNotBlank()) "$artist - $title" else title,
            "title" to title,
            "artist" to artist,
            "album" to clean(np.album),
            "player" to clean(np.player),
            "albumartist" to clean(np.albumArtist),
            "genre" to clean(np.genre),
            "year" to np.year,
            "tracknumber" to np.trackNumber,
            "disc" to np.disc,
            "composer" to clean(np.composer),
            "show" to clean(np.show),
            "length" to length,
            "position" to position,
            "remaining" to if (np.lengthMs > 0 && np.positionMs >= 0) clock((np.lengthMs - np.positionMs).coerceAtLeast(0)) else "",
            "progress" to if (position.isNotEmpty() && length.isNotEmpty()) "$position/$length" else "",
            "state" to if (np.playing) "playing" else "paused",
            "speed" to if (np.speed != 1f) String.format(Locale.US, "%.2gx", np.speed) else "",
            "output" to clean(np.output),
            "volume" to np.volume,
            "link" to clean(np.link),
        )
    }

    /**
     * [format] (or the default when blank) with the placeholders filled in, in one pass, so a
     * title that contains one is sent as written. A placeholder the player gave nothing for
     * leaves no empty brackets or dangling dash behind.
     */
    fun line(format: String, np: NowPlaying): String {
        val values = values(np)
        var s = PLACEHOLDER.replace(format.ifBlank { DEFAULT_FORMAT }) { values.getValue(it.groupValues[1]) }
        s = tidy(s)
        // One line only: a title can't carry a newline into another command.
        return s.replace('\r', ' ').replace('\n', ' ').trim()
    }

    /** What an empty placeholder leaves: "()" and "[]", " - " with nothing after it, doubled commas. */
    internal fun tidy(s: String): String = s
        .replace(Regex("""\s*\(\s*\)|\s*\[\s*]"""), "")
        .replace(Regex("""\s+[-–|,]\s*(?=$|[)\],])"""), "")
        .replace(Regex("""([(\[])\s*[-–|,]\s+"""), "$1")
        .replace(Regex(""",\s*,"""), ",")

    /**
     * Whether [format] is a command, which /np runs. It's the template that decides, never what
     * fills it, so a title starting with / is sent as text.
     */
    fun isCommand(format: String): Boolean = format.ifBlank { DEFAULT_FORMAT }.trimStart().startsWith("/")
}
