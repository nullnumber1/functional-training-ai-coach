package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.ai.geocoding.GeocodingClient
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingMatch
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingOutcome
import com.nullnumber1.aifit.core.data.location.CurrentLocationResult
import com.nullnumber1.aifit.core.data.location.CurrentLocationSource
import com.nullnumber1.aifit.core.model.GeoPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Synthetic collaborators for previews and tests; no network or device location is used. */
internal class FakeGeocoder(
  var outcome: GeocodingOutcome = GeocodingOutcome.Found(listOf(berlinMatch)),
) : GeocodingClient {
  val queries = mutableListOf<Pair<String, String>>()

  /** A gate that ignores cancellation reproduces a response finishing after a draft change. */
  var gate: CompletableDeferred<Unit>? = null

  override suspend fun search(query: String, language: String): GeocodingOutcome =
    withContext(NonCancellable) {
      gate?.await()
      queries += query to language
      outcome
    }
}

internal val berlinMatch = GeocodingMatch("Berlin", "Berlin", "Germany", GeoPoint(52.52, 13.405))

/** A fixed coarse result; a gate can hold its answer until the draft has changed. */
internal class FakeCurrentLocation(
  var result: CurrentLocationResult,
  private val gate: CompletableDeferred<Unit>? = null,
) : CurrentLocationSource {
  constructor(
    point: GeoPoint?,
    gate: CompletableDeferred<Unit>? = null,
  ) : this(
    if (point == null) CurrentLocationResult.Unavailable else CurrentLocationResult.Located(point),
    gate,
  )

  val timeouts = mutableListOf<Long>()
  var calls = 0
    private set

  override suspend fun current(timeoutMs: Long): CurrentLocationResult {
    calls++
    timeouts += timeoutMs
    return if (gate == null) {
      result
    } else {
      withContext(NonCancellable) {
        gate.await()
        result
      }
    }
  }
}
