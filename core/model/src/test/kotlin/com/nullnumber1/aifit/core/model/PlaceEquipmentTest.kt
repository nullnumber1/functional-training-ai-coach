package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlaceEquipmentTest {
  private fun builtIn(equipment: Equipment): EquipmentRef = EquipmentRef.BuiltIn(equipment)

  @Test
  fun `carried overrides a non available mark at the place`() {
    val inventory =
      mapOf(
        builtIn(Equipment.Barbell) to EquipmentStatus.Available,
        builtIn(Equipment.Dumbbell) to EquipmentStatus.Missing,
        builtIn(Equipment.Kettlebell) to EquipmentStatus.Unverified,
      )

    val available =
      availableEquipmentAt(inventory, setOf(builtIn(Equipment.Dumbbell), builtIn(Equipment.Rower)))

    assertEquals(
      setOf(Equipment.Barbell, Equipment.Dumbbell, Equipment.Rower),
      available,
    )
  }

  @Test
  fun `custom refs never enter the built in equipment set`() {
    val inventory =
      mapOf(
        EquipmentRef.Custom("outdoor_press") to EquipmentStatus.Available,
        builtIn(Equipment.PullUpBar) to EquipmentStatus.Available,
      )

    assertEquals(setOf(Equipment.PullUpBar), availableEquipmentAt(inventory))
  }

  @Test
  fun `a run needs a running route available at the place`() {
    val catalog = mapOf("run" to listOf(listOf(Equipment.RunningRoute)))
    val outdoor =
      WorkoutValidator(
        catalog,
        availableEquipmentAt(
          mapOf<EquipmentRef, EquipmentStatus>(
            builtIn(Equipment.RunningRoute) to EquipmentStatus.Available,
          ),
        ),
      )
    val gym =
      WorkoutValidator(
        catalog,
        availableEquipmentAt(
          mapOf<EquipmentRef, EquipmentStatus>(
            builtIn(Equipment.Barbell) to EquipmentStatus.Available,
          ),
        ),
      )
    val run =
      WorkoutPlan(
        "Outdoor session",
        "Because.",
        40,
        listOf(
          Block(
            BlockKind.Metcon,
            BlockFormat.ForTime,
            TimerSpec(null, 600, null, null, null, null),
            listOf(Item("run", null, null, null, null, 3000, null, null, null, null)),
            null,
          ),
        ),
      )

    assertEquals(emptyList(), outdoor.validate(run, null))
    assertTrue(
      gym.validate(run, null).any { "run" in it && "RunningRoute" in it },
      "${gym.validate(run, null)}",
    )
  }
}
