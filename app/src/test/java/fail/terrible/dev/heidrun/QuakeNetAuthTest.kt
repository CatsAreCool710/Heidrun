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

/** QuakeNet's CHALLENGEAUTH, against the example on QuakeNet's own page about it. */
class QuakeNetAuthTest {
    @Test
    fun theDocumentedExampleGivesItsResponse() {
        assertEquals(
            "d0328d41426bd2ace183467ce0a6305445e3d497",
            challengeAuthResponse("mooking", "0000000000", "12345678901234567890123456789012", "HMAC-SHA-1"),
        )
    }

    @Test
    fun theUsernameIsLoweredAsIrcDoesAndThePasswordCutToTen() {
        val c = "12345678901234567890123456789012"
        assertEquals(
            challengeAuthResponse("moo{king}^", "0000000000", c, "HMAC-SHA-256"),
            challengeAuthResponse("MOO[KING]~", "0000000000EXTRA", c, "HMAC-SHA-256"),
        )
    }

    @Test
    fun anAlgorithmItDoesntKnowGivesNothing() {
        assertNull(challengeAuthResponse("mooking", "0000000000", "1234", "LEGACY-MD5"))
    }

    @Test
    fun qsAuthIsRecognisedInTheServiceAuthCommand() {
        assertEquals("mooking" to "pw", quakeNetAuth("/msg Q@CServe.quakenet.org AUTH mooking pw"))
        assertEquals("mooking" to "pw", quakeNetAuth("/msg q@cserve.quakenet.org auth mooking pw"))
        assertEquals("mooking" to "pw", quakeNetAuth("PRIVMSG Q@CServe.quakenet.org :AUTH mooking pw"))
        assertEquals("mooking" to "pw", quakeNetAuth("/msg Q AUTH mooking pw"))
        assertNull(quakeNetAuth("/msg NickServ IDENTIFY mooking pw"))
        assertNull(quakeNetAuth("/msg Q@CServe.quakenet.org AUTH mooking"))
    }
}
