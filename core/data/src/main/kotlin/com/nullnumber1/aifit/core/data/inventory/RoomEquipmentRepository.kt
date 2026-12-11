package com.nullnumber1.aifit.core.data.inventory

import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Legacy view of the first gym place (F17). It exposes the whole equipment pool, including items
 * outside the gym starting set. New code must read the inventory of the selected place from
 * [PlaceRepository] instead; this bridge only keeps the old callers compiling.
 */
@Deprecated(
  "Use PlaceRepository for the selected place; this bridge reads the first gym place only.",
)
class RoomEquipmentRepository(private val places: PlaceRepository) : EquipmentRepository {

  override fun observe(): Flow<Map<Equipment, EquipmentStatus>> =
    places.observeAll().map { rows ->
      withDefaults(rows.firstOrNull { it.type == PlaceType.Gym })
    }

  override suspend fun current(): Map<Equipment, EquipmentStatus> = withDefaults(places.firstGym())

  override suspend fun setStatus(equipment: Equipment, status: EquipmentStatus) {
    require(equipment != Equipment.Bodyweight) { "Bodyweight is always available" }
    val gym = firstGym()
    places.setItemStatus(gym.id, EquipmentRef.BuiltIn(equipment), status)
  }

  override suspend fun replaceAll(statuses: Map<Equipment, EquipmentStatus>) {
    require(Equipment.Bodyweight !in statuses) { "Bodyweight is always available" }
    val gym = firstGym()
    val inventory = gym.inventory.filterKeys { it is EquipmentRef.Custom }.toMutableMap()
    poolDefaults().forEach { (equipment, default) ->
      inventory[EquipmentRef.BuiltIn(equipment)] = statuses[equipment] ?: default
    }
    places.upsert(gym.copy(inventory = inventory))
  }

  /** A fresh install has no place yet; the first write creates the same gym the migration does. */
  private suspend fun firstGym(): Place =
    places.firstGym()
      ?: Place(
          id = DefaultInventory.GYM_ID,
          name = "Gym",
          type = PlaceType.Gym,
          inventory = poolDefaults().mapKeys { (equipment, _) -> EquipmentRef.BuiltIn(equipment) },
        )
        .also { places.upsert(it) }

  private fun withDefaults(place: Place?): Map<Equipment, EquipmentStatus> {
    val stored =
      place
        ?.inventory
        ?.filterKeys { it is EquipmentRef.BuiltIn }
        ?.mapKeys { (ref, _) -> (ref as EquipmentRef.BuiltIn).equipment }
        .orEmpty()
    return poolDefaults().mapValues { (equipment, default) -> stored[equipment] ?: default }
  }

  /** Every pool item: the gym starting set plus the other items as not checked (F2). */
  private fun poolDefaults(): Map<Equipment, EquipmentStatus> =
    Equipment.entries
      .filter { it != Equipment.Bodyweight }
      .associateWith { DefaultInventory.statuses[it] ?: EquipmentStatus.Unverified }
}
