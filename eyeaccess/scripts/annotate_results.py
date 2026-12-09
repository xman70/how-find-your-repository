#!/usr/bin/env python3
"""Turn Gradle, test and lint results into GitHub Actions annotations.

Annotations are visible on the workflow run page and through the GitHub checks API, so a
reviewer can see why a build failed, and how many tests ran, without opening the full log.
GitHub shows at most 10 error and 10 warning annotations per step, so findings are
grouped into a few annotations and each mode runs in its own workflow step.

Usage:
  python3 -I scripts/annotate_results.py log   --root <checkout root> ci-logs/gradle.log
  python3 -I scripts/annotate_results.py tests --root <checkout root> <project dir>
  python3 -I scripts/annotate_results.py lint  --root <checkout root> <project dir>

The exit status is always 0: this script reports; the build steps decide pass or fail.
"""

import argparse
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

MAX_LINES = 80
FULL_FAILURE_LINES = 600
KOTLIN_DIAGNOSTIC = re.compile(r"^(e|w): (?:file://)?(/[^:]+\.kts?):(\d+):(\d+) (.*)$")
FAILED_TASK = re.compile(r"^> Task (\S+) FAILED")
AAPT_ERROR = re.compile(r"(ERROR|error):.*")


def escape_data(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def escape_property(text):
    return escape_data(text).replace(":", "%3A").replace(",", "%2C")


def emit(level, title, lines, file=None, line=None):
    properties = [f"title={escape_property(title)}"]
    if file:
        properties.insert(0, f"file={escape_property(file)}")
        if line:
            properties.insert(1, f"line={line}")
    body = list(lines)
    if len(body) > MAX_LINES:
        body = body[:MAX_LINES] + [f"... {len(lines) - MAX_LINES} more lines"]
    print(f"::{level} {','.join(properties)}::{escape_data(chr(10).join(body))}")


def relative(path, root):
    try:
        return pathlib.Path(path).resolve().relative_to(root).as_posix()
    except ValueError:
        return path


def annotate_log(log_path, root):
    if not log_path.is_file():
        emit("warning", "Gradle log missing", [f"{log_path} was not written."])
        return
    lines = log_path.read_text(encoding="utf-8", errors="replace").splitlines()

    errors, warnings = [], []
    for text in lines:
        match = KOTLIN_DIAGNOSTIC.match(text)
        if match:
            kind, path, line_no, column, message = match.groups()
            entry = (relative(path, root), int(line_no), int(column), message)
            (errors if kind == "e" else warnings).append(entry)

    for path, line_no, column, message in errors[:6]:
        emit("error", "Kotlin compile error", [f"{path}:{line_no}:{column} {message}"], file=path, line=line_no)
    if errors:
        emit("error", f"Kotlin compile errors ({len(errors)})", [f"{p}:{l}:{c} {m}" for p, l, c, m in errors])
    if warnings:
        emit("warning", f"Kotlin compiler warnings ({len(warnings)})", [f"{p}:{l}:{c} {m}" for p, l, c, m in warnings])

    failed_tasks = [m.group(1) for m in (FAILED_TASK.match(t) for t in lines) if m]
    went_wrong = []
    for index, text in enumerate(lines):
        if text.strip() == "* What went wrong:":
            for following in lines[index + 1:]:
                if following.startswith("* Try:") or following.startswith("* Exception is:"):
                    break
                went_wrong.append(following)
            went_wrong.append("")
    other_errors = [t.strip() for t in lines if AAPT_ERROR.search(t) and not KOTLIN_DIAGNOSTIC.match(t)]

    if failed_tasks or went_wrong:
        body = ["Failed tasks: " + (", ".join(failed_tasks) or "none reported"), ""] + went_wrong
        if other_errors:
            body += ["Other error lines:"] + other_errors[:30]
        emit("error", "Gradle build failed", body)

    summary = [t for t in lines if t.startswith("BUILD SUCCESSFUL") or t.startswith("BUILD FAILED")]
    executed = [t for t in lines if re.match(r"^\d+ actionable tasks?:", t)]
    if summary:
        emit("notice", "Gradle result", summary + executed)


def annotate_tests(project, root):
    reports = sorted(p for p in project.rglob("TEST-*.xml") if "/build/" in p.as_posix())
    if not reports:
        emit("warning", "No test results", [f"No TEST-*.xml under {project}"])
        return
    totals = {}
    failures = []
    full_failures = []
    skips = []
    for report in reports:
        try:
            suite = ET.parse(report).getroot()
        except ET.ParseError as error:
            emit("warning", "Unreadable test report", [f"{relative(report, root)}: {error}"])
            continue
        suites = [suite] if suite.tag == "testsuite" else suite.findall("testsuite")
        key = relative(report.parent, root)
        for s in suites:
            counts = totals.setdefault(key, [0, 0, 0, 0])
            counts[0] += int(s.get("tests", 0))
            counts[1] += int(s.get("failures", 0))
            counts[2] += int(s.get("errors", 0))
            counts[3] += int(s.get("skipped", 0))
            for case in s.findall("testcase"):
                skipped = case.find("skipped")
                if skipped is not None:
                    reason = (skipped.get("message") or skipped.text or "no reason recorded").strip().splitlines()[:3]
                    skips.append([f"{case.get('classname')}.{case.get('name')} ({key})"] + ["    " + r for r in reason])
                problem = case.find("failure")
                if problem is None:
                    problem = case.find("error")
                if problem is not None:
                    name = f"{case.get('classname')}.{case.get('name')} ({key})"
                    full = (problem.text or problem.get("message") or "").strip().splitlines()
                    detail = (problem.get("message") or problem.text or "").strip().splitlines()[:12]
                    failures.append([name] + ["    " + d for d in detail])
                    full_failures.append((name, full))

    lines = [f"{dir_}: {t} tests, {f} failures, {e} errors, {s} skipped" for dir_, (t, f, e, s) in sorted(totals.items())]
    grand = [sum(v[i] for v in totals.values()) for i in range(4)]
    lines.append(f"TOTAL: {grand[0]} tests, {grand[1]} failures, {grand[2]} errors, {grand[3]} skipped")
    emit("notice" if not failures else "error", "Test results", lines)
    if skips:
        # A skipped test is not a pass: list each one with the reason its assumption gave.
        emit("warning", "Skipped tests", [line for skip in skips[:20] for line in skip])
    for failure in failures[:8]:
        emit("error", "Test failure", failure)
    # Annotations keep only the first lines. The full text of each failure goes to the job
    # log, which can be read without downloading the artifacts. Each line gets a "| " prefix
    # so that no line of test output can start a workflow command.
    for name, full in full_failures:
        print(f"::group::Full failure text: {escape_data(name)}")
        shown = full[:FULL_FAILURE_LINES]
        print("\n".join("| " + line for line in shown))
        if len(full) > FULL_FAILURE_LINES:
            print(f"... {len(full) - FULL_FAILURE_LINES} more lines")
        print("::endgroup::")


def annotate_lint(project, root):
    reports = sorted(p for p in project.rglob("lint-results-*.xml") if "/build/reports/" in p.as_posix())
    if not reports:
        emit("warning", "No lint results", [f"No lint-results-*.xml under {project}"])
        return
    errors, warnings = [], []
    for report in reports:
        try:
            issues = ET.parse(report).getroot().findall("issue")
        except ET.ParseError as error:
            emit("warning", "Unreadable lint report", [f"{relative(report, root)}: {error}"])
            continue
        for issue in issues:
            location = issue.find("location")
            where = ""
            if location is not None:
                where = f"{relative(location.get('file', ''), root)}:{location.get('line', '?')}"
            text = f"[{issue.get('id')}] {where} {issue.get('message')}"
            if issue.get("severity") in ("Error", "Fatal"):
                errors.append(text)
            else:
                warnings.append(text)
    files = ", ".join(relative(r, root) for r in reports)
    if errors:
        emit("error", f"Lint errors ({len(errors)})", [files] + errors)
    if warnings:
        emit("warning", f"Lint warnings ({len(warnings)})", [files] + warnings)
    if not errors and not warnings:
        emit("notice", "Lint", [files, "No issues."])


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("mode", choices=["log", "tests", "lint"])
    parser.add_argument("--root", type=pathlib.Path, default=pathlib.Path("."))
    parser.add_argument("target", type=pathlib.Path)
    args = parser.parse_args()
    root = args.root.resolve()
    if args.mode == "log":
        annotate_log(args.target, root)
    elif args.mode == "tests":
        annotate_tests(args.target.resolve(), root)
    else:
        annotate_lint(args.target.resolve(), root)
    return 0


if __name__ == "__main__":
    sys.exit(main())
