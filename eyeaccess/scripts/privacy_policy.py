#!/usr/bin/env python3
"""The privacy policy as web pages, made from the app's own texts (ADR-051; TEST_PLAN TP-REL-05).

Google Play requires the policy inside the app and at a public web address. Both come from the same
string resources, in the order of PolicySections in PrivacyScreen.kt, so they cannot say different
things. The publisher's name, contact and address come from config/publisher.json. While one is
missing, the pages say that they are a draft.

Usage, from the project folder:
  python3 -I scripts/privacy_policy.py          writes docs/privacy-policy/en.html and el.html
  python3 -I scripts/privacy_policy.py --check  exits with 1 when those pages are not up to date
"""

import argparse
import html
import json
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

PROJECT = pathlib.Path(__file__).resolve().parent.parent
SETTINGS = PROJECT / "feature/settings/src/main"
SCREEN = SETTINGS / "java/eyeaccess/feature/settings/PrivacyScreen.kt"
PAGES = PROJECT / "docs/privacy-policy"

LANGUAGES = {"en": "English", "el": "Ελληνικά"}
DRAFT = {
    "en": "Draft, not published. The developer’s name, contact address and web address are not decided yet.",
    "el": "Προσχέδιο, δεν έχει δημοσιευτεί. Το όνομα του δημιουργού, η διεύθυνση επικοινωνίας και η διεύθυνση στον ιστό δεν έχουν αποφασιστεί ακόμη.",
}

STYLE = """
:root { color-scheme: light dark; }
body { font: 1.125rem/1.6 system-ui, sans-serif; max-width: 44rem; margin: 0 auto; padding: 1.5rem 1rem 4rem; color: #1b1b1f; background: #fdfcff; }
h1 { font-size: 2rem; line-height: 1.25; }
h2 { font-size: 1.375rem; line-height: 1.3; margin-top: 2.25rem; }
a { color: #0b57d0; }
.draft { border: 2px solid #b3261e; padding: 0.75rem 1rem; }
@media (prefers-color-scheme: dark) { body { color: #e4e2e6; background: #1b1b1f; } a { color: #a8c7fa; } .draft { border-color: #f2b8b5; } }
"""


def texts(language):
    """{name: text} of the module's strings, as Android would show them."""
    folder = "values" if language == "en" else f"values-{language}"
    root = ET.parse(SETTINGS / "res" / folder / "strings.xml").getroot()
    return {item.get("name"): unescape("".join(item.itertext())) for item in root.findall("string")}


def unescape(raw):
    escapes = {"n": "\n", "t": "\t"}
    text = re.sub(r"\s+", " ", raw.strip())
    return re.sub(r"\\(u([0-9A-Fa-f]{4})|.)", lambda m: chr(int(m.group(2), 16)) if m.group(2) else escapes.get(m.group(1), m.group(1)), text)


def sections():
    """The names of the policy's sections, in the app's order."""
    listed = re.search(r"val PolicySections = listOf\((.*?)\n\)", SCREEN.read_text(encoding="utf-8"), re.DOTALL)
    pairs = re.findall(r"R\.string\.privacy_(\w+)_title to R\.string\.privacy_(\w+)_body", listed.group(1)) if listed else []
    if not pairs or any(title != body for title, body in pairs):
        raise SystemExit(f"PolicySections was not found in {SCREEN}")
    return [title for title, _ in pairs]


def linked(text):
    """HTML for a contact or web address, as a link when it is one."""
    shown = html.escape(text)
    if re.fullmatch(r"[^\s@]+@[^\s@]+\.[^\s@]+", text):
        return f'<a href="mailto:{shown}">{shown}</a>'
    return f'<a href="{shown}">{shown}</a>' if text.startswith("https://") else shown


def page(language, publisher):
    strings = texts(language)
    names = sections()
    used = {"privacy_title", "privacy_intro", "privacy_date", "privacy_developer_open_body", "privacy_changes_address_body"}
    used |= {f"privacy_{name}_{part}" for name in names for part in ("title", "body")}
    present = {name for name in strings if name.startswith("privacy_")}
    if used != present:
        raise SystemExit(f"{language}: the policy and its texts do not match: {', '.join(sorted(used ^ present))}")

    draft = not all(publisher[key].strip() for key in ("developerName", "privacyContact", "privacyPolicyAddress"))
    other = next(code for code in LANGUAGES if code != language)
    title = html.escape(strings["privacy_title"])
    lines = [
        "<!DOCTYPE html>",
        f'<html lang="{language}">',
        "<head>",
        '<meta charset="utf-8">',
        '<meta name="viewport" content="width=device-width, initial-scale=1">',
        f"<title>{title} – EyeAccess</title>",
        f"<style>{STYLE}</style>",
        "</head>",
        "<body>",
        f'<p><a href="{other}.html" lang="{other}" hreflang="{other}">{LANGUAGES[other]}</a></p>',
        "<main>",
        f"<h1>EyeAccess: {title}</h1>",
    ]
    if draft:
        lines.append(f'<p class="draft">{html.escape(DRAFT[language])}</p>')
    lines += [f"<p>{html.escape(strings[name])}</p>" for name in ("privacy_intro", "privacy_date")]
    for name in names:
        body = html.escape(strings[f"privacy_{name}_body"], quote=False)
        if name == "developer":
            known = publisher["developerName"].strip() and publisher["privacyContact"].strip()
            if known:
                body = body.replace("%1$s", html.escape(publisher["developerName"])).replace("%2$s", linked(publisher["privacyContact"]))
            else:
                body = html.escape(strings["privacy_developer_open_body"], quote=False)
        if re.search(r"%\d*\$?[sd]", body):
            raise SystemExit(f"{language}: privacy_{name}_body has a placeholder that this script does not know")
        lines += [f"<h2>{html.escape(strings[f'privacy_{name}_title'], quote=False)}</h2>", f"<p>{body}</p>"]
    lines += ["</main>", "</body>", "</html>", ""]
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--check", action="store_true", help="compare the pages with the app's texts instead of writing them")
    args = parser.parse_args()
    publisher = json.loads((PROJECT / "config/publisher.json").read_text(encoding="utf-8"))
    pages = {PAGES / f"{language}.html": page(language, publisher) for language in LANGUAGES}
    if args.check:
        stale = [path for path, text in pages.items() if not path.is_file() or path.read_text(encoding="utf-8") != text]
        for path in stale:
            print(f"::error title=The privacy policy's web page is out of date::{path.relative_to(PROJECT)} differs from the app's texts. Run scripts/privacy_policy.py.")
        if not stale:
            print(f"::notice title=TP-REL-05 privacy policy::The English and Greek web pages say what the app says ({len(sections())} sections).")
        return 1 if stale else 0
    PAGES.mkdir(parents=True, exist_ok=True)
    for path, text in pages.items():
        path.write_text(text, encoding="utf-8")
        print(f"wrote {path.relative_to(PROJECT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
