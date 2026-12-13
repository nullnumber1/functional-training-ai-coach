package com.nullnumber1.aifit.core.data.db

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.Checkin
import kotlin.enums.enumEntries
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.serialization.KSerializer

/**
 * Golden JSON for every structured Room column. Room's converters are strict, but they cannot see
 * the shape of a string: renaming a field turns old rows into decode errors instead of a compiler
 * error. These v1 files are the on-disk contract and are written with [DbJson].
 *
 * `v1/` is frozen and checked by decoding only: an additive field with a default must not rewrite
 * the old form or stop us checking that old rows still load. Encoding is compared with `current/`,
 * the form written today, which is updated when the model changes.
 *
 * Enums stored in JSON columns have a second guard below: every `@SerialName` is pinned, so
 * renaming even one value (for example `amrap`) fails the gate.
 */
class JsonColumnGoldenTest {
  private val converters = JsonConverters()

  @Test
  fun `plan json keeps the whole workout plan contract`() =
    assertPlan("plan_json.json", plan("Synthetic plan"))

  @Test
  fun `edit snapshots keep the whole workout plan contract`() {
    assertPlan("before_json.json", plan("Synthetic before"))
    assertPlan("after_json.json", plan("Synthetic after"))
  }

  @Test
  fun `checkin json keeps checkin field names`() =
    assertGolden(
      "checkin_json.json",
      Checkin(40, 4, listOf(BodyArea.Knees, BodyArea.LowerBack), "Synthetic note."),
      converters::checkinToJson,
      converters::jsonToCheckin,
    )

  @Test
  fun `a stored checkin from before the partner flag decodes as a solo session`() {
    val legacy = fixture("v1", "checkin_json.json")

    assertFalse(converters.jsonToCheckin(legacy).withPartner)
  }

  @Test
  fun `block ratings json keeps the index and rating pair form`() =
    assertGolden(
      "block_ratings_json.json",
      mapOf(0 to BlockRating.Easy, 2 to BlockRating.Hard),
      converters::ratingsToJson,
      converters::jsonToRatings,
    )

  @Test
  fun `equipment json keeps serial names`() =
    assertGolden(
      "equipment_json.json",
      listOf(Equipment.Barbell, Equipment.Rings),
      converters::equipmentListToJson,
      converters::jsonToEquipmentList,
    )

  @Test
  fun `completed blocks json keeps the index set`() =
    assertGolden(
      "completed_blocks_json.json",
      setOf(0, 2, 5),
      converters::indicesToJson,
      converters::jsonToIndices,
    )

  @Test
  fun `block kind serial names are frozen`() =
    assertSerialNames(
      BlockKind.serializer(),
      enumEntries<BlockKind>(),
      mapOf(
        "Warmup" to "warmup",
        "Strength" to "strength",
        "Metcon" to "metcon",
        "Mobility" to "mobility",
      ),
    )

  @Test
  fun `block format serial names are frozen`() =
    assertSerialNames(
      BlockFormat.serializer(),
      enumEntries<BlockFormat>(),
      mapOf(
        "Sets" to "sets",
        "Amrap" to "amrap",
        "Emom" to "emom",
        "ForTime" to "for_time",
        "Intervals" to "intervals",
        "Tabata" to "tabata",
        "Flow" to "flow",
      ),
    )

  @Test
  fun `movement pattern serial names are frozen`() =
    assertSerialNames(
      MovementPattern.serializer(),
      enumEntries<MovementPattern>(),
      mapOf(
        "Squat" to "squat",
        "Hinge" to "hinge",
        "PushHorizontal" to "push_horizontal",
        "PushVertical" to "push_vertical",
        "PullHorizontal" to "pull_horizontal",
        "PullVertical" to "pull_vertical",
        "Carry" to "carry",
        "Core" to "core",
        "Locomotion" to "locomotion",
        "Cardio" to "cardio",
        "Mobility" to "mobility",
        "Olympic" to "olympic",
      ),
    )

  @Test
  fun `equipment serial names are frozen`() =
    assertSerialNames(
      Equipment.serializer(),
      enumEntries<Equipment>(),
      mapOf(
        "Bodyweight" to "bodyweight",
        "Barbell" to "barbell",
        "Dumbbell" to "dumbbell",
        "Kettlebell" to "kettlebell",
        "PullUpBar" to "pull_up_bar",
        "Box" to "box",
        "MedicineBall" to "medicine_ball",
        "WallBall" to "wall_ball",
        "Rings" to "rings",
        "Rower" to "rower",
        "SkiErg" to "ski_erg",
        "AirBike" to "air_bike",
        "AirRunner" to "air_runner",
        "JumpRope" to "jump_rope",
        "Bench" to "bench",
        "Cable" to "cable",
        "Band" to "band",
        "ParallelBars" to "parallel_bars",
        "MonkeyBars" to "monkey_bars",
        "LowBar" to "low_bar",
        "Treadmill" to "treadmill",
        "RunningRoute" to "running_route",
      ),
    )

  @Test
  fun `body area serial names are frozen`() =
    assertSerialNames(
      BodyArea.serializer(),
      enumEntries<BodyArea>(),
      mapOf(
        "Shoulders" to "shoulders",
        "Elbows" to "elbows",
        "Wrists" to "wrists",
        "UpperBack" to "upper_back",
        "LowerBack" to "lower_back",
        "Hips" to "hips",
        "Knees" to "knees",
        "Ankles" to "ankles",
        "Neck" to "neck",
      ),
    )

  @Test
  fun `block rating serial names are frozen`() =
    assertSerialNames(
      BlockRating.serializer(),
      enumEntries<BlockRating>(),
      mapOf("Easy" to "easy", "Ok" to "ok", "Hard" to "hard"),
    )

  /** Every field of `WorkoutPlan` and its nested models has a value, so any rename is visible. */
  private fun plan(title: String) =
    WorkoutPlan(
      title = title,
      rationale = "Synthetic rationale.",
      estimatedMinutes = 45,
      blocks =
        listOf(
          Block(
            kind = BlockKind.Strength,
            format = BlockFormat.Sets,
            timer = TimerSpec(60, 600, 30, 20, 10, 4),
            items =
              listOf(
                Item(
                  exerciseId = "synthetic_squat",
                  newExercise =
                    NewExercise(
                      name = "Synthetic lift",
                      pattern = MovementPattern.Squat,
                      equipment = listOf(Equipment.Barbell, Equipment.Rings),
                      description = "Synthetic description.",
                    ),
                  sets = 4,
                  reps = 6,
                  timeSec = 30,
                  distanceM = 100,
                  calories = 5,
                  load = Load(40.5, 7.0, 65.0),
                  restSec = 90,
                  note = "Synthetic item note.",
                ),
              ),
            note = "Synthetic block note.",
          ),
        ),
    )

  /**
   * Pins both the enum entries and their `@SerialName` values. Comparing the whole map catches a
   * renamed or added value; the JSON check ties the descriptor name to what actually lands in a
   * column.
   */
  private fun <T : Enum<T>> assertSerialNames(
    serializer: KSerializer<T>,
    entries: Collection<T>,
    golden: Map<String, String>,
  ) {
    assertEquals(
      golden,
      entries.associate { it.name to serializer.descriptor.getElementName(it.ordinal) },
    )
    entries.forEach { entry ->
      assertEquals("\"${golden.getValue(entry.name)}\"", DbJson.encodeToString(serializer, entry))
    }
  }

  private fun assertPlan(name: String, expected: WorkoutPlan) =
    assertGolden(name, expected, converters::planToJson, converters::jsonToPlan)

  private fun <T> assertGolden(
    name: String,
    expected: T,
    encode: (T) -> String,
    decode: (String) -> T,
  ) {
    assertEquals(expected, decode(fixture("v1", name)), "v1/$name")
    assertEquals(fixture("current", name), encode(expected), "current/$name")
  }

  private fun fixture(kind: String, name: String) =
    javaClass.getResource("/db-json/$kind/$name")?.readText()
      ?: error("Missing golden fixture: $kind/$name")
}
