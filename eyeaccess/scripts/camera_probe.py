#!/usr/bin/env python3
"""TP-SPIKE-04 (ADR-045): can an app use the front camera while none of its activities is visible?

Both Phase 7 spikes need the camera while another app is in front: the system pointer is an
accessibility service and the gaze keyboard an input method. The documentation read does not say
whether either may use the camera then; the Android 16 source suggests that both may, through the
way the system binds them (ADR-045). This script asks a device, with the camera probe
(spike/cameraprobe): a separate test app that has no activity, driven through adb only. An
instrumented test cannot answer, because Android gives a process that runs instrumentation the
camera capability whatever else it does.

On one device, in this order:
  A  control: nothing of the probe runs; a broadcast asks it to count camera frames for 3 s;
  1  the probe's accessibility service is turned on and the Home screen shown; camera again;
  B  control: the service is turned off again; camera again;
  2  the probe's input method is made the keyboard and shown for a field in another app (the
     keyboard spike's practice field); it counts frames itself while it is shown;
  C  control: the keyboard is hidden and the Home screen shown; camera again.

The probe closes every frame unread and answers with counts and codes only, so no image is kept,
logged or sent. The window dump that finds the practice field is read for that one field's
position and deleted at once. A result counts only if the device has a front camera, the probe
holds the camera permission and the controls were refused; the report says when they were not.
The accessibility and keyboard settings the script changes are put back at the end, so the
script can also run on a test phone (device check D-14).

Exit status: 1 when adb, the emulator or an install fails, so that nothing could be measured;
otherwise 0, whatever the camera did. The job reports what the platform allows; it does not pass
or fail EyeAccess.

Usage, with an emulator that the script creates, starts and stops:
  python3 -I scripts/camera_probe.py --sdk "$ANDROID_HOME" --label "API 36" \\
      --image "system-images;android-36;google_apis;x86_64" \\
      --probe-apk spike/cameraprobe/build/outputs/apk/debug \\
      --keyboard-apk spike/keyboard/build/outputs/apk/debug
With a test phone or an emulator that is already running:
  python3 -I scripts/camera_probe.py --sdk "$ANDROID_HOME" --label "Phone" --serial <serial> \\
      --probe-apk ... --keyboard-apk ...
"""

import argparse
import dataclasses
import os
import pathlib
import re
import shlex
import shutil
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

PROBE_PACKAGE = "com.example.eyeaccess.spike.cameraprobe"
PROBE_CLASSES = "eyeaccess.spike.cameraprobe"
PROBE_RECEIVER = f"{PROBE_PACKAGE}/{PROBE_CLASSES}.ProbeReceiver"
PROBE_SERVICE = f"{PROBE_PACKAGE}/{PROBE_CLASSES}.ProbeAccessibilityService"
PROBE_IME = f"{PROBE_PACKAGE}/{PROBE_CLASSES}.ProbeInputMethodService"
KEYBOARD_PACKAGE = "com.example.eyeaccess.spike.keyboard"
KEYBOARD_ACTIVITY = f"{KEYBOARD_PACKAGE}/eyeaccess.spike.keyboard.KeyboardIntroActivity"
PRACTICE_FIELD = f"{KEYBOARD_PACKAGE}:id/practice_text"
WINDOW_DUMP = "/data/local/tmp/eyeaccess-camera-probe-window.xml"

# Seconds.
BOOT_TIMEOUT = 900
SERVICE_TIMEOUT = 30
SETTLE = 3
# The keyboard measures once it is shown: a 1 s settle, up to 6 s to open, then 3 s of counting.
KEYBOARD_MEASURE = 12
KEYBOARD_TIMEOUT = 40

# A control is refused when the camera does not deliver frames to the probe.
REFUSED = {"refused", "no-frames"}

BROADCAST_DONE = re.compile(r'Broadcast completed: result=(-?\d+)(?:, data="(.*)")?')
PAIR = re.compile(r"(\w+)=(\[[^\]]*\]|\S+)")
BOUNDS = re.compile(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]")
SCREEN_SIZE = re.compile(r"size: (\d+)x(\d+)")
STATE_FIELD = re.compile(r"(curProcState|setProcState|curCapability|setCapability|curAdj|setAdj|adjType)=\S+")


class InfraError(Exception):
    """adb, the emulator or an install failed, so the probe could not measure."""


def log(message):
    print(message, flush=True)


def tail(text, lines=15):
    return "\n".join(text.strip().splitlines()[-lines:])


def escape_data(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def escape_property(text):
    return escape_data(text).replace(":", "%3A").replace(",", "%2C")


def run(args, timeout=120, check=True, stdin=None, quiet=False, env=None):
    args = [str(arg) for arg in args]
    if not quiet:
        log("$ " + " ".join(shlex.quote(arg) for arg in args))
    try:
        result = subprocess.run(args, input=stdin, capture_output=True, text=True, timeout=timeout, env=env)
    except subprocess.TimeoutExpired as expired:
        raise InfraError(f"{pathlib.Path(args[0]).name} timed out after {timeout} s") from expired
    except OSError as error:
        raise InfraError(f"could not run {args[0]}: {error}") from error
    output = (result.stdout or "") + (result.stderr or "")
    if check and result.returncode != 0:
        raise InfraError(f"{pathlib.Path(args[0]).name} exited with {result.returncode}:\n{tail(output)}")
    return output


class Device:
    def __init__(self, adb, serial):
        self.adb_path = adb
        self.serial = serial

    def adb(self, *args, timeout=120, check=True, quiet=False):
        return run([self.adb_path, "-s", self.serial, *args], timeout=timeout, check=check, quiet=quiet)

    def shell(self, command, timeout=60, check=True, quiet=False):
        return self.adb("shell", command, timeout=timeout, check=check, quiet=quiet)

    def prop(self, name):
        return self.shell(f"getprop {name}", check=False).strip()

    def setting(self, namespace, key):
        value = self.shell(f"settings get {namespace} {key}").strip()
        return None if value in ("", "null") else value

    def put_setting(self, namespace, key, value):
        if value is None:
            self.shell(f"settings delete {namespace} {key}")
        else:
            self.shell(f"settings put {namespace} {key} {shlex.quote(value)}")

    def wake(self):
        self.shell("input keyevent KEYCODE_WAKEUP", check=False)
        self.shell("wm dismiss-keyguard", check=False)

    def home(self):
        self.wake()
        self.shell("input keyevent KEYCODE_HOME", check=False)


def find_tool(sdk, *candidates):
    for pattern in candidates:
        for path in sorted(sdk.glob(pattern)):
            if path.is_file() and os.access(path, os.X_OK):
                return path
    raise InfraError(f"none of {', '.join(candidates)} under {sdk}")


def single_apk(path):
    path = pathlib.Path(path)
    if path.is_file():
        return path
    apks = sorted(path.glob("*.apk"))
    if len(apks) != 1:
        raise InfraError(f"expected one APK in {path}, found {len(apks)}")
    return apks[0]


class Emulator:
    """An emulator with an emulated front camera, created, started and stopped by this script."""

    def __init__(self, sdk, image, name, port, log_dir):
        self.sdk = sdk
        self.image = image
        self.name = name
        self.port = port
        self.log_path = log_dir / f"emulator-{name}.log"
        self.process = None
        self.log_file = None
        # The virtual device lives in a folder of its own, named for both tools: avdmanager and
        # the emulator can otherwise look in different places (CI run 50847990581). The emulator
        # searches $ANDROID_AVD_HOME first (developer.android.com/tools/variables).
        self.avd_home = pathlib.Path(tempfile.mkdtemp(prefix="eyeaccess-avd-"))
        self.env = dict(os.environ, ANDROID_AVD_HOME=str(self.avd_home))

    @property
    def serial(self):
        return f"emulator-{self.port}"

    def create(self):
        avdmanager = find_tool(self.sdk, "cmdline-tools/latest/bin/avdmanager", "cmdline-tools/*/bin/avdmanager")
        devices = run([avdmanager, "list", "device", "-c"], check=False, env=self.env).split()
        args = [avdmanager, "create", "avd", "--force", "--name", self.name, "--package", self.image]
        if "pixel_2" in devices:
            args += ["--device", "pixel_2"]
        # avdmanager asks whether to make a custom hardware profile; the answer is no.
        log(run(args, stdin="no\n", timeout=300, env=self.env).strip())
        if not (self.avd_home / f"{self.name}.ini").is_file():
            found = ", ".join(sorted(path.name for path in self.avd_home.iterdir())) or "nothing"
            raise InfraError(f"avdmanager created no {self.name}.ini in {self.avd_home}; found {found}")

    def start(self):
        emulator = find_tool(self.sdk, "emulator/emulator")
        options = run([emulator, "-help"], check=False)
        args = [
            emulator, "-avd", self.name, "-port", self.port,
            "-no-window", "-no-audio", "-no-snapshot", "-no-boot-anim",
            "-gpu", "swiftshader_indirect", "-memory", "4096",
            "-camera-front", "emulated", "-camera-back", "none",
        ]
        if "-no-metrics" in options:
            # The emulator's usage reports are off: a test run sends nothing it does not need.
            args.append("-no-metrics")
        self.log_path.parent.mkdir(parents=True, exist_ok=True)
        self.log_file = open(self.log_path, "w", encoding="utf-8")
        log("$ " + " ".join(shlex.quote(str(arg)) for arg in args) + f" > {self.log_path}")
        self.process = subprocess.Popen(
            [str(arg) for arg in args], stdout=self.log_file, stderr=subprocess.STDOUT, env=self.env,
        )

    def wait_for_boot(self, device):
        deadline = time.monotonic() + BOOT_TIMEOUT
        while time.monotonic() < deadline:
            if self.process.poll() is not None:
                raise InfraError(f"the emulator exited with {self.process.returncode}:\n{self.log_tail()}")
            output = device.shell("getprop sys.boot_completed", timeout=30, check=False, quiet=True)
            if output.strip() == "1":
                log(f"{self.serial} booted; {self.log_head()}")
                return
            time.sleep(5)
        raise InfraError(f"the emulator did not boot within {BOOT_TIMEOUT} s:\n{self.log_tail()}")

    def stop(self, device):
        """Stops the emulator, if it runs, and deletes its virtual device."""
        if self.process is not None:
            self.stop_process(device)
        shutil.rmtree(self.avd_home, ignore_errors=True)

    def stop_process(self, device):
        if self.process.poll() is None:
            run([device.adb_path, "-s", device.serial, "emu", "kill"], timeout=60, check=False)
            try:
                self.process.wait(timeout=90)
            except subprocess.TimeoutExpired:
                self.process.terminate()
                try:
                    self.process.wait(timeout=30)
                except subprocess.TimeoutExpired:
                    self.process.kill()
        if self.log_file:
            self.log_file.close()

    def log_lines(self):
        try:
            return self.log_path.read_text(encoding="utf-8", errors="replace").strip().splitlines()
        except OSError:
            return ["(no emulator log)"]

    def log_head(self):
        """The first line, which names the emulator's version."""
        return next(iter(self.log_lines()), "(empty emulator log)")

    def log_tail(self):
        return "\n".join(self.log_lines()[-40:])


@dataclasses.dataclass
class Step:
    key: str
    runs: str
    expected: str
    result: dict
    state: str
    note: str = ""

    @property
    def outcome(self):
        return self.result.get("outcome", "no-answer")


@dataclasses.dataclass
class Saved:
    services: str
    accessibility: str
    default_ime: str
    enabled_imes: str


def parse_pairs(text):
    return {key: value for key, value in PAIR.findall(text or "")}


def ask_probe(device, probe, timeout=60):
    output = device.shell(
        f"am broadcast -n {PROBE_RECEIVER} --es probe {probe} --include-stopped-packages", timeout=timeout, check=False,
    )
    match = BROADCAST_DONE.search(output)
    if not match or match.group(2) is None:
        log(f"no answer from the probe:\n{tail(output, 5)}")
        return {"outcome": "no-answer"}
    answer = parse_pairs(match.group(2))
    log(f"probe {probe}: {match.group(2)}")
    return answer


def process_state(device):
    """The probe process's state and capabilities, as `dumpsys activity processes` prints them."""
    output = device.shell(f"dumpsys activity processes {PROBE_PACKAGE}", timeout=60, check=False)
    fields = {}
    inside = False
    for line in output.splitlines():
        if "ProcessRecord{" in line:
            inside = f":{PROBE_PACKAGE}/" in line
            continue
        if inside:
            for match in STATE_FIELD.finditer(line):
                fields.setdefault(match.group(1), match.group(0))
    return " ".join(fields.values()) or "not running"


def wait_until(condition, timeout, pause=2):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if condition():
            return True
        time.sleep(pause)
    return condition()


def camera_step(device, key, runs, expected, note=""):
    state = process_state(device)
    return Step(key, runs, expected, ask_probe(device, "camera"), state, note)


def field_centre(window_xml):
    start = window_xml.find("<?xml")
    if start < 0:
        start = window_xml.find("<hierarchy")
    if start < 0:
        return None
    try:
        root = ET.fromstring(window_xml[start:].strip())
    except ET.ParseError:
        return None
    for node in root.iter("node"):
        if node.get("resource-id") == PRACTICE_FIELD:
            match = BOUNDS.fullmatch(node.get("bounds", ""))
            if match:
                left, top, right, bottom = (int(value) for value in match.groups())
                if right > left and bottom > top:
                    return (left + right) // 2, (top + bottom) // 2
    return None


def tap_practice_field(device):
    """Finds the keyboard spike's practice field in a window dump and taps it."""
    sizes = SCREEN_SIZE.findall(device.shell("wm size", check=False))
    width, height = (int(value) for value in sizes[-1]) if sizes else (1080, 1920)
    for _ in range(6):
        device.shell(f"uiautomator dump {WINDOW_DUMP}", timeout=90, check=False)
        window = device.shell(f"cat {WINDOW_DUMP}", check=False)
        # Read for the one field's position only, then deleted.
        device.shell(f"rm -f {WINDOW_DUMP}", check=False)
        centre = field_centre(window)
        if centre:
            device.shell(f"input tap {centre[0]} {centre[1]}")
            return True
        device.shell(f"input swipe {width // 2} {height * 3 // 4} {width // 2} {height // 3} 300", check=False)
        time.sleep(2)
    return False


def keyboard_result(answer):
    value = answer.get("keyboard", "[none]")
    inner = value[1:-1] if value.startswith("[") and value.endswith("]") else value
    return {"outcome": "not-measured"} if inner in ("", "none") else parse_pairs(inner)


def save_settings(device):
    return Saved(
        services=device.setting("secure", "enabled_accessibility_services"),
        accessibility=device.setting("secure", "accessibility_enabled"),
        default_ime=device.setting("secure", "default_input_method"),
        enabled_imes=device.setting("secure", "enabled_input_methods"),
    )


def restore_settings(device, saved):
    """Puts back the accessibility and keyboard settings found before the probe ran."""
    device.put_setting("secure", "enabled_accessibility_services", saved.services)
    device.put_setting("secure", "accessibility_enabled", saved.accessibility)
    if saved.default_ime:
        device.shell(f"ime set {shlex.quote(saved.default_ime)}", check=False)
    device.shell(f"ime disable {PROBE_IME}", check=False)
    if saved.enabled_imes is not None and device.setting("secure", "enabled_input_methods") != saved.enabled_imes:
        device.put_setting("secure", "enabled_input_methods", saved.enabled_imes)


def device_facts(device):
    names = [
        "ro.build.version.release", "ro.build.version.sdk", "ro.build.version.sdk_full", "ro.build.id",
        "ro.build.version.security_patch", "ro.build.type", "ro.product.model", "ro.product.cpu.abi",
    ]
    return {name: device.prop(name) for name in names}


def measure(device, probe_apk, keyboard_apk, emulator_owned):
    device.adb("install", "-r", "-g", probe_apk, timeout=300)
    device.adb("install", "-r", keyboard_apk, timeout=300)
    if emulator_owned:
        # A fresh test emulator: no animations, and the screen stays on.
        for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
            device.put_setting("global", key, "0")
        device.shell("svc power stayon true", check=False)
    saved = save_settings(device)
    log(f"settings before the probe: {saved}")
    steps = []
    try:
        device.home()
        time.sleep(SETTLE)
        steps.append(camera_step(device, "A", "Control: nothing of the probe runs", "refused"))

        others = [service for service in (saved.services or "").split(":") if service and service != PROBE_SERVICE]
        device.put_setting("secure", "enabled_accessibility_services", ":".join(others + [PROBE_SERVICE]))
        device.put_setting("secure", "accessibility_enabled", "1")
        connected = wait_until(lambda: ask_probe(device, "status").get("service") == "true", SERVICE_TIMEOUT)
        device.home()
        time.sleep(SETTLE)
        steps.append(camera_step(
            device, "1", "The probe's accessibility service is on; the Home screen is shown",
            "frames, if the system's binding passes the camera capability (ADR-045)",
            "" if connected else "the service did not connect",
        ))

        device.put_setting("secure", "enabled_accessibility_services", saved.services)
        device.put_setting("secure", "accessibility_enabled", saved.accessibility or "0")
        disconnected = wait_until(lambda: ask_probe(device, "status").get("service") == "false", SERVICE_TIMEOUT)
        time.sleep(SETTLE)
        steps.append(camera_step(
            device, "B", "Control: the service is off again", "refused",
            "" if disconnected else "the service was still connected",
        ))

        device.shell(f"ime enable {PROBE_IME}")
        device.shell(f"ime set {PROBE_IME}")
        device.wake()
        device.shell(f"am start -W -n {KEYBOARD_ACTIVITY}", timeout=90)
        time.sleep(SETTLE)
        tapped = tap_practice_field(device)
        time.sleep(KEYBOARD_MEASURE)
        state = process_state(device)
        answer = {}

        def measured():
            nonlocal answer
            answer = ask_probe(device, "keyboard")
            return keyboard_result(answer)["outcome"] != "not-measured"

        wait_until(measured, KEYBOARD_TIMEOUT)
        note = "" if tapped else "the practice field was not found"
        if answer.get("keyboardShown") != "true" and not note:
            note = "the keyboard was not shown when its result was read"
        steps.append(Step(
            "2", "The probe's keyboard is shown for a field in another app",
            "frames, if the system's binding passes the camera capability (ADR-045)",
            keyboard_result(answer), state, note,
        ))

        device.shell("input keyevent KEYCODE_BACK", check=False)
        time.sleep(2)
        device.home()
        time.sleep(SETTLE)
        hidden = ask_probe(device, "status").get("keyboardShown") == "false"
        steps.append(camera_step(
            device, "C", "Control: the keyboard is hidden; the Home screen is shown", "refused",
            "" if hidden else "the keyboard was still shown",
        ))
    finally:
        restore_settings(device, saved)
        device.shell(f"am force-stop {PROBE_PACKAGE}", check=False)
        device.shell(f"am force-stop {KEYBOARD_PACKAGE}", check=False)
    return steps


def verdicts(steps):
    """Whether each mode's result counts, and what it says."""
    by_key = {step.key: step for step in steps}
    problems = []
    if any(step.outcome == "no-front-camera" for step in steps):
        problems.append("the device has no front camera")
    if any(step.outcome == "no-permission" for step in steps):
        problems.append("the probe does not hold the camera permission")
    control_a = by_key.get("A")
    if control_a is None or control_a.outcome not in REFUSED:
        problems.append(f"control A was not refused ({control_a.outcome if control_a else 'not run'})")

    def mode(name, key, control_key):
        step, control = by_key.get(key), by_key.get(control_key)
        reasons = list(problems)
        if control is None or control.outcome not in REFUSED:
            reasons.append(f"control {control_key} was not refused ({control.outcome if control else 'not run'})")
        elif control.note:
            reasons.append(f"control {control_key}: {control.note}")
        if step is None:
            reasons.append("not run")
        elif step.note:
            reasons.append(step.note)
        if reasons:
            return name, False, "not valid: " + "; ".join(reasons)
        if step.outcome == "frames":
            return name, True, f"the camera delivered {step.result.get('count', '?')} frames in 3 s"
        return name, True, f"the camera was not usable ({step.outcome} {step.result.get('detail', '')})".replace(" )", ")")

    return [mode("Accessibility service", "1", "B"), mode("Input method", "2", "C")]


def report(label, facts, steps, results):
    lines = [f"Device: {label}"]
    lines += [f"  {name}={value}" for name, value in facts.items() if value]
    lines.append("Steps (outcome, frames, opened, importance; process state before the step):")
    for step in steps:
        result = step.result
        lines.append(
            f"  {step.key}. {step.runs}. Expected: {step.expected}. Outcome: {step.outcome}"
            f"{' ' + result['detail'] if 'detail' in result else ''}, frames {result.get('count', '0')},"
            f" opened {result.get('opened', '?')}, importance {result.get('importance', '?')}."
            f" State: {step.state}.{' Note: ' + step.note + '.' if step.note else ''}"
        )
    lines.append("Answers:")
    lines += [f"  {name}: {text}" for name, _, text in results]
    for line in lines:
        log(line)

    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_path:
        table = [
            f"### TP-SPIKE-04 camera probe: {label}", "",
            ", ".join(f"`{name}={value}`" for name, value in facts.items() if value), "",
            "| Step | What runs | Expected | Outcome | Frames | Opened | Importance | Process state | Note |",
            "|---|---|---|---|---:|---|---:|---|---|",
        ]
        for step in steps:
            result = step.result
            outcome = step.outcome + (f" ({result['detail']})" if "detail" in result else "")
            table.append(
                f"| {step.key} | {step.runs} | {step.expected} | {outcome} | {result.get('count', '0')} |"
                f" {result.get('opened', '?')} | {result.get('importance', '?')} | `{step.state}` | {step.note} |"
            )
        table += ["", *[f"- **{name}:** {text}" for name, _, text in results], ""]
        with open(summary_path, "a", encoding="utf-8") as summary:
            summary.write("\n".join(table) + "\n")

    title = escape_property(f"TP-SPIKE-04 {label}")
    print(f"::notice title={title}::{escape_data(chr(10).join(lines))}", flush=True)
    for name, valid, text in results:
        if not valid:
            print(f"::warning title={title}::{escape_data(name + ': ' + text)}", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--sdk", required=True, type=pathlib.Path)
    parser.add_argument("--label", required=True)
    parser.add_argument("--probe-apk", required=True)
    parser.add_argument("--keyboard-apk", required=True)
    parser.add_argument("--image", help="system image package for a new emulator")
    parser.add_argument("--serial", help="a running device instead of a new emulator")
    parser.add_argument("--avd-name", default="eyeaccess-camera-probe")
    parser.add_argument("--port", type=int, default=5560)
    parser.add_argument("--log-dir", type=pathlib.Path, default=pathlib.Path("ci-logs"))
    args = parser.parse_args()
    if bool(args.image) == bool(args.serial):
        parser.error("give either --image (a new emulator) or --serial (a running device)")

    emulator = None
    device = None
    try:
        adb = find_tool(args.sdk, "platform-tools/adb")
        probe_apk = single_apk(args.probe_apk)
        keyboard_apk = single_apk(args.keyboard_apk)
        run([adb, "start-server"])
        if args.image:
            emulator = Emulator(args.sdk, args.image, args.avd_name, args.port, args.log_dir)
            device = Device(adb, emulator.serial)
            emulator.create()
            emulator.start()
            emulator.wait_for_boot(device)
        else:
            device = Device(adb, args.serial)
            device.adb("wait-for-device", timeout=120)
        facts = device_facts(device)
        steps = measure(device, probe_apk, keyboard_apk, emulator is not None)
        report(args.label, facts, steps, verdicts(steps))
        return 0
    except InfraError as error:
        print(f"::error title={escape_property(f'TP-SPIKE-04 {args.label} could not run')}::{escape_data(str(error))}", flush=True)
        return 1
    finally:
        if emulator is not None and device is not None:
            emulator.stop(device)


if __name__ == "__main__":
    sys.exit(main())
