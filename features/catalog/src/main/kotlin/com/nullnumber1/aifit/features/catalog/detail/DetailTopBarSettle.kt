package com.nullnumber1.aifit.features.catalog.detail

import androidx.compose.foundation.ScrollState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.filter

private const val COLLAPSED_FRACTION_THRESHOLD = 0.5f

/**
 * Keeps the exercise header fully expanded or fully collapsed when its expanded row changes height.
 *
 * The expanded row of `TwoRowsTopAppBar` is as tall as the title, so its height follows the line
 * count of the name at the current font scale and locale. [TopAppBarState] saves the height offset
 * together with the limit of the old row and learns the new limit only after a later layout, so a
 * restored collapsed bar ends between the two rows and draws both titles (#449). Every time the
 * expanded row measures a new height the bar is set to exactly one end again: collapsed when the
 * content is scrolled or the bar was at least half collapsed against the previous row, expanded
 * otherwise.
 */
@Stable
internal class DetailTopBarSettle(
  val appBarState: TopAppBarState,
  restoredOverContent: Boolean,
) {
  /** Height in px the expanded row has with the current title; 0 until the title is measured. */
  var expandedRowHeight by mutableIntStateOf(0)

  /**
   * The row height the current offset was set against. A bar restored over a loading screen (the
   * process was recreated) starts expanded: the content below it starts again at the top.
   */
  private var settledRowHeight: Float =
    appBarState.heightOffsetLimit.let { limit ->
      if (restoredOverContent && limit < 0f && limit > -Float.MAX_VALUE) -limit else 0f
    }

  fun settle(rowHeight: Int, contentScrolled: Boolean) {
    val fraction = if (settledRowHeight > 0f) -appBarState.heightOffset / settledRowHeight else 0f
    val collapse = contentScrolled || fraction >= COLLAPSED_FRACTION_THRESHOLD
    val limit = -rowHeight.toFloat()
    // The offset is clamped to the limit on write: set the limit first.
    appBarState.heightOffsetLimit = limit
    appBarState.heightOffset = if (collapse) limit else 0f
    settledRowHeight = rowHeight.toFloat()
  }
}

/**
 * The header scroll behavior of the exercise card together with its [DetailTopBarSettle].
 * [showsContent] is read once, on the first composition after a restore.
 */
@Composable
internal fun rememberDetailTopBar(
  showsContent: Boolean,
  scrollState: ScrollState,
): Pair<TopAppBarScrollBehavior, DetailTopBarSettle> {
  val appBarState = rememberTopAppBarState()
  val settle =
    remember(appBarState) { DetailTopBarSettle(appBarState, restoredOverContent = showsContent) }
  LaunchedEffect(settle, scrollState) {
    snapshotFlow { settle.expandedRowHeight }
      .filter { it > 0 }
      .collect { settle.settle(it, contentScrolled = scrollState.value > 0) }
  }
  return TopAppBarDefaults.exitUntilCollapsedScrollBehavior(appBarState) to settle
}
