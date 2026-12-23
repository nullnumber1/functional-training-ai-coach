package com.nullnumber1.aifit.features.checkin

import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.BodyArea

/** Immutable state of the check-in screen (F3). Only the duration and a place are required. */
data class CheckinUiState(
  val minutes: Int? = null,
  val energy: Int? = null,
  val soreAreas: Set<BodyArea> = emptySet(),
  val note: String = "",
  val places: List<Place> = emptyList(),
  val selectedPlaceId: String? = null,
  val carriedPool: Set<EquipmentRef> = emptySet(),
  val customNames: Map<String, String> = emptyMap(),
  val carried: Set<EquipmentRef> = emptySet(),
  /** Opt-in for this session's draft: restored after process death, never stored as a setting. */
  val withPartner: Boolean = false,
  /** Last carried items per place, read once with the other options. */
  val lastCarried: Map<String, Set<EquipmentRef>> = emptyMap(),
  /** No generation without a place once reading the options has failed. */
  val optionsFailed: Boolean = false,
  /** No generation while the options are being read: the place is not known yet. */
  val optionsLoading: Boolean = false,
) {
  /** A workout can be generated once a duration and (when configured) a known place are chosen. */
  val canGenerate: Boolean
    get() =
      minutes != null &&
        !optionsLoading &&
        !optionsFailed &&
        (places.isEmpty() || selectedPlace != null)

  val selectedPlace: Place?
    get() = places.firstOrNull { it.id == selectedPlaceId }

  /** Portable items are only meaningful outside the gym (F3, F17). */
  val carriedVisible: Boolean
    get() =
      selectedPlace?.let { place ->
        place.type != PlaceType.Gym && carriedPool.isNotEmpty()
      } ?: false

  companion object {
    const val SHORT_MINUTES = 40
    const val LONG_MINUTES = 60
    const val MIN_ENERGY = 1
    const val MAX_ENERGY = 5
  }
}
