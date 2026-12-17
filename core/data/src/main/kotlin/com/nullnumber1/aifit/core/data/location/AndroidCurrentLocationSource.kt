package com.nullnumber1.aifit.core.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.location.LocationManagerCompat
import androidx.core.util.Consumer
import com.nullnumber1.aifit.core.model.GeoPoint
import java.util.concurrent.Executor
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

private const val MAX_LAST_KNOWN_AGE_NANOS = 10 * 60 * 1_000_000_000L
private const val MIN_PROVIDER_BUDGET_MS = 1L

/** Outcome of a platform request; a revoked permission must not collapse into a missing fix. */
internal sealed interface LocationFix {
  /** A null location means the provider had no fix to offer. */
  data class Fix(val location: Location?) : LocationFix

  /** The platform call was rejected; the source decides what that means for this request. */
  data object SecurityError : LocationFix
}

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
    callback: (LocationFix) -> Unit,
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
    callback: (LocationFix) -> Unit,
  ) {
    try {
      LocationManagerCompat.getCurrentLocation(
        manager,
        provider,
        signal,
        executor,
        Consumer { location -> callback(LocationFix.Fix(location)) },
      )
    } catch (_: SecurityException) {
      callback(LocationFix.SecurityError)
    }
  }
}

/** Outcome of one provider attempt within a request. */
private sealed interface ProviderOutcome {
  data class Fix(val location: Location) : ProviderOutcome

  data object NoFix : ProviderOutcome

  data object SecurityError : ProviderOutcome
}

/** One fresh coarse fix, requested only from the editor; no updates are registered. */
class AndroidCurrentLocationSource
internal constructor(
  private val services: LocationServices,
  private val nowNanos: () -> Long = { SystemClock.elapsedRealtimeNanos() },
) : CurrentLocationSource {
  constructor(context: Context) : this(AndroidLocationServices(context))

  override suspend fun current(timeoutMs: Long): CurrentLocationResult =
    when {
      !services.permissionGranted -> CurrentLocationResult.PermissionDenied
      !services.locationEnabled -> CurrentLocationResult.LocationOff
      else -> {
        val providers = PREFERRED_PROVIDERS.filter(services.enabledProviders::contains)
        val recent = providers.firstNotNullOfOrNull { provider ->
          services.lastKnown(provider)?.takeIf(::isFresh)
        }
        when {
          recent != null ->
            CurrentLocationResult.Located(GeoPoint(recent.latitude, recent.longitude))
          timeoutMs <= 0L -> CurrentLocationResult.Unavailable
          else -> requestFresh(providers, timeoutMs)
        }
      }
    }

  /** Wall clock and Location.time may jump; only elapsed realtime measures age. */
  private fun isFresh(location: Location): Boolean {
    val stamped = location.elapsedRealtimeNanos
    if (stamped <= 0L) return false
    return nowNanos() - stamped in 0..MAX_LAST_KNOWN_AGE_NANOS
  }

  /** One overall budget; a hanging provider cannot consume the next one's turn. */
  private suspend fun requestFresh(
    providers: List<String>,
    timeoutMs: Long,
  ): CurrentLocationResult =
    withTimeoutOrNull(timeoutMs) {
      val started = TimeSource.Monotonic.markNow()
      var providersLeft = providers.size
      for (provider in providers) {
        val budget =
          maxOf(
            MIN_PROVIDER_BUDGET_MS,
            (timeoutMs - started.elapsedNow().inWholeMilliseconds) / providersLeft,
          )
        providersLeft--
        when (val outcome = requestOne(provider, budget)) {
          is ProviderOutcome.Fix ->
            return@withTimeoutOrNull CurrentLocationResult.Located(
              GeoPoint(outcome.location.latitude, outcome.location.longitude),
            )
          ProviderOutcome.SecurityError ->
            if (!services.permissionGranted) {
              return@withTimeoutOrNull CurrentLocationResult.PermissionDenied
            }
          ProviderOutcome.NoFix,
          null -> Unit
        }
      }
      CurrentLocationResult.Unavailable
    } ?: CurrentLocationResult.Unavailable

  /** A revoked permission is denied; a SecurityException with permission intact is no fix. */
  private suspend fun requestOne(provider: String, budgetMs: Long): ProviderOutcome? =
    withTimeoutOrNull(budgetMs) {
      try {
        val fix =
          suspendCancellableCoroutine<LocationFix> { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            services.requestCurrent(provider, Dispatchers.IO.asExecutor(), signal) { answer ->
              continuation.resumeWith(Result.success(answer))
            }
          }
        when (fix) {
          is LocationFix.Fix -> fix.location?.let(ProviderOutcome::Fix) ?: ProviderOutcome.NoFix
          LocationFix.SecurityError -> ProviderOutcome.SecurityError
        }
      } catch (_: SecurityException) {
        ProviderOutcome.SecurityError
      }
    }

  private companion object {
    /** Passive updates never yield a new fix; coarse permission only allows these two. */
    val PREFERRED_PROVIDERS =
      listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
  }
}
