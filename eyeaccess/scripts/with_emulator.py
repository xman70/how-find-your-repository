#!/usr/bin/env python3
"""Runs a command, such as Gradle's connected tests, with an emulator of its own.

Gradle's managed devices have 2 GB of memory, which a build file cannot change. With the 16 KB
system image that is too little for the app's tests: Android's low-memory killer ended test runs
that had nothing wrong with them (PROJECT_PLAN 8.6 and 8.8, CI run 51408478659). This emulator has
4 GB, like the ones of release_check.py. Like a managed device, it has no front camera.

The command finds the device through ANDROID_SERIAL. The device's whole log goes to --log; an
emulator holds test data only. Exit status: the command's own, or 2 when the emulator could not
be used.

Usage:
  python3 -I scripts/with_emulator.py --sdk "$ANDROID_HOME" --image "system-images;android-36;google_apis_ps16k;x86_64" \\
      --log ci-logs/device-16k.log -- ./gradlew :app:connectedDebugAndroidTest
"""

import argparse
import os
import pathlib
import subprocess
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from android_device import (  # noqa: E402 (python3 -I needs the line above first)
    Device, Emulator, InfraError, LogRecorder, escape_data, find_tool, log, run,
)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--sdk", required=True, type=pathlib.Path)
    parser.add_argument("--image", required=True, help="system image package")
    parser.add_argument("--log", required=True, type=pathlib.Path, help="file for the device's log")
    parser.add_argument("--port", type=int, default=5572)
    parser.add_argument("command", nargs="+", help="the command, after --")
    args = parser.parse_args()

    args.log.parent.mkdir(parents=True, exist_ok=True)
    emulator = Emulator(args.sdk, args.image, "eyeaccess-tests", args.port, args.log.parent, front_camera="none")
    device, recorder = None, None
    try:
        adb = find_tool(args.sdk, "platform-tools/adb")
        run([adb, "start-server"])
        device = Device(adb, emulator.serial)
        emulator.create()
        emulator.start()
        emulator.wait_for_boot(device)
        for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
            device.put_setting("global", key, "0")
        # A slow emulator's own "System UI isn't responding" question would cover the app.
        device.put_setting("global", "hide_error_dialogs", "1")
        device.shell("svc power stayon true", check=False)
        device.wake()
        for name, command in {"Android": "getprop ro.build.fingerprint", "page size": "getconf PAGE_SIZE", "memory": "grep MemTotal /proc/meminfo"}.items():
            log(f"{name}: {device.shell(command, check=False, quiet=True).strip()}")
        recorder = LogRecorder(device, args.log)
        log("$ " + " ".join(args.command))
        return subprocess.run(args.command, env=dict(os.environ, ANDROID_SERIAL=emulator.serial)).returncode
    except InfraError as error:
        print(f"::error title=The emulator could not be used::{escape_data(str(error))}", flush=True)
        return 2
    finally:
        if recorder:
            recorder.stop()
        emulator.stop(device)


if __name__ == "__main__":
    sys.exit(main())
