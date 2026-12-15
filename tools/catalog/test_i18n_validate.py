"""Tests for tools/catalog/i18n_validate.py.

Run from the repository root:
    python3 -m unittest tools/catalog/test_i18n_validate.py
    python3 -m unittest discover -s tools/catalog
"""

import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import i18n_validate as val


def base_sources():
    return {
        "fm-2019": {"title": "Правила ФМ", "url": "https://example.invalid/fm", "license": "official-document"},
        "wp-plank": {"title": "Википедия: Планка", "url": "https://example.invalid/wp", "license": "CC BY-SA 4.0"},
        "kfu-a": {"title": "КФУ-А", "url": "https://example.invalid/kfu", "license": "terms-only"},
        "composed": {"title": "Собрано из глоссария", "url": "", "license": "glossary"},
    }


def base_glossary():
    return {
        "categories": ["equipment", "movement", "function_word"],
        "abbreviations": [{"term": "V", "forms": ["V"], "source": "kfu-a"}],
        "terms": [
            {"term": "жим", "category": "movement", "source": "kfu-a", "forms": ["жим"]},
            {"term": "штанга", "category": "equipment", "source": "fm-2019", "forms": ["штанги"]},
            {"term": "V-образная", "category": "equipment", "source": "kfu-a", "forms": ["v-образной"]},
        ],
    }


def base_ru():
    return {
        "ex_open": {
            "name": "Трастеры",
            "instructions": ["Присесть и выжать."],
            "source": {"name": "fm-2019", "text": "fm-2019", "text_mode": "official"},
        },
        "ex_comp": {
            "name": "Жим штанги",
            "instructions": [],
            "source": {"name": "composed", "text": None, "text_mode": "none"},
        },
    }


class I18nValidateTest(unittest.TestCase):
    def test_valid_dataset_passes(self):
        errors = val.validate_data({"ex_open", "ex_comp"}, base_ru(), base_sources(), base_glossary())
        self.assertEqual([], errors)

    def test_rejects_missing_and_extra_ids(self):
        errors = val.validate_data({"ex_open", "ex_missing"}, base_ru(), base_sources(), base_glossary())
        self.assertTrue(any("missing 1 catalog ids" in e for e in errors))
        self.assertTrue(any("unknown ids" in e for e in errors))

    def test_rejects_composed_word_outside_glossary(self):
        ru = base_ru()
        ru["ex_comp"]["name"] = "Жим несуществующий"
        errors = val.validate_data({"ex_open", "ex_comp"}, ru, base_sources(), base_glossary())
        self.assertTrue(any("not in glossary" in e for e in errors))

    def test_rejects_disallowed_latin_and_allows_glossary_abbreviation(self):
        ru = base_ru()
        ru["ex_comp"]["name"] = "Жим V-образной"
        self.assertEqual([], val.validate_data({"ex_open", "ex_comp"}, ru, base_sources(), base_glossary()))

        ru["ex_comp"]["name"] = "Жим EZ"
        errors = val.validate_data({"ex_open", "ex_comp"}, ru, base_sources(), base_glossary())
        self.assertTrue(any("disallowed Latin 'EZ'" in e for e in errors))

    def test_rejects_instructions_when_none_and_empty_when_official(self):
        ru = base_ru()
        ru["ex_comp"]["instructions"] = ["Перевод модели."]
        errors = val.validate_data({"ex_open", "ex_comp"}, ru, base_sources(), base_glossary())
        self.assertTrue(any("must be empty when text_mode is 'none'" in e for e in errors))

        ru2 = base_ru()
        ru2["ex_open"]["instructions"] = []
        errors2 = val.validate_data({"ex_open", "ex_comp"}, ru2, base_sources(), base_glossary())
        self.assertTrue(any("must be non-empty for text_mode 'official'" in e for e in errors2))

    def test_rejects_closed_source_as_step_source(self):
        ru = base_ru()
        ru["ex_open"]["source"] = {"name": "kfu-a", "text": "kfu-a", "text_mode": "official"}
        errors = val.validate_data({"ex_open", "ex_comp"}, ru, base_sources(), base_glossary())
        self.assertTrue(any("expected 'official-document'" in e for e in errors))

    def test_rejects_unicode_markup_and_ellipsis(self):
        ru = base_ru()
        ru["ex_open"]["name"] = "Трастеры…"
        ru["ex_open"]["instructions"] = ["Шаг 1 → шаг 2"]
        errors = val.validate_data({"ex_open", "ex_comp"}, ru, base_sources(), base_glossary())
        self.assertTrue(any("forbidden markup ['…']" in e for e in errors))
        self.assertTrue(any("forbidden markup ['→']" in e for e in errors))

    def test_whitelisted_latin_brand_in_name(self):
        glossary = json.loads(val.DEFAULT_GLOSSARY.read_text(encoding="utf-8"))
        sources = json.loads(val.DEFAULT_SOURCES.read_text(encoding="utf-8"))

        for brand in ("Concept2", "SkiErg", "Echo Bike", "Air Runner"):
            with self.subTest(brand=brand):
                ru = {
                    "brand": {
                        "name": brand,
                        "instructions": [],
                        "source": {"name": "fm-2019", "text": None, "text_mode": "none"},
                    }
                }
                self.assertEqual([], val.validate_data({"brand"}, ru, sources, glossary))

        composed = {
            "brand": {
                "name": "SkiErg (калории)",
                "instructions": [],
                "source": {"name": "composed", "text": None, "text_mode": "none"},
            }
        }
        self.assertEqual([], val.validate_data({"brand"}, composed, sources, glossary))


if __name__ == "__main__":
    unittest.main()
