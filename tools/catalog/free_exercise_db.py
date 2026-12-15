#!/usr/bin/env python3
"""Generates the bundled free-exercise-db catalog asset (issue #17).

Reads `dist/exercises.json` of a free-exercise-db checkout
(https://github.com/yuhonas/free-exercise-db, Unlicense), keeps the exercises that the
project's inventory (`Equipment` in `:core:model`) can perform, assigns each a
`MovementPattern` by the explicit rules below and writes:

- `core/catalog/src/main/assets/catalog/free_exercise_db.json` in the `Exercise` shape;
- one technique image per exercise, `catalog/free_exercise_db/<id>.jpg`, resized with
  `sips` (macOS) to IMAGE_MAX_SIDE on the longer side and re-encoded until it fits MAX_IMAGE_BYTES;
- `tools/catalog/free_exercise_db_report.txt`: every source exercise that was left out and why.

The source difficulty is copied as `level` when it is `beginner`, `intermediate` or `expert`;
unknown and missing values leave the key out so old backups still decode. Exercises from a reviewed
id list get `partner: required` when their instructions cannot be done alone; all others omit it.

Attribution and the Unlicense text live in `catalog/free_exercise_db_LICENSE.txt` next to the asset.

Ids are the source ids verbatim: plans and backups reference them, so they must not change
between imports. Source ids always contain an upper-case letter or start with a digit, which
keeps them apart from the lower-case snake_case ids of `functional.json` and `custom_*`.

Usage (Python 3 stdlib only, plus `sips` for images):

    python3 tools/catalog/free_exercise_db.py /path/to/free-exercise-db [--skip-images]

Rule tests: `python3 -m unittest discover -s tools/catalog`.
"""

from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import sys
import tempfile
from dataclasses import dataclass
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
ASSETS = REPO_ROOT / "core/catalog/src/main/assets"
CATALOG_ASSET = "catalog/free_exercise_db.json"
IMAGE_DIR = "catalog/free_exercise_db"
REPORT = REPO_ROOT / "tools/catalog/free_exercise_db_report.txt"

IMAGE_MAX_SIDE = 480
# Mirrored by FreeExerciseDbCatalogTest: one image <= 32 KiB, all images <= 14 MiB.
MAX_IMAGE_BYTES = 32 * 1024
JPEG_QUALITIES = (45, 40, 35, 30)

INVENTORY = {
    "bodyweight", "barbell", "dumbbell", "kettlebell", "pull_up_bar", "box", "medicine_ball",
    "wall_ball", "rings", "rower", "ski_erg", "air_bike", "air_runner", "treadmill", "jump_rope",
    "bench", "cable", "band",
}
PATTERNS = {
    "squat", "hinge", "push_horizontal", "push_vertical", "pull_horizontal", "pull_vertical",
    "carry", "core", "locomotion", "cardio", "mobility", "olympic",
}
LEVELS = {"beginner", "intermediate", "expert"}

# All seven source categories are gym-relevant: stretching feeds mobility blocks, cardio and
# plyometrics feed metcons. Exercises are filtered by equipment, not by category.
CATEGORIES = {
    "strength", "powerlifting", "olympic weightlifting", "strongman", "plyometrics", "cardio",
    "stretching",
}

# Source equipment with a direct inventory counterpart.
SOURCE_EQUIPMENT = {
    "barbell": ["barbell"],
    "dumbbell": ["dumbbell"],
    "kettlebells": ["kettlebell"],
    "cable": ["cable"],
    "bands": ["band"],
    "medicine ball": ["medicine_ball"],
    "body only": ["bodyweight"],
    None: ["bodyweight"],
}
# Source equipment the inventory has no counterpart for; `other` and `machine` are resolved by
# name below and rejected when no rule matches.
REJECTED_EQUIPMENT = {"e-z curl bar", "exercise ball", "foam roll"}

# Machines the inventory does have, recognised by name (source equipment `machine`).
MACHINE_RULES = [
    (r"\browing stationary\b", "rower"),
    (r"\bfan bike\b", "air_bike"),
    # A motorized treadmill is the `treadmill` in the inventory, not the curved `air_runner`.
    (r"\b(running|jogging|walking) treadmill\b", "treadmill"),
]

# Implements a name implies, added to the source equipment (`other`, body only, free weights).
NAME_EQUIPMENT_RULES = [
    (r"\brope jumping\b", "jump_rope"),
    (r"\bsuspended\b|\bwith straps\b|\brings?\b", "rings"),
    (
        r"\bpull ?ups?\b|\bpullups?\b|\bchin ?ups?\b|\bchins?\b|\bmuscle up\b|\bhanging\b"
        r"|\bhanded hang\b|\btoes to bar\b",
        "pull_up_bar",
    ),
    (r"\bbox\b", "box"),
    (r"\bbench\b|\bincline\b|\bdecline\b", "bench"),
    (r"(?<!\bit )\bband\b|\bbands\b", "band"),
    (r"\bplate\b", "barbell"),
    (r"\bcone\b", "bodyweight"),
]
# Free weights performed lying or seated need a bench.
FREE_WEIGHT_BENCH_RULE = r"\bseated\b|\blying\b|\bflyes?\b|\bpullover\b|\bpreacher\b"
FREE_WEIGHTS = {"barbell", "dumbbell", "kettlebell"}

# Names that need equipment the inventory lacks, unless a rule above resolved it otherwise.
REQUIRES_MISSING = [
    (r"(?<!\bjerk )\bdips?\b", {"bench", "rings"}, "parallel bars"),
    (r"\bexercise ball\b|\bstability ball\b", set(), "exercise ball"),
    (r"\bhyperextensions? back extensions?\b", set(), "hyperextension bench"),
    (r"\bsmith\b", set(), "smith machine"),
    (r"\bchains?\b", set(), "chains"),
    (r"\bsmr\b", set(), "foam roller"),
]

# Source entries merged into a handwritten exercise (#417). The old id survives as a catalog alias
# so stored plans still resolve, but regenerating the asset must not bring the duplicate back.
MERGED_INTO: dict[str, str] = {"Running_Treadmill": "treadmill_run"}

# Source records the rules above get wrong, fixed by id. Each entry says why.
OVERRIDES: dict[str, dict] = {
    # The name says "no hyperextension bench": the floor is enough.
    "Hyperextensions_With_No_Hyperextension_Bench": {"equipment": ["bodyweight"]},
    # A bar set in a rack at waist height; "seated" refers to landing on the box.
    "Inverted_Row": {"equipment": ["barbell"]},
    "Dumbbell_Seated_Box_Jump": {"equipment": ["dumbbell", "box"]},
    # The bar hangs from the rack on straps, not from a pull-up bar.
    "Hanging_Bar_Good_Morning": {"equipment": ["barbell"]},
}

# Exercises whose source instructions cannot be done alone: the instructions require a partner to
# hold, brace or pass. Reviewed by id on purpose — entries that merely offer a partner as one option
# among others (a wall, a band, an anchor or self-bracing) are deliberately not listed here. The
# generation pipeline drops these from AI requests because workouts are solo by default.
PARTNER_REQUIRED = frozenset({
    "Adductor_Groin",
    "Behind_Head_Chest_Stretch",
    "Lying_Bent_Leg_Groin",
    "Lying_Crossover",
    "Lying_Glute",
    "Lying_Hamstring",
    "Lying_Prone_Quadriceps",
    "Medicine_Ball_Full_Twist",
    "One_Arm_Floor_Press",
    "Overhead_Lat",
    "Overhead_Triceps",
    "Prone_Manual_Hamstring",
    "Return_Push_from_Stance",
    "Seated_Biceps",
    "Seated_Front_Deltoid",
    "Seated_Glute",
    "Seated_Hamstring",
    "Standing_Towel_Triceps_Extension",
})

# Ordered: the first matching rule wins. Each rule is (pattern, name regex, categories or None).
PATTERN_RULES = [
    ("mobility", r".", {"stretching"}),
    ("cardio", r".", {"cardio"}),
    ("squat", r"\bclean grip\b", None),
    ("olympic", r"\b(clean|snatch|jerk)\b", None),
    ("core", r"\bcrunch|\bturkish get up\b", None),
    ("carry", r"\bcarry\b|\bfarmers?\b|\byoke\b|\bwaiters? walk\b|\bsuitcase\b", None),
    ("push_horizontal", r"\bchest (push|pass|throw)\b", None),
    ("push_vertical", r"\boverhead throw\b", None),
    ("hinge", r"\bbackward medicine ball throw\b|\bscoop throw\b", None),
    ("core", r"\bslam\b|\bfull twist\b|\bmountain climbers?\b", None),
    (
        "locomotion",
        r"\bjump|\bhops?\b|\bbound\b|\bskip|\bleap\b|\bsprint|\bshuffle\b|\bbutt kick\b"
        r"|\bcarioca\b|\bstart technique\b|\bacceleration\b|\bclaw\b|\bpush off\b|\bcrawl\b"
        r"|\barm drill\b",
        {"plyometrics"},
    ),
    ("locomotion", r"\bcrawl\b|\bwind sprints?\b", None),
    ("pull_vertical", r"\bupright( \w+)? rows?\b", None),
    ("pull_horizontal", r"\brear (lateral|delt)\b|\bback fl(y|yes?)\b", None),
    ("push_vertical", r"\blateral raise\b|\bside laterals?\b|\bfront( \w+)? raise\b", None),
    ("hinge", r"\b(glute|cable) kickback\b", None),
    (
        "hinge",
        r"\bdeadlifts?\b|\bgood mornings?\b|\bhip thrusts?\b|\bbridge\b|\bswings?\b"
        r"|\bhyperextensions?\b|\bback extensions?\b|\bpull through\b|\bstiff legs?\b"
        r"|\bstiff legged\b|\bromanian\b|\bglute ham\b|\bhip extension\b|\bhip lift\b",
        None,
    ),
    (
        "squat",
        r"\bsquats?\b|\blunges?\b|\bstep ?ups?\b|\bpistol\b|\bleg press\b|\bthrusters?\b"
        r"|\bsissy\b|\bwall sit\b",
        None,
    ),
    (
        "pull_vertical",
        r"\bpull ?ups?\b|\bpullups?\b|\bchin ?ups?\b|\bchins?\b|\bpull ?downs?\b|\bpulldowns?\b"
        r"|\bmuscle up\b|\brope climb\b",
        None,
    ),
    ("pull_horizontal", r"\brows?\b|\bface pull\b|\breverse fl(y|yes?)\b|\brear delt\b", None),
    (
        "push_vertical",
        r"\boverhead press\b|\bshoulder press\b|\bmilitary press\b|\bpush press\b|\barnold\b"
        r"|\bhandstand\b|\bpike push\b|\bbehind the neck\b|\bbradford\b",
        None,
    ),
    (
        "push_horizontal",
        r"\bbench press\b|\bpush ?ups?\b|\bpushups?\b|\bfloor press\b|\bchest press\b"
        r"|\bfl(y|yes?)\b|\bdips?\b|\bcross ?over\b|\bsvend\b",
        None,
    ),
    (
        "core",
        r"\bcrunch|\bsit ?ups?\b|\bplank\b|\btwists?\b|\brollout\b|\broll out\b"
        r"|\bleg raises?\b|\bknee raises?\b|\bv ?ups?\b|\bhollow\b|\bjackknife\b|\bwoodchop"
        r"|\bpallof\b|\bdead bug\b|\bflutter\b|\btoes to bar\b|\boblique\b|\bside bend\b"
        r"|\bwindmill\b|\bl ?sit\b|\bhip raise\b|\bleg pull in\b|\bleg lift\b|\btuck",
        None,
    ),
]

# Fallback when no name rule matched: the first listed primary muscle decides; `force` breaks
# ties where one muscle moves in both directions.
MUSCLE_PATTERNS = {
    "abdominals": "core",
    "quadriceps": "squat",
    "hamstrings": "hinge",
    "lower back": "hinge",
    "chest": "push_horizontal",
    "triceps": "push_horizontal",
    "lats": "pull_vertical",
    "traps": "pull_vertical",
    "middle back": "pull_horizontal",
    "biceps": "pull_horizontal",
    "forearms": "pull_horizontal",
}
FORCE_MUSCLE_PATTERNS = {
    ("shoulders", "push"): "push_vertical",
    ("shoulders", "static"): "push_vertical",
    ("shoulders", "pull"): "pull_horizontal",
    ("glutes", "push"): "squat",
    ("glutes", "pull"): "hinge",
    ("glutes", "static"): "hinge",
}
# Calves, neck, adductors and abductors are isolation work with no pattern: reported, not kept.


@dataclass(frozen=True)
class Rejection:
    id: str
    reason: str


def normalize(name: str) -> str:
    """Lower-case words separated by single spaces: `Push-Ups_-_Close` -> `push ups close`."""
    return " ".join(re.sub(r"[^a-z0-9]+", " ", name.lower()).split())


def resolve_equipment(exercise: dict) -> list[str] | str:
    """Inventory equipment for [exercise], or the reason it cannot be performed."""
    source = exercise.get("equipment")
    name = normalize(exercise["name"])
    category = exercise["category"]
    if source in REJECTED_EQUIPMENT:
        return f"equipment not in inventory: {source}"
    if source == "machine":
        matched = [item for regex, item in MACHINE_RULES if re.search(regex, name)]
        return matched or "equipment not in inventory: machine"
    implied = [item for regex, item in NAME_EQUIPMENT_RULES if re.search(regex, name)]
    if source in FREE_WEIGHTS and re.search(FREE_WEIGHT_BENCH_RULE, name):
        implied.append("bench")
    if category == "stretching" and source in (None, "body only", "other"):
        # Stretches name the floor, a wall or a chair; only named implements count.
        source = None
    if source == "other":
        if not implied:
            return "equipment 'other' not resolved by any name rule"
        base = []
    elif source in SOURCE_EQUIPMENT:
        base = SOURCE_EQUIPMENT[source]
    else:
        return f"unknown equipment: {source}"
    equipment = []
    for item in base + implied:
        if item not in equipment:
            equipment.append(item)
    if len(equipment) > 1 and "bodyweight" in equipment:
        equipment.remove("bodyweight")
    for regex, alternatives, missing in REQUIRES_MISSING:
        if re.search(regex, name) and not alternatives & set(equipment):
            return f"needs {missing}"
    return equipment


def resolve_pattern(exercise: dict) -> str | None:
    """Movement pattern by PATTERN_RULES, then by primary muscle; None when nothing applies."""
    name = normalize(exercise["name"])
    category = exercise["category"]
    for pattern, regex, categories in PATTERN_RULES:
        if (categories is None or category in categories) and re.search(regex, name):
            return pattern
    if category == "olympic weightlifting":
        return "olympic"
    muscles = exercise.get("primaryMuscles") or []
    if not muscles:
        return None
    muscle = muscles[0]
    return MUSCLE_PATTERNS.get(muscle) or FORCE_MUSCLE_PATTERNS.get((muscle, exercise.get("force")))


def convert(exercise: dict) -> dict | Rejection:
    """One source record as an `Exercise` asset entry, or why it is left out."""
    ex_id = exercise["id"]
    if exercise["category"] not in CATEGORIES:
        return Rejection(ex_id, f"category not used: {exercise['category']}")
    if not exercise.get("images"):
        return Rejection(ex_id, "no image in the source")
    instructions = [step.strip() for step in exercise.get("instructions") or [] if step.strip()]
    if not instructions:
        return Rejection(ex_id, "no instructions in the source")
    equipment = OVERRIDES.get(ex_id, {}).get("equipment") or resolve_equipment(exercise)
    if isinstance(equipment, str):
        return Rejection(ex_id, equipment)
    pattern = resolve_pattern(exercise)
    if pattern is None:
        muscles = ", ".join(exercise.get("primaryMuscles") or []) or "none"
        return Rejection(ex_id, f"no movement pattern (primary muscles: {muscles})")
    assert pattern in PATTERNS, pattern
    assert set(equipment) <= INVENTORY, equipment
    result = {
        "id": ex_id,
        "name": exercise["name"],
        "pattern": pattern,
        "equipment": equipment,
        "primaryMuscles": exercise.get("primaryMuscles") or [],
        "instructions": instructions,
        "images": [f"{IMAGE_DIR}/{ex_id}.jpg"],
    }
    level = exercise.get("level")
    if level in LEVELS:
        result["level"] = level
    if ex_id in PARTNER_REQUIRED:
        result["partner"] = "required"
    return result


def select(source: list[dict]) -> tuple[list[dict], list[Rejection]]:
    kept, rejected = [], []
    for exercise in source:
        ex_id = exercise["id"]
        if ex_id in MERGED_INTO:
            rejected.append(Rejection(ex_id, f"merged into {MERGED_INTO[ex_id]}"))
            continue
        result = convert(exercise)
        (rejected if isinstance(result, Rejection) else kept).append(result)
    ids = [e["id"] for e in kept]
    duplicates = sorted({i for i in ids if ids.count(i) > 1})
    if duplicates:
        raise SystemExit(f"Duplicate source ids: {duplicates}")
    kept.sort(key=lambda e: e["id"])
    return kept, rejected


def encode_image(source: Path, target: Path) -> int:
    """Fits [source] into IMAGE_MAX_SIDE and lowers JPEG quality until it fits MAX_IMAGE_BYTES."""
    with tempfile.TemporaryDirectory() as tmp:
        candidate = Path(tmp) / "image.jpg"
        for quality in JPEG_QUALITIES:
            subprocess.run(
                [
                    "sips", "-s", "format", "jpeg", "-s", "formatOptions", str(quality),
                    "--resampleHeightWidthMax", str(IMAGE_MAX_SIDE), str(source), "--out", str(candidate),
                ],
                check=True,
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
            size = candidate.stat().st_size
            if size <= MAX_IMAGE_BYTES:
                shutil.copyfile(candidate, target)
                return size
    raise SystemExit(f"{source} does not fit {MAX_IMAGE_BYTES} bytes at any quality")


def write_report(kept: list[dict], rejected: list[Rejection], source_count: int) -> str:
    counts: dict[str, int] = {}
    for exercise in kept:
        counts[exercise["pattern"]] = counts.get(exercise["pattern"], 0) + 1
    reasons: dict[str, int] = {}
    for rejection in rejected:
        key = rejection.reason.split(" (")[0]
        reasons[key] = reasons.get(key, 0) + 1
    lines = [
        "free-exercise-db import report (generated by tools/catalog/free_exercise_db.py)",
        f"source exercises: {source_count}",
        f"kept: {len(kept)}",
        f"left out: {len(rejected)}",
        "",
        "kept by pattern:",
        *(f"  {pattern}: {counts.get(pattern, 0)}" for pattern in sorted(PATTERNS)),
        "",
        "left out by reason:",
        *(f"  {reason}: {n}" for reason, n in sorted(reasons.items(), key=lambda kv: (-kv[1], kv[0]))),
        "",
        "left out:",
        *(f"  {r.id} — {r.reason}" for r in sorted(rejected, key=lambda r: r.id)),
        "",
    ]
    text = "\n".join(lines)
    REPORT.write_text(text, encoding="utf-8")
    return text


def main(argv: list[str]) -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("source", type=Path, help="free-exercise-db checkout")
    parser.add_argument("--skip-images", action="store_true", help="only JSON and report")
    args = parser.parse_args(argv)

    source = json.loads((args.source / "dist/exercises.json").read_text(encoding="utf-8"))
    kept, rejected = select(source)

    catalog = ASSETS / CATALOG_ASSET
    catalog.write_text(json.dumps(kept, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")

    if not args.skip_images:
        image_dir = ASSETS / IMAGE_DIR
        if image_dir.exists():
            shutil.rmtree(image_dir)
        image_dir.mkdir(parents=True)
        first_image = {e["id"]: e["images"][0] for e in source if e.get("images")}
        total = 0
        for exercise in kept:
            original = args.source / "exercises" / first_image[exercise["id"]]
            total += encode_image(original, ASSETS / exercise["images"][0])
        print(f"images: {len(kept)}, {total} bytes")

    print(write_report(kept, rejected, len(source)).split("\nleft out:\n")[0])


if __name__ == "__main__":
    main(sys.argv[1:])
