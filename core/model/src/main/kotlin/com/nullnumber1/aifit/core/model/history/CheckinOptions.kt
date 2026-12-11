package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place

/**
 * Read-only data a check-in needs: places, portable items and the history used for defaults (F3).
 */
data class CheckinOptions(
  val places: List<Place> = emptyList(),
  val carriedPool: Set<EquipmentRef> = emptySet(),
  val customNames: Map<String, String> = emptyMap(),
  val workouts: List<WorkoutRecord> = emptyList(),
)

/**
 * Source of the check-in defaults. The generator already owns every repository the app needs, so
 * the screens can read the same snapshot without depending on the data layer directly.
 */
interface CheckinOptionsSource {
  suspend fun checkinOptions(): CheckinOptions = CheckinOptions()
}

/** Stand-in for previews and tests that have no places configured. */
object EmptyCheckinOptionsSource : CheckinOptionsSource
