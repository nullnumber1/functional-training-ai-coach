package com.nullnumber1.aifit.core.catalog

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TextLanguage
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Integrity of the outdoor, treadmill and outdoor-park movements in the catalog. */
class OutdoorParkCatalogTest {

  private val assets = File("src/main/assets")
  private val opener = AssetOpener { path -> File(assets, path).inputStream() }
  private val exercises: List<Exercise> by lazy { CatalogSource(opener).load() }
  private val byId by lazy { exercises.associateBy { it.id.value } }
  private val russianData by lazy { RussianCatalog(opener).load() }

  @Test
  fun `catalog loads with unique ids including every new movement once`() {
    val all = CatalogSource.bundled(opener).flatMap(CatalogSource::load)
    assertTrue(all.isNotEmpty(), "Empty catalog")
    assertEquals(all.size, all.map { it.id }.toSet().size, "Duplicate ids across assets")
    NEW_MOVEMENTS.forEach { movement ->
      assertEquals(1, all.count { it.id.value == movement.id }, "Expected one ${movement.id}")
    }
  }

  @Test
  fun `every new movement has its pattern and exactly one equipment option`() {
    NEW_MOVEMENTS.forEach { movement ->
      val exercise = assertNotNull(byId[movement.id], "Missing ${movement.id}")
      assertEquals(movement.pattern, exercise.pattern, movement.id)
      assertEquals(listOf(movement.equipment), exercise.equipment, movement.id)
      assertEquals(listOf(listOf(movement.equipment)), exercise.equipmentOptions, movement.id)
      assertTrue(
        exercise.available(mapOf(movement.equipment to EquipmentStatus.Available)),
        "${movement.id} is not available with its equipment",
      )
      assertTrue(
        !exercise.available(emptyMap()),
        "${movement.id} must not be available without equipment",
      )
    }
  }

  @Test
  fun `every new movement carries muscles level and short English steps`() {
    NEW_MOVEMENTS.forEach { movement ->
      val exercise = byId.getValue(movement.id)
      assertTrue(exercise.name.isNotBlank(), "Blank name for ${movement.id}")
      assertTrue(exercise.primaryMuscles.isNotEmpty(), "No muscles for ${movement.id}")
      assertNotNull(exercise.level, "No level for ${movement.id}")
      assertTrue(
        exercise.instructions.size in MIN_STEPS..MAX_STEPS,
        "Wrong step count for ${movement.id}",
      )
      assertTrue(
        exercise.instructions.all { it.isNotBlank() && it.length <= MAX_STEP_LENGTH },
        "Blank or long step for ${movement.id}",
      )
    }
  }

  @Test
  fun `russian layer names every new movement and keeps steps in English`() {
    NEW_MOVEMENTS.forEach { movement ->
      val exercise = byId.getValue(movement.id)
      val entry = assertNotNull(russianData.entries[movement.id], "No ru name for ${movement.id}")
      assertTrue(entry.name.isNotBlank(), "Blank ru name for ${movement.id}")
      assertTrue(entry.instructions.isEmpty(), "Ru steps must stay empty for ${movement.id}")
      assertEquals(RuTextMode.NONE, entry.source?.textMode, movement.id)
      val text = exerciseText(exercise, entry, russianData.sources, TextLanguage.RU)
      assertEquals(entry.name, text.nameLocal, movement.id)
      assertEquals(TextLanguage.EN, text.stepsLanguage, movement.id)
      assertEquals(exercise.instructions, text.steps, movement.id)
    }
  }

  @Test
  fun `outdoor park names match the equipment labels`() {
    val expected =
      mapOf(
        "parallel_bar_dip" to "Отжимания на брусьях",
        "parallel_bar_support_hold" to "Удержание упора на брусьях",
        "monkey_bar_traverse" to "Передвижение по рукоходу",
      )
    expected.forEach { (id, name) ->
      assertEquals(name, russianData.entries.getValue(id).name, id)
    }
  }

  private data class Movement(
    val id: String,
    val pattern: MovementPattern,
    val equipment: Equipment,
  )

  private companion object {
    const val MIN_STEPS = 2
    const val MAX_STEPS = 4
    const val MAX_STEP_LENGTH = 100
    val NEW_MOVEMENTS =
      listOf(
        Movement("outdoor_run", MovementPattern.Locomotion, Equipment.RunningRoute),
        Movement("treadmill_run", MovementPattern.Locomotion, Equipment.Treadmill),
        Movement("parallel_bar_dip", MovementPattern.PushVertical, Equipment.ParallelBars),
        Movement("parallel_bar_support_hold", MovementPattern.Core, Equipment.ParallelBars),
        Movement("monkey_bar_traverse", MovementPattern.PullVertical, Equipment.MonkeyBars),
        Movement("low_bar_row", MovementPattern.PullHorizontal, Equipment.LowBar),
        Movement("bench_step_up", MovementPattern.Squat, Equipment.Bench),
        Movement("bench_box_jump", MovementPattern.Locomotion, Equipment.Bench),
        Movement("knees_to_elbows_bar", MovementPattern.Core, Equipment.PullUpBar),
      )
  }
}
