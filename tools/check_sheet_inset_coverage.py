#!/usr/bin/env python3
"""Gate check for modal sheet navigation-bar tests (issue #547).

Every production Kotlin file that calls ``AppModalBottomSheet(`` must declare a
public or internal ``@Composable`` sheet function, and a unit test file that
calls ``assertLastElementClearsNavigationBar`` must reference that function.
Files without such a test are allowed only through the exception list, one
``<path> #<issue>`` line each, so a new sheet cannot ship silently and the list
cannot rot: an entry is rejected when its file is covered or no longer calls the
sheet wrapper.

Usage (Python 3.9+, stdlib only):

    python3 tools/check_sheet_inset_coverage.py [--root REPO_ROOT] [--exceptions FILE]
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path
from typing import Dict, List, Optional, Tuple

SHEET_CALL = "AppModalBottomSheet("
SHEET_DEFINITION = "AppModalBottomSheet.kt"
HELPER_CALL = "assertLastElementClearsNavigationBar("
DEFAULT_EXCEPTIONS = Path("config") / "sheet-inset-exceptions.txt"

EXCEPTION_RE = re.compile(r"^(?P<path>\S+\.kt)\s+#(?P<issue>\d+)\s*$")

# A @Composable header with its optional explicit visibility. Private declarations
# do not match: the pattern expects `fun` right after the annotations.
COMPOSABLE_HEADER = re.compile(
    r"@Composable\s+(?:@\w+(?:\([^)]*\))?\s+)*"
    r"(?:(?P<visibility>public|internal)\s+)?"
    r"fun\s+(?:<[^>]*>\s*)?(?:[\w.<>]+\.)?(?P<name>[A-Z]\w*)\s*\("
)

EXCLUDED_DIRS = frozenset({"build", ".gradle", "build-logic", ".git", "local"})


def strip_comments_and_strings(source: str) -> str:
    """Blanks comments and string/char literals, keeping line breaks and offsets."""
    out: List[str] = []
    i = 0
    size = len(source)
    while i < size:
        if source.startswith("/*", i):
            depth = 0
            while i < size:
                if source.startswith("/*", i):
                    depth += 1
                    out.append("  ")
                    i += 2
                elif source.startswith("*/", i):
                    depth -= 1
                    out.append("  ")
                    i += 2
                    if depth == 0:
                        break
                else:
                    out.append("\n" if source[i] == "\n" else " ")
                    i += 1
        elif source.startswith("//", i):
            while i < size and source[i] != "\n":
                out.append(" ")
                i += 1
        elif source.startswith('"""', i):
            out.append("   ")
            i += 3
            while i < size and not source.startswith('"""', i):
                out.append("\n" if source[i] == "\n" else " ")
                i += 1
            if i < size:
                out.append("   ")
                i += 3
        elif source[i] in ('"', "'"):
            quote = source[i]
            out.append(" ")
            i += 1
            while i < size and source[i] != quote and source[i] != "\n":
                if source[i] == "\\" and i + 1 < size:
                    out.append(" ")
                    i += 1
                out.append(" ")
                i += 1
            if i < size and source[i] == quote:
                out.append(" ")
                i += 1
        else:
            out.append(source[i])
            i += 1
    return "".join(out)


def _matching(code: str, start: int, opening: str, closing: str) -> Optional[int]:
    depth = 0
    for index in range(start, len(code)):
        if code[index] == opening:
            depth += 1
        elif code[index] == closing:
            depth -= 1
            if depth == 0:
                return index
    return None


def _function_region(code: str, start: int, open_paren: int) -> Optional[str]:
    """Text of the declaration from [start], up to the end of its body or expression."""
    close = _matching(code, open_paren, "(", ")")
    if close is None:
        return None
    next_declaration = code.find("@Composable", close)
    limit = next_declaration if next_declaration >= 0 else len(code)
    brace = code.find("{", close, limit)
    if brace < 0:
        return code[start:limit]
    end = _matching(code, brace, "{", "}")
    return code[start : end + 1 if end is not None else limit]


def sheet_composables(source: str) -> List[str]:
    """Public or internal @Composable functions of [source] whose body calls the sheet."""
    code = strip_comments_and_strings(source)
    names: List[str] = []
    for match in COMPOSABLE_HEADER.finditer(code):
        region = _function_region(code, match.start(), match.end() - 1)
        if region is not None and SHEET_CALL in region:
            names.append(match.group("name"))
    return names


def calls_sheet(source: str) -> bool:
    return SHEET_CALL in strip_comments_and_strings(source)


def _sources(root: Path, pattern: str) -> List[Path]:
    return [
        path
        for path in sorted(root.glob(pattern))
        if EXCLUDED_DIRS.isdisjoint(path.relative_to(root).parts)
    ]


def _read_exceptions(path: Path) -> Tuple[Dict[str, int], List[str]]:
    entries: Dict[str, int] = {}
    problems: List[str] = []
    if not path.is_file():
        return entries, [f"{path}: exception list is missing"]
    for number, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        match = EXCEPTION_RE.match(line)
        if match is None:
            problems.append(f"{path.name}:{number}: expected '<path> #<issue>', got '{line}'")
            continue
        entries[match.group("path")] = int(match.group("issue"))
    return entries, problems


def check(root: Path, exceptions_file: Optional[Path] = None) -> List[str]:
    """Returns one problem per uncovered sheet file and per stale exception."""
    root = root.resolve()
    entries, problems = _read_exceptions(exceptions_file or root / DEFAULT_EXCEPTIONS)

    sheet_files: Dict[str, List[str]] = {}
    for path in _sources(root, "**/src/main/kotlin/**/*.kt"):
        if path.name == SHEET_DEFINITION:
            continue
        source = path.read_text(encoding="utf-8")
        if calls_sheet(source):
            sheet_files[path.relative_to(root).as_posix()] = sheet_composables(source)

    helper_tests: List[str] = []
    for path in _sources(root, "**/src/test/kotlin/**/*.kt"):
        code = strip_comments_and_strings(path.read_text(encoding="utf-8"))
        if HELPER_CALL in code:
            helper_tests.append(code)
    test_text = "\n".join(helper_tests)

    def referenced(name: str) -> bool:
        return re.search(r"\b" + re.escape(name) + r"\s*[({]", test_text) is not None

    covered = {
        file for file, names in sheet_files.items() if any(referenced(name) for name in names)
    }

    for file in sorted(sheet_files):
        if file in covered or file in entries:
            continue
        names = sheet_files[file]
        if names:
            problems.append(
                f"{file}: sheet {', '.join(names)} is not referenced from a test that calls "
                f"{HELPER_CALL.rstrip('(')}"
            )
        else:
            problems.append(
                f"{file}: calls {SHEET_CALL} but declares no public or internal sheet composable"
            )

    for file in sorted(entries):
        issue = entries[file]
        if file not in sheet_files:
            problems.append(
                f"{file}: exception for #{issue} is stale, the file no longer calls {SHEET_CALL}"
            )
        elif file in covered:
            problems.append(
                f"{file}: exception for #{issue} is stale, the file is covered by a "
                f"navigation-bar test"
            )
    return problems


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument(
        "--root",
        type=Path,
        default=Path(__file__).resolve().parents[1],
        help="Repository root to scan",
    )
    parser.add_argument(
        "--exceptions",
        type=Path,
        default=None,
        help=f"Exception list (default: <root>/{DEFAULT_EXCEPTIONS.as_posix()})",
    )
    args = parser.parse_args(argv)
    problems = check(args.root, args.exceptions)
    if problems:
        for problem in problems:
            print(problem, file=sys.stderr)
        print(f"Sheet inset coverage FAILED with {len(problems)} problem(s).", file=sys.stderr)
        return 1
    print("Sheet inset coverage OK: every sheet has a navigation-bar test or an exception.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
