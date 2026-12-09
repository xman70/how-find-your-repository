#!/usr/bin/env python3
"""TEST_PLAN TP-PRIV-02: check resolved runtime dependencies against a deny-list.

Reads the output of `./gradlew :app:dependencies --configuration <name>RuntimeClasspath`
and fails when a resolved module matches an entry of the deny-list (rule R-6: no
analytics, crash-reporting, advertising or remote-configuration SDKs).

Usage:
  python3 -I scripts/audit_dependencies.py --denylist config/dependency-denylist.txt \
      ci-logs/deps-releaseRuntimeClasspath.txt [more reports...]
"""

import argparse
import pathlib
import re
import sys

LINE = re.compile(r"[+\\]--- ([A-Za-z0-9_.\-]+):([A-Za-z0-9_.\-]+)(?::([^\s]+))?(?: -> ([^\s]+))?")


def escape_data(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def load_denylist(path):
    entries = []
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if ":" in line:
            group, artifact = line.split(":", 1)
            entries.append((group, artifact))
        else:
            entries.append((line, None))
    return entries


def denied(group, artifact, entries):
    for denied_group, artifact_prefix in entries:
        group_match = group == denied_group or group.startswith(denied_group + ".")
        if not group_match:
            continue
        if artifact_prefix is None:
            return True
        if group == denied_group and artifact.startswith(artifact_prefix):
            return True
    return False


def parse_report(path):
    modules = {}
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        match = LINE.search(line)
        if not match:
            continue
        group, artifact, declared, resolved = match.groups()
        version = resolved or declared or "?"
        modules[(group, artifact)] = version
    return modules


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--denylist", required=True, type=pathlib.Path)
    parser.add_argument("reports", nargs="+", type=pathlib.Path)
    args = parser.parse_args()

    entries = load_denylist(args.denylist)
    failed = False
    for report in args.reports:
        modules = parse_report(report)
        if not modules:
            print(f"::error title=TP-PRIV-02 dependency audit::" + escape_data(f"No modules found in {report}; is it a Gradle dependencies report?"))
            failed = True
            continue
        matches = sorted(f"{g}:{a}:{v}" for (g, a), v in modules.items() if denied(g, a, entries))
        if matches:
            failed = True
            print("::error title=TP-PRIV-02 denied dependencies::" + escape_data("\n".join([str(report)] + matches)))
        else:
            groups = sorted({g for g, _ in modules})
            summary = [f"{report}: {len(modules)} modules from {len(groups)} groups; none denied.", "Groups: " + ", ".join(groups)]
            print("::notice title=TP-PRIV-02 dependency audit passed::" + escape_data("\n".join(summary)))
        print(f"{report}: {len(modules)} modules, {len(matches)} denied")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
