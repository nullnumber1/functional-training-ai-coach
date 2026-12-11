package com.nullnumber1.aifit.core.catalog

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.MovementPattern
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CatalogFilterTest {

  private fun exercise(
    id: String,
    equipment: List<Equipment>,
    equipmentOptions: List<List<Equipment>> = listOf(equipment),
  ) = Exercise(ExerciseId(id), id, MovementPattern.Core, equipment, equipmentOptions)

  private val bodyweight = exercise("air_squat", listOf(Equipment.Bodyweight))
  private val rower = exercise("row_calories", listOf(Equipment.Rower))
  private val burpeeBox =
    exercise("burpee_box_jump_over", listOf(Equipment.Bodyweight, Equipment.Box))

  @Test
  fun `bodyweight exercises ignore inventory`() {
    assertTrue(bodyweight.available(emptyMap()))
    assertTrue(bodyweight.available(mapOf(Equipment.Bodyweight to EquipmentStatus.Missing)))
    assertTrue(bodyweight.available(mapOf(Equipment.Bodyweight to EquipmentStatus.Unverified)))
  }

  @Test
  fun `equipment must be available`() {
    assertTrue(rower.available(mapOf(Equipment.Rower to EquipmentStatus.Available)))
    assertFalse(rower.available(emptyMap()))
    assertFalse(rower.available(mapOf(Equipment.Rower to EquipmentStatus.Missing)))
    assertFalse(rower.available(mapOf(Equipment.Rower to EquipmentStatus.Unverified)))
  }

  @Test
  fun `every equipment item must be available`() {
    assertTrue(burpeeBox.available(mapOf(Equipment.Box to EquipmentStatus.Available)))
    assertFalse(burpeeBox.available(mapOf(Equipment.Box to EquipmentStatus.Missing)))
    assertFalse(burpeeBox.available(emptyMap()))
  }

  @Test
  fun `any one available equipment option keeps the exercise`() {
    val goblet =
      exercise(
        "kettlebell_goblet_squat",
        listOf(Equipment.Kettlebell),
        listOf(listOf(Equipment.Dumbbell), listOf(Equipment.Kettlebell)),
      )
    val dumbbellOnly =
      exercise(
        "dumbbell_row",
        listOf(Equipment.Dumbbell),
        listOf(listOf(Equipment.Dumbbell)),
      )
    val kettlebellOnly = mapOf(Equipment.Kettlebell to EquipmentStatus.Available)
    assertTrue(goblet.available(kettlebellOnly))
    assertFalse(dumbbellOnly.available(kettlebellOnly))
    assertEquals(listOf(goblet), listOf(goblet, dumbbellOnly).available(kettlebellOnly))
  }

  @Test
  fun `filters a catalog by inventory`() {
    val catalog = listOf(bodyweight, rower, burpeeBox)
    assertEquals(
      listOf(bodyweight, rower),
      catalog.available(mapOf(Equipment.Rower to EquipmentStatus.Available)),
    )
    assertEquals(listOf(bodyweight), catalog.available(emptyMap()))
  }
}
