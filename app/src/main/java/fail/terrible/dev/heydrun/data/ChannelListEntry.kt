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

package fail.terrible.dev.heydrun.data

/**
 * Entry for /LIST channel directory.
 */
data class ChannelListEntry(
    val channel: String,
    val users: Int,
    /** As the server sent it, with any modes it put before it. */
    val topic: String
) {
    /**
     * The modes the server put before the topic, as UnrealIRCd always does and InspIRCd for
     * operators, "[+nt] the topic", and the topic after them; null modes where there are none.
     */
    fun modesApart(): Pair<String?, String> {
        val m = LIST_MODES.find(topic) ?: return null to topic
        return m.groupValues[1] to topic.substring(m.range.last + 1)
    }

    private companion object {
        val LIST_MODES = Regex("^\\[(\\+[^\\]]*)] ?")
    }
}
