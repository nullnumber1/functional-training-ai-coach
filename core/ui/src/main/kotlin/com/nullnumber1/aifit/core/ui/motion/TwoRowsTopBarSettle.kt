package com.nullnumber1.aifit.core.ui.motion

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.TwoRowsTopAppBar
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlinx.coroutines.flow.filter

private const val COLLAPSED_FRACTION_THRESHOLD = 0.5f

/**
 * Keeps a `TwoRowsTopAppBar` header fully expanded or fully collapsed when its expanded row changes
 * height.
 *
 * The expanded row is as tall as its title, so its height follows the line count of the title at
 * the current font scale and locale. [TopAppBarState] saves the height offset together with the
 * limit of the old row and learns the new limit only after a later layout, so a restored collapsed
 * bar ends between the two rows and draws both titles (#449, #514). Every time the expanded row
 * measures a new height the bar is set to exactly one end again: collapsed when the content is
 * scrolled or the bar was at least half collapsed against the previous row, expanded otherwise.
 */
@Stable
class TwoRowsTopBarSettle(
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

  /** Forgets the end the bar was set to, so the next [settle] follows the content alone. */
  internal fun forget() {
    settledRowHeight = 0f
  }

  /** Shows the expanded row again, for content that can no longer scroll it into view. */
  fun expand() {
    appBarState.heightOffset = 0f
  }
}

/**
 * The `exitUntilCollapsed` header scroll behavior of a two-rows bar together with its
 * [TwoRowsTopBarSettle]. [showsContent] is read once, on the first composition after a restore;
 * [scrollState] is the content scrolled under the bar. In a [lowWindow] the bar starts collapsed,
 * because the expanded title would take the place of the content; the title expands again in a
 * higher window, unless the content is scrolled.
 */
@Composable
fun rememberTwoRowsTopBar(
  showsContent: Boolean,
  scrollState: ScrollState,
  lowWindow: Boolean = false,
): Pair<TopAppBarScrollBehavior, TwoRowsTopBarSettle> =
  rememberTwoRowsTopBar(showsContent, lowWindow) { scrollState.value > 0 }

/**
 * The same for a lazy list. Content that came to fit the screen expands the header (#667): a list
 * without a scroll range has no position that a collapsed header would match. See
 * [ShortListExpansion] for the moment.
 */
@Composable
fun rememberTwoRowsTopBar(
  showsContent: Boolean,
  listState: LazyListState,
): Pair<TopAppBarScrollBehavior, TwoRowsTopBarSettle> {
  val topBar =
    rememberTwoRowsTopBar(showsContent) {
      listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
    }
  val settle = topBar.second
  LaunchedEffect(settle, listState) {
    val expansion = ShortListExpansion()
    snapshotFlow { listState.fit(hiddenHeaderPx = -settle.appBarState.heightOffset) }
      .collect { if (expansion.isDue(it)) settle.expand() }
  }
  return topBar
}

/** How a list fills the space below the header. */
private data class ListFit(
  val itemCount: Int,
  val scrollable: Boolean,
  /** Empty space below the last item; meaningful only for a list that does not scroll. */
  val freePx: Int,
  /** Part of the header that is scrolled away; the list loses as much when the header expands. */
  val hiddenHeaderPx: Float,
)

private fun LazyListState.fit(hiddenHeaderPx: Float): ListFit {
  val info = layoutInfo
  val contentEnd = info.visibleItemsInfo.lastOrNull()?.let { it.offset + it.size } ?: 0
  return ListFit(
    itemCount = info.totalItemsCount,
    scrollable = canScrollForward || canScrollBackward,
    freePx = info.viewportEndOffset - info.afterContentPadding - contentEnd,
    hiddenHeaderPx = hiddenHeaderPx,
  )
}

/**
 * Decides when a list that stopped scrolling expands the header. The list may come to fit later
 * than its items change: a search leaves a few rows behind the keyboard, and they fit only after
 * the keyboard is closed. A header that the user collapsed over a short list stays collapsed.
 */
private class ShortListExpansion {
  private var itemCount = 0
  /** The list has new items or did not fit since the last expansion. */
  private var pending = false
  /** Header offset when the items changed; null after the header moved. */
  private var offsetOfNewItems: Float? = null

  fun isDue(fit: ListFit): Boolean {
    if (fit.itemCount != itemCount) {
      itemCount = fit.itemCount
      pending = true
      offsetOfNewItems = fit.hiddenHeaderPx
    }
    if (fit.scrollable) pending = true
    if (offsetOfNewItems != fit.hiddenHeaderPx) offsetOfNewItems = null
    // Once the header has moved, the list must also fit below the expanded one. Otherwise a list
    // that fits only below a collapsed header would push it open against the gesture.
    val fits = !fit.scrollable && (offsetOfNewItems != null || fit.freePx >= fit.hiddenHeaderPx)
    val due = pending && fit.itemCount > 0 && fits
    if (due) {
      pending = false
      offsetOfNewItems = null
    }
    return due
  }
}

@Composable
private fun rememberTwoRowsTopBar(
  showsContent: Boolean,
  lowWindow: Boolean = false,
  contentScrolled: () -> Boolean,
): Pair<TopAppBarScrollBehavior, TwoRowsTopBarSettle> {
  val appBarState = rememberTopAppBarState()
  val settle =
    remember(appBarState) { TwoRowsTopBarSettle(appBarState, restoredOverContent = showsContent) }
  val scrolled by rememberUpdatedState(contentScrolled)
  // Saved: a rotation recreates the screen, and the bar must know that the low window is gone.
  var collapsedByWindow by rememberSaveable { mutableStateOf(lowWindow) }
  LaunchedEffect(settle, lowWindow) {
    if (collapsedByWindow && !lowWindow) settle.forget()
    collapsedByWindow = lowWindow
    snapshotFlow { settle.expandedRowHeight }
      .filter { it > 0 }
      .collect { settle.settle(it, contentScrolled = lowWindow || scrolled()) }
  }
  return TopAppBarDefaults.exitUntilCollapsedScrollBehavior(appBarState) to settle
}

/**
 * `LargeFlexibleTopAppBar` with a subtitle that reports the height of its expanded row to [settle].
 * M3 composes the title of that bar twice without telling the rows apart, so this one is built on
 * `TwoRowsTopAppBar` with the same text styles, heights and bottom padding.
 */
@Composable
fun SettledFlexibleTopAppBar(
  title: @Composable () -> Unit,
  subtitle: @Composable () -> Unit,
  settle: TwoRowsTopBarSettle,
  scrollBehavior: TopAppBarScrollBehavior,
  colors: TopAppBarColors,
  modifier: Modifier = Modifier,
) {
  val collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight
  val expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithSubtitleExpandedHeight
  val (bottomPadding, rowHeight) =
    with(LocalDensity.current) {
      (AppTheme.spacing.l + AppTheme.spacing.m).roundToPx() to
        (expandedHeight - collapsedHeight).roundToPx()
    }
  TwoRowsTopAppBar(
    modifier = modifier,
    title = { expanded ->
      if (expanded) {
        Column(
          Modifier.onSizeChanged { settle.expandedRowHeight = maxOf(rowHeight, it.height) }
            .flexibleBottomPadding(bottomPadding, rowHeight),
        ) {
          ProvideTextStyle(MaterialTheme.typography.displaySmall, title)
          CompositionLocalProvider(LocalContentColor provides colors.subtitleContentColor) {
            ProvideTextStyle(MaterialTheme.typography.titleMedium, subtitle)
          }
        }
      } else {
        title()
      }
    },
    subtitle = { expanded -> if (!expanded) subtitle() },
    collapsedHeight = collapsedHeight,
    expandedHeight = expandedHeight,
    colors = colors,
    scrollBehavior = scrollBehavior,
  )
}

/**
 * The bottom padding of the expanded `LargeFlexibleTopAppBar` row: measured from the last baseline
 * and never more than the space the text leaves in the row.
 */
private fun Modifier.flexibleBottomPadding(bottomPaddingPx: Int, rowHeightPx: Int): Modifier =
  layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val baseline = placeable[LastBaseline]
    val belowBaseline =
      if (baseline == AlignmentLine.Unspecified) placeable.height else placeable.height - baseline
    val free = (rowHeightPx - placeable.height).coerceAtLeast(0)
    val padding = (bottomPaddingPx - belowBaseline).coerceIn(0, free)
    layout(placeable.width, placeable.height + padding) { placeable.placeRelative(0, 0) }
  }

@Preview
@Composable
private fun SettledFlexibleTopAppBarPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    val (scrollBehavior, settle) = rememberTwoRowsTopBar(showsContent = true, rememberScrollState())
    SettledFlexibleTopAppBar(
      title = { Text("Exercises") },
      subtitle = { Text("Search and filter your exercise library") },
      settle = settle,
      scrollBehavior = scrollBehavior,
      colors = TopAppBarDefaults.topAppBarColors(),
    )
  }
}
