package com.nullnumber1.aifit.core.ai.geocoding

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp

/** Geocoding bindings are separate from the chat and weather clients of the app graph. */
@BindingContainer
@ContributesTo(AppScope::class)
object GeocodingBindings {
  @Provides @SingleIn(AppScope::class) fun geocodingEngine(): HttpClientEngine = OkHttp.create()

  @Provides
  @SingleIn(AppScope::class)
  fun geocodingClient(engine: HttpClientEngine): GeocodingClient = KtorGeocodingClient(engine)
}
