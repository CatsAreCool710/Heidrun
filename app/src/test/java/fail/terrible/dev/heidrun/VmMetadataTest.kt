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
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * What people set about themselves with draft/metadata-2, kept for showing: the registry's
 * color, status, pronouns and homepage, and every key of your own. halloy shows the same keys.
 */
class VmMetadataTest : VmTest() {
    private fun meta() = app(caps = "echo-message draft/metadata-2")
    private fun VmHarness.conn() = vm.state.value.connections.getValue(netId)

    /** The server telling of a change, as METADATA <target> <key> <visibility> [value]. */
    private fun VmHarness.set(target: String, key: String, value: String?) =
        hear(if (value == null) ":srv METADATA $target $key *" else ":srv METADATA $target $key * :$value")

    @Test
    fun aColourIsKeptOnlyAsSixHexDigits() {
        // The registry's format: "HTML-style 6 hexadecimal digits", written as #800040.
        val h = meta()
        h.set("Bob", "color", "#80004A")
        assertEquals("80004a", h.conn().nickColors["bob"])
        h.set("carol", "color", "0a00ff")
        assertEquals("0a00ff", h.conn().nickColors["carol"])
        // Anything else is no colour, rather than a guess.
        h.set("bob", "color", "red")
        assertNull(h.conn().nickColors["bob"])
        h.set("dave", "color", "#12345")
        assertNull(h.conn().nickColors["dave"])
    }

    @Test
    fun aStatusAndProfileAreKeptUntilUnset() {
        val h = meta()
        h.set("bob", "status", "Working from home")
        h.set("bob", "pronouns", "they/them")
        h.set("bob", "homepage", "https://bob.example/")
        assertEquals("Working from home", h.conn().statuses["bob"])
        assertEquals(mapOf("pronouns" to "they/them", "homepage" to "https://bob.example/"), h.conn().extraMetadata["bob"])
        h.set("bob", "pronouns", null)
        assertEquals(mapOf("homepage" to "https://bob.example/"), h.conn().extraMetadata["bob"])
        h.set("bob", "homepage", null)
        h.set("bob", "status", null)
        assertNull(h.conn().extraMetadata["bob"])
        assertNull(h.conn().statuses["bob"])
    }

    @Test
    fun someoneElsesOtherKeysArentKeptButYoursAre() {
        val h = meta()
        h.set("bob", "x-anything", "kept nowhere")
        assertNull(h.conn().extraMetadata["bob"])
        // Your own, every key, so editing them starts from what's set.
        h.set("me", "x-anything", "mine")
        assertEquals("mine", h.conn().ownMetadata["x-anything"])
        h.set("me", "x-anything", null)
        assertNull(h.conn().ownMetadata["x-anything"])
    }
}
