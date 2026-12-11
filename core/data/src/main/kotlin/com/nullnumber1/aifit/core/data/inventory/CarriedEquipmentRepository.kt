package com.nullnumber1.aifit.core.data.inventory

import com.nullnumber1.aifit.core.data.db.CarriedEquipmentDao
import com.nullnumber1.aifit.core.data.db.CarriedEquipmentEntity
import com.nullnumber1.aifit.core.model.EquipmentRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Portable items the user may bring to a place (F3, F17). */
interface CarriedEquipmentRepository {
  fun observe(): Flow<Set<EquipmentRef>>

  suspend fun current(): Set<EquipmentRef>

  suspend fun add(ref: EquipmentRef)

  suspend fun remove(ref: EquipmentRef)

  suspend fun replaceAll(refs: Set<EquipmentRef>)
}

class RoomCarriedEquipmentRepository(private val dao: CarriedEquipmentDao) :
  CarriedEquipmentRepository {
  override fun observe(): Flow<Set<EquipmentRef>> =
    dao.observe().map { rows -> rows.map(CarriedEquipmentEntity::ref).toSet() }

  override suspend fun current(): Set<EquipmentRef> =
    dao.all().map(CarriedEquipmentEntity::ref).toSet()

  override suspend fun add(ref: EquipmentRef) = dao.upsert(CarriedEquipmentEntity(ref))

  override suspend fun remove(ref: EquipmentRef) = dao.delete(ref.asText())

  override suspend fun replaceAll(refs: Set<EquipmentRef>) =
    dao.replaceAll(refs.map(::CarriedEquipmentEntity))
}
