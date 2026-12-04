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
import android.content.ContextWrapper
import android.content.res.Resources
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.Selection
import android.text.Spannable
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.util.TypedValue
import android.view.ActionMode
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.PopupWindow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import fail.terrible.dev.heidrun.R

/**
 * The message field's text box, which says when its cursor moves, as a TextWatcher doesn't. A
 * plain EditText: the app draws with Compose, not AppCompat's themes, so AppCompat's tinting has
 * nothing to tint from.
 */
@android.annotation.SuppressLint("AppCompatCustomView")
internal class MessageEditText(ctx: Context) : EditText(ctx) {
    /** Called as the cursor or selection moves. */
    var onSelection: ((Int, Int) -> Unit)? = null

    /** True while the field is set from the composer, so that isn't sent back to it. */
    var applying = false

    /** True while the field takes focus without its keyboard, such as as a panel closes. */
    var quietFocus = false

    /** The labels of the field's actions, and the ids they were given. */
    var actionLabels: List<String> = emptyList()
    var actionIds: List<Int> = emptyList()

    /**
     * The on-screen keyboard's Enter key is Send, and sends; otherwise it starts a new line. The
     * keyboard is told again as it changes.
     */
    var enterSends = false
        set(value) {
            if (field == value) return
            field = value
            context.getSystemService(InputMethodManager::class.java)?.restartInput(this)
        }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val connection = super.onCreateInputConnection(outAttrs)
        // A field of several lines tells the keyboard its Enter key starts a new line; without
        // that, the keyboard shows the field's action, Send.
        if (enterSends) outAttrs.imeOptions = outAttrs.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION.inv()
        return connection
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        onSelection?.invoke(selStart, selEnd)
    }
}

/** Lets the composer reach the message field's text box, to hide the keyboard or leave the field. */
internal class MessageFieldControl {
    internal var edit: EditText? = null

    fun hideKeyboard() {
        val e = edit ?: return
        e.context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(e.windowToken, 0)
    }

    fun clearFocus() {
        edit?.clearFocus()
    }

    /**
     * Puts the cursor back in the field without the keyboard, as a panel in its place closes. The
     * field often kept its focus under the panel, so a screen reader is told it has it again, and
     * goes back to it rather than to whatever was touched before the panel.
     */
    fun focusWithoutKeyboard() {
        val e = edit ?: return
        if (e.hasFocus()) {
            e.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED)
            return
        }
        (e as? MessageEditText)?.quietFocus = true
        e.requestFocus()
        (e as? MessageEditText)?.quietFocus = false
    }

    /** Puts the cursor in the field and brings the keyboard up, as touching it does. */
    fun showKeyboard() {
        val e = edit ?: return
        e.requestFocus()
        e.context.getSystemService(InputMethodManager::class.java)?.showSoftInput(e, 0)
    }
}

/** The background colour chosen for what's typed next, shown on the whole message. */
private class WholeBackground(colour: Int) : BackgroundColorSpan(colour)

/** The text box, with "Message" as its placeholder and its name. */
private class MessageFieldViews(ctx: Context) : FrameLayout(ctx) {
    val edit = MessageEditText(ctx)
    var background: Int? = null
    var popup: SuggestionPopup? = null

    init {
        edit.id = View.generateViewId()
        edit.background = null
        edit.setPadding(0, 0, 0, 0)
        edit.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        // Says it sends, so a keyboard with a send action can use it, while Enter on the
        // keyboard starts a new line unless enterSends.
        edit.imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION or EditorInfo.IME_FLAG_NO_FULLSCREEN
        edit.minLines = 1
        // Grows with what's typed up to six lines, then scrolls.
        edit.maxLines = 6
        edit.isVerticalScrollBarEnabled = true
        // Empty, the placeholder is the field's name, as "Message, Edit box". With text, the name
        // follows the role, "hello, Edit box, Message", as a labelled field's does.
        ViewCompat.setAccessibilityDelegate(edit, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                if (edit.length() > 0) info.stateDescription = edit.hint
            }
        })
        addView(edit, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
    }

    /** Puts the formatting in what's typed, and the background colour chosen, on the text. */
    fun restyle(text: Spannable) {
        showMircFormatting(text)
        text.getSpans(0, text.length, WholeBackground::class.java).forEach { text.removeSpan(it) }
        background?.let { text.setSpan(WholeBackground(it), 0, text.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE) }
    }
}

/**
 * [base], with Android's own name for a pop-up window, "Popup Window", reading [title]. A pop-up
 * takes that name from its context when it's shown, and screen readers call its window by it; an
 * app has no other way to name one, and a pane title is also said aloud as the pop-up appears.
 */
private class TitledPopupContext(base: Context, title: String) : ContextWrapper(base) {
    @Suppress("DEPRECATION") // The only way to make Resources answering for one string.
    private val titled = object : Resources(base.resources.assets, base.resources.displayMetrics, base.resources.configuration) {
        @android.annotation.SuppressLint("DiscouragedApi") // Android's own string, not public to look up otherwise.
        private val untitled = getSystem().getIdentifier("popup_window_default_title", "string", "android")
        override fun getText(id: Int): CharSequence = if (id != 0 && id == untitled) title else super.getText(id)
        override fun getString(id: Int): String = if (id != 0 && id == untitled) title else super.getString(id)
    }

    override fun getResources(): Resources = titled
}

/**
 * The suggestions, in a pop-up attached to the message field and drawn just above where they
 * were: [bottom] is where its bottom edge goes, in the window. It never takes the keyboard's focus,
 * so the keyboard stays up, and as it's attached to the field, the screen reader says suggestions
 * are available and moves into them from the field with a swipe right.
 */
private class SuggestionPopup(
    private val anchor: EditText,
    parent: CompositionContext,
    content: State<(@Composable () -> Unit)?>,
) {
    private val view = ComposeView(anchor.context).apply {
        id = View.generateViewId()
        setParentCompositionContext(parent)
        setContent { content.value?.invoke() }
    }
    // Made from a context naming it Suggestions, so screen readers call its window that rather
    // than "Popup Window", and plain, as a pop-up made from its view alone is: no elevation,
    // transitions or overlapping the field.
    private val window = PopupWindow(TitledPopupContext(anchor.context, anchor.context.getString(R.string.chat_suggestions))).apply {
        contentView = view
        width = ViewGroup.LayoutParams.WRAP_CONTENT
        height = ViewGroup.LayoutParams.WRAP_CONTENT
        elevation = 0f
        enterTransition = null
        exitTransition = null
        overlapAnchor = false
        animationStyle = -1
        isFocusable = false
        isOutsideTouchable = false
        inputMethodMode = PopupWindow.INPUT_METHOD_NEEDED
        setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        isClippingEnabled = false
    }
    private var bottom = 0

    init {
        // It grows from the top, so it's moved up as what it shows grows or shrinks.
        view.addOnLayoutChangeListener { _, _, top, _, b, _, oldTop, _, oldB ->
            if (b - top != oldB - oldTop) place()
        }
    }

    fun show(wanted: Boolean, bottomInWindow: Int) {
        bottom = bottomInWindow
        if (!wanted || !anchor.isAttachedToWindow || anchor.windowToken == null) {
            if (window.isShowing) window.dismiss()
            return
        }
        if (view.findViewTreeLifecycleOwner() == null) {
            view.setViewTreeLifecycleOwner(anchor.findViewTreeLifecycleOwner())
            view.setViewTreeSavedStateRegistryOwner(anchor.findViewTreeSavedStateRegistryOwner())
            view.setViewTreeViewModelStoreOwner(anchor.findViewTreeViewModelStoreOwner())
        }
        val width = anchor.rootView.width
        if (window.isShowing) {
            if (window.width != width) window.update(width, -1)
            place()
        } else {
            window.width = width
            val (x, y) = offsets()
            window.showAsDropDown(anchor, x, y)
        }
    }

    /** From below the field, across the window from its left edge and up to [bottom]. */
    private fun offsets(): Pair<Int, Int> {
        val at = IntArray(2)
        anchor.getLocationInWindow(at)
        return -at[0] to bottom - at[1] - anchor.height - view.height
    }

    private fun place() {
        if (!window.isShowing) return
        val (x, y) = offsets()
        window.update(anchor, x, y, -1, -1)
    }

    fun dismiss() {
        window.dismiss()
    }
}

/**
 * The message field: an Android text box rather than a Compose one, so that the suggestions can
 * be a pop-up attached to it, which the screen reader offers to move into without leaving the
 * keyboard. It does that only for a real text box with a window attached to it.
 *
 * [value] is the composer's text, kept in step both ways. [onKey] has keys from a physical
 * keyboard first, and [onSend] is a keyboard's send action; [actions] are the screen reader's actions on the field, and [menu] is added to
 * its text menu. [suggestions] is shown in the pop-up while the field has focus, its bottom edge
 * at [suggestionsBottom] in the window.
 */
@Composable
internal fun MessageField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String,
    textStyle: TextStyle,
    labelColor: Color,
    cursorColor: Color,
    background: Color,
    onFocusChange: (Boolean) -> Unit,
    onKey: (KeyEvent) -> Boolean,
    onSend: () -> Unit,
    actions: List<Pair<String, () -> Unit>>,
    menu: List<Pair<String, () -> Unit>>,
    suggestionsBottom: Int,
    suggestions: (@Composable () -> Unit)?,
    control: MessageFieldControl,
    modifier: Modifier = Modifier,
    /** The on-screen keyboard's Enter key sends; see [MessageEditText.enterSends]. */
    enterSends: Boolean = false,
) {
    val change = rememberUpdatedState(onValueChange)
    val focusChange = rememberUpdatedState(onFocusChange)
    val key = rememberUpdatedState(onKey)
    val send = rememberUpdatedState(onSend)
    val actionsNow = rememberUpdatedState(actions)
    val menuNow = rememberUpdatedState(menu)
    val shownSuggestions = rememberUpdatedState(suggestions)
    val parent = rememberCompositionContext()
    var focused by remember { mutableStateOf(false) }
    val typeface = LocalFontFamilyResolver.current.resolve(
        textStyle.fontFamily, textStyle.fontWeight ?: FontWeight.Normal, textStyle.fontStyle ?: FontStyle.Normal,
    ).value as? Typeface
    val textSize = textStyle.fontSize.takeIf { it.isSp }?.value ?: 16f

    AndroidView(
        factory = { ctx ->
            MessageFieldViews(ctx).also { v ->
                val e = v.edit
                control.edit = e
                v.popup = SuggestionPopup(e, parent, shownSuggestions)
                e.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: Editable) {
                        v.restyle(s)
                        if (!e.applying) change.value(
                            TextFieldValue(s.toString(), TextRange(Selection.getSelectionStart(s).coerceAtLeast(0), Selection.getSelectionEnd(s).coerceAtLeast(0)))
                        )
                    }
                })
                e.onSelection = { start, end ->
                    if (!e.applying) change.value(TextFieldValue(e.text.toString(), TextRange(start.coerceAtLeast(0), end.coerceAtLeast(0))))
                }
                e.setOnKeyListener { _, _, ev -> key.value(KeyEvent(ev)) }
                e.setOnEditorActionListener { _, action, _ ->
                    (action == EditorInfo.IME_ACTION_SEND).also { if (it) send.value() }
                }
                e.setOnFocusChangeListener { _, has ->
                    focused = has
                    focusChange.value(has)
                    // As the Compose field did, the keyboard comes up as the field takes focus.
                    if (has && !e.quietFocus) ctx.getSystemService(InputMethodManager::class.java)?.showSoftInput(e, 0)
                }
                // The formatting items go in the text menu, after Cut, Copy and Paste, both with
                // text selected and with only the cursor.
                val menuCallback = object : ActionMode.Callback {
                    override fun onCreateActionMode(mode: ActionMode, m: Menu): Boolean {
                        menuNow.value.forEachIndexed { i, (title, _) -> m.add(Menu.NONE, MENU_ITEM + i, MENU_ORDER + i, title) }
                        return true
                    }
                    override fun onPrepareActionMode(mode: ActionMode, m: Menu) = false
                    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                        val picked = menuNow.value.getOrNull(item.itemId - MENU_ITEM) ?: return false
                        picked.second()
                        mode.finish()
                        return true
                    }
                    override fun onDestroyActionMode(mode: ActionMode) = Unit
                }
                e.customSelectionActionModeCallback = menuCallback
                e.customInsertionActionModeCallback = menuCallback
            }
        },
        onRelease = { v ->
            v.popup?.dismiss()
            if (control.edit === v.edit) control.edit = null
        },
        modifier = modifier,
        update = { v ->
            val e = v.edit
            // Text and cursor from the composer, where they differ from what's in the box.
            e.applying = true
            if (e.text.toString() != value.text) e.setText(value.text)
            val s = value.selection.start.coerceIn(0, e.length())
            val end = value.selection.end.coerceIn(0, e.length())
            if (e.selectionStart != s || e.selectionEnd != end) e.setSelection(s, end)
            e.applying = false

            e.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
            e.typeface = typeface
            if (textStyle.color.isSpecified) e.setTextColor(textStyle.color.toArgb())
            e.paintFlags = if (textStyle.textDecoration == TextDecoration.Underline) e.paintFlags or Paint.UNDERLINE_TEXT_FLAG
                else e.paintFlags and Paint.UNDERLINE_TEXT_FLAG.inv()
            val bg = background.takeIf { it.isSpecified }?.toArgb()
            if (bg != v.background) {
                v.background = bg
                v.restyle(e.text)
            }
            if (e.hint?.toString() != label) e.hint = label
            e.enterSends = enterSends
            e.setHintTextColor(labelColor.toArgb())
            e.highlightColor = cursorColor.copy(alpha = 0.4f).toArgb()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e.tag != cursorColor) {
                e.tag = cursorColor
                e.textCursorDrawable = GradientDrawable().apply {
                    setColor(cursorColor.toArgb())
                    setSize((2 * e.resources.displayMetrics.density).toInt(), 0)
                }
            }

            // The screen reader's actions, given again only when they change.
            val labels = actions.map { it.first }
            if (labels != e.actionLabels) {
                e.actionIds.forEach { ViewCompat.removeAccessibilityAction(e, it) }
                e.actionIds = labels.mapIndexed { i, l ->
                    ViewCompat.addAccessibilityAction(e, l) { _, _ -> actionsNow.value.getOrNull(i)?.second?.invoke(); true }
                }
                e.actionLabels = labels
            }

            v.popup?.show(suggestions != null && focused, suggestionsBottom)
        },
    )
}

/** Ids and order of the formatting items in the field's text menu, clear of the phone's own. */
private const val MENU_ITEM = 0x4D46
private const val MENU_ORDER = 100
