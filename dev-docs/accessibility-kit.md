# The accessibility kit

For developers. Heidrun's screens are built from a small set of shared parts, so every control works the same way with every screen reader. Use them instead of building rows, dialogs and fields by hand. This page says what each part does and why, from how Android, Google TalkBack, Samsung TalkBack, SandFly, Jieshuo and others actually read apps.

## The parts

The screen parts all live in `ui/kit/`, in the `fail.terrible.dev.heidrun.ui.kit` package; the logic helpers at the top of the table sit with the view model.

| Part | Use it for | File |
|---|---|---|
| `SwitchRow`, `CheckRow`, `RadioGroup`, `ChoicePicker`, `AnnotatedChoicePicker` | Any on/off, yes/no or one-of-a-few choice, shown or in a drop-down | `ui/kit/KitRows.kt` |
| `KitDialog`, `DialogAction`, `ConfirmDialog`, `InfoDialog`, `ChoiceDialog` | Every dialog, asking before what's hard to undo, and showing something with only Close | `ui/kit/KitDialogs.kt` |
| `KitChip` | A chip to choose among a few side by side, with a tick on the chosen one so it isn't shown by colour alone | `ui/kit/KitChip.kt` |
| `KitButton`, `ButtonStyle`, `StepButton`, `ActionRow` | Every button, a − or + that steps a value, and every row that does one thing | `ui/kit/KitButtons.kt` |
| `KitField`, `KitNumberField`, `FieldKind`, `Modifier.fieldError` | Every text field, a whole number within a range, and the error of one that can't be a `KitField` | `ui/kit/KitFields.kt` |
| `Heading`, `MenuButton`, `ActionsMenuButton`, `opensMenu` | Titles and menus | `ui/kit/KitStructure.kt` |
| `feedback()`, `LocalFeedback` | Telling the user what happened, from the view model or a screen | `IrcViewModelFeedback.kt`, `ui/kit/KitFeedback.kt` |
| `readsAs()` | A tappable row's words on the row itself, so a screen reader reads them by character and word | `ui/kit/ScreenReader.kt` |
| `readsAsBesideButtons()`, `saidByItsRow()` | The same for a row with buttons of its own inside, which stay stops of their own | `ui/kit/ScreenReader.kt` |
| `feedbackAbove()` | Keeping the feedback snackbar above controls at a screen's foot, such as the message field or a floating button | `ui/kit/KitFeedback.kt` |
| `copyText()` | Copying, with keys and passwords marked sensitive | `ui/kit/KitFeedback.kt` |
| `showToast()` | A toast, for feedback while Heidrun is in the background; `feedback` calls it, so screens don't | `ui/kit/KitFeedback.kt` |
| `bufferKey`, `splitBufferKey`, `NetConnState.fold`, `sameName` | Buffer keys, and comparing names by the server's CASEMAPPING | `UiState.kt`, `IrcViewModelUsers.kt` |
| `launchLogged` | Background sends and saves, failures logged rather than lost | `IrcViewModelLaunch.kt` |
| `focusHighlight`, `tvInitialFocus`, `Refocus`, `Modifier.announced`, `tellScreenReader` | Focus, where it starts and where it goes back to, text read as it appears, and saying what a tap did where nothing focused changes | `ui/kit/KitFocus.kt`, `ui/kit/KitAnnounce.kt` |
| `KeyboardPanel`, `KeyboardPanelButton`, `deleteBeforeCursor`, `rememberTellAdded` | Anything shown in the keyboard's place under a field, such as the emoji, and the button by the field that switches between it and the keyboard | `ui/kit/KitKeyboardPanel.kt` |
| `SymbolIcon` | A symbol drawn as an icon, with its spoken label | `ui/kit/KitSymbolIcon.kt` |
| `CheckMenuItem` | An entry in a menu that turns something on or off, such as wrapping lines, read as ticked or not | `ui/kit/KitDropdown.kt` |
| `secretTransformation`, `SecretToggle`, `dropdownSemantics`, `ChoiceMenuItem` | Used by the parts above | `ui/kit/KitSecretField.kt`, `ui/kit/KitDropdown.kt` |

## Rules

**One focus stop per row.** A row's label, description and state are read as one item, and the whole row is the touch target. The switch, box or radio button inside only shows the state (`onCheckedChange = null`). Screen readers then say the state in the user's chosen order (state, name, role by default in TalkBack and SandFly; Samsung's guidance is status, name, type, hint).

**State goes in state, not in text.** On, off, checked and selected come from the row's toggleable or selectable semantics: braille displays show them as "(x)" and "( )", while a `stateDescription` isn't shown in braille at all. Use `stateDescription` only for a state Android has no property for.

**No contentDescription over visible text.** A contentDescription replaces a node's text and hides its children's text, and on a text field it's dropped once the field has text. Give icons a description; give text nothing extra.

**A control that can't be used says why.** `disabledReason` on a row; on a dialog button, `DialogAction.blockedBy`. A dialog's main button is never only greyed out: pressing it says what's missing, as text that appears and is read (WCAG 3.3.1, 3.3.3).

**Dialog buttons are always Cancel, then the secondary action, then the main one.** The main action is last for a screen reader and on the right on screen, and Cancel never sits between two choices that go together, such as Turn on and Turn off.

**Ask before what's hard to undo.** `ConfirmDialog`, saying what will happen and to what: unloading a module for the whole account, forgetting a certificate, deleting a network.

**Errors are the field's error.** `KitField(error = …)` sets the platform's error on the field, so readers say "Error: …" on reaching it and, in SandFly and TalkBack, "Invalid input: …" as it changes while typing. Keep the message short and say how to fix it. Don't add a live region on top; that speaks it twice.

**Keyboards match the value.** `FieldKind.IDENTIFIER` and `HOST` turn off autocorrect and capitals, which can turn "alice" into "Alice" without a screen reader user noticing. `PASSWORD` hides what's typed, with a button to show it. "(required)" is part of the label, as Compose has no required property.

**A drop-down shows what it says.** `AnnotatedChoicePicker` shows each choice styled, such as an emoji in a skin tone; give it `said` for the plain words a screen reader reads for the current choice, so it keeps the label and value apart as `ChoicePicker` does.

**Section titles are headings.** `Heading`, so readers can jump between them. Don't put a heading inside a clickable row.

**Menus say they're menus.** `MenuButton` and `ActionsMenuButton` are drop-downs with expand and collapse actions, read as "collapsed" or "expanded". Name the ⋮ button for its thing ("Actions for libera"). A button of another shape that opens a menu, as in the chat's top bar, takes `opensMenu`.

**Every action can be reached without custom actions.** A row's custom actions (Pin, Close, Move up) are handy, but Jieshuo hides them unless the user turns them on, and not everyone hears "actions available". Each one must also be in a visible menu or screen.

**A row holds its own words.** A screen reader moving by character or word reads the focused row's own text, and Compose keeps a row's words on the texts inside it. Put `readsAs(text)` after a row's clickable, toggleable or selectable, saying everything it shows in order. Leave it off a row with a button or anything else of its own inside, as it hides them: put `readsAsBesideButtons(text)` there instead, and `saidByItsRow()` on each text it says, so they aren't read twice. A live region inside is hidden either way, so have it tell the screen reader with `tellScreenReader` instead. The kit's rows do this already.

**Feedback is a snackbar, not an announcement.** `feedback(text, kind)` shows a snackbar while Heidrun is in front: text everyone sees, and a polite live region every reader reads. Android 16 deprecates `announceForAccessibility` and `TYPE_ANNOUNCEMENT`, which readers may ignore. In the background it's a toast. Only report what isn't already plain: a switch that flipped says so itself. The one exception is `tellScreenReader`, for what a tap did that a sighted user sees happen but nothing focused will say, such as an emoji put in the field while focus stays on the emoji: it says the same words each time, where a live region doesn't repeat itself, and shows nothing more on screen. When a bouncer answers a command started from a screen, `speakRepliesFrom` shows its answer the same way. Mark controls at the foot of a screen with `feedbackAbove()`, so the snackbar sits above them rather than over them.

**Panels take the keyboard's place, not the screen.** Something picked into a field, such as emoji, is a `KeyboardPanel` under the field rather than a sheet: a sheet hides the rest of the screen from a screen reader, field included. `KeyboardPanelButton` opens it and brings the keyboard back, and Back or reaching the field closes it. Give it `onShowKeyboard` and `onDelete` for the keys a keyboard's emoji page has: Delete takes the character before the cursor whole, with `deleteBeforeCursor`, and says what went. Say what went in with `rememberTellAdded`, as focus stays in the panel.

**Keep the reader's place.** When the control just used disappears, such as Import turning into "Imported", Compose clears accessibility focus rather than moving it. Put `Refocus.target` on the neighbour that should take focus and call `request()`.

**Name things for scripts.** The app exposes test tags as view ids, so SandFly's scripts and custom labels can target a control. Give the kit's parts a stable `tag` where a user might want to script or relabel them.

**Avoid what some readers can't see.** Don't mark content `sensitiveData`: readers installed from outside Play may not declare themselves accessibility tools and would lose it. Don't rely on Ctrl alone or the SandFly key for shortcuts; SandFly takes them.

**Dialogs start focus somewhere safe.** On a TV, focus starts on the main button, or on Cancel when the main button is `destructive`, so pressing OK can't delete by accident. A dialog that's for typing passes `contentTakesFocus` and puts `tvInitialFocus()` on its field. Titles are headings. A dialog whose content is a list, or takes drags, passes `scroll = false`.

**Say when a switch depends on another.** `disabledReason = stringResource(R.string.kit_turn_on_first, …)` names the switch to turn on first. Settings pages hide three or more under their switch and grey out one or two; see [Settings, history and logs](settings-history-logs.md#how-settings-pages-behave).

**Compare names as the server does.** Nicks and channels are equal when the server says so: under rfc1459, `[` is `{`'s capital. Use `sameName`, `casefoldText` or `NetConnState.fold`, never `lowercase()` or `ignoreCase`, for a name a user typed or saved.

**Few exceptions.** Every dialog, switch row, switch, box, radio button, button, text field, drop-down and chip is the kit's, Material's fully qualified names included. `AccessibilityKitTest` allows hand-built ones in the kit's own files and in a few others it lists by file, each with why: the full-screen log search and a script's own screen, which are pages rather than questions to answer; Add network's floating button; the script editor's code; and the chat's top bar's menus. It fails on any new one elsewhere; if one ever has to be left out, list it there, with why.

## Checking

Unit tests guard what the kit can't: `AccessibilityKitTest` (dialogs, rows, buttons, fields and chips are the kit's, field errors are read, no deprecated announcements, keys built in one place), `SettingsSearchTest` (every settings switch can be searched), `CommandHintsTest` (every command Heidrun handles has a hint), `OnePlaceTest` (copying, toasts and background work each in one place), `CaseMappingTest`, `TranslationsTest` (every language has every string, with the same arguments, and every string is used) and `SettingsRoundTripTest` (every setting is saved).

Test with Google TalkBack, Samsung TalkBack on One UI, SandFly, and Jieshuo with actions in its menu both off and on, with a braille display, and with a keyboard.

## Sources

- Android 16 deprecates announcements: https://developer.android.com/about/versions/16/behavior-changes-all and https://developer.android.com/reference/android/view/View#announceForAccessibility(java.lang.CharSequence)
- Compose semantics, merging and traversal: https://developer.android.com/develop/ui/compose/accessibility/semantics, https://developer.android.com/develop/ui/compose/accessibility/merging-clearing, https://developer.android.com/develop/ui/compose/accessibility/traversal
- Samsung's screen reader and focus guidance: https://developer.samsung.com/one-ui/accessibility/screen-reader.html and https://developer.samsung.com/one-ui/accessibility/focus-order.html
- Jieshuo's actions menu: https://accessibleandroid.com/functions-menu-of-the-jieshuo-screen-reader/
- WCAG 2.2 status messages, errors and target size: https://www.w3.org/WAI/WCAG22/Understanding/status-messages.html, https://www.w3.org/WAI/WCAG22/Understanding/error-suggestion.html, https://www.w3.org/WAI/WCAG22/Understanding/target-size-minimum.html
- How TalkBack and SandFly compose speech and braille, and recover focus: SandFly's source, `talkback/src/main/java/com/google/android/accessibility/talkback/compositor/` and `braille/brailledisplay/`.
