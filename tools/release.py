"""Prepares a stable release of Heidrun on dev, as one commit, ready to bring main up to:

    python tools/release.py 1.8.1
    python tools/release.py 1.8.1 --notes short-notes.txt
    python tools/release.py 1.8.1 --date 2026-12-01

On dev, CHANGELOG.md's newest notes are under "## [<next version>] Unreleased". The release turns
that heading into "## [<version>] <date>", so main, which holds only releases, never says
Unreleased. It also sets baseVersionName in app/build.gradle.kts, fills in the version, its code and its tag as the commit in F-Droid's
metadata, and writes F-Droid's short notes, fastlane/metadata/android/en-US/changelogs/<version
code>.txt. The version code is the commit count, so everything goes in one commit, and the notes
are named for the count that commit makes. Without --notes they're drafted from the changelog's
opening line; change them with git commit --amend, which keeps the count, but don't add commits
before pushing.

Then push main, and once the Build Release APK workflow has published the release, start the
next version's notes on dev and push it:

    git push origin dev:main
    python tools/release.py --next
    git push origin dev

The workflow first checks that F-Droid's metadata and notes are for the version code being
released, as here, where it's the commit count, or for the code given, the built APK's:

    python tools/release.py --check
    python tools/release.py --check 2049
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
FDROID = ROOT / "fastlane" / "metadata" / "fail.terrible.dev.heidrun.yml"
NOTES_DIR = ROOT / "fastlane" / "metadata" / "android" / "en-US" / "changelogs"
NOTES_LIMIT = 500  # F-Droid's limit for the short notes, in characters
# The heading of the notes not released yet, on dev: "## [1.8.1] Unreleased", or "## [Unreleased]".
UNRELEASED = r"^## \[(?:\d+\.\d+\.\d+\] Unreleased|Unreleased\])[ \t]*\n"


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


def next_patch(version):
    parts = version.split(".")
    return ".".join(parts[:-1] + [str(int(parts[-1]) + 1)])


def base_version(gradle):
    m = re.search(r'^val baseVersionName = "(.*)"$', gradle, re.M)
    if not m:
        fail("baseVersionName wasn't found in app/build.gradle.kts.")
    return m


def require_clean():
    if git("status", "--porcelain"):
        fail("There are uncommitted changes; commit or set them aside first.")


def start_next():
    """After a release, starts the next version's notes on dev, under "## [<next patch>] Unreleased"."""
    require_clean()
    gradle, _ = read(GRADLE)
    upcoming = next_patch(base_version(gradle).group(1))
    changelog, changelog_nl = read(CHANGELOG)
    if re.search(UNRELEASED, changelog, re.M):
        fail("CHANGELOG.md already has a section for unreleased notes.")
    first = re.search(r"^## \[", changelog, re.M)
    if not first:
        fail("CHANGELOG.md has no version sections.")
    changelog = changelog[:first.start()] + f"## [{upcoming}] Unreleased\n\n" + changelog[first.start():]
    write(CHANGELOG, changelog, changelog_nl)
    git("add", str(CHANGELOG))
    git("commit", "-q", "-m", f"Start the changelog for {upcoming}")
    print(f'Committed "## [{upcoming}] Unreleased" at the top of CHANGELOG.md. Push dev when ready.')


def check(version_code):
    """Stops unless F-Droid's metadata and notes are for this version and [version_code]."""
    gradle, _ = read(GRADLE)
    version = base_version(gradle).group(1)
    if version_code is None:
        if git("rev-parse", "--is-shallow-repository") == "true":
            fail("This copy hasn't the full history, so its commits can't be counted for the version code.")
        version_code = int(git("rev-list", "--count", "HEAD"))
    fdroid, _ = read(FDROID)
    wrong = []

    def expect(what, found, wanted):
        if found != str(wanted):
            wrong.append(f"{what} is {found or 'missing'}, not {wanted}")

    def value(key, text):
        m = re.search(rf"^{key}: *(.*?) *$", text, re.M)
        return m.group(1) if m else ""

    build = re.search(rf"^  - versionName: {re.escape(version)}\n((?:    .*\n?)*)", fdroid, re.M)
    if build:
        expect(f"F-Droid's versionCode for {version}", value("    versionCode", build.group(1)), version_code)
        expect(f"F-Droid's commit for {version}", value("    commit", build.group(1)), f"v{version}")
    else:
        wrong.append(f"F-Droid's metadata has no build of {version}")
    expect("F-Droid's CurrentVersion", value("CurrentVersion", fdroid), version)
    expect("F-Droid's CurrentVersionCode", value("CurrentVersionCode", fdroid), version_code)
    notes = NOTES_DIR / f"{version_code}.txt"
    if not notes.is_file() or not notes.read_text(encoding="utf-8").strip():
        wrong.append(f"F-Droid's short notes, {notes.relative_to(ROOT).as_posix()}, are missing")
    if wrong:
        fail(f"{version} would be released with version code {version_code}, but:\n"
             + "".join(f"  {line}.\n" for line in wrong)
             + "The code is the number of commits, so a commit or a merge after the release's own changes it.\n"
               "main must be brought up to that very commit: git push origin dev:main.")
    print(f"{version}, version code {version_code}: F-Droid's metadata and notes match.")


def release(version, date, notes_path):
    if not re.fullmatch(r"\d+\.\d+\.\d+", version):
        fail(f"{version} isn't a version like 1.8.1.")
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", date):
        fail(f"{date} isn't a date like 2026-12-01.")
    require_clean()
    if git("tag", "--list", f"v{version}") or git("ls-remote", "--tags", "origin", f"refs/tags/v{version}"):
        fail(f"v{version} is already released.")

    gradle, gradle_nl = read(GRADLE)
    m = base_version(gradle)
    if version_tuple(version) < version_tuple(m.group(1)):
        fail(f"{version} is older than the current version, {m.group(1)}.")
    gradle = gradle[:m.start(1)] + version + gradle[m.end(1):]

    changelog, changelog_nl = read(CHANGELOG)
    if re.search(rf"^## \[{re.escape(version)}\] (?!Unreleased)", changelog, re.M):
        fail(f"CHANGELOG.md already has a section for {version}.")
    m = re.search(UNRELEASED + r"(.*?)(?=^## \[|\Z)", changelog, re.M | re.S)
    if not m:
        fail('CHANGELOG.md has no section for unreleased notes, "## [<version>] Unreleased".')
    notes = m.group(1).strip()
    if not notes:
        fail("CHANGELOG.md's unreleased section is empty, so there's nothing to release.")
    changelog = changelog[:m.start()] + f"## [{version}] {date}\n" + notes + "\n\n" + changelog[m.end():]

    # The build F-Droid makes: this version, its code, and the tag the release workflow gives
    # this commit, which F-Droid takes in place of the commit's own hash, not known until it's made.
    fdroid_code = int(git("rev-list", "--count", "HEAD")) + 1
    fdroid, fdroid_nl = read(FDROID)
    fdroid = re.sub(r"^(  - versionName: ).*$", rf"\g<1>{version}", fdroid, count=1, flags=re.M)
    fdroid = re.sub(r"^(    versionCode: ).*$", rf"\g<1>{fdroid_code}", fdroid, count=1, flags=re.M)
    fdroid = re.sub(r"^(    commit: ).*$", rf"\g<1>v{version}", fdroid, count=1, flags=re.M)
    fdroid = re.sub(r"^(CurrentVersion: ).*$", rf"\g<1>{version}", fdroid, count=1, flags=re.M)
    fdroid = re.sub(r"^(CurrentVersionCode: ).*$", rf"\g<1>{fdroid_code}", fdroid, count=1, flags=re.M)

    if notes_path:
        short = notes_path.read_text(encoding="utf-8").strip()
    else:
        # The first line that says something, not a "### Fixed" heading.
        opening = next((line for line in notes.splitlines() if line.strip() and not line.startswith("#")), "")
        opening = re.sub(r"^[-*] ", "", opening)
        if len(opening) > NOTES_LIMIT - 40:
            opening = opening[:NOTES_LIMIT - 41].rsplit(" ", 1)[0] + "…"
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
    print("    python tools/release.py --next")
    print("    git push origin dev")


def main():
    parser = argparse.ArgumentParser(description="Prepare a stable release of Heidrun.")
    parser.add_argument("version", nargs="?", help="the new version, such as 1.8.1")
    parser.add_argument("--next", action="store_true",
                        help="after a release, start the next version's notes on dev")
    parser.add_argument("--check", nargs="?", type=int, const=0, metavar="CODE",
                        help="check that F-Droid's metadata and notes match this version and its code "
                             "(default: the commit count)")
    parser.add_argument("--date", default=datetime.date.today().isoformat(),
                        help="the release date for the changelog, YYYY-MM-DD (default: today)")
    parser.add_argument("--notes", type=pathlib.Path,
                        help="a file with F-Droid's short notes (default: drafted from the changelog)")
    args = parser.parse_args()
    if args.check is not None:
        if args.version or args.next:
            parser.error("--check goes on its own; it checks the version there is")
        check(args.check or None)
    elif args.next:
        if args.version:
            parser.error("--next takes no version; it starts the next patch's notes")
        start_next()
    elif args.version:
        release(args.version, args.date, args.notes)
    else:
        parser.error("give the version to release, such as 1.8.1, or --next or --check")


if __name__ == "__main__":
    main()
