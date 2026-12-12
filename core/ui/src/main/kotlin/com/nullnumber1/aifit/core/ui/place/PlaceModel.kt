package com.nullnumber1.aifit.core.ui.place

import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import java.util.Locale
import kotlinx.serialization.Serializable

/**
 * Draft of one place in the shared place editor. An allocated id stays stable before the first
 * save; [nameError] keeps a blank name out of storage. A draft never holds a location, which is
 * edited on a separate screen and preserved from the stored place when available.
 */
@Serializable
data class PlaceDraft(
  val id: String,
  val name: String,
  val type: PlaceType,
  val weatherMatters: Boolean,
  val inventory: Map<EquipmentRef, EquipmentStatus> = emptyMap(),
  val nameError: Boolean = false,
) {
  /** A blank draft name never overwrites the stored one. */
  fun asPlace(existing: Place? = null): Place =
    Place(
      id = id,
      name = name.trim().ifEmpty { existing?.name.orEmpty() },
      type = type,
      inventory = inventory,
      location = existing?.location,
      weatherMatters = weatherMatters,
    )
}

/** One item of the equipment pool; [customName] is present only for user-defined items. */
data class EquipmentItemUi(val ref: EquipmentRef, val customName: String? = null)

/** Where a picker writes: the inventory of one place, or the carried set. */
sealed interface PickerTarget {
  data class Place(val id: String) : PickerTarget

  data object Carried : PickerTarget
}

/** F2: a new gym starts from the current gym set; other types start empty with suggestions. */
fun startingInventory(type: PlaceType): Map<EquipmentRef, EquipmentStatus> =
  if (type == PlaceType.Gym) {
    DefaultInventory.statuses.mapKeys { (equipment, _) -> EquipmentRef.BuiltIn(equipment) }
  } else {
    emptyMap()
  }

/** F17: weather matters outdoors, but not in a gym or at home. */
fun defaultsFor(type: PlaceType): Boolean =
  type == PlaceType.Outdoors || type == PlaceType.OutdoorPark

/** Case and `ё` insensitive key, matching the catalog's name search. */
fun searchKey(value: String): String = value.lowercase(Locale.ROOT).replace('ё', 'е')

/** Matches the localized name the user sees, never the enum constant or storage id. */
fun EquipmentItemUi.matches(query: String, label: String): Boolean =
  searchKey(label).contains(searchKey(query.trim()))
