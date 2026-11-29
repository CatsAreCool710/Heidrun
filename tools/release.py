"""Prepares a stable release of Heydrun on dev, as one commit, ready to bring main up to:

    python tools/release.py 1.8.1
    python tools/release.py 1.8.1 --notes short-notes.txt
    python tools/release.py 1.8.1 --date 2026-12-01

It sets baseVersionName in app/build.gradle.kts, moves CHANGELOG.md's Unreleased notes under
"## [<version>] <date>" (leaving Unreleased empty), updates the version in F-Droid's metadata, and
writes F-Droid's short notes, fastlane/metadata/android/en-US/changelogs/<version code>.txt. The
version code is the commit count, so everything goes in one commit, and the notes are named for
the count that commit makes. Without --notes they're drafted from the changelog's opening line;
change them with git commit --amend, which keeps the count, but don't add commits before pushing.

Then push main, and once the Build Release APK workflow has published the release, push dev:

    git push origin dev:main
    git push origin dev
"""
import argparse
import datetime
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
GRADLE = ROOT / "app" / "build.gradle.kts"
CHANGELOG = ROOT / "CHANGELOG.md"
FDROID = ROOT / "fastlane" / "metadata" / "fail.terrible.dev.heydrun.yml"
NOTES_DIR = ROOT / "fastlane" / "metadata" / "android" / "en-US" / "changelogs"
NOTES_LIMIT = 500  # F-Droid's limit for the short notes, in characters


def fail(message):
    print(message, file=sys.stderr)
    sys.exit(1)


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, check=True, capture_output=True,
                          text=True).stdout.strip()


def read(path):
    """A file's text with \\n line endings, and the line ending to write it back with."""
    text = path.read_bytes().decode("utf-8")
    newline = "\r\n" if "\r\n" in text else "\n"
    return text.replace("\r\n", "\n"), newline


def write(path, text, newline):
    path.write_bytes(text.replace("\n", newline).encode("utf-8"))


def version_tuple(version):
    return tuple(int(part) for part in version.split("."))


def main():
    parser = argparse.ArgumentParser(description="Prepare a stable release of Heydrun.")
    parser.add_argument("version", help="the new version, such as 1.8.1")
    parser.add_argument("--date", default=datetime.date.today().isoformat(),
                        help="the release date for the changelog, YYYY-MM-DD (default: today)")
    parser.add_argument("--notes", type=pathlib.Path,
                        help="a file with F-Droid's short notes (default: drafted from the changelog)")
    args = parser.parse_args()
    version = args.version

    if not re.fullmatch(r"\d+\.\d+\.\d+", version):
        fail(f"{version} isn't a version like 1.8.1.")
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", args.date):
        fail(f"{args.date} isn't a date like 2026-12-01.")
    if git("status", "--porcelain"):
        fail("There are uncommitted changes; commit or set them aside first.")
    if git("tag", "--list", f"v{version}") or git("ls-remote", "--tags", "origin", f"refs/tags/v{version}"):
        fail(f"v{version} is already released.")

    gradle, gradle_nl = read(GRADLE)
    m = re.search(r'^val baseVersionName = "(.*)"$', gradle, re.M)
    if not m:
        fail("baseVersionName wasn't found in app/build.gradle.kts.")
    if version_tuple(version) < version_tuple(m.group(1)):
        fail(f"{version} is older than the current version, {m.group(1)}.")
    gradle = gradle[:m.start(1)] + version + gradle[m.end(1):]

    changelog, changelog_nl = read(CHANGELOG)
    if f"\n## [{version}]" in changelog:
        fail(f"CHANGELOG.md already has a section for {version}.")
    m = re.search(r"^## \[Unreleased\]\n(.*?)(?=^## \[|\Z)", changelog, re.M | re.S)
    if not m:
        fail("CHANGELOG.md has no Unreleased section.")
    notes = m.group(1).strip()
    if not notes:
        fail("CHANGELOG.md's Unreleased section is empty, so there's nothing to release.")
    changelog = (changelog[:m.start()] + f"## [Unreleased]\n\n## [{version}] {args.date}\n"
                 + notes + "\n\n" + changelog[m.end():])

    fdroid, fdroid_nl = read(FDROID)
    fdroid = re.sub(r"^(  - versionName: ).*$", rf"\g<1>{version}", fdroid, count=1, flags=re.M)
    fdroid = re.sub(r"^(CurrentVersion: ).*$", rf"\g<1>{version}", fdroid, count=1, flags=re.M)

    if args.notes:
        short = args.notes.read_text(encoding="utf-8").strip()
    else:
        opening = next(line for line in notes.splitlines() if line.strip())
        opening = re.sub(r"^[-*] ", "", opening)
        short = f"{opening}\n\nSee the full changelog on GitHub."
    if len(short) > NOTES_LIMIT:
        fail(f"F-Droid's short notes are {len(short)} characters; they must be at most {NOTES_LIMIT}.")

    # The commit this script makes is the release, so its version code is one more than now.
    version_code = int(git("rev-list", "--count", "HEAD")) + 1
    notes_file = NOTES_DIR / f"{version_code}.txt"

    write(GRADLE, gradle, gradle_nl)
    write(CHANGELOG, changelog, changelog_nl)
    write(FDROID, fdroid, fdroid_nl)
    write(notes_file, short + "\n", "\n")
    git("add", str(GRADLE), str(CHANGELOG), str(FDROID), str(notes_file))
    git("commit", "-q", "-m", f"Release {version}")

    print(f"Committed the release of {version}, version code {version_code}.")
    print(f"F-Droid's short notes, in {notes_file.relative_to(ROOT).as_posix()}:\n")
    print(short)
    print("\nTo change them, edit the file and run git commit --amend -a. Then:")
    print("    git push origin dev:main")
    print("and once the release is published:")
    print("    git push origin dev")


if __name__ == "__main__":
    main()
