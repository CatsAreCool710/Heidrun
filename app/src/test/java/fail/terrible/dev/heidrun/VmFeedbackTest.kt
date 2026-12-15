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

import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

/** How the app tells the user something: a snackbar in front, a toast behind. */
class VmFeedbackTest : VmTest() {

    /**
     * Runs the main looper a message at a time, up to [most], until nothing is due. A message
     * that posts itself again never lets it rest. Returns whether it came to rest.
     */
    private fun settles(most: Int = 1_000): Boolean {
        val looper = shadowOf(Looper.getMainLooper())
        repeat(most) {
            if (looper.isIdle) return true
            looper.runOneTask()
        }
        return looper.isIdle
    }

    /**
     * Whether what was posted came to rest. Heidrun is brought to the front after, where a
     * message still posting itself would stop, so closing the app can run the looper out.
     */
    private fun settlesInTheBackground(): Boolean = settles().also { AppVisibility.isForeground = true }

    @Test
    fun inTheBackgroundItsAToastShownOnce() {
        val h = app()
        h.background()
        assertTrue(settles())
        ShadowToast.reset()
        h.vm.feedback("Pinned #chan", Feedback.RESULT)
        assertTrue("the message kept posting itself", settlesInTheBackground())
        assertEquals(1, ShadowToast.shownToastCount())
        assertEquals("Pinned #chan", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun fromAnotherThreadInTheBackgroundToo() {
        val h = app()
        h.background()
        assertTrue(settles())
        ShadowToast.reset()
        kotlin.concurrent.thread { h.vm.toastText("Sent to BouncerServ") }.join()
        assertTrue("the message kept posting itself", settlesInTheBackground())
        assertEquals(1, ShadowToast.shownToastCount())
        assertEquals("Sent to BouncerServ", ShadowToast.getTextOfLatestToast())
    }
}
