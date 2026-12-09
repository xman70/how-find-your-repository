#!/usr/bin/env python3
"""TEST_PLAN TP-PRIV-05 (code-search rules), Phase 1 subset.

Scans the production Kotlin sources (src/main of every module) for calls that could log,
print or send user content, or expose the app to web content. Phase 1 has no logging
facade, no network code and no WebView, so none of these may appear anywhere yet. Later
phases relax a rule only for the module that owns the capability (for example network
APIs in :feature:browser in Phase 5) and record the change in TEST_PLAN.md.

Usage: python3 -I scripts/audit_sources.py <project root>
"""

import pathlib
import re
import sys

RULES = [
    (re.compile(r"\bandroid\.util\.Log\b|(?<![\w.])Log\.(v|d|i|w|e|wtf)\("), "Android logging (no logging facade exists yet)"),
    (re.compile(r"(?<![\w.])println\(|\bSystem\.(out|err)\b|\.printStackTrace\("), "printing to standard output or error"),
    (re.compile(r"\baddJavascriptInterface\b"), "JavaScript bridge (never allowed)"),
    (re.compile(r"\bBitmap\b[\s\S]{0,40}\.compress\(|\bcompress\(\s*Bitmap\.CompressFormat"), "image encoding (frames are never saved)"),
    (re.compile(r"\bjava\.net\.|\bHttpURLConnection\b|\bokhttp3?\b|\bio\.ktor\b"), "network API (no network access in Phase 1)"),
    (re.compile(r"\bWebView\b"), "WebView (only :feature:browser, from Phase 5)"),
]


def escape_data(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def escape_property(text):
    return escape_data(text).replace(":", "%3A").replace(",", "%2C")


def main():
    root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
    files = sorted(p for p in root.rglob("*.kt") if "src/main" in p.as_posix() and "/build/" not in p.as_posix())
    if not files:
        print("::error title=TP-PRIV-05 source audit::" + escape_data(f"No Kotlin sources found under {root}"))
        return 1
    findings = []
    for path in files:
        lines = path.read_text(encoding="utf-8").splitlines()
        for number, line in enumerate(lines, start=1):
            stripped = line.strip()
            if stripped.startswith("*") or stripped.startswith("/*"):
                continue  # documentation comment
            code = line.split("//", 1)[0]
            for pattern, reason in RULES:
                if pattern.search(code):
                    findings.append((path.relative_to(root), number, reason, line.strip()))
    for relative, number, reason, text in findings:
        print(f"::error file={escape_property('eyeaccess/' + relative.as_posix())},line={number},title=TP-PRIV-05 {escape_property(reason)}::{escape_data(text)}")
    if findings:
        return 1
    print("::notice title=TP-PRIV-05 source audit passed::" + escape_data(f"{len(files)} production Kotlin files checked; no logging, printing, network, WebView, JavaScript-bridge or image-encoding calls."))
    return 0


if __name__ == "__main__":
    sys.exit(main())
