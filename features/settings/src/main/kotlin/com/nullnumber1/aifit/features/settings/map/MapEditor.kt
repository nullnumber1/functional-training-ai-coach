package com.nullnumber1.aifit.features.settings.map

import android.content.res.Configuration
import android.view.View
import android.view.WindowInsetsController
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabel
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.settings.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val PALETTE_SETTLE_MS = 120L

/** Full-screen location editor: the map fills the screen and the camera target is the pin tip. */
@Composable
internal fun MapEditor(
  camera: MapCamera,
  dark: Boolean,
  palette: MapPalette,
  onCancel: () -> Unit,
  onSet: (GeoPoint) -> Unit,
  onCameraMoved: (MapCamera) -> Unit,
  modifier: Modifier = Modifier,
  follow: MapCamera? = null,
  factory: MapHostFactory = MapLibreMapHostFactory,
) {
  val context = LocalContext.current
  var loadState by remember { mutableStateOf<MapLoadState>(MapLoadState.Loading) }
  val host = remember(factory) { factory.create(context, camera, dark, palette) { loadState = it } }
  val currentCamera by host.camera.collectAsStateWithLifecycle()

  // Declared before the lifecycle effect: Compose disposes effects in reverse order, so leaving
  // composition pauses and stops the map before destroying it.
  DisposableEffect(host) { onDispose { host.onDestroy() } }
  val owner = LocalLifecycleOwner.current
  DisposableEffect(owner, host) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_CREATE -> Unit
        Lifecycle.Event.ON_START -> host.onStart()
        Lifecycle.Event.ON_RESUME -> host.onResume()
        Lifecycle.Event.ON_PAUSE -> host.onPause()
        Lifecycle.Event.ON_STOP -> host.onStop()
        Lifecycle.Event.ON_DESTROY -> host.onDestroy()
        Lifecycle.Event.ON_ANY -> Unit
      }
    }
    owner.lifecycle.addObserver(observer)
    onDispose {
      owner.lifecycle.removeObserver(observer)
      val state = owner.lifecycle.currentState
      if (state.isAtLeast(Lifecycle.State.RESUMED)) host.onPause()
      if (state.isAtLeast(Lifecycle.State.STARTED)) host.onStop()
    }
  }
  val density = LocalDensity.current
  val layoutDirection = LocalLayoutDirection.current
  val safeDrawing = WindowInsets.safeDrawing
  val insetLeft = safeDrawing.getLeft(density, layoutDirection)
  val insetTop = safeDrawing.getTop(density)
  val insetRight = safeDrawing.getRight(density, layoutDirection)
  val insetBottom = safeDrawing.getBottom(density)
  LaunchedEffect(host, insetLeft, insetTop, insetRight, insetBottom) {
    host.setOverlayInsets(insetLeft, insetTop, insetRight, insetBottom)
  }
  // Keep the live camera in the controller so rotation and theme changes do not lose a pan.
  LaunchedEffect(currentCamera) { onCameraMoved(currentCamera) }
  // A mode change reloads the remote style; colors only repaint it after the theme settles.
  LaunchedEffect(host, dark) { host.load(dark, palette) }
  LaunchedEffect(host, palette) {
    delay(PALETTE_SETTLE_MS)
    host.applyStyle(dark, palette)
  }
  // A coarse fix may arrive after the editor opened; before the first frame it needs no animation.
  CameraFollowEffect(host, follow, loadState)
  // The map runs under the status bar: light tiles need dark icons, dark tiles need light ones.
  MapStatusBarAppearance(dark)

  Box(modifier.fillMaxSize().testTag(MapEditorTags.MAP)) {
    AndroidView({ host.view }, modifier = Modifier.matchParentSize())
    if (loadState != MapLoadState.Content) {
      Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.surfaceContainerLow))
    }
    // Only a loaded map has a point to pick; the pin would cover the loading and error states.
    if (loadState == MapLoadState.Content) {
      // The Material pin glyph tip is at 22/24 of its box; shift so the tip, not the box, is
      // centered.
      val pinSize = AppTheme.sizes.shapedIconLarge
      Icon(
        Icons.Filled.Place,
        contentDescription = stringResource(R.string.settings_map_pin),
        tint = MaterialTheme.colorScheme.primary,
        modifier =
          Modifier.align(Alignment.Center)
            .offset(y = -pinSize * 5f / 12f)
            .size(pinSize)
            .testTag(
              MapEditorTags.PIN,
            ),
      )
    }
    MapControls(
      loadState = loadState,
      onRetry = host::retry,
      onSet = { onSet(currentCamera.target) },
      onCancel = onCancel,
      modifier = Modifier.matchParentSize(),
    )
  }
}

/** The actions at the bottom and the loading or error state in the height they leave free. */
@Composable
private fun MapControls(
  loadState: MapLoadState,
  onRetry: () -> Unit,
  onSet: () -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier) {
    when (loadState) {
      MapLoadState.Loading -> LoadingMap(Modifier.weight(1f).fillMaxWidth())
      MapLoadState.Error ->
        ErrorMessage(onRetry = onRetry, modifier = Modifier.weight(1f).fillMaxWidth())
      MapLoadState.Content -> Spacer(Modifier.weight(1f))
    }
    MapActions(canSet = loadState == MapLoadState.Content, onSet = onSet, onCancel = onCancel)
  }
}

/** The primary action takes the full width; Cancel is secondary, on its own line below it. */
@Composable
private fun MapActions(
  canSet: Boolean,
  onSet: () -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .windowInsetsPadding(
          WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        )
        .padding(AppTheme.spacing.l),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
  ) {
    Button(
      onClick = onSet,
      enabled = canSet,
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = AppTheme.sizes.primaryAction)
          .testTag(MapEditorTags.SET),
    ) {
      ButtonIconLabel(
        icon = Icons.Default.Check,
        label = stringResource(R.string.settings_map_set),
        iconModifier = Modifier.testTag(MapEditorTags.SET_ICON),
        style = LocalTextStyle.current.copy(textAlign = TextAlign.Center),
      )
    }
    Button(
      onClick = onCancel,
      colors =
        ButtonDefaults.filledTonalButtonColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          contentColor = MaterialTheme.colorScheme.onSurface,
        ),
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = AppTheme.sizes.touchTarget)
          .testTag(MapEditorTags.CANCEL),
    ) {
      Text(stringResource(R.string.settings_map_cancel))
    }
  }
}

/**
 * Moves the native camera to a later coarse fix without re-creating the map host. Only [follow]
 * drives it: the live camera echoed back from the controller lags a drag and must not pull it back.
 */
@Composable
private fun CameraFollowEffect(host: MapHost, follow: MapCamera?, loadState: MapLoadState) {
  val shown by rememberUpdatedState(loadState == MapLoadState.Content)
  LaunchedEffect(host, follow) {
    if (follow != null && follow != host.camera.value) host.moveCamera(follow, animate = shown)
  }
}

/**
 * The picker is edge to edge, so the status bar icons must match the map style. A light map wants
 * dark icons (light status bar appearance); a dark map wants light icons. The appearance the screen
 * had before opening is restored when the effect leaves composition, including on a style change,
 * so closing the picker never leaves the underlying screen with the wrong icons.
 */
@Composable
private fun MapStatusBarAppearance(dark: Boolean) {
  val view = LocalView.current
  DisposableEffect(view, dark) {
    val controller = view.windowInsetsController
    val lightStatusBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
    val previous = controller?.systemBarsAppearance ?: 0
    controller?.setSystemBarsAppearance(if (dark) 0 else lightStatusBars, lightStatusBars)
    onDispose { controller?.setSystemBarsAppearance(previous and lightStatusBars, lightStatusBars) }
  }
}

/** The loading indicator centered in the safe area above the actions. */
@Composable
private fun LoadingMap(modifier: Modifier = Modifier) {
  Box(
    modifier.windowInsetsPadding(
      WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
    ),
    contentAlignment = Alignment.Center,
  ) {
    LoadingIndicator(Modifier.testTag(MapEditorTags.LOADING))
  }
}

/** The load error centered in the area above the actions; it scrolls when that area is too low. */
@Composable
private fun ErrorMessage(onRetry: () -> Unit, modifier: Modifier = Modifier) {
  Box(
    modifier.windowInsetsPadding(
      WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
    ),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      Modifier.verticalScroll(rememberScrollState()).padding(horizontal = AppTheme.spacing.l),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(stringResource(R.string.settings_map_error), textAlign = TextAlign.Center)
      Spacer(Modifier.height(AppTheme.spacing.s))
      TextButton(onClick = onRetry, modifier = Modifier.testTag(MapEditorTags.RETRY)) {
        Text(stringResource(R.string.settings_map_retry))
      }
    }
  }
}

internal object MapEditorTags {
  const val MAP = "map-editor-map"
  const val PIN = "map-editor-pin"
  const val LOADING = "map-editor-loading"
  const val RETRY = "map-editor-retry"
  const val CANCEL = "map-editor-cancel"
  const val SET = "map-editor-set"
  const val SET_ICON = "map-editor-set-icon"
}

/** Studio previews must not construct a native MapView. */
private object PreviewMapHostFactory : MapHostFactory {
  override fun create(
    context: android.content.Context,
    initial: MapCamera,
    dark: Boolean,
    palette: MapPalette,
    onState: (MapLoadState) -> Unit,
  ): MapHost =
    object : MapHost {
      override val view = View(context)
      private val cameraFlow = MutableStateFlow(initial)
      override val camera: StateFlow<MapCamera> = cameraFlow

      override fun load(dark: Boolean, palette: MapPalette) = onState(MapLoadState.Content)

      override fun retry() = load(dark, palette)

      override fun applyStyle(dark: Boolean, palette: MapPalette) = Unit

      override fun moveCamera(camera: MapCamera, animate: Boolean) {
        cameraFlow.value = camera
      }

      override fun setOverlayInsets(left: Int, top: Int, right: Int, bottom: Int) = Unit

      override fun onStart() = Unit

      override fun onResume() = Unit

      override fun onPause() = Unit

      override fun onStop() = Unit

      override fun onDestroy() = Unit
    }
}

@Preview(name = "Map editor, light")
@Composable
private fun MapEditorLightPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    MapEditor(
      camera = MapCamera(GeoPoint(52.52, 13.41), MapDefaults.STREET_ZOOM),
      dark = false,
      palette = mapPalette(MaterialTheme.colorScheme),
      onCancel = {},
      onSet = {},
      onCameraMoved = {},
      factory = PreviewMapHostFactory,
    )
  }

@Preview(name = "Map editor, dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MapEditorDarkPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    MapEditor(
      camera = MapCamera(GeoPoint(52.52, 13.41), MapDefaults.STREET_ZOOM),
      dark = true,
      palette = mapPalette(MaterialTheme.colorScheme),
      onCancel = {},
      onSet = {},
      onCameraMoved = {},
      factory = PreviewMapHostFactory,
    )
  }
