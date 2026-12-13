package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.ai.geocoding.GeocodingMatch
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.PlaceType

/** The place editor model lives in `:core:ui` so first-run and Settings share its defaults. */
typealias PlaceDraft = com.nullnumber1.aifit.core.ui.place.PlaceDraft

typealias EquipmentItemUi = com.nullnumber1.aifit.core.ui.place.EquipmentItemUi

/** State of the geocoding search inside the place sheet. */
sealed interface LocationSearchUi {
  data object Idle : LocationSearchUi

  data object Loading : LocationSearchUi

  /** A one-shot current-location request is running; its row shows the progress. */
  data object CurrentLocationLoading : LocationSearchUi

  data class Results(val matches: List<GeocodingMatch>) : LocationSearchUi

  data object Empty : LocationSearchUi

  data object Error : LocationSearchUi

  /** Coarse permission was refused: the explanation shows and the field stays empty. */
  data object Denied : LocationSearchUi

  /** No fresh fix or the request timed out; the saved location is left as it was. */
  data object Unavailable : LocationSearchUi

  /** System location services are off; the explanation offers a way to open their settings. */
  data object LocationOff : LocationSearchUi
}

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
