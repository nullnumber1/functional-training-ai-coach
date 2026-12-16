"""Tests for tools/check_plurals.py.

Run from the repository root:
    python3 -m unittest tools/test_check_plurals.py
"""

import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import check_plurals as cp


def plural(name, items):
    body = "".join(f'<item quantity="{q}">{text}</item>' for q, text in items)
    return f'<plurals name="{name}">{body}</plurals>'


class CheckPluralsTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.values = self.root / "feature/src/main/res/values"
        self.values_ru = self.root / "feature/src/main/res/values-ru"
        self.values.mkdir(parents=True)
        self.values_ru.mkdir(parents=True)

    def write(self, en=None, ru=None):
        if en is not None:
            (self.values / "strings.xml").write_text(f"<resources>{en}</resources>", encoding="utf-8")
        if ru is not None:
            (self.values_ru / "strings.xml").write_text(
                f"<resources>{ru}</resources>", encoding="utf-8"
            )

    def errors(self):
        return cp.check(self.root)

    def test_clean_module_passes(self):
        self.write(
            en=plural("count", [("one", "%d minute"), ("other", "%d minutes")]),
            ru=plural(
                "count",
                [
                    ("one", "%1$s минута"),
                    ("few", "%1$s минуты"),
                    ("many", "%1$s минут"),
                    ("other", "%1$s минуты"),
                ],
            ),
        )
        self.assertEqual([], self.errors())

    def test_rule_a_missing_ru_quantity_fails(self):
        self.write(
            en=plural("count", [("one", "%d minute"), ("other", "%d minutes")]),
            ru=plural(
                "count",
                [("one", "%1$d минута"), ("many", "%1$d минут"), ("other", "%1$d минуты")],
            ),
        )
        self.assertTrue(any("missing Russian quantities: few" in e for e in self.errors()))

    def test_rule_b_missing_en_quantity_fails(self):
        self.write(
            en=plural("count", [("one", "%d minute")]),
            ru=plural(
                "count",
                [
                    ("one", "%1$d минута"),
                    ("few", "%1$d минуты"),
                    ("many", "%1$d минут"),
                    ("other", "%1$d минуты"),
                ],
            ),
        )
        self.assertTrue(any("missing English quantities: other" in e for e in self.errors()))

    def test_rule_c_name_only_in_one_locale_fails(self):
        self.write(
            en=plural("en_only", [("one", "%d"), ("other", "%d")]),
            ru=plural(
                "ru_only",
                [("one", "%d"), ("few", "%d"), ("many", "%d"), ("other", "%d")],
            ),
        )
        errors = self.errors()
        self.assertTrue(any("en_only: missing Russian plural in values-ru" in e for e in errors))
        self.assertTrue(any("ru_only: missing English plural in values" in e for e in errors))

    def test_rule_d_placeholder_mismatch_fails(self):
        self.write(
            en=plural("count", [("one", "%1$d minute"), ("other", "%1$d minutes")]),
            ru=plural(
                "count",
                [
                    ("one", "%1$d минута"),
                    ("few", "%2$d минуты"),
                    ("many", "%1$d минут"),
                    ("other", "%1$d минуты"),
                ],
            ),
        )
        self.assertTrue(
            any("placeholder mismatch in few: ru [2] vs en other [1]" in e for e in self.errors())
        )

    def test_number_may_be_omitted_only_when_en_one_omits_it(self):
        self.write(
            en=plural("size", [("one", "small"), ("other", "%d large")]),
            ru=plural(
                "size",
                [("one", "маленький"), ("few", "маленькие"), ("many", "маленьких"), ("other", "маленькие")],
            ),
        )
        self.assertEqual([], self.errors())

        (self.values / "strings.xml").write_text(
            f"<resources>{plural('size', [('one', '%d small'), ('other', '%d large')])}</resources>",
            encoding="utf-8",
        )
        self.assertTrue(
            any("placeholder mismatch in one: ru [] vs en other [1]" in e for e in self.errors())
        )

    def test_positional_and_implicit_forms_are_equivalent(self):
        self.write(
            en=plural("count", [("one", "%d minute"), ("other", "%d minutes")]),
            ru=plural(
                "count",
                [
                    ("one", "%1$d минута"),
                    ("few", "%d минуты"),
                    ("many", "%1$s минут"),
                    ("other", "%1$d минуты"),
                ],
            ),
        )
        self.assertEqual([], self.errors())

    def test_multiple_plurals_are_all_checked(self):
        self.write(
            en=(
                plural("alpha", [("one", "%d item"), ("other", "%d items")])
                + plural("beta", [("one", "%d day"), ("other", "%d days")])
            ),
            ru=(
                plural(
                    "alpha",
                    [
                        ("one", "%1$d предмет"),
                        ("few", "%1$d предмета"),
                        ("many", "%1$d предметов"),
                        ("other", "%1$d предмета"),
                    ],
                )
                + plural(
                    "beta",
                    [
                        ("one", "%1$d день"),
                        ("few", "%1$d дня"),
                        ("many", "%1$d дней"),
                        ("other", "%1$d дня"),
                    ],
                )
            ),
        )
        self.assertEqual([], self.errors())

    def test_ru_d_for_en_s_fails(self):
        self.write(
            en=plural("budget", [("one", "%1$s token"), ("other", "%1$s tokens")]),
            ru=plural(
                "budget",
                [
                    ("one", "%1$d токен"),
                    ("few", "%1$d токена"),
                    ("many", "%1$d токенов"),
                    ("other", "%1$d токена"),
                ],
            ),
        )
        self.assertTrue(
            any(
                "placeholder mismatch in one: ru uses d at position 1 where en other uses s" in e
                for e in self.errors()
            )
        )


if __name__ == "__main__":
    unittest.main()
