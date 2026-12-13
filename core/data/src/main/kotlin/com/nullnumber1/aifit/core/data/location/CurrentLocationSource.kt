package com.nullnumber1.aifit.core.data.location

import com.nullnumber1.aifit.core.model.GeoPoint

/** Timeout of the one-shot request started by the place editor's location button. */
const val CURRENT_LOCATION_TIMEOUT_MS = 10_000L

/** Shorter budget for the optional fix that positions the map when it opens. */
const val MAP_LOCATION_TIMEOUT_MS = 3_000L

/** Why a one-shot coarse request ended; every failure has its own explanation in the editor. */
sealed interface CurrentLocationResult {
  data class Located(val point: GeoPoint) : CurrentLocationResult

  data object PermissionDenied : CurrentLocationResult

  data object LocationOff : CurrentLocationResult

  data object Unavailable : CurrentLocationResult
}

/** One-shot coarse position for the place editor; there is no background location (F17). */
interface CurrentLocationSource {
  /**
   * Returns a fresh point or the reason no point could be produced. [timeoutMs] bounds the wait for
   * the provider; a last-known fix younger than ten minutes is accepted without a fresh request.
   */
  suspend fun current(timeoutMs: Long = CURRENT_LOCATION_TIMEOUT_MS): CurrentLocationResult
}
