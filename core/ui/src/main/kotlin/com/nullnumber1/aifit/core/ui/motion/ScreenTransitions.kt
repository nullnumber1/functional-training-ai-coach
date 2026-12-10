package com.nullnumber1.aifit.core.ui.motion

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEvent
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.FADE_THROUGH_INITIAL_SCALE
import com.nullnumber1.aifit.core.ui.theme.PREDICTIVE_BACK_FADE_START
import com.nullnumber1.aifit.core.ui.theme.PREDICTIVE_BACK_MARGIN
import com.nullnumber1.aifit.core.ui.theme.PREDICTIVE_BACK_SCALE
import com.nullnumber1.aifit.core.ui.theme.PREDICTIVE_BACK_SHIFT_DIVISOR
import com.nullnumber1.aifit.core.ui.theme.SCREEN_FADE_IN_MS
import com.nullnumber1.aifit.core.ui.theme.SCREEN_FADE_OUT_MS
import com.nullnumber1.aifit.core.ui.theme.SCREEN_SLIDE
import com.nullnumber1.aifit.core.ui.theme.SCREEN_TRANSITION_MS
import com.nullnumber1.aifit.core.ui.theme.ScreenFadeInEasing
import com.nullnumber1.aifit.core.ui.theme.ScreenFadeOutEasing
import com.nullnumber1.aifit.core.ui.theme.ScreenSlideEasing

/** Material 3 transitions between screens; pixel distances are resolved once per density. */
@Immutable
internal class ScreenTransitions(private val slidePx: Int, private val marginPx: Int) {

  /** Shared axis X: the incoming screen slides in from the end, the outgoing one leaves first. */
  fun forward(): ContentTransform = sharedAxisX(direction = 1)

  /** Shared axis X in reverse, for Back by button or code. */
  fun back(): ContentTransform = sharedAxisX(direction = -1)

  /**
   * The outgoing screen as a card that follows the gesture; the incoming screen waits under it
   * without fading. Every part is linear in time, so gesture progress maps to the card directly.
   */
  fun predictiveBack(swipeEdge: Int): ContentTransform {
    val direction =
      when (swipeEdge) {
        NavigationEvent.EDGE_LEFT -> 1
        NavigationEvent.EDGE_RIGHT -> -1
        else -> 0
      }
    val exit =
      scaleOut(linear(), targetScale = PREDICTIVE_BACK_SCALE) +
        slideOutHorizontally(linear()) { width ->
          direction * (width / PREDICTIVE_BACK_SHIFT_DIVISOR - marginPx).coerceAtLeast(0)
        } +
        fadeOut(
          keyframes {
            durationMillis = SCREEN_TRANSITION_MS
            1f at (SCREEN_TRANSITION_MS * PREDICTIVE_BACK_FADE_START).toInt() using LinearEasing
          },
        )
    return EnterTransition.None togetherWith exit
  }

  private fun sharedAxisX(direction: Int): ContentTransform =
    (slideInHorizontally(tween(SCREEN_TRANSITION_MS, easing = ScreenSlideEasing)) {
      direction * slidePx
    } + incomingFade()) togetherWith
      (slideOutHorizontally(tween(SCREEN_TRANSITION_MS, easing = ScreenSlideEasing)) {
        -direction * slidePx
      } + outgoingFade())

  private fun <T> linear() = tween<T>(SCREEN_TRANSITION_MS, easing = LinearEasing)
}

/** Fade through: the outgoing screen disappears completely before the incoming one grows in. */
internal fun fadeThrough(): ContentTransform =
  (incomingFade() +
    scaleIn(
      tween(SCREEN_FADE_IN_MS, delayMillis = SCREEN_FADE_OUT_MS, easing = ScreenFadeInEasing),
      initialScale = FADE_THROUGH_INITIAL_SCALE,
    )) togetherWith outgoingFade()

private fun incomingFade() =
  fadeIn(tween(SCREEN_FADE_IN_MS, delayMillis = SCREEN_FADE_OUT_MS, easing = ScreenFadeInEasing))

private fun outgoingFade() = fadeOut(tween(SCREEN_FADE_OUT_MS, easing = ScreenFadeOutEasing))

/**
 * Metadata of a bottom-bar tab entry: switching tabs (forward or back) fades through instead of
 * sliding. Predictive back from a tab keeps the card.
 */
val TabTransitionMetadata: Map<String, Any> =
  NavDisplay.transitionSpec { fadeThrough() } + NavDisplay.popTransitionSpec { fadeThrough() }

/**
 * [NavDisplay] with the transitions from DESIGN.md: shared axis X forward and back, fade through
 * for entries with [TabTransitionMetadata], and the predictive back card.
 */
@Composable
fun <T : Any> ScreenNavDisplay(
  backStack: List<T>,
  onBack: () -> Unit,
  entryProvider: (T) -> NavEntry<T>,
  modifier: Modifier = Modifier,
  entryDecorators: List<NavEntryDecorator<T>> =
    listOf(rememberSaveableStateHolderNavEntryDecorator()),
) {
  val density = LocalDensity.current
  val transitions =
    remember(density) {
      with(density) {
        ScreenTransitions(SCREEN_SLIDE.roundToPx(), PREDICTIVE_BACK_MARGIN.roundToPx())
      }
    }
  val card = remember { NavEntryDecorator<T> { entry -> PredictiveBackCard { entry.Content() } } }
  CompositionLocalProvider(LocalBackGesture provides rememberBackGestureInProgress()) {
    NavDisplay(
      backStack = backStack,
      modifier = modifier,
      onBack = onBack,
      entryDecorators = listOf(card) + entryDecorators,
      transitionSpec = { transitions.forward() },
      popTransitionSpec = { transitions.back() },
      predictivePopTransitionSpec = { swipeEdge -> transitions.predictiveBack(swipeEdge) },
      entryProvider = entryProvider,
    )
  }
}

@Preview
@Composable
private fun ScreenNavDisplayPreview() {
  AppTheme {
    ScreenNavDisplay(
      backStack = listOf(PREVIEW_KEY),
      onBack = {},
      entryProvider = entryProvider { entry<String> { Text(it, Modifier.fillMaxSize()) } },
    )
  }
}

private const val PREVIEW_KEY = "Screen"
