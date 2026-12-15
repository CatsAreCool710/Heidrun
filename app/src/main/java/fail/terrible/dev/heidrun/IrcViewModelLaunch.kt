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

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Does [block] in the background, such as sending a line or saving a setting, where a failure
 * has nothing to show the user: it's logged, with [what] it was, rather than thrown or lost
 * without a trace. The log names the work, never its contents, so no message or password is kept.
 * [context] is the lane it runs on, such as the history's or the logs', so writes keep their order.
 */
internal fun IrcViewModel.launchLogged(
    what: String = "background work",
    context: CoroutineContext = EmptyCoroutineContext,
    block: suspend () -> Unit,
): Job =
    viewModelScope.launch(context) {
        runCatching { block() }.onFailure { android.util.Log.w("Heidrun", "Failed: $what", it) }
    }

/**
 * Saves with [block], as the person asked. When storage refuses the write, as it does while what's
 * saved can't be read, they're told it couldn't be saved, rather than Heidrun closing. True when
 * it was saved.
 */
internal suspend fun IrcViewModel.savedOrSaid(block: suspend () -> Unit): Boolean = try {
    block()
    true
} catch (e: java.io.IOException) {
    android.util.Log.w("Heidrun", "Couldn't save", e)
    notSaved()
    false
}

/** Tells the person a change of theirs couldn't be saved. */
internal fun IrcViewModel.notSaved() = feedback(appContext.getString(R.string.vm_not_saved), Feedback.ERROR)
