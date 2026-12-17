#!/usr/bin/env python3
"""Fail when an ru golden screenshot is byte-identical to one of its en twins.

Walks every ``src/test/screenshots`` directory under ``--root``. For a file with a
single whole ``_``-separated ``ru`` token, both existing twins are checked: the name
with ``ru`` replaced by ``en``, and the name with the ``ru`` token removed. The latter
matters on main, where the en golden usually carries no locale token at all:
``app_modal_sheet_ru_light.png`` is the twin of ``app_modal_sheet_light.png``. A pair
is reported as ``ru_path == twin_path`` when both files have identical bytes; files
without an existing twin are ignored. Pairs listed in the allow-list by their ru file
name are skipped.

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


def split_name(name: str) -> tuple[list[str], str, str]:
    """Split a file name into its ``_``-separated tokens, dot and extension."""
    stem, dot, ext = name.rpartition(".")
    if not dot:
        stem, ext = name, ""
    return stem.split("_"), dot, ext


def assemble_name(tokens: list[str], dot: str, ext: str) -> str:
    """Rebuild a file name from tokens, dot and extension."""
    stem = "_".join(tokens)
    return f"{stem}.{ext}" if dot else stem


def twin_names(name: str) -> list[str]:
    """Return both en twins of a name with a single whole ``ru`` token.

    The first twin replaces ``ru`` with ``en``; the second removes the ``ru`` token.
    Only a whole ``_``-separated token counts: ``screen_ru_font_2.png`` has twins,
    ``screen_russian_font_2.png`` does not. Returns an empty list unless there is
    exactly one locale token and it is ``ru``.
    """
    tokens, dot, ext = split_name(name)
    locale_indexes = [i for i, token in enumerate(tokens) if token in LOCALE_TOKENS]
    if len(locale_indexes) != 1 or tokens[locale_indexes[0]] != "ru":
        return []
    index = locale_indexes[0]
    replaced = list(tokens)
    replaced[index] = "en"
    removed = tokens[:index] + tokens[index + 1 :]
    return [assemble_name(replaced, dot, ext), assemble_name(removed, dot, ext)]


def find_pairs(root: Path):
    """Yield every ``(ru_path, twin_path)`` pair found in a screenshots directory."""
    for current, _dirnames, filenames in os.walk(root):
        directory = Path(current)
        if not is_screenshots_dir(directory):
            continue
        names = set(filenames)
        for name in sorted(names):
            for twin in twin_names(name):
                if twin in names:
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
    """Return formatted ``ru_path == twin_path`` lines for non-allowed identical pairs."""
    allowed = load_allow_list(allow)
    offenders: list[str] = []
    for ru_path, twin_path in find_pairs(root):
        if ru_path.name in allowed:
            continue
        if ru_path.read_bytes() == twin_path.read_bytes():
            offenders.append(f"{ru_path.relative_to(root)} == {twin_path.relative_to(root)}")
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
