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

/** What the server says about people, shown where they are: new hosts and names, invites, and push refused. */
class VmStateEventsTest : VmTest() {
    private fun VmHarness.say(id: Int, vararg args: Any) = ctx.getString(id, *args)

    /** In #c with bob, both in its nick list. */
    private fun VmHarness.withBob() {
        join("#c", "me", "bob")
        hear(":srv 366 me #c :End of /NAMES list")
        waitFor { vm.state.value.nicklists[vm.bufKey(netId, "#c")]?.any { "bob" in it } == true }
    }

    @Test
    fun aNewHostIsShownWhereTheyAre() {
        val h = app()
        h.withBob()
        h.hear(":bob!b@old.host CHGHOST nb new.host")
        h.waitFor { "* " + h.say(R.string.vm_ev_host_now, "bob", "nb", "new.host") in h.lines("#c") }
        h.hear(":me!u@old.host CHGHOST nu my.host")
        h.waitFor { "* " + h.say(R.string.vm_ev_your_host_now, "nu", "my.host") in h.lines("#c") }
        // Someone in none of your channels: in the server buffer.
        h.hear(":carol!c@old.host CHGHOST nc her.host")
        h.waitFor { "* " + h.say(R.string.vm_ev_host_now, "carol", "nc", "her.host") in h.lines("*server*") }
    }

    @Test
    fun aNewNameIsShownWhereTheyAre() {
        val h = app()
        h.withBob()
        h.hear(":bob!b@h SETNAME :Bob Builder")
        h.waitFor { "* " + h.say(R.string.vm_ev_realname_changed, "bob", "Bob Builder") in h.lines("#c") }
        h.hear(":me!u@h SETNAME :My Name")
        h.waitFor { "* " + h.say(R.string.vm_ev_your_realname_now, "My Name") in h.lines("#c") }
        h.hear(":carol!c@h SETNAME :Carol")
        h.waitFor { "* " + h.say(R.string.vm_ev_realname_changed, "carol", "Carol") in h.lines("*server*") }
    }

    @Test
    fun anInviteToAChannelYoureInIsShownThereToo() {
        val h = app()
        h.join("#c", "me")
        h.hear(":bob!b@h INVITE me #c")
        h.waitFor { "* " + h.say(R.string.vm_invited_here, "bob") in h.lines("#c") }
    }

    @Test
    fun aPushAddressRefusedIsSaidOnce() {
        val h = app(caps = "echo-message soju.im/webpush")
        val said = "*** " + h.say(R.string.vm_webpush_failed, "INVALID_PARAMS", "bad endpoint")
        h.hear(":srv FAIL WEBPUSH INVALID_PARAMS REGISTER :bad endpoint")
        h.hear(":srv FAIL WEBPUSH INVALID_PARAMS REGISTER :bad endpoint")
        h.hear(":srv NOTICE me :settled")
        h.waitFor { h.lines("*server*").any { "settled" in it } }
        assertEquals(1, h.lines("*server*").count { it == said })
    }
}
