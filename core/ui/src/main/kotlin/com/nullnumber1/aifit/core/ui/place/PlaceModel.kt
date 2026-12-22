package com.nullnumber1.aifit.core.ui.place

import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.inventoryNoteOrNull
import java.util.Locale
import kotlinx.serialization.Serializable

/**
 * Draft of one place in the shared place editor. An allocated id stays stable before the first
 * save; [nameError] keeps a blank name out of storage. [location] is edited only by a host that has
 * a location editor; a host without one keeps the stored place's location on save.
 */
@Serializable
data class PlaceDraft(
  val id: String,
  val name: String,
  val type: PlaceType,
  val weatherMatters: Boolean,
  val inventory: Map<EquipmentRef, EquipmentStatus> = emptyMap(),
  val nameError: Boolean = false,
  /** Rounded before it reaches this draft; null means the field is empty (F17). */
  val location: GeoPoint? = null,
  /** An item was added, removed or had its status changed, so a type change keeps the inventory. */
  val inventoryEdited: Boolean = false,
  /** The weather switch was changed, so a type change keeps its value. */
  val weatherTouched: Boolean = false,
  /** One free-text note about the inventory and the limits of this place (F2). */
  val inventoryNote: String = "",
) {
  /**
   * A blank draft name never overwrites the stored one. [location] defaults to the stored value, so
   * a host without a location editor cannot clear it; the Settings editor passes its own.
   */
  fun asPlace(existing: Place? = null, location: GeoPoint? = existing?.location): Place =
    Place(
      id = id,
      name = name.trim().ifEmpty { existing?.name.orEmpty() },
      type = type,
      inventory = inventory,
      location = location,
      weatherMatters = weatherMatters,
      inventoryNote = inventoryNote.inventoryNoteOrNull(),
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
