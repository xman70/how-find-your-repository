#!/usr/bin/env python3
"""TEST_PLAN TP-REL-02 and TP-REL-03, static part: what is in the App Bundle for Google Play.

Google Play receives an App Bundle and makes the APKs for each device from it. This script asks
bundletool, Google's own tool for App Bundles, what the bundle holds, and checks:

  * the bundle is valid, and its application ID, versions and API levels are the expected ones;
  * it is not debuggable;
  * the APKs made from it will have 16 KB page alignment (PAGE_ALIGNMENT_16K, page-size guide);
  * its languages stay together (ADR-049): the app has its own language setting, so a phone set to
    English must get the Greek texts too. Every text of values/ and values-el/ that the build kept
    in English is there in Greek;
  * the native libraries are there for each processor type, the same ones for all;
  * the face model, the word lists and the third-party notices are inside;
  * R8 kept the names of the screens' classes, which Android's saved state refers to (ADR-049).

It also makes the APKs of all devices, to report the download sizes, and throws them away.

Usage:
  python3 -I scripts/check_bundle.py app/build/outputs/bundle/release/app-release.aab \\
      --bundletool bundletool.jar --target-sdk 36 --min-sdk 28

Exit status 0 when every check passes, 1 otherwise.
"""

import argparse
import collections
import csv
import io
import json
import os
import pathlib
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
MODULES = ["app", "core/ui", "feature/browser", "feature/calibration", "feature/keyboard", "feature/settings"]
ABIS = {"arm64-v8a", "armeabi-v7a", "x86", "x86_64"}
ANDROID = "{http://schemas.android.com/apk/res/android}"
ASSETS = ["*.task", "lexicon/*", "notices/notices.json", "notices/mediapipe.txt"]
ROUTES = pathlib.PurePosixPath("eyeaccess/app/navigation")
STRING = re.compile(r'^\s*(?:locale: "(?P<locale>[^"]+)"|\(default\))\s*-?\s*\[STR\]\s*"(?P<text>.*)"\s*$')


class Bundle:
    def __init__(self, tool, path):
        java_home = os.environ.get("JAVA_HOME")
        self.command = [str(pathlib.Path(java_home, "bin", "java")) if java_home else "java", "-jar", str(tool)]
        self.path = path

    def run(self, *arguments):
        result = subprocess.run([*self.command, *arguments], capture_output=True, text=True, timeout=600)
        if result.returncode != 0:
            raise RuntimeError(f"bundletool {arguments[0]} exited with {result.returncode}:\n{result.stderr.strip()[-2000:]}")
        return result.stdout

    def dump(self, what, *arguments):
        return self.run("dump", what, f"--bundle={self.path}", *arguments)


def source_texts():
    """{name: (English, Greek)} of every translated text in the modules' string files."""
    texts = {}
    for module in MODULES:
        languages = []
        for folder in ("values", "values-el"):
            root = ET.parse(ROOT / module / "src/main/res" / folder / "strings.xml").getroot()
            languages.append({item.get("name"): "".join(item.itertext()) for item in root.findall("string")})
        english, greek = languages
        texts.update({name: (english[name], greek[name]) for name in greek})
    return texts


def plain(text):
    """The text without escapes and white-space differences, to compare source and bundle."""
    return re.sub(r"\s+", " ", re.sub(r"\\(['\"@?n])", lambda match: " " if match.group(1) == "n" else match.group(1), text)).strip()


def check_manifest(bundle, args, problems):
    manifest = ET.fromstring(bundle.dump("manifest"))
    uses_sdk, application = manifest.find("uses-sdk"), manifest.find("application")
    facts = {
        "package": manifest.get("package"), "versionCode": manifest.get(f"{ANDROID}versionCode"),
        "versionName": manifest.get(f"{ANDROID}versionName"), "minSdk": uses_sdk.get(f"{ANDROID}minSdkVersion"),
        "targetSdk": uses_sdk.get(f"{ANDROID}targetSdkVersion"),
    }
    if facts["targetSdk"] != str(args.target_sdk) or facts["minSdk"] != str(args.min_sdk):
        problems.append(f"API levels: minSdk {facts['minSdk']}, targetSdk {facts['targetSdk']}; expected {args.min_sdk} and {args.target_sdk}")
    for name in ("debuggable", "testOnly", "allowBackup"):
        if application.get(f"{ANDROID}{name}") == "true":
            problems.append(f"the application is {name}")
    return facts


def check_config(bundle, problems):
    config = json.loads(bundle.dump("config"))
    optimizations = config.get("optimizations", {})
    alignment = optimizations.get("uncompressNativeLibraries", {}).get("alignment", "not set")
    if alignment != "PAGE_ALIGNMENT_16K":
        problems.append(f"the native libraries' alignment is {alignment}, not PAGE_ALIGNMENT_16K")
    dimensions = {item.get("value"): not item.get("negate", False) for item in optimizations.get("splitsConfig", {}).get("splitDimension", [])}
    # A dimension that is not listed is split: that is bundletool's default.
    if dimensions.get("LANGUAGE", True):
        problems.append("the languages are split, so a phone set to English would not get the Greek texts (ADR-049)")
    splits = ", ".join(f"{name} {'split' if split else 'together'}" for name, split in sorted(dimensions.items()))
    return {"alignment": alignment, "splits": splits, "made with bundletool": config.get("bundletool", {}).get("version", "?")}


def check_languages(bundle, problems):
    found = collections.defaultdict(set)
    for line in bundle.dump("resources", "--values").splitlines():
        match = STRING.match(line)
        if match:
            found[match.group("locale") or "default"].add(plain(match.group("text")))
    kept, missing = 0, []
    for name, (english, greek) in source_texts().items():
        if plain(english) in found["default"]:
            kept += 1
            if plain(greek) not in found["el"]:
                missing.append(name)
    if kept < 400:
        problems.append(f"only {kept} of the app's English texts were found, so the comparison proves little")
    if missing:
        problems.append(f"{len(missing)} texts are there in English but not in Greek: {', '.join(missing[:10])}")
    return {"texts in both languages": kept - len(missing), "languages in the bundle": len(found)}


def check_files(path, problems):
    libraries = collections.defaultdict(dict)
    with zipfile.ZipFile(path) as archive:
        entries = archive.infolist()
    for entry in entries:
        match = re.fullmatch(r"base/lib/([^/]+)/([^/]+\.so)", entry.filename)
        if match:
            libraries[match.group(1)][match.group(2)] = entry.file_size
    names = {abi: sorted(files) for abi, files in libraries.items()}
    if set(names) != ABIS or len({tuple(files) for files in names.values()}) != 1:
        problems.append(f"native libraries differ between processor types: {names}")
    assets = [entry for entry in entries if entry.filename.startswith("base/assets/")]
    for pattern in ASSETS:
        if not any(pathlib.PurePosixPath(entry.filename.removeprefix("base/assets/")).match(pattern) for entry in assets):
            problems.append(f"no asset matches {pattern}")
    return {
        "processor types": ", ".join(sorted(names)), "native libraries": ", ".join(next(iter(names.values()), [])),
        "assets": ", ".join(f"{entry.filename.removeprefix('base/assets/')} ({entry.file_size:,})" for entry in assets if entry.file_size > 50_000),
    }


def check_names(path, problems):
    source = (ROOT / "app/src/main/java" / ROUTES / "Routes.kt").read_text(encoding="utf-8")
    routes = re.findall(r"^data (?:object|class) (\w+)\b.*: NavKey$", source, re.MULTILINE)
    with zipfile.ZipFile(path) as archive:
        code = b"".join(archive.read(name) for name in archive.namelist() if re.fullmatch(r"base/dex/[^/]+\.dex", name))
    renamed = [route for route in routes if f"L{ROUTES}/{route};".encode("ascii") not in code]
    if not routes or renamed:
        problems.append(f"R8 changed the names of these screens' classes: {', '.join(renamed) or 'none was found in Routes.kt'}")
    return {"screens whose class keeps its name": f"{len(routes) - len(renamed)} of {len(routes)}"}


def download_sizes(bundle):
    with tempfile.TemporaryDirectory(prefix="eyeaccess-bundle-") as folder:
        apks = pathlib.Path(folder, "all.apks")
        bundle.run("build-apks", f"--bundle={bundle.path}", f"--output={apks}")
        rows = list(csv.DictReader(io.StringIO(bundle.run("get-size", "total", f"--apks={apks}", "--dimensions=ABI"))))
    sizes = [f"{row['ABI']} {int(row['MIN']) / 1e6:.1f}–{int(row['MAX']) / 1e6:.1f} MB" for row in rows]
    return {"download size by processor type": "; ".join(sizes)}


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("bundle", type=pathlib.Path)
    parser.add_argument("--bundletool", required=True, type=pathlib.Path)
    parser.add_argument("--target-sdk", required=True, type=int)
    parser.add_argument("--min-sdk", required=True, type=int)
    args = parser.parse_args()

    bundle, problems, facts = Bundle(args.bundletool, args.bundle), [], {}
    try:
        bundle.run("validate", f"--bundle={args.bundle}")
        facts["size"] = f"{args.bundle.stat().st_size:,} bytes"
        facts |= check_manifest(bundle, args, problems)
        facts |= check_config(bundle, problems)
        facts |= check_languages(bundle, problems)
        facts |= check_files(args.bundle, problems)
        facts |= check_names(args.bundle, problems)
        facts |= download_sizes(bundle)
    except (RuntimeError, OSError, ValueError, KeyError, ET.ParseError, subprocess.TimeoutExpired) as error:
        problems.append(f"{type(error).__name__}: {error}")
    lines = [f"{name}: {value}" for name, value in facts.items()]
    message = "\n".join(lines).replace("%", "%25").replace("\n", "%0A")
    print(f"::notice title=TP-REL-02 and TP-REL-03 App Bundle::{message}")
    for problem in problems:
        print("::error title=App Bundle::" + problem.replace("%", "%25").replace("\n", "%0A"))
    print("App Bundle: " + (f"{len(problems)} problems" if problems else "every check passed"))
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
