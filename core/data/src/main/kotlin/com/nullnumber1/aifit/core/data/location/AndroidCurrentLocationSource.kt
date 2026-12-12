package com.nullnumber1.aifit.core.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import com.nullnumber1.aifit.core.model.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout

private const val LOCATION_TIMEOUT_MS = 10_000L

/** One fresh coarse fix, requested only from the editor; no updates are registered. */
class AndroidCurrentLocationSource(context: Context) : CurrentLocationSource {
  private val appContext = context.applicationContext
  private val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

  override suspend fun current(): GeoPoint? {
    if (
      appContext.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) !=
        PackageManager.PERMISSION_GRANTED
    ) {
      return null
    }
    val fix =
      try {
        withTimeout(LOCATION_TIMEOUT_MS) {
          suspendCancellableCoroutine<Location?> { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            try {
              manager.getCurrentLocation(
                LocationManager.NETWORK_PROVIDER,
                signal,
                Dispatchers.IO.asExecutor(),
              ) { location ->
                continuation.resumeWith(Result.success(location))
              }
            } catch (_: SecurityException) {
              continuation.resumeWith(Result.success(null))
            }
          }
        }
      } catch (_: TimeoutCancellationException) {
        null
      }
    return fix?.let { GeoPoint(it.latitude, it.longitude) }
  }
}
