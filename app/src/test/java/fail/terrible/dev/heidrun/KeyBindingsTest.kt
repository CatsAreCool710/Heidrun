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

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The chat's keyboard shortcuts: their defaults, how they're saved, and the number keys' modifiers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeyBindingsTest {
    private val defaults = UiSettings()

    @Test
    fun noTwoActionsStartWithTheSameKey() {
        val keys = ChatAction.entries.mapNotNull { a -> defaults.keyFor(a)?.let { it to a } }
        val clashes = keys.groupBy({ it.first }, { it.second }).filterValues { it.size > 1 }
        assertTrue(clashes.toString(), clashes.isEmpty())
    }

    @Test
    fun eachDefaultKeyFindsItsAction() {
        for (a in ChatAction.entries) {
            val k = defaults.keyFor(a) ?: continue
            assertEquals(a, defaults.actionFor(k))
        }
    }

    @Test
    fun repeatLastSpeechIsAChatWideKeyOfItsOwn() {
        val r = ChatAction.entries.single { it.id == "repeat_speech" }
        assertEquals(KeyCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_R), defaults.keyFor(r))
        // From anywhere in the chat, as Stop speaking, not only in the message field.
        assertEquals(false, r.inMessageField)
        val f6 = KeyCombo(keyCode = KeyEvent.KEYCODE_F6)
        assertEquals(r, defaults.copy(keyBindings = mapOf(r.id to f6.encode())).actionFor(f6))
    }

    @Test
    fun anActionWithNoKeyIsNeverPressed() {
        assertNull(defaults.keyFor(ChatAction.PREV_ACTIVE))
        assertNull(defaults.actionFor(KeyCombo(keyCode = KeyEvent.KEYCODE_UNKNOWN)))
        // Turned off, saved as "": no key, and its old one does nothing.
        val off = defaults.copy(keyBindings = mapOf(ChatAction.GO_TO.id to ""))
        assertNull(off.keyFor(ChatAction.GO_TO))
        assertNull(off.actionFor(ChatAction.GO_TO.default))
    }

    @Test
    fun resettingAKeyTakesItFromAnyActionThatHadIt() {
        // GO_TO's key given to another, and GO_TO given another key.
        val other = ChatAction.entries.first { it != ChatAction.GO_TO && defaults.keyFor(it) != null }
        val f5 = KeyCombo(keyCode = KeyEvent.KEYCODE_F5)
        val s = defaults.copy(keyBindings = mapOf(other.id to ChatAction.GO_TO.default.encode(), ChatAction.GO_TO.id to f5.encode()))
        val reset = s.copy(keyBindings = s.resetKey(ChatAction.GO_TO))
        assertEquals(ChatAction.GO_TO.default, reset.keyFor(ChatAction.GO_TO))
        // One key, one action: the other has none now, as when a key is chosen.
        assertNull(reset.keyFor(other))
        assertEquals(ChatAction.GO_TO, reset.actionFor(ChatAction.GO_TO.default))
    }

    @Test
    fun aChosenKeyIsSavedAndReadBack() {
        val combo = KeyCombo(ctrl = true, alt = true, shift = true, meta = true, keyCode = KeyEvent.KEYCODE_F5)
        assertEquals(combo, KeyCombo.decode(combo.encode()))
        val s = defaults.copy(keyBindings = mapOf(ChatAction.GO_TO.id to combo.encode()))
        assertEquals(combo, s.keyFor(ChatAction.GO_TO))
        assertEquals(ChatAction.GO_TO, s.actionFor(combo))
        // Its old key is free again.
        assertNull(s.actionFor(ChatAction.GO_TO.default))
    }

    @Test
    fun aDamagedSavedKeyFallsBackToTheDefault() {
        assertNull(KeyCombo.decode(""))
        assertNull(KeyCombo.decode("ctrl+alt"))
        assertNull(KeyCombo.decode("ctrl+x"))
        val s = defaults.copy(keyBindings = mapOf(ChatAction.GO_TO.id to "ctrl+nonsense"))
        assertEquals(ChatAction.GO_TO.default, s.keyFor(ChatAction.GO_TO))
    }

    @Test
    fun aModifierAloneIsNoShortcut() {
        assertNull(KeyCombo.of(ctrl = true, alt = false, shift = false, meta = false, keyCode = KeyEvent.KEYCODE_CTRL_LEFT))
        assertNull(KeyCombo.of(ctrl = false, alt = false, shift = true, meta = false, keyCode = KeyEvent.KEYCODE_SHIFT_RIGHT))
        assertEquals(KeyEvent.KEYCODE_N, KeyCombo.of(true, false, false, false, KeyEvent.KEYCODE_N)!!.keyCode)
    }

    @Test
    fun keysAreNamedAsPeopleWriteThem() {
        // Letters and function keys are named by Android, which Robolectric doesn't do; these
        // are Heidrun's own names.
        assertEquals("Ctrl+Space", KeyCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_SPACE).describe())
        assertEquals("Alt+Page Up", KeyCombo(alt = true, keyCode = KeyEvent.KEYCODE_PAGE_UP).describe())
        assertEquals("Ctrl+Shift+Up", KeyCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_DPAD_UP).describe())
        assertEquals("Ctrl+Alt+Shift+Meta+Backspace",
            KeyCombo(ctrl = true, alt = true, shift = true, meta = true, keyCode = KeyEvent.KEYCODE_DEL).describe())
    }

    @Test
    fun eachNumberModifierMatchesOnlyItsOwnKeys() {
        val held = listOf(false, true).flatMap { c -> listOf(false, true).flatMap { a -> listOf(false, true).map { s -> Triple(c, a, s) } } }
        for ((c, a, s) in held) {
            val matching = NumberModifier.entries.filter { it.matches(c, a, s) }
            assertTrue("ctrl=$c alt=$a shift=$s: $matching", matching.size <= 1)
        }
        // Off matches nothing at all.
        assertTrue(held.none { (c, a, s) -> NumberModifier.OFF.matches(c, a, s) || NumberModifier.OFF.matchesUpper(c, a, s) })
    }

    @Test
    fun buffersElevenToTwentyDontTakeBuffersOneToTen() {
        // With Ctrl, 11 to 20 are Ctrl+Alt with a number; with Alt, the letter row.
        for (m in NumberModifier.entries - NumberModifier.OFF) {
            if (m.upperRowIsLetters) continue
            for ((c, a, s) in listOf(Triple(true, false, false), Triple(true, false, true))) {
                assertTrue("$m ctrl=$c alt=$a shift=$s", !(m.matches(c, a, s) && m.matchesUpper(c, a, s)))
            }
        }
    }
}
