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

package fail.terrible.dev.heidrun.script

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * http.get, http.post and media.upload as a script writes them: what's asked of the host, and
 * the answer reaching the script's signal with what it passed along.
 */
class HexHttpTest {
    @Test
    fun aGetAnswersOnItsSignalWithWhatWasPassedAlong() {
        val h = Hex("t" to """
            alias t { http.get https://api.example/q?x=1 got §1 extra }
            on SIGNAL:got { echo -a §httpok §httpstatus [§httpbody] §1 §2 }
        """)
        h.host.http = { ScriptHttpResponse(true, 200, "hello") }
        h.cmd("t word")
        assertEquals("https://api.example/q?x=1", h.host.requests.single().url)
        assertEquals("GET", h.host.requests.single().method)
        assertEquals(listOf("true 200 [hello] word extra"), h.out)
    }

    @Test
    fun theAnswerGoesBackWhereItWasAskedFrom() {
        val h = Hex("t" to """
            alias t { http.get https://api.example/ got }
            on SIGNAL:got { echo §httpbody }
        """)
        h.host.http = { ScriptHttpResponse(true, 200, "back") }
        h.cmd("t", network = "netA", buffer = "#here")
        assertEquals(FakeHost.Line("netA", "#here", "back"), h.host.echoes.single())
    }

    @Test
    fun aFailureSaysWhy() {
        val h = Hex("t" to """
            alias t { http.get https://api.example/ got }
            on SIGNAL:got { echo -a §httpok §httpstatus [§httperror] }
        """)
        h.host.http = { ScriptHttpResponse(false, 0, "", "blocked by policy") }
        h.cmd("t")
        assertEquals(listOf("false 0 [blocked by policy]"), h.out)
    }

    @Test
    fun whereTheNetworkIsntAllowedNothingIsAsked() {
        val h = Hex("t" to """
            alias t { http.get http://10.0.0.1/ got }
            on SIGNAL:got { echo -a §httpok [§httperror] }
        """)
        h.host.allowNetwork = false
        h.cmd("t")
        assertTrue(h.host.requests.isEmpty())
        assertEquals(listOf("false [network not permitted: http://10.0.0.1/]"), h.out)
    }

    @Test
    fun aPostSendsItsBodyTypeAndHeaders() {
        val h = Hex("t" to """
            alias t {
              http.post -t application/json -h X-One:1 -h X-Two:2 https://api.example/p {"a":1} done
            }
            on SIGNAL:done { echo -a §httplocation }
        """)
        h.host.http = { ScriptHttpResponse(true, 201, "", location = "https://api.example/p/9") }
        h.cmd("t")
        val r = h.host.requests.single()
        assertEquals("POST", r.method)
        assertEquals("""{"a":1}""", r.body)
        assertEquals("application/json", r.contentType)
        assertEquals(mapOf("X-One" to "1", "X-Two" to "2"), r.headers)
        assertEquals(listOf("https://api.example/p/9"), h.out)
    }

    @Test
    fun aHeaderFromAVariableKeepsItsSpaces() {
        val h = Hex("t" to """
            alias t {
              set %auth Authorization: Bearer abc
              http.get -h %auth https://api.example/ got
            }
        """)
        h.cmd("t")
        assertEquals(mapOf("Authorization" to "Bearer abc"), h.host.requests.single().headers)
    }

    @Test
    fun aBodyFromAVariableIsSentWhole() {
        val h = Hex("t" to """
            alias t {
              set %b several words here
              http.post -b %b https://api.example/ done ctx
            }
            on SIGNAL:done { echo -a §1 }
        """)
        h.cmd("t")
        assertEquals("several words here", h.host.requests.single().body)
        assertNull(h.host.requests.single().contentType)
        assertEquals(listOf("ctx"), h.out)
    }

    @Test
    fun aStatementMissingItsSignalAsksNothing() {
        val h = Hex("t" to """
            alias t { http.get https://api.example/ | http.post https://api.example/ body | http.get -h }
        """)
        h.cmd("t")
        assertTrue(h.host.requests.isEmpty())
    }

    @Test
    fun anUploadNamesItsFileFieldsAndOwner() {
        val h = Hex("img" to """
            alias up { media.upload -h X-Key:k -p expires=1h -f image https://up.example/ §1 sent first }
            alias raw { media.upload -r https://up.example/ §1 sent }
            on SIGNAL:sent { echo -a §httpok §httplocation §1 }
        """)
        h.host.upload = { ScriptHttpResponse(true, 201, "", location = "https://up.example/f/1") }
        h.cmd("up tok123")
        val u = h.host.uploads.single()
        assertEquals("https://up.example/", u.url)
        assertEquals("tok123", u.token)
        assertEquals("image", u.field)
        assertEquals(mapOf("X-Key" to "k"), u.headers)
        assertEquals(mapOf("expires" to "1h"), u.formFields)
        assertEquals("img", u.owner)
        assertEquals(listOf("true https://up.example/f/1 first"), h.out)
        h.cmd("raw tok123")
        assertNull(h.host.uploads.last().field)
    }

    @Test
    fun anUploadWhereTheNetworkIsntAllowedIsNeverAsked() {
        val h = Hex("img" to """
            alias up { media.upload http://192.168.1.2/ tok sent }
            on SIGNAL:sent { echo -a §httpok [§httperror] }
        """)
        h.host.allowNetwork = false
        h.cmd("up")
        assertTrue(h.host.uploads.isEmpty())
        assertEquals(listOf("false [network not permitted: http://192.168.1.2/]"), h.out)
    }

    @Test
    fun anAnswerArrivingAfterAReloadIsDropped() {
        val h = Hex("t" to """
            alias t { http.get https://api.example/ got }
            on SIGNAL:got { echo -a late }
        """)
        var answer: (() -> Unit)? = null
        val host = object : ScriptHost by h.host {
            override fun httpRequest(req: ScriptHttpRequest, onResult: (ScriptHttpResponse) -> Unit) {
                answer = { onResult(ScriptHttpResponse(true, 200, "x")) }
            }
        }
        val engine = ScriptEngine(host, HexScriptBackend())
        engine.start()
        engine.loadScript("t", "alias t { http.get https://api.example/ got }\non SIGNAL:got { echo -a late }")
        engine.runCommand("t", "", "net", "#chan")
        engine.resetHandlers()
        answer!!()
        assertTrue(h.out.isEmpty())
    }
}
