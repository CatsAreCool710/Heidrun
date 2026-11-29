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

import org.junit.Assert.assertEquals
import org.junit.Test

/** irssi's variables in a CTCP reply of your own. */
class CtcpReplyTest {

    private val v = CtcpReplyValues("1.8.3", "Android", "16", "arm64-v8a", "alice", "Alice Liddell", "14:05")

    @Test
    fun irssisOwnDefaultReadsAsItDoes() {
        assertEquals("Heydrun v1.8.3 - running on Android arm64-v8a", expandCtcpReply("Heydrun v\$J - running on \$sysname \$sysarch", v))
    }

    @Test
    fun theRestOfTheVariables() {
        assertEquals("Alice Liddell", expandCtcpReply("\$Y", v))
        assertEquals("alice on Android 16 at 14:05, v1.8.3", expandCtcpReply("\$N on \$sysname \$sysrelease at \$Z, v\$j", v))
    }

    @Test
    fun aDollarSignAndUnknownNamesStayAsWritten() {
        assertEquals("costs \$5, \$unknown \$X", expandCtcpReply("costs \$\$5, \$unknown \$X", v))
    }
}
