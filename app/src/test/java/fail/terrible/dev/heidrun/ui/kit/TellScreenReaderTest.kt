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

import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** tellScreenReader says each thing every time, and nothing while no screen reader is on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TellScreenReaderTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val manager = shadowOf(ctx.getSystemService(AccessibilityManager::class.java))

    private fun said(): List<String> = manager.sentAccessibilityEvents
        .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
        .map { it.text.joinToString("") }

    @Test
    fun theSameWordsAreSaidEachTime() {
        manager.setEnabled(true)
        ctx.tellScreenReader("😄 added")
        ctx.tellScreenReader("😄 added")
        assertEquals(listOf("😄 added", "😄 added"), said())
    }

    @Test
    fun nothingIsSentWithNoScreenReaderOn() {
        manager.setEnabled(false)
        ctx.tellScreenReader("😄 added")
        assertEquals(emptyList<String>(), said())
    }
}
