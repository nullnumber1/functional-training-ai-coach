package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.DoseSegment
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A dose chip narrower than its one-line text wraps inside itself and shows the whole phrase: no
 * line limit, no line ending inside a word, the last character drawn and every line within the
 * chip's content width (#440, AC3). Both the plain and the rolling variant, at large font scales.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class DoseChipWrapTest {

  @get:Rule val compose = createComposeRule()

  private var fontScale by mutableStateOf(1f)
  private var rolling by mutableStateOf(false)
  private var part by mutableStateOf(DosePart("1", "min"))
  private var chipWidth by mutableStateOf(CHIP_WIDTH)
  private val layouts = mutableListOf<TextLayoutResult>()
  private var chipPadding = 0.dp

  @Test
  fun `english chips show the whole phrase`() =
    assertWholePhrase(
      rest = DosePart("1", "min", followers = listOf(DoseSegment("30", "s rest"))),
      reps = DosePart("10", "reps"),
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `russian chips show the whole phrase`() =
    assertWholePhrase(
      rest = DosePart("1", "мин", followers = listOf(DoseSegment("30", "с отдыха"))),
      reps = DosePart("10", "повторений"),
    )

  private fun assertWholePhrase(rest: DosePart, reps: DosePart) {
    part = rest
    compose.setContent {
      val density = LocalDensity.current
      chipPadding = AppTheme.spacing.s
      CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
        AppTheme {
          Surface {
            Box(Modifier.width(chipWidth)) {
              DoseChipWithLayout(part, { layouts.add(it) }, rollNumbers = rolling)
            }
          }
        }
      }
    }
    var wrapped = 0
    for (variant in listOf(false, true)) {
      for (scale in FONT_SCALES) {
        // A single word wider than the chip's content width cannot be kept whole; the widest
        // word here, "повторений", needs a 170 dp chip at fontScale 2 (#440, agreed width).
        for ((text, width) in listOf(rest to CHIP_WIDTH, reps to WIDE_CHIP_WIDTH)) {
          layouts.clear()
          rolling = variant
          fontScale = scale
          part = text
          chipWidth = width
          compose.waitForIdle()
          val current = layouts.groupBy { it.layoutInput.text.text }.map { it.value.last() }
          assertTrue(current.isNotEmpty(), "no text layout reported for $text")
          val contentWidth = with(compose.density) { (width - chipPadding * 2).toPx() }
          current.forEach { layout ->
            assertWhole(layout, contentWidth, "$text, rolling $variant, fontScale $scale")
          }
          if (current.any { it.lineCount > 1 }) wrapped++
        }
      }
    }
    assertTrue(wrapped > 0, "no chip wrapped: the widths no longer exercise the wrap")
  }

  private fun assertWhole(layout: TextLayoutResult, contentWidth: Float, case: String) {
    val text = layout.layoutInput.text.text
    assertEquals(Int.MAX_VALUE, layout.layoutInput.maxLines, "line limit in $case")
    assertFalse(layout.didOverflowHeight, "height overflow in $case")
    assertFalse(layout.breaksWord(), "line ends inside a word in $case: '$text'")
    assertEquals(
      text.trimEnd().length,
      layout.getLineEnd(layout.lineCount - 1, visibleEnd = true),
      "last character not drawn in $case: '$text'",
    )
    for (line in 0 until layout.lineCount) {
      val lineWidth = layout.getLineRight(line) - layout.getLineLeft(line)
      assertTrue(
        lineWidth <= contentWidth + TOLERANCE_PX,
        "line $line of '$text' is $lineWidth px, wider than $contentWidth px in $case",
      )
    }
  }

  private companion object {
    val FONT_SCALES = listOf(1.3f, 1.5f, 1.8f, 2f)
    val CHIP_WIDTH: Dp = 120.dp
    val WIDE_CHIP_WIDTH: Dp = 170.dp
    const val TOLERANCE_PX = 1f
  }
}
