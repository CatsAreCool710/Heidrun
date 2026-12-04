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

package fail.terrible.dev.heidrun.ui.kit

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A region that comes and goes says its text when it comes, by having it change from nothing, but
 * not again for coming back with what it said last: then it's there from the start, no change.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnnouncedWhenSettledTest {
    @get:Rule
    val rule = createComposeRule()

    private val shown = mutableStateOf(true)
    private val text = mutableStateOf("/join, 1 of 2")
    private val lastSaid = mutableStateOf("")

    /** Changes what's composed, as the app does: on the main thread, then applied. */
    private fun set(change: () -> Unit) = rule.runOnUiThread { change(); Snapshot.sendApplyNotifications() }

    /** What the region holds a moment later, well before it settles; null while it's away. */
    private fun holds(): String? {
        rule.mainClock.advanceTimeBy(100)
        return rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).fetchSemanticsNodes()
            .firstOrNull()?.let { it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull().orEmpty() }
    }

    @Test
    fun itSaysItsTextOnComingButNotOnComingBackWithIt() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            if (shown.value) Box(Modifier.announcedWhenSettled(text.value, fromEmpty = true, lastSaid = lastSaid))
        }
        assertEquals("", holds())
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals("/join, 1 of 2", holds())

        set { shown.value = false }
        assertEquals(null, holds())
        set { shown.value = true }
        assertEquals("/join, 1 of 2", holds())

        // Something new to say is said, coming back or not.
        set { shown.value = false }
        holds()
        set { text.value = "/join, 1 of 1" }
        set { shown.value = true }
        assertEquals("", holds())
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals("/join, 1 of 1", holds())
    }
}
