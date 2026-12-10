package com.nullnumber1.aifit.core.ui.theme

import android.content.ContentResolver
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Timing and shape of the staggered section entrance specified in DESIGN.md. */
internal const val ENTRANCE_DURATION_MS = 400
internal const val ENTRANCE_STAGGER_MS = 80
internal val ENTRANCE_OFFSET: Dp = 40.dp

/**
 * Sections below the first screen would wait for seconds in a long list, so every later section
 * shares the delay of this one. Clamped here to keep both entrance variants in sync.
 */
internal const val ENTRANCE_MAX_INDEX = 5

internal fun entranceDelayMs(index: Int): Int =
  minOf(index, ENTRANCE_MAX_INDEX) * ENTRANCE_STAGGER_MS

/** Ease-out with a slight overshoot, used when sections rise into place. */
internal val EntranceEasing: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

/** Animator duration scale reported by Android; zero means reduced motion. */
fun animatorDurationScale(resolver: ContentResolver): Float =
  Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)

/** Reads the system animator scale once per composition. */
@Composable
fun rememberAnimatorDurationScale(): Float {
  val resolver = LocalContext.current.contentResolver
  return remember(resolver) { animatorDurationScale(resolver) }
}

/**
 * Screen transitions of the navigation host (DESIGN.md, "Motion"). Shared axis X and fade through
 * follow Material 3: the outgoing screen fades out in the first 35 % of the duration and the
 * incoming one fades in after it, so the two screens are never translucent together.
 */
internal const val SCREEN_TRANSITION_MS = 300
internal const val SCREEN_FADE_OUT_MS = 105
internal const val SCREEN_FADE_IN_MS = SCREEN_TRANSITION_MS - SCREEN_FADE_OUT_MS
internal val SCREEN_SLIDE: Dp = 30.dp
internal const val FADE_THROUGH_INITIAL_SCALE = 0.92f
internal val ScreenSlideEasing: Easing = FastOutSlowInEasing
internal val ScreenFadeOutEasing: Easing = FastOutLinearInEasing
internal val ScreenFadeInEasing: Easing = LinearOutSlowInEasing

/**
 * Predictive back: the outgoing screen becomes a card that shrinks to 90 %, follows the gesture
 * away from the edge it started at (the platform shift: a twentieth of the width minus the margin)
 * and rounds its corners up to the extra-large shape. Gesture progress seeks the transition
 * linearly; the card fades out only in the tail that runs after the release.
 */
internal const val PREDICTIVE_BACK_SCALE = 0.9f
internal const val PREDICTIVE_BACK_SHIFT_DIVISOR = 20
internal val PREDICTIVE_BACK_MARGIN: Dp = 8.dp
internal const val PREDICTIVE_BACK_FADE_START = 0.8f
