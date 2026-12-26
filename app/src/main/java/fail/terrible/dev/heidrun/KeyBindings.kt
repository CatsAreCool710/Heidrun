/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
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

/**
 * A key and its modifiers, saved as "ctrl+alt+47" (modifiers, then Android's key code), so
 * that every keyboard layout and language says the same thing.
 */
data class KeyCombo(
    val ctrl: Boolean = false,
    val alt: Boolean = false,
    val shift: Boolean = false,
    val meta: Boolean = false,
    val keyCode: Int,
) {
    fun encode(): String = listOfNotNull(
        "ctrl".takeIf { ctrl }, "alt".takeIf { alt }, "shift".takeIf { shift }, "meta".takeIf { meta }, keyCode.toString(),
    ).joinToString("+")

    /** "Ctrl+Alt+S", as people write keys. */
    fun describe(): String = listOfNotNull(
        "Ctrl".takeIf { ctrl }, "Alt".takeIf { alt }, "Shift".takeIf { shift }, "Meta".takeIf { meta }, keyName(keyCode),
    ).joinToString("+")

    companion object {
        fun decode(s: String): KeyCombo? {
            val parts = s.split("+")
            val code = parts.lastOrNull()?.toIntOrNull() ?: return null
            return KeyCombo("ctrl" in parts, "alt" in parts, "shift" in parts, "meta" in parts, code)
        }

        /** Keys that only modify, never a shortcut on their own. */
        private val MODIFIERS = setOf(
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT, KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT,
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT, KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT,
            KeyEvent.KEYCODE_FUNCTION, KeyEvent.KEYCODE_CAPS_LOCK, KeyEvent.KEYCODE_NUM_LOCK, KeyEvent.KEYCODE_SCROLL_LOCK,
        )

        /** The combination pressed, or null for a modifier key alone. */
        fun of(ctrl: Boolean, alt: Boolean, shift: Boolean, meta: Boolean, keyCode: Int): KeyCombo? =
            if (keyCode in MODIFIERS || keyCode == KeyEvent.KEYCODE_UNKNOWN) null else KeyCombo(ctrl, alt, shift, meta, keyCode)

        private val NAMES = mapOf(
            KeyEvent.KEYCODE_MOVE_END to "End", KeyEvent.KEYCODE_MOVE_HOME to "Home", KeyEvent.KEYCODE_SPACE to "Space",
            KeyEvent.KEYCODE_PAGE_UP to "Page Up", KeyEvent.KEYCODE_PAGE_DOWN to "Page Down", KeyEvent.KEYCODE_DPAD_LEFT to "Left",
            KeyEvent.KEYCODE_DPAD_RIGHT to "Right", KeyEvent.KEYCODE_DPAD_UP to "Up", KeyEvent.KEYCODE_DPAD_DOWN to "Down",
            KeyEvent.KEYCODE_ENTER to "Enter", KeyEvent.KEYCODE_TAB to "Tab", KeyEvent.KEYCODE_ESCAPE to "Escape",
            KeyEvent.KEYCODE_DEL to "Backspace", KeyEvent.KEYCODE_FORWARD_DEL to "Delete", KeyEvent.KEYCODE_GRAVE to "`",
            KeyEvent.KEYCODE_MINUS to "-", KeyEvent.KEYCODE_EQUALS to "=", KeyEvent.KEYCODE_LEFT_BRACKET to "[",
            KeyEvent.KEYCODE_RIGHT_BRACKET to "]", KeyEvent.KEYCODE_BACKSLASH to "\\", KeyEvent.KEYCODE_SEMICOLON to ";",
            KeyEvent.KEYCODE_APOSTROPHE to "'", KeyEvent.KEYCODE_COMMA to ",", KeyEvent.KEYCODE_PERIOD to ".",
            KeyEvent.KEYCODE_SLASH to "/",
        )

        fun keyName(code: Int): String = NAMES[code]
            ?: KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").split("_")
                .joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.uppercase() } }
    }
}

/** The chat's actions with a key that can be changed, each with the key it starts with. */
enum class ChatAction(val id: String, val labelRes: Int, val default: KeyCombo) {
    NEXT_BUFFER("next_buffer", R.string.key_next_buffer, KeyCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_N)),
    PREV_BUFFER("prev_buffer", R.string.key_prev_buffer, KeyCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_P)),
    NEXT_ACTIVE("next_active", R.string.key_next_active, KeyCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_A)),
    // No key by default: Alt+Shift+Up, the obvious one, is a screen reader's.
    PREV_ACTIVE("prev_active", R.string.key_prev_active, KeyCombo(keyCode = KeyEvent.KEYCODE_UNKNOWN)),
    NEXT_NETWORK("next_network", R.string.key_next_network, KeyCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_X)),
    GO_TO("go_to", R.string.switcher_title, KeyCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_G)),
    UNREAD_SUMMARY("unread_summary", R.string.key_unread_summary, KeyCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_S)),
    FIRST_UNREAD("first_unread", R.string.key_first_unread, KeyCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_J)),
    // Not Ctrl+End: SandFly's default keymap takes it outside text fields, and in the message
    // field it moves to the end of the text. Next to Ctrl+J, the first unread.
    NEWEST("newest", R.string.key_newest, KeyCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_J)),
    // The other end, as irssi's Ctrl+Home: the oldest line kept, loaded from the history. Not
    // Ctrl+Home, which moves to the start of the text being typed.
    OLDEST("oldest", R.string.key_oldest, KeyCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_K)),
    STOP_SPEAKING("stop_speaking", R.string.review_stop, KeyCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_SPACE)),
    // R for repeat. TalkBack's and SandFly's keys with Ctrl+Shift+R need their own key held too.
    REPEAT_SPEECH("repeat_speech", R.string.review_repeat_speech, KeyCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_R)),
    // Reviewing messages from the message field, one at a time.
    REVIEW_PREVIOUS("review_previous", R.string.key_review_previous, KeyCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_DPAD_UP)),
    REVIEW_NEXT("review_next", R.string.key_review_next, KeyCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_DPAD_DOWN)),
    // Not Ctrl+Shift+End, which selects to the end of the text being typed.
    REVIEW_NEWEST("review_newest", R.string.key_review_newest, KeyCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_N)),
    // Read the reviewed message again, and copy it.
    REVIEW_REPEAT("review_repeat", R.string.key_review_repeat, KeyCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_SPACE)),
    REVIEW_COPY("review_copy", R.string.key_review_copy, KeyCombo(ctrl = true, shift = true, keyCode = KeyEvent.KEYCODE_C)),
    // Sends whether or not Enter does. Ctrl+Enter is free in SandFly's and TalkBack's keymaps.
    SEND("send", R.string.chat_send_message, KeyCombo(ctrl = true, keyCode = KeyEvent.KEYCODE_ENTER)),
    ;

    /** Actions for the message field, handled there rather than chat-wide. */
    val inMessageField: Boolean get() = this == REVIEW_PREVIOUS || this == REVIEW_NEXT || this == REVIEW_NEWEST ||
        this == REVIEW_REPEAT || this == REVIEW_COPY || this == SEND
}

/** The modifier held with the number keys: for buffers 1 to 20, or for reading recent messages. */
enum class NumberModifier(val label: String?) {
    ALT("Alt"), CTRL("Ctrl"), CTRL_ALT("Ctrl+Alt"), ALT_SHIFT("Alt+Shift"), CTRL_SHIFT("Ctrl+Shift"), OFF(null);

    /**
     * Buffers 11 to 20: with Alt in the modifier, the letter row Q to O; otherwise the number
     * row with Alt added, so Ctrl gives Ctrl+Alt+1 to Ctrl+Alt+0.
     */
    val upperRowIsLetters: Boolean get() = this == ALT || this == ALT_SHIFT || this == CTRL_ALT

    fun matchesUpper(ctrl: Boolean, alt: Boolean, shift: Boolean): Boolean = when (this) {
        CTRL -> ctrl && alt && !shift
        CTRL_SHIFT -> ctrl && alt && shift
        else -> matches(ctrl, alt, shift)
    }

    fun matches(ctrl: Boolean, alt: Boolean, shift: Boolean): Boolean = when (this) {
        ALT -> alt && !ctrl && !shift
        CTRL -> ctrl && !alt && !shift
        CTRL_ALT -> ctrl && alt && !shift
        ALT_SHIFT -> alt && shift && !ctrl
        CTRL_SHIFT -> ctrl && shift && !alt
        OFF -> false
    }
}

/** The key for [action]: the one chosen, none if turned off (saved as ""), or its default. */
fun UiSettings.keyFor(action: ChatAction): KeyCombo? {
    val saved = keyBindings[action.id] ?: return action.default.takeIf { it.keyCode != KeyEvent.KEYCODE_UNKNOWN }
    return if (saved.isEmpty()) null else KeyCombo.decode(saved) ?: action.default
}

/**
 * The key bindings with [action] back on its default key. The key moves there from any action
 * given it since, as a key chosen does, so one key never does two things.
 */
fun UiSettings.resetKey(action: ChatAction): Map<String, String> {
    val reset = copy(keyBindings = keyBindings - action.id)
    val key = reset.keyFor(action) ?: return reset.keyBindings
    val taken = ChatAction.entries.firstOrNull { it != action && reset.keyFor(it) == key }
    return if (taken == null) reset.keyBindings else reset.keyBindings + (taken.id to "")
}

/** The action the combination is the key for, if any. */
fun UiSettings.actionFor(combo: KeyCombo): ChatAction? = ChatAction.entries.firstOrNull { keyFor(it) == combo }
