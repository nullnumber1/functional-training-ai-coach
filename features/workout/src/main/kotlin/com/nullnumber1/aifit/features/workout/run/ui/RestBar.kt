package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.label.clockParts
import com.nullnumber1.aifit.core.ui.label.remainingSpoken
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import kotlin.math.roundToInt

/** Test hook: locates the rest bar when asserting bottom clearance. */
internal const val REST_BAR_TAG = "rest_bar"

/** Test hook: locates the Skip control so a test can tap it and find its TalkBack label. */
internal const val REST_SKIP_BUTTON_TAG = "rest_skip_button"

/** Colour roles of the rest bar, exposed so a test can compare them with the theme. */
internal data class RestBarColors(
  val container: Color,
  val content: Color,
  val indicator: Color,
  val track: Color,
)

/**
 * The bar belongs to the same surface family as the toolbar and the list islands. A
 * `tertiaryContainer` card on the `tertiaryContainer` rest background has no visible edge.
 */
@Composable
internal fun restBarColors(): RestBarColors {
  val scheme = MaterialTheme.colorScheme
  return RestBarColors(
    container = scheme.surfaceContainer,
    content = scheme.onSurface,
    indicator = scheme.tertiary,
    track = scheme.tertiaryContainer,
  )
}

/**
 * Formats with a clock of their own show rest in the hero card. Sets and Flow have no block clock:
 * their rest is a bar outside the scrolling column so it cannot move the set just tapped.
 */
internal fun blockHasOwnTimer(format: BlockFormat): Boolean =
  when (format) {
    BlockFormat.Amrap,
    BlockFormat.Emom,
    BlockFormat.ForTime,
    BlockFormat.Intervals,
    BlockFormat.Tabata -> true
    BlockFormat.Sets,
    BlockFormat.Flow -> false
  }

/**
 * Rest between sets of a block without its own clock. The last clock is kept while the bar animates
 * out, so the exit has content to show after the timer leaves the rest phase. The caption is kept
 * too: a paused rest that is skipped stays "Paused" until the bar is gone.
 */
@Composable
internal fun RestBar(
  timer: TimerUi?,
  visible: Boolean,
  modifier: Modifier = Modifier,
  onClockLayout: (TextLayoutResult) -> Unit = {},
  /** In a compact row the toolbar sits beside the bar, so the bottom separator is not needed. */
  compact: Boolean = false,
  /** Ends the rest through the same controller command the notification Skip uses. */
  onSkipRest: () -> Unit = {},
) {
  var lastTimer by remember { mutableStateOf(timer) }
  if (timer != null) lastTimer = timer
  var paused by remember { mutableStateOf(false) }
  if (visible && timer != null) paused = timer.paused
  AnimatedVisibility(
    visible = visible && lastTimer != null,
    enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
    exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
    modifier = modifier,
  ) {
    lastTimer?.let {
      Box(Modifier.testTag(REST_BAR_TAG)) {
        RestBarContent(it, paused, onClockLayout, compact, onSkipRest)
      }
    }
  }
}

@Composable
private fun RestBarContent(
  timer: TimerUi,
  paused: Boolean,
  onClockLayout: (TextLayoutResult) -> Unit,
  compact: Boolean,
  onSkipRest: () -> Unit,
) {
  val label = if (paused) stringResource(R.string.run_phase_paused) else phaseLabel(RunPhase.Rest)
  val clock = clockParts(timer.remaining)
  val clockText = "${clock.minutes}:${clock.seconds.toString().padStart(2, '0')}"
  val description =
    stringResource(CoreR.string.timer_ring_description, label, remainingSpoken(timer.remaining))
  val colors = restBarColors()
  Surface(
    color = colors.container,
    contentColor = colors.content,
    shape = MaterialTheme.shapes.large,
    modifier = Modifier.fillMaxWidth().padding(bottom = if (compact) 0.dp else AppTheme.spacing.m),
  ) {
    RestBarLayout(
      inlineSkip = compact,
      modifier =
        Modifier.fillMaxWidth()
          .padding(
            horizontal = AppTheme.spacing.l,
            vertical = if (compact) AppTheme.spacing.s else AppTheme.spacing.m,
          ),
      label = {
        // The clock announces the phase or the pause; the visible label is a visual repeat.
        Text(
          label,
          style = MaterialTheme.typography.labelLarge,
          maxLines = 1,
          modifier = Modifier.clearAndSetSemantics {},
        )
      },
      clock = {
        // Only the clock is one announcement, and it names the phase or the pause even when the
        // label is dropped for lack of room. The skip control stays a separate TalkBack node.
        Box(Modifier.clearAndSetSemantics { contentDescription = description }) {
          Text(
            clockText,
            style = AppTheme.numerals.metric,
            maxLines = 1,
            onTextLayout = onClockLayout,
          )
        }
      },
      progress = {
        LinearProgressIndicator(
          progress = { timer.progress.coerceIn(0f, 1f) },
          // The clock already announces the remaining time; the bar is a visual repeat.
          modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
          color = colors.indicator,
          trackColor = colors.track,
        )
      },
      skip = { RestSkipButton(compact, colors.content, onSkipRest) },
    )
  }
}

@Composable
private fun RestSkipButton(compact: Boolean, content: Color, onSkipRest: () -> Unit) {
  TextButton(
    onClick = onSkipRest,
    colors = ButtonDefaults.textButtonColors(contentColor = content),
    // A compact bar shares its width with the clock, so tight padding leaves the label more room.
    contentPadding =
      if (compact) {
        PaddingValues(horizontal = AppTheme.spacing.xs, vertical = AppTheme.spacing.xs)
      } else {
        ButtonDefaults.TextButtonContentPadding
      },
    modifier = Modifier.heightIn(min = AppTheme.sizes.touchTarget).testTag(REST_SKIP_BUTTON_TAG),
  ) {
    // No maxLines and no softWrap override: when the room is short the label wraps between words.
    Text(stringResource(R.string.run_skip_rest), style = MaterialTheme.typography.labelLarge)
  }
}

/**
 * Lays out the rest bar. The clock is measured first at its intrinsic width and always placed
 * whole. With [inlineSkip] the Skip control sits at the end of the clock row when its longest word
 * fits beside the clock, which keeps a compact bar to a single row; otherwise it goes under the
 * progress, across the whole bar in a compact bar and at the end in the regular one. The label is
 * placed only when it fits beside the clock (and an inline Skip) with a full [AppTheme.spacing.s]
 * gap; the clock's content description still names the phase when the label is dropped.
 */
@Composable
private fun RestBarLayout(
  inlineSkip: Boolean,
  label: @Composable () -> Unit,
  clock: @Composable () -> Unit,
  progress: @Composable () -> Unit,
  skip: @Composable () -> Unit,
  modifier: Modifier = Modifier,
) {
  Layout(
    modifier = modifier,
    contents = listOf(label, clock, progress, skip),
  ) { (labelM, clockM, progressM, skipM), constraints ->
    val gap = AppTheme.spacing.s.toPx().roundToInt()
    val rowGap = AppTheme.spacing.xs.toPx().roundToInt()
    val clockP = clockM.single().measure(Constraints(maxHeight = constraints.maxHeight))
    // Never shrink the clock to fit: it stays whole even when it outgrows the incoming width.
    val width = maxOf(constraints.maxWidth, clockP.width)
    val skipMeasurable = skipM.single()
    val inlineRoom = width - clockP.width - gap
    val inline = inlineSkip && skipMeasurable.minIntrinsicWidth(Constraints.Infinity) <= inlineRoom
    val skipP =
      if (inline) {
        skipMeasurable.measure(Constraints(maxWidth = inlineRoom))
      } else if (inlineSkip) {
        skipMeasurable.measure(Constraints.fixedWidth(width))
      } else {
        skipMeasurable.measure(Constraints(maxWidth = width))
      }
    val labelP = labelM.single().measure(Constraints())
    val labelRoom = width - clockP.width - gap - if (inline) skipP.width + gap else 0
    val showLabel = labelP.width <= labelRoom
    val rowHeight =
      maxOf(
        clockP.height,
        if (showLabel) labelP.height else 0,
        if (inline) skipP.height else 0,
      )
    val progressP = progressM.single().measure(Constraints.fixedWidth(width))
    val height = rowHeight + rowGap + progressP.height + if (inline) 0 else rowGap + skipP.height
    layout(width, height) {
      val clockRight = if (inline) width - skipP.width - gap else width
      clockP.place(x = clockRight - clockP.width, y = (rowHeight - clockP.height) / 2)
      if (showLabel) labelP.place(x = 0, y = (rowHeight - labelP.height) / 2)
      if (inline) skipP.place(x = width - skipP.width, y = (rowHeight - skipP.height) / 2)
      val progressY = rowHeight + rowGap
      progressP.place(x = 0, y = progressY)
      if (!inline) {
        skipP.place(x = width - skipP.width, y = progressY + progressP.height + rowGap)
      }
    }
  }
}

/** Test hook: locates the Rest control so a test can assert its enabled state and label. */
internal const val RUN_REST_BUTTON_TAG = "run_rest_button"

/**
 * Large Rest action of the current exercise (F8). It starts only the prescribed rest through the
 * timer controller and writes no fact; the button stays visible with zero rest so the missing dose
 * is explainable. While a rest runs the control collapses: the rest bar already reports the phase,
 * and a translucent disabled button would sit on top of the scrolling dose chips. TalkBack names
 * the full length.
 */
@Composable
internal fun RestButton(
  restSec: Int?,
  resting: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  /** A compact row leaves less room around the label so it stays on one line at large fonts. */
  compact: Boolean = false,
) {
  if (restSec == null || resting) return
  val label = stringResource(R.string.run_rest)
  val spoken =
    if (restSec > 0) pluralStringResource(R.plurals.run_rest_duration, restSec, restSec)
    else stringResource(R.string.run_rest_unavailable)
  Button(
    onClick = onClick,
    enabled = restSec > 0,
    colors =
      ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        // An opaque disabled container keeps the label readable over the scrolling plan list.
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        disabledContentColor = MaterialTheme.colorScheme.onSurface,
      ),
    contentPadding =
      if (compact) {
        PaddingValues(horizontal = AppTheme.spacing.xs, vertical = AppTheme.spacing.xs)
      } else {
        ButtonDefaults.ContentPadding
      },
    modifier =
      modifier.heightIn(min = AppTheme.sizes.primaryAction).testTag(RUN_REST_BUTTON_TAG).semantics(
        mergeDescendants = true,
      ) {
        contentDescription = spoken
      },
  ) {
    Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
  }
}

@Preview(name = "Rest button, light")
@Composable
private fun RestButtonLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    Surface { RestButton(restSec = 90, resting = false, onClick = {}) }
  }
}

@Preview(name = "Rest button, disabled")
@Composable
private fun RestButtonDisabledPreview() {
  AppTheme {
    Surface { RestButton(restSec = 0, resting = false, onClick = {}) }
  }
}

@Preview(name = "Rest bar, light")
@Composable
private fun RestBarLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    Surface { RestBar(timer = sampleRestState().timer, visible = true) }
  }
}

@Preview(name = "Rest bar, dark")
@Composable
private fun RestBarDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    Surface { RestBar(timer = sampleRestState().timer, visible = true) }
  }
}

@Preview(name = "Rest bar, compact")
@Composable
private fun RestBarCompactPreview() {
  AppTheme { Surface { RestBar(timer = sampleRestState().timer, visible = true, compact = true) } }
}
