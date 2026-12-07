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
import java.io.File
import java.time.Instant

/**
 * The last crash, kept on the phone for the debug report: when, which build, the thread and the
 * stack trace. Only in Heidrun's own files, never sent anywhere; the report shows it, to copy if
 * you choose, and it can be forgotten from there. A new crash replaces it.
 */
object LastCrash {
    private const val FILE = "last-crash.txt"
    /** Enough for a long trace with its causes, not so much the report becomes unreadable. */
    private const val MAX_CHARS = 16_000

    /** Keeps each crash before Android's own handler ends the app, as it did before. */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { File(app.filesDir, FILE).writeText(describe(thread, error)) }
            // Android always has a handler of its own, which ends the app. Without one, as on a
            // plain Java machine running the tests, it's said as Java says it and only this
            // thread ends, rather than the whole process.
            if (previous != null) previous.uncaughtException(thread, error)
            else {
                System.err.print("Exception in thread \"${thread.name}\" ")
                error.printStackTrace()
            }
        }
    }

    /** The crash kept, or null when there's none. */
    fun read(context: Context): String? =
        runCatching { File(context.applicationContext.filesDir, FILE).takeIf { it.isFile }?.readText() }.getOrNull()

    fun forget(context: Context) {
        runCatching { File(context.applicationContext.filesDir, FILE).delete() }
    }

    internal fun describe(thread: Thread, error: Throwable): String = buildString {
        appendLine("Crashed: ${Instant.now()}")
        appendLine("Build: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), ${BuildStamp.text}")
        appendLine("Thread: ${thread.name}")
        append(error.stackTraceToString())
    }.take(MAX_CHARS)
}

/** Which code a build is, from what the build was stamped with: its commit, and when that was made. */
object BuildStamp {
    /** "0123456789ab, committed 2026-11-29 21:40 UTC", "-modified" after the commit when files had changes. */
    val text: String
        get() = buildString {
            append(BuildConfig.GIT_COMMIT)
            if (BuildConfig.GIT_DIRTY) append("-modified")
            if (BuildConfig.GIT_COMMIT_TIME > 0) {
                val at = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
                    .withZone(java.time.ZoneOffset.UTC).format(Instant.ofEpochSecond(BuildConfig.GIT_COMMIT_TIME))
                append(", committed ").append(at)
            }
        }

    /** "release", "dev" or "debug": what kind of build this is. */
    val kind: String
        get() = when {
            BuildConfig.DEBUG -> BuildConfig.BUILD_TYPE
            BuildConfig.DEV_BUILD -> "dev"
            else -> "release"
        }
}
