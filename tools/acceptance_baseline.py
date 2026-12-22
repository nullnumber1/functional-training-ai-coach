#!/usr/bin/env python3
"""Run a branch's acceptance tests against the code the branch started from.

An acceptance test proves something only if it fails without the change. This script checks out the
merge base with main into a second directory, adds only the test files the branch has under
`src/test/**/acceptance/` (plus new test resources and fixtures) and runs just those classes there.
It reports facts per test and per compile error; it does not judge them and never fails the build.

Each set of acceptance files is run once: the result is stored on the runner by content hash and
reused for later runs of the same files. A run that was cancelled does not count.

Run from the repository root:
    python3 tools/acceptance_baseline.py --out <dir> --state <dir> [--limit <seconds>]

Output: `<out>/result.json`, and `<out>/gradle.log` when Gradle ran. A branch without acceptance
tests writes nothing.
"""

import argparse
import hashlib
import json
import os
import re
import shlex
import shutil
import signal
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
from pathlib import Path

VERSION = 1
KEEP_RESULTS = 300
ACCEPTANCE = re.compile(r"^(?P<module>.+?)/src/test/(?:.*/)?acceptance/.+")
FIXTURE = re.compile(r"^.+?/src/(?:test/resources|testFixtures)/.+")
PACKAGE = re.compile(r"^package\s+([\w.`]+)", re.M)
CLASS = re.compile(r"^(?:(?:public|internal|open|abstract|sealed|data)\s+)*class\s+(\w+)", re.M)
TEST_MARK = re.compile(r"@\w*Test\b")
COMPILE_ERROR = re.compile(r"^e: (?:file://)?(/.+?\.(?:kts?|java)):(\d+)(?::\d+)?:? (.*)$", re.M)
FAILED_TASK = re.compile(r"Execution failed for task '([^']+)'")
ASSERTION = re.compile(r"(?:AssertionError\w*|AssertionFailedError|ComparisonFailure|MultipleFailuresError)$")

FILTER_SCRIPT = """\
// Runs only the acceptance classes; the other tests of these modules are not needed here.
def classes = new groovy.json.JsonSlurper().parse(new File('@CLASSES@'))
gradle.projectsEvaluated {
  gradle.rootProject.allprojects { project ->
    project.tasks.withType(org.gradle.api.tasks.testing.Test).configureEach { test ->
      test.ignoreFailures = true
      test.filter.failOnNoMatchingTests = false
      classes.each { test.filter.includeTestsMatching(it) }
    }
  }
}
"""


def git(root, *args):
    return subprocess.run(
        ["git", "-C", str(root), *args], check=True, capture_output=True, text=True
    ).stdout


def branch_files(root, base):
    """(acceptance files as {path: blob}, new fixtures) the branch adds or changes on top of base."""
    fields = git(root, "diff", "--raw", "--no-abbrev", "--no-renames", "-z", base, "HEAD").split("\0")
    tests, fixtures = {}, []
    for meta, path in zip(fields[0::2], fields[1::2]):
        _old_mode, _new_mode, _old, blob, status = meta.lstrip(":").split()
        if status == "D" or path.lower().endswith(".png"):
            continue
        if ACCEPTANCE.match(path):
            tests[path] = blob
        elif status == "A" and FIXTURE.match(path):
            fixtures.append(path)
    return tests, fixtures


def content_hash(tests):
    """Identity of a set of acceptance files: sha256 of `<blob> <path>` lines sorted by path."""
    lines = "".join(f"{blob} {path}\n" for path, blob in sorted(tests.items()))
    return hashlib.sha256(lines.encode("utf-8")).hexdigest()


def test_classes(source):
    """Fully qualified top-level classes of a Kotlin file that declares tests."""
    if not TEST_MARK.search(source):
        return []
    package = PACKAGE.search(source)
    prefix = package.group(1).replace("`", "") + "." if package else ""
    return [prefix + name for name in CLASS.findall(source)]


def first_line(text):
    return next((line.strip() for line in (text or "").splitlines() if line.strip()), "")[:300]


def read_reports(root, module):
    """{outer class: [test results]} from the JUnit XML files of one module."""
    out = {}
    for report in sorted((root / module / "build/test-results").glob("*/TEST-*.xml")):
        try:
            cases = list(ET.parse(report).getroot().iter("testcase"))
        except (OSError, ET.ParseError):
            continue
        for case in cases:
            problem = case.find("failure")
            if problem is None:
                problem = case.find("error")
            result = {"name": case.get("name") or ""}
            if problem is not None:
                kind = problem.get("type") or ""
                result["outcome"] = "failed" if ASSERTION.search(kind) else "error"
                result["type"] = kind
                result["message"] = first_line(problem.get("message") or problem.text)
            else:
                result["outcome"] = "passed" if case.find("skipped") is None else "skipped"
            out.setdefault((case.get("classname") or "").split("$")[0], []).append(result)
    return out


def compile_errors(log, root):
    """[{file, line, message}] with paths relative to the checkout."""
    prefix = str(root) + "/"
    out = []
    for path, line, message in COMPILE_ERROR.findall(log):
        path = path[len(prefix):] if path.startswith(prefix) else path
        item = {"file": path, "line": int(line), "message": message.strip()[:300]}
        if item not in out:
            out.append(item)
    return out


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_name(path.name + ".tmp")
    tmp.write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    tmp.replace(path)


class Gradle:
    """Gradle in the second checkout, with one deadline for everything it runs."""

    def __init__(self, cwd, log, limit):
        self.cwd, self.log, self.deadline = cwd, log, time.monotonic() + limit
        self.process = None

    def run(self, *args):
        """Exit code, or None when the time limit was reached."""
        with self.log.open("ab") as log:
            self.process = subprocess.Popen(
                ["./gradlew", *args],
                cwd=self.cwd,
                stdin=subprocess.DEVNULL,
                stdout=log,
                stderr=subprocess.STDOUT,
                start_new_session=True,
            )
            try:
                return self.process.wait(timeout=max(1.0, self.deadline - time.monotonic()))
            except subprocess.TimeoutExpired:
                self.kill()
                return None

    def kill(self):
        if self.process is not None and self.process.poll() is None:
            os.killpg(self.process.pid, signal.SIGKILL)
            self.process.wait()

    def stop_daemon(self):
        """The daemon outlives its client, so a killed build has to be stopped explicitly."""
        subprocess.run(
            ["./gradlew", "--stop"], cwd=self.cwd, stdin=subprocess.DEVNULL, capture_output=True, timeout=60
        )


def measure(root, work, base, tests, fixtures, gradle_args, gradle):
    """Fill the second checkout and run the classes. Returns the fields of a finished result."""
    git(root, "worktree", "add", "--quiet", "--detach", str(work), base)
    git(work, "checkout", git(root, "rev-parse", "HEAD").strip(), "--", *tests, *fixtures)
    classes = []
    for path in sorted(tests):
        if path.endswith(".kt"):
            module = ACCEPTANCE.match(path).group("module")
            source = (work / path).read_text(encoding="utf-8")
            classes += [{"class": c, "module": module, "file": path} for c in test_classes(source)]
    modules = sorted({c["module"] for c in classes})
    missing = [m for m in modules if not (work / m / "build.gradle.kts").is_file()]
    tasks = [":" + m.replace("/", ":") + ":testDebugUnitTest" for m in modules if m not in missing]
    code = 0
    if tasks:
        names = [n for c in classes for n in (c["class"], c["class"] + "$*")]
        (gradle.log.parent / "classes.json").write_text(json.dumps(names), encoding="utf-8")
        script = gradle.log.parent / "acceptance-filter.init.gradle"
        script.write_text(
            FILTER_SCRIPT.replace("@CLASSES@", str(gradle.log.parent / "classes.json")), encoding="utf-8"
        )
        # One daemon at a time: the memory budget of the runner has room for a single Gradle daemon.
        gradle.stop_daemon()
        code = gradle.run(
            *gradle_args, "--init-script", str(script), "--max-workers=2", "-Playout.matrix=fast",
            "--continue", "--console=plain", *tasks,
        )
    log = gradle.log.read_text(encoding="utf-8", errors="replace") if gradle.log.exists() else ""
    errors = compile_errors(log, work)
    reports = {m: read_reports(work, m) for m in modules}
    for item in classes:
        item["tests"] = reports[item["module"]].get(item["class"], [])
    return {
        "status": "timeout" if code is None else "finished",
        "exit_code": code,
        "classes": classes,
        "compile_errors": errors,
        "failed_tasks": list(dict.fromkeys(FAILED_TASK.findall(log))),
        "missing_modules": missing,
    }


def prune(state):
    for old in sorted(state.glob("*.json"), key=lambda f: f.stat().st_mtime)[:-KEEP_RESULTS]:
        old.unlink()


def run(root, out, state, limit, main_ref="origin/main", gradle_args=()):
    """Returns the result, or None when the branch has no acceptance tests."""
    root, started = Path(root).resolve(), time.monotonic()
    base = git(root, "merge-base", main_ref, "HEAD").strip()
    tests, fixtures = branch_files(root, base)
    if not tests:
        return None
    key = content_hash(tests)
    stored = state / f"{key}.json"
    if stored.is_file():
        result = json.loads(stored.read_text(encoding="utf-8"))
        result["reused"] = True
        write_json(out / "result.json", result)
        return result

    result = {
        "version": VERSION, "hash": key, "base": base, "head": git(root, "rev-parse", "HEAD").strip(),
        "files": sorted(tests), "status": "interrupted",
    }
    # Kept only if the process dies without a chance to clean up, for example when memory runs out:
    # the next run then reports it instead of trying again.
    write_json(stored, result)
    out.mkdir(parents=True, exist_ok=True)
    scratch = Path(tempfile.mkdtemp(prefix="acceptance-baseline-", dir=os.environ.get("RUNNER_TEMP"))).resolve()
    work = scratch / "checkout"
    gradle = Gradle(work, scratch / "gradle.log", limit)
    try:
        result.update(measure(root, work, base, tests, fixtures, gradle_args, gradle))
        result["seconds"] = round(time.monotonic() - started)
        write_json(stored, result)
        write_json(out / "result.json", result)
    except BaseException:
        stored.unlink(missing_ok=True)
        raise
    finally:
        gradle.kill()
        if gradle.log.exists():
            shutil.copyfile(gradle.log, out / "gradle.log")
        if (work / "gradlew").exists():
            try:
                gradle.stop_daemon()
            except (OSError, subprocess.TimeoutExpired):
                pass
        shutil.rmtree(scratch, ignore_errors=True)
        git(root, "worktree", "prune")
        prune(state)
    return result


def summary(result):
    lines = [
        "### Acceptance tests without the change",
        "",
        f"Status: {result['status']}, {result.get('seconds', 0)} s"
        + (", reused" if result.get("reused") else ""),
        "",
    ]
    if result.get("classes"):
        lines += ["| Class | Failed | Error | Passed | Skipped |", "| --- | ---: | ---: | ---: | ---: |"]
        for item in result["classes"]:
            counts = [
                sum(t["outcome"] == outcome for t in item["tests"])
                for outcome in ("failed", "error", "passed", "skipped")
            ]
            lines.append(f"| {item['class'].split('.')[-1]} | " + " | ".join(map(str, counts)) + " |")
    if result.get("compile_errors"):
        lines += ["", f"Compile errors: {len(result['compile_errors'])}"]
    return "\n".join(lines) + "\n"


def cancelled(signum, _frame):
    raise SystemExit(128 + signum)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--state", type=Path, required=True)
    parser.add_argument("--limit", type=int, default=780, help="time limit in seconds")
    args = parser.parse_args(argv)
    for sig in (signal.SIGINT, signal.SIGTERM):
        signal.signal(sig, cancelled)
    result = run(
        Path.cwd(), args.out.resolve(), args.state.resolve(), args.limit,
        gradle_args=shlex.split(os.environ.get("GRADLE_ARGS", "")),
    )
    text = summary(result) if result else "No acceptance tests in this branch.\n"
    print(text)
    if result and os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as f:
            f.write(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
