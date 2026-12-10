package com.nullnumber1.aifit.core.data.inventory

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import kotlinx.coroutines.flow.Flow

/** Inventory of the gym. Bodyweight is implied and never part of the map. */
interface EquipmentRepository {
  fun observe(): Flow<Map<Equipment, EquipmentStatus>>

  suspend fun current(): Map<Equipment, EquipmentStatus>

  suspend fun setStatus(equipment: Equipment, status: EquipmentStatus)

  /** Import: missing entries fall back to [DefaultInventory]. */
  suspend fun replaceAll(statuses: Map<Equipment, EquipmentStatus>)
}
