package com.nullnumber1.aifit.core.ui.motion

import android.annotation.SuppressLint
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.nullnumber1.aifit.core.ui.theme.SCREEN_TRANSITION_MS

private object NoBackGesture : State<Boolean> {
  override val value: Boolean = false
}

/** Whether a back gesture is in progress; provided by [ScreenNavDisplay] around its entries. */
internal val LocalBackGesture =
  // The navigation host hands the gesture state to every entry decorator; without the host
  // there is never a gesture.
  @SuppressLint("ComposeCompositionLocalUsage")
  staticCompositionLocalOf<State<Boolean>> { NoBackGesture }

/**
 * Whether a predictive back gesture drives the transition of the current entry: from the start of
 * the gesture until the transition settles after the release or the cancel. Outside
 * [ScreenNavDisplay] it is always false.
 */
internal val LocalPredictiveBack =
  // Set per entry by the predictive back card; the shared title reads it without threading the
  // state through every screen.
  @SuppressLint("ComposeCompositionLocalUsage")
  staticCompositionLocalOf<State<Boolean>> { NoBackGesture }

@Composable
internal fun rememberBackGestureInProgress(): State<Boolean> {
  val owner = LocalNavigationEventDispatcherOwner.current ?: return NoBackGesture
  val transition = owner.navigationEventDispatcher.transitionState.collectAsState()
  return remember(transition) {
    derivedStateOf { transition.value is NavigationEventTransitionState.InProgress }
  }
}

/**
 * Latches the gesture for one entry: after the release the transition still runs to its end, and
 * the card must keep its shape until then instead of snapping square.
 */
@Composable
private fun rememberPredictiveBack(transition: Transition<EnterExitState>): State<Boolean> {
  val gesture = LocalBackGesture.current
  val latched = remember { mutableStateOf(false) }
  LaunchedEffect(transition, gesture) {
    snapshotFlow { gesture.value to (transition.currentState == transition.targetState) }
      .collect { (inGesture, settled) -> latched.value = inGesture || (latched.value && !settled) }
  }
  return latched
}

/**
 * The card surface of an entry: its own background under the content, and corners that round up to
 * the extra-large shape while a predictive back gesture takes the entry out. Other transitions keep
 * the corners square.
 */
@Composable
internal fun PredictiveBackCard(content: @Composable () -> Unit) {
  val transition = LocalNavAnimatedContentScope.current.transition
  val predictive = rememberPredictiveBack(transition)
  val rounding =
    transition.animateFloat(
      transitionSpec = { tween(SCREEN_TRANSITION_MS, easing = LinearEasing) },
    ) { state ->
      if (state == EnterExitState.PostExit && predictive.value) 1f else 0f
    }
  val corner = MaterialTheme.shapes.extraLarge.topStart
  Box(
    modifier =
      Modifier.graphicsLayer {
          val radius = rounding.value * corner.toPx(size, this)
          shape = RoundedCornerShape(radius)
          clip = radius > 0f
        }
        .background(MaterialTheme.colorScheme.surface),
    propagateMinConstraints = true,
  ) {
    CompositionLocalProvider(LocalPredictiveBack provides predictive, content = content)
  }
}
