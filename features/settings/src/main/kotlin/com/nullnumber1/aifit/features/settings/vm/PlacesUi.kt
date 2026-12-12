package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import java.util.Locale

/** Draft of the place sheet. A generated id is kept before the place is first saved. */
data class PlaceDraft(
  val id: String,
  val name: String,
  val type: PlaceType,
  val weatherMatters: Boolean,
  val inventory: Map<EquipmentRef, EquipmentStatus>,
  /** The name was edited to blank: the field shows an error and storage keeps the old name. */
  val nameError: Boolean = false,
  /** An item was added, removed or had its status changed, so a type change keeps the inventory. */
  val inventoryEdited: Boolean = false,
  /** The weather switch was changed, so a type change keeps its value. */
  val weatherTouched: Boolean = false,
)

/** One item of the equipment pool; [customName] is present only for user-defined items. */
data class EquipmentItemUi(val ref: EquipmentRef, val customName: String? = null)

/** Where a picker writes: the inventory of one place, or the carried set. */
sealed interface PickerTarget {
  data class Place(val id: String) : PickerTarget

  data object Carried : PickerTarget
}

/** Gym starts from F2's set; the other types have an empty inventory until items are added. */
internal fun startingInventory(type: PlaceType): Map<EquipmentRef, EquipmentStatus> =
  if (type == PlaceType.Gym) {
    DefaultInventory.statuses.mapKeys { (equipment, _) -> EquipmentRef.BuiltIn(equipment) }
  } else {
    emptyMap()
  }

/** F17: weather matters outdoors, but not in a gym or at home. */
internal fun defaultsFor(type: PlaceType) =
  type == PlaceType.Outdoors || type == PlaceType.OutdoorPark

/** Portable items offered first in the carried picker (F17). */
internal val carriedSuggestions =
  listOf(
    EquipmentRef.BuiltIn(Equipment.Kettlebell),
    EquipmentRef.BuiltIn(Equipment.Dumbbell),
    EquipmentRef.BuiltIn(Equipment.Band),
    EquipmentRef.BuiltIn(Equipment.JumpRope),
  )

/** Case and `ё` insensitive key, matching the catalog's name search. */
internal fun searchKey(value: String): String = value.lowercase(Locale.ROOT).replace('ё', 'е')

/** Matches the localized name the user sees, never the enum constant or storage id. */
internal fun EquipmentItemUi.matches(query: String, label: String): Boolean =
  searchKey(label).contains(searchKey(query.trim()))
