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

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Told when what's playing may have changed: a track, a pause, a player starting or going, access
 * being given, or a buffer set to announce it. Kept to one waiting signal, however many come.
 */
internal object NowPlayingChanges {
    val signals = Channel<Unit>(Channel.CONFLATED)
    fun poke() { signals.trySend(Unit) }
}

/**
 * Follows the media sessions, as Android tells of them, and pokes [NowPlayingChanges] when one
 * starts, goes, changes track or pauses. Needs the notification access /np does; [attach] does
 * nothing without it, and is tried again once it's given.
 */
private class NowPlayingWatcher(private val ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val watched = HashMap<MediaSession.Token, MediaController>()
    private var attached = false

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = NowPlayingChanges.poke()
        override fun onPlaybackStateChanged(state: PlaybackState?) = NowPlayingChanges.poke()
        override fun onSessionDestroyed() = NowPlayingChanges.poke()
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        follow(list.orEmpty())
        NowPlayingChanges.poke()
    }

    /** Starts following the sessions, once, if access is given. */
    fun attach() = main.post {
        if (attached || !NowPlayingReader.hasAccess(ctx)) return@post
        val msm = ctx.getSystemService(MediaSessionManager::class.java) ?: return@post
        val component = ComponentName(ctx, NowPlayingListener::class.java)
        attached = runCatching { msm.addOnActiveSessionsChangedListener(sessionsChanged, component, main) }.isSuccess
        if (attached) follow(runCatching { msm.getActiveSessions(component) }.getOrNull().orEmpty())
    }

    /** Listens to each of [list], and stops listening to those gone. */
    private fun follow(list: List<MediaController>) {
        val now = list.associateBy { it.sessionToken }
        for ((token, c) in watched.toMap()) if (token !in now) { c.unregisterCallback(callback); watched.remove(token) }
        for ((token, c) in now) if (token !in watched) { c.registerCallback(callback, main); watched[token] = c }
    }
}

/**
 * When what's playing is said, kept apart from the player so it can be tested: a track is said
 * once it has played [afterMs], so one skipped past isn't; never the same one twice running nor
 * while paused; and in each buffer at most once every [everyMs].
 */
internal class NowPlayingGate {
    /** What to do now: nothing, look again at [at] (elapsed time), or say it in [to]. */
    sealed interface Step {
        object Nothing : Step
        data class WaitUntil(val at: Long) : Step
        data class Announce(val to: List<String>) : Step
    }

    private var candidate: String? = null
    private var since = 0L
    private var lastKey: String? = null
    private val lastAt = HashMap<String, Long>()

    /** Nothing is waiting: no buffer announces, or what's playing can't be read. */
    fun reset() { candidate = null }

    /**
     * What to do about track [key] (null when nothing plays), [playing] or paused, for the
     * buffers [targets], at elapsed time [now].
     */
    fun step(key: String?, playing: Boolean, targets: List<String>, now: Long, afterMs: Long, everyMs: Long): Step {
        if (key == null || !playing) {
            candidate = null
            return Step.Nothing
        }
        if (key != candidate) {
            candidate = key
            since = now
        }
        if (key == lastKey) return Step.Nothing
        if (now - since < afterMs) return Step.WaitUntil(since + afterMs)
        lastKey = key
        val to = targets.filter { now - (lastAt[it] ?: Long.MIN_VALUE / 2) >= everyMs }
        to.forEach { lastAt[it] = now }
        return Step.Announce(to)
    }
}

/**
 * Says what's playing in the buffers set to: through the /np template, when a track has played
 * for [UiSettings.npAnnounceAfterSec], so one skipped past isn't, never the same track twice
 * running nor while paused, and in each buffer at most once every [UiSettings.npAnnounceEveryMin]
 * minutes, so a channel isn't flooded. Only connected buffers, and only with access to what's
 * playing, which /np needs too. It wakes when the player says something changed, or when the
 * track waited on has played long enough, never on a timer of its own.
 */
internal fun IrcViewModel.startNowPlayingAnnouncer() = viewModelScope.launch(Dispatchers.Default) {
    val watcher = NowPlayingWatcher(appContext)
    val gate = NowPlayingGate()
    // When the track being waited on will have played long enough; null when none is.
    var dueAt: Long? = null
    watcher.attach()
    while (isActive) {
        val wait = dueAt?.let { (it - SystemClock.elapsedRealtime()).coerceAtLeast(0) }
        if (wait == null) NowPlayingChanges.signals.receive()
        else withTimeoutOrNull(wait) { NowPlayingChanges.signals.receive() }
        watcher.attach()
        dueAt = null
        val st = _state.value
        val targets = st.buffers.keys.filter { key ->
            channelPrefsFor(key).announceNowPlaying && runtimes[splitKey(key).first]?.client?.registered == true
        }
        if (targets.isEmpty() || !st.settings.nowPlayingEnabled || !NowPlayingReader.hasAccess(appContext)) {
            gate.reset()
            continue
        }
        val np = runCatching { NowPlayingReader.current(appContext) }.getOrNull()
        val step = gate.step(
            np?.key, np?.playing == true, targets, SystemClock.elapsedRealtime(),
            afterMs = st.settings.npAnnounceAfterSec * 1000L,
            everyMs = st.settings.npAnnounceEveryMin.coerceAtLeast(0) * 60_000L,
        )
        when (step) {
            is NowPlayingGate.Step.WaitUntil -> dueAt = step.at
            is NowPlayingGate.Step.Announce -> {
                if (np == null) continue
                val format = st.settings.nowPlayingFormat
                val line = NowPlayingReader.line(format, np)
                if (line.isBlank()) continue
                val command = if (NowPlayingReader.isCommand(format)) line else "/say $line"
                // An announcement waits for what the user types.
                for (key in step.to) withContext(Dispatchers.Main + IrcClient.AutomaticSend()) {
                    runCatching { runInput(command, 1, key, fromUser = false, pasteConfirmed = true) }
                }
            }
            NowPlayingGate.Step.Nothing -> Unit
        }
    }
}
