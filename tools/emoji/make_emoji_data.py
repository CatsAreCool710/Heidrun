"""Writes the emoji picker's data into app/src/main/assets/emoji from Unicode's emoji list and CLDR's
emoji names and keywords.

Arg 1: emoji-test.txt, from https://www.unicode.org/Public/emoji/latest/
Arg 2: a CLDR checkout or release's common folder, from https://github.com/unicode-org/cldr
       (annotations and annotationsDerived are read from it).
Arg 3 (optional): the assets folder to write, app/src/main/assets/emoji by default.

Writes emoji.tsv, each emoji the picker offers with its page, in Unicode's order: every fully
qualified emoji but skin tones, which are left to the keyboard. And for each language Heidrun is
translated into, <lang>.tsv: each emoji, its name, and its keywords split by |. A name or keywords
the language lacks are left out, and the app falls back to English.
"""
import os
import sys
import xml.etree.ElementTree as ET

# Unicode's groups, as the picker's pages. Component (skin tones, hair) has no page.
PAGES = {
    "Smileys & Emotion": "smileys",
    "People & Body": "people",
    "Animals & Nature": "nature",
    "Food & Drink": "food",
    "Activities": "activities",
    "Travel & Places": "travel",
    "Objects": "objects",
    "Symbols": "symbols",
    "Flags": "flags",
}
# Heidrun's languages, each with the CLDR locales it's made from, most specific last.
LANGS = {
    "en": ["en"], "ar": ["ar"], "de": ["de"], "es": ["es"], "fr": ["fr"], "hu": ["hu"],
    "it": ["it"], "ja": ["ja"], "ko": ["ko"], "nl": ["nl"], "pl": ["pl"],
    # The app's Portuguese is European.
    "pt": ["pt", "pt_PT"],
    "ru": ["ru"], "tr": ["tr"], "uk": ["uk"], "zh": ["zh"],
}
SKIN_TONES = {chr(c) for c in range(0x1F3FB, 0x1F400)}
INHERIT = "↑↑↑"


def read_emoji(path):
    out = []
    page = None
    with open(path, encoding="utf-8") as f:
        for line in f:
            if line.startswith("# group:"):
                page = PAGES.get(line.split(":", 1)[1].strip())
                continue
            if not page or line.startswith("#") or ";" not in line:
                continue
            codes, rest = line.split(";", 1)
            if rest.split("#", 1)[0].strip() != "fully-qualified":
                continue
            emoji = "".join(chr(int(c, 16)) for c in codes.split())
            if not SKIN_TONES & set(emoji):
                out.append((page, emoji))
    return out


def key(emoji):
    """CLDR names emoji without the emoji presentation selector."""
    return emoji.replace("️", "")


def read_names(common, locales):
    names, keywords = {}, {}
    for loc in locales:
        for folder in ("annotations", "annotationsDerived"):
            path = os.path.join(common, folder, loc + ".xml")
            if not os.path.exists(path):
                continue
            for a in ET.parse(path).getroot().iter("annotation"):
                text = (a.text or "").strip()
                if not text or text == INHERIT:
                    continue
                cp = key(a.get("cp"))
                if a.get("type") == "tts":
                    names[cp] = text
                else:
                    keywords[cp] = [w.strip() for w in text.split("|") if w.strip() and w.strip() != INHERIT]
    return names, keywords


def clean(text):
    return text.replace("\t", " ").replace("\n", " ")


def main():
    test, common = sys.argv[1], sys.argv[2]
    out = sys.argv[3] if len(sys.argv) > 3 else os.path.join("app", "src", "main", "assets", "emoji")
    os.makedirs(out, exist_ok=True)
    emoji = read_emoji(test)
    with open(os.path.join(out, "emoji.tsv"), "w", encoding="utf-8", newline="\n") as f:
        for page, e in emoji:
            f.write(f"{page}\t{e}\n")
    for lang, locales in LANGS.items():
        names, keywords = read_names(common, locales)
        count = 0
        with open(os.path.join(out, lang + ".tsv"), "w", encoding="utf-8", newline="\n") as f:
            for _, e in emoji:
                name, words = names.get(key(e), ""), keywords.get(key(e), [])
                # Keywords that only repeat the name add nothing to search.
                words = [w for w in words if w.lower() != name.lower()]
                if not name and not words:
                    continue
                count += 1
                f.write(f"{e}\t{clean(name)}\t{clean('|'.join(words))}\n")
        print(f"{lang}: {count} of {len(emoji)} named")


if __name__ == "__main__":
    main()
