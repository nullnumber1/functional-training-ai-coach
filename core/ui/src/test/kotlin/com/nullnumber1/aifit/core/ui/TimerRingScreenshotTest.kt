package com.nullnumber1.aifit.core.ui

import android.content.Context
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.ClockBounds
import com.nullnumber1.aifit.core.ui.component.ROUND_CAPTION_WIDTH_RATIO
import com.nullnumber1.aifit.core.ui.component.TIMER_FACE_HEIGHT_RATIO
import com.nullnumber1.aifit.core.ui.component.TIMER_FACE_WIDTH_RATIO
import com.nullnumber1.aifit.core.ui.component.TimerRing
import com.nullnumber1.aifit.core.ui.component.TimerRingPart
import com.nullnumber1.aifit.core.ui.component.TimerRingPhase
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TimerRingScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun workLight() =
    capture(
      labelRes = R.string.timer_ring_work,
      phase = TimerRingPhase.Work,
      mode = ThemeMode.Light,
      progress = 0.62f,
      remaining = 65.seconds,
      round = 3 to 8,
      name = "timer_ring_work_light",
    )

  @Test
  fun workDark() =
    capture(
      labelRes = R.string.timer_ring_work,
      phase = TimerRingPhase.Work,
      mode = ThemeMode.Dark,
      progress = 0.62f,
      remaining = 65.seconds,
      round = 3 to 8,
      name = "timer_ring_work_dark",
    )

  @Test
  fun restLight() =
    capture(
      labelRes = R.string.timer_ring_rest,
      phase = TimerRingPhase.Rest,
      mode = ThemeMode.Light,
      progress = 0.4f,
      remaining = 10.seconds,
      round = 5 to 8,
      name = "timer_ring_rest_light",
    )

  @Test
  fun restDark() =
    capture(
      labelRes = R.string.timer_ring_rest,
      phase = TimerRingPhase.Rest,
      mode = ThemeMode.Dark,
      progress = 0.4f,
      remaining = 10.seconds,
      round = 5 to 8,
      name = "timer_ring_rest_dark",
    )

  @Test
  fun countdownLight() =
    capture(
      labelRes = R.string.timer_ring_countdown,
      phase = TimerRingPhase.Countdown,
      mode = ThemeMode.Light,
      progress = 0.9f,
      remaining = 9.seconds,
      round = null,
      name = "timer_ring_countdown_light",
    )

  @Test
  fun countdownDark() =
    capture(
      labelRes = R.string.timer_ring_countdown,
      phase = TimerRingPhase.Countdown,
      mode = ThemeMode.Dark,
      progress = 0.9f,
      remaining = 9.seconds,
      round = null,
      name = "timer_ring_countdown_dark",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w320dp-h891dp-xxhdpi")
  fun narrowWidth() =
    capture(
      labelRes = R.string.timer_ring_countdown,
      phase = TimerRingPhase.Countdown,
      mode = ThemeMode.Light,
      progress = 0.9f,
      remaining = 9.seconds,
      round = null,
      name = "timer_ring_narrow_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun doubleFontScale() =
    capture(
      labelRes = R.string.timer_ring_work,
      phase = TimerRingPhase.Work,
      mode = ThemeMode.Light,
      progress = 0.62f,
      remaining = 65.seconds,
      round = 3 to 8,
      name = "timer_ring_font_scale_2_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `value and unit groups keep a medium gap`() = assertGroupGap()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `value and unit groups keep a medium gap at double font scale`() = assertGroupGap()

  /**
   * The unit caption belongs to its number, so "1 min" and "5 sec" sit close together while the two
   * groups stay a medium gap apart. The gap is measured between the right edge of "min" and the
   * left edge of "5", which used to collapse when the caption's spacing was shared with the groups.
   */
  private fun assertGroupGap() {
    val parts = mutableListOf<Pair<TimerRingPart, Rect>>()
    compose.setContent {
      AppTheme {
        Surface {
          TimerRing(
            progress = 0.62f,
            remaining = 65.seconds,
            phaseLabel = stringResource(R.string.timer_ring_work),
            onPartBounds = { part, bounds -> parts += part to bounds },
          )
        }
      }
    }
    compose.waitForIdle()
    val values =
      parts.filter { it.first == TimerRingPart.Value }.map { it.second }.sortedBy { it.left }
    val units =
      parts.filter { it.first == TimerRingPart.Unit }.map { it.second }.sortedBy { it.left }
    assertEquals(2, values.size, "values: $values")
    assertEquals(2, units.size, "units: $units")
    val gap = values[1].left - units[0].right
    val expected = with(compose.density) { AppTheme.spacing.m.toPx() }
    assertTrue(gap >= expected - 0.5f, "gap ${gap}px is below ${expected}px")
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `phase and round captions stay clear of the wavy stroke at double font scale`() {
    val parts = mutableListOf<Pair<TimerRingPart, Rect>>()
    var ring: Rect? = null
    compose.setContent {
      AppTheme {
        Surface {
          TimerRing(
            progress = 0.62f,
            remaining = 65.seconds,
            phaseLabel = stringResource(R.string.timer_ring_work),
            round = 3 to 8,
            onPartBounds = { part, bounds -> parts += part to bounds },
            onRingBounds = { ring = it },
          )
        }
      }
    }
    compose.waitForIdle()
    val ringRect = checkNotNull(ring)
    val centreX = ringRect.center.x
    val centreY = ringRect.center.y
    val innerRadius =
      minOf(ringRect.width, ringRect.height) / 2f -
        with(compose.density) { AppTheme.sizes.timerRingStroke.toPx() + AppTheme.spacing.s.toPx() }
    val captions = parts.filter {
      it.first == TimerRingPart.Phase || it.first == TimerRingPart.Round
    }
    assertEquals(2, captions.size, "captions: ${captions.map { it.first }}")
    captions.forEach { (part, bounds) ->
      listOf(bounds.topLeft, bounds.topRight, bounds.bottomLeft, bounds.bottomRight).forEach {
        corner ->
        val distance = hypot(corner.x - centreX, corner.y - centreY)
        assertTrue(
          distance <= innerRadius,
          "$part corner $corner is ${distance}px from centre, limit ${innerRadius}px",
        )
      }
    }
  }

  @Test
  fun `full progress wave is inset by a small spacing`() {
    var ring: Rect? = null
    var wave: Rect? = null
    compose.setContent {
      AppTheme {
        Surface {
          TimerRing(
            progress = 1f,
            remaining = 65.seconds,
            phaseLabel = stringResource(R.string.timer_ring_work),
            onRingBounds = { ring = it },
            onWaveBounds = { wave = it },
          )
        }
      }
    }
    compose.waitForIdle()
    val ringRect = checkNotNull(ring)
    val waveRect = checkNotNull(wave)
    val inset = with(compose.density) { AppTheme.spacing.s.toPx() }
    assertTrue(
      abs(waveRect.width - (ringRect.width - 2 * inset)) <= 1f,
      "wave width ${waveRect.width}px, expected ${ringRect.width - 2 * inset}px",
    )
    assertTrue(
      abs(waveRect.center.x - ringRect.center.x) <= 1f,
      "wave centre x ${waveRect.center.x}px, ring ${ringRect.center.x}px",
    )
    assertTrue(
      abs(waveRect.center.y - ringRect.center.y) <= 1f,
      "wave centre y ${waveRect.center.y}px, ring ${ringRect.center.y}px",
    )
  }

  @Test
  fun `ring follows a narrower parent`() {
    val parentWidth = 200.dp
    compose.setContent {
      AppTheme {
        Surface(modifier = Modifier.width(parentWidth)) {
          TimerRing(
            progress = 0.62f,
            remaining = 65.seconds,
            phaseLabel = stringResource(R.string.timer_ring_work),
          )
        }
      }
    }
    val node =
      compose
        .onNodeWithContentDescription("Work, 1 minute 5 seconds remaining")
        .fetchSemanticsNode()
    val expected = with(compose.density) { parentWidth.roundToPx() }
    assertEquals(expected, node.size.width)
    assertEquals(expected, node.size.height)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `whole face stays inside the ring at double font scale`() {
    var appliedFontScale = 1f
    val clockLayouts = mutableListOf<TextLayoutResult>()
    var phase: TextLayoutResult? = null
    var round: TextLayoutResult? = null
    var bounds: ClockBounds? = null
    compose.setContent {
      appliedFontScale = LocalDensity.current.fontScale
      AppTheme {
        Surface {
          TimerRing(
            progress = 0.62f,
            remaining = 65.seconds,
            phaseLabel = stringResource(R.string.timer_ring_work),
            round = 3 to 8,
            onClockLayout = { clockLayouts += it },
            onPhaseLayout = { phase = it },
            onRoundLayout = { round = it },
            onClockBounds = { bounds = it },
          )
        }
      }
    }
    compose.waitForIdle()
    val result = checkNotNull(bounds)
    assertEquals(2f, appliedFontScale)
    val clockTexts = clockLayouts.map { it.layoutInput.text.toString() }
    assertTrue(listOf("1", "min", "5", "sec").all { it in clockTexts }, "clock texts: $clockTexts")
    clockLayouts.forEach { layout ->
      val text = layout.layoutInput.text.toString()
      assertFalse(layout.hasVisualOverflow, "clock text $text is clipped")
      assertTrue(layout.lineCount == 1, "clock text $text takes ${layout.lineCount} lines")
    }
    val phaseResult = checkNotNull(phase)
    val roundResult = checkNotNull(round)
    assertFalse(phaseResult.hasVisualOverflow, "phase caption is clipped")
    assertTrue(phaseResult.lineCount == 1, "phase caption takes ${phaseResult.lineCount} lines")
    assertFalse(roundResult.hasVisualOverflow, "round caption is clipped")
    assertTrue(roundResult.lineCount <= 2, "round caption takes ${roundResult.lineCount} lines")
    // The face includes digits, units, phase and round, not just the number group.
    val maxWidth = result.ringWidth * TIMER_FACE_WIDTH_RATIO
    val maxHeight = result.ringHeight * TIMER_FACE_HEIGHT_RATIO
    assertTrue(result.faceWidth <= maxWidth, "face ${result.faceWidth}px exceeds $maxWidth")
    assertTrue(result.faceHeight <= maxHeight, "face ${result.faceHeight}px exceeds $maxHeight")
  }

  /**
   * The caption is the third line, below the centre where the circle's chord is narrower. It must
   * stay within the inscribed width instead of running over the wavy stroke at fontScale 2: it
   * shrinks on one line first and wraps to a second centred line only when even labelMedium is too
   * wide, so "Round 3 of 8" never breaks before its last number.
   */
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `round caption stays inside the ring at double font scale`() {
    assertRoundCaptionFits(3 to 8, "Round 3 of 8", maxLines = 1)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `two-digit round caption stays inside the ring at double font scale`() {
    assertRoundCaptionFits(12 to 12, "Round 12 of 12", maxLines = 2)
  }

  private fun assertRoundCaptionFits(round: Pair<Int, Int>, expected: String, maxLines: Int) {
    var layout: TextLayoutResult? = null
    compose.setContent {
      AppTheme {
        Surface {
          TimerRing(
            progress = 0.62f,
            remaining = 65.seconds,
            phaseLabel = stringResource(R.string.timer_ring_work),
            round = round,
            onRoundLayout = { layout = it },
          )
        }
      }
    }
    compose.waitForIdle()
    val result = checkNotNull(layout)
    assertEquals(expected, result.layoutInput.text.toString())
    assertFalse(result.hasVisualOverflow)
    assertTrue(result.lineCount <= maxLines, "caption takes ${result.lineCount} lines")
    val maxWidth =
      with(compose.density) { (AppTheme.sizes.timerRing * ROUND_CAPTION_WIDTH_RATIO).roundToPx() }
    assertTrue(result.size.width <= maxWidth, "caption ${result.size.width}px exceeds $maxWidth px")
  }

  /**
   * The ring clears descendant semantics for its spoken description, so the visible text is checked
   * at its source: every digit and unit caption reported by `onClockLayout` plus the round caption
   * reported by `onRoundLayout`. An old "01:05" or "3 / 8" would fail here.
   */
  @Test
  fun `no clock text contains a colon or a slash`() {
    val clockTexts = mutableListOf<String>()
    var roundText = ""
    compose.setContent {
      AppTheme {
        Surface {
          TimerRing(
            progress = 0.62f,
            remaining = 65.seconds,
            phaseLabel = stringResource(R.string.timer_ring_work),
            round = 3 to 8,
            onClockLayout = { clockTexts += it.layoutInput.text.toString() },
            onRoundLayout = { roundText = it.layoutInput.text.toString() },
          )
        }
      }
    }
    compose.waitForIdle()
    assertTrue(
      listOf("1", "min", "5", "sec").all { it in clockTexts },
      "clock texts: $clockTexts",
    )
    clockTexts.forEach { text ->
      assertFalse(":" in text, "clock text $text contains a colon")
      assertFalse("/" in text, "clock text $text contains a slash")
    }
    assertEquals("Round 3 of 8", roundText)
    assertFalse("/" in roundText)
  }

  @Test
  fun `remaining time is announced in words`() {
    announces(R.string.timer_ring_work, 65.seconds, null, "Work, 1 minute 5 seconds remaining")
  }

  @Test
  fun `zero minutes are omitted from the description`() {
    announces(R.string.timer_ring_rest, 9.seconds, null, "Rest, 9 seconds remaining")
  }

  @Test
  fun `elapsed time is announced in words when counting up`() {
    announces(
      R.string.timer_ring_work,
      65.seconds,
      null,
      "Work, 1 minute 5 seconds elapsed",
      countUp = true,
    )
  }

  @Test
  fun `count up rounds a fraction down on the face and in the description`() {
    val clockTexts = mutableListOf<String>()
    compose.setContent {
      AppTheme {
        Surface {
          TimerRing(
            progress = 0.02f,
            remaining = 400.milliseconds,
            phaseLabel = stringResource(R.string.timer_ring_work),
            countUp = true,
            onClockLayout = { clockTexts += it.layoutInput.text.toString() },
          )
        }
      }
    }
    assertTrue("0" in clockTexts, "clock texts: $clockTexts")
    assertTrue("sec" in clockTexts, "clock texts: $clockTexts")
    assertFalse("1" in clockTexts, "clock texts: $clockTexts")
    compose.onNodeWithContentDescription("Work, 0 seconds elapsed").assertIsDisplayed()
  }

  @Test
  fun `zero minutes are omitted from the elapsed description`() {
    announces(
      R.string.timer_ring_rest,
      9.seconds,
      null,
      "Rest, 9 seconds elapsed",
      countUp = true,
    )
  }

  @Test
  fun `phase and round are announced for elapsed time too`() {
    announces(
      R.string.timer_ring_work,
      65.seconds,
      3 to 8,
      "Work, round 3 of 8, 1 minute 5 seconds elapsed",
      countUp = true,
    )
  }

  @Test
  fun `phase and round are announced`() {
    announces(
      R.string.timer_ring_work,
      65.seconds,
      3 to 8,
      "Work, round 3 of 8, 1 minute 5 seconds remaining",
    )
  }

  /**
   * The ring clears descendant semantics for its spoken description, so the visible caption is
   * checked at its source: one standalone phrase, without a slash or a middle dot.
   */
  @Test
  fun `round caption spells the position out without a slash`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val caption = context.getString(R.string.timer_ring_round, 3, 8)
    assertEquals("Round 3 of 8", caption)
    assertFalse("/" in caption)
    assertFalse("·" in caption)
    assertEquals("round 3 of 8", context.getString(R.string.timer_ring_round_spoken, 3, 8))
  }

  private fun announces(
    labelRes: Int,
    remaining: Duration,
    round: Pair<Int, Int>?,
    expected: String,
    countUp: Boolean = false,
  ) {
    compose.setContent {
      AppTheme {
        Surface {
          TimerRing(
            progress = 0.62f,
            remaining = remaining,
            countUp = countUp,
            phaseLabel = stringResource(labelRes),
            round = round,
          )
        }
      }
    }
    compose.onNodeWithContentDescription(expected).assertIsDisplayed()
  }

  private fun capture(
    labelRes: Int,
    phase: TimerRingPhase,
    mode: ThemeMode,
    progress: Float,
    remaining: Duration,
    round: Pair<Int, Int>?,
    name: String,
  ) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          TimerRing(
            progress = progress,
            remaining = remaining,
            phaseLabel = stringResource(labelRes),
            round = round,
            phase = phase,
          )
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
