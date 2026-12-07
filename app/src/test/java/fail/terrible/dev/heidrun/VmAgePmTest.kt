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

import org.junit.Assert.assertEquals
import org.junit.Test

/** +AGE private messages held until the other side is ready, shown as waiting until they go. */
class VmAgePmTest : VmTest() {
    private fun VmHarness.waiting(name: String) = buffer(name)!!.messages.filter { it.pending }.map { it.text }

    @Test
    fun heldMessagesAreShownSentOnceTheyGoToThatPerson() {
        val h = app()
        for ((peer, text) in listOf("bob" to "one", "bob" to "two", "carol" to "three")) {
            h.vm.append(h.vm.bufKey(h.netId, peer), from = "me", text = text, isLocal = true, doNotify = false,
                encryption = fail.terrible.dev.heidrun.crypto.E2eScheme.AGE, pending = true)
        }
        assertEquals(listOf("one", "two"), h.waiting("bob"))
        h.vm.markAgePmDelivered(h.netId, "bob")
        assertEquals(emptyList<String>(), h.waiting("bob"))
        assertEquals(listOf("three"), h.waiting("carol"))
    }
}
