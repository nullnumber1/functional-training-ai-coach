package com.nullnumber1.aifit.core.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import com.nullnumber1.aifit.core.ui.theme.ENTRANCE_DURATION_MS
import com.nullnumber1.aifit.core.ui.theme.ENTRANCE_OFFSET
import com.nullnumber1.aifit.core.ui.theme.EntranceEasing
import com.nullnumber1.aifit.core.ui.theme.entranceDelayMs
import com.nullnumber1.aifit.core.ui.theme.rememberAnimatorDurationScale

/**
 * Reveals a section on its first appearance: fades it in and raises it from [ENTRANCE_OFFSET] with
 * a per-index stagger. The offset is applied to the graphics layer, so neither the section nor its
 * neighbours change layout. Rotation and state restoration keep the section final; a zero system
 * animator scale skips the animation altogether.
 */
@Composable fun Modifier.entrance(index: Int): Modifier = entranceWithObserver(index, null)

/** Internal variant with a test hook that reports every animation actually started. */
@Composable
internal fun Modifier.entranceWithObserver(
  index: Int,
  onAnimate: (() -> Unit)?,
): Modifier {
  val scale = rememberAnimatorDurationScale()
  var shown by rememberSaveable { mutableStateOf(false) }
  val instant = scale == 0f
  val progress = remember { Animatable(if (shown || instant) 1f else 0f) }

  LaunchedEffect(Unit) {
    if (instant) {
      shown = true
      return@LaunchedEffect
    }
    if (!shown) {
      // Mark first use before animating so a rotation mid-flight cannot replay it.
      shown = true
      onAnimate?.invoke()
      progress.animateTo(
        targetValue = 1f,
        animationSpec =
          tween(
            durationMillis = ENTRANCE_DURATION_MS,
            delayMillis = entranceDelayMs(index),
            easing = EntranceEasing,
          ),
      )
    }
  }

  val offsetPx = with(LocalDensity.current) { ENTRANCE_OFFSET.toPx() }
  return this.then(
    Modifier.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * offsetPx
      }
      .semantics {
        set(EntranceSemantics.Alpha, progress.value)
        set(EntranceSemantics.TranslationY, (1f - progress.value) * offsetPx)
      },
  )
}
