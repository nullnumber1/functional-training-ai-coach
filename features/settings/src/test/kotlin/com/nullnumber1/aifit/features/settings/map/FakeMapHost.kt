package com.nullnumber1.aifit.features.settings.map

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.view.View
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Synthetic map for Robolectric and screenshots: no native MapLibre is ever loaded. */
internal class FakeMapHostFactory(
  private val initialState: MapLoadState = MapLoadState.Content,
  private val surface: Color = Color(0xFFECEFF1),
) : MapHostFactory {
  val hosts = mutableListOf<FakeMapHost>()

  override fun create(
    context: Context,
    initial: MapCamera,
    dark: Boolean,
    palette: MapPalette,
    onState: (MapLoadState) -> Unit,
  ): MapHost {
    val host = FakeMapHost(context, initial, initialState, surface, dark, palette, onState)
    hosts += host
    return host
  }
}

internal class FakeMapHost(
  context: Context,
  initial: MapCamera,
  private val initialState: MapLoadState,
  surface: Color,
  private var dark: Boolean,
  private var palette: MapPalette,
  private val onState: (MapLoadState) -> Unit,
) : MapHost {
  override val view: View = View(context).apply { background = ColorDrawable(surface.toArgb()) }
  private val cameraFlow = MutableStateFlow(initial)
  override val camera: StateFlow<MapCamera> = cameraFlow

  var destroyed = false
    private set

  var retries = 0
    private set

  var loads = 0
    private set

  var applications = 0
    private set

  var applied: Pair<Boolean, MapPalette>? = null
    private set

  /** Camera moves requested after creation, with the animation flag the editor chose. */
  var cameraMoves = emptyList<Pair<MapCamera, Boolean>>()
    private set

  var lifecycleEvents = emptyList<String>()
    private set

  var overlayInsets: FakeOverlayInsets? = null
    private set

  /** Simulates the user panning or zooming the map. */
  fun pan(next: MapCamera) {
    cameraFlow.value = next
  }

  override fun load(dark: Boolean, palette: MapPalette) {
    loads++
    this.dark = dark
    this.palette = palette
    applied = dark to palette
    onState(initialState)
  }

  override fun retry() {
    retries++
    onState(MapLoadState.Content)
  }

  override fun applyStyle(dark: Boolean, palette: MapPalette) {
    if (this.dark != dark) {
      load(dark, palette)
      return
    }
    if (this.palette == palette) return
    this.palette = palette
    applications++
    applied = dark to palette
  }

  override fun moveCamera(camera: MapCamera, animate: Boolean) {
    cameraMoves = cameraMoves + (camera to animate)
    cameraFlow.value = camera
  }

  override fun setOverlayInsets(left: Int, top: Int, right: Int, bottom: Int) {
    overlayInsets = FakeOverlayInsets(left, top, right, bottom)
  }

  override fun onStart() = record("start")

  override fun onResume() = record("resume")

  override fun onPause() = record("pause")

  override fun onStop() = record("stop")

  override fun onDestroy() {
    record("destroy")
    destroyed = true
  }

  private fun record(event: String) {
    lifecycleEvents = lifecycleEvents + event
  }
}

internal data class FakeOverlayInsets(val left: Int, val top: Int, val right: Int, val bottom: Int)
