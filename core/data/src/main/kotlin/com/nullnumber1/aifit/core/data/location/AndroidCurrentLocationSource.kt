package com.nullnumber1.aifit.core.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.location.LocationManagerCompat
import androidx.core.util.Consumer
import com.nullnumber1.aifit.core.model.GeoPoint
import java.util.concurrent.Executor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout

private const val MAX_LAST_KNOWN_AGE_MS = 10 * 60 * 1000L

/** Test seam over the platform location service; unit tests substitute a synthetic provider. */
internal interface LocationServices {
  val permissionGranted: Boolean

  val locationEnabled: Boolean

  val enabledProviders: Set<String>

  fun lastKnown(provider: String): Location?

  fun requestCurrent(
    provider: String,
    executor: Executor,
    signal: CancellationSignal,
    callback: (Location?) -> Unit,
  )
}

/** The only production implementation; all Android calls live behind [LocationServices]. */
internal class AndroidLocationServices(context: Context) : LocationServices {
  private val appContext = context.applicationContext
  private val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

  override val permissionGranted: Boolean
    get() =
      appContext.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

  override val locationEnabled: Boolean
    get() = LocationManagerCompat.isLocationEnabled(manager)

  override val enabledProviders: Set<String>
    get() = manager.getProviders(true).toSet()

  override fun lastKnown(provider: String): Location? =
    try {
      manager.getLastKnownLocation(provider)
    } catch (_: SecurityException) {
      null
    }

  override fun requestCurrent(
    provider: String,
    executor: Executor,
    signal: CancellationSignal,
    callback: (Location?) -> Unit,
  ) {
    try {
      LocationManagerCompat.getCurrentLocation(
        manager,
        provider,
        signal,
        executor,
        Consumer { location -> callback(location) },
      )
    } catch (_: SecurityException) {
      callback(null)
    }
  }
}

/** One fresh coarse fix, requested only from the editor; no updates are registered. */
class AndroidCurrentLocationSource
internal constructor(
  private val services: LocationServices,
  private val nowMs: () -> Long = { System.currentTimeMillis() },
  private val apiLevel: Int = Build.VERSION.SDK_INT,
) : CurrentLocationSource {
  constructor(context: Context) : this(AndroidLocationServices(context))

  override suspend fun current(timeoutMs: Long): CurrentLocationResult =
    when {
      !services.permissionGranted -> CurrentLocationResult.PermissionDenied
      !services.locationEnabled -> CurrentLocationResult.LocationOff
      else -> freshResult(timeoutMs)
    }

  private suspend fun freshResult(timeoutMs: Long): CurrentLocationResult {
    val provider = pickProvider() ?: return CurrentLocationResult.Unavailable
    val last = services.lastKnown(provider)
    return if (last != null && nowMs() - last.time <= MAX_LAST_KNOWN_AGE_MS) {
      CurrentLocationResult.Located(GeoPoint(last.latitude, last.longitude))
    } else {
      when (val requested = requestFresh(provider, timeoutMs)) {
        is Requested.Fix ->
          requested.location?.let {
            CurrentLocationResult.Located(GeoPoint(it.latitude, it.longitude))
          } ?: CurrentLocationResult.Unavailable
        Requested.Denied -> CurrentLocationResult.PermissionDenied
        Requested.Unavailable -> CurrentLocationResult.Unavailable
      }
    }
  }

  /** Fused wins on API 31+, then network, then any other provider coarse permission allows. */
  private fun pickProvider(): String? =
    when {
      apiLevel >= Build.VERSION_CODES.S &&
        LocationManager.FUSED_PROVIDER in services.enabledProviders ->
        LocationManager.FUSED_PROVIDER
      LocationManager.NETWORK_PROVIDER in services.enabledProviders ->
        LocationManager.NETWORK_PROVIDER
      else -> COARSE_PROVIDERS.firstOrNull(services.enabledProviders::contains)
    }

  private suspend fun requestFresh(provider: String, timeoutMs: Long): Requested =
    try {
      Requested.Fix(
        withTimeout(timeoutMs) {
          suspendCancellableCoroutine<Location?> { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            services.requestCurrent(provider, Dispatchers.IO.asExecutor(), signal) { location ->
              continuation.resumeWith(Result.success(location))
            }
          }
        },
      )
    } catch (_: TimeoutCancellationException) {
      Requested.Unavailable
    } catch (_: SecurityException) {
      Requested.Denied
    }

  private sealed interface Requested {
    data class Fix(val location: Location?) : Requested

    data object Denied : Requested

    data object Unavailable : Requested
  }

  private companion object {
    val COARSE_PROVIDERS =
      listOf(
        LocationManager.FUSED_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER,
      )
  }
}
