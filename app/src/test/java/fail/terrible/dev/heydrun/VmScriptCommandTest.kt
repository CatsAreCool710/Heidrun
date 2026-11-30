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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** /script: listing scripts, and turning one on and off, as the Scripts screen does. */
class VmScriptCommandTest : VmTest() {
    private fun VmHarness.type(line: String) = vm.sendInput(line, vm.bufKey(netId, "*server*"))
    private fun VmHarness.said(text: String) = lines("*server*").any { text in it }
    private fun VmHarness.enabled(name: String) = vm.scriptManager.list().first { it.name == "$name.hex" }.enabled

    @Test
    fun listLoadAndUnload() {
        val h = app()
        h.look("*server*")
        h.type("/script list")
        h.waitFor { h.said("No scripts are installed") }

        h.vm.scriptManager.install("hello.hex", "alias hello { echo -a hi }")
        h.type("/script list")
        h.waitFor { h.said("hello: off") }

        h.type("/script load hello")
        h.waitFor { h.said("hello is on.") }
        assertTrue(h.enabled("hello"))

        h.type("/script unload hello.hex")
        h.waitFor { h.said("hello is off.") }
        assertFalse(h.enabled("hello"))
    }

    @Test
    fun aScriptThatDoesntLoadSaysWhy() {
        val h = app()
        h.look("*server*")
        h.vm.scriptManager.install("broken.hex", "alias broken {")
        h.type("/script load broken")
        h.waitFor { h.said("broken is on, but it didn't load") }
    }

    @Test
    fun unknownNamesAndUsage() {
        val h = app()
        h.look("*server*")
        h.type("/script load nothing")
        h.waitFor { h.said("No script called nothing is installed") }
        h.type("/script dance")
        h.waitFor { h.said("Usage: /script") }
    }
}
