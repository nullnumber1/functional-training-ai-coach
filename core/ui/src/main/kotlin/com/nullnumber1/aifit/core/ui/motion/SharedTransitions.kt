package com.nullnumber1.aifit.core.ui.motion

import android.annotation.SuppressLint
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.nullnumber1.aifit.core.ui.theme.rememberAnimatorDurationScale

/** Set by the navigation host; null in standalone screens, previews and screenshots. */
val LocalSharedTransitionScope =
  // The host hands the scope to every screen without threading it through constructors; screens
  // outside NavDisplay keep the null fallback.
  @SuppressLint("ComposeCompositionLocalUsage")
  staticCompositionLocalOf<SharedTransitionScope?> { null }

/** Test seam: tells whether a title actually entered the shared transition. */
object SharedTitleSemantics {
  val Active = SemanticsPropertyKey<Boolean>("SharedTitleActive")
}

/** The one key both sides of the history title must use. */
fun historyTitleKey(id: String): String = "history-title-$id"

/** The one key both sides of the catalog exercise title must use. */
fun exerciseTitleKey(id: String): String = "exercise-title:$id"

/** The one key Today, preview and run use for the workout title. */
fun workoutTitleKey(id: String): String = "workout-title:$id"

/** Shares a title between the history row and the workout card when both scopes are present. */
@Composable fun Modifier.sharedTitle(key: String): Modifier = sharedTitleWithObserver(key, null)

/**
 * Internal variant with a test hook that reports every animation actually enabled. Outside the
 * navigation host, or with system animations off, the modifier is left untouched.
 */
@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
internal fun Modifier.sharedTitleWithObserver(
  key: String,
  onShared: (() -> Unit)?,
): Modifier {
  val scale = rememberAnimatorDurationScale()
  val scope = LocalSharedTransitionScope.current
  if (scope == null || scale == 0f) return this
  // NavDisplay provides this scope only inside an entry; never read it in a standalone screen.
  val navScope = LocalNavAnimatedContentScope.current
  if (onShared != null) {
    LaunchedEffect(key) { onShared() }
  }
  // During a predictive back gesture the title stays in the shrinking card instead of flying over
  // it in the overlay, and the row title waits in place under the card (#476).
  val predictive = LocalPredictiveBack.current
  val config =
    remember(predictive) {
      object : SharedTransitionScope.SharedContentConfig {
        override val SharedTransitionScope.SharedContentState.isEnabled: Boolean
          get() = !predictive.value
      }
    }
  return with(scope) {
    this@sharedTitleWithObserver.sharedBounds(
        sharedContentState = rememberSharedContentState(key, config),
        animatedVisibilityScope = navScope,
      )
      .semantics { set(SharedTitleSemantics.Active, true) }
  }
}
