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

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Waiting for a bouncer's answer, the one way every feature does it. ZNC's *status and modules and
 * soju's BouncerServ answer commands only in words, so a request names the lines it waits for,
 * from whom, and what each means; the first to arrive settles it, and if none does in time, its
 * timeout does. Each request is its own: an answer never settles another, and a timer never ends
 * one it didn't start.
 */
internal class BouncerRequest(
    val netId: String,
    val replies: List<BouncerReply>,
    val onTimeout: (() -> Unit)?,
) {
    @Volatile var timer: Job? = null
}

/** A line [request] waits for: from [from], when [matches], doing [onReply] with it. */
internal class BouncerReply(val from: String, val matches: (String) -> Boolean, val onReply: (String) -> Unit)

/** What a [BouncerReply] matches, for the usual cases. */
internal fun startsWith(prefix: String): (String) -> Boolean = { it.startsWith(prefix, ignoreCase = true) }

/**
 * Wait on [netId] for one of [replies], after a command was sent; [onTimeout] when none has come
 * in [timeoutMs]. Returns the request, to [cancelBouncerRequest] it.
 */
internal fun IrcViewModel.awaitBouncer(
    netId: String,
    replies: List<BouncerReply>,
    timeoutMs: Long = 15_000L,
    onTimeout: (() -> Unit)? = null,
): BouncerRequest {
    val req = BouncerRequest(netId, replies, onTimeout)
    bouncerRequests += req
    req.timer = viewModelScope.launch {
        delay(timeoutMs)
        if (bouncerRequests.remove(req)) req.onTimeout?.invoke()
    }
    return req
}

/** Stop waiting for [req], without its timeout. */
internal fun IrcViewModel.cancelBouncerRequest(req: BouncerRequest?) {
    if (req == null) return
    req.timer?.cancel()
    bouncerRequests.remove(req)
}

/** A line from bouncer pseudo-user [from] on [netId], formatting stripped: settles the oldest request it answers. */
internal fun IrcViewModel.onBouncerLine(netId: String, from: String, text: String) {
    for (req in bouncerRequests) {
        if (req.netId != netId) continue
        val reply = req.replies.firstOrNull { it.from.equals(from, ignoreCase = true) && it.matches(text) } ?: continue
        if (!bouncerRequests.remove(req)) continue
        req.timer?.cancel()
        reply.onReply(text)
        return
    }
}
