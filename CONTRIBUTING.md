# Contributing to Heidrun

Thank you for helping. Heidrun is built first for people who use a screen reader or a braille display, so reports and changes from them are especially welcome.

By taking part, you agree to follow the [code of conduct](CODE_OF_CONDUCT.md).

## Reporting a bug

Open an issue, or ask on #heidrun at irc.stormux.org. Please include:

- Your phone's model and Android version
- Your screen reader and its version, if you use one, and whether you use a braille display
- Heidrun's version, from Settings, About
- What you did, what you expected, and what happened instead

Copy debug info, in Settings, About, puts most of this on the clipboard for you.

Found a security problem? Please don't post the details publicly. Report it privately with **Report a vulnerability**, on the repository's Security tab.

## Suggesting a feature

Open an issue and say what you want to do, not only how. If another app does it well, name it: Heidrun often follows what good apps and Android itself already do.

## Making a change

### Branches

Work goes to `dev`, which publishes a dev pre-release on every push. `main` holds stable releases. Open pull requests against `dev`. [dev-docs/releasing.md](dev-docs/releasing.md) explains the release process.

### Building

You need JDK 17 or later (CI uses 21) and the Android SDK; Android Studio includes both.

```bash
./gradlew assembleDebug          # build a debug APK
./gradlew testDebugUnitTest      # run the unit tests
./gradlew lintDebug              # run lint, which CI fails on errors
./gradlew -Pcoverage=true createDebugUnitTestCoverageReport   # test coverage, in app/build/reports/coverage/test/debug
```

If you push to `dev` yourself, `git config core.hooksPath tools/hooks` makes Git run the same checks as CI before every push to `dev` or `main`, and stop it if they fail.

The debug build is a separate app, `fail.terrible.dev.heidrun.debug`, so it installs beside a release one and you can try a change without touching your everyday settings.

### Code

- Follow the style of the file you're changing. The code is Kotlin with Jetpack Compose.
- The package is `fail.terrible.dev.heidrun`, the same as the application id. Heidrun began as HexDroid by boxlabs, and has gone its own way since; the +AGE and read-receipt protocols stay compatible with it. +AGM is version 2 in Heidrun, which HexDroid's version 1 can't read.
- Prefer small changes. One fix or feature per commit, with a message saying what changed and why.
- Keep shared state safe across threads. UI state changes through `_state.update`; maps used from several threads are concurrent ones.
- Text from outside, such as servers, links, other apps, files and scripts, must never become a command or a second line sent to the server. Use the checks in `InputSafety.kt`.
- Don't change the protocol labels, such as `hexdroid/+AGE/...`, or the wire formats in [dev-docs](dev-docs). HexDroid users rely on the +AGE ones to read Heidrun's messages.
- Add unit tests under `app/src/test` for logic you add. Tests run against a fake IRC server on the phone or computer itself and never connect to a real one.

### Accessibility

Every change has to work with a screen reader, with a keyboard, and at large text sizes:

- Build screens from the accessibility kit in `ui/kit/`: its buttons, dialogs, fields and rows already read and behave the same way everywhere. [The kit's guide](dev-docs/accessibility-kit.md) says which part to use for what, and the tests fail if one is built by hand.
- Every button, icon and symbol has a spoken name, and nothing is shown by colour alone.
- Group settings under headings, and give each control its explanation in the same item, so it's read with it.
- Say the result of an action where the person is, such as with a toast, not only somewhere they can't see.
- Keep touch targets at least 48 dp, and high contrast themes at 7:1 or more.
- Try your change with TalkBack, or say in the pull request that you couldn't.

### Wording

- Write plainly, in sentence case, the way Android's own settings do. Start a label with its most important word, and avoid "Enable", "Set" and "Manage".
- Say what happens, not how it's built. Avoid IRC jargon where a plain word works: "private message", not "query".
- Use Android's names for its own things: "Notification volume", "Do Not Disturb".
- When you rename something, change the guides in [docs](docs) and [CHANGELOG.md](CHANGELOG.md) to match.

### Translations

Heidrun is in 16 languages. A new string needs an entry in `app/src/main/res/values/strings.xml` and in every `values-*` folder. If you can't translate it, say so in the pull request, and a translator will fill it in. Improvements to existing translations are very welcome.

In string resources, escape apostrophes as `\'`, and keep placeholders such as `%1$s` exactly as they are.

### Documentation

A change people will notice gets a line in the section marked Unreleased at the top of [CHANGELOG.md](CHANGELOG.md), on `dev`, under Added, Changed, Removed, Fixed or Security, and an update to the guides in [docs](docs) when it changes how something works.

Describe features, every setting, under its section as the app groups them, and where things are and how to do them. Don't describe accessibility that is simply how an app should work, such as controls having names, focus coming back, or something not being read twice: fixing that needs no line in the guides.

## Using AI tools

Heidrun itself is written with a lot of help from AI coding tools; see the [README](README.md#how-heidrun-is-made). Contributions made with them are welcome too, on the same terms as any other:

- Say in the pull request that you used one, and which.
- You're responsible for the change: read all of it, build it, test it, and be ready to explain it.
- Don't submit code, text or sounds you aren't allowed to share under the GPL.

[AGENTS.md](AGENTS.md) has the project's rules written for AI coding agents.

## Licence

Heidrun is licensed under the GNU General Public License, version 3 or later. By contributing, you agree that your contribution is released under the same licence.

Fixes that aren't specific to Heidrun may be offered back to [HexDroid](https://github.com/boxlabss/HexDroid).
