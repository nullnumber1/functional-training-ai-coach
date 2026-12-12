package com.nullnumber1.aifit.core.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import com.nullnumber1.aifit.core.model.GeoPoint

/** Reads the last coarse position only when the editor asks for it; no updates are registered. */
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
    val last =
      try {
        manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
          ?: manager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
      } catch (_: SecurityException) {
        null
      }
    return last?.let { GeoPoint(it.latitude, it.longitude) }
  }
}
