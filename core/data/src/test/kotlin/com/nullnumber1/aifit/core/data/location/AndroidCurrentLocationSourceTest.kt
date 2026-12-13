package com.nullnumber1.aifit.core.data.location

import android.location.Location
import android.location.LocationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.GeoPoint
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The four outcomes and provider choice, driven by a fake platform provider. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AndroidCurrentLocationSourceTest {
  @Test
  fun `absent coarse permission is reported separately from a missing fix`() = runTest {
    val services = FakeServices(permissionGranted = false)
    assertEquals(CurrentLocationResult.PermissionDenied, source(services).current())
  }

  @Test
  fun `location services being off is reported instead of waiting for a fix`() = runTest {
    val services = FakeServices(locationEnabled = false)
    assertEquals(CurrentLocationResult.LocationOff, source(services).current())
  }

  @Test
  fun `a provider that never answers ends as unavailable after the timeout`() = runTest {
    val services = FakeServices(respond = false)
    assertEquals(CurrentLocationResult.Unavailable, source(services).current(timeoutMs = 200L))
  }

  @Test
  fun `a provider answering without a fix ends as unavailable`() = runTest {
    val services = FakeServices(fresh = null)
    assertEquals(CurrentLocationResult.Unavailable, source(services).current())
  }

  @Test
  fun `a permission revoked during the request is reported as denied`() = runTest {
    val services = FakeServices(denied = true)
    assertEquals(CurrentLocationResult.PermissionDenied, source(services).current())
  }

  @Test
  fun `fused provider is preferred on API 31 and newer`() = runTest {
    val services =
      FakeServices(
        enabledProviders = setOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER),
        fresh = fix(52.52, 13.41),
      )
    assertEquals(
      CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
      source(services, apiLevel = 31).current(),
    )
    assertEquals(LocationManager.FUSED_PROVIDER, services.requestedProvider)
  }

  @Test
  fun `network provider is used when fused is absent`() = runTest {
    val services =
      FakeServices(
        enabledProviders = setOf(LocationManager.NETWORK_PROVIDER),
        fresh = fix(52.52, 13.41),
      )
    assertEquals(
      CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
      source(services, apiLevel = 30).current(),
    )
    assertEquals(LocationManager.NETWORK_PROVIDER, services.requestedProvider)
  }

  @Test
  fun `a fresh last known fix is accepted without a new request`() = runTest {
    val services =
      FakeServices(
        enabledProviders = setOf(LocationManager.NETWORK_PROVIDER),
        lastKnownFix = fix(52.52, 13.41, time = 9 * 60 * 1000L),
      )
    assertEquals(
      CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
      source(services, nowMs = { 10 * 60 * 1000L }).current(),
    )
    assertEquals(null, services.requestedProvider)
  }

  @Test
  fun `a stale last known fix is rejected and a fresh one requested`() = runTest {
    val services =
      FakeServices(
        enabledProviders = setOf(LocationManager.NETWORK_PROVIDER),
        lastKnownFix = fix(52.52, 13.41, time = 1L),
        fresh = fix(52.53, 13.42),
      )
    assertEquals(
      CurrentLocationResult.Located(GeoPoint(52.53, 13.42)),
      source(services, nowMs = { 11 * 60 * 1000L }).current(),
    )
    assertEquals(LocationManager.NETWORK_PROVIDER, services.requestedProvider)
  }

  private fun source(
    services: FakeServices,
    nowMs: () -> Long = { 0L },
    apiLevel: Int = 35,
  ) = AndroidCurrentLocationSource(services, nowMs, apiLevel)

  private class FakeServices(
    override val permissionGranted: Boolean = true,
    override val locationEnabled: Boolean = true,
    override val enabledProviders: Set<String> =
      setOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER),
    private val lastKnownFix: Location? = null,
    private val fresh: Location? = fix(52.5, 13.4),
    private val respond: Boolean = true,
    private val denied: Boolean = false,
  ) : LocationServices {
    var requestedProvider: String? = null
      private set

    override fun lastKnown(provider: String): Location? = lastKnownFix

    override fun requestCurrent(
      provider: String,
      executor: Executor,
      signal: android.os.CancellationSignal,
      callback: (LocationFix) -> Unit,
    ) {
      requestedProvider = provider
      if (respond) {
        callback(if (denied) LocationFix.Denied else LocationFix.Fix(fresh))
      }
    }
  }
}

private fun fix(lat: Double, lon: Double, time: Long = 0L) =
  Location("synthetic").apply {
    latitude = lat
    longitude = lon
    this.time = time
  }
