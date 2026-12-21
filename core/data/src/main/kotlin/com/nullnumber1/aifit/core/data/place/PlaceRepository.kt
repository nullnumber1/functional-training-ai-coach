package com.nullnumber1.aifit.core.data.place

import com.nullnumber1.aifit.core.data.db.PlaceDao
import com.nullnumber1.aifit.core.data.db.PlaceEntity
import com.nullnumber1.aifit.core.data.db.PlaceEquipmentEntity
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.inventoryNoteOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Places and their inventories (F2, F17). Bodyweight is implied and never stored. */
interface PlaceRepository {
  fun observeAll(): Flow<List<Place>>

  suspend fun get(id: String): Place?

  /** First gym in stable id order; the bridge for callers of the deprecated equipment API. */
  suspend fun firstGym(): Place?

  suspend fun upsert(place: Place)

  /** Clears the workouts of [id] and fails when it is the last place: F17 requires at least one. */
  suspend fun delete(id: String)

  suspend fun setItemStatus(placeId: String, ref: EquipmentRef, status: EquipmentStatus)

  suspend fun addItem(
    placeId: String,
    ref: EquipmentRef,
    status: EquipmentStatus = EquipmentStatus.Unverified,
  )

  suspend fun removeItem(placeId: String, ref: EquipmentRef)
}

class RoomPlaceRepository(private val dao: PlaceDao) : PlaceRepository {
  override fun observeAll(): Flow<List<Place>> =
    combine(dao.observeAll(), dao.observeItems()) { rows, items ->
      val byPlace = items.groupBy(PlaceEquipmentEntity::placeId)
      rows.map { it.toPlace(byPlace[it.id].orEmpty()) }
    }

  override suspend fun get(id: String): Place? = dao.get(id)?.toPlace(dao.items(id))

  override suspend fun firstGym(): Place? = dao.firstGym()?.let { it.toPlace(dao.items(it.id)) }

  override suspend fun upsert(place: Place) {
    require(place.id.isNotBlank() && place.name.isNotBlank()) { "Place id and name must be set" }
    val existing = dao.get(place.id)
    // An update keeps the original creation ordinal; a new place appends after every survivor.
    dao.replace(place.toEntity(existing?.createdOrder ?: dao.nextCreatedOrder()), place.toItems())
  }

  override suspend fun delete(id: String) = dao.deleteWithWorkouts(id)

  override suspend fun setItemStatus(placeId: String, ref: EquipmentRef, status: EquipmentStatus) {
    check(ref != EquipmentRef.BuiltIn(Equipment.Bodyweight)) {
      "Bodyweight is always available"
    }
    dao.upsertItem(PlaceEquipmentEntity(placeId, ref, status))
  }

  override suspend fun addItem(placeId: String, ref: EquipmentRef, status: EquipmentStatus) {
    setItemStatus(placeId, ref, status)
  }

  override suspend fun removeItem(placeId: String, ref: EquipmentRef) = dao.deleteItem(placeId, ref)
}

private fun PlaceEntity.toPlace(items: List<PlaceEquipmentEntity>) =
  Place(
    id = id,
    name = name,
    type = type,
    inventory = items.associate { it.ref to it.status },
    location = if (lat != null && lon != null) GeoPoint(lat, lon) else null,
    weatherMatters = weatherMatters,
    inventoryNote = inventoryNote,
  )

private fun Place.toEntity(createdOrder: Long) =
  PlaceEntity(
    id = id,
    name = name,
    type = type,
    lat = location?.lat,
    lon = location?.lon,
    weatherMatters = weatherMatters,
    createdOrder = createdOrder,
    inventoryNote = inventoryNote.inventoryNoteOrNull(),
  )

private fun Place.toItems() = inventory.map { (ref, status) ->
  PlaceEquipmentEntity(id, ref, status)
}
