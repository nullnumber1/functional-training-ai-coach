"""Tests for tools/check_golden_locales.py.

Run from the repository root:
    python3 -m unittest tools/test_check_golden_locales.py
"""

import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().with_name("check_golden_locales.py")


class CheckGoldenLocalesTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.root = Path(self._tmp.name)
        self.shots = self.root / "module" / "src" / "test" / "screenshots"
        self.shots.mkdir(parents=True)
        self.allow = self.root / "allow.txt"
        self.allow.write_text("# no exceptions\n", encoding="utf-8")

    def tearDown(self):
        self._tmp.cleanup()

    def write_golden(self, name, data):
        (self.shots / name).write_bytes(data)

    def run_script(self):
        return subprocess.run(
            [sys.executable, str(SCRIPT), "--root", str(self.root), "--allow", str(self.allow)],
            capture_output=True,
            text=True,
        )

    def test_identical_pair_fails_and_is_reported(self):
        self.write_golden("screen_ru_font_2.png", b"same bytes")
        self.write_golden("screen_en_font_2.png", b"same bytes")
        result = self.run_script()
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        expected = (
            "module/src/test/screenshots/screen_ru_font_2.png == "
            "module/src/test/screenshots/screen_en_font_2.png"
        )
        self.assertIn(expected, result.stdout)

    def test_every_identical_pair_is_listed(self):
        self.write_golden("first_ru_font_2.png", b"same")
        self.write_golden("first_en_font_2.png", b"same")
        self.write_golden("second_ru.png", b"same too")
        self.write_golden("second_en.png", b"same too")
        result = self.run_script()
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        prefix = "module/src/test/screenshots/"
        self.assertIn(f"{prefix}first_ru_font_2.png == {prefix}first_en_font_2.png", result.stdout)
        self.assertIn(f"{prefix}second_ru.png == {prefix}second_en.png", result.stdout)

    def test_differing_pair_passes(self):
        self.write_golden("screen_ru_font_2.png", b"russian pixels")
        self.write_golden("screen_en_font_2.png", b"english pixels")
        result = self.run_script()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_trailing_locale_token_is_paired(self):
        self.write_golden("screen_ru.png", b"same")
        self.write_golden("screen_en.png", b"same")
        result = self.run_script()
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        prefix = "module/src/test/screenshots/"
        self.assertIn(f"{prefix}screen_ru.png == {prefix}screen_en.png", result.stdout)

    def test_ambiguous_locale_tokens_are_ignored(self):
        self.write_golden("screen_ru_en.png", b"same")
        self.write_golden("screen_en_ru.png", b"same")
        result = self.run_script()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_file_without_twin_is_ignored(self):
        self.write_golden("screen_ru_font_2.png", b"lonely")
        result = self.run_script()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_partial_locale_token_is_not_paired(self):
        self.write_golden("screen_russian_font_2.png", b"same")
        self.write_golden("screen_english_font_2.png", b"same")
        result = self.run_script()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_allow_list_suppresses_identical_pair(self):
        self.write_golden("screen_ru_font_2.png", b"same")
        self.write_golden("screen_en_font_2.png", b"same")
        self.allow.write_text("screen_ru_font_2.png # no text on this screen\n", encoding="utf-8")
        result = self.run_script()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_files_outside_screenshots_dir_are_ignored(self):
        assets = self.root / "module" / "src" / "main" / "res"
        assets.mkdir(parents=True)
        (assets / "icon_ru.png").write_bytes(b"same")
        (assets / "icon_en.png").write_bytes(b"same")
        result = self.run_script()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_identical_locale_free_twin_fails(self):
        self.write_golden("x_ru_light.png", b"same bytes")
        self.write_golden("x_light.png", b"same bytes")
        result = self.run_script()
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        prefix = "module/src/test/screenshots/"
        self.assertIn(f"{prefix}x_ru_light.png == {prefix}x_light.png", result.stdout)

    def test_identical_en_token_twin_still_fails(self):
        self.write_golden("x_ru.png", b"same bytes")
        self.write_golden("x_en.png", b"same bytes")
        result = self.run_script()
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        prefix = "module/src/test/screenshots/"
        self.assertIn(f"{prefix}x_ru.png == {prefix}x_en.png", result.stdout)

    def test_differing_locale_free_twin_passes(self):
        self.write_golden("x_ru_light.png", b"russian pixels")
        self.write_golden("x_light.png", b"english pixels")
        result = self.run_script()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_locale_free_file_without_ru_twin_is_ignored(self):
        self.write_golden("x_light.png", b"lonely")
        result = self.run_script()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_both_twins_are_checked(self):
        self.write_golden("x_ru.png", b"same")
        self.write_golden("x_en.png", b"same")
        self.write_golden("x.png", b"same")
        result = self.run_script()
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        prefix = "module/src/test/screenshots/"
        self.assertIn(f"{prefix}x_ru.png == {prefix}x_en.png", result.stdout)
        self.assertIn(f"{prefix}x_ru.png == {prefix}x.png", result.stdout)

    def test_only_the_identical_twin_is_reported(self):
        self.write_golden("x_ru.png", b"same")
        self.write_golden("x_en.png", b"same")
        self.write_golden("x.png", b"different")
        result = self.run_script()
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        prefix = "module/src/test/screenshots/"
        self.assertIn(f"{prefix}x_ru.png == {prefix}x_en.png", result.stdout)
        self.assertNotIn(f"{prefix}x_ru.png == {prefix}x.png", result.stdout)

    def test_allow_list_suppresses_locale_free_twin(self):
        self.write_golden("x_ru_light.png", b"same")
        self.write_golden("x_light.png", b"same")
        self.allow.write_text("x_ru_light.png # TODO escaped\n", encoding="utf-8")
        result = self.run_script()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)


if __name__ == "__main__":
    unittest.main()
