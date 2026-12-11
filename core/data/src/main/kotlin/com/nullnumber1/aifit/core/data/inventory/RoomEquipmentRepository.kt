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
 * Legacy view of the first gym place (F17). It reports the gym starting set of F2 plus items the
 * user stored explicitly, never the whole equipment pool. New code must read the inventory of the
 * selected place from [PlaceRepository] instead; this bridge only keeps the old callers compiling.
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
    val stored: Map<Equipment, EquipmentStatus> =
      gym.inventory
        .filterKeys { it is EquipmentRef.BuiltIn }
        .mapKeys { (ref, _) -> (ref as EquipmentRef.BuiltIn).equipment }
    val startingSet =
      DefaultInventory.statuses + stored.filterKeys { it !in DefaultInventory.statuses }
    val inventory =
      buildMap<EquipmentRef, EquipmentStatus> {
        startingSet.forEach { (equipment, default) ->
          put(EquipmentRef.BuiltIn(equipment), statuses[equipment] ?: default)
        }
        gym.inventory
          .filterKeys { it is EquipmentRef.Custom }
          .forEach { (ref, status) ->
            put(ref, status)
          }
      }
    places.upsert(gym.copy(inventory = inventory))
  }

  /** Fresh databases already have a gym; the fallback covers a store that has none. */
  private suspend fun firstGym(): Place =
    places.firstGym()
      ?: Place(
          id = DefaultInventory.GYM_ID,
          name = "Gym",
          type = PlaceType.Gym,
          inventory = defaultItems(),
        )
        .also { places.upsert(it) }

  private fun withDefaults(place: Place?): Map<Equipment, EquipmentStatus> {
    val stored: Map<Equipment, EquipmentStatus> =
      place
        ?.inventory
        ?.filterKeys { it is EquipmentRef.BuiltIn }
        ?.mapKeys { (ref, _) -> (ref as EquipmentRef.BuiltIn).equipment }
        .orEmpty()
    // Stored statuses win; items outside the starting set stay when the user added them.
    return DefaultInventory.statuses + stored
  }

  /** The starting set of a new gym; the rest of the pool is searched, not preloaded. */
  private fun defaultItems(): Map<EquipmentRef, EquipmentStatus> =
    DefaultInventory.statuses.mapKeys { (equipment, _) -> EquipmentRef.BuiltIn(equipment) }
}
