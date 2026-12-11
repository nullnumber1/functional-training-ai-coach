package com.nullnumber1.aifit.core.catalog

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.SerializationException

class CatalogSourceTest {

  private val asset = File("src/main/assets/catalog/functional.json")

  private fun assetOpener() = AssetOpener { path ->
    assertEquals(CatalogSource.DEFAULT_PATH, path)
    asset.inputStream()
  }

  private fun jsonOf(vararg ids: String): String =
    ids.joinToString(prefix = "[", postfix = "]") { id ->
      """{"id":"$id","name":"$id","pattern":"core","equipment":["bodyweight"],""" +
        """"primaryMuscles":["abdominals"],"instructions":["One.","Two."],"images":[]}"""
    }

  @Test
  fun `flat equipment entry decodes as one equipment option`() {
    val opener = AssetOpener { jsonOf("air_squat").byteInputStream() }
    val exercise = CatalogSource(opener).load().single()
    assertEquals(listOf(Equipment.Bodyweight), exercise.equipment)
    assertEquals(listOf(listOf(Equipment.Bodyweight)), exercise.equipmentOptions)
  }

  @Test
  fun `explicit equipment options win over the flat equipment field`() {
    val opener = AssetOpener {
      ("""[{"id":"goblet","name":"Goblet","pattern":"squat","equipment":["dumbbell"],""" +
          """"equipmentOptions":[["kettlebell"]]}]""")
        .byteInputStream()
    }
    val exercise = CatalogSource(opener).load().single()
    assertEquals(listOf(Equipment.Dumbbell), exercise.equipment)
    assertEquals(listOf(listOf(Equipment.Kettlebell)), exercise.equipmentOptions)
  }

  @Test
  fun `asset holds at least 30 exercises including every required one`() {
    val exercises = CatalogSource(assetOpener()).load()
    val ids = exercises.map { it.id.value }.toSet()
    assertEquals(ids.size, exercises.size)
    assertTrue(exercises.size >= 30, "Expected at least 30 exercises, got ${exercises.size}")
    val missing = REQUIRED_IDS - ids
    assertTrue(missing.isEmpty(), "Missing required exercises: $missing")
  }

  @Test
  fun `asset exercises have complete well formed fields`() {
    val exercises = CatalogSource(assetOpener()).load()
    exercises.forEach { exercise ->
      assertTrue(exercise.id.value.matches(ID_PATTERN), "Not snake_case: ${exercise.id.value}")
      assertTrue(exercise.name.isNotBlank(), "Blank name for ${exercise.id.value}")
      assertTrue(exercise.equipment.isNotEmpty(), "No equipment for ${exercise.id.value}")
      assertTrue(
        exercise.primaryMuscles.isNotEmpty(),
        "No primary muscles for ${exercise.id.value}",
      )
      assertTrue(
        exercise.instructions.size in MIN_INSTRUCTIONS..MAX_INSTRUCTIONS,
        "Wrong instruction count for ${exercise.id.value}",
      )
      assertTrue(
        exercise.instructions.all { it.isNotBlank() && it.length <= MAX_STEP_LENGTH },
        "Long or blank instruction for ${exercise.id.value}",
      )
      assertTrue(exercise.images.isEmpty(), "Images for ${exercise.id.value}")
    }
  }

  @Test
  fun `duplicate ids are a load error`() {
    val opener = AssetOpener { jsonOf("air_squat", "air_squat").byteInputStream() }
    val error = assertFailsWith<CatalogLoadException> { CatalogSource(opener).load() }
    assertTrue(
      "air_squat" in error.message.orEmpty(),
      "Error must name the duplicate: ${error.message}",
    )
  }

  @Test
  fun `malformed JSON is a load error keeping the parse cause`() {
    val opener = AssetOpener { """[{"id":"air_squat"]""".byteInputStream() }
    val error = assertFailsWith<CatalogLoadException> { CatalogSource(opener).load() }
    assertTrue(error.cause is SerializationException, "Must keep the parse cause: ${error.cause}")
    assertTrue(CatalogSource.DEFAULT_PATH in error.message.orEmpty(), "Error: ${error.message}")
  }

  @Test
  fun `handwritten catalog declares dumbbell and kettlebell alternatives`() {
    val byId = CatalogSource(assetOpener()).load().associateBy { it.id.value }
    val expected =
      mapOf(
        "kettlebell_goblet_squat" to
          listOf(listOf(Equipment.Kettlebell), listOf(Equipment.Dumbbell)),
        "thruster" to
          listOf(
            listOf(Equipment.Barbell),
            listOf(Equipment.Dumbbell),
            listOf(Equipment.Kettlebell),
          ),
        "farmer_carry" to listOf(listOf(Equipment.Dumbbell), listOf(Equipment.Kettlebell)),
        "dumbbell_snatch" to listOf(listOf(Equipment.Dumbbell), listOf(Equipment.Kettlebell)),
        "dumbbell_clean_and_jerk" to
          listOf(listOf(Equipment.Dumbbell), listOf(Equipment.Kettlebell)),
        "single_arm_row" to listOf(listOf(Equipment.Dumbbell), listOf(Equipment.Kettlebell)),
        "push_press" to
          listOf(
            listOf(Equipment.Barbell),
            listOf(Equipment.Dumbbell),
            listOf(Equipment.Kettlebell),
          ),
        "weighted_lunge" to listOf(listOf(Equipment.Dumbbell), listOf(Equipment.Kettlebell)),
      )
    expected.forEach { (id, options) ->
      assertEquals(options, byId.getValue(id).equipmentOptions, id)
    }
    assertEquals(
      listOf(listOf(Equipment.Kettlebell)),
      byId.getValue("kettlebell_swing_russian").equipmentOptions,
      "Swings stay kettlebell only",
    )
  }

  @Test
  fun `toes to bar is tagged as a core movement`() {
    val exercises = CatalogSource(assetOpener()).load()
    val toesToBar = exercises.first { it.id.value == "toes_to_bar" }
    assertEquals(MovementPattern.Core, toesToBar.pattern)
  }

  @Test
  fun `opener receives the configured asset path`() {
    val requested = mutableListOf<String>()
    val opener = AssetOpener { path ->
      requested.add(path)
      jsonOf("air_squat").byteInputStream()
    }
    val exercises = CatalogSource(opener, "catalog/custom.json").load()
    assertEquals(listOf("catalog/custom.json"), requested)
    assertEquals(listOf("air_squat"), exercises.map { it.id.value })
  }

  private companion object {
    const val MIN_INSTRUCTIONS = 2
    const val MAX_INSTRUCTIONS = 4
    const val MAX_STEP_LENGTH = 100
    val ID_PATTERN = Regex("^[a-z0-9]+(_[a-z0-9]+)*$")
    val REQUIRED_IDS =
      setOf(
        "wall_ball",
        "thruster",
        "kettlebell_swing_russian",
        "kettlebell_swing_american",
        "kettlebell_goblet_squat",
        "burpee",
        "burpee_box_jump_over",
        "box_jump",
        "box_step_up",
        "double_under",
        "single_under",
        "row_calories",
        "ski_erg_calories",
        "air_bike_calories",
        "air_runner_run",
        "toes_to_bar",
        "hanging_knee_raise",
        "strict_pull_up",
        "kipping_pull_up",
        "ring_row",
        "push_up",
        "handstand_push_up_pike",
        "dumbbell_snatch",
        "dumbbell_clean_and_jerk",
        "devil_press",
        "farmer_carry",
        "sandbag_medicine_ball_carry",
        "sit_up",
        "hollow_hold",
        "plank",
        "walking_lunge",
        "air_squat",
      )
  }
}
