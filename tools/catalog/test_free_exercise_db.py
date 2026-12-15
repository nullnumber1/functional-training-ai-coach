"""Rules of free_exercise_db.py on the cases where the source fields alone mislead.

Run: python3 -m unittest discover -s tools/catalog
"""

import json
import unittest

import free_exercise_db as gen


def exercise(name, category="strength", equipment="body only", muscles=("chest",), force="push"):
    return {
        "id": name.replace(" ", "_"),
        "name": name,
        "category": category,
        "equipment": equipment,
        "primaryMuscles": list(muscles),
        "force": force,
        "instructions": ["Step one.", " "],
        "images": [name.replace(" ", "_") + "/0.jpg"],
    }


class PatternRulesTest(unittest.TestCase):
    def pattern(self, *args, **kwargs):
        return gen.resolve_pattern(exercise(*args, **kwargs))

    def test_category_decides_before_names(self):
        self.assertEqual("mobility", self.pattern("Split Squats", category="stretching"))
        self.assertEqual("cardio", self.pattern("Rowing, Stationary", category="cardio"))

    def test_olympic_lifts_win_over_squat_and_deadlift(self):
        self.assertEqual("olympic", self.pattern("Clean Deadlift", "olympic weightlifting"))
        self.assertEqual("olympic", self.pattern("Squat Jerk"))
        self.assertEqual("olympic", self.pattern("Jerk Dip Squat", "olympic weightlifting"))
        self.assertEqual("squat", self.pattern("Front Squat (Clean Grip)"))

    def test_olympic_category_without_a_lift_name_uses_the_movement(self):
        self.assertEqual("squat", self.pattern("Overhead Squat", "olympic weightlifting"))
        self.assertEqual("push_vertical", self.pattern("Push Press", "olympic weightlifting"))
        self.assertEqual("hinge", self.pattern("Wide Stance Stiff Legs", "olympic weightlifting"))
        self.assertEqual("olympic", self.pattern("Rack Delivery", "olympic weightlifting"))

    def test_rows_split_by_direction(self):
        self.assertEqual("pull_horizontal", self.pattern("Bent Over Barbell Row"))
        self.assertEqual("pull_vertical", self.pattern("Upright Barbell Row"))
        self.assertEqual("pull_vertical", self.pattern("Upright Row - With Bands"))

    def test_raises_and_flyes(self):
        self.assertEqual(
            "push_vertical", self.pattern("Side Lateral Raise", muscles=["shoulders"], force="pull")
        )
        self.assertEqual("pull_horizontal", self.pattern("Lying Rear Delt Raise"))
        self.assertEqual("pull_horizontal", self.pattern("Back Flyes - With Bands"))
        self.assertEqual("push_horizontal", self.pattern("Dumbbell Flyes"))

    def test_crunch_wins_over_chin(self):
        self.assertEqual("core", self.pattern("Gorilla Chin/Crunch"))
        self.assertEqual("pull_vertical", self.pattern("Chin-Up", muscles=["lats"]))

    def test_plyometrics(self):
        self.assertEqual("locomotion", self.pattern("Knee Tuck Jump", "plyometrics"))
        self.assertEqual("push_horizontal", self.pattern("Chest Push (single response)", "plyometrics"))
        self.assertEqual("core", self.pattern("Overhead Slam", "plyometrics"))
        self.assertEqual("hinge", self.pattern("Backward Medicine Ball Throw", "plyometrics"))
        self.assertEqual("core", self.pattern("Mountain Climbers", "plyometrics"))

    def test_kickbacks_by_muscle_group(self):
        self.assertEqual("hinge", self.pattern("Glute Kickback", muscles=["glutes"]))
        self.assertEqual(
            "push_horizontal", self.pattern("Tricep Dumbbell Kickback", muscles=["triceps"])
        )

    def test_muscle_fallback(self):
        self.assertEqual("pull_horizontal", self.pattern("Zottman Curl", muscles=["biceps"]))
        self.assertEqual("pull_vertical", self.pattern("Dumbbell Shrug", muscles=["traps"]))
        self.assertEqual("squat", self.pattern("Glute Thing", muscles=["glutes"], force="push"))
        self.assertEqual("hinge", self.pattern("Glute Thing", muscles=["glutes"], force="pull"))

    def test_isolation_without_a_pattern_is_none(self):
        self.assertIsNone(self.pattern("Standing Barbell Calf Raise", muscles=["calves"]))
        self.assertIsNone(self.pattern("Isometric Neck Exercise", muscles=["neck"]))


class EquipmentRulesTest(unittest.TestCase):
    def equipment(self, *args, **kwargs):
        return gen.resolve_equipment(exercise(*args, **kwargs))

    def test_direct_mapping(self):
        self.assertEqual(["kettlebell"], self.equipment("Goblet Squat", equipment="kettlebells"))
        self.assertEqual(["bodyweight"], self.equipment("Plank", equipment=None))

    def test_missing_equipment_is_a_reason(self):
        self.assertIn("machine", self.equipment("Leg Press", equipment="machine"))
        self.assertIn("e-z curl bar", self.equipment("EZ Curl", equipment="e-z curl bar"))
        self.assertIn("other", self.equipment("Tire Flip", equipment="other"))

    def test_machines_the_gym_has(self):
        self.assertEqual(["rower"], self.equipment("Rowing, Stationary", "cardio", "machine"))
        self.assertEqual(["treadmill"], self.equipment("Running, Treadmill", "cardio", "machine"))
        self.assertEqual(["treadmill"], self.equipment("Jogging, Treadmill", "cardio", "machine"))
        self.assertEqual(["treadmill"], self.equipment("Walking, Treadmill", "cardio", "machine"))
        self.assertEqual(["air_bike"], self.equipment("Fan Bike", "cardio", "machine"))

    def test_air_bike_crunch_is_not_a_machine(self):
        self.assertEqual(["bodyweight"], self.equipment("Air Bike"))

    def test_name_implies_equipment(self):
        self.assertEqual(["pull_up_bar"], self.equipment("Pullups"))
        self.assertEqual(["pull_up_bar", "band"], self.equipment("Band Assisted Pull-Up", equipment="other"))
        self.assertEqual(["barbell", "bench"], self.equipment("Barbell Incline Bench Press", equipment="barbell"))
        self.assertEqual(["dumbbell", "bench"], self.equipment("Seated Dumbbell Press", equipment="dumbbell"))
        self.assertEqual(["rings"], self.equipment("Suspended Row", equipment="other"))
        self.assertEqual(["barbell", "box"], self.equipment("Box Squat", equipment="barbell"))

    def test_hang_clean_needs_no_pull_up_bar(self):
        self.assertEqual(["barbell"], self.equipment("Hang Clean", equipment="barbell"))

    def test_dips_need_bench_or_rings(self):
        self.assertEqual("needs parallel bars", self.equipment("Dips - Triceps Version"))
        self.assertEqual(["bench"], self.equipment("Bench Dips"))
        self.assertEqual(["rings"], self.equipment("Ring Dips", equipment="other"))

    def test_stretches(self):
        self.assertEqual(["bodyweight"], self.equipment("IT Band and Glute Stretch", "stretching", "other"))
        self.assertEqual(["pull_up_bar"], self.equipment("One Handed Hang", "stretching", "other"))
        self.assertEqual("needs foam roller", self.equipment("Neck-SMR", "stretching", "other"))


class ConvertTest(unittest.TestCase):
    def test_keeps_source_id_and_one_image(self):
        result = gen.convert(exercise("Barbell Squat", equipment="barbell", muscles=["quadriceps"]))
        self.assertEqual("Barbell_Squat", result["id"])
        self.assertEqual(["catalog/free_exercise_db/Barbell_Squat.jpg"], result["images"])
        self.assertEqual(["Step one."], result["instructions"])

    def test_reports_why_an_exercise_is_left_out(self):
        no_image = dict(exercise("Burpees"), images=[])
        self.assertEqual("no image in the source", gen.convert(no_image).reason)
        no_steps = dict(exercise("Iron Cross"), instructions=[" "])
        self.assertEqual("no instructions in the source", gen.convert(no_steps).reason)
        calf = gen.convert(exercise("Calf Raise", equipment="dumbbell", muscles=["calves"]))
        self.assertEqual("no movement pattern (primary muscles: calves)", calf.reason)

    def test_keeps_a_known_level_and_drops_unknown_ones(self):
        source = dict(exercise("Barbell Squat", equipment="barbell", muscles=["quadriceps"]))
        source["level"] = "expert"
        self.assertEqual("expert", gen.convert(source)["level"])
        self.assertNotIn("level", gen.convert(exercise("Barbell Squat", equipment="barbell")))
        source["level"] = "master"
        self.assertNotIn("level", gen.convert(source))

    def test_overrides_fix_equipment_by_id(self):
        result = gen.convert(
            dict(exercise("Inverted Row", equipment=None, muscles=["middle back"]), id="Inverted_Row")
        )
        self.assertEqual(["barbell"], result["equipment"])

    def test_treadmill_machines_convert_to_an_inventory_equipment(self):
        for name in ("Running, Treadmill", "Jogging, Treadmill", "Walking, Treadmill"):
            result = gen.convert(exercise(name, "cardio", "machine"))
            self.assertEqual(["treadmill"], result["equipment"], name)

    def test_duplicate_ids_stop_the_generator(self):
        squat = exercise("Barbell Squat", equipment="barbell", muscles=["quadriceps"])
        with self.assertRaises(SystemExit):
            gen.select([squat, squat])

    def test_a_merged_duplicate_never_reappears_in_the_generated_asset(self):
        duplicate = dict(exercise("Running, Treadmill", "cardio", "machine"), id="Running_Treadmill")
        kept_source = dict(exercise("Jogging, Treadmill", "cardio", "machine"), id="Jogging_Treadmill")
        kept, rejected = gen.select([duplicate, kept_source])
        self.assertEqual(["Jogging_Treadmill"], [entry["id"] for entry in kept])
        reasons = {item.id: item.reason for item in rejected}
        self.assertEqual("merged into treadmill_run", reasons["Running_Treadmill"])


class PartnerRequiredTest(unittest.TestCase):
    EXPECTED_IDS = {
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
    }

    def test_the_list_is_exactly_the_reviewed_ids(self):
        self.assertEqual(self.EXPECTED_IDS, set(gen.PARTNER_REQUIRED))
        self.assertEqual(len(self.EXPECTED_IDS), len(gen.PARTNER_REQUIRED))

    def test_every_listed_id_exists_in_the_generated_asset_and_carries_the_field(self):
        asset = json.loads((gen.ASSETS / gen.CATALOG_ASSET).read_text(encoding="utf-8"))
        by_id = {entry["id"]: entry for entry in asset}
        for ex_id in gen.PARTNER_REQUIRED:
            self.assertIn(ex_id, by_id, ex_id)
            self.assertEqual("required", by_id[ex_id].get("partner"), ex_id)
        tagged = {entry["id"] for entry in asset if entry.get("partner") == "required"}
        self.assertEqual(set(gen.PARTNER_REQUIRED), tagged)

    def test_convert_tags_only_a_listed_id(self):
        tagged = gen.convert(dict(exercise("Lying Hamstring"), id="Lying_Hamstring"))
        self.assertEqual("required", tagged["partner"])
        self.assertNotIn("partner", gen.convert(exercise("Barbell Squat")))

    def test_an_optional_partner_is_untagged(self):
        # The instructions offer a partner or a wall; the movement can be done alone.
        source = dict(exercise("Backward Medicine Ball Throw"), id="Backward_Medicine_Ball_Throw")
        self.assertNotIn("partner", gen.convert(source))


if __name__ == "__main__":
    unittest.main()
