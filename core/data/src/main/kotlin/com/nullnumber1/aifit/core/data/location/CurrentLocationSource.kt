package com.nullnumber1.aifit.core.data.location

import com.nullnumber1.aifit.core.model.GeoPoint

/** One-shot coarse position for the place editor; there is no background location (F17). */
interface CurrentLocationSource {
  /** Returns null when the coarse permission is absent or no last position is available. */
  suspend fun current(): GeoPoint?
}
