package com.nullnumber1.aifit.core.data.geocoding

import com.nullnumber1.aifit.core.model.GeoPoint

/** One Open-Meteo geocoding match; the coarse point is kept only for the place editor. */
data class GeocodingMatch(
  val name: String,
  val region: String?,
  val country: String?,
  val location: GeoPoint,
)

/** Search outcomes are explicit so the editor can show progress, an empty list or an error. */
sealed interface GeocodingOutcome {
  data class Found(val matches: List<GeocodingMatch>) : GeocodingOutcome

  data object Empty : GeocodingOutcome

  data object Timeout : GeocodingOutcome

  data object Failed : GeocodingOutcome
}

/** City and address search used by the place editor; no key and no background access. */
interface GeocodingClient {
  suspend fun search(query: String): GeocodingOutcome
}
