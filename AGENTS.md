# Notes for AI coding agents

These are the rules for AI agents working on Heidrun, such as Claude Code, Codex or Copilot. Human contributors follow the same ones, in [CONTRIBUTING.md](CONTRIBUTING.md); this file adds what an agent needs to know.

## What Heidrun is

An accessible, overengineered IRC client for Android, built first for screen reader and braille users. It's a fork of [HexDroid](https://github.com/boxlabss/HexDroid) and still talks to it. The maintainer is blind and reviews changes by ear and braille, so describe anything visual in words.

## Layout

- `app/src/main/java/fail/terrible/dev/heidrun/`: the app. The package and the application id are both `fail.terrible.dev.heidrun`. Protocol labels named for HexDroid (`hexdroid/+AGE/...`, `hexdroid.org/read`) stay as they are, so Heidrun stays compatible with HexDroid (+AGE, +OK and read receipts) and the plugins.
  - `IrcCore.kt`, `IrcSession.kt`, `IrcMessages.kt`, `IrcMessageHandler.kt`: the IRC protocol
  - `IrcViewModel*.kt`: app state and behaviour, split by area as extension functions
  - `ui/`: Jetpack Compose screens; `ui/Settings*.kt` are the settings categories, and `ui/NetworkEdit*.kt` the network editor, one function per section
  - `ui/kit/`: the accessibility kit, the parts every screen is built from: buttons, dialogs, fields, rows, focus and announcements. See `dev-docs/accessibility-kit.md`
  - `crypto/`: +AGE, +AGM, FiSH and OTR
  - `script/`: the `.hex` scripting engine
  - `NotificationHelper.kt`, `push/`: notifications and UnifiedPush
  - `InputSafety.kt`: checks for text from outside
- `app/src/main/res/values*/strings.xml`: strings, in 16 languages
- `app/src/test/`: unit tests; `TestIrcServer.kt` is a fake server for client tests
- `docs/`: the user guides, published as the website by `tools/site/build.py`
- `dev-docs/`: for developers: the accessibility kit, releasing, and the +AGE and +AGM protocols
- `CHANGELOG.md`: user-visible changes, newest under `## [<next version>] Unreleased` on `dev`

## Build and test

JDK 17 or later (CI uses 21) and the Android SDK. From the repository root:

```bash
./gradlew :app:compileDebugKotlin   # quick check that it compiles
./gradlew assembleDebug testDebugUnitTest
```

Run the unit tests before saying a change is done, and report failures as they are.

## Rules

### Ask first

- Pushing, opening pull requests, tagging or releasing
- Installing on the maintainer's phone, and uninstalling anything, which loses that app's settings
- Connecting to any real IRC server, bouncer or push service; tests use `TestIrcServer`
- Adding a dependency or a permission

Never handle signing keys, keystore passwords or other secrets.

### How to change things

- Follow the style of the file you're in: its naming, comments, line endings and indentation. Don't reformat what you didn't change.
- Keep changes small. One fix or feature per commit, with a message saying what changed and why, so each one can be traced.
- Accessibility comes first, then Android's conventions. Check what Android and well-made apps already do before inventing something.
- Make it work for sighted users too.
- Keep it safe across threads and within limits: UI state changes through `_state.update`; shared maps are concurrent; lines sent to a server stay within its limits.
- Text from outside, such as servers, other people, links, other apps, files and scripts, must never become a command or an extra line to the server. Use or extend `InputSafety.kt`, and add a test.
- Don't change protocol labels like `hexdroid/+AGE/...` or the wire formats in `dev-docs`. HexDroid users need the +AGE ones unchanged.
- Don't copy code from other clients. Learn from how they behave, then write it here.

### Accessibility checklist

- Build controls from the kit in `ui/kit/` (`KitButton`, `KitDialog`, `KitField`, `SwitchRow` and the rest), not from Material's directly. `AccessibilityKitTest` and `OnePlaceTest` fail when a dialog, button, field, switch row, drop-down, copy or toast is built by hand outside it.
- Every control and symbol has a spoken name, and its explanation is in the same item, so a screen reader reads them together.
- Settings are grouped under headings (`SettingsSubheading`) when there are many.
- An action says its result where the person is: a toast or an announcement, not only a line in another buffer.
- Nothing is shown by colour alone, touch targets are at least 48 dp, and high contrast themes stay at 7:1.

### Wording

Plain language, sentence case, as Android's own settings write it. A label starts with its most important word and avoids "Enable", "Set" and "Manage". A summary says what happens. Use plain words for IRC jargon ("private message", not "query"), and Android's own names for its features.

### Strings and translations

- A new or changed string goes into `values/strings.xml` and every one of the 15 `values-*` files. Reuse each language's existing terms for the same thing.
- Escape apostrophes as `\'` and keep placeholders such as `%1$s`.
- Write control characters in code as escapes (`\u0001`, `\r`, `\n`), never as raw bytes. Check files you generate with a script.
- In KDoc, avoid the characters `/*`, which open a nested comment.

### Docs

Update the guides in `docs` and the Unreleased section at the top of `CHANGELOG.md` when something people notice changes, including renamed settings. Changelog lines go under Added, Changed, Removed, Fixed or Security, one line each; Fixed is only for what was wrong in a release (see `dev-docs/releasing.md`). Commit subjects are listed in each dev build's notes, so say what changed for someone using Heidrun.

Describe features, every setting, under its section as the app groups them, and where things are and how to do them. Don't describe accessibility that is simply how an app should work, such as controls having names, focus coming back, or something not being read twice: fixing that needs no line in the guides.

## Before you finish

1. It compiles, and the unit tests and lint pass.
2. Strings are in all 16 languages, and docs and changelog match.
3. Each change is its own commit.
4. You've said plainly what's done, what isn't, and what you couldn't test.
