#!/usr/bin/env python3
"""TEST_PLAN TP-PRIV-05 (code-search rules), Phase 7.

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

Phase 5 rules (ARCHITECTURE §11, the browser):
  * WebView appears only in :feature:browser (rule R-2). Network APIs stay banned everywhere,
    the browser included: web pages load only through WebView;
  * nowhere: a proceed() call (certificate errors are never bypassed), WebView remote debugging,
    mixed content, file or content access from pages, pop-up windows, geolocation, Safe
    Browsing reports, or a message channel between pages and app code (TP-SEC-03);
  * :feature:browser starts no other app, no download and no window for a page (TP-SEC-02,
    TP-SEC-09);
  * :feature:browser holds typed text (addresses, page fields), so the typed-text rules apply
    to it too;
  * :feature:browser may name android.graphics.Bitmap only for the favicon parameter of
    WebViewClient.onPageStarted, which the browser's own method signature requires and ignores.

Phase 6 rules (ADR-041, speech):
  * Android's text-to-speech API appears only in the app's speech output, so spoken text has one
    way out of EyeAccess, the speech engine the user chose;
  * nothing writes speech to a file (synthesizeToFile), and nothing uses speech recognition
    (EyeAccess has no microphone access);
  * the speech output, the engine's speech package and the Speak button receive typed text, so
    the typed-text rules apply to them too.

Phase 7 rules (ADR-044, ADR-046, the system pointer spike):
  * the production sources include the app's `spike` source set and every other non-test source
    set, not only src/main;
  * nowhere: screen capture (MediaProjection, takeScreenshot, the screenshot global action);
  * :spike:pointer reads nothing of other apps: no window content (rootInActiveWindow, nodes,
    windows, focus, an event's source), no accessibility event beyond the empty override the
    service class requires, no key-event filtering, and no change of its configuration at run
    time (setServiceInfo), so it keeps the gestures-only capability its manifest declares;
  * :spike:pointer stores nothing but the user's consent: SharedPreferences only in
    PointerConsent.kt, and no DataStore, database or file access.

Later phases relax a rule only for the module that owns the capability and record the change
in TEST_PLAN.md.

build-logic/ is not scanned: it holds Gradle plugins that run on the build machine (the
checked model download, ADR-020), and none of its code is packaged into the app.

Usage: python3 -I scripts/audit_sources.py <project root>
"""

import pathlib
import re
import sys

TRACKING = "core/tracking/"
BROWSER = "feature/browser/"
SPEECH = "app/src/main/java/eyeaccess/app/speech/"
POINTER = "spike/pointer/"
POINTER_CONSENT = "spike/pointer/src/main/java/eyeaccess/spike/pointer/PointerConsent.kt"
# Source sets that are packaged into an app or library; test source sets are not scanned.
PRODUCTION_SOURCE_SETS = ("/src/main/", "/src/debug/", "/src/release/", "/src/spike/")

# Code that holds typed text (ADR-015).
TYPED_TEXT = (
    "feature/keyboard/",
    "core/engine/src/main/kotlin/eyeaccess/core/engine/keyboard/",
    "app/src/main/java/eyeaccess/app/textentry/",
    BROWSER,
    SPEECH,
    "core/engine/src/main/kotlin/eyeaccess/core/engine/speech/",
    "core/ui/src/main/java/eyeaccess/core/ui/components/SpeakButton.kt",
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
    (
        re.compile(
            r"\baddWebMessageListener\b|\baddDocumentStartJavaScript\b|\bcreateWebMessageChannel\b|\bpostWebMessage\b"
            r"|\bWebMessagePort(Compat)?\b|\bJavaScriptReplyProxy\b"
        ),
        "message channel between web pages and app code (pages never reach app code, TP-SEC-03)",
        (),
    ),
    (re.compile(r"\bBitmap\b[\s\S]{0,40}\.compress\(|\bcompress\(\s*Bitmap\.CompressFormat|\bYuvImage\b"), "image encoding (frames are never saved)", ()),
    (
        re.compile(r"\bjava\.net\.|\bHttpURLConnection\b|\bokhttp3?\b|\bio\.ktor\b|\bSocket\b"),
        "network API (web pages load only through WebView in :feature:browser)",
        (),
    ),
    (re.compile(r"\bWebView\b"), "WebView outside :feature:browser (rule R-2)", (BROWSER,)),
    (re.compile(r"\bproceed\("), "proceed() call (certificate and other web errors are never bypassed)", ()),
    (re.compile(r"\bsetWebContentsDebuggingEnabled\b"), "WebView remote debugging (pages could be inspected over USB)", ()),
    (re.compile(r"\bMIXED_CONTENT_(ALWAYS_ALLOW|COMPATIBILITY_MODE)\b"), "mixed content allowed (HTTPS pages must not load HTTP parts)", ()),
    (
        re.compile(
            r"\ballow(File|Content)Access\s*=\s*true\b|\bsetAllow(File|Content)Access\(\s*true\b"
            r"|\bAllow(FileAccessFromFileURLs|UniversalAccessFromFileURLs)\b|\ballow(FileAccessFromFileURLs|UniversalAccessFromFileURLs)\b"
        ),
        "file or content access from web pages",
        (),
    ),
    (
        re.compile(r"\bsetSupportMultipleWindows\(\s*true\b|\bjavaScriptCanOpenWindowsAutomatically\s*=\s*true\b|\bsetJavaScriptCanOpenWindowsAutomatically\(\s*true\b"),
        "pop-up windows from web pages",
        (),
    ),
    (re.compile(r"\bsetGeolocationEnabled\(\s*true\b"), "geolocation for web pages", ()),
    (re.compile(r"\b(backToSafety|showInterstitial|proceed)\(\s*true\b"), "Safe Browsing report sent to Google", ()),
    (re.compile(r"\bMediaStore\b"), "shared media storage (never allowed)", ()),
    (
        re.compile(r"\bMediaProjection\w*\b|\btakeScreenshot\b|\bGLOBAL_ACTION_TAKE_SCREENSHOT\b"),
        "screen capture (never allowed, ADR-044)",
        (),
    ),
    (re.compile(r"\bandroid\.speech\.tts\b|\bTextToSpeech\b"), "text-to-speech outside the app's speech output (ADR-041)", (SPEECH,)),
    (re.compile(r"\bsynthesizeToFile\b"), "speech written to a file (spoken text is never stored, ADR-041)", ()),
    (re.compile(r"\bSpeechRecognizer\b|\bRecognizerIntent\b"), "speech recognition (EyeAccess has no microphone access)", ()),
    (re.compile(r"\bClipboardManager\b|\bLocalClipboard(Manager)?\b|\bsetPrimaryClip\b"), "clipboard (typed text is never copied off its field)", ()),
    (
        re.compile(
            r"\bandroidx\.camera\.|\bcom\.google\.mediapipe\.|\bImageProxy\b|\bMPImage\b|\bBitmapImageBuilder\b"
            r"|\bandroid\.media\.Image(Reader)?\b|\bandroid\.hardware\.camera2\b"
        ),
        "camera, MediaPipe or image data outside :core:tracking (rule R-1)",
        (TRACKING,),
    ),
    # The browser must import Bitmap for one thing only: the favicon parameter of
    # WebViewClient.onPageStarted, which it ignores. BROWSER_RULES allow nothing else.
    (re.compile(r"\bandroid\.graphics\.Bitmap\b"), "camera, MediaPipe or image data outside :core:tracking (rule R-1)", (TRACKING, BROWSER)),
]

# Rules for :feature:browser only: a Bitmap may appear in the import and as the ignored favicon
# parameter of onPageStarted, nowhere else (no page images are read, kept or sent).
BROWSER_BITMAP = re.compile(r"\bBitmap\b")
BROWSER_BITMAP_ALLOWED = re.compile(r"^\s*import android\.graphics\.Bitmap\s*$|\bfavicon: Bitmap\?\)")

# Rules for :feature:browser only: a page can never make EyeAccess open another app, download a
# file or open a window (TP-SEC-02, TP-SEC-09).
BROWSER_RULES = [
    (re.compile(r"\bstartActivit(y|ies|yForResult)\(|\bIntent\.parseUri\b|\bPendingIntent\b"), "another app opened from the browser (TP-SEC-02)"),
    (re.compile(r"\bDownloadManager\b"), "a download started by the browser (downloads are refused, TP-SEC-09)"),
    (re.compile(r"\bonCreateWindow\b"), "a new window for a page (pop-ups are never opened, TP-SEC-09)"),
]

# Rules for :spike:pointer only (ADR-044 e, ADR-046): it moves a pointer and acts through gestures
# and global actions, and reads nothing of other apps' windows or of what the user types.
POINTER_RULES = [
    (
        re.compile(
            r"\brootInActiveWindow\b|\bgetRootInActiveWindow\b|\bAccessibilityNodeInfo\w*\b|\bAccessibilityWindowInfo\b"
            r"|\bgetWindows\(|\bwindows\b|\bfindFocus\(|\bgetSource\(|\.source\b|\bfindAccessibilityNodeInfos\w*\b"
        ),
        "window content read by the system pointer (it reads nothing of other apps, ADR-044 e)",
    ),
    (re.compile(r"\bonKeyEvent\b|\bKeyEvent\b"), "key events seen by the system pointer (it never sees what is typed)"),
    (re.compile(r"\bsetServiceInfo\b|\bserviceInfo\s*="), "the system pointer's configuration changed at run time (gestures only, ADR-046)"),
    (
        re.compile(r"\bDataStore\b|\bdataStore\b|\bandroidx\.room\b|\bSQLite\w*"),
        "persistent storage in the system pointer (it keeps only the consent, in PointerConsent.kt)",
    ),
]
# The pointer names AccessibilityEvent only where the service class must: the import and the
# empty override of onAccessibilityEvent. Android sends it no events (its configuration asks for none).
POINTER_EVENT = re.compile(r"\bAccessibilityEvent\b")
POINTER_EVENT_ALLOWED = re.compile(
    r"^\s*import android\.view\.accessibility\.AccessibilityEvent\s*$|^\s*override fun onAccessibilityEvent\(event: AccessibilityEvent\?\) = Unit\s*$"
)
# SharedPreferences only for the consent.
POINTER_PREFERENCES = re.compile(r"\bSharedPreferences\b|\bgetSharedPreferences\b")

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
        if not any(part in "/" + relative for part in PRODUCTION_SOURCE_SETS):
            continue
        if "/build/" in "/" + relative or relative.startswith("build-logic/"):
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
    browser_files = 0
    speech_files = 0
    pointer_files = 0
    for path in files:
        relative = path.relative_to(root).as_posix()
        in_tracking = relative.startswith(TRACKING)
        tracking_files += in_tracking
        browser_files += relative.startswith(BROWSER)
        speech_files += relative.startswith(SPEECH)
        rules = [(pattern, reason) for pattern, reason, allowed in RULES if not any(relative.startswith(a) for a in allowed)]
        if in_tracking:
            rules += TRACKING_RULES
        if relative.startswith(BROWSER):
            rules += BROWSER_RULES
        in_pointer = relative.startswith(POINTER)
        pointer_files += in_pointer
        if in_pointer:
            rules += POINTER_RULES
            if relative != POINTER_CONSENT:
                rules += [(POINTER_PREFERENCES, "SharedPreferences in the system pointer outside PointerConsent.kt (it keeps only the consent)")]
            if relative.startswith(POINTER + "src/main/"):
                rules += [(re.compile(FILE_ACCESS), "file access in the system pointer (it keeps only the consent)")]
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
            if in_pointer and POINTER_EVENT.search(code) and not POINTER_EVENT_ALLOWED.search(code):
                findings.append((relative, number, "accessibility events used by the system pointer (it asks for none, ADR-046)", stripped))
            if relative.startswith(BROWSER) and BROWSER_BITMAP.search(code) and not BROWSER_BITMAP_ALLOWED.search(code):
                findings.append((relative, number, "image data in :feature:browser (only the ignored onPageStarted favicon is allowed)", stripped))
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
    if browser_files == 0:
        print("::error title=TP-PRIV-05 source audit::" + escape_data("No :feature:browser sources found; the Phase 5 rules checked nothing"))
        return 1
    if speech_files == 0:
        print("::error title=TP-PRIV-05 source audit::" + escape_data("No speech-output sources found; the Phase 6 rules checked nothing"))
        return 1
    if pointer_files == 0:
        print("::error title=TP-PRIV-05 source audit::" + escape_data("No :spike:pointer sources found; the Phase 7 pointer rules checked nothing"))
        return 1
    print(
        "::notice title=TP-PRIV-05 source audit passed::"
        + escape_data(
            f"{len(files)} production Kotlin files checked ({tracking_files} in :core:tracking, {browser_files} in "
            f":feature:browser, {speech_files} in the speech output, {pointer_files} in :spike:pointer, {typed_text_files} holding typed text). "
            "No logging, printing, network, JavaScript-bridge, "
            "message-channel, image-encoding, shared-media, screen-capture or clipboard calls; WebView only in :feature:browser, with no "
            "proceed() call, remote debugging, mixed content, file access, pop-ups, geolocation or Safe Browsing reports, "
            "and no other app, download or window opened from it; camera, "
            "MediaPipe and image data only in :core:tracking, which has no file access; text-to-speech only in the "
            "speech output, with no speech file and no speech recognition; no saved state, storage or file "
            "access where typed text is held; the system pointer reads no window content, events or keys, keeps its "
            "gestures-only configuration and stores only the consent."
        )
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
