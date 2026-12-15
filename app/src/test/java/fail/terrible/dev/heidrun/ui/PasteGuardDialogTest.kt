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

package fail.terrible.dev.heidrun.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.PasteGuardRequest
import fail.terrible.dev.heidrun.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The long paste dialog: where Upload sends the text is said before it's chosen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PasteGuardDialogTest {
    @get:Rule
    val rule = createComposeRule()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun uploadNamesThePasteSite() {
        val req = PasteGuardRequest("net::#c", "a\nb\nc", lines = 3, waitMs = 0, batched = false, canUpload = true,
            uploadSite = "pastebin.cloud")
        rule.setContent { PasteGuardDialog(req) {} }
        rule.onNodeWithText(ctx.getString(R.string.paste_upload_to, "pastebin.cloud")).assertExists()
    }

    @Test
    fun aLineCutInThePreviewIsMarked() {
        val long = (1..40).joinToString(" ") { "w$it" }
        val req = PasteGuardRequest("net::#c", "$long\nb\nc", lines = 3, waitMs = 0, batched = false, canUpload = false)
        rule.setContent { PasteGuardDialog(req) {} }
        rule.onNodeWithText(long.take(120) + "\u2026", substring = true).assertExists()
    }
}
