package com.nullnumber1.aifit.core.ui.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.KeyframesSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.rememberAnimatorDurationScale

/** Test tag of the dots row, so a screen can assert the dots next to its progress caption. */
object LoadingDotsTags {
  const val ROOT = "loading-dots"
}

/**
 * Three dots that rise from left to right and fall together, like shaking out a blanket. Used
 * instead of an ellipsis glyph next to loading captions. The row reserves room for the lift, so the
 * caption does not jump while the dots animate. Passing false for [motionEnabled] keeps the dots
 * still (screenshots and reduced-motion tests); null or true follows the system animator scale.
 */
@Composable
fun LoadingDots(
  modifier: Modifier = Modifier,
  color: Color = LocalContentColor.current,
  dotSize: Dp = AppTheme.sizes.loadingDot,
  motionEnabled: Boolean? = null,
) {
  val scale = if (motionEnabled == false) 0f else rememberAnimatorDurationScale()
  val transition =
    rememberInfiniteTransition(label = stringResource(R.string.loading_dots_transition_label))
  val amplitude = with(LocalDensity.current) { dotSize.toPx() / 2f }
  val offsets = mutableListOf<State<Float>>()
  repeat(LoadingDotsMotion.DOT_COUNT) { index ->
    val spec = LoadingDotsMotion.animationSpec(index, amplitude, scale)
    offsets +=
      if (spec == null) {
        remember(index) { mutableFloatStateOf(0f) }
      } else {
        transition.animateFloat(
          initialValue = 0f,
          targetValue = 0f,
          animationSpec = infiniteRepeatable(animation = spec),
          label = stringResource(R.string.loading_dot_animation_label, index),
        )
      }
  }
  Row(
    modifier = modifier.height(dotSize * 1.5f).testTag(LoadingDotsTags.ROOT),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
    verticalAlignment = Alignment.Bottom,
  ) {
    offsets.forEach { offset ->
      Box(
        Modifier.size(dotSize)
          .graphicsLayer { translationY = offset.value }
          .background(color, CircleShape)
          .clearAndSetSemantics {},
      )
    }
  }
}

/** Timing of the wave and the keyframes that implement it. */
internal object LoadingDotsMotion {
  const val DOT_COUNT = 3
  const val CYCLE_MS = 1200
  const val STAGGER_MS = 120
  const val RISE_MS = 300
  const val FALL_MS = 300
  const val FALL_START_MS = 540
  const val FALL_END_MS = FALL_START_MS + FALL_MS

  fun riseStart(index: Int): Int = index * STAGGER_MS

  fun riseEnd(index: Int): Int = riseStart(index) + RISE_MS

  /** Null means motion is off: an unchanged offset keeps every dot still. */
  fun animationSpec(index: Int, amplitude: Float, scale: Float): KeyframesSpec<Float>? {
    if (scale == 0f) return null
    val start = riseStart(index)
    val end = riseEnd(index)
    return keyframes {
      durationMillis = CYCLE_MS
      0f at 0 using (if (index == 0) FastOutSlowInEasing else LinearEasing)
      if (index > 0) 0f at start using FastOutSlowInEasing
      if (end < FALL_START_MS) -amplitude at end using LinearEasing
      -amplitude at FALL_START_MS using LinearOutSlowInEasing
      0f at FALL_END_MS using LinearEasing
      0f at CYCLE_MS
    }
  }
}

@Preview
@Composable
private fun LoadingDotsPreview() {
  AppTheme { Surface { LoadingDots() } }
}
