package com.nullnumber1.aifit.core.data.location

import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.GeoPoint
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val MINUTE_NANOS = 60L * 1_000_000_000L
private const val NOW_NANOS = 20 * MINUTE_NANOS
private const val MAX_AGE_NANOS = 10 * MINUTE_NANOS

/** Freshness, provider fallback and the monotonic budget, driven by a synthetic provider. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AndroidCurrentLocationSourceTest {
  private val dispatcher = StandardTestDispatcher()

  @Test
  fun `absent coarse permission is reported separately from a missing fix`() =
    runTest(dispatcher) {
      val services = FakeServices(permissionGranted = false)
      assertEquals(CurrentLocationResult.PermissionDenied, source(services).current())
    }

  @Test
  fun `location services being off is reported instead of waiting for a fix`() =
    runTest(dispatcher) {
      val services = FakeServices(locationEnabled = false)
      assertEquals(CurrentLocationResult.LocationOff, source(services).current())
    }

  @Test
  fun `a provider that never answers ends as unavailable after the timeout`() =
    runTest(dispatcher) {
      val services = FakeServices(hang = { true })
      assertEquals(CurrentLocationResult.Unavailable, source(services).current(timeoutMs = 200L))
    }

  @Test
  fun `providers answering without a fix end as unavailable`() =
    runTest(dispatcher) {
      val services = FakeServices(answer = { null })
      assertEquals(CurrentLocationResult.Unavailable, source(services).current())
      assertEquals(listOf(FUSED, NETWORK), services.requested)
    }

  @Test
  fun `a revoked permission during the request is reported as denied`() =
    runTest(dispatcher) {
      val services = FakeServices(securityFor = FUSED, revokeOnSecurity = true)
      assertEquals(CurrentLocationResult.PermissionDenied, source(services).current())
    }

  @Test
  fun `a SecurityException with the permission still granted is unavailable`() =
    runTest(dispatcher) {
      val services = FakeServices(enabledProviders = setOf(FUSED), throwSecurityFor = FUSED)
      assertEquals(CurrentLocationResult.Unavailable, source(services).current())
    }

  @Test
  fun `passive provider is never asked for a fix`() =
    runTest(dispatcher) {
      val services = FakeServices(enabledProviders = setOf(LocationManager.PASSIVE_PROVIDER))
      assertEquals(CurrentLocationResult.Unavailable, source(services).current())
      assertEquals(emptyList(), services.requested)
    }

  @Test
  fun `fused provider is preferred when both are enabled`() =
    runTest(dispatcher) {
      val services = FakeServices(answer = { fix(52.52, 13.41) })
      assertEquals(
        CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
        source(services).current(),
      )
      assertEquals(listOf(FUSED), services.requested)
    }

  @Test
  fun `network provider is used when fused is absent`() =
    runTest(dispatcher) {
      val services = FakeServices(enabledProviders = setOf(NETWORK), answer = { fix(52.52, 13.41) })
      assertEquals(
        CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
        source(services).current(),
      )
      assertEquals(listOf(NETWORK), services.requested)
    }

  @Test
  fun `a fresh last known fix is accepted without a new request`() =
    runTest(dispatcher) {
      val services =
        FakeServices(
          enabledProviders = setOf(NETWORK),
          lastKnownByProvider =
            mapOf(NETWORK to fix(52.52, 13.41, elapsed = NOW_NANOS - MINUTE_NANOS)),
        )
      assertEquals(
        CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
        source(services).current(),
      )
      assertEquals(emptyList(), services.requested)
    }

  @Test
  fun `last known fixes are checked across all providers`() =
    runTest(dispatcher) {
      val services =
        FakeServices(
          lastKnownByProvider =
            mapOf(
              FUSED to fix(52.5, 13.4, elapsed = NOW_NANOS - 11 * MINUTE_NANOS),
              NETWORK to fix(52.52, 13.41, elapsed = NOW_NANOS - MINUTE_NANOS),
            ),
        )
      assertEquals(
        CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
        source(services).current(),
      )
      assertEquals(emptyList(), services.requested)
    }

  @Test
  fun `wall clock and Location time cannot make a stale fix look fresh`() =
    runTest(dispatcher) {
      val services =
        FakeServices(
          enabledProviders = setOf(NETWORK),
          lastKnownByProvider =
            mapOf(
              NETWORK to
                fix(52.5, 13.4, elapsed = NOW_NANOS - 11 * MINUTE_NANOS, time = Long.MAX_VALUE),
            ),
          answer = { fix(52.53, 13.42) },
        )
      assertEquals(
        CurrentLocationResult.Located(GeoPoint(52.53, 13.42)),
        source(services).current(),
      )
      assertEquals(listOf(NETWORK), services.requested)
    }

  @Test
  fun `a fix from the future has a negative age and is not fresh`() =
    runTest(dispatcher) {
      val services =
        FakeServices(
          enabledProviders = setOf(NETWORK),
          lastKnownByProvider = mapOf(NETWORK to fix(52.5, 13.4, elapsed = NOW_NANOS + 1L)),
          answer = { fix(52.53, 13.42) },
        )
      assertEquals(
        CurrentLocationResult.Located(GeoPoint(52.53, 13.42)),
        source(services).current(),
      )
      assertEquals(listOf(NETWORK), services.requested)
    }

  @Test
  fun `a zero elapsed realtime stamp is not fresh`() =
    runTest(dispatcher) {
      // Five minutes after boot a zero stamp would look five minutes old, inside the freshness
      // window, so only the explicit zero-stamp guard rejects it.
      val nowNanos = 5 * MINUTE_NANOS
      val services =
        FakeServices(
          enabledProviders = setOf(NETWORK),
          lastKnownByProvider =
            mapOf(NETWORK to fix(52.5, 13.4, elapsed = 0L, time = Long.MAX_VALUE)),
          answer = { fix(52.53, 13.42) },
        )
      assertEquals(
        CurrentLocationResult.Located(GeoPoint(52.53, 13.42)),
        source(services, nowNanos = { nowNanos }).current(),
      )
      assertEquals(listOf(NETWORK), services.requested)
    }

  @Test
  fun `exactly ten minutes is fresh but one nanosecond more is not`() =
    runTest(dispatcher) {
      val atLimit =
        FakeServices(
          enabledProviders = setOf(NETWORK),
          lastKnownByProvider =
            mapOf(NETWORK to fix(52.52, 13.41, elapsed = NOW_NANOS - MAX_AGE_NANOS)),
        )
      assertEquals(
        CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
        source(atLimit).current(),
      )
      assertEquals(emptyList(), atLimit.requested)

      val overdue =
        FakeServices(
          enabledProviders = setOf(NETWORK),
          lastKnownByProvider =
            mapOf(NETWORK to fix(52.5, 13.4, elapsed = NOW_NANOS - MAX_AGE_NANOS - 1L)),
          answer = { fix(52.53, 13.42) },
        )
      assertEquals(
        CurrentLocationResult.Located(GeoPoint(52.53, 13.42)),
        source(overdue).current(),
      )
      assertEquals(listOf(NETWORK), overdue.requested)
    }

  @Test
  fun `fused answering without a fix still finds a network fix`() =
    runTest(dispatcher) {
      val services =
        FakeServices(answer = { provider -> if (provider == FUSED) null else fix(52.52, 13.41) })
      assertEquals(
        CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
        source(services).current(),
      )
      assertEquals(listOf(FUSED, NETWORK), services.requested)
    }

  @Test
  fun `a hanging fused provider leaves time for a network fix`() =
    runTest(dispatcher) {
      val services =
        FakeServices(
          hang = { it == FUSED },
          answer = { provider -> if (provider == NETWORK) fix(52.52, 13.41) else null },
        )
      assertEquals(
        CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
        source(services).current(timeoutMs = 400L),
      )
      assertEquals(listOf(FUSED, NETWORK), services.requested)
      assertTrue(FUSED in services.cancelled)
    }

  @Test
  fun `two hanging providers end at the overall timeout and cancel their signals`() =
    runTest(dispatcher) {
      val services = FakeServices(hang = { true })
      assertEquals(CurrentLocationResult.Unavailable, source(services).current(timeoutMs = 400L))
      assertTrue(dispatcher.scheduler.currentTime <= 400L)
      assertTrue(listOf(FUSED, NETWORK).all(services.cancelled::contains))
    }

  @Test
  fun `a non-positive timeout skips the request but keeps a fresh last known fix`() =
    runTest(dispatcher) {
      val services =
        FakeServices(
          lastKnownByProvider =
            mapOf(FUSED to fix(52.52, 13.41, elapsed = NOW_NANOS - MINUTE_NANOS)),
        )
      assertEquals(
        CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
        source(services).current(timeoutMs = 0L),
      )
      assertEquals(emptyList(), services.requested)

      val noFix = FakeServices()
      assertEquals(CurrentLocationResult.Unavailable, source(noFix).current(timeoutMs = 0L))
      assertEquals(emptyList(), noFix.requested)
    }

  private fun source(services: FakeServices, nowNanos: () -> Long = { NOW_NANOS }) =
    AndroidCurrentLocationSource(services, nowNanos)

  private class FakeServices(
    override var permissionGranted: Boolean = true,
    override val locationEnabled: Boolean = true,
    override val enabledProviders: Set<String> = setOf(FUSED, NETWORK),
    private val lastKnownByProvider: Map<String, Location> = emptyMap(),
    private val answer: (String) -> Location? = { fix(52.5, 13.4) },
    private val hang: (String) -> Boolean = { false },
    private val securityFor: String? = null,
    private val throwSecurityFor: String? = null,
    private val revokeOnSecurity: Boolean = false,
  ) : LocationServices {
    val requested = mutableListOf<String>()
    val cancelled = mutableListOf<String>()

    override fun lastKnown(provider: String): Location? = lastKnownByProvider[provider]

    override fun requestCurrent(
      provider: String,
      executor: Executor,
      signal: CancellationSignal,
      callback: (LocationFix) -> Unit,
    ) {
      requested += provider
      signal.setOnCancelListener { cancelled += provider }
      if (provider == securityFor || provider == throwSecurityFor) {
        if (revokeOnSecurity) permissionGranted = false
        if (provider == throwSecurityFor) throw SecurityException("synthetic denial")
        callback(LocationFix.SecurityError)
        return
      }
      if (!hang(provider)) callback(LocationFix.Fix(answer(provider)))
    }
  }

  private companion object {
    val FUSED = LocationManager.FUSED_PROVIDER
    val NETWORK = LocationManager.NETWORK_PROVIDER
  }
}

private fun fix(
  lat: Double,
  lon: Double,
  elapsed: Long = NOW_NANOS,
  time: Long = 0L,
) =
  Location("synthetic").apply {
    latitude = lat
    longitude = lon
    elapsedRealtimeNanos = elapsed
    this.time = time
  }
