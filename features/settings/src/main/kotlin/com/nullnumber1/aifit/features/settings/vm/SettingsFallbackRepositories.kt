package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.data.inventory.CarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-memory defaults used when no repositories are supplied (previews and ordinary construction).
 * The owning app supplies its persisted repositories through the approved wiring path.
 */
internal object FallbackPlaces : PlaceRepository {
  private val rows =
    MutableStateFlow(
      listOf(
        Place(
          id = DefaultInventory.GYM_ID,
          name = DefaultInventory.GYM_NAME,
          type = PlaceType.Gym,
          inventory = startingInventory(PlaceType.Gym),
        ),
      ),
    )

  override fun observeAll(): Flow<List<Place>> = rows

  override suspend fun get(id: String): Place? = rows.value.firstOrNull { it.id == id }

  override suspend fun firstGym(): Place? = rows.value.firstOrNull { it.type == PlaceType.Gym }

  override suspend fun upsert(place: Place) {
    rows.update { list ->
      if (list.any { it.id == place.id }) list.map { if (it.id == place.id) place else it }
      else list + place
    }
  }

  override suspend fun delete(id: String) {
    check(rows.value.size > 1) { "The last place cannot be deleted" }
    rows.update { it.filterNot { row -> row.id == id } }
  }

  override suspend fun setItemStatus(placeId: String, ref: EquipmentRef, status: EquipmentStatus) {
    rows.update { list ->
      list.map { place ->
        if (place.id == placeId) place.copy(inventory = place.inventory + (ref to status))
        else place
      }
    }
  }

  override suspend fun addItem(placeId: String, ref: EquipmentRef, status: EquipmentStatus) =
    setItemStatus(placeId, ref, status)

  override suspend fun removeItem(placeId: String, ref: EquipmentRef) {
    rows.update { list ->
      list.map { place ->
        if (place.id == placeId) place.copy(inventory = place.inventory - ref) else place
      }
    }
  }
}

internal object FallbackPool : EquipmentPoolRepository {
  private val custom = mutableListOf<CustomEquipment>()
  private val refs =
    MutableStateFlow(
      Equipment.entries
        .filter { it != Equipment.Bodyweight }
        .map<Equipment, EquipmentRef> {
          EquipmentRef.BuiltIn(it)
        },
    )

  override fun observe(): Flow<List<EquipmentRef>> = refs

  override suspend fun all(): List<EquipmentRef> = refs.value

  override suspend fun custom(): List<CustomEquipment> = custom.toList()

  override suspend fun add(name: String): CustomEquipment {
    val item = CustomEquipment("custom_${UUID.randomUUID()}", name.trim())
    custom += item
    refs.update { it + EquipmentRef.Custom(item.id) }
    return item
  }
}

internal object FallbackCarried : CarriedEquipmentRepository {
  private val refs = MutableStateFlow(emptySet<EquipmentRef>())

  override fun observe(): Flow<Set<EquipmentRef>> = refs

  override suspend fun current(): Set<EquipmentRef> = refs.value

  override suspend fun add(ref: EquipmentRef) {
    refs.update { it + ref }
  }

  override suspend fun remove(ref: EquipmentRef) {
    refs.update { it - ref }
  }

  override suspend fun replaceAll(refs: Set<EquipmentRef>) {
    this@FallbackCarried.refs.value = refs
  }
}
