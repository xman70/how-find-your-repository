#!/usr/bin/env python3
"""What still stands between this folder and an upload to Google Play (TEST_PLAN TP-REL-05, -07, -08).

It checks the store listing in docs/store-listing against Google Play's limits and against what this
app may say about itself, and lists the decisions that only the app's owner can make
(docs/RELEASE_GUIDE.md). It cannot judge the legal or medical side of a text.

Usage, from the project folder:
  python3 -I scripts/release_readiness.py           exits with 1 when a text or picture breaks a rule
  python3 -I scripts/release_readiness.py --strict  also exits with 1 while a decision is open; run
                                                    this before building the version to upload
"""

import argparse
import json
import pathlib
import re
import struct
import sys

PROJECT = pathlib.Path(__file__).resolve().parent.parent
LISTING = PROJECT / "docs/store-listing"

# Play Console Help: "Create and set up your app", "Prepare and roll out a release", "Add preview assets".
LIMITS = {"title": 30, "short-description": 80, "full-description": 4000, "release-notes": 500}
ALT_TEXT_LIMIT = 140
SCREENSHOTS = range(2, 9)

# Sentences that the full description must contain, word for word: the disclaimer that the Health
# Content and Services policy asks for, its reminder about professional advice, the emergency
# statement (PROJECT_PLAN Gate G8) and what is experimental.
REQUIRED = {
    "en-GB": (
        "not a medical device and does not diagnose, treat, cure, or prevent any medical condition.",
        "For medical advice, diagnosis or treatment, ask a healthcare professional.",
        "Do not rely on EyeAccess in an emergency or as your only way to communicate.",
        "This is a test version",
        "are experimental.",
    ),
    "el-GR": (
        "δεν είναι ιατροτεχνολογικό προϊόν (ιατρική συσκευή) και δεν διαγιγνώσκει, δεν αντιμετωπίζει, δεν θεραπεύει και δεν προλαμβάνει καμία ιατρική πάθηση.",
        "Για ιατρικές συμβουλές, διάγνωση ή θεραπεία, απευθυνθείτε σε επαγγελματία υγείας.",
        "Μη βασίζεστε στο EyeAccess σε έκτακτη ανάγκη ή ως τον μοναδικό τρόπο επικοινωνίας σας.",
        "Αυτή είναι μια δοκιμαστική έκδοση",
        "είναι πειραματικά.",
    ),
}
# Headings of the listing that name medical things only to say that the app is not one.
ALLOWED = {"en-GB": ("Not a medical device",), "el-GR": ("Δεν είναι ιατρική συσκευή",)}
# Words of a medical or unproven claim. They may stand only in the sentences above.
CLAIMS = {
    "en-GB": r"\b(medical|clinical\w*|patients?|diagnos\w*|treat(s|ed|ing|ment)?|cur(e|es|ed|ing)|heal(s|ed|ing)?|therap\w*|rehabilitat\w*|prevent\w*|proven|guarantee\w*|accurate(ly)?|reliabl[ey]|safe(ly)?|restor\w*)\b",
    "el-GR": r"(ιατρ\w*|κλινικ\w*|ασθεν\w*|διάγνωσ\w*|διαγν\w*|θεραπ\w*|αποκατάστασ\w*|πρόληψ\w*|αποδεδειγμέν\w*|εγγυ\w+|αξιόπιστ\w*|ασφαλ(ής|ές|ώς|είς)\b)",
}
# Not in the title or the short description: ranking, price or calls to action.
PROMOTION = {
    "en-GB": r"\b(best|top|new|free|#1|number one|popular|award\w*|download|install|try|now|sale|discount)\b",
    "el-GR": r"(καλύτερ\w*|κορυφαί\w*|\bνέ[αο]\w*|δωρεάν|δημοφιλ\w*|βραβ\w*|\bλήψη\b|εγκαταστήστε|δοκιμάστε|\bτώρα\b|προσφορ\w*|έκπτωσ\w*)",
}
EMOJI = re.compile("[\U0001F000-\U0001FAFF\u2600-\u27BF\u2B00-\u2BFF\uFE0F]")


def check_text(language, name, text):
    """Problems of one text of the listing."""
    limit = LIMITS[name]
    if not text:
        yield "is empty"
    if len(text) > limit:
        yield f"has {len(text)} characters; Google Play allows {limit}"
    if EMOJI.search(text):
        yield "contains an emoji or a symbol like one"
    if re.search(r"([!?.*~_=\-•#])\1", text):
        yield "repeats a special character"
    for word in re.findall(r"\b[^\W\d_]{4,}\b", text):
        if word.isupper():
            yield f"has a word in capitals: {word}"
    rest = text
    if name == "full-description":
        for sentence in REQUIRED[language]:
            if sentence not in text:
                yield f"lacks the sentence: {sentence}"
    for sentence in REQUIRED[language] + ALLOWED[language]:
        rest = rest.replace(sentence, "")
    for match in re.finditer(CLAIMS[language], rest, re.IGNORECASE):
        yield f"may make a medical or unproven claim: “{match.group(0)}”"
    if name in ("title", "short-description"):
        for match in re.finditer(PROMOTION[language], text, re.IGNORECASE):
            yield f"has a promotional word: “{match.group(0)}”"


def png_facts(path):
    """(width, height, has alpha) of a PNG file, or None."""
    data = path.read_bytes()[:33]
    if data[:8] != b"\x89PNG\r\n\x1a\n" or data[12:16] != b"IHDR":
        return None
    width, height, depth, colour = struct.unpack(">IIBB", data[16:26])
    return (width, height, colour in (4, 6)) if depth == 8 and colour in (2, 6) else None


def check_pictures():
    """Problems of the listing's pictures, which may be missing until the owner adds them."""
    graphics = LISTING / "graphics"
    for name, size, alpha, limit in (("icon.png", (512, 512), True, 1024 * 1024), ("feature-graphic.png", (1024, 500), False, 15 * 1024 * 1024)):
        path = graphics / name
        if path.is_file():
            facts = png_facts(path)
            if facts is None or facts[:2] != size:
                yield f"graphics/{name} must be a PNG of {size[0]} x {size[1]} pixels"
            elif facts[2] != alpha:
                yield f"graphics/{name} must be a PNG {'with' if alpha else 'without'} an alpha channel"
            if path.stat().st_size > limit:
                yield f"graphics/{name} is larger than Google Play allows"
    for language in REQUIRED:
        folder = LISTING / language / "screenshots"
        pictures = sorted(folder.glob("*.png")) if folder.is_dir() else []
        described = json.loads((folder / "alt-text.json").read_text(encoding="utf-8")) if (folder / "alt-text.json").is_file() else {}
        if pictures and len(pictures) not in SCREENSHOTS:
            yield f"{language} has {len(pictures)} screenshots; Google Play takes 2 to 8"
        for path in pictures:
            facts = png_facts(path)
            if facts is None or facts[2] or not (320 <= min(facts[:2]) and max(facts[:2]) <= 3840 and max(facts[:2]) <= 2.3 * min(facts[:2])):
                yield f"{language}/{path.name} must be a PNG without transparency, 320 to 3840 pixels a side, at most 2.3 times as long as wide"
        for name in {path.name for path in pictures} ^ set(described):
            yield f"{language}/{name} needs both a picture and a description"
        for name, text in described.items():
            if not 0 < len(text) <= ALT_TEXT_LIMIT:
                yield f"{language}/{name}: the description must have 1 to {ALT_TEXT_LIMIT} characters"


def check_publisher(publisher):
    """(open decisions, problems) of config/publisher.json."""
    undecided, problems = [], []
    app_id = publisher["applicationId"]
    if not re.fullmatch(r"[A-Za-z]\w*(\.[A-Za-z]\w*)+", app_id):
        problems.append(f"applicationId “{app_id}” is not a valid application ID")
    elif app_id.startswith("com.example"):
        undecided.append("D2: the permanent application ID (config/publisher.json has a placeholder)")
    if not publisher["developerName"].strip():
        undecided.append("D8: the developer's name, for Google Play and the privacy policy")
    contact = publisher["privacyContact"]
    if not contact.strip():
        undecided.append("D8: the contact address for privacy questions")
    elif not re.fullmatch(r"[^\s@]+@[^\s@]+\.[^\s@]+|https://\S+", contact):
        problems.append("privacyContact must be an e-mail address or an https address")
    address = publisher["privacyPolicyAddress"]
    if not address.strip():
        undecided.append("D8: the web address of the privacy policy")
    elif not re.fullmatch(r"https://\S+", address) or address.lower().split("?")[0].endswith(".pdf"):
        problems.append("privacyPolicyAddress must be an https address of a web page, not of a PDF")
    return undecided, problems


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--strict", action="store_true", help="also fail while a decision is open")
    args = parser.parse_args()

    undecided, problems = check_publisher(json.loads((PROJECT / "config/publisher.json").read_text(encoding="utf-8")))
    if not any((folder / name).is_file() for folder in (PROJECT, PROJECT.parent) for name in ("LICENSE", "LICENSE.md", "LICENSE.txt")):
        undecided.append("D2: the licence of EyeAccess's own code (there is no LICENSE file)")
    for language in REQUIRED:
        for name in LIMITS:
            path = LISTING / language / f"{name}.txt"
            text = path.read_text(encoding="utf-8").strip() if path.is_file() else ""
            problems += [f"{language}/{name}.txt {problem}" for problem in check_text(language, name, text)]
            print(f"{language}/{name}.txt: {len(text)} of {LIMITS[name]} characters")
    problems += check_pictures()

    for problem in problems:
        print(f"::error title=Release readiness::{problem}")
    for item in undecided:
        print(f"::{'error' if args.strict else 'notice'} title=Open decision of the owner::{item}")
    if not problems:
        print(f"::notice title=TP-REL-07 store listing::The English and Greek texts keep Google Play's limits, contain the required statements and make no listed claim. Open decisions: {len(undecided)}.")
    return 1 if problems or (args.strict and undecided) else 0


if __name__ == "__main__":
    sys.exit(main())
