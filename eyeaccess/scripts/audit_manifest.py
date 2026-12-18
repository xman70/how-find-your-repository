#!/usr/bin/env python3
"""TEST_PLAN TP-PRIV-01: audit the app's merged AndroidManifest.xml.

Checks, for every merged manifest of the chosen variant found under the build directory:
  * every requested permission is listed in the audit configuration with a reason, and every
    app-defined permission that is requested is declared with protectionLevel "signature";
  * every permission the configuration lists under "requiredPermissions" is requested, so
    that together the two lists make the requested set exact;
  * every exported component is listed, and a component listed with a permission is
    protected by exactly that permission;
  * backup is off and both backup-rule files are referenced;
  * cleartext traffic is not enabled;
  * every <meta-data> the configuration lists under "requiredMetaData" is present on the
    application with exactly the listed value (for example the WebView metrics opt-out);
  * every application attribute under "requiredApplicationAttributes" has exactly the listed
    value (for example the network security configuration);
  * a release manifest is not debuggable;
  * every <queries> entry is an <intent> with a single action listed under
    "allowedQueryActions" and nothing else, so EyeAccess can see no other apps (package
    visibility, Android 11 and later), and every action under "requiredQueryActions" is there.

Usage:
  python3 -I scripts/audit_manifest.py --build-dir app/build --variant debug \
      --config config/manifest-audit.json [--blame app/build/outputs/logs/...txt]

Exit status 0 when every check passes, 1 otherwise. Findings are printed as GitHub
workflow commands (::error / ::notice) so that they appear as annotations in CI.
"""

import argparse
import json
import pathlib
import sys
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"
COMPONENT_TAGS = ("activity", "activity-alias", "service", "receiver", "provider")
PERMISSION_TAGS = ("uses-permission", "uses-permission-sdk-23")


def escape_data(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def annotate(level, title, lines):
    print(f"::{level} title={title}::" + escape_data("\n".join(lines)))


def find_manifests(build_dir, variant):
    root = build_dir / "intermediates"
    if not root.is_dir():
        return []
    found = []
    for path in sorted(root.rglob("AndroidManifest.xml")):
        parts = [part.lower() for part in path.relative_to(root).parts]
        if not parts[0].startswith("merged_manifest"):
            continue
        if variant.lower() not in parts:
            continue
        found.append(path)
    return found


def blame_lines(blame_file, needle):
    if blame_file is None or not blame_file.is_file():
        return []
    lines = blame_file.read_text(encoding="utf-8", errors="replace").splitlines()
    result = []
    for index, line in enumerate(lines):
        if needle in line:
            result.extend(lines[index:index + 3])
    return result[:12]


def audit(manifest_path, config, variant, blame_file):
    problems = []
    notes = []
    tree = ET.parse(manifest_path)
    manifest = tree.getroot()
    package = manifest.get("package", "")

    allowed_permissions = {
        name.replace("${applicationId}", package): reason
        for name, reason in config.get("permissions", {}).items()
    }
    allowed_components = config.get("exportedComponents", {})

    declared_permissions = {
        element.get(ANDROID + "name"): element.get(ANDROID + "protectionLevel", "normal")
        for element in manifest.findall("permission")
    }

    requested = [element.get(ANDROID + "name") for tag in PERMISSION_TAGS for element in manifest.findall(tag)]
    for name in requested:
        if name not in allowed_permissions:
            problems.append(f"Requested permission not allowed in phase {config.get('phase')}: {name}")
            problems.extend("    " + line for line in blame_lines(blame_file, name))
            continue
        detail = ""
        if package and name.startswith(package + "."):
            level = declared_permissions.get(name)
            if level is None or "signature" not in level.split("|"):
                problems.append(f"App-defined permission {name} is not declared with protectionLevel signature")
            detail = f" [declared protectionLevel: {level}]"
        notes.append(f"Permission {name}{detail}: {allowed_permissions[name]}")
    for name in config.get("requiredPermissions", []):
        if name not in allowed_permissions:
            problems.append(f"Configuration error: required permission {name} has no reason under \"permissions\"")
        elif name not in requested:
            problems.append(f"Required permission not requested in phase {config.get('phase')}: {name}")

    application = manifest.find("application")
    if application is None:
        problems.append("The manifest has no <application> element")
        return problems, notes

    for tag in COMPONENT_TAGS:
        for element in application.findall(tag):
            name = element.get(ANDROID + "name", "")
            if name.startswith("."):
                name = package + name
            exported = element.get(ANDROID + "exported")
            has_filter = element.find("intent-filter") is not None
            if exported == "true" or (exported is None and has_filter):
                entry = allowed_components.get(name)
                if entry is None:
                    problems.append(f"Exported {tag} not allowed: {name}")
                    problems.extend("    " + line for line in blame_lines(blame_file, name))
                    continue
                required = entry.get("permission")
                actual = element.get(ANDROID + "permission")
                if required is not None and actual != required:
                    problems.append(f"Exported {tag} {name} must be protected by {required}, found {actual}")
                    continue
                protection = f" [android:permission: {actual}]" if actual else ""
                notes.append(f"Exported {tag} {name}{protection}: {entry.get('reason', '')}")

    if application.get(ANDROID + "allowBackup") != "false":
        problems.append('android:allowBackup must be "false"')
    if not application.get(ANDROID + "dataExtractionRules"):
        problems.append("android:dataExtractionRules is missing")
    if not application.get(ANDROID + "fullBackupContent"):
        problems.append("android:fullBackupContent is missing")
    if application.get(ANDROID + "usesCleartextTraffic") == "true":
        problems.append("Cleartext traffic is enabled")
    meta = {element.get(ANDROID + "name"): element.get(ANDROID + "value") for element in application.findall("meta-data")}
    for name, entry in config.get("requiredMetaData", {}).items():
        actual = meta.get(name)
        if actual != entry.get("value"):
            problems.append(f"Application meta-data {name} must be {entry.get('value')!r}, found {actual!r}")
        else:
            notes.append(f"Meta-data {name} = {actual}: {entry.get('reason', '')}")
    for attribute, entry in config.get("requiredApplicationAttributes", {}).items():
        actual = application.get(ANDROID + attribute)
        if actual != entry.get("value"):
            problems.append(f"Application attribute android:{attribute} must be {entry.get('value')!r}, found {actual!r}")
        else:
            notes.append(f"android:{attribute} = {actual}: {entry.get('reason', '')}")
    allowed_queries = config.get("allowedQueryActions", {})
    queried = []
    for queries in manifest.findall("queries"):
        for child in queries:
            if child.tag != "intent":
                problems.append(f"<queries> entry not allowed in phase {config.get('phase')}: <{child.tag}> {dict(child.attrib)}")
                continue
            actions = [element.get(ANDROID + "name") for element in child.findall("action")]
            others = [element.tag for element in child if element.tag != "action"]
            if len(actions) != 1 or others or actions[0] not in allowed_queries:
                problems.append(f"<queries> intent not allowed in phase {config.get('phase')}: actions {actions}, other elements {others}")
                continue
            queried.append(actions[0])
            notes.append(f"Query for intent action {actions[0]}: {allowed_queries[actions[0]]}")
    for action in config.get("requiredQueryActions", []):
        if action not in allowed_queries:
            problems.append(f"Configuration error: required query action {action} has no reason under \"allowedQueryActions\"")
        elif action not in queried:
            problems.append(f"Required <queries> intent action missing in phase {config.get('phase')}: {action}")

    if variant.lower() == "release" and application.get(ANDROID + "debuggable") == "true":
        problems.append("The release manifest is debuggable")

    return problems, notes


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--build-dir", required=True, type=pathlib.Path)
    parser.add_argument("--variant", default="debug")
    parser.add_argument("--config", required=True, type=pathlib.Path)
    parser.add_argument("--blame", type=pathlib.Path, default=None)
    args = parser.parse_args()

    config = json.loads(args.config.read_text(encoding="utf-8"))
    manifests = find_manifests(args.build_dir, args.variant)
    if not manifests:
        annotate("error", "TP-PRIV-01 manifest audit", [f"No merged {args.variant} manifest found under {args.build_dir}/intermediates"])
        return 1

    failed = False
    for path in manifests:
        problems, notes = audit(path, config, args.variant, args.blame)
        header = f"Merged manifest: {path}"
        if problems:
            failed = True
            annotate("error", "TP-PRIV-01 manifest audit failed", [header] + problems)
        else:
            annotate("notice", "TP-PRIV-01 manifest audit passed", [header] + (notes or ["No permissions requested."]))
        print(header)
        for line in problems + notes:
            print("  " + line)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
