package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.ui.component.LOW_WINDOW_HEIGHT_DP
import com.nullnumber1.aifit.core.ui.component.TimerRing
import com.nullnumber1.aifit.core.ui.component.TimerRingColors
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import kotlin.math.roundToInt

private const val RING_TRACK_ALPHA = 0.2f

/** From this width a low window has room for the plan beside the clock: landscape phones. */
private const val CLOCK_BESIDE_WIDTH_DP = 640

/** The smallest share of its full size the ring is laid out at; below it the ring is scaled. */
private const val SMALLEST_LAYOUT_SHARE = 6f / 7f

/** Even the lowest window keeps a clock that can be read from the floor. */
private const val SMALLEST_SHARE = 0.5f

/** Where the clock of a timed block is drawn. */
internal enum class RunClockPlace {
  /** Inside the block card, as in every window that is high enough. */
  Card,
  /** Directly under the header, ahead of the block card. */
  UnderHeader,
  /** Beside the plan, outside its scroll. */
  Beside,
}

/**
 * In a low window the block card would push the clock below the controls (F7), so a block with a
 * clock of its own shows it first.
 */
internal fun runClockPlace(width: Dp, height: Dp, state: RunUiState): RunClockPlace =
  when {
    height.value >= LOW_WINDOW_HEIGHT_DP -> RunClockPlace.Card
    state.timer == null || !blockHasOwnTimer(state.block.format) -> RunClockPlace.Card
    width.value >= CLOCK_BESIDE_WIDTH_DP -> RunClockPlace.Beside
    else -> RunClockPlace.UnderHeader
  }

@Composable
internal fun HeroTimerRing(state: RunUiState, modifier: Modifier = Modifier) {
  val timer = state.timer
  // A block without its own clock only moves rest out of the hero; its other phases keep the ring.
  if (timer != null && (blockHasOwnTimer(state.block.format) || timer.phase != RunPhase.Rest)) {
    val colors = phaseColors(timer.phase)
    TimerRing(
      progress = timer.progress,
      remaining = timer.remaining,
      countUp = timer.countUp,
      phaseLabel = clockCaption(timer),
      round = timer.round?.let { round -> timer.totalRounds?.let { round to it } },
      colors =
        TimerRingColors(
          colors.container,
          colors.content,
          colors.content.copy(alpha = RING_TRACK_ALPHA),
        ),
      modifier = modifier.testTag(RUN_TIMER_RING_TAG),
    )
  }
}

/** Whether the clock of the block has started and has not ended yet; a paused clock counts too. */
internal fun clockStarted(timer: TimerUi?): Boolean =
  timer != null && timer.phase != RunPhase.Ready && timer.phase != RunPhase.Finished

/** Caption of the ring, also spoken with the time: a stopped clock says so instead of its phase. */
@Composable
internal fun clockCaption(timer: TimerUi): String =
  if (timer.paused && clockStarted(timer)) stringResource(R.string.run_phase_paused)
  else phaseLabel(timer.phase)

/**
 * Fits the timer ring into the space it is given. Down to [SMALLEST_LAYOUT_SHARE] of [fullSize] the
 * ring lays itself out; a smaller one is scaled as a whole, so its digits are never clipped.
 */
internal fun Modifier.fitClock(fullSize: Dp): Modifier = layout { measurable, constraints ->
  val full = fullSize.roundToPx()
  val size =
    minOf(full, constraints.maxWidth, constraints.maxHeight)
      .coerceAtLeast((full * SMALLEST_SHARE).roundToInt())
  val laidOut = maxOf(size, (full * SMALLEST_LAYOUT_SHARE).roundToInt())
  val placeable = measurable.measure(Constraints.fixed(laidOut, laidOut))
  layout(size, size) {
    val shift = (size - laidOut) / 2
    placeable.placeWithLayer(shift, shift) {
      scaleX = size.toFloat() / laidOut
      scaleY = scaleX
    }
  }
}

/** The [header] with the [clock] under it, together no higher than [height]. */
@Composable
internal fun HeaderWithClock(
  height: Dp,
  header: @Composable () -> Unit,
  clock: @Composable () -> Unit,
  modifier: Modifier = Modifier,
) {
  Layout(contents = listOf(header, clock), modifier = modifier) { (headers, clocks), constraints ->
    val loose = constraints.copy(minWidth = 0, minHeight = 0)
    val top = headers.map { it.measure(loose) }
    val clockTop = top.sumOf { it.height } + AppTheme.spacing.s.roundToPx()
    val free = (height.roundToPx() - clockTop).coerceAtLeast(0)
    val rings = clocks.map { it.measure(loose.copy(maxHeight = free)) }
    layout(constraints.maxWidth, clockTop + rings.sumOf { it.height }) {
      var y = 0
      top.forEach {
        it.placeRelative(0, y)
        y += it.height
      }
      rings.forEach { it.placeRelative((constraints.maxWidth - it.width) / 2, clockTop) }
    }
  }
}

@Preview(name = "Clock under the header", widthDp = 411, heightDp = 300)
@Composable
private fun HeaderWithClockPreview() {
  AppTheme {
    PhaseBackground(RunPhase.Work, Modifier.fillMaxSize()) {
      HeaderWithClock(
        height = AppTheme.sizes.timerRing,
        header = { Row { Text(stringResource(R.string.run_phase_work)) } },
        clock = {
          HeroTimerRing(sampleAmrapState(), Modifier.fitClock(AppTheme.sizes.timerRing))
        },
      )
    }
  }
}
