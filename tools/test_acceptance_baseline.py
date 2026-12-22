"""Tests for tools/acceptance_baseline.py.

Run from the repository root:
    python3 -m unittest tools/test_acceptance_baseline.py
"""

import json
import os
import re
import shutil
import signal
import subprocess
import sys
import tempfile
import time
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import acceptance_baseline as ab

FOO = "features/foo/src/test/kotlin/x/acceptance/FooAcceptanceTest.kt"
HELPER = "features/foo/src/test/kotlin/x/acceptance/Helper.kt"
KT = "package x.acceptance\n\nclass FooAcceptanceTest {\n  @Test fun a() {}\n}\n"

# Stands in for ./gradlew: records its arguments, then behaves as the MODE file says.
GRADLEW = """#!/bin/sh
echo "$@" >> "$FAKE/calls"
[ "$1" = "--stop" ] && exit 0
find . -name '*.kt' | sort > "$FAKE/tree"
. "$FAKE/mode"
"""

REPORT = """<testsuite name="x">
<testcase name="red" classname="x.acceptance.FooAcceptanceTest">
<failure message="expected 2&#10;more" type="java.lang.AssertionError">at x</failure></testcase>
<testcase name="broken" classname="x.acceptance.FooAcceptanceTest">
<failure message="boom" type="java.lang.IllegalStateException">at x</failure></testcase>
<testcase name="green" classname="x.acceptance.FooAcceptanceTest$Nested"/>
<testcase name="off" classname="x.acceptance.FooAcceptanceTest"><skipped/></testcase>
</testsuite>"""


WORKFLOW = Path(ab.__file__).resolve().parents[1] / ".github/workflows/ci.yml"


def step_command():
    """The command of the CI step, so that the tests start the script the way the runner does."""
    step = WORKFLOW.read_text(encoding="utf-8").split("id: acceptance_baseline\n", 1)[1]
    return " ".join(re.search(r"run: >-\n((?: {10}\S.*\n)+)", step).group(1).split())


class AcceptanceBaselineTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.tmp = Path(tmp.name).resolve()
        self.root, self.out, self.state = self.tmp / "repo", self.tmp / "acceptance-baseline", self.tmp / "cache/acceptance-baseline"
        self.fake = self.tmp / "fake"
        self.fake.mkdir()
        self.root.mkdir()
        old = {k: os.environ.get(k) for k in ("FAKE", "RUNNER_TEMP", "RUNNER_TOOL_CACHE")}
        self.addCleanup(lambda: [os.environ.pop(k, None) if v is None else os.environ.update({k: v})
                                 for k, v in old.items()])
        os.environ.update(FAKE=str(self.fake), RUNNER_TEMP=str(self.tmp), RUNNER_TOOL_CACHE=str(self.tmp / "cache"))
        self.git("init", "-q", "-b", "main")
        self.write("gradlew", GRADLEW)
        (self.root / "gradlew").chmod(0o755)
        self.write("features/foo/build.gradle.kts", "")
        self.write("features/foo/src/main/Foo.kt", "old")
        self.commit()
        self.git("switch", "-q", "-c", "work")
        self.mode("exit 0")

    def git(self, *args):
        subprocess.run(["git", "-C", str(self.root), "-c", "user.name=t", "-c", "user.email=t@t", *args],
                       check=True, capture_output=True)

    def write(self, path, text):
        file = self.root / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text, encoding="utf-8")

    def commit(self):
        self.git("add", "-A")
        self.git("commit", "-q", "-m", "x")

    def mode(self, script):
        (self.fake / "mode").write_text(script, encoding="utf-8")

    def branch(self, **extra):
        self.write(FOO, KT)
        self.write(HELPER, "package x.acceptance\n\nfun help() = 1\n")
        self.write("features/foo/src/main/Foo.kt", "new")
        self.write("features/foo/src/test/kotlin/x/FooUnitTest.kt", "class FooUnitTest")
        self.commit()

    def run_it(self, limit=30):
        return ab.run(self.root, self.out, self.state, limit, main_ref="main", gradle_args=["--build-cache"])

    def calls(self):
        file = self.fake / "calls"
        return [c for c in file.read_text().splitlines() if c != "--stop"] if file.exists() else []

    def test_branch_without_acceptance_tests_does_nothing(self):
        self.write("features/foo/src/main/Foo.kt", "new")
        self.commit()
        self.assertIsNone(self.run_it())
        self.assertFalse(self.out.exists())
        self.assertEqual(self.calls(), [])

    def test_only_acceptance_files_are_added_to_the_base(self):
        self.branch()
        self.mode('cat features/foo/src/main/Foo.kt > "$FAKE/main"')
        result = self.run_it()
        tree = (self.fake / "tree").read_text().split()
        self.assertEqual(tree, ["./features/foo/src/main/Foo.kt", "./" + FOO, "./" + HELPER])
        self.assertEqual((self.fake / "main").read_text(), "old")
        self.assertEqual(result["files"], [FOO, HELPER])
        self.assertEqual([c["class"] for c in result["classes"]], ["x.acceptance.FooAcceptanceTest"])
        self.assertEqual(len(self.calls()), 1)
        self.assertIn("--build-cache", self.calls()[0])
        self.assertTrue(self.calls()[0].endswith(":features:foo:testDebugUnitTest"))
        self.assertIn("--max-workers=2", self.calls()[0])

    def test_outcomes_come_from_the_reports(self):
        self.branch()
        (self.fake / "report.xml").write_text(REPORT, encoding="utf-8")
        self.mode('d=features/foo/build/test-results/testDebugUnitTest; mkdir -p $d; '
                  'cp "$FAKE/report.xml" $d/TEST-x.xml; exit 0')
        tests = self.run_it()["classes"][0]["tests"]
        self.assertEqual([(t["name"], t["outcome"]) for t in tests],
                         [("red", "failed"), ("broken", "error"), ("green", "passed"), ("off", "skipped")])
        self.assertEqual(tests[0]["message"], "expected 2")
        saved = json.loads((self.out / "result.json").read_text())
        self.assertEqual((saved["status"], saved["version"]), ("finished", 1))

    def test_compile_errors_are_relative_to_the_checkout(self):
        self.branch()
        self.mode(f'echo "e: file://$PWD/{FOO}:4:9 Unresolved reference \'bar\'."\n'
                  'echo "Execution failed for task \':features:foo:compileDebugUnitTestKotlin\'."\nexit 1')
        result = self.run_it()
        self.assertEqual(result["compile_errors"],
                         [{"file": FOO, "line": 4, "message": "Unresolved reference 'bar'."}])
        self.assertEqual(result["failed_tasks"], [":features:foo:compileDebugUnitTestKotlin"])
        self.assertEqual((result["status"], result["exit_code"]), ("finished", 1))
        self.assertTrue((self.out / "gradle.log").is_file())

    def test_same_files_run_once(self):
        self.branch()
        first = self.run_it()
        self.write("features/foo/src/main/Foo.kt", "newer")
        self.commit()
        again = self.run_it()
        self.assertEqual(len(self.calls()), 1)
        self.assertTrue(again["reused"])
        self.assertEqual(again["hash"], first["hash"])
        self.write(FOO, KT + "// changed\n")
        self.commit()
        self.assertNotEqual(self.run_it()["hash"], first["hash"])
        self.assertEqual(len(self.calls()), 2)

    def test_time_limit(self):
        self.branch()
        self.mode("sleep 30")
        started = time.monotonic()
        result = self.run_it(limit=1)
        self.assertLess(time.monotonic() - started, 15)
        self.assertEqual(result["status"], "timeout")
        self.assertTrue(self.run_it()["reused"])   # one attempt per set of files

    def test_killed_process_is_reported_and_not_repeated(self):
        self.branch()
        self.start_and_signal(signal.SIGKILL)
        result = self.run_it()
        self.assertEqual((result["status"], result["reused"]), ("interrupted", True))

    def test_cancelled_run_does_not_count(self):
        self.branch()
        for sig in (signal.SIGINT, signal.SIGTERM):   # the runner sends them in this order
            with self.subTest(sig=sig):
                self.start_and_signal(sig)
                self.assertEqual(list(self.state.glob("*.json")), [])
                self.assertEqual(list(self.tmp.glob("acceptance-baseline-*")), [])
        self.mode("exit 0")
        self.assertEqual(self.run_it()["status"], "finished")

    def start_and_signal(self, sig):
        self.mode('touch "$FAKE/started"; sleep 30')
        self.git("update-ref", "refs/remotes/origin/main", "main")
        (self.fake / "started").unlink(missing_ok=True)
        (self.root / "tools").mkdir(exist_ok=True)
        shutil.copy(ab.__file__, self.root / "tools")
        step = self.tmp / "step.sh"
        step.write_text(step_command() + "\n", encoding="utf-8")
        process = subprocess.Popen(
            ["bash", "-e", str(step)], cwd=self.root, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        deadline = time.monotonic() + 30
        while not (self.fake / "started").exists():
            if process.poll() is not None or time.monotonic() > deadline:
                process.kill()
                self.fail(f"the script did not reach Gradle, exit code {process.poll()}")
            time.sleep(0.05)
        process.send_signal(sig)
        process.wait(timeout=20)
        subprocess.run(["pkill", "-f", str(self.fake)], check=False)

    def test_new_module_is_reported(self):
        path = "features/bar/src/test/kotlin/x/acceptance/BarAcceptanceTest.kt"
        self.write("features/bar/build.gradle.kts", "")
        self.write(path, KT.replace("Foo", "Bar"))
        self.commit()
        result = self.run_it()
        self.assertEqual(result["missing_modules"], ["features/bar"])
        self.assertEqual(self.calls(), [])

    def test_checkout_is_removed(self):
        self.branch()
        self.run_it()
        self.assertEqual(list(self.tmp.glob("acceptance-baseline-*")), [])
        listed = subprocess.run(["git", "-C", str(self.root), "worktree", "list"], capture_output=True, text=True)
        self.assertEqual(len(listed.stdout.splitlines()), 1)

    def test_hash_format_is_stable(self):
        """Readers of the artifact compute the same value from `git diff --raw`."""
        files = {"m/src/test/acceptance/B.kt": "bb", "m/src/test/acceptance/A.kt": "aa"}
        self.assertEqual(
            ab.content_hash(files), "61191eff8d9d722049079bcd34261d112bc72d513260b7602d5c18dc2e47bb89"
        )

    def test_summary(self):
        text = ab.summary({"status": "finished", "seconds": 5, "compile_errors": [{}], "classes": [
            {"class": "x.FooTest", "tests": [{"outcome": "failed"}, {"outcome": "passed"}]}]})
        self.assertIn("| FooTest | 1 | 0 | 1 | 0 |", text)
        self.assertIn("Compile errors: 1", text)


if __name__ == "__main__":
    unittest.main()
