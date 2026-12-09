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

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import fail.terrible.dev.heidrun.UiSettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * On one page, a search result jumps to its page's heading by the key "hdr_" and the page's
 * name, so each page that's a search result starts with that heading.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnePageHeadingsTest {
    @get:Rule
    val rule = createComposeRule()

    /** For each of [pages], the key of the first item [content] draws for it. */
    private fun firstKeys(pages: List<SettingsCategory>, content: LazyListScope.(SettingsCategory) -> Unit): List<Any?> {
        lateinit var list: LazyListState
        var page by mutableStateOf(pages.first())
        rule.setContent {
            list = rememberLazyListState()
            LazyColumn(state = list) { content(page) }
        }
        return pages.map { p ->
            page = p
            rule.waitForIdle()
            list.layoutInfo.visibleItemsInfo.firstOrNull()?.key
        }
    }

    @Test
    fun eachServerNoticeGroupStartsWithItsHeading() {
        val pages = SNOTE_GROUPS.map { it.first }
        assertEquals(pages.map { "hdr_${it.name}" }, firstKeys(pages) { snoteGroupSettings(it, UiSettings(), {}, onePage = true) })
    }

    @Test
    fun eachSystemInfoGroupStartsWithItsHeading() {
        val pages = SYSINFO_GROUPS.map { it.first }
        assertEquals(pages.map { "hdr_${it.name}" }, firstKeys(pages) { sysinfoPartSettings(it, UiSettings(sysinfoEnabled = true), {}, onePage = true) })
    }
}
