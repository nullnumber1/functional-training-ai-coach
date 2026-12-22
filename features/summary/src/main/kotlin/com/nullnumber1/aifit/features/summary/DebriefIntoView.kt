package com.nullnumber1.aifit.features.summary

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Finds the start of the current debrief phase inside the summary scroll and scrolls to it. */
@Stable
internal class DebriefIntoView(private val scrollState: ScrollState) {
  private var content: LayoutCoordinates? = null
  private var start: LayoutCoordinates? = null

  /** What TalkBack says about the last change of the phase; null when it says nothing. */
  var announcement by mutableStateOf<String?>(null)

  fun onContentPlaced(coordinates: LayoutCoordinates) {
    content = coordinates
  }

  fun onStartPlaced(coordinates: LayoutCoordinates) {
    start = coordinates
  }

  /**
   * Leaves [topFade] pixels above the start: the top edge of the viewport fades whatever scrolls
   * under it. A drag by the user cancels the scroll, so the screen never fights the finger.
   */
  suspend fun scrollToStart(topFade: Float) {
    // The phase is composed but not placed yet: its position is known from the next frame on.
    withFrameNanos {}
    val contentNow = content?.takeIf { it.isAttached } ?: return
    val startNow = start?.takeIf { it.isAttached } ?: return
    val top = (contentNow.localPositionOf(startNow, Offset.Zero).y - topFade).toInt()
    scrollState.animateScrollTo(top.coerceIn(0, scrollState.maxValue))
  }
}

/**
 * Brings every new phase of the debrief and every new question into view (#664). Typing an answer
 * and editing the review keep the phase, so they do not move the screen. The last shown phase is
 * saved together with the scroll position: a recreated screen stays where the user left it.
 */
@Composable
internal fun rememberDebriefIntoView(
  phase: DebriefUiState?,
  scrollState: ScrollState,
): DebriefIntoView {
  val intoView = remember(scrollState) { DebriefIntoView(scrollState) }
  // The height of the fade that fadeOverflowToBackground draws at the top edge.
  val topFade = with(LocalDensity.current) { AppTheme.spacing.xl.toPx() }
  val key = phase?.viewKey()
  val announcement = phase?.announcement()
  var shownKey by rememberSaveable { mutableStateOf(key) }
  LaunchedEffect(intoView, key) {
    if (key == shownKey) return@LaunchedEffect
    shownKey = key
    intoView.announcement = announcement
    if (key != null) intoView.scrollToStart(topFade)
  }
  return intoView
}

/**
 * Speaks [announcement] when it changes. The node stays on the screen in every phase, because
 * TalkBack hears a live region only when an existing node changes, not when a new one appears.
 */
@Composable
internal fun DebriefAnnouncer(announcement: String?, modifier: Modifier = Modifier) {
  // One pixel: accessibility services skip a node without a size.
  val pixel = with(LocalDensity.current) { 1.toDp() }
  Box(
    modifier.size(pixel).semantics {
      liveRegion = LiveRegionMode.Polite
      if (announcement != null) contentDescription = announcement
    },
  )
}

/** Identity of what the user has to see; null before the debrief starts. */
private fun DebriefUiState.viewKey(): String? =
  when (this) {
    DebriefUiState.Idle -> null
    DebriefUiState.Working -> "working"
    is DebriefUiState.Question -> "question:$followUps:$text"
    is DebriefUiState.Review -> "review"
    is DebriefUiState.Failed -> "failed"
  }

@Composable
private fun DebriefUiState.announcement(): String? =
  when (this) {
    is DebriefUiState.Question -> text
    is DebriefUiState.Failed ->
      stringResource(R.string.summary_debrief_error_title) +
        "\n" +
        stringResource(R.string.summary_debrief_error_body)
    DebriefUiState.Idle,
    DebriefUiState.Working,
    is DebriefUiState.Review -> null
  }
