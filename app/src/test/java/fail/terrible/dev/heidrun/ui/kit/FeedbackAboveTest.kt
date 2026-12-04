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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Controls marked at a screen's foot keep the feedback snackbar above them while they're shown. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeedbackAboveTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theHighestMarkedTopCountsWhileItsShown() {
        val clearance = FeedbackClearance()
        val shown = mutableStateOf(true)
        val any = mutableStateOf(true)
        var density = 1f
        rule.setContent {
            density = androidx.compose.ui.platform.LocalDensity.current.density
            CompositionLocalProvider(LocalFeedbackClearance provides clearance) {
                if (any.value) Column {
                    Box(Modifier.fillMaxWidth().height(100.dp))
                    if (shown.value) Box(Modifier.fillMaxWidth().height(40.dp).feedbackAbove())
                    Box(Modifier.fillMaxWidth().height(20.dp).feedbackAbove())
                }
            }
        }
        rule.waitForIdle()
        assertEquals(100f * density, clearance.top!!, 0.5f)
        shown.value = false
        rule.waitForIdle()
        assertEquals(100f * density, clearance.top!!, 0.5f)
        any.value = false
        rule.waitForIdle()
        assertNull(clearance.top)
    }
}
