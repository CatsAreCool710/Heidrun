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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The paste service: where it posts, what it sends, and how it reads the answer. */
class PasteServiceTest {
    @Test
    fun onlyHttpsIsPostedTo() {
        assertTrue(PasteService.isUsable("https://pastebin.cloud"))
        assertTrue(PasteService.isUsable(" https://paste.example/api "))
        assertFalse(PasteService.isUsable("http://paste.example"))
        assertFalse(PasteService.isUsable(""))
        assertFalse(PasteService.isUsable(null))
        assertFalse(PasteService.isUsable("not a url"))
    }

    @Test
    fun aKnownPasteSiteStandsForItsApi() {
        assertEquals("https://pastebin.cloud/api.php?action=paste", PasteService.endpoint("https://pastebin.cloud"))
        assertEquals("https://www.pastebin.cloud/api.php?action=paste", PasteService.endpoint("https://www.pastebin.cloud/"))
        assertEquals("https://paste.example/api.php?x=1&action=paste", PasteService.endpoint("https://paste.example/api.php?x=1"))
        assertEquals("https://paste.example/api.php?action=new", PasteService.endpoint("https://paste.example/api.php?action=new"))
        // Anything else is posted to as given, as plain text.
        assertEquals("https://paste.example/upload", PasteService.endpoint("https://paste.example/upload"))
        assertEquals("https://pastebin.cloud/raw", PasteService.endpoint("https://pastebin.cloud/raw"))
        assertFalse(PasteService.isPasteApi("https://paste.example/upload"))
    }

    @Test
    fun theBodyIsJsonWithEverythingEscaped() {
        val text = "line \"one\"\n\tback\\slash\u0001"
        val body = PasteService.pasteApiBody(text, "")
        assertTrue(body, body.startsWith("{\"content\":\"line \\\"one\\\"\\n\\tback\\\\slash\\u0001\""))
        assertTrue(body.contains("\"visibility\":\"unlisted\""))
        // And back again, as written.
        val quoted = PasteService.jsonString(text)
        assertEquals(text, PasteService.jsonUnescape(quoted.removeSurrounding("\"")))
    }

    @Test
    fun theLinkIsFoundInTheAnswer() {
        assertEquals("https://pastebin.cloud/p/1", PasteService.linkFromResponse("""{"success":true,"paste":{"id":1,"url":"https:\/\/pastebin.cloud\/p\/1"}}"""))
        assertEquals("https://x.example/2", PasteService.linkFromResponse("""{"link":"https://x.example/2"}"""))
        assertEquals("https://x.example/3", PasteService.linkFromResponse("https://x.example/3\n"))
        assertEquals("https://x.example/4", PasteService.linkFromResponse("Your paste is at https://x.example/4."))
        // A field that isn't a link is passed over for one that is.
        assertEquals("https://x.example/5", PasteService.linkFromResponse("""{"url":"/relative","note":"see https://x.example/5"}"""))
        assertNull(PasteService.linkFromResponse("no link here"))
    }

    @Test
    fun refusalsAndErrorsAreRead() {
        assertEquals("too big", PasteService.errorFromResponse("""{"error":"too big"}"""))
        assertNull(PasteService.errorFromResponse("""{"error":""}"""))
        assertEquals("spam", PasteService.refusalFromResponse("""{"success":false,"error":"spam"}"""))
        assertEquals("the service refused the paste", PasteService.refusalFromResponse("""{"success": false}"""))
        assertEquals("held for review", PasteService.refusalFromResponse("""{"status":"pending_review","message":"held for review","url":"https://x/1"}"""))
        assertNull(PasteService.refusalFromResponse("""{"success":true,"url":"https://x/1"}"""))
        assertNull(PasteService.refusalFromResponse("https://x/1"))
    }

    @Test
    fun anAddressThatIsntHttpsIsntTried() {
        val r = PasteService.upload("http://paste.example", "hello", "")
        assertNull(r.url)
        assertTrue(r.error!!.contains("https"))
    }
}
