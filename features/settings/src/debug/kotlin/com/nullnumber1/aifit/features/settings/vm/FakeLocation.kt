package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.ai.geocoding.GeocodingClient
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingMatch
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingOutcome
import com.nullnumber1.aifit.core.data.location.CurrentLocationSource
import com.nullnumber1.aifit.core.model.GeoPoint

/** Synthetic collaborators for previews and tests; no network or device location is used. */
internal class FakeGeocoder(
  var outcome: GeocodingOutcome = GeocodingOutcome.Found(listOf(berlinMatch)),
) : GeocodingClient {
  val queries = mutableListOf<Pair<String, String>>()

  override suspend fun search(query: String, language: String): GeocodingOutcome {
    queries += query to language
    return outcome
  }
}

internal val berlinMatch = GeocodingMatch("Berlin", "Berlin", "Germany", GeoPoint(52.52, 13.405))

/** A fixed coarse point; the coarse permission is granted by the test host. */
internal class FakeCurrentLocation(private val point: GeoPoint?) : CurrentLocationSource {
  override suspend fun current(): GeoPoint? = point
}
