#!/usr/bin/env python3
"""Fail when a localized golden screenshot is byte-identical to its en twin.

Walks every ``src/test/screenshots`` directory under ``--root`` and pairs files whose
names differ only by a whole ``_``-separated ``ru`` / ``en`` token. A pair is reported
as ``ru_path == en_path`` when both files have identical bytes; files without a twin
are ignored. Pairs listed in the allow-list by their ru file name are skipped.

Usage (Python 3.9, stdlib only):

    python3 tools/check_golden_locales.py [--root DIR] [--allow FILE]
"""

from __future__ import annotations

import argparse
import os
import sys
from pathlib import Path

SCREENSHOTS_SUFFIX = ("src", "test", "screenshots")
LOCALE_TOKENS = frozenset(("ru", "en"))
DEFAULT_ALLOW = Path(__file__).resolve().with_name("golden_locale_allow.txt")


def is_screenshots_dir(path: Path) -> bool:
    """True when ``path`` itself is a ``src/test/screenshots`` directory."""
    return path.parts[-3:] == SCREENSHOTS_SUFFIX


def twin_name(name: str, source: str, target: str) -> str | None:
    """Return ``name`` with its single locale token switched from source to target.

    Only a whole ``_``-separated token counts: ``screen_ru_font_2.png`` has a twin,
    ``screen_russian_font_2.png`` does not. Returns None unless there is exactly one
    locale token and it equals ``source``.
    """
    stem, dot, ext = name.rpartition(".")
    if not dot:
        stem, ext = name, ""
    tokens = stem.split("_")
    locale_indexes = [i for i, token in enumerate(tokens) if token in LOCALE_TOKENS]
    if len(locale_indexes) != 1 or tokens[locale_indexes[0]] != source:
        return None
    tokens[locale_indexes[0]] = target
    new_stem = "_".join(tokens)
    return f"{new_stem}.{ext}" if dot else new_stem


def find_pairs(root: Path):
    """Yield ``(ru_path, en_path)`` pairs found in the same screenshots directory."""
    for current, _dirnames, filenames in os.walk(root):
        directory = Path(current)
        if not is_screenshots_dir(directory):
            continue
        names = set(filenames)
        for name in sorted(names):
            twin = twin_name(name, "ru", "en")
            if twin is not None and twin in names:
                yield directory / name, directory / twin


def load_allow_list(path: Path) -> set[str]:
    """Read allowed ru file names; blank lines and ``#`` comments are ignored."""
    names: set[str] = set()
    for raw in path.read_text(encoding="utf-8").splitlines():
        name = raw.split("#", 1)[0].strip()
        if name:
            names.add(name)
    return names


def identical_pairs(root: Path, allow: Path) -> list[str]:
    """Return formatted ``ru_path == en_path`` lines for non-allowed identical pairs."""
    allowed = load_allow_list(allow)
    offenders: list[str] = []
    for ru_path, en_path in find_pairs(root):
        if ru_path.name in allowed:
            continue
        if ru_path.read_bytes() == en_path.read_bytes():
            offenders.append(f"{ru_path.relative_to(root)} == {en_path.relative_to(root)}")
    return offenders


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--root", type=Path, default=Path.cwd(), help="Directory to walk")
    parser.add_argument("--allow", type=Path, default=DEFAULT_ALLOW, help="Allow-list file")
    args = parser.parse_args(argv)

    root = args.root.resolve()
    offenders = identical_pairs(root, args.allow)
    if offenders:
        for line in offenders:
            print(line)
        print(f"FAILED: {len(offenders)} identical ru/en golden pair(s).", file=sys.stderr)
        return 1
    print("Golden locales OK: no byte-identical ru/en pairs.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
