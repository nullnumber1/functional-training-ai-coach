package com.nullnumber1.aifit.core.ui.component

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.nullnumber1.aifit.core.ui.modifier.LocalSheetBottomInset
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// Material3 1.5.0 scales the sheet with the predictive back progress through internal state
// (sheetPredictiveBackScaling in BottomSheet.kt), so the same easing and distances are repeated
// here to keep the gesture visual while this wrapper owns the dismiss rule.
private val PredictiveBackEasing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)
private val PredictiveBackScaleX = 48.dp
private val PredictiveBackScaleY = 24.dp
private const val SHEET_CENTER_X = 0.5f

/**
 * Modal sheet used by every secondary choice. Material3 pads its content with the bottom
 * safe-drawing inset and consumes that inset, so a scrollable body cannot reach it to keep its last
 * item above the navigation bar. This wrapper captures the inset outside the sheet, leaves the
 * bottom side out of [contentWindowInsets] and exposes the value to bodies that apply
 * `sheetBottomInset()` inside their scroll.
 *
 * Top and horizontal insets stay with Material3, as do the sheet gestures, shape and scrim.
 *
 * Back always hides the sheet and then reports [onDismissRequest] once. Material3 1.5.0 only
 * collapses an expanded sheet to its partial stop on Back, and scrolling the body expands a partial
 * sheet, so the first press after a scroll looked swallowed. The wrapper handles Back itself, keeps
 * the predictive-back scale of the sheet and leaves the stops untouched.
 */
@Composable
fun AppModalBottomSheet(
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  sheetState: SheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden),
  content: @Composable ColumnScope.() -> Unit,
) {
  val bottomInset =
    with(LocalDensity.current) {
      WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).getBottom(this).toDp()
    }
  val scope = rememberCoroutineScope()
  val backProgress = remember { Animatable(0f) }
  // Recompose only when the gesture starts or ends; the progress itself is read while drawing.
  val backInProgress by remember { derivedStateOf { backProgress.value > 0f } }
  var dismissing by remember { mutableStateOf(false) }

  val dismissFromBack: () -> Unit = {
    if (!dismissing) {
      dismissing = true
      scope
        .launch { sheetState.hide() }
        .invokeOnCompletion {
          if (!sheetState.isVisible) onDismissRequest() else dismissing = false
        }
    }
  }

  LaunchedEffect(sheetState) {
    snapshotFlow { sheetState.currentValue }
      .collect { value ->
        if (value == SheetValue.Hidden) {
          backProgress.snapTo(0f)
          dismissing = false
        }
      }
  }

  CompositionLocalProvider(LocalSheetBottomInset provides bottomInset) {
    ModalBottomSheet(
      onDismissRequest = onDismissRequest,
      modifier =
        if (backInProgress) modifier.sheetBackScale(sheetState) { backProgress.value }
        else modifier,
      sheetState = sheetState,
      properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
      contentWindowInsets = {
        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
      },
    ) {
      // Before the body, like Material3's own handler: a back handler inside the body wins.
      PredictiveBackHandler(enabled = sheetState.isVisible) { progress ->
        try {
          progress.collect { event ->
            if (!dismissing) backProgress.snapTo(PredictiveBackEasing.transform(event.progress))
          }
          dismissFromBack()
        } catch (cancelled: CancellationException) {
          if (!dismissing) scope.launch { backProgress.animateTo(0f) }
          throw cancelled
        }
      }
      content()
    }
  }
}

private fun Modifier.sheetBackScale(sheetState: SheetState, progress: () -> Float): Modifier =
  graphicsLayer {
    val value = progress()
    val width = size.width
    val height = size.height
    val sheetOffset = runCatching { sheetState.requireOffset() }.getOrNull()
    if (width > 0f && height > 0f && sheetOffset != null) {
      scaleX = 1f - lerp(0f, minOf(PredictiveBackScaleX.toPx(), width), value) / width
      scaleY = 1f - lerp(0f, minOf(PredictiveBackScaleY.toPx(), height), value) / height
      transformOrigin = TransformOrigin(SHEET_CENTER_X, (sheetOffset + height) / height)
    }
  }

@Preview(name = "Shared modal sheet")
@Composable
private fun AppModalBottomSheetPreview() {
  AppTheme {
    AppModalBottomSheet(onDismissRequest = {}) {
      Text("Sheet title", style = MaterialTheme.typography.titleLarge)
      Text("Sheet body", style = MaterialTheme.typography.bodyMedium)
    }
  }
}
