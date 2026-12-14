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
import fail.terrible.dev.heidrun.data.SecretStore
import java.util.Locale

/**
 * +AGE and +AGM were removed in 1.9.9. On the first start after the update, what they kept is
 * deleted: +AGE's identity, pinned keys, held messages and counters, the conversations it was on
 * in, and every +AGM key. Each conversation that had either on is remembered, so that it can say
 * once, when it's next shown or sent to, that its messages are no longer encrypted. It's done
 * once and recorded; when storage fails, nothing is lost and it's tried again next start.
 */
internal class RemovedEncryption(private val ctx: Context, private val secrets: SecretStore) {
    private val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Deletes what +AGE and +AGM kept, the first time. False when it failed, to be tried again. */
    fun migrate(): Boolean = runCatching {
        if (prefs.getBoolean(DONE, false)) return true
        val ageOn = ctx.getSharedPreferences(AGE_ON_PREFS, Context.MODE_PRIVATE)
        // Each conversation's +AGE switch was kept as "<netId>\u0000<target>", lowercased.
        val had = LinkedHashMap<String, String>()
        for ((k, v) in ageOn.all) if (v == true && '\u0000' in k) had[k] = AGE
        for ((net, target) in secrets.agmKeyTargets()) had.putIfAbsent("$net\u0000$target", AGM)
        // Kept before anything is deleted, so a failure part way loses no conversation.
        val ed = prefs.edit()
        for ((k, scheme) in had) if (!prefs.contains(PENDING + k)) ed.putString(PENDING + k, scheme)
        check(ed.commit())
        check(secrets.removeAgeAndAgm())
        check(ageOn.edit().clear().commit())
        check(ctx.getSharedPreferences(AGE_SEQ_PREFS, Context.MODE_PRIVATE).edit().clear().commit())
        runCatching {
            ctx.deleteSharedPreferences(AGE_ON_PREFS)
            ctx.deleteSharedPreferences(AGE_SEQ_PREFS)
        }
        check(prefs.edit().putBoolean(DONE, true).commit())
        true
    }.getOrDefault(false)

    /** "+AGE" or "+AGM", whichever [target] on [netId] had on, while that's still to be said. */
    fun pending(netId: String, target: String): String? =
        runCatching { names(netId, target).firstNotNullOfOrNull { prefs.getString(PENDING + it, null) } }.getOrNull()

    /** It's been said for [target] on [netId], or needn't be. */
    fun said(netId: String, target: String) {
        runCatching { prefs.edit().apply { names(netId, target).forEach { remove(PENDING + it) } }.apply() }
    }

    // +AGE lowercased in the phone's language, +AGM without one; either may be the one kept.
    private fun names(netId: String, target: String) =
        listOf("$netId\u0000${target.lowercase()}", "$netId\u0000${target.lowercase(Locale.ROOT)}").distinct()

    companion object {
        const val PREFS = "heidrun_encryption_removed"
        const val AGE = "+AGE"
        const val AGM = "+AGM"
        /** Where +AGE kept which conversations it was on in. */
        internal const val AGE_ON_PREFS = "heidrun_age_enabled"
        /** Where +AGE kept its channels' message counters. */
        internal const val AGE_SEQ_PREFS = "age_seq"
        private const val DONE = "done"
        private const val PENDING = "pending:"
    }
}
