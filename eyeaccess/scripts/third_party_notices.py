#!/usr/bin/env python3
"""TEST_PLAN TP-REL-04: the third-party notices in the app cover everything in the release build.

The app shows its third-party notices from one register, the asset notices/notices.json (the
Notices screen reads the same file). This script reads the register and its texts from the built App
Bundle or APK, so it sees what users get, and compares them with the libraries of the release build:

  * every library on the release runtime classpath (the output of
    `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`) belongs to exactly one
    component of the register;
  * the licence that each library declares in its Maven POM (or its parent POM) is the licence
    that the register gives for it; an exception needs a written reason in the register;
  * every licence text and notice that the register names is in the app's assets, is not empty and
    is used, and every module pattern of the register matches something, so no entry is left over;
  * the NOTICE file inside a library's archive is in the app word for word, under the component that
    the library belongs to: the Apache License 2.0 asks for that in its section 4 (d);
  * every licence text inside the archives is in the app too, or the register says why it need not be.

The POMs and archives are read from the local Gradle cache, where the build that resolved the
classpath has put them; nothing is downloaded. The report also prints each different licence and
notice text of the archives once (the start of a very long one), for review when a library is upgraded.

The script checks what the published metadata says. It cannot see third-party code that a library
contains without declaring it; for MediaPipe's native library, the largest such case, see
scripts/probe_dependency_facts.py and docs/THIRD_PARTY.md.

Usage:
  python3 -I scripts/third_party_notices.py ci-logs/deps-releaseRuntimeClasspath.txt \
      --app app/build/outputs/bundle/release/app-release.aab [--report-only]

Exit status 0 when every check passes (always with --report-only), 1 otherwise.
"""

import argparse
import fnmatch
import hashlib
import json
import os
import pathlib
import re
import sys
import xml.etree.ElementTree as ET
import zipfile

LINE = re.compile(r"[+\\]--- ([A-Za-z0-9_.\-]+):([A-Za-z0-9_.\-]+)(?::([^\s]+))?(?: -> ([^\s]+))?(.*)$")
REGISTER = "notices/notices.json"
PRINTED_LINES = 400
LICENCE_FILE = re.compile(r"(^|/)[^/]*(licen[sc]e|notice|copying|copyright)[^/]*$", re.IGNORECASE)


def escape_data(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def annotate(level, title, lines):
    print(f"::{level} title={title}::" + escape_data("\n".join(lines)), flush=True)


def resolved_modules(report):
    """group:artifact -> version for every module of a Gradle dependency report."""
    modules = {}
    for line in report.read_text(encoding="utf-8", errors="replace").splitlines():
        match = LINE.search(line)
        if not match:
            continue
        group, artifact, declared, resolved, rest = match.groups()
        # "(c)" is a version constraint of a platform, "(n)" a configuration that is not resolved:
        # neither says that the module itself is in the app.
        if "(c)" in rest or "(n)" in rest:
            continue
        modules[f"{group}:{artifact}"] = (resolved or declared or "?").strip("{}")
    return modules


class GradleCache:
    """The Maven files that Gradle has downloaded."""

    def __init__(self, home):
        self.root = home / "caches" / "modules-2" / "files-2.1"

    def files(self, group, artifact, version):
        folder = self.root / group / artifact / version
        return sorted(folder.glob("*/*")) if folder.is_dir() else []

    def pom(self, group, artifact, version):
        for path in self.files(group, artifact, version):
            if path.suffix == ".pom":
                return ET.fromstring(re.sub(r'\sxmlns="[^"]+"', "", path.read_text(encoding="utf-8", errors="replace"), count=1))
        return None

    def licences(self, group, artifact, version, depth=0):
        """[(name, url)] declared by the POM or, failing that, by its parent."""
        pom = self.pom(group, artifact, version)
        if pom is None:
            return None
        found = [
            (" ".join(licence.findtext("name", "").split()), (licence.findtext("url") or "").strip())
            for licence in pom.findall("./licenses/license")
        ]
        parent = pom.find("./parent")
        if found or parent is None or depth > 5:
            return found
        return self.licences(
            parent.findtext("groupId", ""), parent.findtext("artifactId", ""), parent.findtext("version", ""), depth + 1,
        ) or []

    def texts(self, group, artifact, version):
        """{path: text} of the licence and notice files inside the module's archives, one level of nesting deep."""
        found = {}
        for path in self.files(group, artifact, version):
            if path.suffix not in (".jar", ".aar") or path.name.endswith("-sources.jar"):
                continue
            with zipfile.ZipFile(path) as archive:
                found |= licence_texts(archive, "")
                if "classes.jar" in archive.namelist():
                    with archive.open("classes.jar") as inner, zipfile.ZipFile(inner) as classes:
                        found |= licence_texts(classes, "classes.jar!")
        return found


def licence_texts(archive, prefix):
    return {
        prefix + name: archive.read(name).decode("utf-8", "replace") for name in archive.namelist()
        if LICENCE_FILE.search(name) and not name.endswith((".class", "/"))
    }


def is_notice(path):
    return path.rsplit("/", 1)[-1].lower().startswith("notice")


def normal(text):
    """The words of a text: line breaks and indentation differ between copies of the same licence."""
    return " ".join(text.split())


def digest(text):
    return hashlib.sha256(normal(text).encode("utf-8")).hexdigest()[:16]


class AppAssets:
    """The assets of a built app, from its App Bundle or APK."""

    def __init__(self, path):
        self.archive = zipfile.ZipFile(path)
        names = self.archive.namelist()
        self.prefix = next(prefix for prefix in ("base/assets/", "assets/") if any(name.startswith(prefix) for name in names))
        self.names = {name[len(self.prefix):] for name in names if name.startswith(self.prefix) and not name.endswith("/")}

    def text(self, name):
        return self.archive.read(self.prefix + name).decode("utf-8") if name in self.names else ""


def print_texts(modules, cache):
    """Every different licence and notice text of the archives, once."""
    seen = {}
    for module, version in sorted(modules.items()):
        for path, text in cache.texts(*module.split(":"), version).items():
            seen.setdefault(digest(text), (text, []))[1].append(f"{module}:{version} {path}")
    for key, (text, places) in sorted(seen.items(), key=lambda item: len(item[1][1])):
        print(f"::group::Text {key} ({len(text.splitlines())} lines) in {len(places)} archives, first {places[0]}")
        for place in places[1:]:
            print(f"also in {place}")
        lines = text.splitlines()
        for line in lines[:PRINTED_LINES]:
            print(f"| {line}")
        if len(lines) > PRINTED_LINES:
            print(f"(the other {len(lines) - PRINTED_LINES} lines are not printed)")
        print("::endgroup::", flush=True)


def print_report(modules, cache):
    print("::group::Licences and notice files of the release libraries (from their POMs and archives)")
    for module, version in sorted(modules.items()):
        group, artifact = module.split(":")
        licences = cache.licences(group, artifact, version)
        if licences is None:
            text = "NO POM IN THE GRADLE CACHE"
        elif not licences:
            text = "NO LICENCE DECLARED"
        else:
            text = "; ".join(f"{name} <{url}>" for name, url in licences)
        files = [f"{path} ({digest(body)})" for path, body in cache.texts(group, artifact, version).items()]
        print(f"{module}:{version} | {text}" + (f" | files: {', '.join(files)}" if files else ""))
    print("::endgroup::", flush=True)
    print_texts(modules, cache)


def check(modules, cache, assets):
    if REGISTER not in assets.names:
        return [f"The app has no {REGISTER}"], 0, 0
    register = json.loads(assets.text(REGISTER))
    problems = []
    licences = {licence["id"]: licence for licence in register["licences"]}
    components = register["components"]

    # Texts: present, not empty, used, and none left over. A licence without a text needs its address.
    problems += [
        f"Licence without a text or an https address: {licence['id']}" for licence in licences.values()
        if not licence.get("file") and not licence.get("url", "").startswith("https://")
    ]
    named = {licence["file"] for licence in licences.values() if licence.get("file")}
    named |= {file for component in components for file in component.get("notices", [])}
    shown = {}
    for file in sorted(named):
        text = assets.text(file)
        shown[file] = digest(text)
        if not text.strip():
            problems.append(f"Text missing or empty: {file}")
    explained = register.get("archiveTexts", {})
    folder = REGISTER.rsplit("/", 1)[0] + "/"
    problems += [
        f"Text not used by any licence or component: {name}" for name in sorted(assets.names - named - {REGISTER}) if name.startswith(folder)
    ]
    used = {licence_id for component in components for licence_id in component["licences"]}
    problems += [f"Licence used by no component: {licence_id}" for licence_id in sorted(set(licences) - used)]
    problems += [f"Component with an unknown licence: {licence_id}" for licence_id in sorted(used - set(licences))]

    matched, unexplained = {}, set(explained)
    for module, version in sorted(modules.items()):
        owners = [
            (component, pattern) for component in components for pattern in component.get("modules", [])
            if fnmatch.fnmatchcase(module, pattern)
        ]
        if len(owners) != 1:
            names = ", ".join(component["name"] for component, _ in owners) or "none"
            problems.append(f"{module}:{version} must belong to exactly one component, found: {names}")
            continue
        component, pattern = owners[0]
        matched.setdefault((component["name"], pattern), []).append(module)
        group, artifact = module.split(":")
        for path, text in cache.texts(group, artifact, version).items():
            key = digest(text)
            if is_notice(path):
                if key not in {shown.get(file) for file in component.get("notices", [])}:
                    problems.append(f"{module}:{version}: its {path} ({key}) is not among the notices of {component['name']}")
            elif key in explained:
                unexplained.discard(key)
            elif key not in shown.values():
                problems.append(f"{module}:{version}: its {path} ({key}) is not in the app and not explained in archiveTexts")
        declared = cache.licences(group, artifact, version)
        accepted = {name.lower() for licence_id in component["licences"] for name in licences.get(licence_id, {}).get("pomNames", [])}
        exception = component.get("pomExceptions", {}).get(module)
        if exception:
            continue
        if declared is None:
            problems.append(f"{module}:{version} has no POM in the Gradle cache, so its licence could not be checked")
        elif not declared:
            problems.append(f"{module}:{version} declares no licence in its POM; the register needs a reason (pomExceptions)")
        else:
            unknown = [name for name, _ in declared if name.lower() not in accepted]
            if unknown:
                problems.append(f"{module}:{version} declares {unknown}, but {component['name']} is registered under {component['licences']}")
    problems += [f"archiveTexts explains {key}, which no archive has" for key in sorted(unexplained)]
    for component in components:
        for pattern in component.get("modules", []):
            if (component["name"], pattern) not in matched:
                problems.append(f"{component['name']}: the module pattern {pattern} matches nothing in the release build")
        for module in component.get("pomExceptions", {}):
            if module not in modules:
                problems.append(f"{component['name']}: exception for {module}, which is not in the release build")
        if not component.get("modules") and not component.get("reason"):
            problems.append(f"{component['name']}: a component without modules needs a reason")
    return problems, len(components), len(licences)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("report", type=pathlib.Path, help="Gradle dependency report of the release runtime classpath")
    parser.add_argument("--app", required=True, type=pathlib.Path, help="the built App Bundle or APK")
    parser.add_argument("--gradle-home", type=pathlib.Path, default=pathlib.Path(os.environ.get("GRADLE_USER_HOME") or pathlib.Path.home() / ".gradle"))
    parser.add_argument("--report-only", action="store_true", help="print the report; check nothing")
    args = parser.parse_args()

    modules = resolved_modules(args.report)
    if not modules:
        annotate("error", "TP-REL-04 third-party notices", [f"No modules found in {args.report}; is it a Gradle dependencies report?"])
        return 1
    cache = GradleCache(args.gradle_home)
    print_report(modules, cache)
    if args.report_only:
        return 0
    problems, components, licences = check(modules, cache, AppAssets(args.app))
    if problems:
        annotate("error", "TP-REL-04 third-party notices failed", problems)
        return 1
    annotate("notice", "TP-REL-04 third-party notices passed", [
        f"{len(modules)} libraries of the release build are covered by {components} components and {licences} licences in the app; "
        "every library's POM declares the licence that the app shows for it, apart from the exceptions explained in notices.json.",
    ])
    return 0


if __name__ == "__main__":
    sys.exit(main())
