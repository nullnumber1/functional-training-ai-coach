package com.nullnumber1.aifit.core.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.breaksWord
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Exercises the breaksWord extension on real Compose line boundaries. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WordBreakLayoutTest {

  @get:Rule val compose = createComposeRule()

  private lateinit var measurer: TextMeasurer

  @Before
  fun setUp() {
    compose.setContent { measurer = rememberTextMeasurer() }
    compose.waitForIdle()
  }

  @Test
  fun `wrapping inside a number reports a word break`() {
    val number = "12345678901234567890"
    val width = with(compose.density) { 40.dp.toPx().toInt() }
    val layout = measure(number, maxWidth = width)
    assertTrue(layout.lineCount > 1, "the number must really wrap")
    val end = layout.getLineEnd(0, visibleEnd = true)
    assertTrue(end > 0 && end < number.length, "the wrap must be inside the number")
    assertTrue(layout.breaksWord())
  }

  @Test
  fun `wrapping at a space reports no word break`() {
    val text = "12 kg"
    val prefixWidth = measure("12 ", maxWidth = Int.MAX_VALUE).size.width
    val layout = measure(text, maxWidth = prefixWidth + 1)
    assertTrue(layout.lineCount > 1, "the label must really wrap")
    val end = layout.getLineEnd(0, visibleEnd = true)
    assertTrue(
      end > 0 && end < text.length && (text[end].isWhitespace() || text[end - 1].isWhitespace()),
      "the wrap must be at the space, got $end",
    )
    assertFalse(layout.breaksWord())
  }

  private fun measure(text: String, maxWidth: Int): TextLayoutResult =
    measurer.measure(
      text,
      TextStyle.Default,
      density = compose.density,
      constraints = Constraints(maxWidth = maxWidth),
    )
}
