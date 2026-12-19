"""Tests for tools/check_sheet_inset_coverage.py.

Run from the repository root:
    python3 -m unittest tools/test_check_sheet_inset_coverage.py
"""

import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import check_sheet_inset_coverage as cc

SHEET_FILE = "features/demo/src/main/kotlin/com/example/DemoSheet.kt"
TEST_FILE = "features/demo/src/test/kotlin/com/example/DemoSheetTest.kt"
OTHER_FILE = "features/other/src/main/kotlin/com/example/OtherSheet.kt"

SHEET_SOURCE = """
package com.example

@Composable
fun DemoSheet(onDismiss: () -> Unit) {
  AppModalBottomSheet(onDismissRequest = onDismiss) { Text("body") }
}
"""

TEST_SOURCE = """
package com.example

class DemoSheetTest {
  fun `demo clears the navigation bar`() {
    compose.renderSheetWithNavigationBar(24) { DemoSheet({}) }
    compose.assertLastElementClearsNavigationBar(compose.onNodeWithText("Save"), 24, "DemoSheet")
  }
}
"""


class CheckSheetInsetCoverageTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.exceptions = self.root / "config/sheet-inset-exceptions.txt"
        self.write(self.exceptions, "")

    def write(self, path, text):
        path = self.root / path if not Path(path).is_absolute() else Path(path)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")

    def errors(self):
        return cc.check(self.root)

    def test_covered_file_passes(self):
        self.write(SHEET_FILE, SHEET_SOURCE)
        self.write(TEST_FILE, TEST_SOURCE)
        self.assertEqual([], self.errors())

    def test_uncovered_file_fails_with_its_path(self):
        self.write(SHEET_FILE, SHEET_SOURCE)
        problems = self.errors()
        self.assertEqual(1, len(problems), problems)
        self.assertIn(SHEET_FILE, problems[0])

    def test_exception_allows_an_uncovered_file(self):
        self.write(SHEET_FILE, SHEET_SOURCE)
        self.write(self.exceptions, f"{SHEET_FILE} #548\n")
        self.assertEqual([], self.errors())

    def test_stale_exception_for_a_covered_file_fails(self):
        self.write(SHEET_FILE, SHEET_SOURCE)
        self.write(TEST_FILE, TEST_SOURCE)
        self.write(self.exceptions, f"{SHEET_FILE} #548\n")
        problems = self.errors()
        self.assertEqual(1, len(problems), problems)
        self.assertIn("stale", problems[0])
        self.assertIn("covered", problems[0])

    def test_stale_exception_for_a_file_without_the_sheet_call_fails(self):
        self.write(OTHER_FILE, "package com.example\n\nfun other() = Unit\n")
        self.write(self.exceptions, f"{OTHER_FILE} #549\n")
        problems = self.errors()
        self.assertEqual(1, len(problems), problems)
        self.assertIn("stale", problems[0])
        self.assertIn("no longer calls", problems[0])

    def test_private_sheet_composable_is_not_coverage(self):
        self.write(
            SHEET_FILE,
            """
            package com.example

            @Composable
            private fun HiddenSheet(onDismiss: () -> Unit) {
              AppModalBottomSheet(onDismissRequest = onDismiss) { Text("body") }
            }
            """,
        )
        self.write(TEST_FILE, TEST_SOURCE)
        problems = self.errors()
        self.assertEqual(1, len(problems), problems)
        self.assertIn("no public or internal sheet composable", problems[0])

    def test_comment_and_string_mentions_do_not_count(self):
        self.write(
            SHEET_FILE,
            """
            package com.example

            // AppModalBottomSheet(onDismissRequest = {})
            val name = "AppModalBottomSheet("
            """,
        )
        self.assertEqual([], self.errors())

    def test_helper_mention_in_a_comment_does_not_count(self):
        self.write(SHEET_FILE, SHEET_SOURCE)
        self.write(
            TEST_FILE,
            """
            package com.example

            // assertLastElementClearsNavigationBar(node, 24)
            class DemoSheetTest
            """,
        )
        problems = self.errors()
        self.assertEqual(1, len(problems), problems)
        self.assertIn(SHEET_FILE, problems[0])

    def test_malformed_exception_line_is_reported(self):
        self.write(SHEET_FILE, SHEET_SOURCE)
        self.write(self.exceptions, f"{SHEET_FILE} without an issue\n")
        problems = self.errors()
        self.assertTrue(any("expected '<path> #<issue>'" in p for p in problems), problems)


if __name__ == "__main__":
    unittest.main()
