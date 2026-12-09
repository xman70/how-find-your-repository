#!/usr/bin/env python3
"""TEST_PLAN TP-PRIV-05 (code-search rules), Phase 4.

Scans the production Kotlin sources (src/main of every app module) for calls that could log,
print, store or send user content, or expose the app to web content.

Phase 1 rules, everywhere: no logging (there is no logging facade yet), printing, network,
WebView, JavaScript-bridge or image-encoding calls.

Phase 2 rules (rule R-1, ARCHITECTURE §3.2):
  * camera, MediaPipe and image-data APIs appear only in :core:tracking, so frames cannot
    leave that module;
  * :core:tracking has no file access at all, so frames cannot reach storage;
  * nothing writes to shared media storage (MediaStore).

Phase 4 rules (ADR-015, typed text):
  * the code that holds typed text (the keyboard module, the engine's keyboard package and the
    app's text-entry coordinator) uses no saved instance state, persistent storage or file
    access, so typed text cannot outlive the field it was typed for;
  * nothing uses the clipboard, so typed text is never copied off its field.

Later phases relax a rule only for the module that owns the capability (for example network
APIs in :feature:browser in Phase 5) and record the change in TEST_PLAN.md.

build-logic/ is not scanned: it holds Gradle plugins that run on the build machine (the
checked model download, ADR-020), and none of its code is packaged into the app.

Usage: python3 -I scripts/audit_sources.py <project root>
"""

import pathlib
import re
import sys

TRACKING = "core/tracking/"

# Code that holds typed text (ADR-015).
TYPED_TEXT = (
    "feature/keyboard/",
    "core/engine/src/main/kotlin/eyeaccess/core/engine/keyboard/",
    "app/src/main/java/eyeaccess/app/textentry/",
)

FILE_ACCESS = (
    r"\bjava\.io\.File\b|\bjava\.nio\.file\b|\bFile(Output|Input)Stream\b|\bopenFileOutput\b"
    r"|\bRandomAccessFile\b|\.outputStream\(|\.writeBytes\(|\.writeText\(|\bgetExternalFilesDir\b|\bcacheDir\b|\bfilesDir\b"
)

# (pattern, reason, module prefixes where the pattern is allowed)
RULES = [
    (re.compile(r"\bandroid\.util\.Log\b|(?<![\w.])Log\.(v|d|i|w|e|wtf)\("), "Android logging (no logging facade exists yet)", ()),
    (re.compile(r"(?<![\w.])println\(|\bSystem\.(out|err)\b|\.printStackTrace\("), "printing to standard output or error", ()),
    (re.compile(r"\baddJavascriptInterface\b"), "JavaScript bridge (never allowed)", ()),
    (re.compile(r"\bBitmap\b[\s\S]{0,40}\.compress\(|\bcompress\(\s*Bitmap\.CompressFormat|\bYuvImage\b"), "image encoding (frames are never saved)", ()),
    (re.compile(r"\bjava\.net\.|\bHttpURLConnection\b|\bokhttp3?\b|\bio\.ktor\b|\bSocket\b"), "network API (no network access before Phase 5)", ()),
    (re.compile(r"\bWebView\b"), "WebView (only :feature:browser, from Phase 5)", ()),
    (re.compile(r"\bMediaStore\b"), "shared media storage (never allowed)", ()),
    (re.compile(r"\bClipboardManager\b|\bLocalClipboard(Manager)?\b|\bsetPrimaryClip\b"), "clipboard (typed text is never copied off its field)", ()),
    (
        re.compile(
            r"\bandroidx\.camera\.|\bcom\.google\.mediapipe\.|\bImageProxy\b|\bMPImage\b|\bBitmapImageBuilder\b"
            r"|\bandroid\.graphics\.Bitmap\b|\bandroid\.media\.Image(Reader)?\b|\bandroid\.hardware\.camera2\b"
        ),
        "camera, MediaPipe or image data outside :core:tracking (rule R-1)",
        (TRACKING,),
    ),
]

# Rules for :core:tracking only: frames must never reach storage.
TRACKING_RULES = [
    (re.compile(FILE_ACCESS), "file access in :core:tracking (frames never reach storage)"),
]

# Rules for the code that holds typed text: it must not outlive its field (ADR-015).
TYPED_TEXT_RULES = [
    (
        re.compile(r"\brememberSaveable\b|\bSavedStateHandle\b|\bonSaveInstanceState\b|\bandroid\.os\.Bundle\b"),
        "saved instance state where typed text is held (it would outlive the field)",
    ),
    (
        re.compile(r"\bDataStore\b|\bdataStore\b|\bSharedPreferences\b|\bgetSharedPreferences\b|\bandroidx\.room\b|\bSQLite\w*"),
        "persistent storage where typed text is held",
    ),
    (re.compile(FILE_ACCESS), "file access where typed text is held"),
]


def escape_data(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def escape_property(text):
    return escape_data(text).replace(":", "%3A").replace(",", "%2C")


def production_sources(root):
    files = []
    for path in root.rglob("*.kt"):
        relative = path.relative_to(root).as_posix()
        if "/src/main/" not in "/" + relative or "/build/" in "/" + relative or relative.startswith("build-logic/"):
            continue
        files.append(path)
    return sorted(files)


def main():
    root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
    files = production_sources(root)
    if not files:
        print("::error title=TP-PRIV-05 source audit::" + escape_data(f"No Kotlin sources found under {root}"))
        return 1
    findings = []
    tracking_files = 0
    typed_text_files = 0
    for path in files:
        relative = path.relative_to(root).as_posix()
        in_tracking = relative.startswith(TRACKING)
        tracking_files += in_tracking
        rules = [(pattern, reason) for pattern, reason, allowed in RULES if not any(relative.startswith(a) for a in allowed)]
        if in_tracking:
            rules += TRACKING_RULES
        if relative.startswith(TYPED_TEXT):
            typed_text_files += 1
            rules += TYPED_TEXT_RULES
        lines = path.read_text(encoding="utf-8").splitlines()
        for number, line in enumerate(lines, start=1):
            stripped = line.strip()
            if stripped.startswith("*") or stripped.startswith("/*"):
                continue  # documentation comment
            code = line.split("//", 1)[0]
            for pattern, reason in rules:
                if pattern.search(code):
                    findings.append((relative, number, reason, stripped))
    for relative, number, reason, text in findings:
        print(f"::error file={escape_property('eyeaccess/' + relative)},line={number},title=TP-PRIV-05 {escape_property(reason)}::{escape_data(text)}")
    if findings:
        return 1
    if tracking_files == 0:
        print("::error title=TP-PRIV-05 source audit::" + escape_data("No :core:tracking sources found; the Phase 2 rules checked nothing"))
        return 1
    if typed_text_files == 0:
        print("::error title=TP-PRIV-05 source audit::" + escape_data("No typed-text sources found; the Phase 4 rules checked nothing"))
        return 1
    print(
        "::notice title=TP-PRIV-05 source audit passed::"
        + escape_data(
            f"{len(files)} production Kotlin files checked ({tracking_files} in :core:tracking, {typed_text_files} holding "
            "typed text). No logging, printing, network, WebView, JavaScript-bridge, image-encoding, shared-media or "
            "clipboard calls; camera, MediaPipe and image data only in :core:tracking, which has no file access; no "
            "saved state, storage or file access where typed text is held."
        )
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
