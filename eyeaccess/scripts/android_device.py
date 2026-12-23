"""An Android device or emulator driven through adb: what the CI scripts have in common.

Used by camera_probe.py (TP-SPIKE-04) and release_check.py (TP-REL-02, TP-REL-03). Those run with
`python3 -I`, which keeps Python from importing whatever lies in the current folder, so they add
this folder to the import path themselves.
"""

import os
import pathlib
import shlex
import shutil
import subprocess
import tempfile
import time

# Seconds.
BOOT_TIMEOUT = 900


class InfraError(Exception):
    """adb, the emulator or an install failed, so nothing could be measured."""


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


class LogRecorder:
    """The device's whole log, from now until stopped, in a file."""

    def __init__(self, device, path):
        self.path = path
        self.file = open(path, "wb")
        device.shell("logcat -b all -c", check=False)
        self.process = subprocess.Popen(
            [str(device.adb_path), "-s", device.serial, "logcat", "-b", "all", "-v", "threadtime"],
            stdout=self.file, stderr=subprocess.DEVNULL,
        )

    def content(self):
        self.file.flush()
        return self.path.read_bytes()

    def stop(self):
        if self.process.poll() is None:
            self.process.terminate()
            self.process.wait(timeout=30)
        self.file.close()


class Emulator:
    """An emulator with 4 GB of memory, created, started and stopped by this script.

    front_camera is a mode of the emulator's -camera-front option, such as emulated, or
    imagefile:<path> for a still picture (developer.android.com/studio/run/emulator-commandline).
    """

    def __init__(self, sdk, image, name, port, log_dir, capture=None, front_camera="emulated"):
        self.front_camera = front_camera
        # The file for a recording of all the emulator's network packets, or None.
        self.capture = capture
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
            "-camera-front", self.front_camera, "-camera-back", "none",
        ]
        if ":" in self.front_camera:
            # A picture or a video instead of a camera: what this version of the emulator says about it.
            log(run([emulator, "-help-camera-front"], check=False, quiet=True).strip())
        if "-no-metrics" in options:
            # The emulator's usage reports are off: a test run sends nothing it does not need.
            args.append("-no-metrics")
        if self.capture:
            self.capture.parent.mkdir(parents=True, exist_ok=True)
            args += ["-tcpdump", self.capture]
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


def wait_until(condition, timeout, pause=2):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if condition():
            return True
        time.sleep(pause)
    return condition()
