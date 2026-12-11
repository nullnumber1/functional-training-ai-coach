package com.nullnumber1.aifit.core.data.inventory

import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus

/** Starting inventory (F2): only named equipment is available, the rest is not verified yet. */
object DefaultInventory {
  /** Id of the gym place created by the v3 migration and the legacy equipment bridge. */
  const val GYM_ID = DEFAULT_PLACE_ID

  /** Name the migration gives the default gym; screens localize this unedited name. */
  const val GYM_NAME = "Gym"

  /** In the pool and suggested for other places, but absent from a new gym set (F2). */
  private val NOT_IN_GYM =
    setOf(
      Equipment.ParallelBars,
      Equipment.MonkeyBars,
      Equipment.LowBar,
      Equipment.Treadmill,
      Equipment.RunningRoute,
    )

  val statuses: Map<Equipment, EquipmentStatus> =
    mapOf(
      Equipment.Barbell to EquipmentStatus.Available,
      Equipment.Dumbbell to EquipmentStatus.Available,
      Equipment.Kettlebell to EquipmentStatus.Available,
      Equipment.PullUpBar to EquipmentStatus.Available,
      Equipment.Box to EquipmentStatus.Available,
      Equipment.MedicineBall to EquipmentStatus.Available,
      Equipment.Rower to EquipmentStatus.Available,
      Equipment.SkiErg to EquipmentStatus.Available,
      Equipment.AirBike to EquipmentStatus.Available,
      Equipment.AirRunner to EquipmentStatus.Available,
      Equipment.JumpRope to EquipmentStatus.Available,
      Equipment.Rings to EquipmentStatus.Unverified,
      Equipment.WallBall to EquipmentStatus.Unverified,
      Equipment.Bench to EquipmentStatus.Unverified,
      Equipment.Cable to EquipmentStatus.Unverified,
      Equipment.Band to EquipmentStatus.Unverified,
    )

  init {
    check(
      statuses.keys == Equipment.entries.toSet() - Equipment.Bodyweight - NOT_IN_GYM,
    ) {
      "Default inventory must cover the gym set, without bodyweight or outdoor-only items"
    }
  }
}
