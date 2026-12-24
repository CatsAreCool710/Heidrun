# Releasing Heidrun

Heidrun has two release channels, from two branches. `main` holds only released versions; everything else happens on `dev`.

| Channel | Branch | How it's published | Who gets it |
| --- | --- | --- | --- |
| Dev | `dev` | Every push to `dev` publishes a pre-release, `v<version>-dev.<code>` | Obtainium users with Include prereleases on, and anyone downloading it |
| Stable | `main` | A push to `main` with a new version publishes a release, `v<version>` | Everyone, including F-Droid and IzzyOnDroid |

## Version numbers

- **Version code:** the number of commits in the history, worked out at build time from `git rev-list --count HEAD`. Every dev build is higher than the one before, and a stable release, a commit of its own on `dev`, is higher than every dev build before it, so the stable app can always update a dev one. Nobody numbers it by hand. Builds without git history pass `-PversionCode=N`.
- **Version name:** `baseVersionName` in `app/build.gradle.kts`, such as `1.8.0`, for stable builds. Dev builds add `-dev.<version code>`, such as `1.8.0-dev.300`, which About and Copy debug info show. Once `baseVersionName` is released (its tag `v<version>` exists), dev builds are named for the next patch, such as `1.8.1-dev.310`, so they never look older than the release. Nobody has to bump `dev` after a release; set `baseVersionName` when you decide what the next release is called.

`./gradlew -q :app:printVersionName` prints the stable name; add `-Pdev=true` for the dev one.

## Day to day

1. Work on `dev` and push. The **Build Dev Pre-release** workflow builds a signed APK, `heidrun-v<version>.apk`, and publishes it as a pre-release, once the checks pass. Its notes list each commit since the dev build before, by its subject, with a link to it, so write subjects that say what changed for someone using Heidrun; then the changelog's unreleased notes, and a link to every commit since the latest stable release. A push that changes only what isn't in the app (Markdown files such as the changelog, `docs`, `dev-docs`, `tools`, `fastlane` and the issue templates) builds nothing, and nor does one whose app is the same as the newest stable release before it, so starting the next version's notes after a release doesn't publish a dev build of the release itself; those changes reach the next dev build with the next change to the app. Starting the workflow by hand builds regardless. The newest three dev pre-releases are kept, so a build that breaks something can be stepped back from; each keeps a tag of its own, which is how Obtainium tells builds apart. Every stable release is kept.
2. Add a line to `CHANGELOG.md`'s unreleased section for each change someone using Heidrun would notice, under **Added**, **Changed**, **Removed**, **Fixed** or **Security**, as [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) has them: one line each, saying what it does for them, with the details in the user guide. **Fixed** is for what was wrong in a release, not in a dev build; fixing something new since the last release changes its own line instead. Empty sections are left out.
3. Don't rebase or force-push `dev`: version codes come from commit counts, and rewriting history could make a newer build look older.

## Checks

The **Check** workflow runs on every push and pull request: the unit tests, lint, and a debug build with the instrumented tests compiled. On `dev` and `main` the publishing workflows run it instead, alongside the signed build (**Signed APK**, `apk.yml`), and publish nothing until both pass. The Gradle cache is saved on `dev` and `main`, so later runs reuse it. Lint fails on its errors, such as a call that needs a newer Android than the minimum without a version check; its warnings don't fail the build. To run the same locally:

```
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:compileDebugAndroidTestKotlin
```

So nothing that fails them is pushed to `dev` or `main` at all, turn on the pre-push hook in `tools/hooks`, once per clone:

```
git config core.hooksPath tools/hooks
```

It runs those checks before any push to `dev` or `main`, and stops the push if they fail. It checks the files as they are in your copy, so it refuses when they aren't what's pushed: when the commit pushed isn't the one checked out, or there are uncommitted changes, or files not in git where the build would take them in. Pushes to other branches aren't checked. `git push --no-verify` skips it in an emergency; CI still won't publish a build that fails.

## A stable release

1. On `dev`, with everything committed, run `python tools/release.py <version>`, such as `python tools/release.py 1.8.1`. In one commit, it sets `baseVersionName` in `app/build.gradle.kts`, turns the heading of the newest notes in `CHANGELOG.md`, `## [<next version>] Unreleased`, into `## [<version>] <date>`, so `main` never says Unreleased; it fills in F-Droid's metadata, the version, its version code, and the tag `v<version>` as the commit, and writes F-Droid's short notes, `fastlane/metadata/android/en-US/changelogs/<version code>.txt`, drafted from the changelog unless you pass `--notes <file>`. They must be under 500 characters. To change anything, use `git commit --amend`; another commit would change the version code the notes are named for.
2. Bring `main` up to `dev` and push it: `git push origin dev:main`. It must be a fast-forward, so `main` is at the release's own commit: a merge commit, like any other commit after it, would make the version code one higher than F-Droid's metadata and notes say, and a squash or rebase would lose the commits it counts.
3. The **Build Release APK** workflow sees a version with no tag, runs the checks and the signed build, and publishes the release: tag `v<version>`, `heidrun-v<version>.apk`, and the changelog's section for the version as its notes. It stops if the changelog has no section for the version, or if F-Droid's metadata or notes aren't for its version code, which it checks before building and again with the code in the built APK. `python tools/release.py --check` checks the same here, before you push. A push to `main` whose version is already released publishes nothing.
4. F-Droid's metadata needs nothing more: the tag the workflow makes is the commit it names.

Once the release is published, run `python tools/release.py --next` on `dev`, which starts the next version's notes under `## [<next patch>] Unreleased`, and push `dev`. Its app is the release's, so it publishes nothing; the next change to the app is the first dev build after the release, named for the next patch.

## Reading a crash from a release build

Release and dev builds are shrunk by R8, which renames classes and methods, so a crash trace from one reads like `at jm5.a(SourceFile:40)`. Each stable and dev release has R8's map from those names back to the source beside its APK, as `heidrun-v<version>-mapping.txt.gz`. Use the one from the same release as the crash: each build's names are its own.

1. Download it from the release and unzip it, with `gunzip heidrun-v<version>-mapping.txt.gz` or 7-Zip.
2. Save the trace as a text file, such as `trace.txt`.
3. Run Android's retrace, from the SDK's command-line tools: `retrace heidrun-v<version>-mapping.txt trace.txt` (`retrace.bat` on Windows, in `cmdline-tools/latest/bin`).

It prints the trace with the real names and line numbers, such as `at fail.terrible.dev.heidrun.ui.WelcomeScreenKt.WelcomeScreen(WelcomeScreen.kt:118)`.

To try R8's output on a phone before publishing, build `./gradlew :app:assembleReleasetest -Pdev=true`. It's shrunk as a release is, signed with the debug key and installed beside the release app with its own data; uninstall it afterwards. The tests run the code before R8, so a fault R8 brings in only shows there or in a release.

## The website

The guides in `docs` and these developer docs are published twice: the stable release's at dev.terrible.fail/heidrun/docs/, built from `main`, and the dev builds' at dev.terrible.fail/heidrun/docs/dev/, built from `dev`, where each page says it's for dev builds. Each links to the other, and each has the developer docs under Developers, with their links to the repository on that branch.

The **Site** workflow builds both from the branches as GitHub has them, along with the home page and the script catalogue from heidrun-scripts' main branch, and swaps the new site in on the server at once. It runs on each push to `main` or `dev` that changes the guides or the site's builder, so a release brings the stable guides up to date by itself; once a day, for the script catalogue; and when started by hand. To publish from your own computer, see [Publishing the site](site-deploy.md). To try the site locally:

```
python tools/site/build.py <folder>/docs
python tools/site/build.py <folder>/docs/dev --dev --site-root ../../
python tools/site/build.py --home <folder>
python ../heidrun-scripts/tools/heidrun_scripts.py build <folder>/scripts --css-href ../style.css --home ../
```

## Signing

Both workflows sign with the same key, from the repository secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD` and `KEY_ALIAS`. Keep that key safe: Android refuses an update signed with a different key, so losing it means everyone has to uninstall.

Set the repository variable `HEIDRUN_CERT_SHA256` to the key's certificate SHA-256, and the workflows refuse to publish an APK signed with any other key. `keytool -list -v -keystore <keystore> -alias <alias>` shows it as `SHA256:`; enter it without the colons, in lower case.

Google Play can be added later with the same key. Play App Signing, set up when the app is first added to Play, can take this key as the app signing key ("Use existing app signing key"), with a separate upload key for uploading. Play's builds then update GitHub's and the other way round. A key Google makes instead would make them two apps that can't update each other.
