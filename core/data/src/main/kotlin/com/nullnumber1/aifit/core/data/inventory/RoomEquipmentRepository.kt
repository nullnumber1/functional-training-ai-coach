package com.nullnumber1.aifit.core.data.inventory

import com.nullnumber1.aifit.core.data.db.EquipmentDao
import com.nullnumber1.aifit.core.data.db.EquipmentStatusEntity
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Stored overrides on top of [DefaultInventory]; unlisted rows read as defaults. */
class RoomEquipmentRepository(private val dao: EquipmentDao) : EquipmentRepository {

  override fun observe(): Flow<Map<Equipment, EquipmentStatus>> = dao.observe().map(::withDefaults)

  override suspend fun current(): Map<Equipment, EquipmentStatus> = withDefaults(dao.all())

  override suspend fun setStatus(equipment: Equipment, status: EquipmentStatus) {
    require(equipment != Equipment.Bodyweight) { "Bodyweight is always available" }
    dao.upsert(listOf(EquipmentStatusEntity(equipment, status)))
  }

  override suspend fun replaceAll(statuses: Map<Equipment, EquipmentStatus>) {
    require(Equipment.Bodyweight !in statuses) { "Bodyweight is always available" }
    dao.replaceAll(statuses.map { (equipment, status) -> EquipmentStatusEntity(equipment, status) })
  }

  private fun withDefaults(rows: List<EquipmentStatusEntity>): Map<Equipment, EquipmentStatus> {
    val stored = rows.associate { it.equipment to it.status }
    return DefaultInventory.statuses.mapValues { (equipment, default) ->
      stored[equipment] ?: default
    }
  }
}
