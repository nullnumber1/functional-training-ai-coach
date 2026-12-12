package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.PlaceType

/** The place editor model lives in `:core:ui` so first-run and Settings share its defaults. */
typealias PlaceDraft = com.nullnumber1.aifit.core.ui.place.PlaceDraft

typealias EquipmentItemUi = com.nullnumber1.aifit.core.ui.place.EquipmentItemUi

/** Where a picker writes: the inventory of one place, or the carried set. */
sealed interface PickerTarget {
  data class Place(val id: String) : PickerTarget

  data object Carried : PickerTarget
}

internal fun startingInventory(type: PlaceType) =
  com.nullnumber1.aifit.core.ui.place.startingInventory(type)

internal fun defaultsFor(type: PlaceType) = com.nullnumber1.aifit.core.ui.place.defaultsFor(type)

internal fun searchKey(value: String) = com.nullnumber1.aifit.core.ui.place.searchKey(value)

internal fun EquipmentItemUi.matches(query: String, label: String): Boolean =
  searchKey(label).contains(searchKey(query.trim()))

/** Portable items offered first in the carried picker (F17). */
internal val carriedSuggestions =
  listOf(
    EquipmentRef.BuiltIn(Equipment.Kettlebell),
    EquipmentRef.BuiltIn(Equipment.Dumbbell),
    EquipmentRef.BuiltIn(Equipment.Band),
    EquipmentRef.BuiltIn(Equipment.JumpRope),
  )
