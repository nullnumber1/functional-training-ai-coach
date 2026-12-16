#!/usr/bin/env python3
"""Checks Russian plurals against their English twins (issue #457).

For every module, each `<plurals name=X>` in `values-ru` is paired with the same
name in `values`. A Russian plural must have one, few, many and other; the English
twin must have one and other; names must exist in both locales; and the argument
positions used by every Russian item must match the English `other` item (or
`one` when the number is legitimately omitted from both), and a Russian `%d`
is rejected where that English item uses `%s` for the same argument.

Usage (Python 3.9+, stdlib only):

    python3 tools/check_plurals.py [--root REPO_ROOT]
"""

from __future__ import annotations

import argparse
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Dict, FrozenSet, List, Optional, Set, Tuple

REQUIRED_RU = ("one", "few", "many", "other")
REQUIRED_EN = ("one", "other")
FORMAT_RE = re.compile(r"%(?:(\d+)\$)?([sd])")

Plural = Dict[str, str]
Conversions = Dict[int, FrozenSet[str]]


def placeholders(text: str) -> Conversions:
    """Argument positions mapped to the `%d`/`%s` conversions used on them.

    `%d`, `%1$d` and `%1$s` all consume the same argument, so positions are
    compared regardless of spelling. The conversion letter still matters in one
    direction: `%s` accepts any argument, while `%d` on a String argument throws
    IllegalFormatConversionException. Explicit numbering advances the implicit
    counter just like Java's Formatter does.
    """
    found: Dict[int, Set[str]] = {}
    implicit = 1
    for match in FORMAT_RE.finditer(text):
        explicit = match.group(1)
        index = int(explicit) if explicit else implicit
        found.setdefault(index, set()).add(match.group(2))
        implicit = index + 1
    return {index: frozenset(chars) for index, chars in found.items()}


def unsafe_conversions(ru: Conversions, en: Conversions) -> List[int]:
    """Positions where Russian uses `%d` for an argument English formats as `%s`."""
    return sorted(
        position
        for position in ru
        if "d" in ru[position] and "s" in en.get(position, frozenset())
    )


def module_resource_dirs(root: Path) -> List[Path]:
    excluded = {"build", ".gradle", "build-logic", ".git", "local"}
    return sorted(
        path
        for path in root.glob("**/src/main/res")
        if excluded.isdisjoint(path.relative_to(root).parts)
    )


def collect(directory: Path) -> Dict[str, Tuple[Path, Plural]]:
    """Reads all `<plurals>` in a locale directory, keyed by name."""
    result: Dict[str, Tuple[Path, Plural]] = {}
    if not directory.is_dir():
        return result
    for file in sorted(directory.glob("*.xml")):
        for element in ET.parse(file).getroot().findall("plurals"):
            name = element.get("name")
            if not name:
                continue
            items = {
                item.get("quantity"): "".join(item.itertext())
                for item in element.findall("item")
                if item.get("quantity")
            }
            result.setdefault(name, (file, items))
    return result


def reference(en: Plural, ru: Conversions) -> Tuple[Conversions, str]:
    """English item to compare a Russian item against, and its quantity name."""
    other = placeholders(en.get("other", ""))
    one = placeholders(en.get("one", ""))
    if not ru and other and not one:
        return one, "one"
    return other, "other"


def check(root: Path) -> List[str]:
    """Returns `path: name: reason` lines; empty means the tree is valid."""
    errors: List[str] = []

    def path_of(path: Path) -> str:
        try:
            return path.relative_to(root).as_posix()
        except ValueError:
            return path.as_posix()

    for res in module_resource_dirs(root):
        en = collect(res / "values")
        ru = collect(res / "values-ru")

        for name in sorted(set(ru) - set(en)):
            errors.append(f"{path_of(ru[name][0])}: {name}: missing English plural in values")
        for name in sorted(set(en) - set(ru)):
            errors.append(f"{path_of(en[name][0])}: {name}: missing Russian plural in values-ru")

        for name in sorted(set(en) & set(ru)):
            ru_path, ru_items = ru[name]
            en_path, en_items = en[name]

            missing_ru = [q for q in REQUIRED_RU if q not in ru_items]
            if missing_ru:
                errors.append(
                    f"{path_of(ru_path)}: {name}: missing Russian quantities: "
                    + ", ".join(missing_ru)
                )
            missing_en = [q for q in REQUIRED_EN if q not in en_items]
            if missing_en:
                errors.append(
                    f"{path_of(en_path)}: {name}: missing English quantities: "
                    + ", ".join(missing_en)
                )
                continue

            for quantity, text in ru_items.items():
                ru_ph = placeholders(text)
                expected, item_name = reference(en_items, ru_ph)
                if sorted(ru_ph) != sorted(expected):
                    errors.append(
                        f"{path_of(ru_path)}: {name}: placeholder mismatch in {quantity}: "
                        f"ru {sorted(ru_ph)} vs en {item_name} {sorted(expected)}"
                    )
                    continue
                unsafe = unsafe_conversions(ru_ph, expected)
                if unsafe:
                    errors.append(
                        f"{path_of(ru_path)}: {name}: placeholder mismatch in {quantity}: "
                        f"ru uses d at position {', '.join(map(str, unsafe))} "
                        f"where en {item_name} uses s"
                    )
    return errors


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument(
        "--root",
        type=Path,
        default=Path(__file__).resolve().parents[1],
        help="Repository root to scan",
    )
    args = parser.parse_args(argv)
    errors = check(args.root)
    if errors:
        for error in errors:
            print(error, file=sys.stderr)
        print(f"Plural check FAILED with {len(errors)} error(s).", file=sys.stderr)
        return 1
    print("Plural check OK: every Russian plural has one/few/many/other and matching placeholders.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
