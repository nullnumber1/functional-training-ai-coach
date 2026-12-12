package com.nullnumber1.aifit.features.settings.map

import android.content.Context
import android.view.View
import androidx.compose.ui.graphics.toArgb
import com.nullnumber1.aifit.core.model.GeoPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer

private const val LIGHT_STYLE = "https://tiles.openfreemap.org/styles/positron"
private const val DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"

/** Production map: the only place that touches native MapLibre (F17). */
internal object MapLibreMapHostFactory : MapHostFactory {
  override fun create(
    context: Context,
    initial: MapCamera,
    dark: Boolean,
    palette: MapPalette,
    onState: (MapLoadState) -> Unit,
  ): MapHost = MapLibreMapHost(context, initial, dark, palette, onState)
}

private class MapLibreMapHost(
  context: Context,
  initial: MapCamera,
  private var dark: Boolean,
  private var palette: MapPalette,
  private val onState: (MapLoadState) -> Unit,
) : MapHost {
  private val mapView = MapView(context)
  private val targetFlow = MutableStateFlow(initial.target)
  private var map: MapLibreMap? = null
  private var loadedStyle: Style? = null
  private var destroyed = false

  override val view: View = mapView
  override val target: StateFlow<GeoPoint> = targetFlow

  init {
    mapView.onCreate(null)
    mapView.addOnDidFailLoadingMapListener { onState(MapLoadState.Error) }
    mapView.getMapAsync { ready ->
      if (destroyed) return@getMapAsync
      map = ready
      // The OpenStreetMap attribution control stays on; no key and no Play Services are used.
      ready.uiSettings.setAttributionEnabled(true)
      val position =
        CameraUpdateFactory.newLatLngZoom(
          LatLng(initial.target.lat, initial.target.lon),
          initial.zoom,
        )
      ready.moveCamera(position)
      ready.addOnCameraMoveListener {
        ready.cameraPosition.target?.let { center ->
          targetFlow.value = GeoPoint(center.latitude, center.longitude)
        }
      }
      load(dark, palette)
    }
  }

  override fun load(dark: Boolean, palette: MapPalette) {
    if (destroyed) return
    this.dark = dark
    this.palette = palette
    val ready = map ?: return
    onState(MapLoadState.Loading)
    loadedStyle = null
    ready.setStyle(Style.Builder().fromUri(if (dark) DARK_STYLE else LIGHT_STYLE)) { style ->
      if (destroyed) return@setStyle
      loadedStyle = style
      recolor(style, this.palette)
      onState(MapLoadState.Content)
    }
  }

  override fun retry() = load(dark, palette)

  /** Palette-only changes repaint the loaded style; only a mode change reloads a remote style. */
  override fun applyStyle(dark: Boolean, palette: MapPalette) {
    if (this.dark != dark) {
      load(dark, palette)
      return
    }
    if (this.palette == palette) return
    this.palette = palette
    loadedStyle?.let { recolor(it, palette) }
  }

  override fun onStart() = mapView.onStart()

  override fun onResume() = mapView.onResume()

  override fun onPause() = mapView.onPause()

  override fun onStop() = mapView.onStop()

  override fun onDestroy() {
    if (destroyed) return
    destroyed = true
    mapView.onDestroy()
  }

  override fun onLowMemory() = mapView.onLowMemory()

  /** Applies the palette by known layer ids; anything the style adds later keeps its own color. */
  private fun recolor(style: Style, palette: MapPalette) {
    style.layers.forEach { layer ->
      when (layer) {
        is BackgroundLayer ->
          layer.setProperties(PropertyFactory.backgroundColor(palette.background.toArgb()))
        is FillLayer -> {
          val role = MapLayers.role(layer.id)
          val color =
            when (role) {
              Role.Water -> palette.water
              Role.Parks -> palette.parks
              else -> palette.background
            }.toArgb()
          // The dark style has a park pattern; a solid palette color must not keep it.
          if (role == Role.Parks) {
            layer.setProperties(
              PropertyFactory.fillColor(color),
              PropertyFactory.fillPattern(""),
            )
          } else {
            layer.setProperties(PropertyFactory.fillColor(color))
          }
        }
        is LineLayer ->
          if (MapLayers.role(layer.id) == Role.Roads) {
            layer.setProperties(PropertyFactory.lineColor(palette.roads.toArgb()))
          }
        is SymbolLayer ->
          if (MapLayers.role(layer.id) == Role.Labels) {
            layer.setProperties(
              PropertyFactory.textColor(palette.labels.toArgb()),
              PropertyFactory.textHaloColor(palette.labelHalo.toArgb()),
            )
          }
        else -> Unit
      }
    }
  }
}
