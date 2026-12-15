package com.nullnumber1.aifit.core.catalog

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MERGED_EXERCISE_IDS
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.resolveExerciseId
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A movement must have one catalog entry; old ids stay as display aliases only (#417). */
class CatalogMergeTest {

  private val assets = File("src/main/assets")
  private val all by lazy {
    CatalogSource.bundled(AssetOpener { path -> File(assets, path).inputStream() })
      .flatMap(CatalogSource::load)
  }

  @Test
  fun `every merged id stays out of the catalog while its kept id remains`() {
    val ids = all.map { it.id.value }.toSet()
    assertEquals(ids.size, all.size, "Duplicate catalog ids")
    MERGED_EXERCISE_IDS.forEach { (old, current) ->
      assertFalse(old in ids, "Merged id $old reappeared in the catalog")
      assertTrue(current in ids, "Kept id $current is missing")
      assertEquals(current, resolveExerciseId(old))
    }
    assertEquals("air_squat", resolveExerciseId("air_squat"))
  }

  @Test
  fun `treadmill running has one entry with the treadmill pattern`() {
    val running = all.filter { exercise ->
      val words = nameStem(exercise.name).split(' ')
      exercise.equipment.toSet() == setOf(Equipment.Treadmill) &&
        "treadmill" in words &&
        ("run" in words || "running" in words)
    }
    assertEquals(1, running.size, "Treadmill running is split: ${running.map { it.id.value }}")
    val entry = running.single()
    assertEquals("treadmill_run", entry.id.value)
    assertEquals(MovementPattern.Cardio, entry.pattern)

    // No two entries share an equipment set and a normalized name stem for this movement.
    val keys = running.map { it.equipment.toSet() to nameStem(it.name) }
    assertEquals(keys.toSet().size, keys.size)
  }

  private fun nameStem(name: String): String =
    name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()
}
