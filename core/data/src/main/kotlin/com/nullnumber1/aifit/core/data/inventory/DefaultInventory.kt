package com.nullnumber1.aifit.core.data.inventory

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus

/** Starting inventory (F2): only named equipment is available, the rest is not verified yet. */
object DefaultInventory {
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
    check(statuses.size == Equipment.entries.size - 1) {
      "Default inventory must cover every equipment except Bodyweight"
    }
  }
}
