package com.nullnumber1.aifit.features.settings.map

import android.content.Context
import android.view.View
import com.nullnumber1.aifit.core.model.GeoPoint
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow

/** Where the camera points and how close; the fixed pin reads the target of this camera. */
data class MapCamera(val target: GeoPoint, val zoom: Double)

sealed interface MapLoadState {
  data object Loading : MapLoadState

  data object Content : MapLoadState

  data object Error : MapLoadState
}

/**
 * Native map behind an interface: the editor and every Robolectric test only talk to this port, so
 * MapLibre is never loaded in a test or screenshot.
 */
interface MapHost {
  val view: View

  /** Camera target and zoom after any pan or zoom performed by the user. */
  val camera: StateFlow<MapCamera>

  fun load(dark: Boolean, palette: MapPalette)

  fun retry()

  fun applyStyle(dark: Boolean, palette: MapPalette)

  /**
   * Moves the camera to a later target, e.g. a coarse fix that arrived after the map opened.
   * [animate] is false when the fix arrived before the first frame.
   */
  fun moveCamera(camera: MapCamera, animate: Boolean)

  /** Sets safe-drawing insets in pixels so map overlays stay clear of system bars and controls. */
  fun setOverlayInsets(left: Int, top: Int, right: Int, bottom: Int)

  fun onStart()

  fun onResume()

  fun onPause()

  fun onStop()

  fun onDestroy()
}

interface MapHostFactory {
  fun create(
    context: Context,
    initial: MapCamera,
    dark: Boolean,
    palette: MapPalette,
    onState: (MapLoadState) -> Unit,
  ): MapHost
}

/** First camera of a location editor: a stored point at street zoom, else the locale's country. */
internal object MapDefaults {
  const val STREET_ZOOM = 15.0
  /** City level: a current fix shows the neighborhood, not a whole country. */
  const val CURRENT_ZOOM = 11.0
  const val COUNTRY_ZOOM = 5.0
  const val WORLD_ZOOM = 2.0

  fun camera(location: GeoPoint?, locale: Locale): MapCamera =
    if (location != null) {
      MapCamera(location, STREET_ZOOM)
    } else {
      val country = centroids[locale.country.uppercase(Locale.ROOT)]
      if (country != null) MapCamera(country, COUNTRY_ZOOM) else MapCamera(ORIGIN, WORLD_ZOOM)
    }

  private val ORIGIN = GeoPoint(0.0, 0.0)

  /**
   * Country centers from open geographic data, rounded to whole degrees. Only well-known locales
   * resolve to a point; every other locale opens at the world view instead of guessing.
   */
  private val centroids =
    mapOf(
      "AU" to GeoPoint(-25.0, 134.0),
      "BR" to GeoPoint(-10.0, -52.0),
      "CA" to GeoPoint(56.0, -106.0),
      "CN" to GeoPoint(35.0, 104.0),
      "DE" to GeoPoint(51.0, 10.0),
      "ES" to GeoPoint(40.0, -4.0),
      "FI" to GeoPoint(64.0, 26.0),
      "FR" to GeoPoint(46.0, 2.0),
      "GB" to GeoPoint(54.0, -2.0),
      "IN" to GeoPoint(22.0, 79.0),
      "IT" to GeoPoint(42.0, 12.0),
      "JP" to GeoPoint(36.0, 138.0),
      "MX" to GeoPoint(23.0, -102.0),
      "NL" to GeoPoint(52.0, 5.0),
      "NO" to GeoPoint(61.0, 9.0),
      "PL" to GeoPoint(52.0, 19.0),
      "RU" to GeoPoint(61.0, 105.0),
      "SE" to GeoPoint(62.0, 15.0),
      "TR" to GeoPoint(39.0, 35.0),
      "UA" to GeoPoint(49.0, 32.0),
      "US" to GeoPoint(39.0, -98.0),
    )
}
