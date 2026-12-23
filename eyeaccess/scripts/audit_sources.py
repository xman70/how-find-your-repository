#!/usr/bin/env python3
"""TEST_PLAN TP-PRIV-05 (code-search rules), Phase 8.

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

Phase 7 rules (ADR-047, the keyboard spike):
  * :spike:keyboard holds typed text, so the typed-text rules apply to it. Its explanation screen
    may name android.os.Bundle only in the import and the onCreate signature that a platform
    Activity requires; nothing else there names Bundle;
  * it reads nothing from a field but inputType and imeOptions: EditorInfo appears only in the
    import and the onStartInputView signature, every use of that parameter reads one of those two
    values or passes it to the framework's own method, and nothing calls the service's own copy
    (currentInputEditorInfo) or overrides onStartInput;
  * it never reads a field's text, selection or cursor (no InputConnection getters, snapshots,
    extracted text, cursor updates or completions), never learns which app it types into (no
    input binding, package or field names), sends typed words to no spell checker and adds
    none to the user dictionary, and keeps nothing in its saved-state registry.

Phase 7 rules (ADR-045, the camera probe, a test fixture never published):
  * :spike:cameraprobe may use the platform camera (camera2) and ImageReader, as :core:tracking
    may, but not CameraX or MediaPipe, and it reads no image: no planes, buffers or bitmaps;
  * it has no file access and no storage, starts no activity and no foreground service, and its
    accessibility service and input method read nothing: no window content, accessibility events
    beyond the empty override, key events, gestures, input connection or field attributes.

Phase 8 rules (ADR-048, Content Capture):
  * the app's only activity turns Android's Content Capture off and keeps its picture out of the
    recent-apps view: the calls must be there (REQUIRED_CALLS), and nothing turns either back on.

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
KEYBOARD = "spike/keyboard/"
CAMERA_PROBE = "spike/cameraprobe/"
KEYBOARD_INTRO = "spike/keyboard/src/main/java/eyeaccess/spike/keyboard/KeyboardIntroActivity.kt"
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
    KEYBOARD,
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
    (
        re.compile(r"\bsetContentCaptureEnabled\(\s*true\b|\bsetRecentsScreenshotEnabled\(\s*true\b"),
        "Content Capture or the recent-apps picture turned back on (ADR-033, ADR-048)",
        (),
    ),
    (re.compile(r"\bandroid\.speech\.tts\b|\bTextToSpeech\b"), "text-to-speech outside the app's speech output (ADR-041)", (SPEECH,)),
    (re.compile(r"\bsynthesizeToFile\b"), "speech written to a file (spoken text is never stored, ADR-041)", ()),
    (re.compile(r"\bSpeechRecognizer\b|\bRecognizerIntent\b"), "speech recognition (EyeAccess has no microphone access)", ()),
    (re.compile(r"\bClipboardManager\b|\bLocalClipboard(Manager)?\b|\bsetPrimaryClip\b"), "clipboard (typed text is never copied off its field)", ()),
    (
        re.compile(r"\bandroidx\.camera\.|\bcom\.google\.mediapipe\.|\bImageProxy\b|\bMPImage\b|\bBitmapImageBuilder\b"),
        "camera, MediaPipe or image data outside :core:tracking (rule R-1)",
        (TRACKING,),
    ),
    # The platform camera also in the Phase 7 camera probe, a test fixture (ADR-045), whose own
    # rules below forbid reading any image.
    (
        re.compile(r"\bandroid\.media\.Image(Reader)?\b|\bandroid\.hardware\.camera2\b"),
        "camera, MediaPipe or image data outside :core:tracking (rule R-1)",
        (TRACKING, CAMERA_PROBE),
    ),
    # The browser must import Bitmap for one thing only: the favicon parameter of
    # WebViewClient.onPageStarted, which it ignores. BROWSER_RULES allow nothing else.
    (re.compile(r"\bandroid\.graphics\.Bitmap\b"), "camera, MediaPipe or image data outside :core:tracking (rule R-1)", (TRACKING, BROWSER)),
]

# Calls that must be in a file: (file, pattern, what it does). A rule above cannot notice that a
# protection was removed; this list does.
MAIN_ACTIVITY = "app/src/main/java/eyeaccess/app/MainActivity.kt"
REQUIRED_CALLS = [
    (MAIN_ACTIVITY, re.compile(r"\?\.setContentCaptureEnabled\(false\)"), "Content Capture turned off for the app's activity (ADR-048)"),
    (MAIN_ACTIVITY, re.compile(r"^\s*turnOffContentCapture\(\)\s*$", re.MULTILINE), "Content Capture turned off when the activity is created (ADR-048)"),
    (MAIN_ACTIVITY, re.compile(r"\bsetRecentsScreenshotEnabled\(false\)"), "no picture of the app in the recent-apps view (ADR-033)"),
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
        re.compile(r"\brememberSaveable\b|\bSavedStateHandle\b|\bonSaveInstanceState\b"),
        "saved instance state where typed text is held (it would outlive the field)",
    ),
    (
        re.compile(r"\bDataStore\b|\bdataStore\b|\bSharedPreferences\b|\bgetSharedPreferences\b|\bandroidx\.room\b|\bSQLite\w*"),
        "persistent storage where typed text is held",
    ),
    (re.compile(FILE_ACCESS), "file access where typed text is held"),
]
# Everywhere typed text is held except :spike:keyboard, which has its own Bundle rule below.
TYPED_TEXT_BUNDLE = (re.compile(r"\bandroid\.os\.Bundle\b"), "saved instance state where typed text is held (it would outlive the field)")

# Rules for :spike:keyboard only (ADR-047): the keyboard reads nothing from a field but its
# inputType and imeOptions, and learns nothing.
KEYBOARD_RULES = [
    (
        re.compile(
            r"\bgetTextBeforeCursor\b|\bgetTextAfterCursor\b|\bgetSelectedText\b|\bgetExtractedText\b|\bgetSurroundingText\b"
            r"|\bExtractedText\w*\b|\bSurroundingText\b|\btakeSnapshot\b|\bTextSnapshot\b|\brequestCursorUpdates\b|\bgetCursorCapsMode\b"
        ),
        "a field's text, selection or cursor read by the keyboard spike (it reads only inputType and imeOptions, ADR-047)",
    ),
    (
        re.compile(
            r"\bonUpdateSelection\b|\bonUpdateCursor\w*\b|\bCursorAnchorInfo\b|\bonUpdateExtract\w*\b|\bonCreateExtractTextView\b"
            r"|\bsetExtractView\b|\bonExtracted\w*\b|\bonDisplayCompletions\b|\bCompletionInfo\b"
        ),
        "field content or cursor updates received by the keyboard spike (ADR-047)",
    ),
    (
        re.compile(
            r"\bhintText\b|\binitialSel\w*\b|\binitialCapsMode\b|\bprivateImeOptions\b|\bactionLabel\b|\bactionId\b|\bfieldId\b"
            r"|\bfieldName\b|\bpackageName\b|\bextras\b|\bgetExtras\b|\bhintLocales\b|\bcontentMimeTypes\b|\bgetInitial\w*\b"
            r"|\binitialSurroundingText\b|\.label\b|\bcurrentInputEditorInfo\b|\bgetCurrentInputEditorInfo\b|\bonStartInput\b"
        ),
        "a field attribute other than inputType and imeOptions read by the keyboard spike (ADR-047)",
    ),
    (
        re.compile(r"\bInputBinding\b|\bcurrentInputBinding\b|\bgetCurrentInputBinding\b|\bperformPrivateCommand\b"),
        "the app being typed into identified or addressed by the keyboard spike (ADR-047)",
    ),
    (
        re.compile(r"\bUserDictionary\b|\bSpellChecker\w*\b|\bTextServicesManager\b|\bSuggestionsInfo\b"),
        "typed words learned or sent to a spell checker by the keyboard spike (it learns nothing, ADR-047)",
    ),
    (
        re.compile(r"\bperformSave\(|\bregisterSavedStateProvider\(|\bconsumeRestoredStateForKey\("),
        "state kept in the keyboard spike's saved-state registry (it keeps nothing, ADR-047)",
    ),
]
# The keyboard spike names EditorInfo only in the import and the onStartInputView signature, and
# uses that parameter only to read inputType and imeOptions or to hand it to the framework.
KEYBOARD_EDITOR_INFO = re.compile(r"\bEditorInfo\b")
KEYBOARD_EDITOR_INFO_ALLOWED = re.compile(
    r"^\s*import android\.view\.inputmethod\.EditorInfo\s*$|^\s*override fun onStartInputView\(editorInfo: EditorInfo\?, restarting: Boolean\) \{\s*$"
)
KEYBOARD_EDITOR_INFO_USE = re.compile(r"\beditorInfo\b(?!\??\.(inputType|imeOptions)\b)")
KEYBOARD_EDITOR_INFO_USE_ALLOWED = re.compile(
    r"^\s*override fun onStartInputView\(editorInfo: EditorInfo\?, restarting: Boolean\) \{\s*$|^\s*super\.onStartInputView\(editorInfo, restarting\)\s*$"
)
# Rules for :spike:cameraprobe only (ADR-045): it counts camera frames, closes each one unread,
# keeps nothing and reads nothing of the screen or of any field.
CAMERA_PROBE_RULES = [
    (
        re.compile(r"\bgetPlanes\(|\.planes\b|\bgetBuffer\(|\.buffer\b|\bByteBuffer\b|\bBitmap\b|\b[Hh]ardwareBuffer\b|\bacquireNextImage\b"),
        "image data read by the camera probe (it closes each frame unread, ADR-045)",
    ),
    (re.compile(FILE_ACCESS), "file access in the camera probe (it keeps nothing)"),
    (
        re.compile(r"\bDataStore\b|\bdataStore\b|\bSharedPreferences\b|\bgetSharedPreferences\b|\bandroidx\.room\b|\bSQLite\w*"),
        "persistent storage in the camera probe (it keeps nothing)",
    ),
    (
        re.compile(r"\bstartActivit(y|ies|yForResult)\(|\bstartForeground\w*\(|\bFOREGROUND_SERVICE\w*\b"),
        "an activity or a foreground service started by the camera probe (it must have no visible screen, ADR-045)",
    ),
    (
        re.compile(
            r"\brootInActiveWindow\b|\bgetRootInActiveWindow\b|\bAccessibilityNodeInfo\w*\b|\bAccessibilityWindowInfo\b"
            r"|\bgetWindows\(|\bwindows\b|\bfindFocus\(|\bgetSource\(|\.source\b|\bonKeyEvent\b|\bKeyEvent\b"
            r"|\bdispatchGesture\b|\bperformGlobalAction\b|\bsetServiceInfo\b|\bserviceInfo\s*="
        ),
        "screen content, keys or gestures used by the camera probe's accessibility service (ADR-045)",
    ),
    (
        re.compile(
            r"\bInputConnection\b|\bcurrentInputConnection\b|\bgetCurrentInputConnection\b|\bEditorInfo\b|\bcurrentInputEditorInfo\b"
            r"|\bcommitText\b|\bonStartInput\w*\b|\bsendKeyChar\b|\bsendDownUpKeyEvents\b"
        ),
        "a field read or typed into by the camera probe's input method (it has no keys, ADR-045)",
    ),
]

# Only the explanation screen names Bundle, in the import and the signature Activity requires.
KEYBOARD_BUNDLE = re.compile(r"\bBundle\b")
KEYBOARD_BUNDLE_ALLOWED = re.compile(
    r"^\s*import android\.os\.Bundle\s*$|^\s*override fun onCreate\(savedInstanceState: Bundle\?\) \{\s*$"
)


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
    keyboard_files = 0
    probe_files = 0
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
        in_keyboard = relative.startswith(KEYBOARD)
        keyboard_files += in_keyboard
        in_probe = relative.startswith(CAMERA_PROBE)
        probe_files += in_probe
        if in_probe:
            rules += CAMERA_PROBE_RULES
        if in_keyboard:
            rules += KEYBOARD_RULES
        if relative.startswith(TYPED_TEXT):
            typed_text_files += 1
            rules += TYPED_TEXT_RULES
            if not in_keyboard:
                rules += [TYPED_TEXT_BUNDLE]
        lines = path.read_text(encoding="utf-8").splitlines()
        for number, line in enumerate(lines, start=1):
            stripped = line.strip()
            if stripped.startswith("*") or stripped.startswith("/*"):
                continue  # documentation comment
            code = line.split("//", 1)[0]
            for pattern, reason in rules:
                if pattern.search(code):
                    findings.append((relative, number, reason, stripped))
            if (in_pointer or in_probe) and POINTER_EVENT.search(code) and not POINTER_EVENT_ALLOWED.search(code):
                owner = "the system pointer (it asks for none, ADR-046)" if in_pointer else "the camera probe (it asks for none, ADR-045)"
                findings.append((relative, number, "accessibility events used by " + owner, stripped))
            if in_keyboard and KEYBOARD_EDITOR_INFO.search(code) and not KEYBOARD_EDITOR_INFO_ALLOWED.search(code):
                findings.append((relative, number, "EditorInfo named by the keyboard spike outside onStartInputView (ADR-047)", stripped))
            if in_keyboard and KEYBOARD_EDITOR_INFO_USE.search(code) and not KEYBOARD_EDITOR_INFO_USE_ALLOWED.search(code):
                findings.append((relative, number, "the field's EditorInfo used for more than inputType and imeOptions (ADR-047)", stripped))
            if in_keyboard and KEYBOARD_BUNDLE.search(code) and not (relative == KEYBOARD_INTRO and KEYBOARD_BUNDLE_ALLOWED.search(code)):
                findings.append((relative, number, "saved instance state in the keyboard spike (only the explanation screen's onCreate signature may name Bundle)", stripped))
            if relative.startswith(BROWSER) and BROWSER_BITMAP.search(code) and not BROWSER_BITMAP_ALLOWED.search(code):
                findings.append((relative, number, "image data in :feature:browser (only the ignored onPageStarted favicon is allowed)", stripped))
    for relative, pattern, what in REQUIRED_CALLS:
        path = root / relative
        source = path.read_text(encoding="utf-8") if path.is_file() else ""
        if not pattern.search(source):
            findings.append((relative, 1, "a required protection is missing", what))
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
    if keyboard_files == 0:
        print("::error title=TP-PRIV-05 source audit::" + escape_data("No :spike:keyboard sources found; the Phase 7 keyboard rules checked nothing"))
        return 1
    if probe_files == 0:
        print("::error title=TP-PRIV-05 source audit::" + escape_data("No :spike:cameraprobe sources found; the Phase 7 probe rules checked nothing"))
        return 1
    print(
        "::notice title=TP-PRIV-05 source audit passed::"
        + escape_data(
            f"{len(files)} production Kotlin files checked ({tracking_files} in :core:tracking, {browser_files} in "
            f":feature:browser, {speech_files} in the speech output, {pointer_files} in :spike:pointer, {keyboard_files} in :spike:keyboard, {probe_files} in :spike:cameraprobe, "
            f"{typed_text_files} holding typed text). "
            "No logging, printing, network, JavaScript-bridge, "
            "message-channel, image-encoding, shared-media, screen-capture or clipboard calls; WebView only in :feature:browser, with no "
            "proceed() call, remote debugging, mixed content, file access, pop-ups, geolocation or Safe Browsing reports, "
            "and no other app, download or window opened from it; camera, "
            "MediaPipe and image data only in :core:tracking, which has no file access, and the platform camera "
            "also in the camera probe; text-to-speech only in the "
            "speech output, with no speech file and no speech recognition; no saved state, storage or file "
            "access where typed text is held; the system pointer reads no window content, events or keys, keeps its "
            "gestures-only configuration and stores only the consent; the keyboard spike reads only each field's inputType "
            "and imeOptions, never its text, selection, cursor or app, and learns and keeps nothing; the camera probe "
            "reads no image and nothing of the screen or of any field, keeps nothing and starts no screen; "
            "the activity turns Content Capture and its recent-apps picture off, and nothing turns them on."
        )
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
