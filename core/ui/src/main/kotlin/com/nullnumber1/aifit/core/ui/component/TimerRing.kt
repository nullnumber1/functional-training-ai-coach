package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.label.elapsedParts
import com.nullnumber1.aifit.core.ui.label.elapsedSpoken
import com.nullnumber1.aifit.core.ui.label.remainingParts
import com.nullnumber1.aifit.core.ui.label.remainingSpoken
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val TRACK_ALPHA = 0.2f

/** Material's default wavelength is too short for a 12.dp stroke and reads as separate beads. */
private const val WAVELENGTH_PER_STROKE = 5

/**
 * The round caption sits below the centre, where the circle's chord is narrower than the face.
 * Keeping it within this fraction of the diameter leaves the wavy stroke clear at fontScale 2.
 */
internal const val ROUND_CAPTION_WIDTH_RATIO = 0.6f

/** The whole face must stay inside this share of the ring diameter, including at fontScale 2. */
internal const val TIMER_FACE_WIDTH_RATIO = 0.85f
internal const val TIMER_FACE_HEIGHT_RATIO = 0.8f

/**
 * Shrinks the text on one line down to [minFontSize] and only then lets it wrap, so a short caption
 * never breaks mid-phrase at a large size. The text's own maxLines still caps the wrapped case.
 */
private data class OneLineFirstAutoSize(val minFontSize: TextUnit, val maxFontSize: TextUnit) :
  TextAutoSize {
  override fun TextAutoSizeLayoutScope.getFontSize(
    constraints: Constraints,
    text: AnnotatedString,
  ): TextUnit {
    var size = maxFontSize
    while (size.value > minFontSize.value) {
      val layout = performLayout(constraints, text, size)
      if (layout.lineCount == 1 && !layout.hasVisualOverflow) return size
      size = (size.value - AUTO_SIZE_STEP).coerceAtLeast(minFontSize.value).sp
    }
    return minFontSize
  }
}

private const val AUTO_SIZE_STEP = 0.5f

/** Timer phase; selects the color roles defined by DESIGN.md ("Timer phase colors"). */
enum class TimerRingPhase {
  Work,
  Rest,
  Countdown,
}

/** Parts of the timer face whose root bounds are reported for layout tests. */
enum class TimerRingPart {
  Value,
  Unit,
  Phase,
  Round,
}

/** Colors of the ring, its face and the numerals; supplied by phase unless overridden. */
@Immutable
data class TimerRingColors(
  val background: Color,
  val content: Color,
  val track: Color,
) {
  companion object {
    @Composable
    fun forPhase(phase: TimerRingPhase): TimerRingColors {
      val scheme = MaterialTheme.colorScheme
      return when (phase) {
        TimerRingPhase.Work ->
          TimerRingColors(
            background = scheme.primaryContainer,
            content = scheme.onPrimaryContainer,
            track = scheme.onPrimaryContainer.copy(alpha = TRACK_ALPHA),
          )
        TimerRingPhase.Rest ->
          TimerRingColors(
            background = scheme.tertiaryContainer,
            content = scheme.onTertiaryContainer,
            track = scheme.onTertiaryContainer.copy(alpha = TRACK_ALPHA),
          )
        TimerRingPhase.Countdown ->
          TimerRingColors(
            background = scheme.surfaceContainerHighest,
            content = scheme.onSurface,
            track = scheme.onSurface.copy(alpha = TRACK_ALPHA),
          )
      }
    }
  }
}

/**
 * Measured bounds of the clock group, the whole face and the ring, in pixels, for clipping tests.
 */
@Immutable
data class ClockBounds(
  val width: Int,
  val height: Int,
  val faceWidth: Int,
  val faceHeight: Int,
  val ringWidth: Int,
  val ringHeight: Int,
)

/** Keeps a fixed-size ring legible when the user asks for larger text. */
private fun TextStyle.forFontScale(scale: Float): TextStyle =
  copy(
    fontSize = fontSize / scale,
    lineHeight = if (lineHeight == TextUnit.Unspecified) lineHeight else lineHeight / scale,
  )

/**
 * Timer face for the workout screen: an Expressive wavy ring, rolling numbers with unit captions,
 * the phase label and the current round. The whole face (including the ring's semantics) is
 * announced by screen readers as the remaining time in words, or the elapsed time in words when
 * [countUp] is set.
 *
 * The ring follows the parent's width up to `Sizes.timerRing` and keeps a 1:1 ratio. Numbers use
 * tabular figures; each unit sits beside its number, and minutes and seconds are separated by a
 * visible gap, so "1 min 5 sec" never reads as one number. All captions shrink with system text
 * scale so the whole face stays inside the ring. The wavy stroke is inset by `spacing.s` because M3
 * draws its crests inside the indicator's own bounds.
 */
@Composable
fun TimerRing(
  progress: Float,
  remaining: Duration,
  phaseLabel: String,
  modifier: Modifier = Modifier,
  /**
   * Count towards a time cap: the numbers and the spoken description show elapsed, not remaining.
   */
  countUp: Boolean = false,
  round: Pair<Int, Int>? = null,
  phase: TimerRingPhase = TimerRingPhase.Work,
  colors: TimerRingColors = TimerRingColors.forPhase(phase),
  /** Test hook: reports every clock text layout, digits and units, so markup can be asserted. */
  onClockLayout: (TextLayoutResult) -> Unit = {},
  /** Test hook: reports the whole clock group, face and ring bounds so clipping can be asserted. */
  onClockBounds: (ClockBounds) -> Unit = {},
  /** Test hook: reports the phase caption layout so fitting can be asserted. */
  onPhaseLayout: (TextLayoutResult) -> Unit = {},
  /** Test hook: reports the final round caption layout so fitting can be asserted. */
  onRoundLayout: (TextLayoutResult) -> Unit = {},
  /** Test hook: reports each value, unit, phase and round caption's bounds in the root. */
  onPartBounds: (TimerRingPart, Rect) -> Unit = { _, _ -> },
  /** Test hook: reports the ring's bounds in the root. */
  onRingBounds: (Rect) -> Unit = {},
  /** Test hook: reports the wavy indicator's bounds in the root. */
  onWaveBounds: (Rect) -> Unit = {},
) {
  val clockSegments = if (countUp) elapsedParts(remaining) else remainingParts(remaining)
  val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
  val clockStyle = AppTheme.numerals.timerRing.forFontScale(scale).copy(color = colors.content)
  val unitStyle = MaterialTheme.typography.labelMedium.forFontScale(scale)
  val phaseStyle = AppTheme.numerals.metric.forFontScale(scale)
  val roundStyle = AppTheme.numerals.metric.forFontScale(scale)
  val digitAutoSize =
    TextAutoSize.StepBased(
      minFontSize = AppTheme.numerals.timerMedium.fontSize / scale,
      maxFontSize = clockStyle.fontSize,
    )
  val phaseAutoSize =
    TextAutoSize.StepBased(
      minFontSize = MaterialTheme.typography.labelMedium.fontSize / scale,
      maxFontSize = phaseStyle.fontSize,
    )
  var clockSize by remember { mutableStateOf(IntSize.Zero) }
  var faceSize by remember { mutableStateOf(IntSize.Zero) }
  var ringSize by remember { mutableStateOf(IntSize.Zero) }
  LaunchedEffect(clockSize, faceSize, ringSize) {
    if (clockSize != IntSize.Zero && faceSize != IntSize.Zero && ringSize != IntSize.Zero) {
      onClockBounds(
        ClockBounds(
          clockSize.width,
          clockSize.height,
          faceSize.width,
          faceSize.height,
          ringSize.width,
          ringSize.height,
        ),
      )
    }
  }
  val timeWords = if (countUp) elapsedSpoken(remaining) else remainingSpoken(remaining)
  val description =
    if (round == null) stringResource(R.string.timer_ring_description, phaseLabel, timeWords)
    else
      stringResource(
        R.string.timer_ring_description_with_round,
        phaseLabel,
        stringResource(R.string.timer_ring_round_spoken, round.first, round.second),
        timeWords,
      )
  val strokeWidth = with(LocalDensity.current) { AppTheme.sizes.timerRingStroke.toPx() }
  val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
  val wavelength = AppTheme.sizes.timerRingStroke * WAVELENGTH_PER_STROKE

  Box(
    modifier =
      modifier
        .size(AppTheme.sizes.timerRing)
        .aspectRatio(1f)
        .background(colors.background, CircleShape)
        .onSizeChanged { ringSize = it }
        .onGloballyPositioned { onRingBounds(it.boundsInRoot()) }
        .clearAndSetSemantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) {
    CircularWavyProgressIndicator(
      progress = { progress.coerceIn(0f, 1f) },
      modifier =
        Modifier.matchParentSize().padding(AppTheme.spacing.s).onGloballyPositioned {
          onWaveBounds(it.boundsInRoot())
        },
      color = colors.content,
      trackColor = colors.track,
      stroke = stroke,
      trackStroke = stroke,
      wavelength = wavelength,
    )
    Column(
      modifier =
        Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.xl).onSizeChanged {
          faceSize = it
        },
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    ) {
      Row(
        modifier = Modifier.onSizeChanged { clockSize = it },
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
        verticalAlignment = Alignment.Bottom,
      ) {
        clockSegments.forEach { segment ->
          Row(
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
            verticalAlignment = Alignment.Bottom,
          ) {
            RollingTextWithLayout(
              text = segment.value,
              style = clockStyle,
              autoSize = digitAutoSize,
              modifier =
                Modifier.onGloballyPositioned {
                  onPartBounds(TimerRingPart.Value, it.boundsInRoot())
                },
              onLayout = onClockLayout,
            )
            Text(
              text = segment.unit,
              style = unitStyle,
              color = colors.content,
              modifier =
                Modifier.onGloballyPositioned {
                  onPartBounds(TimerRingPart.Unit, it.boundsInRoot())
                },
              onTextLayout = onClockLayout,
            )
          }
        }
      }
      Text(
        text = phaseLabel,
        style = phaseStyle,
        color = colors.content,
        modifier =
          Modifier.onGloballyPositioned {
            onPartBounds(TimerRingPart.Phase, it.boundsInRoot())
          },
        maxLines = 1,
        autoSize = phaseAutoSize,
        onTextLayout = onPhaseLayout,
      )
      round?.let {
        Text(
          text = stringResource(R.string.timer_ring_round, it.first, it.second),
          style = roundStyle,
          color = colors.content,
          textAlign = TextAlign.Center,
          modifier =
            Modifier.widthIn(max = AppTheme.sizes.timerRing * ROUND_CAPTION_WIDTH_RATIO)
              .onGloballyPositioned { onPartBounds(TimerRingPart.Round, it.boundsInRoot()) },
          maxLines = 2,
          autoSize =
            OneLineFirstAutoSize(
              minFontSize = MaterialTheme.typography.labelMedium.fontSize / scale,
              maxFontSize = roundStyle.fontSize,
            ),
          onTextLayout = onRoundLayout,
        )
      }
    }
  }
}

@Preview(name = "Work, light")
@Composable
private fun TimerRingWorkLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    Surface {
      TimerRing(
        progress = 0.62f,
        remaining = 65.seconds,
        phaseLabel = stringResource(R.string.timer_ring_work),
        round = 3 to 8,
        phase = TimerRingPhase.Work,
      )
    }
  }
}

@Preview(name = "Work, dark")
@Composable
private fun TimerRingWorkDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    Surface {
      TimerRing(
        progress = 0.62f,
        remaining = 65.seconds,
        phaseLabel = stringResource(R.string.timer_ring_work),
        round = 3 to 8,
        phase = TimerRingPhase.Work,
      )
    }
  }
}

@Preview(name = "Rest, light")
@Composable
private fun TimerRingRestLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    Surface {
      TimerRing(
        progress = 0.4f,
        remaining = 10.seconds,
        phaseLabel = stringResource(R.string.timer_ring_rest),
        round = 5 to 8,
        phase = TimerRingPhase.Rest,
      )
    }
  }
}

@Preview(name = "Rest, dark")
@Composable
private fun TimerRingRestDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    Surface {
      TimerRing(
        progress = 0.4f,
        remaining = 10.seconds,
        phaseLabel = stringResource(R.string.timer_ring_rest),
        round = 5 to 8,
        phase = TimerRingPhase.Rest,
      )
    }
  }
}

@Preview(name = "Countdown, light")
@Composable
private fun TimerRingCountdownLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    Surface {
      TimerRing(
        progress = 0.9f,
        remaining = 9.seconds,
        phaseLabel = stringResource(R.string.timer_ring_countdown),
        round = null,
        phase = TimerRingPhase.Countdown,
      )
    }
  }
}

@Preview(name = "Countdown, dark")
@Composable
private fun TimerRingCountdownDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    Surface {
      TimerRing(
        progress = 0.9f,
        remaining = 9.seconds,
        phaseLabel = stringResource(R.string.timer_ring_countdown),
        round = null,
        phase = TimerRingPhase.Countdown,
      )
    }
  }
}
