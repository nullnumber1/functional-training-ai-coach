#!/usr/bin/env python3
"""Validates the Russian catalog i18n assets and glossary (issue #407).

Checks:
- 1-to-1 id coverage between `ru.json` and the bundled catalogs (`functional.json` +
  `free_exercise_db.json`);
- every entry has a valid `source` registered in `sources.json` and unique source titles;
- `instructions` is empty iff `text_mode == "none"`; non-empty steps require an open
  source (`official-document` for `official`, `CC BY-SA 4.0` for `cc-by-sa`);
- every word of a `composed` name is present in `tools/catalog/i18n/glossary_ru.json`,
  and every glossary term cites a source from `sources.json`;
- no unicode markup, ellipsis (`…` or `...`), `|`, or `/` outside numeric fractions;
- no Latin letters in `name` except abbreviations whitelisted in `glossary_ru.json`.

Usage (Python 3 stdlib only):

    python3 tools/catalog/i18n_validate.py
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_CATALOGS = (
    REPO_ROOT / "core/catalog/src/main/assets/catalog/functional.json",
    REPO_ROOT / "core/catalog/src/main/assets/catalog/free_exercise_db.json",
)
DEFAULT_RU = REPO_ROOT / "core/catalog/src/main/assets/catalog/i18n/ru.json"
DEFAULT_SOURCES = REPO_ROOT / "core/catalog/src/main/assets/catalog/i18n/sources.json"
DEFAULT_GLOSSARY = REPO_ROOT / "tools/catalog/i18n/glossary_ru.json"

ALLOWED_TEXT_MODES = {"official", "cc-by-sa", "none"}
REQUIRED_LICENSE_BY_MODE = {
    "official": "official-document",
    "cc-by-sa": "CC BY-SA 4.0",
}

WORD_TOKEN_RE = re.compile(r"[А-Яа-яЁёA-Za-z0-9]+(?:-[А-Яа-яЁёA-Za-z0-9]+)?")
LATIN_SEQ_RE = re.compile(r"[A-Za-z]+")
SLASH_OUTSIDE_FRACTION_RE = re.compile(r"(?<!\d)/|/(?!\d)")


def find_forbidden_markup(text: str) -> list[str]:
    """Mirrors `UnicodeMarkupRules` plus `|` and non-fraction `/`."""
    found: list[str] = []
    for ch in text:
        cp = ord(ch)
        if (
            cp in (0x00B7, 0x00D7, 0x2022, 0x2026, 0x2212)
            or ch == "|"
            or 0x2190 <= cp <= 0x21FF
            or 0x25A0 <= cp <= 0x25FF
            or 0x2600 <= cp <= 0x27BF
            or 0x1F300 <= cp <= 0x1FAFF
        ):
            if ch not in found:
                found.append(ch)
    if "..." in text and "..." not in found:
        found.append("...")
    if SLASH_OUTSIDE_FRACTION_RE.search(text) and "/" not in found:
        found.append("/")
    return found


def validate_data(
    catalog_ids: set[str],
    ru_entries: dict,
    sources: dict,
    glossary: dict,
) -> list[str]:
    """Returns a list of human-readable validation errors (empty means valid)."""
    errors: list[str] = []

    if not isinstance(sources, dict) or not sources:
        return ["sources.json must be a non-empty JSON object"]
    if not isinstance(ru_entries, dict):
        return ["ru.json must be a JSON object"]
    if not isinstance(glossary, dict):
        return ["glossary_ru.json must be a JSON object"]

    # 1. Validate sources.json
    seen_titles: set[str] = set()
    for src_id, info in sources.items():
        if not isinstance(info, dict):
            errors.append(f"sources[{src_id}]: must be an object")
            continue
        title = info.get("title")
        url = info.get("url")
        lic = info.get("license")
        if not isinstance(title, str) or not title.strip():
            errors.append(f"sources[{src_id}]: blank title")
        else:
            if title in seen_titles:
                errors.append(f"sources[{src_id}]: duplicate title '{title}'")
            seen_titles.add(title)
            bad = find_forbidden_markup(title)
            if bad:
                errors.append(f"sources[{src_id}].title: forbidden markup {bad}")
        if not isinstance(url, str):
            errors.append(f"sources[{src_id}]: url must be a string")
        elif src_id != "composed" and not url.strip():
            errors.append(f"sources[{src_id}]: non-composed source must have url")
        if not isinstance(lic, str) or not lic.strip():
            errors.append(f"sources[{src_id}]: blank license")

    if "composed" not in sources:
        errors.append("sources.json: missing required 'composed' entry")

    # 2. Validate glossary_ru.json
    allowed_categories = set(glossary.get("categories") or [])
    glossary_forms: set[str] = set()
    allowed_abbrevs: set[str] = set()

    for idx, abbr in enumerate(glossary.get("abbreviations") or []):
        if not isinstance(abbr, dict):
            errors.append(f"glossary.abbreviations[{idx}]: must be an object")
            continue
        src = abbr.get("source")
        if src not in sources or src == "composed":
            errors.append(f"glossary.abbreviations[{idx}]: invalid source '{src}'")
        forms = abbr.get("forms")
        if not isinstance(forms, list) or not forms:
            errors.append(f"glossary.abbreviations[{idx}]: missing forms")
        else:
            for form in forms:
                if isinstance(form, str) and form.strip():
                    allowed_abbrevs.add(form)

    terms = glossary.get("terms")
    if not isinstance(terms, list) or not terms:
        errors.append("glossary_ru.json: 'terms' must be a non-empty list")
    else:
        for idx, item in enumerate(terms):
            if not isinstance(item, dict):
                errors.append(f"glossary.terms[{idx}]: must be an object")
                continue
            term = item.get("term")
            cat = item.get("category")
            src = item.get("source")
            forms = item.get("forms")
            if not isinstance(term, str) or not term.strip():
                errors.append(f"glossary.terms[{idx}]: blank term")
            if allowed_categories and cat not in allowed_categories:
                errors.append(f"glossary.terms[{idx}] ({term}): unknown category '{cat}'")
            if src not in sources or src == "composed":
                errors.append(f"glossary.terms[{idx}] ({term}): invalid source '{src}'")
            if not isinstance(forms, list) or not forms:
                errors.append(f"glossary.terms[{idx}] ({term}): missing forms")
            else:
                for form in forms:
                    if not isinstance(form, str) or not form.strip():
                        errors.append(f"glossary.terms[{idx}] ({term}): blank form")
                    else:
                        glossary_forms.add(form.lower())

    # 3. Coverage check
    ru_ids = set(ru_entries.keys())
    missing = sorted(catalog_ids - ru_ids)
    extra = sorted(ru_ids - catalog_ids)
    if missing:
        errors.append(f"ru.json missing {len(missing)} catalog ids: {missing[:10]}")
    if extra:
        errors.append(f"ru.json has {len(extra)} unknown ids: {extra[:10]}")

    # 4. Validate each entry in ru.json
    for ex_id, entry in ru_entries.items():
        if not isinstance(entry, dict):
            errors.append(f"{ex_id}: entry must be an object")
            continue

        name = entry.get("name")
        if not isinstance(name, str) or not name.strip():
            errors.append(f"{ex_id}: blank name")
            name = ""
        else:
            bad = find_forbidden_markup(name)
            if bad:
                errors.append(f"{ex_id}.name: forbidden markup {bad} in '{name}'")
            for seq in LATIN_SEQ_RE.findall(name):
                if seq not in allowed_abbrevs:
                    errors.append(f"{ex_id}.name: disallowed Latin '{seq}' in '{name}'")

        instructions = entry.get("instructions")
        if not isinstance(instructions, list):
            errors.append(f"{ex_id}: instructions must be a list")
            instructions = []
        else:
            for s_idx, step in enumerate(instructions):
                if not isinstance(step, str) or not step.strip():
                    errors.append(f"{ex_id}.instructions[{s_idx}]: blank step")
                    continue
                bad = find_forbidden_markup(step)
                if bad:
                    errors.append(f"{ex_id}.instructions[{s_idx}]: forbidden markup {bad}")

        source = entry.get("source")
        if not isinstance(source, dict):
            errors.append(f"{ex_id}: missing source object")
            continue

        src_name = source.get("name")
        src_text = source.get("text")
        text_mode = source.get("text_mode")

        if src_name not in sources:
            errors.append(f"{ex_id}: unknown source.name '{src_name}'")

        if text_mode not in ALLOWED_TEXT_MODES:
            errors.append(f"{ex_id}: invalid text_mode '{text_mode}'")
        elif text_mode == "none":
            if instructions:
                errors.append(f"{ex_id}: instructions must be empty when text_mode is 'none'")
            if src_text is not None and src_text not in sources:
                errors.append(f"{ex_id}: unknown source.text '{src_text}'")
        else:
            if not instructions:
                errors.append(f"{ex_id}: instructions must be non-empty for text_mode '{text_mode}'")
            if not src_text or src_text not in sources:
                errors.append(f"{ex_id}: missing or unknown source.text '{src_text}'")
            else:
                expected_license = REQUIRED_LICENSE_BY_MODE[text_mode]
                actual_license = sources[src_text].get("license")
                if actual_license != expected_license:
                    errors.append(
                        f"{ex_id}: source.text '{src_text}' has license '{actual_license}', "
                        f"expected '{expected_license}' for text_mode '{text_mode}'"
                    )
            if src_name != src_text:
                errors.append(
                    f"{ex_id}: source.name '{src_name}' must match source.text '{src_text}' "
                    "when local steps are supplied"
                )

        if src_name == "composed" and name:
            for tok in WORD_TOKEN_RE.findall(name):
                if tok.lower() not in glossary_forms:
                    errors.append(f"{ex_id}: composed word '{tok}' not in glossary ('{name}')")

    return errors


def load_catalog_ids(paths: tuple[Path, ...]) -> set[str]:
    ids: set[str] = set()
    for path in paths:
        data = json.loads(path.read_text(encoding="utf-8"))
        for item in data:
            ids.add(item["id"])
    return ids


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--ru", type=Path, default=DEFAULT_RU, help="Path to ru.json")
    parser.add_argument("--sources", type=Path, default=DEFAULT_SOURCES, help="Path to sources.json")
    parser.add_argument("--glossary", type=Path, default=DEFAULT_GLOSSARY, help="Path to glossary_ru.json")
    args = parser.parse_args(argv)

    catalog_ids = load_catalog_ids(DEFAULT_CATALOGS)
    ru_entries = json.loads(args.ru.read_text(encoding="utf-8"))
    sources = json.loads(args.sources.read_text(encoding="utf-8"))
    glossary = json.loads(args.glossary.read_text(encoding="utf-8"))

    errors = validate_data(catalog_ids, ru_entries, sources, glossary)
    if errors:
        for err in errors:
            print(f"ERROR: {err}", file=sys.stderr)
        print(f"Validation FAILED with {len(errors)} error(s).", file=sys.stderr)
        return 1

    with_steps = sum(1 for e in ru_entries.values() if e.get("instructions"))
    composed = sum(1 for e in ru_entries.values() if e["source"]["name"] == "composed")
    sourced = len(ru_entries) - composed
    print(
        f"Validation OK: {len(ru_entries)} entries "
        f"({sourced} from sources, {composed} composed, {with_steps} with Russian steps), "
        f"{len(sources)} sources, {len(glossary['terms'])} glossary terms."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
