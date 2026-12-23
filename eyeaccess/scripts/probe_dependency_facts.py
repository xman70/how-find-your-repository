#!/usr/bin/env python3
"""Print verifiable facts about the Phase 2 native dependencies (CI evidence; ADR-006).

For each Maven coordinate it downloads the published files from Maven Central or Google
Maven and prints:

* the versions in maven-metadata.xml and the POM dependencies (MediaPipe dependencies
  are followed);
* the SHA-256 of each AAR, its native libraries by ABI and their 16 KB alignment
  (check_16kb_alignment.py --elf), its consumer R8 rules and its manifest;
* classes that reference networking packages (a privacy fact, not a verdict);
* `javap -public` signatures of the API classes EyeAccess uses, and excerpts of the
  published sources for behaviour that the signatures do not show;
* traces of third-party code inside MediaPipe's native library (Phase 8, TP-REL-04): MediaPipe
  publishes no list of it, so the names found there are what docs/THIRD_PARTY.md is based on;
* the versions of the tools that check the release build: the bundletool that the pinned Android
  Gradle plugin uses, UI Automator and the Accessibility Test Framework.

Nothing here changes the build. Versions come from gradle/libs.versions.toml, so the
facts always describe the version that is built.

Usage: probe_dependency_facts.py --catalog gradle/libs.versions.toml --javap PATH --out DIR
"""

from __future__ import annotations

import argparse
import hashlib
import io
import os
import re
import subprocess
import sys
import tomllib
import urllib.error
import urllib.request
import zipfile
from xml.etree import ElementTree

REPOSITORIES = [
    "https://repo1.maven.org/maven2",
    "https://dl.google.com/dl/android/maven2",
]
SCRIPTS = os.path.dirname(os.path.abspath(__file__))

# Library -> (catalog version key, follow MediaPipe dependencies)
ROOTS = [
    ("com.google.mediapipe:tasks-vision", "mediapipe"),
    ("androidx.camera:camera-core", "camerax"),
]

JAVAP_CLASSES = [
    "com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker",
    "com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker$FaceLandmarkerOptions",
    "com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker$FaceLandmarkerOptions$Builder",
    "com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult",
    "com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarksConnections",
    "com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarksConnections$Connection",
    "com.google.mediapipe.tasks.vision.core.RunningMode",
    "com.google.mediapipe.tasks.vision.core.ImageProcessingOptions",
    "com.google.mediapipe.tasks.vision.core.ImageProcessingOptions$Builder",
    "com.google.mediapipe.tasks.vision.core.BaseVisionTaskApi",
    "com.google.mediapipe.tasks.core.BaseOptions",
    "com.google.mediapipe.tasks.core.BaseOptions$Builder",
    "com.google.mediapipe.tasks.core.Delegate",
    "com.google.mediapipe.tasks.core.ErrorListener",
    "com.google.mediapipe.tasks.core.OutputHandler$ResultListener",
    "com.google.mediapipe.tasks.core.OutputHandler$PureResultListener",
    "com.google.mediapipe.tasks.core.TaskResult",
    "com.google.mediapipe.tasks.components.containers.NormalizedLandmark",
    "com.google.mediapipe.tasks.components.containers.Category",
    "com.google.mediapipe.framework.image.BitmapImageBuilder",
    "com.google.mediapipe.framework.image.MPImage",
    "com.google.mediapipe.framework.MediaPipeException",
    "com.google.mediapipe.tasks.components.containers.Connection",
]

# (source file suffix, regular expression for lines worth printing, context lines, line cap)
SOURCE_EXCERPTS = [
    ("vision/core/ImageProcessingOptions.java", r".", 0, 160),
    ("vision/facelandmarker/FaceLandmarker.java",
     r"(?i)timestamp|monoton|flow|close\(|rotation|ImageProcessingOptions|region|delegate|loadLibrary|createFromOptions|detectAsync", 1, 140),
    ("vision/facelandmarker/FaceLandmarksConnections.java", r"IRIS|_EYE[ =]|FACE_OVAL|Connection\.create", 0, 80),
    ("vision/core/BaseVisionTaskApi.java", r"(?i)close|rotation|timestamp|roi|region", 1, 80),
    ("tasks/core/TaskRunner.java", r"(?i)close|loadLibrary|flow", 1, 60),
    ("tasks/core/BaseOptions.java", r"(?i)delegate|assetPath|buffer", 0, 40),
]
# Dependencies whose contents are printed too: MediaPipe itself, and what it brings in that
# could send data or add native code.
FOLLOW_GROUPS = ("com.google.mediapipe", "com.google.android.datatransport", "com.google.ai.edge")
# Version history printed for these artifacts (one line per version: its dependencies).
HISTORY = ["com.google.mediapipe:tasks-core", "com.google.mediapipe:tasks-vision"]
TELEMETRY_PACKAGE = b"com/google/android/datatransport/"
LITERTLM_PACKAGE = b"com/google/ai/edge/litertlm/"
NETWORK_MARKERS = [b"java/net/", b"javax/net/", b"android/net/", b"okhttp3/", b"com/android/volley/"]


def log(message: str = "") -> None:
    print(message, flush=True)


def group(title: str) -> None:
    log(f"::group::{title}")


def end_group() -> None:
    log("::endgroup::")


def fetch(path: str) -> tuple[bytes | None, str]:
    for base in REPOSITORIES:
        url = f"{base}/{path}"
        try:
            with urllib.request.urlopen(url, timeout=60) as response:
                return response.read(), url
        except urllib.error.HTTPError as error:
            if error.code != 404:
                log(f"  {url}: HTTP {error.code}")
        except urllib.error.URLError as error:
            log(f"  {url}: {error.reason}")
    return None, ""


def maven_path(group_id: str, artifact: str, version: str, suffix: str) -> str:
    return f"{group_id.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}{suffix}"


def print_metadata(group_id: str, artifact: str) -> None:
    data, url = fetch(f"{group_id.replace('.', '/')}/{artifact}/maven-metadata.xml")
    if data is None:
        log(f"maven-metadata.xml not found for {group_id}:{artifact}")
        return
    root = ElementTree.fromstring(data)
    versions = [v.text for v in root.iter("version")]
    log(f"{url}")
    for tag in ("latest", "release", "lastUpdated"):
        node = root.find(f".//{tag}")
        if node is not None:
            log(f"  {tag}: {node.text}")
    log(f"  last versions: {', '.join(versions[-12:])}")


def pom_dependencies(pom: bytes) -> list[tuple[str, str, str, str]]:
    text = re.sub(rb'xmlns="[^"]+"', b"", pom, count=1)
    root = ElementTree.fromstring(text)
    result = []
    for dep in root.findall("./dependencies/dependency"):
        result.append((dep.findtext("groupId", ""), dep.findtext("artifactId", ""),
                       dep.findtext("version", ""), dep.findtext("scope", "compile")))
    return result


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def describe_archive(coordinate: str, data: bytes, workdir: str) -> list[str]:
    """Prints the contents that matter and returns the extracted classes.jar paths."""
    path = os.path.join(workdir, coordinate.replace(":", "_"))
    os.makedirs(path, exist_ok=True)
    archive_path = path + ".archive"
    with open(archive_path, "wb") as handle:
        handle.write(data)
    jars = []
    with zipfile.ZipFile(archive_path) as archive:
        names = archive.namelist()
        libs = [n for n in names if n.startswith("jni/") and n.endswith(".so")]
        abis = sorted({n.split("/")[1] for n in libs})
        log(f"  native ABIs: {', '.join(abis) if abis else 'none'}")
        for name in libs:
            log(f"    {name}  {archive.getinfo(name).file_size} bytes")
        if libs:
            extracted = []
            for name in libs:
                target = os.path.join(path, name)
                os.makedirs(os.path.dirname(target), exist_ok=True)
                with open(target, "wb") as handle:
                    handle.write(archive.read(name))
                extracted.append(target)
            log("  16 KB alignment of the AAR's libraries (64-bit ABIs must be ALIGNED):")
            subprocess.run([sys.executable, "-I", os.path.join(SCRIPTS, "check_16kb_alignment.py"),
                            "--elf", "--report-only", *extracted], check=False)
        assets = [n for n in names if n.startswith("assets/")]
        if assets:
            log(f"  assets: {', '.join(assets[:20])}")
        for meta in ("proguard.txt", "AndroidManifest.xml"):
            if meta in names:
                lines = archive.read(meta).decode("utf-8", "replace").splitlines()
                log(f"  --- {meta} ({len(lines)} lines) ---")
                for line in lines[:200]:
                    log(f"  | {line}")
            else:
                log(f"  --- {meta}: absent ---")
        if "classes.jar" in names:
            jar = os.path.join(path, "classes.jar")
            with open(jar, "wb") as handle:
                handle.write(archive.read("classes.jar"))
            jars.append(jar)
        elif any(n.endswith(".class") for n in names):
            jars.append(archive_path)
    for jar in jars:
        with zipfile.ZipFile(jar) as classes:
            hits = []
            for name in classes.namelist():
                if name.endswith(".class"):
                    body = classes.read(name)
                    found = [m.decode() for m in NETWORK_MARKERS if m in body]
                    if found:
                        hits.append(f"{name} ({', '.join(found)})")
            log(f"  classes referencing networking packages: {len(hits)}")
            for hit in hits[:40]:
                log(f"    {hit}")
    return jars


def print_sources(coordinate: str, group_id: str, artifact: str, version: str) -> None:
    data, url = fetch(maven_path(group_id, artifact, version, "-sources.jar"))
    if data is None:
        log(f"  no sources jar for {coordinate}")
        return
    log(f"  sources: {url}")
    with zipfile.ZipFile(io.BytesIO(data)) as sources:
        names = sources.namelist()
        for suffix, pattern, context, cap in SOURCE_EXCERPTS:
            matches = [n for n in names if n.endswith(suffix)]
            for name in matches:
                lines = sources.read(name).decode("utf-8", "replace").splitlines()
                regex = re.compile(pattern)
                keep = set()
                for index, line in enumerate(lines):
                    if regex.search(line):
                        keep.update(range(max(0, index - context), min(len(lines), index + context + 1)))
                log(f"  --- {name}: {len(keep)} of {len(lines)} lines ---")
                previous = -2
                printed = 0
                for index in sorted(keep):
                    if printed >= cap:
                        log("  | ... (cut)")
                        break
                    if index != previous + 1:
                        log("  | ...")
                    log(f"  |{index + 1:5d}: {lines[index]}")
                    previous = index
                    printed += 1


def printable_strings(body: bytes, minimum: int = 5) -> list[str]:
    found = re.findall(rb"[\x20-\x7e]{%d,}" % minimum, body)
    return sorted({f.decode() for f in found})


def inspect_telemetry(jars: list[str], javap: str) -> None:
    """Shows which MediaPipe classes use the Google data transport library, and how."""
    classpath = os.pathsep.join(jars)
    for jar in jars:
        if "mediapipe" not in jar:
            continue
        with zipfile.ZipFile(jar) as classes:
            users = []
            for name in classes.namelist():
                if name.endswith(".class") and TELEMETRY_PACKAGE in classes.read(name):
                    users.append(name)
            logging_classes = [n for n in classes.namelist()
                               if n.endswith(".class") and ("/logging/" in n or n.endswith("/TaskRunner.class"))]
            log(f"{jar}: {len(users)} classes reference {TELEMETRY_PACKAGE.decode()}")
            llm_users = [n for n in classes.namelist() if n.endswith(".class") and LITERTLM_PACKAGE in classes.read(n)]
            log(f"{jar}: {len(llm_users)} classes reference {LITERTLM_PACKAGE.decode()}")
            for name in llm_users[:60]:
                log(f"  {name}")
            for name in users[:60]:
                log(f"  {name}")
            budget = 2400
            for name in sorted(set(users) | set(logging_classes)):
                if budget <= 0:
                    log("  ... (output budget used)")
                    break
                class_name = name[:-6].replace("/", ".")
                strings = [t for t in printable_strings(classes.read(name))
                           if not t.startswith(("(", "L", "[")) or "datatransport" in t]
                log(f"--- {class_name}: string constants ---")
                for text in strings[:80]:
                    log(f"  | {text}")
                result = subprocess.run([javap, "-c", "-p", "-classpath", classpath, class_name],
                                        capture_output=True, text=True, check=False)
                lines = (result.stdout or result.stderr).splitlines()
                keep = [l for l in lines if re.search(
                    r"^\S|^  \S|invoke|Exception table|catch|athrow|ldc|getstatic|new |instanceof|ifeq|ifne|if_", l)]
                log(f"--- {class_name}: javap -c -p ({len(keep)} of {len(lines)} lines kept) ---")
                for line in keep[:400]:
                    log(f"  | {line}")
                budget -= min(len(keep), 400) + len(strings[:80])


# Third-party projects that MediaPipe's build can link into its native library (WORKSPACE and
# MODULE.bazel at v1.3.0, and what those projects bundle themselves), each with text that its
# compiled code usually leaves behind: source paths of assertions, symbol names, version strings.
NATIVE_MARKERS = {
    "Abseil": rb"absl|abseil",
    "Protocol Buffers": rb"google/protobuf|google::protobuf|protobuf",
    "TensorFlow Lite / LiteRT": rb"tflite|tensorflow/lite|litert",
    "TensorFlow core": rb"tensorflow/(core|compiler|tsl)|tsl/",
    "XNNPACK": rb"[Xx][Nn][Nn]_?[Pp][Aa][Cc][Kk]|xnn_",
    "KleidiAI": rb"[Kk]leidi|kai_",
    "cpuinfo": rb"cpuinfo",
    "clog": rb"\bclog",
    "pthreadpool": rb"pthreadpool",
    "ruy": rb"\bruy|_ruy|N3ruy",
    "gemmlowp": rb"gemmlowp",
    "FlatBuffers": rb"flatbuffers",
    "farmhash": rb"farmhash|[Ff]arm[Hh]ash",
    "fft2d (Ooura)": rb"fft2d|rdft2d|\brdft\b",
    "Eigen": rb"Eigen",
    "OpenCV": rb"[Oo]pen[Cc][Vv]|N2cv|cv::",
    "OpenCV 3rdparty: carotene": rb"carotene",
    "OpenCV 3rdparty: zlib": rb"zlib|inflate [0-9]|deflate [0-9]",
    "OpenCV 3rdparty: libpng": rb"libpng",
    "OpenCV 3rdparty: libjpeg-turbo": rb"libjpeg|JPEG library|turbo version",
    "OpenCV 3rdparty: libtiff": rb"libtiff|LIBTIFF",
    "OpenCV 3rdparty: libwebp": rb"webp|WebP",
    "OpenCV 3rdparty: OpenEXR/Imath": rb"[Oo]pen[Ee][Xx][Rr]|Imath",
    "OpenCV 3rdparty: OpenJPEG": rb"openjpeg|opj_",
    "OpenCV 3rdparty: ITT": rb"ittnotify|__itt",
    "OpenCV 3rdparty: TBB": rb"\btbb\b|N3tbb",
    "OpenCV 3rdparty: Tegra HAL": rb"tegra",
    "glog": rb"glog|GLOG_|google::LogMessage",
    "gflags": rb"gflags",
    "RE2": rb"\bre2\b|N3re2|re2/",
    "ICU": rb"\bicu[_/]|icudt",
    "SentencePiece": rb"sentencepiece",
    "darts-clone": rb"Darts",
    "easyexif": rb"easyexif",
    "stb": rb"stb_image|stbi_",
    "libyuv": rb"libyuv",
    "kissfft": rb"kiss_?fft",
    "pffft": rb"pffft",
    "minizip": rb"minizip|unzOpen",
    "zlib": rb"deflate 1\.|inflate 1\.",
    "BoringSSL": rb"BoringSSL|boringssl",
    "curl": rb"libcurl|curl/",
    "ML Drift": rb"ml_drift|ml-drift",
    "OpenCL headers": rb"clCreate|OpenCL",
    "nlohmann/json": rb"nlohmann",
    "miniaudio": rb"miniaudio",
    "Highway": rb"\bhwy\b|N3hwy",
    "FP16": rb"\bfp16\b",
    "Ceres": rb"ceres",
    "Halide": rb"[Hh]alide",
    "Skia": rb"\bSk[A-Z][a-z]+|skia",
    "Rust crates": rb"/rustc/|\.cargo/registry",
    "UTF (Plan 9)": rb"utf/rune|chartorune|runetochar",
    "LLVM libc++": rb"libc\+\+|St6__ndk1",
}
SOURCE_PATH = re.compile(rb"[A-Za-z0-9_][A-Za-z0-9_+.\-/]*/[A-Za-z0-9_+.\-]+\.(?:cc|cpp|c|h|hpp|inc|S|rs)\b")


def inspect_native_third_party(archive_path: str) -> int:
    """Shows traces of third-party code in the native libraries of an AAR (arm64-v8a); returns their number."""
    with zipfile.ZipFile(archive_path) as archive:
        for name in archive.namelist():
            if name.rsplit("/", 1)[-1].upper().startswith("NOTICE"):
                body = archive.read(name)
                log(f"--- {os.path.basename(archive_path)} {name}: {len(body)} bytes, sha256 {sha256(body)} ---")
                # The first lines are MediaPipe's own privacy notice (ADR-020); the rest are licences.
                for line in body.decode("utf-8", "replace").splitlines()[:40]:
                    log(f"| {line}")
        names = [n for n in archive.namelist() if n.startswith("jni/arm64-v8a/") and n.endswith(".so")]
        log(f"{os.path.basename(archive_path)}: {len(names)} native libraries for arm64-v8a")
        for name in names:
            body = archive.read(name)
            log(f"--- {name}: {len(body)} bytes ---")
            for title, pattern in NATIVE_MARKERS.items():
                hits = re.findall(rb"[\x20-\x7e]*(?:" + pattern + rb")[\x20-\x7e]*", body)
                examples = sorted({h.decode("ascii", "replace")[:110] for h in hits}, key=len)
                shown = examples[:2] + examples[len(examples) // 2:len(examples) // 2 + 2]
                log(f"  {title}: {len(hits)} strings" + (": " + " | ".join(dict.fromkeys(shown)) if shown else ""))
            roots: dict[str, set[str]] = {}
            for path in {p.decode("ascii", "replace") for p in SOURCE_PATH.findall(body)}:
                roots.setdefault("/".join(path.split("/")[:3]), set()).add(path)
            log(f"  source paths, by their first folders ({sum(len(v) for v in roots.values())} paths):")
            for root in sorted(roots):
                log(f"    {root}: {len(roots[root])}, e.g. {sorted(roots[root])[0][:140]}")
            notices = re.findall(rb"[\x20-\x7e]*(?:[Cc]opyright|[Ll]icen[sc]ed? )[\x20-\x7e]*", body)
            for text in sorted({n.decode("ascii", "replace")[:300] for n in notices}):
                log(f"  copyright text: {text}")
    return len(names)


def print_release_tools(agp: str) -> None:
    """Versions of the tools that check the release build (TEST_PLAN TP-REL-03, TP-REL-06)."""
    for artifact in ("builder", "gradle", "sdk-common"):
        for group_id in ("com.android.tools.build", "com.android.tools"):
            pom, _ = fetch(maven_path(group_id, artifact, agp, ".pom"))
            if pom is None:
                continue
            for dep in pom_dependencies(pom):
                if "bundletool" in dep[1] or "aapt2-proto" in dep[1]:
                    log(f"{group_id}:{artifact}:{agp} depends on {dep[0]}:{dep[1]}:{dep[2]} ({dep[3]})")
    for coordinate in (
        "com.android.tools.build:bundletool",
        "androidx.test.uiautomator:uiautomator",
        "com.google.android.apps.common.testing.accessibility.framework:accessibility-test-framework",
        "androidx.compose.ui:ui-test-junit4-accessibility",
    ):
        group_id, artifact = coordinate.split(":")
        print_metadata(group_id, artifact)
    for coordinate in (
        "androidx.test.uiautomator:uiautomator:2.4.1",
        "com.google.android.apps.common.testing.accessibility.framework:accessibility-test-framework:4.1.1",
        "androidx.compose.ui:ui-test-junit4-accessibility-android:1.13.1",
        "androidx.compose.ui:ui-test-junit4-accessibility:1.13.1",
    ):
        group_id, artifact, version = coordinate.split(":")
        pom, url = fetch(maven_path(group_id, artifact, version, ".pom"))
        log(f"{coordinate}: " + (url or "POM NOT FOUND"))
        for dep in pom_dependencies(pom) if pom else []:
            log(f"  depends on {dep[0]}:{dep[1]}:{dep[2]} ({dep[3]})")


def print_history(coordinate: str) -> None:
    group_id, artifact = coordinate.split(":")
    data, _url = fetch(f"{group_id.replace('.', '/')}/{artifact}/maven-metadata.xml")
    if data is None:
        log(f"no metadata for {coordinate}")
        return
    versions = [v.text for v in ElementTree.fromstring(data).iter("version")][-16:]
    for version in versions:
        pom, _ = fetch(maven_path(group_id, artifact, version, ".pom"))
        if pom is None:
            log(f"  {artifact} {version}: POM not found")
            continue
        deps = [f"{g}:{a}" for g, a, _v, scope in pom_dependencies(pom) if scope in ("compile", "runtime")]
        log(f"  {artifact} {version}: {', '.join(deps)}")


AGP_API_CLASSES = [
    "com.android.build.api.instrumentation.AsmClassVisitorFactory",
    "com.android.build.api.instrumentation.InstrumentationParameters",
    "com.android.build.api.instrumentation.InstrumentationParameters$None",
    "com.android.build.api.instrumentation.InstrumentationScope",
    "com.android.build.api.instrumentation.FramesComputationMode",
    "com.android.build.api.instrumentation.ClassContext",
    "com.android.build.api.instrumentation.ClassData",
    "com.android.build.api.instrumentation.InstrumentationContext",
    "com.android.build.api.variant.Instrumentation",
    "com.android.build.api.variant.Component",
    "com.android.build.api.variant.ApplicationAndroidComponentsExtension",
    "com.android.build.api.variant.AndroidComponentsExtension",
]


def print_agp_api(version: str, javap: str, workdir: str) -> None:
    pom, pom_url = fetch(maven_path("com.android.tools.build", "gradle-api", version, ".pom"))
    if pom is None:
        log(f"::error title=Dependency facts::gradle-api {version} POM not found")
        return
    log(f"POM: {pom_url}")
    for dep in pom_dependencies(pom):
        log(f"  depends on {dep[0]}:{dep[1]}:{dep[2]} ({dep[3]})")
    jar, jar_url = fetch(maven_path("com.android.tools.build", "gradle-api", version, ".jar"))
    if jar is None:
        log(f"::error title=Dependency facts::gradle-api {version} jar not found")
        return
    path = os.path.join(workdir, f"gradle-api-{version}.jar")
    with open(path, "wb") as handle:
        handle.write(jar)
    log(f"jar: {jar_url} ({len(jar)} bytes)")
    with zipfile.ZipFile(path) as classes:
        present = {n[:-6].replace("/", ".") for n in classes.namelist() if n.endswith(".class")}
    for name in AGP_API_CLASSES:
        if name not in present:
            log(f"--- {name}: NOT FOUND ---")
            continue
        result = subprocess.run([javap, "-public", "-classpath", path, name], capture_output=True, text=True, check=False)
        log((result.stdout or result.stderr).rstrip())


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--catalog", required=True)
    parser.add_argument("--javap", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()

    with open(args.catalog, "rb") as handle:
        versions = tomllib.load(handle)["versions"]
    os.makedirs(args.out, exist_ok=True)

    jars: list[str] = []
    queue = [(coord, versions[key]) for coord, key in ROOTS]
    seen = set()
    missing = 0
    while queue:
        coord, version = queue.pop(0)
        if (coord, version) in seen:
            continue
        seen.add((coord, version))
        group_id, artifact = coord.split(":")
        coordinate = f"{coord}:{version}"
        group(f"{coordinate}")
        print_metadata(group_id, artifact)
        pom, pom_url = fetch(maven_path(group_id, artifact, version, ".pom"))
        if pom is None:
            log(f"::error title=Dependency facts::POM not found for {coordinate}")
            missing += 1
            end_group()
            continue
        log(f"  POM: {pom_url}")
        for dep_group, dep_artifact, dep_version, scope in pom_dependencies(pom):
            log(f"  depends on {dep_group}:{dep_artifact}:{dep_version} ({scope})")
            if dep_group.startswith(FOLLOW_GROUPS) and dep_version and scope in ("compile", "runtime"):
                queue.append((f"{dep_group}:{dep_artifact}", dep_version.strip("[]")))
        archive, archive_url = fetch(maven_path(group_id, artifact, version, ".aar"))
        if archive is None:
            archive, archive_url = fetch(maven_path(group_id, artifact, version, ".jar"))
        if archive is None:
            log(f"::error title=Dependency facts::no AAR or JAR for {coordinate}")
            missing += 1
        else:
            log(f"  archive: {archive_url}")
            log(f"  size {len(archive)} bytes, SHA-256 {sha256(archive)}")
            jars += describe_archive(coordinate, archive, args.out)
        if group_id == "com.google.mediapipe":
            print_sources(coordinate, group_id, artifact, version)
        end_group()

    group("Third-party code inside MediaPipe's native library (TP-REL-04)")
    # The library is in tasks-core today; every MediaPipe archive is looked at, so that a move
    # to another one is noticed instead of leaving this section empty.
    mediapipe = sorted(n for n in os.listdir(args.out) if n.startswith("com.google.mediapipe_") and n.endswith(".archive"))
    libraries = sum(inspect_native_third_party(os.path.join(args.out, name)) for name in mediapipe)
    end_group()
    if not libraries:
        log("::error title=TP-REL-04 native third-party code::No native library was found in MediaPipe's archives, so its "
            "third-party code could not be looked at (docs/THIRD_PARTY.md)")

    group("Tools for the checks of the release build")
    print_release_tools(versions["agp"])
    end_group()

    group("MediaPipe and the Google data transport library (telemetry inspection)")
    inspect_telemetry(jars, args.javap)
    end_group()

    group(f"Android Gradle plugin {versions['agp']} instrumentation API (gradle-api)")
    print_agp_api(versions["agp"], args.javap, args.out)
    end_group()

    group("Version history: dependencies of each recent MediaPipe release")
    for coordinate in HISTORY:
        print_history(coordinate)
    end_group()

    group("javap -public signatures of the MediaPipe API used by :core:tracking")
    classpath = os.pathsep.join(jars)
    present = set()
    for jar in jars:
        with zipfile.ZipFile(jar) as classes:
            present.update(n[:-6].replace("/", ".") for n in classes.namelist() if n.endswith(".class"))
    for name in JAVAP_CLASSES:
        if name not in present:
            log(f"--- {name}: NOT FOUND in the downloaded classes ---")
            continue
        result = subprocess.run([args.javap, "-public", "-classpath", classpath, name],
                                capture_output=True, text=True, check=False)
        log(result.stdout.rstrip() or result.stderr.rstrip())
    end_group()
    return 1 if missing else 0


if __name__ == "__main__":
    sys.exit(main())
