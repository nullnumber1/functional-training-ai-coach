package com.nullnumber1.aifit.features.settings.map

import android.content.Context
import android.view.Gravity
import android.view.View
import androidx.compose.ui.graphics.toArgb
import com.nullnumber1.aifit.core.model.GeoPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.maplibre.android.MapLibre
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
internal val MapLibreMapHostFactory: MapHostFactory = MapLibreHostFactory()

/**
 * `MapView` throws until the MapLibre runtime exists, so [create] initializes it first with the
 * application context (once per process, on the main thread). Both steps are injectable so a test
 * can check the order without loading native code.
 */
internal class MapLibreHostFactory(
  private val initRuntime: (Context) -> Unit = { MapLibre.getInstance(it) },
  private val buildHost:
    (Context, MapCamera, Boolean, MapPalette, (MapLoadState) -> Unit) -> MapHost =
    ::MapLibreMapHost,
) : MapHostFactory {
  override fun create(
    context: Context,
    initial: MapCamera,
    dark: Boolean,
    palette: MapPalette,
    onState: (MapLoadState) -> Unit,
  ): MapHost {
    initRuntime(context.applicationContext)
    return buildHost(context, initial, dark, palette, onState)
  }
}

private class MapLibreMapHost(
  context: Context,
  initial: MapCamera,
  private var dark: Boolean,
  private var palette: MapPalette,
  private val onState: (MapLoadState) -> Unit,
) : MapHost {
  private val mapView = MapView(context)
  private var initialCamera = initial
  private val cameraFlow = MutableStateFlow(initial)
  private var map: MapLibreMap? = null
  private var loadedStyle: Style? = null
  private var destroyed = false
  /** Only the latest style request may publish its result; older callbacks are stale. */
  private var styleRequest = 0
  private var overlayInsets = OverlayInsets()
  private var defaultOverlayMargin = 0

  override val view: View = mapView
  override val camera: StateFlow<MapCamera> = cameraFlow

  init {
    mapView.onCreate(null)
    mapView.addOnDidFailLoadingMapListener { onState(MapLoadState.Error) }
    mapView.getMapAsync { ready ->
      if (destroyed) return@getMapAsync
      map = ready
      defaultOverlayMargin = ready.uiSettings.logoMarginTop
      applyOverlayInsets(ready)
      val position =
        CameraUpdateFactory.newLatLngZoom(
          LatLng(initialCamera.target.lat, initialCamera.target.lon),
          initialCamera.zoom,
        )
      ready.moveCamera(position)
      ready.addOnCameraMoveListener {
        ready.cameraPosition.target?.let { center ->
          val position = ready.cameraPosition
          cameraFlow.value = MapCamera(GeoPoint(center.latitude, center.longitude), position.zoom)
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
    val request = ++styleRequest
    ready.setStyle(Style.Builder().fromUri(if (dark) DARK_STYLE else LIGHT_STYLE)) { style ->
      if (destroyed || request != styleRequest) return@setStyle
      loadedStyle = style
      recolor(style, this.palette)
      onState(MapLoadState.Content)
    }
  }

  override fun retry() = load(dark, palette)

  override fun moveCamera(camera: MapCamera, animate: Boolean) {
    if (destroyed) return
    initialCamera = camera
    val ready = map ?: return
    val update =
      CameraUpdateFactory.newLatLngZoom(
        LatLng(camera.target.lat, camera.target.lon),
        camera.zoom,
      )
    if (animate) ready.easeCamera(update) else ready.moveCamera(update)
    cameraFlow.value = camera
  }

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

  override fun setOverlayInsets(left: Int, top: Int, right: Int, bottom: Int) {
    if (destroyed) return
    val next = OverlayInsets(left, top, right, bottom)
    if (overlayInsets == next) return
    overlayInsets = next
    map?.let(::applyOverlayInsets)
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

  /**
   * Keeps the MapLibre logo and OpenStreetMap attribution visible at the top corners, clear of the
   * bottom action bar and system safe-drawing insets.
   */
  private fun applyOverlayInsets(ready: MapLibreMap) {
    val margin = defaultOverlayMargin
    val ui = ready.uiSettings
    ui.isLogoEnabled = true
    ui.isAttributionEnabled = true
    ui.logoGravity = Gravity.TOP or Gravity.START
    ui.setLogoMargins(margin + overlayInsets.left, margin + overlayInsets.top, margin, margin)
    ui.attributionGravity = Gravity.TOP or Gravity.END
    ui.setAttributionMargins(
      margin,
      margin + overlayInsets.top,
      margin + overlayInsets.right,
      margin,
    )
  }

  /** Applies the palette by known layer ids; anything the style adds later keeps its own color. */
  private fun recolor(style: Style, palette: MapPalette) {
    style.layers.forEach { layer ->
      when (layer) {
        is BackgroundLayer ->
          layer.setProperties(PropertyFactory.backgroundColor(palette.background.toArgb()))
        is FillLayer -> {
          val role = MapLayers.role(layer.id)
          val color = palette.fillColor(role) ?: return@forEach
          // The dark style has a park pattern; a solid palette color must not keep it.
          if (role == Role.Parks) {
            layer.setProperties(
              PropertyFactory.fillColor(color.toArgb()),
              PropertyFactory.fillPattern(""),
            )
          } else {
            layer.setProperties(PropertyFactory.fillColor(color.toArgb()))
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

private data class OverlayInsets(
  val left: Int = 0,
  val top: Int = 0,
  val right: Int = 0,
  val bottom: Int = 0,
)
