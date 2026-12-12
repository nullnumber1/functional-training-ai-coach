package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.data.inventory.CarriedEquipmentRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-memory repositories for previews and tests: every write is immediate and observable without a
 * database. Production code always receives the Room repositories from the app graph.
 */
internal class FakePlaces(initial: List<Place> = emptyList()) : PlaceRepository {
  private val flow = MutableStateFlow(initial)

  val snapshot: List<Place>
    get() = flow.value

  override fun observeAll(): Flow<List<Place>> = flow

  override suspend fun get(id: String): Place? = flow.value.firstOrNull { it.id == id }

  override suspend fun firstGym(): Place? = flow.value.firstOrNull { it.type.name == "Gym" }

  /** Every name passed to [upsert], in order, so tests can prove a blank name is never written. */
  val upsertedNames = mutableListOf<String>()

  override suspend fun upsert(place: Place) {
    upsertedNames += place.name
    flow.update { rows ->
      if (rows.any { it.id == place.id }) rows.map { if (it.id == place.id) place else it }
      else rows + place
    }
  }

  override suspend fun delete(id: String) {
    check(flow.value.size > 1) { "The last place cannot be deleted" }
    flow.update { rows -> rows.filterNot { it.id == id } }
  }

  override suspend fun setItemStatus(placeId: String, ref: EquipmentRef, status: EquipmentStatus) {
    flow.update { rows ->
      rows.map { place ->
        if (place.id == placeId) place.copy(inventory = place.inventory + (ref to status))
        else place
      }
    }
  }

  override suspend fun addItem(placeId: String, ref: EquipmentRef, status: EquipmentStatus) =
    setItemStatus(placeId, ref, status)

  override suspend fun removeItem(placeId: String, ref: EquipmentRef) {
    flow.update { rows ->
      rows.map { place ->
        if (place.id == placeId) place.copy(inventory = place.inventory - ref) else place
      }
    }
  }
}

internal class FakePool : EquipmentPoolRepository {
  private val flow =
    MutableStateFlow(
      Equipment.entries
        .filter { it != Equipment.Bodyweight }
        .map<Equipment, EquipmentRef> { EquipmentRef.BuiltIn(it) },
    )
  private val names = MutableStateFlow(emptyMap<String, String>())
  private var sequence = 0

  val snapshot: List<EquipmentRef>
    get() = flow.value

  override fun observe(): Flow<List<EquipmentRef>> = flow

  override suspend fun all(): List<EquipmentRef> = flow.value

  override suspend fun custom(): List<CustomEquipment> =
    names.value.map { (id, name) -> CustomEquipment(id, name) }

  override suspend fun add(name: String): CustomEquipment {
    val item = CustomEquipment("custom_${++sequence}", name.trim())
    names.update { it + (item.id to item.name) }
    flow.update { it + EquipmentRef.Custom(item.id) }
    return item
  }
}

internal class FakeCarried : CarriedEquipmentRepository {
  private val flow = MutableStateFlow(emptySet<EquipmentRef>())

  override fun observe(): Flow<Set<EquipmentRef>> = flow

  override suspend fun current(): Set<EquipmentRef> = flow.value

  override suspend fun add(ref: EquipmentRef) {
    flow.update { it + ref }
  }

  override suspend fun remove(ref: EquipmentRef) {
    flow.update { it - ref }
  }

  override suspend fun replaceAll(refs: Set<EquipmentRef>) {
    flow.value = refs
  }
}
