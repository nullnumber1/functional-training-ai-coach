package com.nullnumber1.aifit.core.ai.geocoding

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

/** Keyless city and address search; [language] is the UI language tag, ru or en. */
interface GeocodingClient {
  suspend fun search(query: String, language: String): GeocodingOutcome
}
