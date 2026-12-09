#!/usr/bin/env python3
"""TEST_PLAN TP-PRIV-05 (code-search rules), Phase 2.

Scans the production Kotlin sources (src/main of every app module) for calls that could log,
print, store or send user content, or expose the app to web content.

Phase 1 rules, everywhere: no logging (there is no logging facade yet), printing, network,
WebView, JavaScript-bridge or image-encoding calls.

Phase 2 rules (rule R-1, ARCHITECTURE §3.2):
  * camera, MediaPipe and image-data APIs appear only in :core:tracking, so frames cannot
    leave that module;
  * :core:tracking has no file access at all, so frames cannot reach storage;
  * nothing writes to shared media storage (MediaStore).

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

# (pattern, reason, module prefixes where the pattern is allowed)
RULES = [
    (re.compile(r"\bandroid\.util\.Log\b|(?<![\w.])Log\.(v|d|i|w|e|wtf)\("), "Android logging (no logging facade exists yet)", ()),
    (re.compile(r"(?<![\w.])println\(|\bSystem\.(out|err)\b|\.printStackTrace\("), "printing to standard output or error", ()),
    (re.compile(r"\baddJavascriptInterface\b"), "JavaScript bridge (never allowed)", ()),
    (re.compile(r"\bBitmap\b[\s\S]{0,40}\.compress\(|\bcompress\(\s*Bitmap\.CompressFormat|\bYuvImage\b"), "image encoding (frames are never saved)", ()),
    (re.compile(r"\bjava\.net\.|\bHttpURLConnection\b|\bokhttp3?\b|\bio\.ktor\b|\bSocket\b"), "network API (no network access before Phase 5)", ()),
    (re.compile(r"\bWebView\b"), "WebView (only :feature:browser, from Phase 5)", ()),
    (re.compile(r"\bMediaStore\b"), "shared media storage (never allowed)", ()),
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
    (
        re.compile(
            r"\bjava\.io\.File\b|\bjava\.nio\.file\b|\bFile(Output|Input)Stream\b|\bopenFileOutput\b"
            r"|\bRandomAccessFile\b|\.outputStream\(|\.writeBytes\(|\.writeText\(|\bgetExternalFilesDir\b|\bcacheDir\b|\bfilesDir\b"
        ),
        "file access in :core:tracking (frames never reach storage)",
    ),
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
    for path in files:
        relative = path.relative_to(root).as_posix()
        in_tracking = relative.startswith(TRACKING)
        tracking_files += in_tracking
        rules = [(pattern, reason) for pattern, reason, allowed in RULES if not any(relative.startswith(a) for a in allowed)]
        if in_tracking:
            rules += TRACKING_RULES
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
    print(
        "::notice title=TP-PRIV-05 source audit passed::"
        + escape_data(
            f"{len(files)} production Kotlin files checked ({tracking_files} in :core:tracking). No logging, printing, "
            "network, WebView, JavaScript-bridge, image-encoding or shared-media calls; camera, MediaPipe and image "
            "data only in :core:tracking, which has no file access."
        )
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
