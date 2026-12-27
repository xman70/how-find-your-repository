#!/usr/bin/env python3
"""TEST_PLAN TP-REL-02, TP-REL-03, TP-REL-05 and TP-REL-06: the release build itself, on a device.

The other instrumented tests run in the debug build. This script takes the App Bundle, which is
what Google Play would get, and lets bundletool make and install the APKs that Google Play would
make from it for this device. They are signed with a key made here and thrown away. Then it runs
the tests of :releasecheck, which operate the installed app from outside (ADR-049), and meanwhile
does the privacy review of TP-REL-05 on what the release build really does:

  TP-REL-03   with --portrait, a still portrait is the emulator's front camera: the app must find
              its face, run a calibration to its end without claiming that it works, and open a
              button with the head pointer, without a touch; without --portrait, the camera shows a
              pattern in which there is no face, and a calibration must end by saying so;
  TP-PRIV-03  after a camera session and after a calibration, no file of the app is an image or as
              big as a camera frame, and a saved calibration holds only numbers and names;
  TP-PRIV-04  (a) the app sends no packet while its browser is not used, counted by Android's own
              packet filter for the app's user ID; (b) with --network-audit, the browsing session
              of docs/DEVICE_TESTS.md D-8, with the addresses the app connects to and their names;
  TP-PRIV-06  typed text is in no file of the app and nowhere in the device's log.

These checks need root, which the emulators' Google APIs images give and a phone does not; on a
phone they are reported as not measured. An emulator holds test data only. The device's log is
kept for the report, since a failure cannot be explained without it.

Exit status: 0 when every test and check passed, 1 otherwise.

Usage, with an emulator that the script creates, starts and stops:
  python3 -I scripts/release_check.py --sdk "$ANDROID_HOME" --bundletool bundletool.jar \\
      --bundle app/build/outputs/bundle/release/app-release.aab \\
      --test-apk releasecheck/build/outputs/apk/androidTest/debug \\
      --label "API 36" --image "system-images;android-36;google_apis;x86_64" --out release-check
With a phone or an emulator that is already running (it deletes EyeAccess's data on it):
  ... --label "Phone" --serial <serial> --out release-check
"""

import argparse
import base64
import collections
import dataclasses
import datetime
import hashlib
import io
import ipaddress
import json
import os
import pathlib
import re
import secrets
import shlex
import shutil
import subprocess
import sys
import tarfile
import tempfile
import threading
import time
import traceback
import zipfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from android_device import (  # noqa: E402 (python3 -I needs the line above first)
    Device, Emulator, InfraError, LogRecorder, escape_data, escape_property, find_tool, log, run, single_apk, tail, wait_until,
)
from face_picture import make as make_portrait  # noqa: E402
from network_capture import read_names  # noqa: E402

TEST_PACKAGE = "eyeaccess.releasecheck.test"
RUNNER = f"{TEST_PACKAGE}/androidx.test.runner.AndroidJUnitRunner"
SCREENS = f"Android/data/{TEST_PACKAGE}/files/screens"

# Seconds.
TEST_CLASS_TIMEOUT = 1800
SOCKET_POLL = "0.3"
# A connection counts as new after clearing only if it was first seen this long afterwards.
CLEARING_GRACE = 5

# AndroidJUnitRunner's status codes for one test; 2 is used by the tests to report a measurement.
STARTED, PASSED, REPORT = 1, 0, 2
OUTCOMES = {0: "passed", -1: "error", -2: "failed", -3: "ignored", -4: "skipped"}
STATUS = re.compile(r"^INSTRUMENTATION_STATUS: ([^=]+)=(.*)$", re.DOTALL)

# The first bytes of image and video files, as in the app's own storage test (TP-PRIV-03).
SIGNATURES = {
    b"\xff\xd8\xff": "JPEG", b"\x89PNG": "PNG", b"GIF8": "GIF", b"BM": "BMP", b"II*\x00": "TIFF", b"MM\x00*": "TIFF",
}
# A raw frame of the size that the app analyses, about 640 x 480 (CameraFaceTracker), has at least one
# byte per pixel. The limit is a quarter of that, so that a reduced frame is found too.
SMALLEST_FRAME = 320 * 240
# Android's runtime keeps an image of the app's loaded classes among the app's files. It is bigger
# than a frame, and nothing of the app writes it.
RUNTIME_IMAGE = re.compile(r"data/data/[^/]+/cache/oat_primary/[^/]+/base\.art")
# Bytes. Android keeps tiny files of its own in the shared picture folders (.nomedia). No picture is
# that small.
SMALLEST_PICTURE = 64

# Where the app keeps the calibration, and what a text in it may look like: LINEAR, ROTATION_0, 0.8.0.
CALIBRATION_FILE = "calibration.json"
CALIBRATION_NAME = re.compile(r"[A-Za-z0-9_.-]{1,32}")

SILENCE = "TP-PRIV-04 (a) no network traffic without the browser"
LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

# Reasons in Android's record of why a process ended (ApplicationExitInfo) that mean a fault.
FAULTS = {"4": "crash", "5": "native crash", "6": "not responding", "7": "failed to start"}
EXIT = re.compile(r"(?:process=(\S+) )?\breason=(\d+) \(([^)]*)\)")

# A line of `logcat -v threadtime`: the process and the priority.
LOG_LINE = re.compile(r"^\d\d-\d\d \d\d:\d\d:\d\d\.\d+\s+(\d+)\s+\d+ ([VDIWEFS]) ")
LOG_LINES_SHOWN = 40
# MediaPipe's native code says why it cannot use the graphics processor; the app shows only that it did not.
GRAPHICS = re.compile(r"gl_context|gpu_|\bEGL|eglC|OpenGL", re.IGNORECASE)
GRAPHICS_LINES_SHOWN = 12
# Of a long screen, only the pictures of the first pages are printed.
PAGES_PRINTED = 3
# The pictures of the store listing (docs/store-listing), in the order in which Google Play shows them.
STORE_PICTURES = (
    "en-02-home", "en-14-keyboard", "en-19-browser-page", "en-10-control-methods",
    "el-02-home", "el-14-keyboard", "el-10-control-methods", "el-07-privacy",
)
STORE_PICTURE_LINE = 50_000


@dataclasses.dataclass
class Test:
    name: str
    outcome: str
    seconds: float
    trace: str = ""


@dataclasses.dataclass
class Check:
    """One check's result: ok is None when it could not be measured on this device."""
    name: str
    ok: object
    detail: str


class Instrumentation:
    """Reads the output of `am instrument -r` line by line."""

    def __init__(self, on_report):
        self.tests = []
        self.finished = False
        self.message = ""
        self.on_report = on_report
        self.fields = {}
        self.field = None
        self.result = {}
        self.started_at = None

    def line(self, text, now):
        if text.startswith("INSTRUMENTATION_STATUS: "):
            name, _, value = text[len("INSTRUMENTATION_STATUS: "):].partition("=")
            self.fields[name] = value
            self.field = (self.fields, name)
        elif text.startswith("INSTRUMENTATION_STATUS_CODE: "):
            self.status(int(text.rsplit(":", 1)[1]), now)
        elif text.startswith("INSTRUMENTATION_RESULT: "):
            name, _, value = text[len("INSTRUMENTATION_RESULT: "):].partition("=")
            self.result[name] = value
            self.field = (self.result, name)
        elif text.startswith("INSTRUMENTATION_CODE: "):
            # -1 is Activity.RESULT_OK: the runner reached its end.
            self.finished = text.rsplit(":", 1)[1].strip() == "-1"
            self.field = None
        elif text.startswith(("INSTRUMENTATION_FAILED", "INSTRUMENTATION_ABORTED")):
            self.message = text
            self.field = None
        elif self.field is not None:
            fields, name = self.field
            fields[name] += "\n" + text

    def status(self, code, now):
        fields, self.fields, self.field = self.fields, {}, None
        if code == REPORT:
            for name, value in fields.items():
                if name.startswith("eyeaccess."):
                    self.on_report(name[len("eyeaccess."):], json.loads(value), now)
        elif code == STARTED:
            self.started_at = now
        elif code in OUTCOMES:
            name = f"{fields.get('class', '?').rsplit('.', 1)[-1]}.{fields.get('test', '?')}"
            self.tests.append(Test(name, OUTCOMES[code], now - (self.started_at or now), fields.get("stack", "")))

    def problem(self):
        """Why the run as a whole did not work, or an empty text."""
        short = self.result.get("shortMsg", "")
        if self.message or short or not self.finished:
            return "; ".join(filter(None, [self.message, short, self.result.get("longMsg", ""), "" if self.finished else "the run did not finish"]))
        return ""


class SocketWatch:
    """Notes every internet socket of one user ID, by reading the kernel's tables a few times a second."""

    LINE = re.compile(r"^\s*\d+: ([0-9A-F]+):([0-9A-F]{4}) ([0-9A-F]+):([0-9A-F]{4}) \S+ \S+ \S+ \S+\s+(\d+)\s")

    def __init__(self, device, uid):
        self.uid = str(uid)
        self.sockets = {}
        script = (
            f"while true; do for t in tcp tcp6 udp udp6; do echo \"= $t\"; grep ' {uid} ' /proc/net/$t; done; sleep {SOCKET_POLL}; done"
        )
        self.process = subprocess.Popen(
            [str(device.adb_path), "-s", device.serial, "shell", script],
            stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, errors="replace",
        )
        self.reader = threading.Thread(target=self.read, daemon=True)
        self.reader.start()

    def read(self):
        table = "?"
        for line in self.process.stdout:
            if line.startswith("= "):
                table = line[2:].strip()
                continue
            match = self.LINE.match(line)
            if not match or match.group(5) != self.uid:
                continue
            _, local_port, remote, remote_port = match.group(1), int(match.group(2), 16), match.group(3), int(match.group(4), 16)
            if remote_port:
                key = (table[:3], local_port, address(remote), remote_port)
                self.sockets.setdefault(key, time.time())

    def stop(self):
        if self.process.poll() is None:
            self.process.terminate()
        self.reader.join(timeout=30)
        return dict(self.sockets)


def address(text):
    """The address in a /proc/net table: 32-bit words in the processor's own byte order."""
    raw = b"".join(bytes.fromhex(text[i:i + 8])[::-1] for i in range(0, len(text), 8))
    found = ipaddress.ip_address(raw)
    return str(getattr(found, "ipv4_mapped", None) or found)


def contents_of(apks):
    """{SHA-256: name} of every file inside these APKs."""
    contents = {}
    for apk in apks:
        with zipfile.ZipFile(apk) as archive:
            for entry in archive.infolist():
                if entry.file_size:
                    contents[hashlib.sha256(archive.read(entry)).digest()] = entry.filename
    return contents


def storage_findings(files, shipped):
    """
    What TP-PRIV-03 looks for in {name: content}: images, videos and blobs of a frame's size. A file
    with exactly the bytes of one inside the app ([shipped]) came with the app and not from the
    camera: MediaPipe unpacks its model into the app's cache.
    """
    findings = []
    for name, content in files.items():
        if RUNTIME_IMAGE.fullmatch(name) and content.startswith(b"art\n"):
            continue
        if hashlib.sha256(content).digest() in shipped:
            continue
        kind = next((label for start, label in SIGNATURES.items() if content.startswith(start)), None)
        if content[:4] == b"RIFF" and content[8:12] == b"WEBP":
            kind = "WebP"
        elif content[4:8] == b"ftyp":
            kind = "an ISO media file"
        if kind:
            findings.append(f"{name} is {kind}")
        elif len(content) >= SMALLEST_FRAME:
            findings.append(f"{name} has {len(content)} bytes, as many as a small camera frame")
    return findings


def stored_values(document):
    """([every number], [every text]) in a parsed JSON document. Names of fields do not count."""
    if isinstance(document, dict):
        document = list(document.values())
    if isinstance(document, list):
        parts = [stored_values(item) for item in document]
        return [number for numbers, _ in parts for number in numbers], [text for _, texts in parts for text in texts]
    if isinstance(document, str):
        return [], [document]
    return ([] if document is None or isinstance(document, bool) else [document]), []


def calibration_findings(files, saved):
    """
    (what is wrong with the stored calibration in {name: content}, what it is). A calibration may
    leave the numbers of its result and the names of the kinds they belong to, nothing else.
    """
    stored = [content for name, content in files.items() if name.endswith(f"/{CALIBRATION_FILE}")]
    if not stored:
        return ([f"no {CALIBRATION_FILE}, although a calibration was saved"] if saved else []), "no calibration is stored"
    numbers, texts = stored_values(json.loads(stored[0]))
    names = sorted(set(texts))
    odd = [f"{CALIBRATION_FILE} contains the text {text[:60]!r}" for text in names if not CALIBRATION_NAME.fullmatch(text)]
    if saved and not numbers:
        odd.append(f"{CALIBRATION_FILE} holds no calibration, although one was saved")
    return odd, f"{CALIBRATION_FILE} has {len(stored[0]):,} bytes: {len(numbers)} numbers and these names: {', '.join(names) or 'none'}"


def judge_permissions(app_id, permissions, api_level, target):
    """(whether the installed app has the permissions it should have, what to say about it)."""
    expected = {"android.permission.CAMERA", "android.permission.INTERNET", f"{app_id}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
    found, note = set(permissions), ""
    if api_level >= 37 > target and LOCAL_NETWORK in found:
        # Android 17 grants it to every app with INTERNET that targets an older version (ADR-004).
        found.remove(LOCAL_NETWORK)
        note = f"; Android itself adds {LOCAL_NETWORK}, because the app targets API {target}"
    return found == expected, (", ".join(sorted(found)) or "none found") + note


def graphics_log(everything, app_id):
    """The first lines in which the app's processes say something about OpenGL: why the GPU was not used."""
    processes = set(re.findall(rf"Start proc (\d+):{re.escape(app_id)}[/:]", everything))
    lines = []
    for line in everything.splitlines():
        match = LOG_LINE.match(line)
        if match and match.group(1) in processes and GRAPHICS.search(line):
            lines.append(line[:300])
    return lines[:GRAPHICS_LINES_SHOWN]


def app_log(everything, recent, app_id):
    """The last warnings and errors in [recent] from the processes of the app that [everything] names."""
    processes = set(re.findall(rf"Start proc (\d+):{re.escape(app_id)}[/:]", everything))
    lines = []
    for line in recent.splitlines():
        match = LOG_LINE.match(line)
        if match and match.group(1) in processes and match.group(2) in "WEF":
            lines.append(line[:240])
    return lines[-LOG_LINES_SHOWN:]


def forms(text):
    """The text as it can be in a file or a log."""
    return {"UTF-8": text.encode("utf-8"), "UTF-16LE": text.encode("utf-16-le"), "UTF-16BE": text.encode("utf-16-be")}


class ReleaseCheck:
    def __init__(self, args, device, emulator, work):
        self.args = args
        self.device = device
        self.emulator = emulator
        self.work = work
        self.out = args.out
        self.root = False
        self.app_id = None
        self.uid = None
        self.sdk = 0
        self.facts = {}
        self.tests = []
        self.checks = []
        self.reports = []
        self.recorder = None
        self.silence = None
        self.pictures_before = set()
        self.finished = False
        self.lost = False
        # With --camera-last, the only thing after the camera session is what it left behind.
        self.may_stop = False

    def attempt(self, name, action, *arguments):
        """Does one step. If it cannot be done, that is a failed check, and the next steps still run."""
        if self.lost:
            self.checks.append(Check(name, None, "not measured: the device had stopped answering"))
            return None
        try:
            return action(*arguments)
        except Exception as error:  # Whatever went wrong, what was measured is still reported.
            log(traceback.format_exc())
            if self.finished or self.answers():
                self.checks.append(Check(name, False, f"this step stopped: {type(error).__name__}: {tail(str(error), 12)}"))
            else:
                self.checks.append(Check(name, None, "not measured: the device stopped answering"))
            return None

    def answers(self):
        """Whether the device still answers. The first time it does not, its last words are shown."""
        if self.lost:
            return False
        try:
            state = self.device.adb("get-state", timeout=30, check=False, quiet=True).strip()
        except InfraError as error:
            state = str(error)
        if state.splitlines()[-1:] == ["device"]:
            return True
        self.lost = True
        detail = f"adb says: {tail(state, 1) or 'nothing'}"
        if self.emulator:
            code = self.emulator.process.poll()
            detail += "; the emulator still runs" if code is None else f"; the emulator has ended with {code}"
            log(f"The end of the emulator's log:\n{self.emulator.log_tail()}")
        if self.recorder:
            log("The end of the device's log:\n" + tail(self.recorder.content().decode("utf-8", "replace"), LOG_LINES_SHOWN))
        self.checks.append(Check("The device answered until the end", None if self.may_stop else False, detail))
        return False

    # Setting up

    def bundletool(self, *arguments, timeout=600):
        java = pathlib.Path(os.environ["JAVA_HOME"], "bin", "java") if "JAVA_HOME" in os.environ else "java"
        return run([java, "-jar", self.args.bundletool, *arguments], timeout=timeout)

    def prepare_device(self):
        names = {
            "Android": "ro.build.version.release", "API level": "ro.build.version.sdk", "full API level": "ro.build.version.sdk_full",
            "build": "ro.build.id", "security patch": "ro.build.version.security_patch", "build type": "ro.build.type",
            "model": "ro.product.model", "processor": "ro.product.cpu.abi",
        }
        self.facts = {name: value for name, value in ((name, self.device.prop(key)) for name, key in names.items()) if value}
        self.sdk = int(self.facts.get("API level", "0"))
        if self.emulator:
            self.device.adb("root", check=False)
            self.device.adb("wait-for-device", timeout=120)
            wait_until(lambda: self.device.shell("id -u", check=False, quiet=True).strip() == "0", 30)
        self.root = self.device.shell("id -u", check=False).strip() == "0"
        page_size = self.device.shell("getconf PAGE_SIZE", check=False).strip()
        self.facts["page size"] = page_size if page_size.isdigit() else "not reported"
        webview = re.search(r"Current WebView package \(name, version\): \((.*?)\)", self.device.shell("dumpsys webviewupdate", check=False))
        self.facts["WebView"] = webview.group(1) if webview else "not reported"
        if self.emulator:
            self.facts["front camera"] = "a still portrait" if self.args.portrait else "the emulator's own pattern"
            for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
                self.device.put_setting("global", key, "0")
            # A slow emulator's own "System UI isn't responding" question would cover the app. The
            # app's own faults are read from Android's records instead (see faults).
            self.device.put_setting("global", "hide_error_dialogs", "1")
            # A slow step must not end in the dark. HeadControlTest turns this off for a while, to see
            # that the app itself keeps the screen on (TP-INST-14).
            self.device.shell("svc power stayon true", check=False)
            self.tidy_status_bar()
        self.device.wake()

    def tidy_status_bar(self):
        """System UI's demo mode: a fixed clock and no notifications in the pictures."""
        self.device.put_setting("global", "sysui_demo_allowed", "1")
        for extras in (
            "enter", "clock -e hhmm 1000", "notifications -e visible false", "battery -e level 100 -e plugged false",
            "network -e wifi show -e level 4 -e fully true", "network -e mobile hide",
        ):
            self.device.shell(f"am broadcast -a com.android.systemui.demo -e command {extras}", check=False, quiet=True)

    def signing(self):
        """bundletool's options for signing with a key that is made here and thrown away."""
        keystore, password = self.work / "throwaway.p12", self.work / "password"
        password.write_text(secrets.token_hex(16) + "\n", encoding="ascii")
        java_bin = pathlib.Path(os.environ["JAVA_HOME"], "bin") if "JAVA_HOME" in os.environ else None
        run([
            java_bin / "keytool" if java_bin else "keytool", "-genkeypair", "-alias", "throwaway", "-keyalg", "RSA", "-keysize", "2048",
            "-validity", "30", "-storetype", "PKCS12", "-keystore", keystore, "-storepass:file", password,
            "-dname", "CN=EyeAccess release check",
        ])
        return [f"--ks={keystore}", f"--ks-pass=file:{password}", "--ks-key-alias=throwaway", f"--key-pass=file:{password}"]

    def install(self):
        """Makes the APKs for this device from the App Bundle, checks them and installs them."""
        apks = self.work / "app.apks"
        manifest = self.bundletool("dump", "manifest", f"--bundle={self.args.bundle}", "--xpath=/manifest/@package")
        # Java may add lines of its own, such as "Picked up JAVA_TOOL_OPTIONS".
        self.app_id = next(line.strip() for line in manifest.splitlines() if re.fullmatch(r"[A-Za-z]\w*(\.\w+)+", line.strip()))
        self.bundletool(
            "build-apks", f"--bundle={self.args.bundle}", f"--output={apks}", "--connected-device",
            f"--device-id={self.device.serial}", f"--adb={self.device.adb_path}", *self.signing(),
        )
        folder = self.work / "apks"
        with zipfile.ZipFile(apks) as archive:
            for name in archive.namelist():
                if name.endswith(".apk"):
                    target = folder / pathlib.PurePosixPath(name).name
                    folder.mkdir(exist_ok=True)
                    target.write_bytes(archive.read(name))
        files = sorted(folder.glob("*.apk"))
        listing = ", ".join(f"{file.name} ({file.stat().st_size:,} bytes)" for file in files)
        self.facts["APKs from the App Bundle"] = listing
        self.attempt("TP-REL-02 16 KB alignment of the delivered APKs", self.check_alignment, files)
        self.install_apks()
        self.device.adb("install", "-r", "-t", single_apk(self.args.test_apk), timeout=600)

    def install_apks(self):
        self.bundletool(
            "install-apks", f"--apks={self.work / 'app.apks'}", f"--device-id={self.device.serial}", f"--adb={self.device.adb_path}", timeout=900,
        )

    def check_alignment(self, files):
        zipalign = find_tool(self.args.sdk, "build-tools/37*/zipalign", "build-tools/3*/zipalign")
        failed = [file.name for file in files if "Verification succes" not in run([zipalign, "-c", "-P", "16", "-v", "4", file], check=False, quiet=True)]
        output = run([sys.executable, "-I", pathlib.Path(__file__).resolve().parent / "check_16kb_alignment.py", *files], check=False)
        aligned = "every 64-bit native library checked is 16 KB-compatible" in output
        self.checks.append(Check(
            "TP-REL-02 16 KB alignment of the delivered APKs", not failed and aligned,
            f"zipalign -c -P 16 failed for {', '.join(failed)}" if failed else tail(output, 1),
        ))

    def check_installed(self):
        """What Android says about the installed app."""
        dump = self.device.shell(f"dumpsys package {self.app_id}", check=False)
        uid = re.search(r"(?:userId|appId)=(\d+)", dump)
        if not uid:
            raise InfraError(f"{self.app_id} is not installed:\n{tail(dump)}")
        self.uid = int(uid.group(1))
        for name in ("versionCode", "versionName", "targetSdk"):
            match = re.search(rf"\b{name}=(\S+)", dump)
            self.facts[name] = match.group(1) if match else "?"
        flags = re.search(r"\bflags=\[(.*?)\]", dump)
        flags = flags.group(1).split() if flags else []
        self.checks.append(Check(
            "The installed app is a release build", "HAS_CODE" in flags and "DEBUGGABLE" not in flags and "ALLOW_BACKUP" not in flags,
            f"flags: {' '.join(flags) or 'not found'}",
        ))
        block = re.search(r"requested permissions:\s*\n((?:\s+[\w.]+(?::.*)?\n)+)", dump)
        permissions = {line.strip().split(":")[0] for line in block.group(1).splitlines() if "." in line} if block else set()
        target = int(self.facts["targetSdk"]) if self.facts["targetSdk"].isdigit() else 0
        self.checks.append(Check("TP-PRIV-01 permissions of the installed app", *judge_permissions(self.app_id, permissions, self.sdk, target)))
        paths = [pathlib.PurePosixPath(line).name for line in self.device.shell(f"pm path {self.app_id}").split() if line.endswith(".apk")]
        self.facts["installed"] = ", ".join(sorted(paths))

    # Running the tests

    def instrument(self, name, **arguments):
        """Runs one test class, or one test of it, and returns what it reported."""
        reports = []
        if self.lost:
            self.tests.append(Test(name, "not run", 0, "the device had stopped answering"))
            return reports, False
        log_before = self.recorder.path.stat().st_size
        parser = Instrumentation(lambda key, value, now: reports.append((key, value, now)))
        extras = " ".join(f"-e {key} {shlex.quote(str(value))}" for key, value in arguments.items())
        command = f"am instrument -w -r -e class {TEST_PACKAGE.removesuffix('.test')}.{name} -e appId {self.app_id} {extras} {RUNNER}"
        log(f"$ adb shell {command}")
        process = subprocess.Popen(
            [str(self.device.adb_path), "-s", self.device.serial, "shell", command],
            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace",
        )
        timer = threading.Timer(TEST_CLASS_TIMEOUT, process.kill)
        timer.start()
        try:
            for line in process.stdout:
                parser.line(line.rstrip("\r\n"), time.time())
            process.wait()
        finally:
            timer.cancel()
        for test in parser.tests:
            log(f"  {test.outcome}: {test.name} ({test.seconds:.0f} s)")
            if test.trace:
                log("    " + "\n    ".join(test.trace.splitlines()[:60]))
        for key, value, _ in reports:
            # What was typed stays out of this script's output too.
            if key != "canary":
                log(f"  [{key}] {value}")
                self.reports.append((key, value))
        self.tests += parser.tests
        problem = parser.problem()
        if problem or not parser.tests:
            stopped = not self.answers()
            self.tests.append(Test(name, "not measured" if stopped and self.may_stop else "error", 0, problem or "no test ran"))
        if problem or any(test.outcome in ("error", "failed") for test in parser.tests):
            everything = self.recorder.content()
            lines = app_log(everything.decode("utf-8", "replace"), everything[log_before:].decode("utf-8", "replace"), self.app_id)
            log("    Warnings and errors in the app's own log meanwhile:\n      " + ("\n      ".join(lines) or "none"))
        return reports, all(test.outcome == "passed" for test in parser.tests) and not problem and bool(parser.tests)

    def run_tests(self):
        counters = self.count_packets()
        started = time.time()
        self.instrument("ScreensTest")
        self.instrument("SettingsTest")
        self.attempt("An update while the app is in the background", self.update)
        self.instrument("KeyboardTest#wordsAreTypedAndSuggestedInEnglishAndGreek")
        self.instrument("KeyboardTest#aHalfTypedTextStaysWhenTheDeviceIsTurned")
        self.instrument("SpeechTest")
        if not self.args.camera_last:
            self.camera_session()
        reports, typed = self.instrument("KeyboardTest#aCanaryIsTypedAndItsScreenClosed")
        self.attempt("TP-PRIV-06 typed text", self.check_canary, [value for key, value, _ in reports if key == "canary"], typed)
        minutes = (time.time() - started) / 60
        self.attempt(SILENCE, self.check_silence, counters, minutes)

        self.instrument("BrowserTest#aPageOpensItsLinkIsFollowedAndItsBookmarkIsKept")
        self.instrument("BrowserTest#anExpiredCertificateIsRefused")
        if self.args.print_store_pictures:
            self.instrument("BrowserTest#aPageForTheStoreListing", storePicture="true")
        self.attempt(f"{SILENCE}: its control", self.check_counter_works, counters)
        audit = self.attempt("TP-PRIV-04 (b) the browsing session", self.audit_session) if self.args.network_audit else None
        if not self.args.camera_last:
            # A pointer selects by itself, so these come after everything that counts packets or connections.
            self.calibration()
            if self.args.portrait:
                self.instrument("HeadControlTest", portrait=self.portrait)
        self.attempt("No crash or hang of the app", self.check_faults, "No crash or hang of the app")
        if self.args.camera_last:
            # The rest is measured, and its pictures are here, before the camera can stop the emulator.
            self.fetch_pictures()
            self.may_stop = True
            if self.camera_session():
                self.calibration()
            self.attempt("No crash or hang of the app with the camera", self.check_faults, "No crash or hang of the app with the camera")
        return audit

    def update(self):
        """Installs the app over itself, as an update does, while it waits in the background on another screen."""
        _, waiting = self.instrument("UpdateTest#aSettingIsChangedAndTheAppWaitsInTheBackground")
        if waiting:
            self.install_apks()
            self.instrument("UpdateTest#theAppOpensWithItsSettingsAfterTheUpdate")

    @property
    def portrait(self):
        return "true" if self.args.portrait else "false"

    def calibration(self):
        reports, passed = self.instrument("CalibrationTest", portrait=self.portrait)
        saved = any(key == "calibration" and value.startswith("saved") for key, value, _ in reports)
        self.attempt("TP-PRIV-03 storage after a calibration", self.check_calibration, passed, saved)

    def camera_session(self):
        reports, passed = self.instrument("CameraTest", cameraSeconds=self.args.camera_seconds, portrait=self.portrait)
        lines = graphics_log(self.recorder.content().decode("utf-8", "replace"), self.app_id)
        log("What the app's own log says about OpenGL:\n      " + ("\n      ".join(lines) or "nothing"))
        self.attempt("TP-PRIV-03 storage after the camera session", self.check_storage, passed)
        return passed

    # The privacy review (TP-REL-05)

    def not_measured(self, name):
        self.checks.append(Check(name, None, "not measured: it needs root, which this device does not give"))

    def app_files(self):
        """{name: content} of every file in the app's folders."""
        folders = [
            f"data/data/{self.app_id}", f"data/user_de/0/{self.app_id}", f"data/media/0/Android/data/{self.app_id}",
            f"data/media/0/Android/media/{self.app_id}",
        ]
        there = [folder for folder in folders if self.device.shell(f"ls -d /{folder}", check=False, quiet=True).strip() == f"/{folder}"]
        if not there:
            raise InfraError(f"none of the folders of {self.app_id} can be read")
        result = subprocess.run(
            [str(self.device.adb_path), "-s", self.device.serial, "exec-out", f"tar -C / -c {' '.join(there)} 2>/dev/null"],
            capture_output=True, timeout=300,
        )
        with tarfile.open(fileobj=io.BytesIO(result.stdout)) as archive:
            files = {member.name: archive.extractfile(member).read() for member in archive.getmembers() if member.isfile()}
        return files, there

    def shared_pictures(self):
        """The names of files in the shared picture, camera and video folders, where an app could also save one."""
        folders = " ".join(f"/data/media/0/{name}" for name in ("DCIM", "Pictures", "Movies"))
        output = self.device.shell(f"find {folders} -type f -size +{SMALLEST_PICTURE}c 2>/dev/null", check=False)
        return {line.strip() for line in output.splitlines() if line.startswith("/data/media")}

    def check_storage(self, camera_passed):
        name = f"TP-PRIV-03 no camera image in storage after {self.args.camera_seconds} s of camera use"
        if not self.root:
            return self.not_measured(name)
        files, folders = self.app_files()
        shipped = contents_of(sorted((self.work / "apks").glob("*.apk")))
        findings = storage_findings(files, shipped) + [f"new file {file}" for file in sorted(self.shared_pictures() - self.pictures_before)]
        own = {name: content for name, content in files.items() if hashlib.sha256(content).digest() not in shipped}
        copies = [f"{pathlib.PurePosixPath(name).name} ({len(files[name]):,} bytes)" for name in sorted(files.keys() - own.keys())]
        detail = f"{len(files)} files in {len(folders)} folders, the largest {max(map(len, own.values()), default=0):,} bytes"
        if copies:
            detail += f"; besides, copies of files that came with the app: {', '.join(copies)}"
        if findings:
            self.checks.append(Check(name, False, "; ".join(findings)))
        elif camera_passed:
            self.checks.append(Check(name, True, detail))
        else:
            self.checks.append(Check(name, None, f"not measured: the camera test did not pass; {detail}"))

    def check_calibration(self, passed, saved):
        name = "TP-PRIV-03 a calibration leaves no camera image in storage, only numbers and names"
        if not self.root:
            return self.not_measured(name)
        files, _ = self.app_files()
        problems, detail = calibration_findings(files, saved)
        findings = storage_findings(files, contents_of(sorted((self.work / "apks").glob("*.apk")))) + problems
        if findings:
            self.checks.append(Check(name, False, "; ".join(findings)))
        elif passed:
            self.checks.append(Check(name, True, detail))
        else:
            self.checks.append(Check(name, None, f"not measured: the calibration test did not pass; {detail}"))
        return None

    def check_canary(self, canaries, typed):
        name = "TP-PRIV-06 typed text is in no file and not in the device's log"
        if not self.root:
            return self.not_measured(name)
        if len(canaries) != 1 or not typed:
            self.checks.append(Check(name, False, "the text was not typed, so this says nothing"))
            return None
        time.sleep(5)  # The log and the files are written with a delay.
        files, _ = self.app_files()
        places = [f"{file} ({form})" for file, content in files.items() for form, wanted in forms(canaries[0]).items() if wanted in content]
        text = self.recorder.content()
        places += [f"the device's log ({form})" for form, wanted in forms(canaries[0]).items() if wanted in text]
        # Android's own storage too, as UTF-8: nothing outside the app should have kept it either.
        elsewhere = self.device.shell(f"grep -r -l -F {canaries[0]} /data 2>/dev/null", timeout=600, check=False, quiet=True)
        places += [f"{line.strip()} (UTF-8)" for line in elsewhere.splitlines() if line.startswith("/data")]
        self.checks.append(Check(name, not places, "found in " + ", ".join(places) if places else f"{len(files)} files and {len(text):,} bytes of log searched, and all of /data as UTF-8"))
        return None

    def count_packets(self):
        """Lets the packet filter count what the app's user ID sends, loopback aside."""
        if not self.root:
            self.not_measured(SILENCE)
            return None
        rule = f"OUTPUT 1 ! -o lo -m owner --uid-owner {self.uid}"
        try:
            for tool in ("iptables", "ip6tables"):
                self.device.shell(f"{tool} -w -I {rule}")
            return self.packets()
        except InfraError as error:
            self.checks.append(Check(SILENCE, False, f"the packets could not be counted: {tail(str(error), 5)}"))
            return None

    def packets(self):
        """How many packets the app has sent since count_packets."""
        total = 0
        for tool in ("iptables", "ip6tables"):
            output = self.device.shell(f"{tool} -w -n -v -x -L OUTPUT 1", quiet=True)
            match = re.search(rf"^\s*(\d+)\s+\d+\s.*owner UID match {self.uid}", output, re.MULTILINE)
            if not match:
                raise InfraError(f"{tool} did not show the counter:\n{output}")
            total += int(match.group(1))
        return total

    def check_silence(self, before, minutes):
        if before is None:
            return
        sent = self.packets() - before
        use = "use without the camera" if self.args.camera_last else "use"
        self.silence = Check(SILENCE, sent == 0, f"{sent} packets in {minutes:.0f} minutes of {use}")
        self.checks.append(self.silence)

    def check_counter_works(self, before):
        """The control: a counter that also counts nothing while pages load would prove nothing."""
        if before is None or self.silence is None:
            return
        sent = self.packets() - before
        opened = any(test.name.startswith("BrowserTest.") and test.outcome == "passed" for test in self.tests)
        self.silence.detail += f"; control: {sent} packets once the browser was used"
        if sent == 0 and self.silence.ok:
            # A page that loaded without being counted is a fault of the counter. Without one, nothing is known.
            self.silence.ok = False if opened else None
            self.silence.detail += ", so the count proves nothing" + ("" if opened else ": no web page was opened")

    def audit_session(self):
        """TP-PRIV-04 (b): the browsing session of D-8, with every socket the app opens."""
        if not self.root:
            self.not_measured("TP-PRIV-04 (b) the browser connects only to the sites opened and to what their pages load")
            return None
        watch = SocketWatch(self.device, self.uid)
        reports, passed = self.instrument("BrowserTest#theNetworkAuditSession", networkAudit="true")
        times = {value: now for key, value, now in reports if key == "audit"}
        return {"sockets": watch.stop(), "times": times, "passed": passed}

    def report_audit(self, audit):
        """The names behind the addresses, from the recording of the emulator's packets."""
        name = "TP-PRIV-04 (b) no new connection after Clear browsing data, with every tab closed"
        if not audit["passed"] or "cleared" not in audit["times"]:
            self.checks.append(Check(name, None, "not measured: the browsing session did not finish"))
            return []
        names, note = {}, ""
        try:
            recorded = read_names(self.args.out / "network.pcap")
            names = recorded.by_address
            note = f"; {recorded.packets:,} packets recorded, {len(recorded.asked)} names seen"
        except (OSError, ValueError) as error:
            note = f"; no recording: {error}"
        cleared = audit["times"]["cleared"]
        rows, late = collections.defaultdict(set), []
        for (protocol, _, remote, port), first in audit["sockets"].items():
            known = ", ".join(sorted(names.get(remote, []))) or f"{remote} (no name seen)"
            rows[known].add(f"{protocol} {port}")
            if first > cleared + CLEARING_GRACE:
                late.append(f"{known} {protocol} {port} after {first - cleared:.0f} s")
        self.checks.append(Check(name, not late, "; ".join(late) or f"none in the {audit['times'].get('finished', cleared) - cleared:.0f} s after clearing{note}"))
        return [f"{known}: {', '.join(sorted(kinds))}" for known, kinds in sorted(rows.items())]

    def check_faults(self, name):
        """Crashes and hangs of the app, from Android's own records and the log."""
        text = self.recorder.content().decode("utf-8", "replace")
        pattern = re.compile(
            rf"(ANR in {re.escape(self.app_id)}|Process: {re.escape(self.app_id)}|>>> {re.escape(self.app_id)}[\w:.]* <<<|MemoryLimiter.*{re.escape(self.app_id)})",
        )
        found = [line.strip()[:200] for line in text.splitlines() if pattern.search(line)]
        exits = collections.Counter()
        if self.sdk >= 30:
            dump = self.device.shell(f"dumpsys activity exit-info {self.app_id}", check=False)
            found += [line.strip()[:200] for line in dump.splitlines() if "MemoryLimiter" in line]
            for process, number, label in EXIT.findall(dump):
                exits[f"{label} of {process or 'a process'}"] += 1
                if number in FAULTS:
                    found.append(f"exit reason {number} of {process or 'a process'}: {FAULTS[number]}")
        detail = "none in the log" + (f"; ends of its processes: {', '.join(f'{count} × {label}' for label, count in exits.items())}" if exits else "")
        self.checks.append(Check(name, not found, "; ".join(found[:10]) or detail))

    # Around everything

    def measure(self):
        self.prepare_device()
        self.recorder = LogRecorder(self.device, self.out / "device.log")

        def session():
            self.install()
            self.check_installed()
            self.pictures_before = self.shared_pictures() if self.root else set()
            return self.run_tests()

        try:
            return self.attempt("The release check ran to its end", session)
        finally:
            self.finished = True
            self.recorder.stop()
            if not self.lost:
                self.fetch_pictures()

    def fetch_pictures(self):
        """Copies the tests' pictures of the screens; a second time, only what is new or changed matters."""
        source = f"{'/data/media/0' if self.root else '/sdcard'}/{SCREENS}"
        # `adb pull` puts a folder inside its target when the target exists, so it gets the contents.
        self.out.joinpath("screens").mkdir(exist_ok=True)
        self.device.adb("pull", f"{source}/.", self.out / "screens", timeout=300, check=False)

    def report(self, connections):
        label = self.args.label
        outcomes = collections.Counter(test.outcome for test in self.tests)
        lines = [f"Device: {label}", *(f"  {name}: {value}" for name, value in self.facts.items())]
        lines.append(f"Tests of the release build: {', '.join(f'{count} {outcome}' for outcome, count in outcomes.items())}")
        lines += [f"  {test.outcome}: {test.name} ({test.seconds:.0f} s)" for test in self.tests]
        words = {True: "ok", False: "FAILED", None: "not measured"}
        lines.append("Checks:")
        lines += [f"  {words[check.ok]}: {check.name}: {check.detail}" for check in self.checks]
        lines += [f"Measured: [{key}] {value}" for key, value in self.reports if key != "accessibility"]
        if connections:
            lines += ["Connections of the app while browsing (host names: protocol and port):", *(f"  {row}" for row in connections)]
        for line in lines:
            log(line)
        summary = os.environ.get("GITHUB_STEP_SUMMARY")
        if summary:
            table = [f"### Release build on {label}", "", ", ".join(f"{name}: `{value}`" for name, value in self.facts.items()), ""]
            table += ["| Test | Outcome | Time |", "|---|---|---:|"]
            table += [f"| {test.name} | {test.outcome} | {test.seconds:.0f} s |" for test in self.tests]
            table += ["", "| Check | Result | Detail |", "|---|---|---|"]
            table += [f"| {check.name} | {words[check.ok]} | {check.detail.replace('|', '/')} |" for check in self.checks]
            table += ["", *(f"- [{key}] {value}" for key, value in self.reports)]
            if connections:
                table += ["", "Connections of the app while browsing:", "", *(f"- {row}" for row in connections)]
            with open(summary, "a", encoding="utf-8") as file:
                file.write("\n".join(table) + "\n\n")
        print(f"::notice title={escape_property(f'Release build on {label}')}::{escape_data(chr(10).join(lines))}", flush=True)
        failures = [f"{test.name}: {test.outcome}\n{test.trace[:1500]}" for test in self.tests if test.outcome in ("error", "failed")]
        failures += [f"{check.name}: {check.detail}" for check in self.checks if check.ok is False]
        for failure in failures:
            print(f"::error title={escape_property(f'Release build on {label}')}::{escape_data(failure)}", flush=True)
        accessibility = [value for key, value in self.reports if key == "accessibility"]
        if accessibility:
            print(f"::notice title={escape_property(f'Accessibility checks on {label}')}::{escape_data(chr(10).join(accessibility))}", flush=True)
        (self.out / "result.json").write_text(json.dumps({
            "label": label, "time": datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds"), "facts": self.facts,
            "tests": [dataclasses.asdict(test) for test in self.tests], "checks": [dataclasses.asdict(check) for check in self.checks],
            "reports": self.reports, "connections": connections,
        }, indent=2, ensure_ascii=False), encoding="utf-8")
        return not failures


def print_pictures(folder):
    """The pictures show the app with test data only, so they may stand in a public log."""
    print("::group::Small copies of the pictures (JPEG, Base64)")
    for picture in sorted(folder.glob("*.jpg")):
        page = re.search(r"-(\d+)$", picture.stem)
        if not page or int(page.group(1)) <= PAGES_PRINTED:
            print(f"picture {picture.stem} {base64.b64encode(picture.read_bytes()).decode('ascii')}")
    print("::endgroup::", flush=True)


def print_store_pictures(folder):
    """The full-size files, in parts, because a very long line may be cut in the log."""
    print("::group::Pictures for the store listing (PNG, Base64)")
    for name in STORE_PICTURES:
        path = folder / f"{name}.png"
        if path.is_file():
            text = base64.b64encode(path.read_bytes()).decode("ascii")
            parts = [text[start:start + STORE_PICTURE_LINE] for start in range(0, len(text), STORE_PICTURE_LINE)]
            for number, part in enumerate(parts, 1):
                print(f"store-picture {name} {number}/{len(parts)} {part}")
    print("::endgroup::", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--sdk", required=True, type=pathlib.Path)
    parser.add_argument("--bundletool", required=True, type=pathlib.Path)
    parser.add_argument("--bundle", required=True, type=pathlib.Path)
    parser.add_argument("--test-apk", required=True)
    parser.add_argument("--label", required=True)
    parser.add_argument("--image", help="system image package for a new emulator")
    parser.add_argument("--serial", help="a running device instead of a new emulator")
    parser.add_argument("--out", type=pathlib.Path, default=pathlib.Path("release-check"))
    parser.add_argument("--port", type=int, default=5570)
    parser.add_argument("--camera-seconds", type=int, default=20)
    parser.add_argument("--portrait", action="store_true", help="a still portrait is the new emulator's front camera (scripts/face_picture.py)")
    parser.add_argument("--camera-last", action="store_true", help="the camera test comes last, and the emulator may stop during it")
    parser.add_argument("--network-audit", action="store_true", help="also run the browsing session of TP-PRIV-04 (b)")
    parser.add_argument("--print-pictures", action="store_true", help="print the small copies of the pictures as Base64, for a reader who has only the log")
    parser.add_argument("--print-store-pictures", action="store_true", help="print the full-size pictures for the store listing too")
    args = parser.parse_args()
    if bool(args.image) == bool(args.serial):
        parser.error("give either --image (a new emulator) or --serial (a running device)")
    if args.portrait and args.serial:
        parser.error("--portrait needs a new emulator (--image)")

    args.out.mkdir(parents=True, exist_ok=True)
    work = pathlib.Path(tempfile.mkdtemp(prefix="eyeaccess-release-"))
    emulator, device = None, None
    try:
        adb = find_tool(args.sdk, "platform-tools/adb")
        run([adb, "start-server"])
        if args.image:
            capture = args.out / "network.pcap" if args.network_audit else None
            camera = f"imagefile:{make_portrait(work / 'portrait.png')}" if args.portrait else "emulated"
            emulator = Emulator(args.sdk, args.image, "eyeaccess-release-check", args.port, args.out, capture, camera)
            device = Device(adb, emulator.serial)
            emulator.create()
            emulator.start()
            emulator.wait_for_boot(device)
        else:
            device = Device(adb, args.serial)
            device.adb("wait-for-device", timeout=120)
        check = ReleaseCheck(args, device, emulator, work)
        audit = check.measure()
        if emulator:
            # Closing the emulator completes the recording of its packets.
            emulator.stop(device)
            emulator = None
        connections = check.attempt("TP-PRIV-04 (b) reading the recording", check.report_audit, audit) if audit else []
        passed = check.report(connections)
        if args.print_pictures:
            print_pictures(args.out / "screens" / "small")
        if args.print_store_pictures:
            print_store_pictures(args.out / "screens")
        return 0 if passed else 1
    except InfraError as error:
        print(f"::error title={escape_property(f'Release build on {args.label}: could not run')}::{escape_data(str(error))}", flush=True)
        return 1
    finally:
        if emulator is not None and device is not None:
            emulator.stop(device)
        shutil.rmtree(work, ignore_errors=True)


if __name__ == "__main__":
    sys.exit(main())
