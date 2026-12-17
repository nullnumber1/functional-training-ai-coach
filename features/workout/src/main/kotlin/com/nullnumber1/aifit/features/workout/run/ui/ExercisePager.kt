package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.core.ui.theme.rememberAnimatorDurationScale
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.ItemUi
import kotlinx.coroutines.launch

/** Test hook: locates the exercise pager itself. */
internal const val RUN_EXERCISE_PAGER_TAG = "run_exercise_pager"

/** Test hook: one page, so a test can read the exercise of a known position. */
internal const val RUN_EXERCISE_PAGE_TAG = "run_exercise_page_"

/** Test hook: locates the compact position label of the pager. */
internal const val RUN_EXERCISE_POSITION_TAG = "run_exercise_position"

/** Test hook: the page the pager has actually settled on, independent of the owner's answer. */
internal val SettledExercisePage = SemanticsPropertyKey<Int>("SettledExercisePage")

private const val NUDGE_OUT_MS = 140
private const val NUDGE_BACK_MS = 220

/**
 * The exercise area of the hero card: one page per item of the current block, with the edge of the
 * neighbour visible so the swipe needs no discovery. The title, badge and clock stay outside this
 * composable and never move. EMOM keeps its interval-driven position but disables manual paging.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ExercisePager(
  items: List<ItemUi>,
  currentIndex: Int,
  techniqueAvailable: Boolean,
  pagingEnabled: Boolean,
  blockKey: Int,
  onPageChanged: (Int) -> Boolean,
  onClick: (Int) -> Unit,
  onTechnique: () -> Unit,
  onNameLayout: (TextLayoutResult) -> Unit,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  if (items.isEmpty()) return
  val target = currentIndex.coerceIn(items.indices)
  val pagerState = rememberPagerState(initialPage = target, pageCount = { items.size })
  val scale = rememberAnimatorDurationScale()
  val nudgeX = rememberNudgeOffset(blockKey, scale, items.size, pagingEnabled)
  val scope = rememberCoroutineScope()
  val wanted = rememberUpdatedState(target)

  // External changes (automatic advance, EMOM interval, restored state) move the pager. A settled
  // user swipe is reported to the owner; a rejected page animates back to the current position.
  LaunchedEffect(target, items.size) {
    if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
      pagerState.animateScrollToPage(target)
    }
  }
  LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress) {
    if (!pagerState.isScrollInProgress && pagerState.currentPage != wanted.value) {
      val accepted = onPageChanged(pagerState.currentPage)
      if (!accepted) scope.launch { pagerState.animateScrollToPage(wanted.value) }
    }
  }

  val position = stringResource(R.string.run_exercise_position, target + 1, items.size)
  val nextLabel = stringResource(R.string.run_next_exercise)
  val previousLabel = stringResource(R.string.run_previous_exercise)
  Column(modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
    Text(
      position,
      style = MaterialTheme.typography.labelMedium,
      color = LocalContentColor.current,
      modifier =
        Modifier.align(Alignment.End)
          .padding(horizontal = if (compact) AppTheme.spacing.l else 0.dp)
          .testTag(RUN_EXERCISE_POSITION_TAG),
    )
    HorizontalPager(
      state = pagerState,
      modifier =
        Modifier.fillMaxWidth()
          .graphicsLayer { translationX = nudgeX }
          .testTag(RUN_EXERCISE_PAGER_TAG)
          .semantics {
            contentDescription = position
            this[SettledExercisePage] = pagerState.currentPage
            customActions =
              pagerActions(
                pagingEnabled,
                target,
                items.lastIndex,
                previousLabel,
                nextLabel,
                onPageChanged,
              )
          },
      contentPadding =
        if (compact) PaddingValues(0.dp) else PaddingValues(horizontal = AppTheme.spacing.xl),
      pageSpacing = AppTheme.spacing.s,
      userScrollEnabled = pagingEnabled && items.size > 1,
    ) { page ->
      CurrentExercise(
        item = items[page],
        techniqueAvailable = techniqueAvailable && page == target,
        onClick = onClick,
        onTechnique = onTechnique,
        onNameLayout = if (page == target) onNameLayout else { _ -> Unit },
        modifier = Modifier.testTag("$RUN_EXERCISE_PAGE_TAG$page"),
        compact = compact,
      )
    }
  }
}

/** One short horizontal nudge on the first opening of a block; zero when animations are off. */
@Composable
private fun rememberNudgeOffset(
  blockKey: Int,
  scale: Float,
  itemCount: Int,
  pagingEnabled: Boolean,
): Float {
  val density = LocalDensity.current
  val offset = remember { Animatable(0f) }
  var nudged by rememberSaveable(blockKey) { mutableStateOf(false) }
  LaunchedEffect(blockKey, itemCount, scale, pagingEnabled) {
    if (nudged || !pagingEnabled) return@LaunchedEffect
    if (scale == 0f || itemCount < 2) return@LaunchedEffect
    // Mark first: a rotation mid-nudge must not replay it for the same block.
    nudged = true
    val distance = with(density) { AppTheme.spacing.xl.toPx() }
    offset.animateTo(-distance, tween(NUDGE_OUT_MS))
    offset.animateTo(0f, tween(NUDGE_BACK_MS))
  }
  return offset.value
}

/** Custom TalkBack actions; the arrow direction is spoken, never drawn as a glyph. */
private fun pagerActions(
  pagingEnabled: Boolean,
  target: Int,
  lastIndex: Int,
  previousLabel: String,
  nextLabel: String,
  onPageChanged: (Int) -> Boolean,
): List<CustomAccessibilityAction> = buildList {
  if (pagingEnabled && target > 0) {
    add(
      CustomAccessibilityAction(previousLabel) { onPageChanged(target - 1) },
    )
  }
  if (pagingEnabled && target < lastIndex) {
    add(
      CustomAccessibilityAction(nextLabel) { onPageChanged(target + 1) },
    )
  }
}

@Preview(name = "Exercise pager, light")
@Composable
private fun ExercisePagerLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    ExercisePager(
      items = sampleBlock().items,
      currentIndex = 0,
      techniqueAvailable = true,
      pagingEnabled = true,
      blockKey = 0,
      onPageChanged = { true },
      onClick = {},
      onTechnique = {},
      onNameLayout = {},
    )
  }
}
