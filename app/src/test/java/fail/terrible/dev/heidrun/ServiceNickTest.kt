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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A person's notice to you alerts as a private message; a service's or a bouncer's doesn't. */
class ServiceNickTest {

    @Test
    fun documentedServicesAreServices() {
        for (nick in listOf("NickServ", "ChanServ", "MemoServ", "SaslServ", "AuthServ", "HistServ", "BouncerServ", "Q", "X", "X3", "O3", "Global")) {
            assertTrue(nick, isServiceNick(nick))
        }
    }

    @Test
    fun bouncerPseudoUsersAreServices() {
        assertTrue(isServiceNick("*status"))
        assertTrue(isServiceNick("*playback"))
    }

    @Test
    fun peopleAreNot() {
        // Including nicks that merely end like a service's.
        for (nick in listOf("alice", "jticket", "Gervais", "deserv", "Xavier", "Qbert", "NS")) {
            assertFalse(nick, isServiceNick(nick))
        }
    }
}
