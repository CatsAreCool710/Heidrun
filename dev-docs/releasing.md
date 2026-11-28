# Releasing Heydrun

Heydrun has two release channels, from two branches.

| Channel | Branch | How it's published | Who gets it |
| --- | --- | --- | --- |
| Dev | `dev` | Every push to `dev` publishes a pre-release, `v<version>-dev.<code>` | Obtainium users with Include prereleases on, and anyone downloading it |
| Stable | `main` | Pushing a tag `v<version>` on `main` publishes a release | Everyone, including F-Droid and IzzyOnDroid |

## Version numbers

- **Version code:** the number of commits in the history, worked out at build time from `git rev-list --count HEAD`. Every dev build is higher than the one before, and a stable release made by merging `dev` into `main` is higher than every dev build in it, so the stable app can always update a dev one. Nobody numbers it by hand. Builds without git history pass `-PversionCode=N`.
- **Version name:** `baseVersionName` in `app/build.gradle.kts`, such as `1.8.0`, for stable builds. Dev builds add `-dev.<version code>`, such as `1.8.0-dev.300`, which About and Copy debug info show.

`./gradlew -q :app:printVersionName` prints the stable name; add `-Pdev=true` for the dev one.

## Day to day

1. Work on `dev` and push. The **Build Dev Pre-release** workflow builds a signed APK, `heydrun-v<version>.apk`, and publishes it as a pre-release, once the checks pass. Only the newest dev pre-release is kept; each keeps a tag of its own, which is how Obtainium tells builds apart.
2. Don't rebase or force-push `dev`: version codes come from commit counts, and rewriting history could make a newer build look older.

## Checks

The **Check** workflow runs on every push and pull request: the unit tests, lint, and a debug build with the instrumented tests compiled. Both publishing workflows run it first, so a build that fails it isn't published. Lint fails on its errors, such as a call that needs a newer Android than the minimum without a version check; its warnings don't fail the build. To run the same locally:

```
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:compileDebugAndroidTestKotlin
```

## A stable release

1. Set `baseVersionName` in `app/build.gradle.kts` to the new version, and add its notes to `CHANGELOG.md` and `fastlane/metadata/android/en-US/changelogs/<version code>.txt`.
2. Merge `dev` into `main` (a merge, not a squash or rebase, so the commits are kept).
3. Tag `main` with `v<version>`, such as `v1.8.0`, and push the tag. The **Build Release APK** workflow publishes the release with `heydrun-v<version>.apk`.
4. Bump `baseVersionName` on `dev` to the next version, so dev builds after the release are named for it.
5. Update `fastlane/metadata/fail.terrible.dev.heydrun.yml` for F-Droid with the new version name, version code and commit.

## Signing

Both workflows sign with the same key, from the repository secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD` and `KEY_ALIAS`. Keep that key safe: Android refuses an update signed with a different key, so losing it means everyone has to uninstall.

Set the repository variable `HEYDRUN_CERT_SHA256` to the key's certificate SHA-256, and the workflows refuse to publish an APK signed with any other key. `keytool -list -v -keystore <keystore> -alias <alias>` shows it as `SHA256:`; enter it without the colons, in lower case.

Google Play can be added later with the same key. Play App Signing, set up when the app is first added to Play, can take this key as the app signing key ("Use existing app signing key"), with a separate upload key for uploading. Play's builds then update GitHub's and the other way round. A key Google makes instead would make them two apps that can't update each other.
