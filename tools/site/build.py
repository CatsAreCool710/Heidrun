"""Builds Heydrun's website from the guides in docs/, into build/site (or the folder given).

Plain Python, no packages: it reads the Markdown the guides use (headings, paragraphs, lists,
tables, code, quotes, rules, links, bold, italics) and writes one page per guide. Each page is
at its own address, docs/getting-started.md at getting-started/, so the site works on any static
host without rewrite rules. Pages share one navigation, in the order docs/index.md lists them,
and one stylesheet, made to be read with a screen reader, a keyboard, or large text:

    python tools/site/build.py
    python tools/site/build.py <folder>
    python tools/site/build.py <folder> --dev

With --dev, the guides are the dev branch's, published under dev/ beside the stable ones: each page
says so, links to the stable guides, and is titled as dev. --site-root says where the site's home
page is from the guides' folder (../ to start with, as the guides are in docs/), and

    python tools/site/build.py --home <folder>

writes that home page, the stylesheet the script catalogue shares, and a page at each address the
guides had before they moved into docs/, sending people on. tools/site/deploy.sh builds it all.

Links between guides become links between pages; anchors keep GitHub's form, so a link to
reference.md#highlights reaches the same heading here.
"""
import html
import pathlib
import re
import shutil
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
DOCS = ROOT / "docs"
# The app icon for the browser tab, and the logo for the home page, from branding/, which
# deploy.sh takes out of each branch along with the guides.
ICON = ROOT / "branding/heydrun_icon.png"
LOGO = ROOT / "branding/heydrun_logo_1024.png"
SITE_NAME = "Heydrun"

# ---- inline text ---------------------------------------------------------------------------

def slug(text):
    """A heading's anchor, as GitHub makes it."""
    t = re.sub(r"<[^>]+>", "", text).strip().lower()
    t = re.sub(r"[^\w\- ]", "", t)
    return t.replace(" ", "-")


def link_target(url, depth):
    """A guide's address from a page [depth] folders deep: page.md#x becomes ../page/#x."""
    if re.match(r"^[a-z]+:", url) or url.startswith("#"):
        return url
    m = re.match(r"^([\w-]+)\.md(#.*)?$", url)
    if not m:
        return url
    name, anchor = m.group(1), m.group(2) or ""
    up = "../" * depth
    return (up or "./") + ("" if name == "index" else name + "/") + anchor


def inline(text, depth):
    """Markdown's inline marks to HTML. Code spans are set aside first, so nothing inside them
    is touched, and put back last, so bold or a link can still go round one."""
    codes = []

    def keep(m):
        s = m.group(2)
        codes.append("<code>" + html.escape(s.strip() if s.strip() else s, quote=False) + "</code>")
        return "\x00%d\x00" % (len(codes) - 1)

    s = re.sub(r"(`+)(.+?)\1", keep, text)
    s = html.escape(s, quote=False)
    s = re.sub(r"\[([^\]]+)\]\(([^)\s]+)\)",
               lambda m: '<a href="%s">%s</a>' % (html.escape(link_target(html.unescape(m.group(2)), depth)), m.group(1)), s)
    s = re.sub(r"&lt;(https?://[^\s&]+)&gt;", r'<a href="\1">\1</a>', s)
    s = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", s)
    s = re.sub(r"(?<![\w*])\*(?!\s)(.+?)(?<!\s)\*(?![\w*])", r"<em>\1</em>", s)
    return re.sub(r"\x00(\d+)\x00", lambda m: codes[int(m.group(1))], s)

# ---- blocks --------------------------------------------------------------------------------

def split_row(line):
    """A table row's cells, not splitting at a | inside code or escaped as \\|."""
    line = line.strip()
    if line.startswith("|"): line = line[1:]
    if line.endswith("|") and not line.endswith("\\|"): line = line[:-1]
    cells, cur, in_code = [], "", False
    i = 0
    while i < len(line):
        ch = line[i]
        if ch == "\\" and i + 1 < len(line) and line[i + 1] == "|":
            cur += "|"; i += 2; continue
        if ch == "`": in_code = not in_code
        if ch == "|" and not in_code:
            cells.append(cur.strip()); cur = ""
        else:
            cur += ch
        i += 1
    cells.append(cur.strip())
    return cells


def render(md, depth, title_out):
    lines = md.replace("\r\n", "\n").split("\n")
    out, i, n = [], 0, len(lines)
    tables = 0

    def para_until(j):
        buf = []
        while j < n and lines[j].strip() and not re.match(r"^(#{1,6} |```|\s*[-*] |\s*\d+\. |>|\||---\s*$)", lines[j]):
            buf.append(lines[j].strip()); j += 1
        return buf, j

    def parse_list(j, indent):
        """A list at [indent], with any nested under it; returns (html, next line)."""
        ordered = bool(re.match(r"^\s*\d+\. ", lines[j]))
        tag = "ol" if ordered else "ul"
        items = []
        while j < n:
            m = re.match(r"^(\s*)([-*]|\d+\.) (.*)$", lines[j])
            if not m or len(m.group(1)) != indent:
                if m and len(m.group(1)) > indent and items:
                    sub, j = parse_list(j, len(m.group(1)))
                    items[-1] += sub
                    continue
                if lines[j].strip() and not m and items and lines[j].startswith(" " * (indent + 2)):
                    items[-1] += " " + inline(lines[j].strip(), depth); j += 1; continue
                break
            if bool(re.match(r"\d+\.", m.group(2))) != ordered:
                break
            items.append(inline(m.group(3), depth))
            j += 1
            # continuation lines of the same item
            while j < n and lines[j].strip() and not re.match(r"^\s*([-*]|\d+\.) ", lines[j]) and lines[j].startswith(" "):
                items[-1] += " " + inline(lines[j].strip(), depth); j += 1
        return "<%s>%s</%s>" % (tag, "".join("<li>%s</li>" % it for it in items), tag), j

    while i < n:
        line = lines[i]
        if not line.strip():
            i += 1; continue
        m = re.match(r"^(#{1,6}) (.*)$", line)
        if m:
            level, text = len(m.group(1)), m.group(2).strip()
            if level == 1 and not title_out:
                title_out.append(re.sub(r"`", "", text))
            out.append('<h%d id="%s">%s</h%d>' % (level, slug(inline(text, depth)), inline(text, depth), level))
            i += 1; continue
        if line.lstrip().startswith("```"):
            fence_indent = len(line) - len(line.lstrip())
            j, code = i + 1, []
            while j < n and not lines[j].lstrip().startswith("```"):
                code.append(lines[j][fence_indent:] if lines[j][:fence_indent].strip() == "" else lines[j]); j += 1
            out.append("<pre><code>%s</code></pre>" % html.escape("\n".join(code), quote=False))
            i = j + 1; continue
        if re.match(r"^---\s*$", line):
            out.append("<hr>"); i += 1; continue
        if line.startswith(">"):
            buf = []
            while i < n and lines[i].startswith(">"):
                buf.append(lines[i][1:].lstrip()); i += 1
            out.append("<blockquote>%s</blockquote>" % render("\n".join(buf), depth, [True]))
            continue
        if line.lstrip().startswith("|") and i + 1 < n and re.match(r"^\s*\|?\s*:?-{2,}", lines[i + 1]):
            head = split_row(line)
            i += 2
            rows = []
            while i < n and lines[i].lstrip().startswith("|"):
                rows.append(split_row(lines[i])); i += 1
            tables += 1
            # Named by the heading above it, so a screen reader can tell one table from another.
            label = next((re.sub(r"<[^>]+>", "", h) for h in reversed(out) if re.match(r"<h[1-6]", h)), "Table")
            label = re.sub(r"<[^>]+>", "", re.sub(r"^<h\d[^>]*>|</h\d>$", "", label))
            thead = "".join('<th scope="col">%s</th>' % inline(c, depth) for c in head)
            body = "".join("<tr>%s</tr>" % "".join("<td>%s</td>" % inline(c, depth) for c in r) for r in rows)
            out.append('<div class="table" role="region" aria-label="%s" tabindex="0"><table><thead><tr>%s</tr></thead><tbody>%s</tbody></table></div>'
                       % (html.escape(label), thead, body))
            continue
        if re.match(r"^\s*([-*]|\d+\.) ", line):
            ind = len(re.match(r"^(\s*)", line).group(1))
            h, i = parse_list(i, ind)
            out.append(h); continue
        buf, j = para_until(i)
        if not buf:
            buf, j = [line.strip()], i + 1
        out.append("<p>%s</p>" % inline(" ".join(buf), depth))
        i = j
    return "\n".join(out)

# ---- pages ---------------------------------------------------------------------------------

CSS = """:root { color-scheme: light dark; --bg: #ffffff; --fg: #111111; --muted: #3d3d3d; --link: #0b4fa8;
  --visited: #5b2a86; --rule: #6b6b6b; --code-bg: #f1f1f1; --focus: #0b4fa8; --nav-bg: #f6f6f6; }
@media (prefers-color-scheme: dark) { :root { --bg: #121212; --fg: #f2f2f2; --muted: #d0d0d0;
  --link: #8fc1ff; --visited: #d3a8ff; --rule: #9a9a9a; --code-bg: #262626; --focus: #ffd34d; --nav-bg: #1c1c1c; } }
* { box-sizing: border-box; }
html { font-size: 100%; }
body { margin: 0; background: var(--bg); color: var(--fg); font: 1.125rem/1.6 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; }
a { color: var(--link); text-decoration-thickness: 0.08em; text-underline-offset: 0.15em; }
a:visited { color: var(--visited); }
:focus-visible { outline: 3px solid var(--focus); outline-offset: 2px; }
.skip { position: absolute; left: -999px; top: 0; background: var(--bg); color: var(--fg); padding: 0.75rem 1rem; z-index: 1; }
.skip:focus { left: 0.5rem; top: 0.5rem; }
header, main, footer { max-width: 48rem; margin: 0 auto; padding: 0 1rem; }
header { padding-top: 1.25rem; }
.site { font-size: 1.5rem; font-weight: 700; text-decoration: none; color: var(--fg); }
nav { background: var(--nav-bg); border: 1px solid var(--rule); border-radius: 6px; margin: 1rem 0 1.5rem; padding: 0.5rem 1rem; }
nav ul { list-style: none; margin: 0; padding: 0; display: flex; flex-wrap: wrap; gap: 0.25rem 1.25rem; }
nav a { display: inline-block; padding: 0.4rem 0; min-height: 44px; line-height: 1.8; }
nav a[aria-current="page"] { font-weight: 700; text-decoration: none; color: var(--fg); }
h1 { font-size: 2rem; line-height: 1.25; margin: 0.5rem 0 1rem; }
h2 { font-size: 1.5rem; margin: 2rem 0 0.75rem; border-top: 1px solid var(--rule); padding-top: 1.25rem; }
h3 { font-size: 1.25rem; margin: 1.5rem 0 0.5rem; }
h4 { font-size: 1.125rem; margin: 1.25rem 0 0.5rem; }
p, ul, ol, blockquote, pre, .table { margin: 0 0 1rem; }
li { margin: 0.25rem 0; }
code { font-family: ui-monospace, "Cascadia Mono", Consolas, monospace; font-size: 0.95em; background: var(--code-bg); padding: 0.1em 0.3em; border-radius: 3px; }
pre { background: var(--code-bg); padding: 0.75rem 1rem; overflow-x: auto; border-radius: 6px; }
pre code { background: none; padding: 0; }
blockquote { border-left: 4px solid var(--rule); margin-left: 0; padding-left: 1rem; color: var(--muted); }
.table { overflow-x: auto; }
table { border-collapse: collapse; width: 100%; }
th, td { border: 1px solid var(--rule); padding: 0.5rem 0.6rem; text-align: left; vertical-align: top; }
th { background: var(--nav-bg); }
hr { border: 0; border-top: 1px solid var(--rule); margin: 2rem 0; }
footer { border-top: 1px solid var(--rule); margin-top: 3rem; padding: 1rem; color: var(--muted); font-size: 1rem; }
.logo img { display: block; max-width: 100%; height: auto; }
.channel { border: 2px solid var(--focus); border-radius: 6px; padding: 0.75rem 1rem; margin: 0 0 1.5rem; }
@media (prefers-reduced-motion: reduce) { * { scroll-behavior: auto !important; transition: none !important; } }
"""

PAGE = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{title}</title>
<meta name="description" content="{desc}">
<link rel="stylesheet" href="{up}style.css">
<link rel="icon" href="{up}icon.png">
</head>
<body>
<a class="skip" href="#content">Skip to content</a>
<header>
<a class="site" href="{home}">{site}</a>
<nav aria-label="Guides">
<ul>
{nav}
</ul>
</nav>
</header>
<main id="content" tabindex="-1">
{notice}{body}
</main>
<footer>
<p>{site} is free software under the GNU General Public License, version 3 or later. <a href="https://github.com/CatsAreCool710/Heydrun">Heydrun on GitHub</a>. {other}</p>
</footer>
</body>
</html>
"""


def order():
    """The guides in the order docs/index.md links them, then any it doesn't."""
    idx = (DOCS / "index.md").read_text(encoding="utf-8")
    seen = ["index"]
    for name in re.findall(r"\]\(([\w-]+)\.md\)", idx):
        if name not in seen and (DOCS / (name + ".md")).exists():
            seen.append(name)
    for p in sorted(DOCS.glob("*.md")):
        if p.stem not in seen:
            seen.append(p.stem)
    return seen


def description(md):
    """The first paragraph, as plain text, for the page's description."""
    for block in md.replace("\r\n", "\n").split("\n\n"):
        b = block.strip()
        if b and not b.startswith(("#", "-", "|", "```", ">")):
            t = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", b)
            return re.sub(r"[`*]", "", " ".join(t.split()))[:200]
    return SITE_NAME


# Dev guides say what they are first, and each site links to the other.
DEV_NOTICE = ("<p class=\"channel\" role=\"note\">These guides are for Heydrun's dev builds, and may describe "
              "what isn't in a release yet. <a href=\"{stable}\">Guides for the stable release</a>.</p>\n")
TO_DEV = '<a href="{dev}">Guides for dev builds</a>.'
TO_STABLE = '<a href="{stable}">Guides for the stable release</a>.'


DEV_DOCS = ROOT / "dev-docs"
GUIDES_ROOT = "\x01"  # stands for the way back to the guides' root until a page knows it


def dev_order():
    """The developer docs: README, the developers/ page, first, then the rest by name."""
    if not DEV_DOCS.exists():
        return []
    rest = [p.stem for p in sorted(DEV_DOCS.glob("*.md")) if p.stem != "README"]
    return (["README"] if (DEV_DOCS / "README.md").exists() else []) + rest


def dev_markdown(md, branch):
    """A developer doc's links, ready to render: README is the developers/ page, a link into
    docs/ goes to that guide here, and a link to any other file in the repository goes to it on
    GitHub, on [branch]."""
    md = re.sub(r"\]\(README\.md(#[^)]*)?\)", lambda m: "](index.md%s)" % (m.group(1) or ""), md)
    md = re.sub(r"\]\(\.\./docs/([\w-]+)\.md(#[^)]*)?\)", lambda m: "](%s%s%s)" % (
        GUIDES_ROOT, "" if m.group(1) == "index" else m.group(1) + "/", m.group(2) or ""), md)
    return re.sub(r"\]\(\.\./([^)\s]+)\)", lambda m: "](https://github.com/CatsAreCool710/Heydrun/blob/%s/%s)" % (
        branch, m.group(1)), md)


def build(out, dev=False, site_root="../"):
    out = pathlib.Path(out)
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    (out / "style.css").write_text(CSS, encoding="utf-8")
    shutil.copyfile(ICON, out / "icon.png")
    pages = order()
    devs = dev_order()
    titles = {}
    for name in pages:
        t = []
        render((DOCS / (name + ".md")).read_text(encoding="utf-8"), 0, t)
        titles[name] = t[0] if t else name

    def nav(up, current):
        """The guides, then the developer docs as one entry, from a page [up] below the root."""
        items = [((up or "./") + ("" if p == "index" else p + "/"), p, "Guides" if p == "index" else titles[p]) for p in pages]
        if devs:
            items.append((up + "developers/", "developers", "Developers"))
        items.append((up + site_root + "scripts/", "scripts", "Scripts"))
        return "\n".join('<li><a href="%s"%s>%s</a></li>' % (
            href, ' aria-current="page"' if key == current else "", html.escape(label)) for href, key, label in items)

    def write(dest, md, body, title, up, current):
        if dev:
            title += " (dev)"
        # The stable guides are one folder up from the dev ones, which are in dev/.
        stable = up + "../"
        notice = DEV_NOTICE.format(stable=stable) if dev else ""
        other = TO_STABLE.format(stable=stable) if dev else TO_DEV.format(dev=up + "dev/")
        page = PAGE.format(title=html.escape(title), desc=html.escape(description(md)), up=up,
                           home=up + site_root, site=SITE_NAME, nav=nav(up, current), body=body, notice=notice, other=other)
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_text(page, encoding="utf-8")
        print(dest.relative_to(out))

    for name in pages:
        md = (DOCS / (name + ".md")).read_text(encoding="utf-8")
        depth = 0 if name == "index" else 1
        up = "../" * depth
        body = render(md, depth, [])
        title = SITE_NAME + " documentation" if name == "index" else "%s - %s" % (titles[name], SITE_NAME)
        write(out / "index.html" if name == "index" else out / name / "index.html", md, body, title, up, name)

    # The developer docs, under developers/: links between them are rendered as the guides' are,
    # from inside developers/.
    for name in devs:
        md = dev_markdown((DEV_DOCS / (name + ".md")).read_text(encoding="utf-8"), "dev" if dev else "main")
        inner = 0 if name == "README" else 1
        up = "../" * (inner + 1)
        t = []
        body = render(md, inner, t).replace(GUIDES_ROOT, up)
        title = "%s - %s" % (t[0] if t else name, SITE_NAME)
        dest = out / "developers" / "index.html" if name == "README" else out / "developers" / name / "index.html"
        write(dest, md, body, title, up, "developers")


HOME = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Heydrun, an accessible IRC client for Android</title>
<meta name="description" content="Heydrun is a free IRC client for Android, built first for screen reader and braille users.">
<link rel="stylesheet" href="style.css">
<link rel="icon" href="icon.png">
</head>
<body>
<a class="skip" href="#content">Skip to content</a>
<header>
<a class="site" href="./">Heydrun</a>
<nav aria-label="Site">
<ul>
<li><a href="./" aria-current="page">Home</a></li>
<li><a href="docs/">Guides</a></li>
<li><a href="scripts/">Scripts</a></li>
<li><a href="docs/developers/">Developers</a></li>
</ul>
</nav>
</header>
<main id="content" tabindex="-1">
<h1>Heydrun</h1>
<p class="logo"><img src="logo.png" width="192" height="192" alt="Heydrun&#39;s logo: a blue morpho butterfly in a lavender speech bubble on deep purple. Its blue upper wings are two speech bubbles, the left one with the braille letter h; its round pink and purple lower wings have spokes like wheels; its antennae send out sound waves; and a red rose makes the big bubble&#39;s tail."></p>
<p>Heydrun is a free and open source IRC client for Android, built first for screen reader and braille
users. It talks, plays sounds, vibrates, and has a setting for nearly everything, which you can also
change by typing. It is based on <a href="https://github.com/boxlabss/HexDroid">HexDroid</a> by boxlabs,
and keeps all of HexDroid's features: IRCv3, SASL, TLS, bouncers, DCC file transfers, end-to-end
encrypted chat, Tor, scripting and more.</p>
<h2>Get Heydrun</h2>
<p>Heydrun needs Android 8.0 or later. Download it from
<a href="https://github.com/CatsAreCool710/Heydrun/releases">its releases on GitHub</a>, and see
<a href="docs/getting-started/">Getting started</a> for installing it and keeping it up to date.</p>
<h2>Guides</h2>
<p><a href="docs/">The guides</a> cover everything from your first connection to scripting, for the stable
release; <a href="docs/dev/">the dev builds' guides</a> are there too.</p>
<h2>Scripts</h2>
<p><a href="scripts/">Scripts</a> add commands and features: games, text effects, translations and more.
Install them from Settings, Scripts, Browse scripts, or write your own.</p>
<h2>Taking part</h2>
<p>Heydrun is free software under the GNU General Public License, version 3 or later.
<a href="https://github.com/CatsAreCool710/Heydrun">The source is on GitHub</a>, where you can
<a href="https://github.com/CatsAreCool710/Heydrun/issues">report a problem or suggest something</a>,
and <a href="docs/developers/">the developer docs</a> say how it's built.</p>
</main>
<footer>
<p>Heydrun is free software under the GNU General Public License, version 3 or later.</p>
</footer>
</body>
</html>
"""

REDIRECT = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>Moved</title>
<meta http-equiv="refresh" content="0; url={to}">
<link rel="canonical" href="{to}">
</head>
<body>
<p>This page has moved to <a href="{to}">{to}</a>.</p>
</body>
</html>
"""


def build_home(out):
    """The site's home page and shared stylesheet, and a page at each address the guides had before
    they moved into docs/, sending people on, so links to them keep working."""
    out = pathlib.Path(out)
    out.mkdir(parents=True, exist_ok=True)
    (out / "style.css").write_text(CSS, encoding="utf-8")
    (out / "index.html").write_text(HOME, encoding="utf-8")
    shutil.copyfile(ICON, out / "icon.png")
    shutil.copyfile(LOGO, out / "logo.png")
    docs = out / "docs"
    for page in sorted(docs.rglob("index.html")) if docs.exists() else []:
        rel = page.relative_to(docs)
        if rel == pathlib.Path("index.html"):
            continue
        old = out / rel
        if old.exists() or rel.parts[0] in ("docs", "scripts"):
            continue
        depth = len(rel.parts) - 1
        old.parent.mkdir(parents=True, exist_ok=True)
        old.write_text(REDIRECT.format(to="../" * depth + "docs/" + rel.parent.as_posix() + "/"), encoding="utf-8")
    # Guides that were renamed: their old addresses, before and after the move into docs/.
    for old_name, new_name in RENAMED.items():
        for old, to in ((out / old_name, "../docs/" + new_name + "/"), (docs / old_name, "../" + new_name + "/")):
            if not old.exists():
                old.mkdir(parents=True)
                (old / "index.html").write_text(REDIRECT.format(to=to), encoding="utf-8")


# Guides renamed, old name to new, so links to the old one keep working.
RENAMED = {"included-scripts": "installing-scripts"}


if __name__ == "__main__":
    argv = sys.argv[1:]
    if argv and argv[0] == "--home":
        build_home(argv[1] if len(argv) > 1 else ROOT / "build" / "site")
        sys.exit(0)
    root = argv[argv.index("--site-root") + 1] if "--site-root" in argv else "../"
    args = [a for i, a in enumerate(argv) if a not in ("--dev", "--site-root") and (i == 0 or argv[i - 1] != "--site-root")]
    build(args[0] if args else ROOT / "build" / "site" / "docs", dev="--dev" in argv, site_root=root)
